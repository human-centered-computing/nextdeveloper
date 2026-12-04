import os
import subprocess
import sys
import tempfile
import unittest
import uuid
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"scripts"))
import roadmap_bridge as roadmap

def git(root,*args):
    return subprocess.check_output(["git","-C",str(root),*args],stderr=subprocess.STDOUT,text=True).strip()

class RoadmapBridgeTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        root=Path(self.tmp.name)
        self.remote=root/"remote.git"
        self.repo=root/"seed"
        subprocess.check_call(["git","init","--bare","-b","main",str(self.remote)],stdout=subprocess.DEVNULL)
        subprocess.check_call(["git","init","-b","main",str(self.repo)],stdout=subprocess.DEVNULL)
        git(self.repo,"config","user.name","Synthetic test")
        git(self.repo,"config","user.email","test@example.invalid")
        self.project=str(uuid.uuid4())
        self.file="NextDeveloper/"+self.project+".md"
        (self.repo/"NextDeveloper").mkdir()
        (self.repo/"NextDeveloper"/"ANALYSIS.md").write_text("Existing module overview\n")
        (self.repo/self.file).write_text("Prior decisions must remain.\n")
        git(self.repo,"add","."); git(self.repo,"commit","-m","seed")
        git(self.repo,"remote","add","origin",str(self.remote)); git(self.repo,"push","origin","main")
        for p in [patch.dict(os.environ,{"NEXTDEVELOPER_ROADMAP_MODULES":"NextDeveloper"}),
                  patch.object(roadmap.gh,"_ssh_url",return_value=str(self.remote)),
                  patch.object(roadmap.gh,"check_gh_cli_authenticated",return_value=False),
                  patch.object(roadmap.gh,"_run_repository_guard",return_value={})]:
            p.start();self.addCleanup(p.stop)
        self.scope={"module":"NextDeveloper","projectId":self.project}
    def test_exact_file_preserves_prior_content_never_changes_main_and_replays(self):
        before=roadmap.read(self.scope)
        self.assertEqual(before["content"],"Prior decisions must remain.\n")
        body={**self.scope,"expectedBase":before["baseCommitSha"],"expectedBlob":before["blobSha"],"content":"# Reviewed analysis\n","reportId":str(uuid.uuid4())}
        proposed=roadmap.propose(body)
        self.assertEqual(proposed["status"],"PROPOSAL_BRANCH_ONLY")
        self.assertEqual(roadmap.propose(body)["proposalCommitSha"],proposed["proposalCommitSha"])
        self.assertEqual(git(self.remote,"rev-parse","refs/heads/main"),before["baseCommitSha"])
        self.assertEqual(git(self.remote,"diff","--name-only",before["baseCommitSha"],proposed["proposalCommitSha"]),self.file)
        self.assertIn("Prior decisions must remain.",git(self.remote,"show",proposed["proposalCommitSha"]+":"+self.file))
        self.assertIn("# Reviewed analysis",git(self.remote,"show",proposed["proposalCommitSha"]+":"+self.file))
        with self.assertRaises(PermissionError):roadmap.propose({**body,"content":"Different report text"})
    def test_stale_revision_and_unapproved_paths_fail_closed(self):
        before=roadmap.read(self.scope)
        body={**self.scope,"expectedBase":before["baseCommitSha"],"expectedBlob":"0"*40,"reportId":str(uuid.uuid4()),"content":"# Proposed\n"}
        with self.assertRaises(PermissionError):roadmap.propose(body)
        with self.assertRaises(PermissionError):roadmap.read({**self.scope,"module":"NextOther"})
        with self.assertRaises(ValueError):roadmap.read({**self.scope,"projectId":"../escape"})
        (self.repo/"NextDeveloper"/"ANALYSIS.md").write_text("Concurrent change\n")
        git(self.repo,"add",".");git(self.repo,"commit","-m","concurrent");git(self.repo,"push","origin","main")
        with self.assertRaises(PermissionError):roadmap.propose({**body,"expectedBlob":before["blobSha"]})

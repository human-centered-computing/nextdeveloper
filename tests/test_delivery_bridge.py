import base64
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'scripts'))
import delivery_bridge as delivery


def git(path,*args):
    return subprocess.check_output(['git','-C',str(path),*args],text=True).strip()


class DeliveryBridgeTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root=Path(self.temp.name)
        self.remote=self.root/'remote.git';self.repo=self.root/'source';self.repo.mkdir()
        subprocess.run(['git','init','--bare','-q',str(self.remote)],check=True)
        git(self.repo,'init','-q','-b','main');git(self.repo,'config','user.email','test@example.invalid');git(self.repo,'config','user.name','Test')
        (self.repo/'README.md').write_text('Original source\n')
        git(self.repo,'add','.');git(self.repo,'commit','-qm','base')
        self.base=git(self.repo,'rev-parse','HEAD')
        git(self.repo,'remote','add','origin',str(self.remote));git(self.repo,'push','-q','-u','origin','main')
        git(self.remote,'symbolic-ref','HEAD','refs/heads/main')
        self.route=patch.object(delivery.gh,'_ssh_url',return_value=str(self.remote));self.route.start();self.addCleanup(self.route.stop)
        self.auth=patch.object(delivery.gh,'check_gh_cli_authenticated',return_value=False);self.auth.start();self.addCleanup(self.auth.stop)
    def candidate(self):
        (self.repo/'feature.txt').write_text('Reviewed implementation\n')
        git(self.repo,'add','.');git(self.repo,'commit','-qm','feature')
        commit=git(self.repo,'rev-parse','HEAD')
        bundle=self.root/'candidate.bundle';git(self.repo,'bundle','create',str(bundle),'HEAD','^'+self.base)
        return {'repositoryRef':'human-centered-computing/example-product','baseCommitSha':self.base,
                'finalCommitSha':commit,'branchName':'nd/test-delivery','candidateBundleBase64':base64.b64encode(bundle.read_bytes()).decode()}
    def test_source_and_publication_preserve_exact_git_objects_and_unmodified_files(self):
        source=delivery.source('human-centered-computing/example-product',self.base)
        self.assertEqual(source['sourceRevision'],self.base)
        self.assertTrue(base64.b64decode(source['bundleBase64']).startswith(b'# v2 git bundle'))
        body=self.candidate();result=delivery.publish(body)
        self.assertEqual(result['pushedCommitSha'],body['finalCommitSha'])
        self.assertEqual(git(self.remote,'rev-parse','refs/heads/nd/test-delivery'),body['finalCommitSha'])
        self.assertEqual(git(self.remote,'show',body['finalCommitSha']+':README.md'),'Original source')
        self.assertEqual(git(self.remote,'rev-parse','main'),self.base)
        self.assertEqual(delivery.publish(body)['pushedCommitSha'],body['finalCommitSha'])
    def test_rejects_changed_base_invalid_commit_and_protected_branch(self):
        body=self.candidate()
        git(self.repo,'push','-q','origin','HEAD:main')
        with self.assertRaises(PermissionError):delivery.publish(body)
        with self.assertRaises(ValueError):delivery.source('human-centered-computing/example-product','main')
        body['branchName']='main'
        with self.assertRaises(ValueError):delivery.publish(body)
    def test_configured_driver_attests_exact_revision_and_mismatches_fail(self):
        body=self.candidate()
        driver=self.root/'driver.py'
        driver.write_text('import json,sys\nr=json.load(sys.stdin)\nprint(json.dumps({"passed":True,"requestId":r["requestId"],"commitSha":r["commitSha"],"action":r["action"],"artifactDigest":"test-artifact","status":{"verify":"VERIFIED","rollback":"ROLLED_BACK","status":"DEPLOYED"}[r["action"]]}))\n')
        profiles=self.root/'profiles.json';profiles.write_text(json.dumps({'test':{'repositoryRef':body['repositoryRef'],'driver':[sys.executable,str(driver)]}}))
        body.update(profile='test',action='verify',requestId='verify-test')
        with patch.dict(os.environ,{'NEXTDEVELOPER_RELEASE_PROFILES':str(profiles)}):
            body['profileDigest']=delivery.describe(body['repositoryRef'],'test')['profileDigest']
            self.assertEqual(delivery.release(body)['commitSha'],body['finalCommitSha'])
            body['action']='rollback'
            with patch.object(delivery,'import_candidate',side_effect=AssertionError('Recovery must not need GitHub')):
                self.assertEqual(delivery.release(body)['status'],'ROLLED_BACK')
            body['action']='verify'
            driver.write_text('print("{}")\n')
            with self.assertRaises(PermissionError):delivery.release(body)
            body['profileDigest']=delivery.describe(body['repositoryRef'],'test')['profileDigest']
            with self.assertRaises(PermissionError):delivery.release(body)
            body['profile']='other'
            with self.assertRaises(PermissionError):delivery.release(body)

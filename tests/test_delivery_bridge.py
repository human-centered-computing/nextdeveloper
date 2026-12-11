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
    def test_scoped_project_preserves_siblings_and_supports_new_application(self):
        (self.repo/'other-product.bin').write_bytes(b'\0'*10000)
        git(self.repo,'add','.');git(self.repo,'commit','-qm','existing sibling product');git(self.repo,'push','-q','origin','main')
        base=git(self.repo,'rev-parse','HEAD')
        source=delivery.scoped_source('human-centered-computing/example-product',base,'NewApplication')
        self.assertEqual(source['files'],[])
        candidate=delivery.candidate({'repositoryRef':'human-centered-computing/example-product','baseCommitSha':base,
            'workspacePath':'NewApplication','branchName':'nd/scoped-candidate','files':[
            {'path':'src/app.py','content':'def add(a,b): return a+b\n'},
            {'path':'tests/test_app.py','content':'import unittest\n'}]})
        candidate.update(repositoryRef='human-centered-computing/example-product',branchName='nd/scoped-candidate')
        published=delivery.publish(candidate)
        self.assertEqual(published['pushedCommitSha'],candidate['finalCommitSha'])
        self.assertEqual(git(self.remote,'show',candidate['finalCommitSha']+':README.md'),'Original source')
        self.assertEqual(git(self.remote,'rev-parse',candidate['finalCommitSha']+':other-product.bin'),git(self.remote,'rev-parse',base+':other-product.bin'))
        self.assertFalse(any('other-product' in entry['path'] for entry in source['files']))
    def test_nextcode_never_falls_back_to_public_github(self):
        for configured in ('', 'ssh://git@github.com/human-centered-computing/nextcode.git',
                           'ssh://git@ssh.github.com/human-centered-computing/nextcode.git'):
            with self.subTest(configured=configured), patch.dict(os.environ, {
                'NEXTDEVELOPER_NEXTCODE_LOCAL_URL': configured
            }), patch.object(delivery, 'git') as invoked:
                with self.assertRaises(PermissionError):
                    delivery.scoped_source('Human-Centered-Computing/NextCode',
                                           self.base, 'SyntheticProject')
                with self.assertRaises(PermissionError):
                    delivery.publish({'repositoryRef':'human-centered-computing/nextcode',
                                      'branchName':'nd/project-local',
                                      'workspacePath':'SyntheticProject'})
                invoked.assert_not_called()

    def test_local_save_endpoint_rejects_any_other_repository_before_writes(self):
        with patch.object(delivery, 'publish') as called:
            with self.assertRaises(PermissionError):
                delivery.save_nextcode({'repositoryRef':'human-centered-computing/example-product'})
            called.assert_not_called()

    def test_nextproject_slice_is_saved_locally_and_only_prepares_github_handoff(self):
        project = 'SyntheticProject'
        branch = 'nd/project-local'
        repo = 'human-centered-computing/nextcode'
        origin = 'ssh://git@127.0.0.1:2224/human-centered-computing/nextcode.git'
        with patch.dict(os.environ, {'NEXTDEVELOPER_NEXTCODE_LOCAL_URL':origin,
              'NEXTDEVELOPER_NEXTCODE_SSH_KEY':'synthetic-key',
              'NEXTDEVELOPER_NEXTCODE_KNOWN_HOSTS':'synthetic-hosts'}):
            original = delivery.scoped_source(repo, self.base, project)
            self.assertEqual(original['files'], [])
            body = delivery.candidate({'repositoryRef':repo, 'baseCommitSha':original['sourceRevision'],
                'workspacePath':original['workspacePath'], 'branchName':branch,
                'files':[{'path':'src/app.py','content':'def health(): return True\n'},
                         {'path':'tests/test_app.py','content':'import unittest\n'}]})
            body.update(repositoryRef=repo, branchName=branch)
            with patch.object(delivery.gh, 'check_gh_cli_authenticated',
                              side_effect=AssertionError('No GitHub PR action for local NextCode')):
                receipt = delivery.save_nextcode(body)
                self.assertEqual(delivery.save_nextcode(body)['nextCodeHandoff'], receipt['nextCodeHandoff'])
            handoff = receipt['nextCodeHandoff']
            self.assertEqual(receipt['storageBackend'], 'LOCAL_NEXTCODE')
            self.assertTrue(receipt['githubSyncPending'])
            self.assertEqual(receipt['pullRequestUrl'], '')
            self.assertEqual(receipt['comparePrUrl'], '')
            self.assertEqual(handoff['status'], 'AWAITING_GITHUB_APPROVAL')
            self.assertEqual(handoff['workspacePath'], project)
            self.assertEqual(handoff['finalCommitSha'], body['finalCommitSha'])
            self.assertRegex(handoff['materialDigest'], r'^[0-9a-f]{64}$')
            self.assertNotIn('actorId', handoff)
            self.assertNotIn('files', handoff)
            self.assertEqual(git(self.remote, 'rev-parse', 'refs/heads/'+branch), body['finalCommitSha'])
            self.assertEqual(git(self.remote, 'rev-parse', 'main'), self.base)

    def test_application_path_cannot_traverse_or_use_symlink(self):
        with self.assertRaises(ValueError):delivery.workspace_path('../outside')
        (self.repo/'linked-app').symlink_to('../outside')
        git(self.repo,'add','.');git(self.repo,'commit','-qm','symlink');git(self.repo,'push','-q','origin','main')
        with self.assertRaises(PermissionError):delivery.scoped_source('human-centered-computing/example-product',git(self.repo,'rev-parse','HEAD'),'linked-app')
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

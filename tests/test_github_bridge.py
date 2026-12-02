import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import github_bridge  # noqa: E402


class GitHubBridgeValidationTests(unittest.TestCase):
    def test_canonical_12_roles_map_to_hcc_org_repos(self):
        self.assertEqual(len(github_bridge.CANONICAL_ROLE_WORKSPACES), 12)
        roles = [entry["role"] for entry in github_bridge.CANONICAL_ROLE_WORKSPACES]
        self.assertEqual(
            roles[:7],
            [
                "ORCHESTRATOR",
                "ANALYST",
                "HUMAN_CENTERED_TRANSFORMATION_ARCHITECT",
                "OPEN_SOURCE_SPECIALIST",
                "ARCHITECT",
                "UX_UI_DESIGNER",
                "DEVELOPER",
            ],
        )
        for entry in github_bridge.CANONICAL_ROLE_WORKSPACES:
            safe = github_bridge.validate_repo_ref(entry["repositoryRef"])
            self.assertTrue(safe.startswith("human-centered-computing/"))

    def test_rejects_external_orgs_and_invalid_repo_names(self):
        with self.assertRaises(ValueError):
            github_bridge.validate_repo_ref("other-org/repo")
        with self.assertRaises(ValueError):
            github_bridge.validate_repo_ref("human-centered-computing/../evil")
        with self.assertRaises(ValueError):
            github_bridge.validate_repo_ref("just-a-name")

    def test_enforces_isolated_nd_feature_branches_only(self):
        self.assertEqual(
            github_bridge.validate_feature_branch("nd/task-123-run-abc"),
            "nd/task-123-run-abc",
        )
        for forbidden in ("main", "master", "release/v1", "nd/../main", "feature/foo"):
            with self.assertRaises(ValueError):
                github_bridge.validate_feature_branch(forbidden)

    def test_rejects_secret_files_and_path_traversal(self):
        self.assertEqual(github_bridge.validate_rel_path("src/scheduler.py"), "src/scheduler.py")
        self.assertEqual(github_bridge.validate_rel_path(".env.example"), ".env.example")
        for bad in ("../escape.py", "/etc/passwd", ".git/config", ".env", "secrets.key", "id_rsa"):
            with self.assertRaises(ValueError):
                github_bridge.validate_rel_path(bad)


if __name__ == "__main__":
    unittest.main()

class LocalNextCodeTests(unittest.TestCase):
    def test_local_routing_is_explicit_and_only_applies_to_nextcode(self):
        from unittest.mock import patch
        with patch.dict('os.environ', {
            'NEXTDEVELOPER_NEXTCODE_LOCAL_URL': 'ssh://git@127.0.0.1:2224/human-centered-computing/nextcode.git',
            'NEXTDEVELOPER_NEXTCODE_SSH_KEY': '/tmp/key with spaces',
            'NEXTDEVELOPER_NEXTCODE_KNOWN_HOSTS': '/tmp/known_hosts',
        }):
            self.assertTrue(github_bridge._ssh_url('human-centered-computing/nextcode').startswith('ssh://'))
            self.assertEqual(github_bridge._ssh_url('human-centered-computing/nextroadmap'), 'git@github.com:human-centered-computing/nextroadmap.git')
            env = github_bridge._git_env('human-centered-computing/nextcode')
            self.assertIn('StrictHostKeyChecking=yes', env['GIT_SSH_COMMAND'])
            self.assertNotIn('/tmp/key', github_bridge._git_env('human-centered-computing/nextroadmap')['GIT_SSH_COMMAND'])
        with patch.dict('os.environ', {'NEXTDEVELOPER_NEXTCODE_LOCAL_URL': 'https://user:password@example.invalid/repo'}):
            with self.assertRaises(ValueError):
                github_bridge._ssh_url('human-centered-computing/nextcode')

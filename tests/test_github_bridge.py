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

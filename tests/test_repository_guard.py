import importlib.util
from pathlib import Path
import subprocess
import tempfile
import unittest

MODULE = Path(__file__).resolve().parents[1] / "security/checks/repository_guard.py"
spec = importlib.util.spec_from_file_location("repository_guard", MODULE)
guard = importlib.util.module_from_spec(spec)
spec.loader.exec_module(guard)


class RepositoryGuardTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo = Path(self.temp.name)
        self.git("init", "-q")
        self.git("config", "user.name", "Test Fixture")
        self.git("config", "user.email", "fixture@example.invalid")

    def git(self, *args):
        return subprocess.check_output(["git", "-C", str(self.repo), *args])

    def commit(self):
        self.git("add", "-A")
        self.git("commit", "-qm", "fixture")
        return self.git("rev-parse", "HEAD").decode().strip()

    def write(self, name, body):
        path = self.repo / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(body)

    def test_clean_and_template(self):
        self.write("README.md", "A safe document.")
        self.write(".env.example", "URL=https://example.invalid")
        self.assertEqual("passed", guard.scan(str(self.repo), self.commit())["status"])

    def test_restricted_paths(self):
        self.write("config/.env", "placeholder")
        self.assertIn("restricted-filename", [x["rule"] for x in guard.scan(str(self.repo), self.commit())["findings"]])

    def test_pattern_in_template_still_fails(self):
        secret = "gh" + "p_" + "X" * 36
        self.write(".env.example", secret)
        result = guard.scan(str(self.repo), self.commit())
        self.assertEqual("failed", result["status"])
        self.assertNotIn(secret, str(result))
        self.assertEqual("github-token-pattern", result["findings"][0]["rule"])

    def test_key_header(self):
        self.write("data.txt", "-----BEGIN " + "PRIVATE KEY-----")
        self.assertEqual("private-key-header", guard.scan(str(self.repo), self.commit())["findings"][0]["rule"])

    def test_symlink_and_lfs_require_review(self):
        (self.repo / "outside").symlink_to("/dev/null")
        self.write("model.bin", "version https://git-lfs.github.com/spec/v1\noid sha256:" + "0" * 64 + "\nsize 100\n")
        rules = {x["rule"] for x in guard.scan(str(self.repo), self.commit())["findings"]}
        self.assertEqual({"manual-review-special-entry", "manual-review-lfs-object"}, rules)

    def test_secret_in_filename_redacted(self):
        secret = "gh" + "p_" + "A" * 36
        self.write(secret + ".txt", "clean")
        result = guard.scan(str(self.repo), self.commit())
        self.assertEqual("failed", result["status"])
        self.assertNotIn(secret, str(result))

    def test_reject_unresolved_ref(self):
        with self.assertRaises(ValueError):
            guard.scan(str(self.repo), "HEAD")

    def test_exact_committed_snapshot(self):
        self.write("README.md", "clean")
        revision = self.commit()
        self.write(".env", "uncommitted")
        self.assertEqual("passed", guard.scan(str(self.repo), revision)["status"])

    def test_missing_commit_fails_closed(self):
        with self.assertRaises(subprocess.SubprocessError):
            guard.scan(str(self.repo), "0" * 40)

if __name__ == "__main__":
    unittest.main()

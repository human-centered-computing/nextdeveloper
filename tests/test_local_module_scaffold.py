"""Offline, network-free acceptance of a caller-chosen local scaffold scope."""
import hashlib
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

path = Path(__file__).resolve().parents[1] / "scripts/local_module_scaffold.py"
spec = importlib.util.spec_from_file_location("scaffold", path)
scaffold = importlib.util.module_from_spec(spec)
spec.loader.exec_module(scaffold)


class ModuleScaffoldTest(unittest.TestCase):
    def test_plan_is_stable_and_does_not_claim_actions(self):
        with patch.object(scaffold.os, "open", side_effect=AssertionError("Filesystem not allowed in plan")):
            first = scaffold.plan("next-draft")
            self.assertEqual(first, scaffold.plan("next-draft"))
        self.assertEqual(len(first["files"]), 4)
        for claim in ("workspaceUpdated", "testsRun", "installed", "nextCodeLinked",
                      "githubLinked", "publicationAuthorized"):
            self.assertFalse(first[claim])

    def test_new_scope_has_exact_templates_and_matching_manifest(self):
        with tempfile.TemporaryDirectory() as hold:
            root = Path(hold).resolve()
            with scaffold.physical_directory(str(root)) as fd:
                receipt = scaffold.create(fd, "next-draft")
            location = root / "next-draft"
            self.assertTrue(receipt["workspaceUpdated"])
            self.assertFalse(receipt["testsRun"])
            self.assertFalse((location / ".git").exists())
            self.assertEqual({f.name for f in location.iterdir()}, set(receipt["files"]))
            self.assertEqual(
                {f.name: hashlib.sha256(f.read_bytes()).hexdigest() for f in location.iterdir()},
                receipt["files"],
            )
            self.assertFalse(json.loads((location / "module.json").read_text())["publicationAuthorized"])

    def test_existing_directory_or_symlink_is_never_reused(self):
        with tempfile.TemporaryDirectory() as hold:
            root = Path(hold).resolve()
            (root / "real").mkdir()
            (root / "real" / "marker").write_text("preserve")
            (root / "link").symlink_to(root / "real", target_is_directory=True)
            with scaffold.physical_directory(str(root)) as fd:
                for occupied in ("real", "link"):
                    with self.subTest(occupied=occupied), self.assertRaises(FileExistsError):
                        scaffold.create(fd, occupied)
            for selected in (root / "link", root / "link" / "marker"):
                with self.subTest(selected=selected), self.assertRaises(OSError):
                    with scaffold.physical_directory(str(selected)):
                        self.fail("Symlink traversal was allowed")
            self.assertEqual((root / "real" / "marker").read_text(), "preserve")
            self.assertEqual(list((root / "real").iterdir()), [root / "real" / "marker"])

    def test_slug_and_parent_reject_traversal_and_path_arguments(self):
        for slug in ("../outside", "a/b", "-danger", "https://example.invalid", "A", "a" * 41, "."):
            with self.subTest(slug=slug), self.assertRaises(ValueError):
                scaffold.plan(slug)
        for selected in ("a/b", "/", "/private/tmp/a/..", "//private/tmp"):
            with self.subTest(selected=selected), self.assertRaises(ValueError):
                with scaffold.physical_directory(selected):
                    self.fail("Unsafe parent was opened")

    def test_other_writers_cannot_share_the_initial_parent(self):
        with tempfile.TemporaryDirectory() as hold:
            root = Path(hold).resolve()
            root.chmod(0o770)
            with scaffold.physical_directory(str(root)) as fd, self.assertRaises(PermissionError):
                scaffold.create(fd, "next-draft")
            self.assertEqual(list(root.iterdir()), [])

    def test_partial_create_fails_closed_without_overwrite_or_cleanup(self):
        with tempfile.TemporaryDirectory() as hold:
            root = Path(hold).resolve()
            real_open = scaffold.os.open

            def fail_file(path, flags, *args, **kwargs):
                if path == "module.py":
                    raise OSError("synthetic write failure")
                return real_open(path, flags, *args, **kwargs)

            with scaffold.physical_directory(str(root)) as fd:
                with patch.object(scaffold.os, "open", side_effect=fail_file):
                    with self.assertRaises(OSError):
                        scaffold.create(fd, "next-partial")
                with self.assertRaises(FileExistsError):
                    scaffold.create(fd, "next-partial")
            self.assertTrue((root / "next-partial" / "README.md").exists())
            self.assertFalse((root / "next-partial" / "module.py").exists())


if __name__ == "__main__":
    unittest.main()

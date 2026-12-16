import importlib.util
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
LAUNCHER = ROOT / "docs/setup/nextdeveloper-setup.py"
SPEC = importlib.util.spec_from_file_location("nextdeveloper_setup", LAUNCHER)
setup = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(setup)


class DesktopSetupTests(unittest.TestCase):
    def test_multiple_targets_share_defaults_and_dependencies_once(self):
        data = setup.load_catalog()
        plan = setup.build_plan(data, ["nextdeveloper", "nextai", "nextdeveloper"])
        self.assertEqual(plan["selected"], ["nextdeveloper", "nextai"])
        order = plan["desktopInstallOrder"]
        self.assertEqual(len(order), len(set(order)))
        self.assertTrue(set(data["defaults"]) <= set(order))
        self.assertLess(order.index("nextid"), order.index("nextdeveloper"))
        self.assertFalse(plan["fullModuleInstallVerified"])
        self.assertEqual(plan["nextDeveloperUrl"], "http://nextlife.localhost/nextdeveloper")

    def test_studio_is_installed_in_the_plan_even_when_another_module_is_selected(self):
        data = setup.load_catalog()
        plan = setup.build_plan(data, ["nextai"])
        self.assertIn("nextdeveloper", plan["requiredWorkspaceModules"])
        self.assertNotIn("nextdeveloper", plan["relatedModules"])
        order = plan["desktopInstallOrder"]
        self.assertLess(order.index("postgresql"), order.index("nextid"))
        self.assertLess(order.index("nextid"), order.index("nextlife"))
        self.assertLess(order.index("nextai"), order.index("nextdeveloper"))

    def test_catalog_only_target_does_not_enter_reviewed_install_order(self):
        data=setup.load_catalog()
        proposed=next(m for m in data["targets"] if m not in data["requirements"])
        plan=setup.build_plan(data,[proposed])
        self.assertIn(proposed,plan["dependencyReviewPending"])
        self.assertNotIn(proposed,plan["desktopInstallOrder"])
        self.assertIn("nextdeveloper",plan["desktopInstallOrder"])

    def test_reviewed_target_with_unreviewed_transitive_dependency_remains_pending(self):
        data = {
            "defaults": ["nextid"],
            "targets": ["nextdeveloper", "nextpending", "nextnotify"],
            "requirements": {"nextid": [], "nextdeveloper": ["nextpending", "nextnotify"], "nextnotify": []},
        }
        plan = setup.build_plan(data, ["nextdeveloper"])
        self.assertEqual(plan["selected"], ["nextdeveloper"])
        self.assertEqual(plan["desktopInstallOrder"], ["nextid", "nextnotify"])
        self.assertEqual(plan["dependencyReviewPending"], ["nextpending", "nextdeveloper"])
        self.assertNotIn("nextdeveloper", plan["pendingModuleInstall"])
        self.assertFalse(plan["fullModuleInstallVerified"])

    def test_new_module_intent_never_claims_install_or_uses_unknown_dependencies(self):
        data=setup.load_catalog()
        plan=setup.build_plan(data, [], "nextexample")
        self.assertEqual(plan["newModuleIntent"], "nextexample")
        self.assertIn("nextexample",plan["dependencyReviewPending"])
        self.assertNotIn("nextexample",plan["desktopInstallOrder"])
        self.assertFalse(plan["fullModuleInstallVerified"])
        with self.assertRaises(ValueError):
            setup.build_plan(data, [], "nextai")

    def test_cyclic_dependencies_fail_closed(self):
        data = {
            "defaults": ["nextid"],
            "targets": ["nextai", "nextshield"],
            "requirements": {"nextai": ["nextshield"], "nextshield": ["nextai"]},
        }
        with self.assertRaisesRegex(ValueError, "cycle"):
            setup.build_plan(data, ["nextai"])

    def test_unapproved_module_never_runs_process(self):
        result = subprocess.run([sys.executable, str(LAUNCHER), "--module", "nextai;open-anything"], text=True, capture_output=True)
        self.assertEqual(result.returncode, 2)
        self.assertIn("Select one or more modules", result.stderr)

    def test_selected_install_fails_without_docker_or_side_effect(self):
        with tempfile.TemporaryDirectory() as tmp:
            result = subprocess.run([sys.executable, str(LAUNCHER), "--module", "nextdeveloper", "--install-selected"],
                                    cwd=tmp, text=True, capture_output=True, env={**os.environ, "PATH": ""})
            self.assertEqual(result.returncode, 2)
            self.assertIn("No reviewed desktop release", result.stderr)
            self.assertEqual(list(Path(tmp).iterdir()), [])


if __name__ == "__main__":
    unittest.main()

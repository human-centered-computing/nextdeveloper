import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import docker_verifier  # noqa: E402


class DockerVerifierTests(unittest.TestCase):
    def test_detects_entrypoint_and_builds_pinned_hardened_dockerfile(self):
        ep = docker_verifier.detect_entrypoint(["README.md", "src/app.py", "tests/test_app.py"])
        self.assertEqual(ep, "src/app.py")
        df = docker_verifier.build_hardened_dockerfile(ep, has_web_server=True)
        self.assertIn(docker_verifier.PINNED_PYTHON_IMAGE, df)
        self.assertIn("USER appuser", df)
        self.assertIn("HEALTHCHECK", df)
        self.assertIn('ENTRYPOINT ["python3", "/app/src/app.py"]', df)

    def test_wrapper_fallback_when_no_http_server_present(self):
        df = docker_verifier.build_hardened_dockerfile("src/scheduler.py", has_web_server=False)
        self.assertIn("_nd_health_wrapper.py", df)
        wrapper = docker_verifier.build_health_wrapper_script("proj-123", "src/scheduler.py")
        self.assertIn("nextLifeCompatible", wrapper)


if __name__ == "__main__":
    unittest.main()

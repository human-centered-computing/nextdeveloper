import json
import os
import sys
import threading
import unittest
import urllib.error
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path

RUNNER_DIR = Path(__file__).resolve().parents[1] / "runner"
sys.path.insert(0, str(RUNNER_DIR))

import test_runner  # noqa: E402


class TestRunnerServiceTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), test_runner.make_handler())
        cls.port = cls.server.server_address[1]
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls) -> None:
        cls.server.shutdown()
        cls.server.server_close()

    def _req(self, method: str, path: str, body: dict | None = None):
        data = json.dumps(body).encode("utf-8") if body is not None else None
        headers = {"Content-Type": "application/json"} if data is not None else {}
        req = urllib.request.Request(
            f"http://127.0.0.1:{self.port}{path}", data=data, headers=headers, method=method
        )
        try:
            with urllib.request.urlopen(req, timeout=15) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            return err.code, json.loads(err.read().decode("utf-8"))

    def test_health_reports_credential_free_runner(self) -> None:
        code, data = self._req("GET", "/health")
        self.assertEqual(code, 200)
        self.assertEqual(data["status"], "UP")
        self.assertTrue(data["credentialFree"])

    def test_runs_python_unittest_with_scrubbed_environment(self) -> None:
        os.environ["SUPER_SECRET_SENTINEL"] = "must-not-leak-to-runner-child"
        try:
            code, data = self._req(
                "POST",
                "/v1/run-tests",
                {
                    "testCommand": test_runner.CMD_PYTHON_UNITTEST,
                    "files": [
                        {"path": "src/calc.py", "content": "def add(a, b):\n    return a + b\n"},
                        {
                            "path": "tests/test_calc.py",
                            "content": (
                                "import os, unittest\n"
                                "from src.calc import add\n"
                                "class CalcTests(unittest.TestCase):\n"
                                "    def test_add(self):\n"
                                "        self.assertEqual(add(2, 3), 5)\n"
                                "    def test_no_parent_secrets(self):\n"
                                "        self.assertNotIn('SUPER_SECRET_SENTINEL', os.environ)\n"
                            ),
                        },
                    ],
                },
            )
            self.assertEqual(code, 200)
            self.assertTrue(data["passed"])
            self.assertEqual(data["exitCode"], 0)
            self.assertIn("OK", data["output"])
        finally:
            os.environ.pop("SUPER_SECRET_SENTINEL", None)

    def test_reports_failing_unittest_cleanly(self) -> None:
        code, data = self._req(
            "POST",
            "/v1/run-tests",
            {
                "testCommand": test_runner.CMD_PYTHON_UNITTEST,
                "files": [
                    {
                        "path": "tests/test_fail.py",
                        "content": (
                            "import unittest\n"
                            "class FailTests(unittest.TestCase):\n"
                            "    def test_fail(self):\n"
                            "        self.assertEqual(1, 2)\n"
                        ),
                    }
                ],
            },
        )
        self.assertEqual(code, 200)
        self.assertFalse(data["passed"])
        self.assertNotEqual(data["exitCode"], 0)

    def test_rejects_path_traversal_blocked_files_and_arbitrary_commands(self) -> None:
        code1, _ = self._req(
            "POST",
            "/v1/run-tests",
            {
                "testCommand": "python3 -c 'print(1)'",
                "files": [{"path": "README.md", "content": "hi"}],
            },
        )
        self.assertEqual(code1, 400)

        code2, _ = self._req(
            "POST",
            "/v1/run-tests",
            {
                "testCommand": test_runner.CMD_PYTHON_UNITTEST,
                "files": [{"path": "../escape.py", "content": "x = 1"}],
            },
        )
        self.assertEqual(code2, 400)

        code3, _ = self._req(
            "POST",
            "/v1/run-tests",
            {
                "testCommand": test_runner.CMD_PYTHON_UNITTEST,
                "files": [{"path": ".env", "content": "SECRET=1"}],
            },
        )
        self.assertEqual(code3, 400)


if __name__ == "__main__":
    unittest.main()

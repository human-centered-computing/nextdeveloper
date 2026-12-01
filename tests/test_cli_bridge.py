import json
import sys
import threading
import unittest
import urllib.error
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import cli_bridge  # noqa: E402


class CliBridgeTests(unittest.TestCase):
    def setUp(self):
        self.token = "synthetic-bridge-test-token-123456"

        def fake_prober():
            return {
                "codex-cli": {"installed": True, "authenticated": True, "version": "codex-cli 0.172.0", "note": "Logged in"},
                "gemini-cli": {"installed": True, "authenticated": False, "version": "0.71.1", "note": "Not signed in"},
            }

        def fake_executor(provider_id, prompt, role, timeout_s):
            if provider_id not in ("codex-cli", "gemini-cli"):
                raise ValueError("Unsupported CLI provider")
            if provider_id == "gemini-cli":
                raise RuntimeError("Provider 'gemini-cli' unavailable: Not signed in")
            return {
                "providerId": provider_id,
                "modelVersion": "codex-cli 0.172.0",
                "output": f"Mock CLI reply for {role}: {prompt[:40]}",
                "durationMs": 42,
            }

        handler = cli_bridge.make_handler(self.token, executor=fake_executor, prober=fake_prober)
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), handler)
        self.port = self.server.server_address[1]
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()

    def _request(self, method, path, body=None, token=None):
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        data = json.dumps(body).encode("utf-8") if body is not None else None
        req = urllib.request.Request(f"http://127.0.0.1:{self.port}{path}", data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=5) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            return err.code, json.loads(err.read().decode("utf-8"))

    def test_structured_output_is_preserved_or_explicitly_rejected(self):
        output = '{"files":[]}' + " " * 2000
        self.assertEqual(output, cli_bridge._require_complete_output(output))
        with self.assertRaises(RuntimeError):
            cli_bridge._require_complete_output("x" * (cli_bridge.MAX_OUTPUT_CHARS + 1))

    def test_health_exposes_provider_status_without_secrets(self):
        code, data = self._request("GET", "/health")
        self.assertEqual(code, 200)
        self.assertEqual(data["status"], "UP")
        self.assertTrue(data["providers"]["codex-cli"]["authenticated"])
        self.assertFalse(data["providers"]["gemini-cli"]["authenticated"])

    def test_execute_rejects_missing_or_wrong_token(self):
        code, _ = self._request("POST", "/v1/execute", {"providerId": "codex-cli", "prompt": "hi"})
        self.assertEqual(code, 401)
        code2, _ = self._request("POST", "/v1/execute", {"providerId": "codex-cli", "prompt": "hi"}, token="wrong")
        self.assertEqual(code2, 401)

    def test_execute_allows_authenticated_codex_and_fails_closed_for_unauthenticated_gemini(self):
        code, data = self._request(
            "POST",
            "/v1/execute",
            {"providerId": "codex-cli", "role": "DEVELOPER", "prompt": "Draft status script"},
            token=self.token,
        )
        self.assertEqual(code, 200)
        self.assertEqual(data["providerId"], "codex-cli")
        self.assertIn("DEVELOPER", data["output"])

        code_g, err_g = self._request(
            "POST",
            "/v1/execute",
            {"providerId": "gemini-cli", "role": "TEST_SPECIALIST", "prompt": "Review diff"},
            token=self.token,
        )
        self.assertEqual(code_g, 503)
        self.assertIn("unavailable", err_g["error"])

    def test_execute_rejects_unknown_provider(self):
        code, _ = self._request(
            "POST",
            "/v1/execute",
            {"providerId": "bash-shell", "prompt": "rm -rf /"},
            token=self.token,
        )
        self.assertEqual(code, 400)


if __name__ == "__main__":
    unittest.main()

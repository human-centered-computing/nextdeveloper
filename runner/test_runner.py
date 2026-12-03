#!/usr/bin/env python3
"""
Credential-free, network-isolated test runner service for NextDeveloper.

Security boundaries:
- Intended to run on an internal-only Docker network (no internet, no ingress, no DB, no host bridge)
  with read_only rootfs, cap_drop: ALL, no-new-privileges, pids/memory limits, and ZERO secrets in env.
- Executes ONLY strictly allowlisted test commands via argv arrays (never shell=True).
- Writes validated relative files to an ephemeral temporary directory under /tmp, runs with a scrubbed
  minimal environment, enforces a strict timeout and output bound, and cleans up immediately.
"""
from __future__ import annotations

import json
import os
import posixpath
import subprocess
import sys
import tempfile
import time
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

CMD_PYTHON_UNITTEST = "python3 -m unittest discover -s tests -v"
CMD_SH_TESTS = "sh tests/run_tests.sh"

ALLOWLISTED_COMMANDS: dict[str, list[str]] = {
    CMD_PYTHON_UNITTEST: [sys.executable, "-m", "unittest", "discover", "-s", "tests", "-v"],
    CMD_SH_TESTS: ["sh", "tests/run_tests.sh"],
}

MAX_FILES = 200
MAX_SINGLE_FILE_BYTES = 64 * 1024
MAX_TOTAL_BYTES = 256 * 1024
MAX_BODY_BYTES = 512 * 1024
MAX_OUTPUT_CHARS = 16_000
DEFAULT_TIMEOUT_SECONDS = 20
MAX_TIMEOUT_SECONDS = 25

ALLOWED_ENV_TEMPLATES = {".env.example", ".env.sample", ".env.template"}
BLOCKED_FILENAMES = {
    "id_rsa", "id_ed25519", "id_ecdsa", "credentials.json", ".npmrc", ".netrc", ".pypirc",
}
BLOCKED_SUFFIXES = (".key", ".p12", ".pfx", ".jks", ".kdbx")


def validate_relative_path(raw_path: str) -> str:
    if not raw_path or not raw_path.strip():
        raise ValueError("Empty file path")
    trimmed = raw_path.strip()
    if trimmed.startswith("/") or "\\" in trimmed or "\x00" in trimmed or ":" in trimmed:
        raise ValueError(f"Unsafe file path: {raw_path}")
    norm = posixpath.normpath(trimmed)
    if norm in ("", ".", "..") or norm.startswith("../") or "/../" in norm:
        raise ValueError(f"Path traversal rejected: {raw_path}")
    parts = norm.split("/")
    if any(p in ("", ".", "..", ".git") for p in parts):
        raise ValueError(f"Forbidden path segment: {raw_path}")
    lower_name = parts[-1].lower()
    if lower_name not in ALLOWED_ENV_TEMPLATES:
        if lower_name == ".env" or lower_name.startswith(".env.") or lower_name in BLOCKED_FILENAMES:
            raise ValueError(f"Blocked secret filename: {raw_path}")
        if any(lower_name.endswith(sfx) for sfx in BLOCKED_SUFFIXES):
            raise ValueError(f"Blocked key/certificate suffix: {raw_path}")
    return norm


def run_isolated_tests(
    test_command: str,
    files: list[dict[str, Any]],
    timeout_seconds: int = DEFAULT_TIMEOUT_SECONDS,
) -> dict[str, Any]:
    cmd_key = (test_command or "").strip()
    if cmd_key not in ALLOWLISTED_COMMANDS:
        raise ValueError(f"Disallowed test command: {cmd_key}")
    if not isinstance(files, list) or not files or len(files) > MAX_FILES:
        raise ValueError(f"files must be a non-empty list of at most {MAX_FILES} entries")

    validated: list[tuple[str, str]] = []
    total_bytes = 0
    for item in files:
        if not isinstance(item, dict):
            raise ValueError("Each file entry must be an object")
        safe_path = validate_relative_path(str(item.get("path", "")))
        content = item.get("content")
        if not isinstance(content, str):
            raise ValueError(f"Missing string content for {safe_path}")
        size = len(content.encode("utf-8"))
        if size > MAX_SINGLE_FILE_BYTES or (total_bytes + size) > MAX_TOTAL_BYTES:
            raise ValueError("Generated file bundle exceeded size ceilings")
        total_bytes += size
        validated.append((safe_path, content))

    bounded_timeout = max(5, min(int(timeout_seconds or DEFAULT_TIMEOUT_SECONDS), MAX_TIMEOUT_SECONDS))
    started = time.time()

    with tempfile.TemporaryDirectory(prefix="nd-test-run-") as tmpdir:
        root = Path(tmpdir).resolve()
        for rel_path, content in validated:
            target = (root / rel_path).resolve()
            if not str(target).startswith(str(root) + os.sep):
                raise ValueError(f"Resolved path escaped temp workspace: {rel_path}")
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(content, encoding="utf-8")

        scrubbed_env = {
            "PATH": "/usr/local/bin:/usr/bin:/bin",
            "PYTHONPATH": str(root),
            "PYTHONDONTWRITEBYTECODE": "1",
            "HOME": str(root),
            "TMPDIR": str(root),
        }
        try:
            proc = subprocess.run(
                ALLOWLISTED_COMMANDS[cmd_key],
                cwd=str(root),
                env=scrubbed_env,
                stdin=subprocess.DEVNULL,
                capture_output=True,
                text=True,
                timeout=bounded_timeout,
                check=False,
            )
            combined = ((proc.stdout or "") + "\n" + (proc.stderr or "")).strip()
            rc = proc.returncode
        except subprocess.TimeoutExpired as exc:
            out = exc.stdout.decode("utf-8", errors="replace") if isinstance(exc.stdout, bytes) else (exc.stdout or "")
            err = exc.stderr.decode("utf-8", errors="replace") if isinstance(exc.stderr, bytes) else (exc.stderr or "")
            combined = (out + "\n" + err + f"\nCommand timed out after {bounded_timeout}s").strip()
            rc = 124

        if len(combined) > MAX_OUTPUT_CHARS:
            combined = combined[:MAX_OUTPUT_CHARS] + "\n...[truncated]"

        return {
            "exitCode": rc,
            "passed": rc == 0,
            "testCommand": cmd_key,
            "output": combined,
            "durationMs": int((time.time() - started) * 1000),
        }


def make_handler(executor=run_isolated_tests):
    class RunnerHandler(BaseHTTPRequestHandler):
        def log_message(self, fmt: str, *args: Any) -> None:
            sys.stderr.write(f"[test-runner] {self.address_string()} - {fmt % args}\n")

        def _send_json(self, code: int, payload: dict[str, Any]) -> None:
            raw = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def do_GET(self) -> None:
            if self.path == "/health":
                self._send_json(
                    HTTPStatus.OK,
                    {
                        "status": "UP",
                        "service": "nextdeveloper-isolated-test-runner",
                        "credentialFree": True,
                        "allowlistedCommands": sorted(ALLOWLISTED_COMMANDS.keys()),
                    },
                )
                return
            self._send_json(HTTPStatus.NOT_FOUND, {"error": "not_found"})

        def do_POST(self) -> None:
            if self.path != "/v1/run-tests":
                self._send_json(HTTPStatus.NOT_FOUND, {"error": "not_found"})
                return
            try:
                length = int(self.headers.get("Content-Length", "0"))
                if length <= 0 or length > MAX_BODY_BYTES:
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": "invalid_payload_size"})
                    return
                body = json.loads(self.rfile.read(length).decode("utf-8"))
                test_cmd = str(body.get("testCommand", ""))
                files = body.get("files", [])
                timeout_s = int(body.get("timeoutSeconds", DEFAULT_TIMEOUT_SECONDS))
            except Exception as exc:
                self._send_json(HTTPStatus.BAD_REQUEST, {"error": f"invalid_json: {exc}"})
                return

            try:
                result = executor(test_cmd, files, timeout_s)
                self._send_json(HTTPStatus.OK, result)
            except ValueError as exc:
                self._send_json(HTTPStatus.BAD_REQUEST, {"error": str(exc)})
            except Exception as exc:
                self._send_json(HTTPStatus.INTERNAL_SERVER_ERROR, {"error": str(exc)})

    return RunnerHandler


def main() -> int:
    host = os.environ.get("RUNNER_BIND_HOST", "0.0.0.0")
    port = int(os.environ.get("RUNNER_PORT", "8090"))
    server = ThreadingHTTPServer((host, port), make_handler())
    sys.stderr.write(f"[test-runner] Listening on http://{host}:{port} (credential-free)\n")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

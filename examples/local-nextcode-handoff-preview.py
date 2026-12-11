#!/usr/bin/env python3
"""Synthetic, loopback-only preview of the NextDeveloper → NextCode bridge."""
from __future__ import annotations

import argparse
import os
import secrets
import subprocess
import sys
import tempfile
from html import escape
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from unittest.mock import patch
from urllib.parse import parse_qs

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import delivery_bridge as delivery

REPO = delivery.NEXTCODE
PROJECT = "SyntheticProject"
BRANCH = "nd/local-preview"
FIXTURE_URL = "ssh://git@127.0.0.1:2224/human-centered-computing/nextcode.git"


def git(root, *args):
    return subprocess.check_output(
        ["git", "-c", "core.hooksPath=/dev/null", "-C", str(root), *args],
        text=True, stderr=subprocess.PIPE, env={**os.environ, "GIT_CONFIG_GLOBAL": "/dev/null",
                                                "GIT_CONFIG_NOSYSTEM": "1"},
    ).strip()


def fixture(root):
    source = root / "source"
    remote = root / "nextcode.git"
    git(root, "init", "-q", "--bare", "-b", "main", str(remote))
    git(root, "init", "-q", "-b", "main", str(source))
    git(source, "config", "user.name", "NextDeveloper Synthetic Preview")
    git(source, "config", "user.email", "preview@example.invalid")
    (source / "README.md").write_text("Synthetic fixture for the NextCode handoff.\n")
    git(source, "add", "README.md")
    git(source, "commit", "-qm", "Synthetic baseline")
    base = git(source, "rev-parse", "HEAD")
    git(source, "push", "-q", str(remote), "HEAD:refs/heads/main")
    return remote, base


def handler(remote, base, port):
    token = secrets.token_urlsafe(32)
    state = {"opened": False, "receipt": None}

    def local_origin(repo):
        if repo != REPO:
            raise PermissionError("Synthetic preview never opens another repository")
        return str(remote)

    def refuse_github():
        raise AssertionError("GitHub authentication unexpectedly requested")

    def create_branch():
        with patch.object(delivery.gh, "_ssh_url", side_effect=local_origin), \
             patch.object(delivery.gh, "check_gh_cli_authenticated", side_effect=refuse_github), \
             patch.dict(os.environ, {"NEXTDEVELOPER_NEXTCODE_LOCAL_URL": FIXTURE_URL,
                                     "NEXTDEVELOPER_NEXTCODE_SSH_KEY": "fixture-unused",
                                     "NEXTDEVELOPER_NEXTCODE_KNOWN_HOSTS": "fixture-unused"}):
            source = delivery.scoped_source(REPO, base, PROJECT)
            proposal = delivery.candidate({
                "repositoryRef": REPO, "workspacePath": source["workspacePath"],
                "baseCommitSha": source["sourceRevision"], "branchName": BRANCH,
                "files": [{"path": "hello.py", "content": "def healthy(): return True\n"}],
            })
            receipt = delivery.publish({**proposal, "repositoryRef": REPO, "branchName": BRANCH})
        assert receipt["storageBackend"] == "LOCAL_NEXTCODE"
        assert receipt["githubSyncPending"] and not receipt["pullRequestUrl"]
        assert git(remote, "rev-parse", "main") == base
        assert git(remote, "rev-parse", BRANCH) == receipt["pushedCommitSha"]
        return receipt

    class Preview(BaseHTTPRequestHandler):
        def trusted_host(self):
            return self.headers.get("Host") in (f"127.0.0.1:{port}", f"localhost:{port}")

        def do_GET(self):
            if not self.trusted_host() or self.path != "/":
                self.send_error(404)
                return
            def button(action, title):
                return (f'<form method="post" action="/{action}"><input type="hidden" '
                        f'name="nonce" value="{token}"><button>{title}</button></form>')
            receipt = state["receipt"]
            if receipt:
                handoff = receipt["nextCodeHandoff"]
                content = (
                    '<p role="status"><strong>Yerel NextCode dalı doğrulandı.</strong></p>'
                    f'<dl><dt>Proje</dt><dd>{PROJECT}</dd><dt>Dal</dt><dd>{BRANCH}</dd>'
                    f'<dt>Commit</dt><dd><code>{escape(handoff["finalCommitSha"])}</code></dd>'
                    f'<dt>Teslim kaydı</dt><dd><code>{escape(handoff["materialDigest"])}</code></dd>'
                    '<dt>GitHub</dt><dd>Yayımlanmadı. Ayrı insan onayı gerekiyor.</dd></dl>'
                )
            elif state["opened"]:
                content = (f'<p role="status">Kurgusal proje açıldı: <strong>{PROJECT}</strong></p>'
                           + button("create-branch", "Yerel NextCode dalını oluştur"))
            else:
                content = button("open-project", "Kurgusal projeyi aç")
            page = (
                '<!doctype html><html lang="tr"><meta charset="utf-8">'
                '<meta name="viewport" content="width=device-width, initial-scale=1">'
                '<title>NextDeveloper · Yerel NextCode önizlemesi</title>'
                '<style>body{background:#f5f8fc;color:#192945;font:18px system-ui;margin:0}'
                'main{background:#fff;max-width:700px;margin:6vh auto;padding:2rem;border-radius:1rem}'
                'button{background:#174c9a;color:white;font:inherit;padding:.6rem 1.1rem;border:0;border-radius:.4rem}'
                'button:focus-visible{outline:3px solid #ce7010;outline-offset:4px}'
                'dt{font-weight:700;margin-top:.75rem}dd{overflow-wrap:anywhere;margin-left:0}</style>'
                '<main><h1>NextDeveloper → NextCode</h1><p>Yalıtılmış yerel önizleme. '
                'Proje ve depo kurgusal; çalışan NextLife’a ve GitHub’a yazılmaz.</p>'
                + content + '</main></html>'
            ).encode()
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(page)))
            self.end_headers()
            self.wfile.write(page)

        def do_POST(self):
            host = self.headers.get("Host", "")
            if (not self.trusted_host() or self.headers.get("Origin") not in (None, f"http://{host}")
                    or self.headers.get_content_type() != "application/x-www-form-urlencoded"
                    or not re_content_length(self.headers.get("Content-Length", ""))):
                self.send_error(403)
                return
            fields = parse_qs(self.rfile.read(int(self.headers["Content-Length"])).decode("ascii", errors="replace"))
            supplied = fields.get("nonce", [""])[0]
            if not supplied.isascii() or not secrets.compare_digest(supplied, token):
                self.send_error(403)
                return
            if self.path == "/open-project":
                state["opened"] = True
            elif self.path == "/create-branch" and state["opened"]:
                try:
                    if state["receipt"] is None:
                        state["receipt"] = create_branch()
                except Exception as exc:
                    print(f"Synthetic fixture error: {type(exc).__name__}", flush=True)
                    self.send_error(500, "Synthetic delivery failed; no external publication attempted")
                    return
            else:
                self.send_error(409)
                return
            self.send_response(303)
            self.send_header("Location", "/")
            self.end_headers()

    return Preview


def re_content_length(value):
    return value.isascii() and value.isdecimal() and len(value) <= 3 and 0 < int(value) <= 512


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=18732)
    args = parser.parse_args()
    if not 1024 <= args.port <= 65535:
        parser.error("choose a dedicated unprivileged port")
    with tempfile.TemporaryDirectory(prefix="nextcode-preview-") as workspace:
        remote, base = fixture(Path(workspace))
        with HTTPServer(("127.0.0.1", args.port), handler(remote, base, args.port)) as server:
            print(f"Synthetic NextCode preview: http://127.0.0.1:{args.port}/", flush=True)
            server.serve_forever()


if __name__ == "__main__":
    main()

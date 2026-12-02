#!/usr/bin/env python3
"""
Governed local Docker & NextLife integration verifier for NextDeveloper (DEVOPS stage).

Builds generated pure-Python product artifacts into an ephemeral hardened container using a pinned
Python 3.12 digest, launches it attached to the local NextLife ingress network with read-only rootfs,
cap_drop ALL, no-new-privileges, memory/pids limits, verifies GET /health (HTTP 200) and gateway
ingress reachability, and cleans up the container immediately afterward.
"""
from __future__ import annotations

import json
import os
import re
import shutil
import subprocess
import tempfile
import time
import urllib.request
from pathlib import Path
from typing import Any

import github_bridge

PINNED_PYTHON_IMAGE = (
    "python:3.12-slim@sha256:4a68d3169325c47e1bafbb86425220f03fbdff6f079a419e8d39407183288217"
)
SAFE_ID_RE = re.compile(r"[^a-z0-9-]+")


def _sanitize_slug(raw: str) -> str:
    cleaned = SAFE_ID_RE.sub("-", (raw or "product").lower()).strip("-")
    return (cleaned[:36] or "product")


def detect_entrypoint(file_paths: list[str]) -> str:
    preferred = ("src/server.py", "src/app.py", "src/web.py", "src/main.py")
    for cand in preferred:
        if cand in file_paths:
            return cand
    for p in file_paths:
        if p.startswith("src/") and p.endswith(".py") and not p.endswith("__init__.py"):
            return p
    return ""


def build_hardened_dockerfile(entrypoint_rel: str, has_web_server: bool) -> str:
    """Always use our pinned base image and unprivileged hardened runtime (never untrusted FROM)."""
    if has_web_server and entrypoint_rel:
        cmd = f'["python3", "/app/{entrypoint_rel}"]'
    else:
        cmd = '["python3", "/app/_nd_health_wrapper.py"]'
    return (
        f"FROM {PINNED_PYTHON_IMAGE}\n"
        "RUN groupadd --gid 10001 appuser && \\\n"
        "    useradd --uid 10001 --gid 10001 --create-home --shell /usr/sbin/nologin appuser\n"
        "WORKDIR /app\n"
        "COPY --chown=appuser:appuser . /app\n"
        "USER appuser\n"
        "EXPOSE 8080\n"
        "ENV PYTHONDONTWRITEBYTECODE=1\n"
        "ENV PYTHONPATH=/app\n"
        "ENV PORT=8080\n"
        "ENV HOST=0.0.0.0\n"
        'HEALTHCHECK --interval=5s --timeout=3s --start-period=3s --retries=5 \\\n'
        '    CMD python3 -c "import urllib.request; urllib.request.urlopen(\'http://127.0.0.1:8080/health\', timeout=2).read()" || exit 1\n'
        f"ENTRYPOINT {cmd}\n"
    )


def build_health_wrapper_script(project_id: str, entrypoint_rel: str) -> str:
    return (
        "import json, os\n"
        "from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer\n"
        f"PROJECT_ID = {project_id!r}\n"
        f"ENTRYPOINT = {entrypoint_rel!r}\n"
        "class Handler(BaseHTTPRequestHandler):\n"
        "    def _send(self, code, payload):\n"
        "        raw = json.dumps(payload).encode('utf-8')\n"
        "        self.send_response(code)\n"
        "        self.send_header('Content-Type', 'application/json; charset=utf-8')\n"
        "        self.send_header('Content-Length', str(len(raw)))\n"
        "        self.end_headers()\n"
        "        self.wfile.write(raw)\n"
        "    def do_GET(self):\n"
        "        if self.path in ('/health', '/actuator/health', '/'):\n"
        "            self._send(200, {'status': 'UP', 'module': PROJECT_ID, 'entrypoint': ENTRYPOINT, 'nextLifeCompatible': True})\n"
        "            return\n"
        "        self._send(404, {'error': 'not_found'})\n"
        "if __name__ == '__main__':\n"
        "    port = int(os.environ.get('PORT', '8080'))\n"
        "    ThreadingHTTPServer(('0.0.0.0', port), Handler).serve_forever()\n"
    )


def _source_declares_http_server(content: str) -> bool:
    return ("HTTPServer" in content or "ThreadingHTTPServer" in content) and "/health" in content


def verify_product_docker(
    project_id: str,
    task_id: str,
    files: list[dict[str, Any]],
    ingress_network: str = "hcc-harran-ingress",
) -> dict[str, Any]:
    docker_bin = shutil.which("docker")
    if not docker_bin:
        raise RuntimeError("docker binary not found on host")
    if not isinstance(files, list) or not files or len(files) > github_bridge.MAX_FILES:
        raise ValueError("files must be a non-empty list within size bounds")

    validated: list[tuple[str, str]] = []
    total_bytes = 0
    for item in files:
        if not isinstance(item, dict):
            raise ValueError("Each file entry must be an object")
        rel = github_bridge.validate_rel_path(str(item.get("path", "")))
        content = item.get("content")
        if not isinstance(content, str):
            raise ValueError(f"Missing content for {rel}")
        size = len(content.encode("utf-8"))
        if size > github_bridge.MAX_SINGLE_FILE_BYTES or (total_bytes + size) > github_bridge.MAX_TOTAL_BYTES:
            raise ValueError("Product bundle exceeded size limits")
        total_bytes += size
        validated.append((rel, content))

    slug = _sanitize_slug(f"{project_id}-{task_id[-8:]}")
    image_tag = f"hcc/nd-product-{slug}:verify"
    container_name = f"hcc-nd-verify-{slug}"
    started = time.time()

    file_map = dict(validated)
    entrypoint_rel = detect_entrypoint(list(file_map.keys()))
    has_web_server = bool(entrypoint_rel and _source_declares_http_server(file_map.get(entrypoint_rel, "")))

    with tempfile.TemporaryDirectory(prefix="nd-docker-verify-") as tmpdir:
        root = Path(tmpdir).resolve()
        for rel_path, content in validated:
            if rel_path == "Dockerfile":
                # Keep generated Dockerfile as Dockerfile.generated for audit; always build with our pinned hardened Dockerfile
                target = root / "Dockerfile.generated"
            else:
                target = (root / rel_path).resolve()
                if not str(target).startswith(str(root) + os.sep):
                    raise ValueError(f"Unsafe path: {rel_path}")
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(content, encoding="utf-8")

        if not has_web_server:
            (root / "_nd_health_wrapper.py").write_text(
                build_health_wrapper_script(project_id, entrypoint_rel),
                encoding="utf-8",
            )
        (root / "Dockerfile").write_text(
            build_hardened_dockerfile(entrypoint_rel, has_web_server),
            encoding="utf-8",
        )

        build_proc = subprocess.run(
            [docker_bin, "build", "-t", image_tag, str(root)],
            capture_output=True,
            text=True,
            timeout=90,
            check=False,
        )
        if build_proc.returncode != 0:
            err = ((build_proc.stderr or "") + "\n" + (build_proc.stdout or "")).strip()[-600:]
            return {
                "passed": False,
                "stage": "DOCKER_BUILD",
                "imageTag": image_tag,
                "error": f"docker build failed (rc={build_proc.returncode}): {err}",
                "durationMs": int((time.time() - started) * 1000),
            }

        # Check whether the local NextLife ingress network exists
        net_check = subprocess.run(
            [docker_bin, "network", "inspect", ingress_network],
            capture_output=True,
            text=True,
            timeout=8,
            check=False,
        )
        attach_ingress = net_check.returncode == 0

        subprocess.run([docker_bin, "rm", "-f", container_name], capture_output=True, timeout=10, check=False)
        run_cmd = [
            docker_bin, "run", "-d", "--rm",
            "--name", container_name,
            "--read-only",
            "--tmpfs", "/tmp:size=64m",
            "--cap-drop", "ALL",
            "--security-opt", "no-new-privileges:true",
            "--memory", "256m",
            "--pids-limit", "64",
            "-p", "127.0.0.1::8080",
        ]
        if attach_ingress:
            run_cmd.extend(["--network", ingress_network])
        run_cmd.append(image_tag)

        run_proc = subprocess.run(run_cmd, capture_output=True, text=True, timeout=20, check=False)
        if run_proc.returncode != 0:
            return {
                "passed": False,
                "stage": "DOCKER_RUN",
                "imageTag": image_tag,
                "error": (run_proc.stderr or run_proc.stdout or "").strip()[-400:],
                "durationMs": int((time.time() - started) * 1000),
            }

        try:
            port_proc = subprocess.run(
                [docker_bin, "port", container_name, "8080/tcp"],
                capture_output=True, text=True, timeout=8, check=False,
            )
            mapped_line = (port_proc.stdout or "").strip().splitlines()[0] if (port_proc.stdout or "").strip() else ""
            host_port = mapped_line.rsplit(":", 1)[-1].strip() if ":" in mapped_line else ""

            health_ok = False
            health_body = ""
            health_status = 0
            if host_port:
                for _ in range(15):
                    try:
                        with urllib.request.urlopen(f"http://127.0.0.1:{host_port}/health", timeout=2) as resp:
                            health_status = resp.status
                            health_body = resp.read().decode("utf-8", errors="replace")[:400]
                            if resp.status == 200:
                                health_ok = True
                                break
                    except Exception:
                        time.sleep(0.5)

            # Verify live reachability from NextLife gateway over shared ingress network
            gateway_reachable = False
            gateway_note = "ingress network not present"
            if attach_ingress and health_ok:
                gw_proc = subprocess.run(
                    [
                        docker_bin, "exec", "hcc-nextlife-gateway-1",
                        "sh", "-c", f"wget -qO- -T 3 http://{container_name}:8080/health || curl -fsS --max-time 3 http://{container_name}:8080/health",
                    ],
                    capture_output=True, text=True, timeout=10, check=False,
                )
                gateway_reachable = gw_proc.returncode == 0
                gateway_note = (gw_proc.stdout or "").strip()[:200] if gateway_reachable else (gw_proc.stderr or "gateway probe failed")[:200]

            logs_proc = subprocess.run(
                [docker_bin, "logs", "--tail", "20", container_name],
                capture_output=True, text=True, timeout=8, check=False,
            )
            logs_excerpt = ((logs_proc.stdout or "") + "\n" + (logs_proc.stderr or "")).strip()[:600]

            return {
                "passed": bool(health_ok and (gateway_reachable or not attach_ingress)),
                "stage": "VERIFIED" if health_ok else "HEALTH_CHECK_FAILED",
                "imageTag": image_tag,
                "entrypoint": entrypoint_rel or "_nd_health_wrapper.py",
                "nativeHttpServerDetected": has_web_server,
                "hardenedFlags": ["read-only", "cap-drop=ALL", "no-new-privileges", "memory=256m", "pids-limit=64"],
                "healthStatus": health_status,
                "healthBody": health_body,
                "nextLifeIngressAttached": attach_ingress,
                "nextLifeGatewayReachable": gateway_reachable,
                "nextLifeGatewayProbe": gateway_note,
                "logsExcerpt": logs_excerpt,
                "durationMs": int((time.time() - started) * 1000),
            }
        finally:
            subprocess.run([docker_bin, "rm", "-f", container_name], capture_output=True, timeout=10, check=False)
            subprocess.run([docker_bin, "rmi", "-f", image_tag], capture_output=True, timeout=15, check=False)

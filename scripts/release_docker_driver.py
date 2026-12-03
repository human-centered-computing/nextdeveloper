#!/usr/bin/env python3
"""Operator-owned Docker build/health/deploy/rollback driver. JSON request/receipt on stdin/stdout.
Install outside a product checkout and configure ND_RELEASE_* through the host release profile.
The API and generated software never receive these settings or Docker access.
"""
from __future__ import annotations
import fcntl
import json
import os
import re
import subprocess
import sys
import time
import urllib.request
from pathlib import Path


def run(*args, check=True):
    p = subprocess.run(["docker", *args], capture_output=True, text=True, timeout=240)
    if check and p.returncode:
        raise RuntimeError("Docker operation failed")
    return p.stdout.strip()


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, request, file, code, message, headers, new_url):
        return None


def local_health(url):
    # A generated health endpoint cannot redirect a privileged host probe elsewhere.
    with urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect()).open(url,timeout=2) as response:
        return response.status == 200


def main(request):
    service = os.environ["ND_RELEASE_SERVICE"]
    if not re.fullmatch(r"nd-[a-z0-9-]{1,50}", service):
        raise ValueError("Use an isolated nd- service name")
    port = int(os.environ["ND_RELEASE_PORT"])
    container_port = int(os.environ.get("ND_RELEASE_CONTAINER_PORT", "8080"))
    health = os.environ.get("ND_RELEASE_HEALTH_PATH", "/health")
    if not health.startswith("/") or health.startswith("//"):
        raise ValueError("Health path must be an absolute local URL path")
    state_dir = Path(os.environ["ND_RELEASE_STATE_DIR"]).resolve()
    state_dir.mkdir(parents=True, exist_ok=True)
    state_file = state_dir/(service+".json")
    with (state_dir/(service+".lock")).open("w") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        state = json.loads(state_file.read_text()) if state_file.exists() else {"artifacts": {}, "receipts": {}}
        def save():
            temp = state_file.with_suffix(".tmp")
            temp.write_text(json.dumps(state)); temp.replace(state_file)
        action, commit, request_id = request["action"], request["commitSha"], request["requestId"]
        key = action+":"+request_id
        if key in state["receipts"]:
            return state["receipts"][key]
        def probe(name):
            for _ in range(20):
                if not run("inspect", "--format", "{{.State.Running}}", name, check=False) == "true":
                    break
                try:
                    actual = run("port", name, str(container_port)+"/tcp").splitlines()[0].split(":")[-1]
                    if local_health("http://127.0.0.1:"+actual+health): return
                except Exception:
                    time.sleep(1)
            raise RuntimeError("Exact candidate health check failed")
        def start(name, image, host_port):
            run("run", "-d", "--name", name, "--read-only", "--cap-drop=ALL", "--security-opt=no-new-privileges",
                "--memory=256m", "--pids-limit=64", "--tmpfs", "/tmp:rw,noexec,nosuid,size=32m",
                "--label", "org.opencontainers.image.revision="+commit,
                "-p", "127.0.0.1:"+str(host_port)+":"+str(container_port), image)
        if action == "verify":
            workspace = Path(request["workspace"]).resolve()
            if not (workspace/"Dockerfile").is_file():
                raise ValueError("A reviewed product Dockerfile is required")
            tag = service+":"+commit
            run("build", "--network=none", "--pull=false", "--label", "org.opencontainers.image.revision="+commit,
                "-t", tag, str(workspace))
            image = run("image", "inspect", "--format", "{{.Id}}", tag)
            temporary = service+"-verify-"+commit[:8]
            try:
                start(temporary,image,0); probe(temporary)
            finally:
                run("rm", "-f", temporary, check=False)
            state["artifacts"][commit] = image
            result = {"artifactDigest": image, "status": "VERIFIED"}
        elif action == "deploy":
            image = state["artifacts"].get(commit)
            if not image: raise ValueError("Verify this exact candidate first")
            if state.get("pending"):
                raise RuntimeError("A previous deployment needs reconciliation")
            previous = service+"-previous"
            if run("inspect", "--format", "{{.Id}}", previous, check=False):
                raise RuntimeError("Previous recovery container retained; archive it before another release")
            old = run("inspect", "--format", "{{.Id}}", service, check=False)
            state["pending"] = {"commit": commit, "requestId": request_id, "previous": bool(old)}
            save()  # Write intent before touching the existing runtime.
            if old:
                run("rename", service, previous);run("stop", previous)
            start(service,image,port);probe(service)
            state["current"] = commit
            state["lastDeployment"] = request_id
            state.pop("pending",None)
            result = {"artifactDigest": image, "status": "DEPLOYED", "url": "http://127.0.0.1:"+str(port)+health}
        elif action == "rollback":
            pending = state.get("pending")
            if not pending or pending.get("requestId") != request_id or pending.get("commit") != commit:
                raise RuntimeError("No matching interrupted deployment; refusing unrelated rollback")
            run("rm", "-f", service, check=False)
            if pending["previous"]:
                run("rename", service+"-previous",service);run("start",service);probe(service)
            state.pop("pending",None)
            result = {"status": "ROLLED_BACK"}
        elif action == "status":
            actual = run("inspect", "--format", '{{index .Config.Labels "org.opencontainers.image.revision"}}', service, check=False)
            if actual == commit and state.get("lastDeployment") == request_id:
                probe(service); result = {"status": "DEPLOYED"}
            elif "rollback:"+request_id in state["receipts"]:
                result = {"status": "ROLLED_BACK"}
            else:
                raise RuntimeError("Runtime state remains ambiguous; operator investigation required")
        else:
            raise ValueError("Unknown driver action")
        receipt = {**result,"passed": True,"commitSha": commit,"requestId": request_id,"action": action}
        if action != "status": state["receipts"][key] = receipt
        save()
        return receipt


if __name__ == "__main__":
    try:
        print(json.dumps(main(json.load(sys.stdin))))
    except Exception:
        # Credentials and product logs must not be copied into the API response.
        print("Release driver failed; inspect the protected operator environment",file=sys.stderr)
        sys.exit(1)

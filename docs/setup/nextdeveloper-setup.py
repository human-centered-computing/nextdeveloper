#!/usr/bin/env python3
"""Plan NextDeveloper's desktop workspace, or launch the pinned NextSetup core wizard."""
from __future__ import annotations

import argparse
import hashlib
import json
import platform
import re
import shutil
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path, PurePosixPath
from urllib.parse import urlparse
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener

CATALOG = Path(__file__).with_name("catalog.json")
ORIGIN = "http://nextlife.localhost"
ASSET = "hc-nextsetup-0.2.6-guided.tar.gz"
PINNED_URL = "https://github.com/human-centered-computing/NextSetup/releases/download/hc-nextsetup-v0.2.6/" + ASSET
PINNED_SHA = "6e3b338070f4a4db55fce353d14f55e0e608c29bc07459969a853c011fddd43d"
MAX_ARCHIVE = 32 * 1024 * 1024
MAX_UNPACKED = 96 * 1024 * 1024
MODULE = re.compile(r"[a-z][a-z0-9-]{1,47}\Z")
NEW_MODULE = re.compile(r"next[a-z0-9]{2,32}\Z")


def identifier(value):
    return isinstance(value, str) and MODULE.fullmatch(value) is not None


def load_catalog(path=CATALOG):
    path = Path(path)
    if path.stat().st_size > 48_000:
        raise ValueError("Catalog exceeds its size limit.")
    data = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(data, dict):
        raise ValueError("Catalog object required.")
    for key in ("defaults", "workspaceRequired", "targets"):
        items = data.get(key)
        if not isinstance(items, list) or not items or any(not identifier(x) for x in items) or len(set(items)) != len(items):
            raise ValueError("Invalid catalog module list.")
    requirements = data.get("requirements")
    if not isinstance(requirements, dict):
        raise ValueError("Invalid catalog dependencies.")
    known = set(data["targets"]) | set(data["defaults"]) | set(data["workspaceRequired"])
    if len(known) > 64:
        raise ValueError("Catalog has too many modules.")
    for parent, children in requirements.items():
        if parent not in known or not isinstance(children, list) or any(not identifier(x) or x not in known for x in children):
            raise ValueError("Catalog contains an unknown dependency.")
    return data


def build_plan(data, selections, new_module=None):
    targets = data["targets"]
    if (not selections and new_module is None) or len(selections)>64 or any(not identifier(x) or x not in targets for x in selections):
        raise ValueError("Select one or more modules declared in this release catalog.")
    if new_module is not None and (not isinstance(new_module,str) or not NEW_MODULE.fullmatch(new_module) or new_module in set(targets)|set(data["defaults"])):
        raise ValueError("Use a new Next module id containing only lower-case letters and digits.")
    order, visiting, done, pending = [], set(), set(), {}
    reviewed = data["requirements"]

    def visit(module):
        if module in visiting:
            raise ValueError("Dependency cycle in the release catalog.")
        if module in done:
            return True
        if module not in reviewed:
            pending[module] = None
            return False
        visiting.add(module)
        # Visit siblings even if one is blocked, matching the browser's dependency plan.
        complete = all([visit(need) for need in reviewed[module]])
        visiting.remove(module)
        if not complete:
            pending[module] = None
            return False
        done.add(module)
        order.append(module)
        return True

    selected = [target for target in targets if target in selections]
    for module in list(data["defaults"]) + list(data.get("workspaceRequired", ())) + selected:
        visit(module)
    if new_module is not None:
        pending[new_module] = None
    defaults = set(data["defaults"])
    workspace_required = set(data.get("workspaceRequired", ()))
    extras = [module for module in order if module not in defaults]
    return {
        "schemaVersion": 1,
        "selected": selected,
        "defaultModules": [module for module in order if module in defaults],
        "requiredWorkspaceModules": [module for module in order if module in workspace_required],
        "relatedModules": [module for module in extras if module not in selected and module not in workspace_required],
        "desktopInstallOrder": order,
        "pendingModuleInstall": extras,
        "newModuleIntent": new_module,
        "dependencyReviewPending": list(pending),
        "coreLauncherAvailable": True,
        "fullModuleInstallVerified": False,
        "moduleInstallBlock": "No reviewed desktop release installs this complete selected-module set.",
        "nextDeveloperUrl": ORIGIN + "/nextdeveloper",
        "projectWorkspaceUrl": ORIGIN + "/nextdeveloper/alt-calisma",
        "writesOnPlan": False,
    }


class ReleaseRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        parsed = urlparse(newurl)
        if parsed.scheme != "https" or parsed.hostname not in ("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"):
            raise ValueError("Unexpected download redirect.")
        if parsed.username or parsed.password or parsed.port not in (None, 443):
            raise ValueError("Unexpected download authority.")
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def extract_verified(archive, out):
    with tarfile.open(archive, "r:gz") as tar:
        members = tar.getmembers()
        if not members or len(members) > 1800 or sum(m.size for m in members) > MAX_UNPACKED:
            raise ValueError("Invalid archive size.")
        names = set()
        for member in members:
            name = PurePosixPath(member.name)
            if name.is_absolute() or ".." in name.parts or not name.parts or name.parts[0] != "NextSetup":
                raise ValueError("Unexpected archive path.")
            if str(name) in names or not (member.isfile() or member.isdir()):
                raise ValueError("Unexpected duplicate or link in release archive.")
            names.add(str(name))
            destination = out.joinpath(*name.parts)
            if member.isdir():
                destination.mkdir(parents=True, exist_ok=True)
            else:
                destination.parent.mkdir(parents=True, exist_ok=True)
                with tar.extractfile(member) as src, destination.open("xb") as dst:
                    shutil.copyfileobj(src, dst)
                if member.mode & 0o111:
                    destination.chmod(0o700)


def start_core():
    if platform.system() not in ("Darwin", "Linux"):
        raise ValueError("Use the official NextSetup Windows launcher instead.")
    try:
        subprocess.run(["docker", "info", "--format", "{{.ServerVersion}}"], check=True, timeout=12,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        subprocess.run(["docker", "compose", "version"], check=True, timeout=10,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    except (FileNotFoundError, subprocess.SubprocessError):
        raise ValueError("Start Docker Desktop and ensure Docker Compose is installed.") from None
    # This is explicit user activation, not a browser network callback or silent install.
    # Keep the extracted directory: the guided installer may remain open or be resumed.
    workspace = Path(tempfile.mkdtemp(prefix="nextdeveloper-core-"))
    archive = workspace / ASSET
    sha = hashlib.sha256()
    reader = build_opener(ReleaseRedirect())
    total = 0
    with reader.open(Request(PINNED_URL, headers={"User-Agent": "NextDeveloperSetup/1"}), timeout=30) as response, archive.open("xb") as f:
        while True:
            chunk = response.read(128 * 1024)
            if not chunk:
                break
            total += len(chunk)
            if total > MAX_ARCHIVE:
                raise ValueError("Release archive is larger than allowed.")
            sha.update(chunk)
            f.write(chunk)
    if sha.hexdigest() != PINNED_SHA:
        raise ValueError("NextSetup release checksum does not match; nothing was executed.")
    extract_verified(archive, workspace)
    source = workspace / "NextSetup"
    launcher = source / "bootstrap" / "guided.py"
    if not launcher.is_file():
        raise ValueError("Verified release did not contain the guided launcher.")
    print("Starting the verified NextSetup core wizard. Selected extra modules are not installed by this release.", flush=True)
    return subprocess.call([sys.executable, str(launcher)], cwd=source)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--module", action="append", help="Select a module from the fixed setup catalog; can be repeated.")
    parser.add_argument("--new-module", help="Plan a new module id. Does not create files or a repository.")
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--start-core", action="store_true", help="Explicitly start the verified NextSetup core launcher.")
    modes.add_argument("--install-selected", action="store_true", help="Fail closed until the entire module set has a verified release.")
    args = parser.parse_args(argv)
    try:
        plan = build_plan(load_catalog(), args.module or ([] if args.new_module is not None else ["nextdeveloper"]), args.new_module)
        print(json.dumps(plan, ensure_ascii=False, indent=2), flush=True)
        if args.install_selected:
            raise ValueError(plan["moduleInstallBlock"])
        if args.start_core:
            return start_core()
    except (OSError, KeyError, ValueError, tarfile.TarError) as error:
        print("NextDeveloper Setup:", error, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())

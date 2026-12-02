#!/usr/bin/env python3
"""
Governed GitHub Workspace Bridge for NextDeveloper (12 Canonical Roles & Specialist Workspaces).

Security boundaries:
- Runs strictly on the host behind the loopback-only, Bearer-authenticated cli_bridge.py so SSH keys
  and GitHub credentials NEVER enter hardened Docker containers.
- Allowlists ONLY repositories under configured organizations (default: human-centered-computing).
- NEVER pushes to default/protected branches (main, master, release/*); ONLY nd/... feature branches.
- Runs exact-commit security/checks/repository_guard.py BEFORE any git push; fails closed on any finding.
- Never auto-merges; optionally opens a Draft PR via gh CLI when authenticated, or returns a compare URL.
"""
from __future__ import annotations

import json
import os
import posixpath
import re
import shutil
import subprocess
import sys
import tempfile
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Any

REPO_SEGMENT_RE = re.compile(r"^[A-Za-z0-9._-]{1,100}$")
BRANCH_NAME_RE = re.compile(r"^nd/[A-Za-z0-9._/-]{4,120}$")
MAX_FILES = 20
MAX_SINGLE_FILE_BYTES = 64 * 1024
MAX_TOTAL_BYTES = 256 * 1024
CACHE_TTL_SECONDS = 90

ALLOWED_ENV_TEMPLATES = {".env.example", ".env.sample", ".env.template"}
BLOCKED_FILENAMES = {
    "id_rsa", "id_ed25519", "id_ecdsa", "credentials.json", ".npmrc", ".netrc", ".pypirc",
}
BLOCKED_SUFFIXES = (".key", ".p12", ".pfx", ".jks", ".kdbx")

CANONICAL_ROLE_WORKSPACES: list[dict[str, Any]] = [
    {"role": "ORCHESTRATOR", "workspace": "NextDeveloper", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextdeveloper",
     "responsibility": "Task assignment, coordination, bounded retries and escalation"},
    {"role": "ANALYST", "workspace": "NextRoadmap", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextroadmap",
     "responsibility": "Canonical project analysis, alternatives and acceptance criteria"},
    {"role": "HUMAN_CENTERED_TRANSFORMATION_ARCHITECT", "workspace": "NextHCTA", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nexthumancenteredtransformationarchitect",
     "responsibility": "Human needs, participatory transformation, rights and outcome criteria"},
    {"role": "OPEN_SOURCE_SPECIALIST", "workspace": "NextOpenSource", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextopensource",
     "responsibility": "Open-source code research, reuse/adapt vs. build assessment, upstream provenance and license compliance"},
    {"role": "ARCHITECT", "workspace": "NextArchitecture", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextarchitecture",
     "responsibility": "Technical ADRs, domain/API contracts and boundaries"},
    {"role": "UX_UI_DESIGNER", "workspace": "NextDesign", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextdesign",
     "responsibility": "Original product UX/UI, localization and accessibility"},
    {"role": "DEVELOPER", "workspace": "NextCode / Product Repo", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextcode",
     "responsibility": "Scoped implementation and tests in independent product repository"},
    {"role": "TEST_SPECIALIST", "workspace": "NextSecurity", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextsecurity",
     "responsibility": "Independent functional, regression and accessibility verification"},
    {"role": "SECURITY_SPECIALIST", "workspace": "NextSecurity", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextsecurity",
     "responsibility": "Threat modeling, snapshot security checks and remediation"},
    {"role": "AUDITOR", "workspace": "NextAudit", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextaudit",
     "responsibility": "Independent evidence review; never approves own work"},
    {"role": "DEVOPS", "workspace": "NextDevOps", "humanOnly": False,
     "repositoryRef": "human-centered-computing/nextdevops",
     "responsibility": "Reproducible builds, rollback and operational continuity"},
    {"role": "HUMAN_APPROVER", "workspace": "NextApproval", "humanOnly": True,
     "repositoryRef": "human-centered-computing/nextapproval",
     "responsibility": "Authorized human-only scope and release decision"},
]

EXTRA_PLATFORM_REPOS: list[str] = [
    "human-centered-computing/nextconfig",
    "human-centered-computing/nexthuman",
    "human-centered-computing/nextcontribution",
    "human-centered-computing/nextai",
    "human-centered-computing/nextproject",
    "human-centered-computing/nextresult",
]

_WORKSPACE_CACHE: dict[str, Any] = {"fetchedAt": 0.0, "data": None}


def _allowed_owners() -> set[str]:
    raw = os.environ.get("NEXTDEVELOPER_GITHUB_ALLOWED_OWNERS", "human-centered-computing")
    return {item.strip().lower() for item in raw.split(",") if item.strip()}


def _git_bin() -> str:
    for candidate in ("/Library/Developer/CommandLineTools/usr/bin/git", shutil.which("git") or "git"):
        if candidate and Path(candidate).exists():
            return candidate
    return "git"


def _git_env(repo_ref: str = "") -> dict[str, str]:
    env = os.environ.copy()
    env["GIT_TERMINAL_PROMPT"] = "0"
    env["GIT_SSH_COMMAND"] = "ssh -o BatchMode=yes -o ConnectTimeout=8 -o StrictHostKeyChecking=accept-new"
    if repo_ref == "human-centered-computing/nextcode" and os.environ.get("NEXTDEVELOPER_NEXTCODE_LOCAL_URL"):
        key = os.environ.get("NEXTDEVELOPER_NEXTCODE_SSH_KEY", "")
        hosts = os.environ.get("NEXTDEVELOPER_NEXTCODE_KNOWN_HOSTS", "")
        if not key or not hosts:
            raise ValueError("Local NextCode requires its dedicated SSH key and known_hosts file")
        import shlex
        env["GIT_SSH_COMMAND"] = ("ssh -o BatchMode=yes -o ConnectTimeout=8 -o IdentitiesOnly=yes "
            "-o StrictHostKeyChecking=yes -i " + shlex.quote(key) + " -o " + shlex.quote('UserKnownHostsFile="' + hosts + '"'))
    return env


def validate_repo_ref(repo_ref: str) -> str:
    cleaned = (repo_ref or "").strip().removesuffix(".git").strip("/")
    parts = cleaned.split("/")
    if len(parts) != 2:
        raise ValueError(f"Repository must be '<owner>/<repo>': {repo_ref}")
    owner, repo = parts[0], parts[1]
    if owner.lower() not in _allowed_owners():
        raise ValueError(f"Organization '{owner}' is not in allowed GitHub owners")
    if not REPO_SEGMENT_RE.match(repo) or repo in (".", ".."):
        raise ValueError(f"Invalid repository name: {repo}")
    return f"{owner}/{repo}"


def validate_feature_branch(branch_name: str) -> str:
    cleaned = (branch_name or "").strip()
    if not BRANCH_NAME_RE.match(cleaned) or ".." in cleaned or "//" in cleaned or cleaned.endswith("/"):
        raise ValueError(f"Only isolated 'nd/...' feature branches are permitted (got '{branch_name}')")
    return cleaned


def validate_rel_path(raw_path: str) -> str:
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
    lower = parts[-1].lower()
    if lower not in ALLOWED_ENV_TEMPLATES:
        if lower == ".env" or lower.startswith(".env.") or lower in BLOCKED_FILENAMES:
            raise ValueError(f"Blocked secret filename: {raw_path}")
        if any(lower.endswith(sfx) for sfx in BLOCKED_SUFFIXES):
            raise ValueError(f"Blocked key/certificate suffix: {raw_path}")
    return norm


def _ssh_url(repo_ref: str) -> str:
    if repo_ref == "human-centered-computing/nextcode":
        local = os.environ.get("NEXTDEVELOPER_NEXTCODE_LOCAL_URL", "").strip()
        if local:
            from urllib.parse import urlparse
            parsed = urlparse(local)
            if parsed.scheme != "ssh" or parsed.username != "git" or parsed.password or parsed.query or parsed.fragment or parsed.path != "/human-centered-computing/nextcode.git":
                raise ValueError("Local NextCode URL must be an explicit credential-free SSH repository URL")
            return local
    return f"git@github.com:{repo_ref}.git"


def _https_url(repo_ref: str) -> str:
    return f"https://github.com/{repo_ref}"


def check_gh_cli_authenticated() -> bool:
    gh_bin = shutil.which("gh")
    if not gh_bin:
        return False
    try:
        proc = subprocess.run([gh_bin, "auth", "status"], capture_output=True, text=True, timeout=6, check=False)
        return proc.returncode == 0
    except Exception:
        return False


def resolve_head(repo_ref: str) -> dict[str, Any]:
    safe_ref = validate_repo_ref(repo_ref)
    ssh_url = _ssh_url(safe_ref)
    proc = subprocess.run(
        [_git_bin(), "ls-remote", "--symref", ssh_url, "HEAD"],
        capture_output=True,
        text=True,
        env=_git_env(safe_ref),
        timeout=12,
        check=False,
    )
    if proc.returncode != 0:
        err = (proc.stderr or proc.stdout or "").strip()[-240:]
        raise RuntimeError(f"GitHub SSH lookup failed for '{safe_ref}': {err}")
    default_branch = "main"
    head_sha = ""
    for line in (proc.stdout or "").splitlines():
        if line.startswith("ref: refs/heads/"):
            default_branch = line.split("ref: refs/heads/", 1)[1].split("\t", 1)[0].strip() or "main"
        elif "\tHEAD" in line:
            head_sha = line.split("\t", 1)[0].strip()
    if not head_sha:
        raise RuntimeError(f"Repository '{safe_ref}' returned no HEAD commit SHA")
    return {
        "repositoryRef": safe_ref,
        "defaultBranch": default_branch,
        "headSha": head_sha,
        "githubUrl": _https_url(safe_ref),
        "sshUrl": ssh_url,
        "reachable": True,
    }


def _probe_single_repo(repo_ref: str) -> tuple[str, dict[str, Any]]:
    try:
        return repo_ref, resolve_head(repo_ref)
    except Exception as exc:
        return repo_ref, {
            "repositoryRef": repo_ref,
            "defaultBranch": "main",
            "headSha": "",
            "githubUrl": _https_url(repo_ref),
            "sshUrl": _ssh_url(repo_ref),
            "reachable": False,
            "error": str(exc)[:200],
        }


def list_canonical_workspaces(force_refresh: bool = False) -> dict[str, Any]:
    now = time.time()
    if not force_refresh and _WORKSPACE_CACHE["data"] and (now - _WORKSPACE_CACHE["fetchedAt"]) < CACHE_TTL_SECONDS:
        return _WORKSPACE_CACHE["data"]

    unique_repos = sorted({item["repositoryRef"] for item in CANONICAL_ROLE_WORKSPACES} | set(EXTRA_PLATFORM_REPOS))
    repo_map: dict[str, dict[str, Any]] = {}
    with ThreadPoolExecutor(max_workers=6) as pool:
        for ref, info in pool.map(_probe_single_repo, unique_repos):
            repo_map[ref] = info

    role_entries: list[dict[str, Any]] = []
    for item in CANONICAL_ROLE_WORKSPACES:
        info = repo_map[item["repositoryRef"]]
        role_entries.append({
            **item,
            "githubUrl": info["githubUrl"],
            "defaultBranch": info["defaultBranch"],
            "headSha": info["headSha"],
            "reachable": info["reachable"],
            "error": info.get("error", ""),
        })

    reachable_count = sum(1 for r in role_entries if r["reachable"])
    gh_auth = check_gh_cli_authenticated()
    result = {
        "status": "UP" if reachable_count > 0 else "UNREACHABLE",
        "allowedOwners": sorted(_allowed_owners()),
        "transport": "SSH_HOST_BRIDGE",
        "ghCliAuthenticated": gh_auth,
        "reachableCanonicalRoles": reachable_count,
        "totalCanonicalRoles": len(role_entries),
        "roleWorkspaces": role_entries,
        "platformRepositories": [repo_map[ref] for ref in EXTRA_PLATFORM_REPOS],
        "checkedAt": int(now),
    }
    _WORKSPACE_CACHE["fetchedAt"] = now
    _WORKSPACE_CACHE["data"] = result
    return result


def probe_github_summary() -> dict[str, Any]:
    cached = _WORKSPACE_CACHE.get("data")
    if cached:
        return {
            "status": cached["status"],
            "allowedOwners": cached["allowedOwners"],
            "transport": cached["transport"],
            "ghCliAuthenticated": cached["ghCliAuthenticated"],
            "reachableCanonicalRoles": cached["reachableCanonicalRoles"],
            "totalCanonicalRoles": cached["totalCanonicalRoles"],
        }
    return {
        "status": "READY",
        "allowedOwners": sorted(_allowed_owners()),
        "transport": "SSH_HOST_BRIDGE",
        "ghCliAuthenticated": check_gh_cli_authenticated(),
        "totalCanonicalRoles": len(CANONICAL_ROLE_WORKSPACES),
    }


def fetch_snapshot(repo_ref: str) -> dict[str, Any]:
    safe_ref = validate_repo_ref(repo_ref)
    head_info = resolve_head(safe_ref)
    with tempfile.TemporaryDirectory(prefix="nd-gh-snap-") as tmpdir:
        proc = subprocess.run(
            [_git_bin(), "clone", "--depth", "1", "--no-tags", _ssh_url(safe_ref), tmpdir],
            capture_output=True,
            text=True,
            env=_git_env(safe_ref),
            timeout=25,
            check=False,
        )
        if proc.returncode != 0:
            raise RuntimeError(f"Shallow clone failed for '{safe_ref}': {(proc.stderr or '')[-240:]}")
        ls_proc = subprocess.run(
            [_git_bin(), "-C", tmpdir, "ls-files"],
            capture_output=True,
            text=True,
            timeout=10,
            check=False,
        )
        files = [line.strip() for line in (ls_proc.stdout or "").splitlines() if line.strip()][:60]
        readme_excerpt = ""
        for readme_name in ("README.md", "README.tr.md", "readme.md"):
            rp = Path(tmpdir) / readme_name
            if rp.is_file():
                readme_excerpt = rp.read_text(encoding="utf-8", errors="replace")[:3500]
                break
        return {
            **head_info,
            "fileTree": files,
            "readmeExcerpt": readme_excerpt,
        }


def _run_repository_guard(repo_dir: str, commit_sha: str) -> dict[str, Any]:
    guard_script = Path(__file__).resolve().parents[1] / "security" / "checks" / "repository_guard.py"
    if not guard_script.is_file():
        raise RuntimeError("repository_guard.py not found; refusing unguarded GitHub push")
    env = _git_env()
    env["PATH"] = f"/Library/Developer/CommandLineTools/usr/bin:{env.get('PATH', '')}"
    proc = subprocess.run(
        [sys.executable, str(guard_script), "--repo", repo_dir, "--revision", commit_sha],
        capture_output=True,
        text=True,
        env=env,
        timeout=20,
        check=False,
    )
    if proc.returncode != 0:
        raise PermissionError(
            f"GitHub push blocked by exact-commit repository_guard.py: {(proc.stdout or proc.stderr or '').strip()[:300]}"
        )
    parsed = json.loads((proc.stdout or "{}").strip())
    if parsed.get("status") != "passed" or parsed.get("findings"):
        raise PermissionError(f"GitHub push blocked due to security findings: {parsed}")
    return parsed


def publish_approved_branch(
    repo_ref: str,
    branch_name: str,
    commit_message: str,
    pr_title: str,
    pr_body: str,
    files: list[dict[str, Any]],
    target_subdir: str = "",
) -> dict[str, Any]:
    safe_ref = validate_repo_ref(repo_ref)
    safe_branch = validate_feature_branch(branch_name)
    if not isinstance(files, list) or not files or len(files) > MAX_FILES:
        raise ValueError(f"files must be a non-empty list of at most {MAX_FILES} entries")

    safe_subdir = validate_rel_path(target_subdir) if (target_subdir or "").strip() else ""
    validated_files: list[tuple[str, str]] = []
    total_bytes = 0
    for item in files:
        if not isinstance(item, dict):
            raise ValueError("Each file entry must be an object")
        rel = validate_rel_path(str(item.get("path", "")))
        full_rel = validate_rel_path(f"{safe_subdir}/{rel}" if safe_subdir else rel)
        content = item.get("content")
        if not isinstance(content, str):
            raise ValueError(f"Missing content for {full_rel}")
        size = len(content.encode("utf-8"))
        if size > MAX_SINGLE_FILE_BYTES or (total_bytes + size) > MAX_TOTAL_BYTES:
            raise ValueError("Publish bundle exceeded size ceiling")
        total_bytes += size
        validated_files.append((full_rel, content))

    head_info = resolve_head(safe_ref)
    default_branch = head_info["defaultBranch"]

    with tempfile.TemporaryDirectory(prefix="nd-gh-pub-") as tmpdir:
        git = _git_bin()
        env = _git_env(safe_ref)
        clone = subprocess.run(
            [git, "clone", "--depth", "1", "--no-tags", _ssh_url(safe_ref), tmpdir],
            capture_output=True, text=True, env=env, timeout=30, check=False,
        )
        if clone.returncode != 0:
            raise RuntimeError(f"Git clone failed for '{safe_ref}': {(clone.stderr or '')[-240:]}")

        for cmd in (
            [git, "-C", tmpdir, "config", "user.name", "NextDeveloper Governed Publisher"],
            [git, "-C", tmpdir, "config", "user.email", "publisher@nextdeveloper.local.invalid"],
            [git, "-C", tmpdir, "checkout", "-b", safe_branch],
        ):
            r = subprocess.run(cmd, capture_output=True, text=True, env=env, timeout=10, check=False)
            if r.returncode != 0:
                raise RuntimeError(f"Git setup failed: {(r.stderr or '')[-240:]}")

        root = Path(tmpdir).resolve()
        for rel_path, content in validated_files:
            target = (root / rel_path).resolve()
            if not str(target).startswith(str(root) + os.sep):
                raise ValueError(f"Resolved path escaped clone workspace: {rel_path}")
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(content, encoding="utf-8")

        add = subprocess.run([git, "-C", tmpdir, "add", "-A"], capture_output=True, text=True, env=env, timeout=10, check=False)
        if add.returncode != 0:
            raise RuntimeError(f"git add failed: {add.stderr}")
        commit = subprocess.run(
            [git, "-C", tmpdir, "commit", "-m", (commit_message or pr_title or "feat: NextDeveloper approved proposal")[:200]],
            capture_output=True, text=True, env=env, timeout=15, check=False,
        )
        if commit.returncode != 0:
            raise RuntimeError(f"git commit failed: {(commit.stderr or commit.stdout)[-240:]}")
        sha_proc = subprocess.run([git, "-C", tmpdir, "rev-parse", "HEAD"], capture_output=True, text=True, env=env, timeout=10, check=False)
        pushed_sha = (sha_proc.stdout or "").strip()

        # Mandatory pre-push exact-commit security scan (fails closed on any finding)
        guard_result = _run_repository_guard(tmpdir, pushed_sha)

        # Push ONLY the nd/... feature branch (NEVER --force, NEVER main)
        push = subprocess.run(
            [git, "-C", tmpdir, "push", "-u", "origin", f"HEAD:refs/heads/{safe_branch}"],
            capture_output=True, text=True, env=env, timeout=30, check=False,
        )
        if push.returncode != 0:
            raise RuntimeError(f"GitHub SSH push failed for '{safe_ref}@{safe_branch}': {(push.stderr or '')[-300:]}")

        branch_url = f"{_https_url(safe_ref)}/tree/{safe_branch}"
        compare_pr_url = f"{_https_url(safe_ref)}/compare/{default_branch}...{safe_branch}?expand=1"
        pr_url = ""
        pr_created = False
        pr_note = "Branch pushed via SSH; open Draft PR using comparePrUrl (or run 'gh auth login' on host for automatic Draft PR creation)."

        is_local = bool(os.environ.get("NEXTDEVELOPER_NEXTCODE_LOCAL_URL")) and safe_ref == "human-centered-computing/nextcode"
        if is_local:
            branch_url = ""
            compare_pr_url = ""
            pr_note = "Saved to local NextCode Git; GitHub publication remains pending explicit synchronization."
        if not is_local and check_gh_cli_authenticated():
            gh_bin = shutil.which("gh")
            pr_proc = subprocess.run(
                [
                    gh_bin, "pr", "create", "--draft",
                    "--repo", safe_ref,
                    "--base", default_branch,
                    "--head", safe_branch,
                    "--title", (pr_title or f"NextDeveloper proposal ({safe_branch})")[:180],
                    "--body", (pr_body or "Human-approved NextDeveloper isolated factory proposal.")[:4000],
                ],
                capture_output=True, text=True, env=env, timeout=20, check=False,
            )
            if pr_proc.returncode == 0 and (pr_proc.stdout or "").strip().startswith("https://"):
                pr_url = pr_proc.stdout.strip().splitlines()[-1].strip()
                pr_created = True
                pr_note = "Draft Pull Request created via gh CLI; manual human merge required."
            else:
                pr_note = f"Branch pushed via SSH; gh draft PR skipped: {(pr_proc.stderr or '').strip()[:160]}"

        return {
            "repositoryRef": safe_ref,
            "storageBackend": "LOCAL_NEXTCODE" if is_local else "GITHUB",
            "githubSyncPending": is_local,
            "defaultBranch": default_branch,
            "baseSha": head_info["headSha"],
            "branchName": safe_branch,
            "pushedCommitSha": pushed_sha,
            "filesPublished": [p for p, _ in validated_files],
            "securityGuard": guard_result,
            "branchUrl": branch_url,
            "comparePrUrl": compare_pr_url,
            "pullRequestUrl": pr_url,
            "prCreated": pr_created,
            "note": pr_note,
        }

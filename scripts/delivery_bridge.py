"""Revision-bound source, publication and operator-owned release actions.
Repository code is never executed by this bridge. Release drivers are operator configuration.
"""
from __future__ import annotations
import base64
import hashlib
import json
import os
import re
import subprocess
import tempfile
from pathlib import Path
import github_bridge as gh

MAX_BUNDLE = 8 * 1024 * 1024
SHA = re.compile(r"^[0-9a-f]{40}$")


def sha(value):
    if not isinstance(value, str) or not SHA.fullmatch(value):
        raise ValueError("An exact 40-character Git commit is required")
    return value


def git(root, *args, repo_ref=""):
    env=gh._git_env(repo_ref)
    env.update({"GIT_CONFIG_GLOBAL": "/dev/null", "GIT_CONFIG_NOSYSTEM": "1", "GIT_NO_REPLACE_OBJECTS": "1"})
    proc = subprocess.run([gh._git_bin(), "-c", "core.hooksPath=/dev/null", "-c", "core.attributesFile=/dev/null",
                           "-C", str(root), *args], env=env, capture_output=True, timeout=60)
    if proc.returncode:
        raise RuntimeError("Git delivery operation failed: " + proc.stderr.decode(errors="replace")[-300:])
    return proc.stdout.decode("utf-8").strip()


def clone(root, repo):
    git(root, "clone", "--no-checkout", "--no-tags", gh._ssh_url(repo), str(Path(root)/"repo"), repo_ref=repo)
    return Path(root)/"repo"


def source(repo_ref, revision):
    repo = gh.validate_repo_ref(repo_ref)
    revision = sha(revision)
    with tempfile.TemporaryDirectory(prefix="nd-source-") as tmp:
        root = clone(tmp, repo)
        git(root, "cat-file", "-e", revision + "^{commit}")
        # Only export an object reachable from the fetched default branch.
        git(root, "merge-base", "--is-ancestor", revision, "origin/HEAD")
        gh._run_repository_guard(str(root), revision)
        git(root, "branch", "nd-source", revision)
        bundle = Path(tmp)/"source.bundle"
        git(root, "bundle", "create", str(bundle), "refs/heads/nd-source")
        if bundle.stat().st_size > MAX_BUNDLE:
            raise ValueError("Source history exceeds 8 MiB bundle limit; use a smaller authorized product repository")
        return {"repositoryRef": repo, "sourceRevision": revision,
                "bundleBase64": base64.b64encode(bundle.read_bytes()).decode()}


def import_candidate(tmp, body, require_current=True):
    repo = gh.validate_repo_ref(body.get("repositoryRef", ""))
    base, commit = sha(body.get("baseCommitSha")), sha(body.get("finalCommitSha"))
    root = clone(tmp, repo)
    if require_current and git(root, "rev-parse", "origin/HEAD") != base:
        raise PermissionError("Default branch changed since approved source; re-scope and re-test")
    raw = body.get("candidateBundleBase64", "")
    if not isinstance(raw, str) or len(raw) > MAX_BUNDLE * 4 // 3 + 8:
        raise ValueError("Candidate bundle exceeds limit")
    data = base64.b64decode(raw, validate=True)
    bundle = Path(tmp)/"candidate.bundle"
    bundle.write_bytes(data)
    git(root, "bundle", "verify", str(bundle))
    # Fetch only the expected commit; extra bundle refs are not trusted or published.
    git(root, "fetch", str(bundle), commit)
    if git(root, "rev-parse", "FETCH_HEAD") != commit:
        raise PermissionError("Candidate object mismatch")
    git(root, "merge-base", "--is-ancestor", base, commit)
    gh._run_repository_guard(str(root), commit)
    git(root, "-c", "core.autocrlf=false", "-c", "filter.lfs.required=false", "checkout", "--detach", commit)
    return root, repo, base, commit


def publish(body):
    branch = gh.validate_feature_branch(body.get("branchName", ""))
    with tempfile.TemporaryDirectory(prefix="nd-publish-") as tmp:
        root, repo, base, commit = import_candidate(tmp, body)
        # Immutable retry is allowed; never replace another proposal branch.
        existing = git(root, "ls-remote", "origin", "refs/heads/"+branch, repo_ref=repo)
        if existing and existing.split()[0] != commit:
            raise PermissionError("Proposal branch already points to a different commit")
        git(root, "push", "origin", commit+":refs/heads/"+branch, repo_ref=repo)
        pr_url = ""
        local=repo=="human-centered-computing/nextcode" and bool(os.environ.get("NEXTDEVELOPER_NEXTCODE_LOCAL_URL"))
        if not local and gh.check_gh_cli_authenticated():
            result = subprocess.run(["gh", "pr", "create", "--draft", "--repo", repo, "--head", branch,
                                     "--title", str(body.get("title", "NextDeveloper reviewed proposal"))[:180],
                                     "--body", "Exact human-approved candidate: " + commit],
                                    env=gh._git_env(repo), capture_output=True, text=True, timeout=30)
            if result.returncode == 0:
                pr_url = result.stdout.strip()
        return {"repositoryRef": repo, "storageBackend":"LOCAL_NEXTCODE" if local else "GITHUB", "githubSyncPending":local,
                "baseCommitSha": base, "pushedCommitSha": commit,
                "branchName": branch, "pullRequestUrl": pr_url,
                "comparePrUrl": "" if local else gh._https_url(repo)+"/compare/"+base+"..."+branch}


def _profile(repo_ref, profile_name):
    repo = gh.validate_repo_ref(repo_ref)
    config_file = os.environ.get("NEXTDEVELOPER_RELEASE_PROFILES", "")
    if not config_file:
        raise PermissionError("No operator release profiles configured")
    profile = json.loads(Path(config_file).read_text()).get(profile_name)
    if not profile or profile.get("repositoryRef") != repo:
        raise PermissionError("Release profile does not authorize this repository")
    argv = profile.get("driver")
    if (not isinstance(argv,list) or not argv or not all(isinstance(a,str) for a in argv)
            or not Path(argv[0]).is_absolute() or not Path(argv[0]).is_file()):
        raise ValueError("Configure an absolute trusted release driver")
    return repo, profile


def _descriptor(repo, profile):
    fingerprint=hashlib.sha256(json.dumps(profile,sort_keys=True).encode())
    for argument in profile["driver"]:
        path=Path(argument)
        if path.is_absolute() and path.is_file():
            fingerprint.update(hashlib.sha256(path.read_bytes()).digest())
    return {"profileDigest":fingerprint.hexdigest(),"environment":profile.get("environment","staging"),"repositoryRef":repo}


def describe(repo_ref, profile_name):
    return _descriptor(*_profile(repo_ref, profile_name))


def release(body):
    """Drivers receive argv, not a shell command, and must return a revision-bound JSON receipt."""
    action = body.get("action")
    if action not in ("verify", "deploy", "rollback", "status"):
        raise ValueError("Unknown delivery action")
    repo, profile = _profile(body.get("repositoryRef", ""),body.get("profile"))
    descriptor=_descriptor(repo,profile)
    if body.get("profileDigest") != descriptor["profileDigest"]:
        raise PermissionError("Release profile changed; obtain fresh scope and human approval")
    argv=profile["driver"]
    request_id = body.get("requestId", "")
    if not re.fullmatch(r"[A-Za-z0-9-]{1,128}", request_id):
        raise ValueError("A stable release request ID is required")
    with tempfile.TemporaryDirectory(prefix="nd-release-") as tmp:
        if action in ("rollback", "status"):
            # Recovery must work during a GitHub outage. The driver checks its persisted exact request.
            commit=sha(body.get("finalCommitSha"))
            root=Path(tmp)/"recovery";root.mkdir()
        else:
            root, repo, base, commit = import_candidate(tmp, body, require_current=action == "verify")
        # Trusted driver receives an immutable request on stdin. No generated arguments or shell.
        request = {"action": action, "requestId": request_id, "repositoryRef": repo,
                   "commitSha": commit, "workspace": str(root), "environment": profile.get("environment", "staging")}
        env = {"PATH": "/usr/local/bin:/usr/bin:/bin", "HOME": tmp}
        env.update({str(k): str(v) for k,v in profile.get("environmentVariables", {}).items()})
        with tempfile.TemporaryFile() as output, tempfile.TemporaryFile() as errors:
            proc = subprocess.Popen(argv, stdin=subprocess.PIPE, stdout=output, stderr=errors,
                                    cwd=tmp, env=env, start_new_session=True)
            try:
                proc.communicate(json.dumps(request).encode(), timeout=min(int(profile.get("timeoutSeconds", 300)), 600))
            except subprocess.TimeoutExpired:
                import signal
                os.killpg(proc.pid, signal.SIGKILL)
                proc.wait()
                raise RuntimeError("Release driver timed out; reconcile status before retry")
            if proc.returncode:
                raise RuntimeError("Release driver failed; reconcile status before retry")
            output.seek(0)
            result = json.loads(output.read(65537))
        if (not isinstance(result, dict) or result.get("commitSha") != commit
                or result.get("requestId") != request_id or result.get("action") != action
                or result.get("passed") is not True):
            raise PermissionError("Release driver did not attest successful action for this exact request and commit")
        expected={"verify":{"VERIFIED"},"deploy":{"DEPLOYED"},"rollback":{"ROLLED_BACK"},"status":{"DEPLOYED","ROLLED_BACK"}}
        if result.get("status") not in expected[action]:
            raise PermissionError("Driver receipt has no confirmed runtime status")
        return result

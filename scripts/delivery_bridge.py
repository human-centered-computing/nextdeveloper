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
from urllib.parse import urlsplit
import github_bridge as gh

MAX_BUNDLE = 8 * 1024 * 1024
SHA = re.compile(r"^[0-9a-f]{40}$")
NEXTCODE = "human-centered-computing/nextcode"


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


def delivery_repo(value):
    repo = gh.validate_repo_ref(value)
    return NEXTCODE if repo.lower() == NEXTCODE else repo


def delivery_origin(repo):
    if repo == NEXTCODE:
        local = os.environ.get("NEXTDEVELOPER_NEXTCODE_LOCAL_URL", "").strip()
        if not local:
            raise PermissionError("Institution NextCode is not configured; no GitHub fallback")
        parsed = urlsplit(local)
        host = (parsed.hostname or "").rstrip(".").lower()
        if (not host or host == "github.com" or host.endswith(".github.com")
                or host == "githubusercontent.com" or host.endswith(".githubusercontent.com")):
            raise PermissionError("Institution NextCode route must not target GitHub")
        if (parsed.scheme != "ssh" or parsed.username != "git" or parsed.password is not None
                or parsed.query or parsed.fragment or parsed.path != "/"+NEXTCODE+".git"):
            raise ValueError("Institution NextCode requires its explicit SSH repository URL")
    return gh._ssh_url(repo)


def clone(root, repo):
    git(root, "clone", "--no-checkout", "--filter=blob:none", "--no-tags", delivery_origin(repo), str(Path(root)/"repo"), repo_ref=repo)
    return Path(root)/"repo"


def source(repo_ref, revision):
    repo = delivery_repo(repo_ref)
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
    repo = delivery_repo(body.get("repositoryRef", ""))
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
    prefix=body.get("workspacePath","")
    if prefix:
        prefix=workspace_path(prefix)
        changed=git(root,"diff","--name-only","-z",base+".."+commit,repo_ref=repo)
        if any(path and not path.startswith(prefix+"/") for path in changed.split("\0")):
            raise PermissionError("Candidate changed files outside the approved application")
        scoped_files(root,commit,prefix,repo)
        git(root,"sparse-checkout","init","--no-cone",repo_ref=repo)
        git(root,"sparse-checkout","set","--no-cone","/"+prefix+"/",repo_ref=repo)
    else:gh._run_repository_guard(str(root), commit)
    git(root, "-c", "core.autocrlf=false", "-c", "filter.lfs.required=false", "checkout", "--detach", commit)
    return root, repo, base, commit


def publication_handoff(repo, base, commit, branch, prefix):
    # This identifies release material, not publication approval or author credit.
    material = {"schema": "nextdeveloper-nextcode-handoff-v1",
                "repositoryRef": repo, "workspacePath": workspace_path(prefix),
                "baseCommitSha": base, "finalCommitSha": commit, "localBranch": branch}
    digest = hashlib.sha256(json.dumps(material, sort_keys=True, separators=(",", ":")).encode()).hexdigest()
    return {**material, "materialDigest": digest, "status": "AWAITING_GITHUB_APPROVAL"}


def publish(body):
    branch = gh.validate_feature_branch(body.get("branchName", ""))
    requested_repo = delivery_repo(body.get("repositoryRef", ""))
    local = requested_repo == NEXTCODE
    if local:
        # Check the declared institution route and application scope before any clone, push, or PR.
        delivery_origin(requested_repo)
        workspace_path(body.get("workspacePath", ""))
    with tempfile.TemporaryDirectory(prefix="nd-publish-") as tmp:
        root, repo, base, commit = import_candidate(tmp, body)
        # Immutable retry is allowed; never replace another proposal branch.
        existing = git(root, "ls-remote", "origin", "refs/heads/"+branch, repo_ref=repo)
        if existing and existing.split()[0] != commit:
            raise PermissionError("Proposal branch already points to a different commit")
        git(root, "push", "origin", commit+":refs/heads/"+branch, repo_ref=repo)
        handoff = None
        if local:
            ref = "refs/heads/" + branch
            if git(root, "ls-remote", "--exit-code", "origin", ref, repo_ref=repo).split() != [commit, ref]:
                raise PermissionError("Local NextCode did not verify the exact saved branch; reconcile before retry")
            handoff = publication_handoff(repo, base, commit, branch, body["workspacePath"])
        pr_url = ""
        if not local and gh.check_gh_cli_authenticated():
            result = subprocess.run(["gh", "pr", "create", "--draft", "--repo", repo, "--head", branch,
                                     "--title", str(body.get("title", "NextDeveloper reviewed proposal"))[:180],
                                     "--body", "Exact human-approved candidate: " + commit],
                                    env=gh._git_env(repo), capture_output=True, text=True, timeout=30)
            if result.returncode == 0:
                pr_url = result.stdout.strip()
        receipt = {"repositoryRef": repo, "storageBackend":"LOCAL_NEXTCODE" if local else "GITHUB", "githubSyncPending":local,
                "baseCommitSha": base, "pushedCommitSha": commit,
                "branchName": branch, "pullRequestUrl": pr_url,
                "comparePrUrl": "" if local else gh._https_url(repo)+"/compare/"+base+"..."+branch}
        if local:
            receipt["nextCodeHandoff"] = handoff
        return receipt


def save_nextcode(body):
    if delivery_repo(body.get("repositoryRef", "")) != NEXTCODE:
        raise PermissionError("This route only saves to institution NextCode")
    return publish(body)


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
                   "commitSha": commit, "workspace": str(root/body["workspacePath"] if body.get("workspacePath") and action in ("verify","deploy") else root), "environment": profile.get("environment", "staging")}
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


def workspace_path(value):
    value=gh.validate_rel_path(value)
    if not re.fullmatch(r'[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*',value) or len(value)>128:
        raise ValueError('Choose a normal product directory inside the repository')
    return value


def scoped_files(root, revision, prefix, repo):
    """Read only the explicitly approved application tree, never sibling products."""
    from importlib.util import spec_from_file_location,module_from_spec
    location=Path(__file__).resolve().parents[1]/'security/checks/repository_guard.py'
    spec=spec_from_file_location('delivery_scope_guard',location);guard=module_from_spec(spec);spec.loader.exec_module(guard)
    prefix=workspace_path(prefix);entries=[];total=0
    parts=prefix.split('/')
    for i in range(1,len(parts)+1):
        entry=git(root,'ls-tree',revision,'--','/'.join(parts[:i]),repo_ref=repo)
        if entry and not entry.startswith('040000 tree '):raise PermissionError('Application path is not a Git directory')
    listing=git(root,'ls-tree','-r','-z',revision,'--',prefix+'/',repo_ref=repo)
    for line in listing.split('\0'):
        if not line:continue
        metadata,path=line.split('\t',1);mode,kind,oid=metadata.split()
        if not path.startswith(prefix+'/'):raise PermissionError('Source escaped application directory')
        relative=gh.validate_rel_path(path[len(prefix)+1:])
        if any(part.lower()=='.git' for part in relative.split('/')):raise PermissionError('Git metadata is not application source')
        if mode not in ('100644','100755') or kind!='blob' or guard.blocked_path(relative):
            raise PermissionError('Application contains a restricted file or special Git entry')
        size=int(git(root,'cat-file','-s',oid,repo_ref=repo))
        total+=size
        if size>65536 or total>256*1024 or len(entries)>=200:raise ValueError('Application text snapshot exceeds bounds')
        # Avoid text-mode replacement and preserve exact trailing newlines.
        env=gh._git_env(repo);env.update(GIT_CONFIG_GLOBAL='/dev/null',GIT_CONFIG_NOSYSTEM='1',GIT_NO_REPLACE_OBJECTS='1')
        proc=subprocess.run([gh._git_bin(),'-C',str(root),'cat-file','blob',oid],capture_output=True,env=env,timeout=30,check=True)
        data=proc.stdout
        if b'\0' in data or data.startswith(b'version https://git-lfs.github.com/spec/v1\n'):
            raise PermissionError('Unsupported binary/LFS application file')
        if any(pattern.search(data) or pattern.search(path.encode()) for pattern in guard.SECRET_RULES.values()):
            raise PermissionError('Application snapshot contains a secret pattern')
        entries.append({'path':relative,'content':data.decode('utf-8'),'executable':mode=='100755'})
    return entries


def scoped_source(repo_ref,revision,prefix):
    repo=delivery_repo(repo_ref);revision=sha(revision);prefix=workspace_path(prefix)
    with tempfile.TemporaryDirectory(prefix='nd-scoped-source-') as tmp:
        root=clone(tmp,repo);git(root,'merge-base','--is-ancestor',revision,'origin/HEAD',repo_ref=repo)
        files=scoped_files(root,revision,prefix,repo)
        return {'kind':'SCOPED_SNAPSHOT','repositoryRef':repo,'sourceRevision':revision,'workspacePath':prefix,'files':files}


def candidate(body):
    repo=delivery_repo(body.get('repositoryRef',''));base=sha(body.get('baseCommitSha'))
    prefix=workspace_path(body.get('workspacePath',''));branch=gh.validate_feature_branch(body.get('branchName',''))
    files=body.get('files')
    if not isinstance(files,list) or not files or len(files)>200:raise ValueError('Expected a bounded application snapshot')
    with tempfile.TemporaryDirectory(prefix='nd-scoped-candidate-') as tmp:
        root=clone(tmp,repo);git(root,'cat-file','-e',base+'^{commit}',repo_ref=repo)
        original=scoped_files(root,base,prefix,repo)
        # Sparse checkout keeps unrelated products out of the execution/build workspace.
        git(root,'sparse-checkout','init','--no-cone',repo_ref=repo)
        git(root,'sparse-checkout','set','--no-cone','/'+prefix+'/',repo_ref=repo)
        git(root,'checkout','-b',branch,base,repo_ref=repo)
        total=0;seen=set()
        for item in files:
            rel=gh.validate_rel_path(item.get('path',''));value=item.get('content')
            if rel in seen or not isinstance(value,str):raise ValueError('Duplicate/invalid application file')
            seen.add(rel);total+=len(value.encode())
            if len(value.encode())>65536 or total>256*1024:raise ValueError('Application snapshot exceeds bounds')
            if any(part.lower()=='.git' for part in rel.split('/')):raise PermissionError('Git metadata write rejected')
            target=root/prefix/rel
            if not target.resolve().is_relative_to(root.resolve()/prefix):raise PermissionError('Application write escaped scope')
            target.parent.mkdir(parents=True,exist_ok=True);target.write_text(value)
        # Keep original files not mentioned by this patch. Never delete sibling products.
        git(root,'config','user.name','NextDeveloper Scoped Worker');git(root,'config','user.email','worker@nextdeveloper.local.invalid')
        git(root,'add','--sparse','--',prefix+'/',repo_ref=repo)
        git(root,'commit','--allow-empty','-m','Scoped NextDeveloper candidate',repo_ref=repo)
        commit=git(root,'rev-parse','HEAD');snapshot=scoped_files(root,commit,prefix,repo)
        diff=git(root,'diff',base+'..'+commit,'--',prefix+'/',repo_ref=repo)
        bundle=Path(tmp)/'candidate.bundle';git(root,'bundle','create',str(bundle),'HEAD','^'+base,repo_ref=repo)
        if bundle.stat().st_size>MAX_BUNDLE:raise ValueError('Candidate bundle exceeds limit')
        return {'baseCommitSha':base,'finalCommitSha':commit,'workspacePath':prefix,'files':snapshot,'unifiedDiff':diff,
                'candidateBundleBase64':base64.b64encode(bundle.read_bytes()).decode(),
                'securityScan':{'revision':commit,'scope':prefix,'status':'passed','findings':[]}}

"""Opt-in, bounded NextRoadmap proposal transport. No merge or main write."""
from __future__ import annotations
import os
import re
import subprocess
import tempfile
import delivery_bridge as delivery
import github_bridge as gh

REPO = "human-centered-computing/nextroadmap"
UUID = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
MAX_BYTES = 48 * 1024

def canonical_path(module, project):
    allowed = {m.strip() for m in os.environ.get("NEXTDEVELOPER_ROADMAP_MODULES", "").split(",") if m.strip()}
    if not isinstance(module, str) or not re.fullmatch(r"Next[A-Za-z0-9]{1,72}", module) or module not in allowed:
        raise PermissionError("Canonical roadmap module is not explicitly allowed by the operator")
    if not isinstance(project, str) or not UUID.fullmatch(project):
        raise ValueError("Canonical analysis requires a project UUID")
    return module + "/" + project + ".md"

def git(root, *args):
    return delivery.git(root, *args, repo_ref=REPO)

def raw_git(root, *args, data=None):
    env=gh._git_env(REPO)
    env.update({"GIT_CONFIG_GLOBAL":"/dev/null","GIT_CONFIG_NOSYSTEM":"1","GIT_NO_REPLACE_OBJECTS":"1"})
    p=subprocess.run([gh._git_bin(),"-c","core.hooksPath=/dev/null","-C",str(root),*args],input=data,env=env,capture_output=True,timeout=60)
    if p.returncode:
        raise RuntimeError("Roadmap Git operation failed")
    return p.stdout

def file_at(root, base, path):
    if git(root,"cat-file","-t",base+":"+path.split("/")[0])!="tree":
        raise PermissionError("Existing canonical module directory required")
    row=git(root,"ls-tree",base,"--",path)
    if not row:
        return "", ""
    meta, actual=row.split("\t",1)
    mode,kind,blob=meta.split()
    if actual!=path or kind!="blob" or mode!="100644":
        raise PermissionError("Only regular Markdown analysis files are allowed")
    if int(git(root,"cat-file","-s",blob))>MAX_BYTES:
        raise ValueError("Existing analysis exceeds supported size")
    return blob,raw_git(root,"cat-file","blob",blob).decode("utf-8")

def read(body):
    path=canonical_path(body.get("module"),body.get("projectId"))
    with tempfile.TemporaryDirectory(prefix="nd-roadmap-") as tmp:
        root=delivery.clone(tmp,REPO)
        base=git(root,"rev-parse","origin/HEAD")
        blob,content=file_at(root,base,path)
        return {"path":path,"baseCommitSha":base,"blobSha":blob,"content":content,"status":"FOUND" if blob else "ABSENT"}

def propose(body):
    path=canonical_path(body.get("module"),body.get("projectId"))
    expected=delivery.sha(body.get("expectedBase"))
    old_blob=body.get("expectedBlob","")
    if old_blob: delivery.sha(old_blob)
    content=body.get("content")
    if not isinstance(content,str) or not content.strip() or len(content.encode("utf-8"))>MAX_BYTES:
        raise ValueError("Analysis must be bounded UTF-8 Markdown")
    report=body.get("reportId")
    if not isinstance(report,str) or not UUID.fullmatch(report):
        raise ValueError("An exact approved report identifier is required")
    branch=gh.validate_feature_branch("nd/roadmap-"+body["projectId"]+"-"+report)
    with tempfile.TemporaryDirectory(prefix="nd-roadmap-proposal-") as tmp:
        root=delivery.clone(tmp,REPO)
        base=git(root,"rev-parse","origin/HEAD")
        blob,prior=file_at(root,base,path)
        if base!=expected or blob!=old_blob:
            raise PermissionError("Roadmap changed; reread and reconcile the current analysis before proposing")
        # Preserve the existing analysis and decisions verbatim. Add a new reviewed section only.
        if prior.endswith(content):
            return {"path":path,"baseCommitSha":base,"blobSha":blob,"status":"UNCHANGED","proposalCommitSha":base}
        complete=(prior+"\n\n---\n\n"+content) if prior else content
        if len(complete.encode("utf-8"))>MAX_BYTES:
            raise ValueError("Combined analysis exceeds the supported size; reconcile manually")
        new_blob=raw_git(root,"hash-object","-w","--stdin",data=complete.encode("utf-8")).decode().strip()
        if new_blob==blob:
            return {"path":path,"baseCommitSha":base,"blobSha":blob,"status":"UNCHANGED","proposalCommitSha":base}
        previous=git(root,"ls-remote","origin","refs/heads/"+branch)
        if previous:
            commit=previous.split()[0]
            git(root,"fetch","origin",branch)
            if git(root,"rev-parse",commit+"^")!=base or file_at(root,commit,path)[0]!=new_blob or git(root,"diff","--name-only",base,commit)!=path:
                raise PermissionError("Existing proposal branch has different content or base")
        else:
            git(root,"read-tree",base)
            git(root,"update-index","--add","--cacheinfo","100644,"+new_blob+","+path)
            tree=git(root,"write-tree")
            commit=git(root,"-c","user.name=NextDeveloper Governed Publisher","-c","user.email=publisher@nextdeveloper.local.invalid","commit-tree",tree,"-p",base,"-m","docs: propose canonical project analysis")
            if git(root,"diff","--name-only",base,commit)!=path:
                raise PermissionError("Roadmap proposal changed outside its one authorized file")
            gh._run_repository_guard(str(root),commit)
            # A concurrent default-branch change does not overwrite anything; require reread.
            if git(root,"ls-remote","origin","HEAD").split()[0]!=base:
                raise PermissionError("Roadmap changed before proposal publication")
            git(root,"push","origin",commit+":refs/heads/"+branch)
        # A proposal branch is not a reviewed canonical record. Open only a draft PR.
        pr=""
        if gh.check_gh_cli_authenticated():
            result=subprocess.run(["gh","pr","create","--draft","--repo",REPO,"--head",branch,"--title","Review project analysis "+body["projectId"],"--body","AI-assisted proposal; independent human review is required."],env=gh._git_env(REPO),capture_output=True,text=True,timeout=30)
            if result.returncode==0: pr=result.stdout.strip()
            else:
                existing=subprocess.run(["gh","pr","view",branch,"--repo",REPO,"--json","url","--jq",".url"],env=gh._git_env(REPO),capture_output=True,text=True,timeout=30)
                if existing.returncode==0:pr=existing.stdout.strip()
        return {"path":path,"baseCommitSha":base,"blobSha":new_blob,"proposalCommitSha":commit,"branchName":branch,
                "pullRequestUrl":pr,"comparePrUrl":gh._https_url(REPO)+"/compare/"+base+"..."+branch,
                "status":"DRAFT_PR" if pr else "PROPOSAL_BRANCH_ONLY"}

#!/usr/bin/env python3
"""Small offline snapshot guard; not a comprehensive secret scanner."""
import argparse
import json
import re
import subprocess
import sys

MAX_BLOB = 10 * 1024 * 1024
SECRET_RULES = {
    "private-key-header": re.compile(rb"-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY-----"),
    "github-token-pattern": re.compile(rb"(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,})"),
    "aws-access-key-pattern": re.compile(rb"\b(?:AKIA|ASIA)[A-Z0-9]{16}\b"),
}
REFERENCE = re.compile(r"(?:[0-9a-f]{40}|[0-9a-f]{64})\Z")


def git(repo, *args):
    return subprocess.run(
        ["git", "--no-replace-objects", "-C", repo, *args], check=True, stdout=subprocess.PIPE,
        stderr=subprocess.PIPE, timeout=30,
    ).stdout


def blocked_path(path):
    name = path.rsplit("/", 1)[-1].lower()
    if name in {".env.example", ".env.sample", ".env.template"}:
        return False
    return (name == ".env" or name.startswith(".env.")
            or name in {"id_rsa", "id_ed25519", "id_ecdsa", "credentials.json",
                        ".npmrc", ".netrc", ".pypirc"}
            or name.endswith((".key", ".p12", ".pfx", ".jks", ".kdbx")))


def scan(repo, revision):
    if not REFERENCE.fullmatch(revision):
        raise ValueError("Use a full lowercase commit SHA.")
    commit = git(repo, "rev-parse", "--verify", revision + "^{commit}").decode().strip()
    if commit != revision:
        raise ValueError("The supplied SHA must identify the exact commit.")
    findings = []
    entries = git(repo, "ls-tree", "-r", "-z", commit).split(b"\0")
    for entry in entries:
        if not entry:
            continue
        meta, raw_path = entry.split(b"\t", 1)
        mode, typ, oid = meta.decode("ascii").split()
        path = raw_path.decode("utf-8", errors="surrogateescape")
        # A suspicious filename may itself contain a token. Redact matches there too.
        report_path = raw_path
        for pattern in SECRET_RULES.values():
            report_path = pattern.sub(b"[REDACTED]", report_path)
        def record(rule):
            findings.append({"rule": rule, "path": report_path.decode("utf-8", errors="surrogateescape")})
        if blocked_path(path):
            record("restricted-filename")
        if mode in {"120000", "160000"} or typ != "blob":
            record("manual-review-special-entry")
            continue
        size = int(git(repo, "cat-file", "-s", oid))
        if size > MAX_BLOB:
            record("manual-review-large-blob")
            continue
        data = git(repo, "cat-file", "blob", oid)
        if data.startswith(b"version https://git-lfs.github.com/spec/v1\n"):
            record("manual-review-lfs-object")
        for rule, pattern in SECRET_RULES.items():
            if pattern.search(data) or pattern.search(raw_path):
                record(rule)
    return {"revision": commit, "findings": findings,
            "status": "failed" if findings else "passed"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", default=".")
    parser.add_argument("--revision", required=True)
    args = parser.parse_args()
    try:
        result = scan(args.repo, args.revision)
    except (ValueError, OSError, subprocess.SubprocessError):
        print("Repository guard could not complete; do not treat as a pass.", file=sys.stderr)
        return 2
    # No secret values, excerpts, or Git stderr in the output.
    print(json.dumps(result, ensure_ascii=True))
    return 1 if result["findings"] else 0


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""Plan or create a fixed local-first module skeleton; never links or publishes it."""

import argparse
from contextlib import contextmanager
from hashlib import sha256
import json
import os
from pathlib import PurePosixPath
import re
import sys

SLUG = re.compile(r"[a-z][a-z0-9]*(?:-[a-z0-9]+)*", re.ASCII)
SCHEMA = "nextdeveloper-local-module-scaffold-v1"


def require_slug(value):
    if not isinstance(value, str) or not 1 <= len(value) <= 40 or not SLUG.fullmatch(value):
        raise ValueError("Use a lowercase module slug, up to 40 characters")
    return value


def files(slug):
    slug = require_slug(slug)
    manifest = {
        "schema": SCHEMA,
        "moduleId": slug,
        "sourceState": "LOCAL_ONLY",
        "nextCodeLinked": False,
        "githubLinked": False,
        "publicationAuthorized": False,
    }
    return {
        "README.md": (
            f"# {slug}\n\nLocal skeleton. Not installed, linked, or published.\n"
            "The fixed smoke fixture may be run locally with `python3 -m unittest test_smoke.py`.\n"
            "Repository attachment, installation, and publication are separate actions.\n"
        ).encode(),
        "module.json": (json.dumps(manifest, sort_keys=True, indent=2) + "\n").encode(),
        "module.py": (
            '"""Local module contract fixture; no service endpoints or runtime side effects."""\n\n'
            "def describe():\n"
            f"    return {{'module': {slug!r}, 'state': 'skeleton'}}\n"
        ).encode(),
        "test_smoke.py": (
            "import unittest\n\nfrom module import describe\n\n\n"
            "class SkeletonSmoke(unittest.TestCase):\n"
            "    def test_fixed_module_descriptor(self):\n"
            f"        self.assertEqual(describe(), {{'module': {slug!r}, 'state': 'skeleton'}})\n"
        ).encode(),
    }


def plan(slug):
    tree = files(slug)
    return {
        "schema": SCHEMA,
        "scope": slug,
        "files": {path: sha256(data).hexdigest() for path, data in sorted(tree.items())},
        "workspaceUpdated": False,
        "testsRun": False,
        "installed": False,
        "nextCodeLinked": False,
        "githubLinked": False,
        "publicationAuthorized": False,
    }


@contextmanager
def physical_directory(absolute):
    """Open the operator-selected parent component by component without symlinks."""
    path = PurePosixPath(absolute)
    if not path.is_absolute() or path.parts[0] != "/" or not path.name or ".." in path.parts:
        raise ValueError("Select an existing, absolute physical workspace directory")
    flags = os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW
    fd = os.open("/", flags)
    try:
        for part in path.parts[1:]:
            follow = os.open(part, flags, dir_fd=fd)
            os.close(fd)
            fd = follow
        yield fd
    finally:
        os.close(fd)


def create(parent_fd, slug):
    """Create only the fixed files in one exclusively acquired fresh scope."""
    slug = require_slug(slug)
    tree = files(slug)
    parent_status = os.fstat(parent_fd)
    if parent_status.st_uid != os.geteuid() or parent_status.st_mode & 0o022:
        raise PermissionError("Choose a workspace owned by the local user and not writable by other users")
    os.mkdir(slug, mode=0o700, dir_fd=parent_fd)
    # If anything fails after mkdir, leave the isolated partial scope in place.
    # No cleanup guesses and no retry/overwrite against an existing directory.
    scope = os.open(slug, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW, dir_fd=parent_fd)
    try:
        for name, data in tree.items():
            fd = os.open(name, os.O_WRONLY | os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW, 0o600, dir_fd=scope)
            with os.fdopen(fd, "wb") as output:
                output.write(data)
    finally:
        os.close(scope)
    return {**plan(slug), "workspaceUpdated": True}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("module")
    parser.add_argument("--existing-local-parent")
    parser.add_argument("--apply-local", action="store_true",
                        help="Explicitly authorize creation of one new directory, with no Git operation")
    args = parser.parse_args(argv)
    if args.apply_local != (args.existing_local_parent is not None):
        parser.error("Use --apply-local and --existing-local-parent together; otherwise only plan")
    try:
        if args.apply_local:
            with physical_directory(args.existing_local_parent) as parent:
                result = create(parent, args.module)
        else:
            result = plan(args.module)
    except (ValueError, OSError) as error:
        detail = str(error) if isinstance(error, ValueError) else "Selected directory unavailable, already exists, or unsafe"
        print(f"Local scaffold not completed: {detail}. No remote operation attempted.", file=sys.stderr)
        return 2
    print(json.dumps(result, indent=2, sort_keys=True))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

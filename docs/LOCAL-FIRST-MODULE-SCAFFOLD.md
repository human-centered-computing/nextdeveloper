# Local-first module scaffold seam

The native NextDeveloper to NextCode handoff uses an existing scoped source
revision; it is not the initial creation step. This standalone offline seam
allows a bounded first step before there is any Git repository. It is not wired
to the portal, project-intake service, a provider, a worker, or an installer.

Inspect a plan with no write:

```sh
python3 -I scripts/local_module_scaffold.py next-draft
```

An operator can explicitly create the fixed skeleton in one fresh directory
under a pre-existing, physically addressed local parent they control. Do not
supply credentials, or make this command callable through a web API. On macOS
use the physical path (for example, under `/private/tmp`, not the `/tmp`
symlink). The selected parent must not be shared with untrusted writers.

```sh
python3 -I scripts/local_module_scaffold.py next-draft \
  --existing-local-parent /absolute/local/workspace --apply-local
```

It does not execute, install, initialize Git, attach NextCode, authenticate,
communicate externally or infer approval to publish. The plan/receipt shows
file SHA-256 values and explicit unset capabilities. The output is a Python
descriptor with a fixed offline smoke test, not the implementation of a
requested production module. A partial failure intentionally leaves only the
new directory for inspection; applying again cannot overwrite it. Later
NextCode import or GitHub movement would be separately authorized, audited,
and tested; neither exists in this seam.

The selected parent must be owned by the local user with no group/other write access.
Detach to a private starter directory first; any later shared workspace link is a new action.

# NextCode source center and local Git

Status: local Docker pilot, not a production server deployment or independently approved release.
This decision supersedes the earlier independent-product-repository layout: application source belongs
in `nextcode/<ApplicationName>/`, identically on a workstation, the private Forgejo server and GitHub.
The existing independent repositories and their histories remain intact for provenance and transition.

## Local service

`docker compose up -d --wait` starts pinned Forgejo in a non-root container, without the Docker socket.
HTTP is http://127.0.0.1:8220 and SSH is 127.0.0.1:2224. Registration is disabled and repositories are private.
`python3.10 tools/bootstrap_local.py` creates the private `human-centered-computing/nextcode` repository,
a local administrator and dedicated workstation SSH key. Credentials remain in ignored `.runtime/`
with restrictive permissions. The local admin is a pilot bootstrap identity, not NextID SSO.
The `local` Git remote points to Forgejo; `origin` remains GitHub.

After an explicit commit on a feature branch:

```sh
python3.10 tools/sync_git.py save-local --branch feat/my-application
python3.10 tools/sync_git.py compare --branch feat/my-application
python3.10 tools/sync_git.py publish --branch feat/my-application
```

All commands save the selected branch locally first. `save-local` never contacts GitHub.
Comparison reports equal, new branch, local ahead, GitHub ahead, diverged or GitHub unavailable.
Publication never force-pushes, merges or updates main. Resolve divergence with a reviewed merge;
a disconnected fetch is never evidence that a remote branch does not exist. Initial SSH trust is
established by bootstrap validation; subsequent operations require the known host key.
This covers Git commits/branches, not GitHub issues, review metadata, LFS payloads or package caches.
Offline source control does not imply an offline build or AI provider is available.

## Applications

`python3.10 tools/nextcode.py import NextExample --source ../nextexample --revision <commit>` imports
an exact committed snapshot after restricted-path, secret-pattern and archive validation. It never
copies untracked/dirty files or overwrites an existing application. Each `.nextcode-source.json`
records the source repository/revision and dirty-worktree status; `docs/import-status.json` records
this initial migration. Original history is retained at the source URL, not merged into this monorepo.
Review and commit any uncommitted Gemini work separately before migrating it. Source imports are
not a claim that all applications have been built, tested or integrated from the new directory.

Run application commands from their own folder. For an application-owned Compose file use:
`python3.10 tools/nextcode.py compose NextExample config` (or `up -d`). Institution deployment
configuration remains in NextConfig and must point build contexts at NextCode explicitly before
switching an existing service. Existing running NextLife services are not replaced by this pilot.

## NextDeveloper routing

The NextDeveloper change sends code publication to `human-centered-computing/nextcode` under one
validated application folder. For existing tasks the product repository basename determines the
application name; for tasks scoped to NextCode, use a stable application-name title. Explicit
`targetSubdir` is supported on the publication API and must be a single application name.
Specialist analysis/evidence remains in its existing specialist repository. Changing only publication
does not yet make the producer's synthetic baseline a real application checkout.

Configure the host bridge (not a provider container) with:

```sh
NEXTDEVELOPER_NEXTCODE_LOCAL_URL=ssh://git@127.0.0.1:2224/human-centered-computing/nextcode.git
NEXTDEVELOPER_NEXTCODE_SSH_KEY=/absolute/path/nextcode/.runtime/local_git_ed25519
NEXTDEVELOPER_NEXTCODE_KNOWN_HOSTS=/absolute/path/nextcode/.runtime/known_hosts
```

This selects local NextCode as the primary code backend even during a GitHub outage. Local push
results explicitly report `storageBackend=LOCAL_NEXTCODE` and `githubSyncPending=true`; they are
not GitHub publication evidence. Synchronization back to GitHub remains explicit. Other specialist
repositories are still GitHub-backed and can block their own stages during an outage.
The bridge must be restarted with these settings; adding files alone does not reconfigure a live process.

### Explicit handoff from institution-local development

For release-bound NextCode delivery, the host bridge now rejects a missing institution-local
route instead of falling back to GitHub. It also rejects GitHub hostnames used as a local alias.
The existing `publish` operation in the governed delivery API saves the exact approved candidate
as an isolated branch in NextCode, not an external publication. The bridge verifies the local
remote ref before issuing `nextCodeHandoff`: the application path, base and exact final commit,
local branch and SHA-256 material identity. The status is `AWAITING_GITHUB_APPROVAL`, and no GitHub
comparison URL or PR is created by this local save.

The product UI uses `POST /api/v1/tasks/{taskId}/delivery/save-nextcode`, a local-only route.
It requires an authenticated and authorized human, a fresh NextProject source when bound,
a NextCode application binding, and an independently approved exact candidate. The UI shows
the action only when the backend advertises the capability. An old backend cannot silently
fall back to the generic publication action.

The handoff is evidence of a saved revision, not a GitHub approval, deployment approval or a
signature. Human contributors and AI assistance remain distinct in private NextDeveloper
revision evidence; the handoff does not automatically publish contributor identities or claim
Git author identity is credit. GitHub release for a NextCode-managed candidate remains a
separate explicit decision; a governed external publish operation and NextContribution
synchronization are not implemented by this handoff.

### Synthetic browser preview on a workstation

Run `python3.10 examples/local-nextcode-handoff-preview.py` and open
`http://127.0.0.1:18732/` on that workstation. Open the synthetic project, then create its
NextCode branch. The preview uses the governed delivery code and a temporary bare Git repository;
it verifies the branch and displays its commit and handoff identity. The temporary fixture is
discarded on exit. It does not start or connect to NextProject, the institutional NextCode
instance, model providers, or GitHub, and is not a production deployment.

## Server deployment and persistence

Use the same Compose file on the institution server, with reviewed environment overrides for the
public HTTPS root URL, domain, SSH hostname/port and private bind address. Place behind the institution
TLS reverse proxy and firewall; do not expose the bootstrap HTTP service directly to the internet.
Server access, DNS, NextID client registration and a production backup destination are not configured
by the local pilot. NextID SSO and fine-grained project mapping remain deployment work.

`forgejo-data` and `forgejo-config` are named volumes and survive container recreation. They contain
repositories, SQLite, configuration and secret material: never commit/export them into GitHub.
Do not use `docker compose down -v`. Back up both volumes consistently while the NextCode service
is stopped, encrypt the backup outside this checkout, and test restoration into separate volumes
before a production rollout. Same-disk Docker storage is not an independent disaster-recovery backup.

References: [Forgejo Docker installation](https://forgejo.org/docs/latest/admin/installation/docker/).

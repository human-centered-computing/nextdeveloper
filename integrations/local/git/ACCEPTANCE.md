# Local Git pilot: acceptance and continuity

## Trust boundaries

- Initial setup is local-only, closed registration, private repos, no runner. Administrators, human maintainers, contributors, AI task identities and trusted check identities are different principals and credentials. Git author text or activity metrics are not proof of identity. Human attribution and AI assistance must be recorded separately.
- Configure a protected default branch, deny direct pushes, force pushes and deletion, require PR and fresh independent approval and trusted checks. Prevent contributor or agent control of reviewer/approval/status identities, app settings and deployment credentials. Set reviewer and merge permissions narrowly; test actual behavior. If no independent qualified reviewer is available or safe provider enforcement is absent, keep the change unmerged and do not release. An AI audit is supplemental evidence.
- Before enabling any CI, establish disposable job isolation, limited egress, no production secrets or host Docker socket, no writable trusted policy checkout, no privileged runner on shared infrastructure. Runner orchestration may use Docker on an isolated host; candidate containers do not receive daemon access. Consult [Forgejo Actions security](https://forgejo.org/docs/latest/admin/actions/security/) and [Docker secrets](https://docs.docker.com/compose/how-tos/use-secrets/).
- Prefer a trusted external check broker running human-approved policy from a separate checkout on the exact candidate SHA; a candidate-controlled workflow is only advisory. Revoke stale approvals on revision change. Ensure status writers cannot set the final human authorization. Do not assert capability until actual negative tests pass.

## Pilot tests (not performed)

1. Both Compose profiles validate/start using preloaded verified images on the target OS/architecture. Data persists on restart. DB port is not published; no anonymous access or open registration. Setup defaults are reviewed.
2. A developer/agent can propose a change but cannot push directly to protected main, alter branch policy, impersonate a reviewer, grant itself access, or delete/force-update main. Unauthorized pushes are rejected and main SHA remains unchanged.
3. A failure, missing trusted check, self-review, stale approval after candidate revision changes, or missing human approval prevents merge. A reviewed exact revision with independent evidence and separately authenticated human authorization merges. Test both UI and API paths and audit logs; no bypass held by the author.
4. Run repository guard from a trusted checkout; perform comprehensive secret, history, vulnerability, license and dependency checks prior to public release. Inspect special entries, LFS and artifacts securely.
5. Simulate GitHub loss using a disposable repo without production credentials. Complete local build/test and review or hold the proposal if approvals unavailable. Restore from backup and match exact SHA and required metadata. Reconnect and demonstrate reviewed conflict reconciliation and an HCC pull request. Record RPO/RTO observed.

## Backups, restoration and synchronization

Maintain independently protected backups, not just GitHub mirrors. Export Git refs/history and authorized Git LFS objects; issues/PR/reviews/projects/comments/attachments and important release artifacts require separate exports. Keep Forgejo app data, config and PostgreSQL consistent using [official backup guidance](https://forgejo.org/docs/latest/admin/setup/backup/); workstation SQLite also needs a consistent backup. Stop writes for an offline backup or verify an application/DB-consistent documented procedure. Store in encrypted, access-controlled locations with separate key custody and retention. Do not commit backups or credentials. Preserve a reviewed image manifest, Docker images, Maven artifacts and other dependencies; cache toolchains and review their licenses. Verify backups by restoring into a separately isolated disposable instance and running offline builds/tests; set retention and measurable RPO/RTO with the maintainer. Do not use docker compose down --volumes as normal shutdown.

## After pilot

Use a provider-neutral adapter and stable logical project/task/revision IDs; map local and GitHub IDs explicitly without confusing attribution. Human maintainer authorizes exports of private material and decides conflict resolution. Establish the trusted check authority before multi-user operation. Keep pilot in planned state until live evidence exists; no billing, deployment, root access, private credentials or visibility changes are authorized by these templates.

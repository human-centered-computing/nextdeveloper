# End-to-end delivery validation — 2026-12-03

Prepared with AI assistance. Automated validation is evidence, not independent human release
approval. The checks below were run locally before GitHub submission. No institution
production rollout was performed by this task.

## Passed checks

| Check | Observed result |
|---|---|
| `mvn -B verify` | 54 tests passed: 14 core, 40 service; no failures/errors/skips |
| Python 3.10 repository tests | 31 passed |
| Example product HTTP contract | 1 passed: healthy route and unknown-route rejection |
| Four-language UI resource validation | Passed; en/tr/de/ar key coverage and Arabic RTL retained |
| `node --check ui/public/app.js` | Passed |
| Local Compose configuration | `docker compose -f compose.yaml config --quiet` passed |
| Institution configuration | NextConfig JSON parsed; whitespace check passed |
| Current source snapshot guard | Passed, zero findings on temporary review snapshot `c810ec0fada771165beadacdd81bfa8f9a546bfc` (includes current tracked/untracked source; workspace Git index unchanged) |
| Actual Docker lifecycle smoke | Build, health, first deployment, failed second release and previous-container rollback passed; unique temporary resources cleaned |

The Docker smoke used the cached `hcc/nextdeveloper-test-runner:local` base and only uniquely
named `nd-smoke-*` resources. No existing institution service/container was selected. The
optional workflow-dispatch job reproduces this lifecycle in a separate CI runner; CI itself
was not dispatched from this task.

## New scenario evidence

- Actual local Git source bundles preserve the pinned source commit and untouched README.
- Publication imports the incremental candidate bundle and pushes the exact tested commit,
  with unchanged default branch; retries do not replace a different proposal branch.
- Changed base, protected branch, invalid commit, unconfigured/wrong profile, changed driver
  fingerprint and malformed driver receipts fail closed.
- Recovery/rollback does not depend on fetching GitHub again; the exact request and candidate
  are checked against protected driver state. Host health probes do not follow product redirects.
- Twelve roles retain separately scoped identities; wrong role/project, expired/revoked grants,
  AI approval and self-approval are rejected.
- Real planning prerequisites prevent early code execution; every automatic draft waits for
  independent human review. Planning changes invalidate candidate/dependent approvals.
- AI and human code preserve the complete candidate regression-test snapshot for the external
  runner. Human-only planning, code, specialist review, verification and delivery operate without
  invoking the AI router.
- Final approval targets the exact current candidate. Manual DevOps text cannot bypass build
  verification. Publication/deployment cannot bypass final human approval.
- Deployment is idempotent after success; failure triggers the bound rollback. Ambiguous or
  failed release state is not blindly retried. Obsolete process leases can be reconciled;
  work owned by a currently running process cannot be stolen.
- Earlier reports, decisions and pipeline snapshots remain available after checkout cleanup.

Java delivery integration tests use real local Git objects and controlled AI, runner transport
and release-bridge stubs. Python tests exercise actual local Git publication and controlled
host drivers. The separate Docker smoke exercises the actual Docker release driver and HTTP
health checks. These layers do not substitute for live NextID/NextAI/provider, browser/SSO,
PostgreSQL recovery, institution ingress or stateful database-migration acceptance.

## Review and activation

Read [the delivery guide](END-TO-END-DELIVERY.md) or [Turkish guide](END-TO-END-DELIVERY.tr.md).
Review the changes and provide the institution's authorized repository/profile, protected driver
installation, persistent driver state, central AI credentials if used, and appropriate runner
image. Enable `ND_REAL_DELIVERY_ENABLED` only after that configuration is ready. NextConfig's
new flag defaults to false; no running configuration was applied. Explicit source/context and
single-container driver bounds are recorded in the guide rather than presented as universal
repository or production-platform support.

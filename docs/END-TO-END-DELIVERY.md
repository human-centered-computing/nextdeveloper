# Revision-bound end-to-end delivery

Implemented extension, 2026-12-03. The original synthetic pilot remains available. A task
explicitly registered for real delivery uses the real product repository throughout; it cannot
fall back to the synthetic baseline, the legacy twelve-stage generator or simulated delivery.
No live institution deployment is implied by installing this code.

## Operator preparation

1. On the trusted host, configure the existing authenticated host bridge and organization
   allowlist. SSH/GitHub credentials stay on that host. Install the reviewed
   `scripts/release_docker_driver.py` outside product checkouts, with operator-owned permissions.
2. Copy `config/release-profiles.example.json` to a protected host file. Set its exact repository,
   environment, absolute driver/interpreter paths, unused loopback port and persistent state
   directory. Export `NEXTDEVELOPER_RELEASE_PROFILES` to its absolute path for `scripts/cli_bridge.py`.
   The driver needs Docker access. The API and test runner must not receive Docker access or
   this profile file. Custom drivers may implement another deployment platform using the same
   request/receipt contract; generated product code cannot supply deployment commands.
3. Configure `ND_REAL_DELIVERY_ENABLED=true`, host bridge URL/token, and the dedicated test runner.
   Local `compose.yaml` now includes a separate credential-free runner on an internal network;
   only the API shares that network, not the database/UI. Network policies must account for
   that API connection. Tests never execute in the credential-bearing API in real mode.
4. Configure central NextAI workload authentication and two approved provider routes for AI
   production/review. `NEXTAI_CENTRAL_ONLY=true` remains enforced. Alternatively, use human
   specialist reports, HUMAN development and the `human-review` route without an AI service.
   Secrets belong in protected runtime configuration, never committed files or AI prompts.
5. Supply a reviewed product Dockerfile and health endpoint. The included Docker driver builds
   without build-network access and deploys the resulting immutable image ID with bounded
   memory/processes, a read-only filesystem, dropped capabilities and a loopback-only port.
   Base images/dependencies must be available or deliberately preloaded by the operator.
   Institution ingress, DNS, durable application data, migrations and secrets are operator-owned
   integration requirements; use a reviewed custom driver for products needing those actions.

The shipped test runner includes Python and shell. Other stacks retain their existing source
language and architecture; supply a reviewed runner image containing the required compiler and
offline dependencies, and invoke it through `sh tests/run_tests.sh`. This extension does not
rewrite existing products into Python. The sample Docker driver is for single-container,
stateless products; stateful/database migrations require an appropriate custom driver.

## User workflow and twelve checkpoints

Create a task naming the real `owner/repository` and exact 40-character source commit, purpose,
need, authorized scope and acceptance criteria. Approve its scope using the existing human
scope gate. In the task UI, select the operator's release profile and AI, HUMAN or HYBRID
**code development** mode, then start real delivery. Initialization verifies both the actual
source Git objects and the permitted release profile.

Use **Continue next stage** after each human decision:

1. Orchestration: responsibilities, scope, dependencies and handoffs.
2. Analysis: requirements, alternatives and acceptance evidence.
3. Human-centered transformation: human needs, rights, inclusion and safeguards.
4. Open source: reuse research and unresolved provenance/license questions.
5. Architecture: decisions grounded in the reviewed analysis and reuse assessment.
6. UX/UI: original interaction design and accessibility requirements.
7. Development: real source checkout, scoped code changes, tests and security snapshot.
8. Testing: independent acceptance evidence for that candidate.
9. Security: revision-specific findings and remediation review.
10. Audit: independent evidence review; AI notes alone are advisory.
11. DevOps: exact candidate build and health receipt through the operator profile.
12. Final human decision: all current stage approvals and build verification are mandatory.

Automatic drafts are proposals, not proof that user research, upstream evaluation or independent
acceptance testing happened. Human specialists must inspect/replace them with actual evidence.
Every stage waits for an authorized, independent human reviewer; AI never approves. A different
human may submit a specialist report manually through the existing workspace instead of asking
AI to draft it. Corrected reports are new immutable submissions. Changing an earlier report
invalidates dependent approvals and any candidate tied to the previous planning chain.

In HUMAN mode, the developer selects a folder of changed text files (or supplies an advanced JSON bundle) through
`/delivery/human-code` or its UI editor after planning approval. Only authenticated developers
with a matching project/classification grant can upload; their actual actor identity is retained.
The operator then continues the pipeline to run verification. HYBRID mode accepts either an
uploaded human proposal or AI production; it does not invent human authorship for AI output.
Human proposals are bound to the approved planning context and cannot silently carry over to
revised planning. In HUMAN-only operation, select `human-review` and provide human specialist
reports; no AI endpoint is required. Manual DevOps text alone never substitutes for the driver
build/health receipt: continuing the stage still performs actual verification.

After final approval, use **Publish approved version** to push the exact tested commit to its
`nd/...` branch in the actual product repository. A draft PR is opened when host `gh` access is
available; otherwise a compare link is returned. The default branch is never automatically
merged or overwritten. Publication rejects a default branch that moved beyond the scoped
base. Local NextCode routing remains explicitly local and reports pending GitHub synchronization.

**Deploy approved version** is a separate human operator action. It uses the immutable image ID
produced by verification, probes health, and records an exact request/commit receipt. A failed
deployment invokes rollback through the same trusted profile. The Docker driver retains the
previous container for rollback and refuses to replace an unrelated retained recovery container.
Review and archive that recovery container before a subsequent release. Deploy retries return
the stored receipt after success; failed/ambiguous deployments cannot be blindly repeated.
The runtime status is in `delivery_tasks.release_status`; the legacy simulated DELIVERED action
is unavailable for managed tasks.

## Durable checkpoints, recovery and access

V6 persists task enrollment, profile/environment fingerprint, leases, candidate planning binding,
human proposals, build receipt, publication and deployment receipts. The profile fingerprint
covers configuration plus executable driver files. A changed profile/driver cannot reuse an
old approval; start a freshly scoped task for the changed environment.

A task checkpoint is claimed under the same database task lock used by human decisions.
Publication/deployment approval cannot be changed mid-operation. Interrupted leases from a
previous API process may be recovered explicitly with `/delivery/reconcile`; leases owned by
work still running in this process cannot be stolen. A recovered candidate returns to human
correction where appropriate. Deliberately BLOCKED/CANCELLED tasks are not silently resumed.
For an ambiguous release, reconciliation asks the driver for an exact request/commit status;
optional `rollback:true` requests the matching rollback. Unknown runtime state remains blocked
for operator investigation. State directories, database records and container/image artifacts
must be backed up under the institution's retention policy.

Reports and persisted bundles remain available after temporary checkout cleanup. Reads require
an active project/classification grant. Report and final approval APIs share the same real-mode
gates; old pipeline/publication routes cannot bypass them. The host bridge is an authenticated
trusted integration, not a substitute for application authorization or independent human review.

## API

All paths below are under `/api/v1/tasks/{taskId}` and use existing authenticated headers/OIDC.

| Method / suffix | Request / behavior |
|---|---|
| POST `/delivery` | `{profile, developmentMode: "AI"|"HUMAN"|"HYBRID"}` on a scoped task |
| GET `/delivery` | Current profile, environment, next role, lease and runtime status |
| POST `/delivery/advance` | `{producerProviderId, reviewerProviderId, maxRounds}`; pause at next human gate |
| POST `/delivery/human-code` | `{summary, testCommand, files:[{path,content}]}` changed files with executable tests |
| POST `/module-reports` | Human specialist submission, checked against current prerequisites |
| POST `/module-reports/{reportId}/decision` | Independent human `{approved,rationale}` |
| POST `/decisions` | Existing final human decision, targeting the exact candidate revision |
| POST `/delivery/publish` | Exact candidate publication after final human approval |
| POST `/delivery/deploy` | Deploy verified artifact through the bound profile |
| POST `/delivery/reconcile` | `{rollback:false}` status/recovery, or explicit matching rollback |

## Supported bounds and verification

Real source is imported using Git bundles at the scoped commit, scanned before checkout,
and patched without deleting unmentioned files. The full candidate, including unchanged
regression tests, is sent to the external runner. Candidate Git objects survive cleanup in the
persisted incremental bundle; publication imports and pushes those same objects, preserving
commit identity and ancestry. Git bundles are limited to 8 MiB; current source supports up to
200 UTF-8 regular files, 64 KiB per file and 256 KiB total. Binary files, Git LFS/submodules,
symlinks and unsupported paths fail closed rather than being omitted. Changed-file bundles
retain the existing 20-file/256-KiB bound. File deletions are not part of the current changed-file
contract. These are explicit bounded delivery capabilities, not universal repository support.

The central AI text contract is 16,000 characters. Complete source plus approved context is
never silently truncated in real production prompts. Oversized context requires a smaller
scoped product/task, human reports/code, or an explicitly reviewed wider-context adapter.
Human review avoids the AI diff-size limit. Provider/model availability and independent
review remain required; automated checks do not establish human benefit or eliminate risk.

Validation commands: `mvn -B verify`, Python 3.10+ `-m unittest discover -s tests -v`,
`node --check ui/public/app.js`. `scripts/local-release-smoke.py` is an explicit, optional
Docker test using unique `nd-smoke-*` resources and a cached local runner image; it never
selects an existing institution service and cleans up its resources. It verifies actual build,
health, deployment, a failed second release and recovery of the first container. Unit/integration
checks use local Git and controlled AI/driver stubs; real provider, SSO and live institution
rollout still require environment-specific acceptance. No live rollout was performed here.

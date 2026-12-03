# Architecture baseline

Status: executable local pilot, release candidate `0.1.0-rc.1` (2026-12-02). Production readiness is not claimed.

## Implemented runtime

`ui/` → `/api/v1/tasks` → `FactoryWorkflowService` → dependency-free Java 21 `core/`.
Spring Boot persists tasks, immutable revisions, checks, decisions, AI execution evidence and a
transactional outbox through JDBC/Flyway to PostgreSQL. H2 exercises migration and rehydration
contracts in integration tests; it is not a substitute for PostgreSQL recovery verification.

The human scopes a task before `FactoryPipelineOrchestrator` can delegate it. A valid project
and classification grant is required before issuing short-lived producer/verifier grants.
Internal worker accounts cannot log in, and automated actors are recorded as AI workloads.
The original pilot uses a temporary Git repository with a **synthetic baseline**. Opt-in
[real delivery](END-TO-END-DELIVERY.md) instead imports the exact product Git revision, preserves
unchanged source, binds stage approvals to dependencies/candidate, and publishes the actual
tested commit through the authenticated host bridge. The two modes are explicitly separated.

The producer may return a bounded JSON multi-file bundle (20 files, 64 KiB each, 256 KiB total).
Provider responses are capped at 48,000 characters without silent JSON truncation.
Paths reject traversal, Git metadata and duplicate normalized destinations. Test runner arguments
are allowlisted; a runner allowlist and temporary directory do not isolate generated programs.
Generated tests are disabled by default (`ND_EXECUTE_GENERATED_TESTS=false`). Explicit execution
requires an externally isolated, disposable, credential-free environment; the API container
contains provider credentials when configured and is unsuitable for untrusted execution.
The committed snapshot scan precedes test execution. Outputs are bounded and drained concurrently;
nonzero exits, timeouts, changed working trees and scan findings fail checks. Only deterministic
mock providers may use synthetic fallback. Generated tests are producer-authored evidence, not
independent verification of the user's acceptance criteria.

Run records retain the diff, test result, scan, provider review and generated files (`V3` migration).
Authenticated project-authorized ZIP download survives temporary workspace cleanup. A distinct
AI provider adds technical review notes. A successful run stops at `INDEPENDENT_REVIEW`; it cannot
approve or deploy. Provider review notes are advisory, not a parsed approval decision.

`ContributionSummary` counts distinct declared human and AI segments/actors on the current revision.
Hybrid means both types occur. Uploader identity and triggering a run confer no author credit.
Counts do not establish effort percentages, verified authorship or human benefit; independent
NextContribution/NextResult verification remains deferred. Full model/provider/work-segment
provenance remains on revision evidence. English is the UI default with Turkish, German and
Arabic resources and Arabic RTL; some older operator detail strings still need localization.

## Known runtime limits

Budget estimates are per-call checks, not a verified aggregate billing cap. Pipeline runs are
synchronous and lack durable restart/resume, pipeline-level coordination and a separate trusted executor.
Real delivery adds durable stage/release checkpoints and explicit interrupted-process reconciliation; it does not claim exactly-once external deployment. Task mutations themselves use database row locks before rehydration to prevent lost updates.
Temporary grants are revoked on completion/error after grant setup; provider failures do not yet
produce a full failed-run record. OIDC project permissions derive from realm roles and need a
reviewed project membership mapping. The outbox is persisted; external exactly-once delivery is
not claimed. Pilot credentials are synthetic and must never be exposed publicly.

The module responsibilities and design directions below remain the baseline; planned integrations
are not implied to be running services.

## Module boundaries

| Module | Ownership |
|---|---|
| core | Task/actor/role contracts, coordination and persistent events |
| human-developers | Human assignments, participation and decisions |
| agents | Provider-neutral specialist profiles and limits |
| ai-providers | Provider contract, capability registry and adapters |
| workflows | Durable state transitions and acceptance gates |
| integrations | GitHub first, local backend and future NextLife adapters |
| contribution | Evidence capture and receipts for NextContribution, which owns its internal blockchain component (no competing ledger) |
| design | Product-specific UX/UI briefs and evaluation |
| security | Isolation, access, classification, secret handling |
| quality | Independent tests and review evidence |
| management | Operator and developer workspaces |
| templates | Versioned requirements and acceptance specifications |
| tests | Contract, integration, security and recovery tests |

Begin with modular Java/Spring Boot rather than deploying many microservices. Use versioned contracts and clear ownership for later extraction. Temporal is a candidate; validate persistence, failure recovery, human approval and portability in a small pilot. Database and API versions require ADRs, not implicit dependencies.

## Task contract

A task has stable task/project IDs, source revision, actor type (human/AI/hybrid), role, allowed tools and permissions, scope, source evidence, data classification, acceptance criteria, cost/time limits and state. Results record artifact/revision IDs, test outputs, limitations, reviewer identity and approval. No approvals are inherited after revision changes. Audit evidence is tamper-aware, access-controlled and minimizes personal data. See the proposed [task and authorization contract](../core/TASK-ROLE-CONTRACT.md).

## Integration boundaries

Initially Projects/Issues, Git and PRs, Actions and local executable tests are the working infrastructure. Define domain IDs and adapter contracts independent of GitHub IDs. Integrate NextProject, NextCode, NextAI, NextContribution and NextAudit as they mature; use NextResult for actual human impact. NextRoadmap owns canonical analysis records; NextSecurity is the independent private test/security evidence workspace. NextArchitecture owns technical architecture records; NextDesign owns UX/UI design records; NextOpenSource owns upstream evaluation and provenance; NextDevOps owns build/release/continuity records. These are private founding documentation workspaces, not running services. NextDeveloper assigns specialist tasks and links exact revisions, not duplicate records. HCTA uses [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) as its independent transformation workspace, connecting reviewed human-need and transformation records with approved NextRoadmap analysis without replacing the technical Architect or independent outcome verification. No runtime dependency on factory services for the products themselves. NextContribution alone owns verified attribution and its blockchain integrity layer; NextDeveloper only exchanges evidence and receipts. See the [integration proposal](../contribution/BLOCKCHAIN.md).

## Provider adapters

A provider declares supported capabilities (reasoning, code editing, tool use, local execution), isolation requirements and data policy. Router chooses only from approved providers that meet required capabilities/budget. Secrets are supplied only through restricted runtime mechanisms. Do not send confidential code or personal data without authorization. Retry policies are bounded; unsupported capabilities block the task rather than silently weakening gates.

## Continuity

Record backups and restore results separately from mirrors. Include Git history, LFS, authorized metadata/attachments, dependencies, container images, tool versions and local test scripts. Evaluate Forgejo and GitLab in an approved isolated pilot. Run full offline build/test, record recovery point/time, and reconcile divergent histories without blind overwriting. Local AI is optional until validated; human execution must remain possible. GitHub outage must not silently change security requirements.

## Design integrity

Create product-specific user research, information architecture, design alternatives, human approval and acceptance checks; document AI assistance. Maintain upstream interfaces, use separate presentation when appropriate, validate contract and regression tests on upgrades.

## NextAI central gateway (2026-12-02)

The existing `nextai-gateway` provider adapter now uses NextAI's versioned
`/api/nextai/gateway/v1/generate` contract. Configure `NEXTAI_API_URL`,
`NEXTAI_MODEL_ID`, `NEXTAI_CONNECTION_ID` and `NEXTAI_TOKEN_FILE` together.
The token file is a private read-only mount, refreshed by the institution's identity/token
broker; it must contain a short-lived NextID JWT with `nextai.create`, the NextAI audience
and the institution claim. It is read for every request to support rotation. No provider
API key is given to NextDeveloper for this path. Token acquisition/refresh is external.
PUBLIC and INTERNAL are allowed; other classes fail before transport. Governed results
must require human review, be unverified and contain no executed actions. Existing direct
provider adapters remain available for compatibility; selecting them still bypasses the
central NextAI registry. Switching all task profiles is an operator migration, not automatic.
The central text-only pilot returns at most 16,000 characters and 2,048 requested tokens;
large code bundles, tools and verified billing are outside this contract.

### Central-only routing now enforced

The optional migration described above is superseded: production now uses
`NEXTAI_CENTRAL_ONLY=true`. The router obtains providers from NextAI's authenticated
catalog and executes only `/gateway/v1/providers/{id}/generate`. Existing IDs are
preserved by NextAI aliases; production mocks/direct adapters cannot be selected and
there is no direct fallback when NextAI fails. Tests explicitly disable central mode
for existing synthetic workflow scenarios; new tests prove the central path never
calls a direct adapter, including on gateway failure.

NextDeveloper obtains expiring NextID tokens through its own `nextdeveloper-nextai`
client-credentials identity (view/create only, NextAI audience, institution scope).
A JWT file remains a compatibility/test option. Keys and local model endpoint settings
are cleared from the production NextDeveloper container. The host bridge token remains
for separate Git/Docker integrations; direct AI calls in that client are blocked in
central mode. Provider selections in the UI are populated from the central catalog,
including disabled-route status and classification restrictions. Mock options are
absent in central mode. Local CONFIDENTIAL drafts are supported by NextAI policy;
RESTRICTED is rejected. Human review/release gates are preserved.

The shared gateway limits have been raised to 8,192 requested tokens/48,000 output
characters for code drafts. They remain resource limits, not a guarantee that every
provider produces a complete bundle. Input/output limits and unavailable providers
fail explicitly. Central model/connection provenance is retained in execution evidence;
billing remains unverified. Local Qwen and Codex work through NextAI; Gemini is disabled
because Google rejects the installed subscription CLI client. It requires supported
Google account/client or API setup, not a direct-provider bypass.

## Authenticated NextContribution ingestion

The remote envelope adapter optionally reads `NEXTCONTRIBUTION_FACTORY_TOKEN_FILE` from a
read-only mounted file and sends it only as `X-NCT-Factory-Token`. It never includes the credential
in attribution JSON. The institution deploys this ingestion-only credential separately from ledger
signing keys. Existing fallback receipt semantics are preserved; a fallback receipt is not remote
acceptance or an exactly-once delivery guarantee.

## Specialist report extension

See [module workspaces](MODULE-WORKSPACES.md) for the additive role-scoped report and independent human-decision API, AI draft assistance, and V5 retained pipeline history. These do not replace existing release gates or imply operational integration of the independent workspaces.

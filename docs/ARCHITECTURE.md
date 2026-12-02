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
The pipeline uses a temporary Git repository with a **synthetic baseline**. It does not fetch,
patch or push the requested product repository or validate its source revision. Product Git
checkout, revision binding and PR publication adapters remain production-track work.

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
Task mutations themselves use database row locks before rehydration to prevent lost updates.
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

## Authenticated NextContribution ingestion

The remote envelope adapter optionally reads `NEXTCONTRIBUTION_FACTORY_TOKEN_FILE` from a
read-only mounted file and sends it only as `X-NCT-Factory-Token`. It never includes the credential
in attribution JSON. The institution deploys this ingestion-only credential separately from ledger
signing keys. Existing fallback receipt semantics are preserved; a fallback receipt is not remote
acceptance or an exactly-once delivery guarantee.

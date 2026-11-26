# Human–AI task and authorization contract (proposal)

Status: design for human review, not an implemented or enforced control.

## Domain ownership
- NextDeveloper owns factory workflow state, task assignments, execution attempts, and references to evidence. GitHub Projects/Issues and PRs are initial adapters, not the domain authority for identity or contribution. Future NextProject, NextCode and local Git adapters retain independent IDs.
- NextContribution owns contribution claims, verification and attribution, including its blockchain component. NextDeveloper only sends evidence and retrieves receipts/status. NextAudit independently reviews, and NextResult measures observed human outcomes.
- A task has a stable ID, project/repository reference, immutable source revision, versioned acceptance criteria, purpose/benefit hypothesis, data classification, approved scope, budget/time limits, accountable human, required role and security policy revision.

## Actors, roles and assignments
Roles are permissions/responsibilities, not AI model names. Human principals and workload principals have distinct authenticated identities. A hybrid assignment explicitly lists human and AI participants, their roles, authority, work segments and accountable human; it is not a shared credential. The actor that uploads code is not necessarily its author.

| Actor or role | Allowed by scoped assignment | Explicitly denied |
|---|---|---|
| Human maintainer | Approve scope, assign qualified reviewers, authorize release | Self-approval; bypassing a required independent review |
| Human or AI analyst/architect/designer/developer | Produce versioned proposals and evidence in isolated workspace | Production credentials; release; changing own permissions or gates |
| Independent test/security/audit reviewer | Inspect exact artifact revision, record evidence and review decision | Editing reviewed artifact under review role; reviewing own contribution |
| Contribution reviewer | Verify attribution with evidence; request correction | Self-verification; silent rewriting; treating model inference as authorship proof |
| Orchestrator/workflow service | Schedule authorized tasks and apply approved transitions | Grant scope, approve release, or issue privileged credentials to itself |

Role grants are additionally constrained by project, action, resource, classification, assignment, expiry, and conflicts of interest. Deny by default. Use distinct short-lived credentials and revoke after work. Human reviewers may pause or stop execution. A provider's identity and tool capabilities never imply permission. Shared credentials, model self-attestations, and GitHub account ownership alone do not establish contribution authorship.

## State and evidence
`PROPOSED → SCOPED → ASSIGNED → IN_PROGRESS → SUBMITTED → INDEPENDENT_REVIEW → HUMAN_APPROVED → DELIVERED`

Human approval requirements are risk-based and recorded before execution; independent qualified human review is required where policy requires it. Rejection or failed tests returns to correction; a new artifact revision invalidates previous approvals. Explicit `BLOCKED`, `CANCELLED`, and `CHANGES_REQUESTED` paths retain reason and source revision. No automatic release after AI review. Scope changes require human decision. In a single-maintainer case, if an independent qualified reviewer is required but absent, hold the affected release.

Each attempt records actor IDs, role, policy/version, provenance, artifacts and exact revisions, material AI assistance (provider/model/version and work segment where appropriate), tests, uncertainty, disposition, and independent review evidence. Keep secret values, private model prompts and unnecessary personal data out of public records. Evidence and actual impact are different concepts.

Use a transactional outbox with stable event IDs and idempotent ingestion; protect against replay, duplicate claims, reordering, forged evidence and stale approvals. Local offline activity can be recorded as pending; reconciliation verifies identity, source revision and policy, resolves conflicts with human review and never backdates confirmed receipt time. GitHub Free advisory checks are not mandatory private-repository enforcement; until verified controls exist, restrict actors' write/release credentials and hold unauthorized transitions. No production deployment is authorized by this design.

## Pilot acceptance criteria
- Human-only, AI-only and hybrid tasks preserve distinct attribution while using a shared contract; switch AI provider without changing domain contract.
- Contributor/agent cannot self-approve, enlarge scope or release; expired grant and stale revision are rejected server-side.
- GitHub/local source and actor IDs map independently; same event replayed twice yields one accepted claim, not duplicate credit.
- Independent reviewer can challenge and record correction; contributor can inspect and appeal without requesting disclosure of another person's restricted data.
- A missing reviewer, failed check or unavailable integration yields an explicit blocked/pending state; offline synchronization is not a bypass.
- Test with synthetic identities and evidence only. Runtime enforcement, recovery and release authorization require separate implementation and verification.

See [roles](../agents/README.md), [workflows](../workflows/README.md), [contribution integrity design](../contribution/BLOCKCHAIN.md), [HCC AI governance](https://github.com/human-centered-computing/.github/blob/main/AI-GOVERNANCE.md).

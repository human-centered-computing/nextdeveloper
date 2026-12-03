# Twelve module workspaces and retained reports

Implemented as an additive local pilot on 2026-12-02. Existing task APIs, release gates,
pipeline tables and independent product repositories retain their boundaries.

## Authorization and example identities

[Machine-readable example](../config/module-access.example.json) lists the 12 stage roles
in the existing pipeline order. Twelve `demo-<lowercase_role>` HUMAN identities each
receive one project-scoped role grant for `proj-nextcode-synthetic`, PUBLIC/INTERNAL,
expiring 30 days after first seeding. Roles and actions are checked together on the server.
The example is documentation, not a runtime policy importer. Runtime grants remain in
`permission_grants`; issue/revoke them through the existing authorized grant API.
Existing synthetic AI developer accounts can submit developer reports. Other AI specialists
require separately issued matching grants. HUMAN_APPROVER remains human-only.

Seeding follows existing `ND_SEED_SYNTHETIC_ACTORS`; these accounts are local examples,
not NextID users. Tokens default to `pilot-<lowercase_role>-demo-only` and can be overridden
with `nextdeveloper.pilot.tokens.demo-<lowercase_role>`. Existing accounts are not reset on
restart; revoked/expired grants are not renewed by seeding. Disable synthetic actors and
pilot header authentication outside the local pilot. The UI demo picker uses default tokens;
custom-token installations must use their configured authentication mechanism.

OIDC users need explicit specialist grants. Existing broad OIDC membership is not silently
expanded to all 12 specialist roles. NextRole/NextID synchronization remains an integration
boundary rather than an implemented entitlement import.

## Working and reviewing

1. A human approves the task scope using the existing workflow.
2. The specialist opens the task and uses **Specialist workspace** to choose their role,
   write a report, optionally ask AI for a draft, review it, and submit for review.
3. A separately authorized HUMAN_APPROVER signs in and records approval or requested
   changes with a rationale. AI and the submitting author cannot approve the report.
4. Corrections are new submissions; earlier contents and decisions remain readable.

AI drafts use the selected producer from the existing provider picker and the governed
provider router (central-only configuration remains enforced). Project, classification,
role, expiry and action are checked before provider invocation. Requests are bounded to
one attempt, task budget, and 8,192 prompt characters. Execution provider/model/limitations
are saved in the existing task AI evidence. AI output never submits or approves a report.
Reports should state which AI evidence they used; automatic contribution verification and
binding AI execution IDs to each report remain outside this pilot. This is advisory drafting,
not execution of provider-suggested commands.

The report permission is a project/role grant, not a task assignment. Existing task execution
and generated-code assignment APIs keep their separate assignment requirements. Module
submission approval does not advance or bypass the product release state machine. For opt-in real delivery, [revision-bound gates](END-TO-END-DELIVERY.md) enforce prerequisite approvals, bind candidate revisions and require build/health evidence. The legacy synthetic pilot remains separate.

## API examples

Use the existing authenticated task ID and pilot `X-ND-Actor-Id` / `X-ND-Actor-Token`
headers, or the configured OIDC Bearer token. All paths start with `/api/v1/tasks/{taskId}`.

| Method / suffix | Purpose |
|---|---|
| POST `/module-reports` | Submit `{role, content}`; returns immutable `reportId` |
| GET `/module-reports` | All submitted reports with optional human decisions |
| POST `/module-reports/assist` | `{role, providerId, prompt}`; returns advisory AI result |
| POST `/module-reports/{reportId}/decision` | `{approved, rationale}`; exactly one decision |
| GET `/role-stages/history` | Retained automatic pipeline stage snapshots |
| GET `/role-stages` | Existing latest stage view |

Payloads: [analysis](../examples/module-workflow/analysis.json),
[assistance](../examples/module-workflow/assistance.json),
[decision](../examples/module-workflow/decision.json).

For analysis use `demo-analyst`, then switch to `demo-human_approver` for review. A developer
cannot submit an ANALYST report with a DEVELOPER grant. Reads require an active grant for
the task project and classification, including after completion. Task-level readers can
read all its reports; per-report confidentiality is not provided. Restricted evidence belongs
in a separately classified task/approved restricted workspace.

## Persistence and linked systems

Flyway V5 adds immutable specialist submissions, independent decisions, and append-only
pipeline snapshots without altering V1–V4. It backfills the currently available stage rows.
Every later stage upsert snapshots the new content within the same transaction. Old history
already overwritten before this migration cannot be recovered by this feature.

NextRoadmap owns canonical analysis; HCTA, NextOpenSource, NextArchitecture and NextDesign
own their specialist documents; NextSecurity owns independent test/security evidence;
NextAudit and NextApproval own governance integrations when operational. NextDeveloper
stores local reports and references; report submission does not publish into those repositories.
NextCode retains product code; NextResult outcome verification and NextContribution verified
attribution remain separate. NextAI provides the governed draft route; NextLog forwarding
and the existing outbox are unchanged. Harran runtime configuration remains in NextConfig;
this change does not deploy, rotate credentials or change live institution configuration.

## Validation and limits

`mvn -B verify`, `python3 -m unittest discover -s tests -v`, and
`node --check ui/public/app.js` validate the local pilot. Python 3.10 or newer is required by the existing runner tests. New tests cover 12 scoped identities,
wrong role/project, immutable decisions, independent human review, AI proposals, grant expiry/
revocation and pipeline history. H2 migration tests do not replace PostgreSQL backup/restore
validation. UI strings are provided in en/tr/de/ar; a live browser/SSO end-to-end run remains
an operator check. Reports are immutable through these APIs, not a cryptographic audit ledger.

### Recorded local checks (2026-12-02)

- Maven verify: 48 tests passed (14 core, 34 service, including 6 new module tests).
- Python 3.10: all 27 tests passed, including language resources and existing integration helpers.
- JavaScript syntax, example JSON/12 distinct identities, and Git whitespace checks passed.
- Test transport uses local stub servers; no live AI, institution SSO, PostgreSQL recovery,
  browser interaction, GitHub publication or production deployment was exercised.
- Changed code was prepared with AI assistance; automated checks are evidence, not independent
  human release approval. Review the local changes before publication.

## Real delivery extension (2026-12-03)

The V6 extension adds the [end-to-end workflow](END-TO-END-DELIVERY.md), explicit profile binding, real Git source/candidate objects, human code intake and deployment/rollback checkpoints. V5 report behavior remains available for ordinary pilot tasks. The earlier validation snapshot above describes the report-only extension; current validation is recorded in [delivery validation](DELIVERY-VALIDATION.md).

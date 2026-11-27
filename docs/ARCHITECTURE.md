# Architecture baseline

Status: design only. No deployment or runtime claim.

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

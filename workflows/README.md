# Delivery workflows

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

1. Intake: authorized project, requirements, human-benefit hypothesis, acceptance criteria.
2. Analysis: Analyst reads and updates the project's NextRoadmap folder; HCTA identifies human needs and transformation objectives in [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect), consults affected stakeholders where authorized, defines measurable benefit/harms, and provides reviewed findings and exact revisions to the Analyst for the canonical NextRoadmap analysis. Review alternatives, constraints, risks and scope.
3. Design: original UX/UI in NextDesign and technical decisions/contracts in NextArchitecture, human approval where material.
4. Implementation: native or upstream-adaptation track informed by NextOpenSource evaluations; isolated, scoped execution in product repositories.
5. Verification: Test and Security specialists submit exact-revision functional, regression, performance, accessibility and security evidence in the independent NextSecurity workspace; product test code stays with the product. NextAudit independently reviews evidence, including license and design checks as applicable.
6. Review: reject or request correction; new revision invalidates prior approvals.
7. Release: NextDevOps prepares reproducible artifacts, rollback and operational evidence; qualified human decision and documented limitations required.
8. Operate: evaluate actual user outcomes; feedback informs a new project cycle.

Bounded retries and escalations must be recorded. Human reviewers can pause or reject. No automatic release after AI review.

See the proposed [task and authorization contract](../core/TASK-ROLE-CONTRACT.md). Record evidence with each attempt and deliver verified attribution inputs to [NextContribution](../contribution/BLOCKCHAIN.md); a pending or confirmed blockchain receipt is neither release permission nor proof of human benefit.

## Specialist report workflow

A scoped task can accept separately authorized specialist reports, governed AI drafts, and independent human review without running the complete automatic pipeline. See the [workflow and API guide](../docs/MODULE-WORKSPACES.md). Earlier pipeline reports remain readable through the history endpoint after reruns.

## Real product delivery

Use the [revision-bound delivery workflow](../docs/END-TO-END-DELIVERY.md) for a real product repository. It adds enforced stage approvals, actual source/candidate Git objects, HUMAN/AI/HYBRID code intake, independent review, configured build/health verification, exact publication and explicit human deployment with rollback/reconciliation. It cannot silently use the synthetic pilot.

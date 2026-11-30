# Roles and actor modes

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

A role is a responsibility; the actor may be human, AI, or hybrid. A human maintainer remains accountable. Assign separate scopes and credentials to authors, auditors and deployment actors.

| Role | Output | Constraint |
|---|---|---|
| Orchestrator | Task assignment, state and escalation | Cannot grant itself privileges |
| Analyst | Requirements, alternatives and human benefit criteria in the assigned project folder of NextRoadmap | No unilateral scope expansion or direct product changes |
| Human-Centered Transformation Architect | Human needs, transformation alternatives, participatory design, rights and measurable outcome criteria in [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | Distinct from technical Architect; no unilateral approval or claim of human benefit |
| Architect | ADRs, contracts and risk analysis | Reviewed before build |
| UX/UI designer | Distinct design alternatives and acceptance | Human approval of concept |
| Developer | Proposed code and tests | No self-approval or release |
| Open-source specialist | Upstream provenance, license, adapter plan | No concealed upstream patches |
| Test specialist | Repeatable functional, regression, performance and accessibility evidence in NextSecurity | Separate from author for acceptance |
| Security specialist | Threat model, security checks and remediation evidence in NextSecurity | No production access by default |
| Auditor | Independent revision-specific assessment | Cannot modify reviewed output or own gate |
| DevOps | Reproducible build and release preparation | No autonomous production deployment |
| Human approver | Recorded scope/risk/release decision | Human only; independent review still required |

An AI audit is evidence, not a substitute for a mandatory qualified human review. If such a human is unavailable, hold the release.

## Specialist workspaces

- **NextRoadmap** is the canonical project analysis workspace. Analyst reads standards, prior decisions and the assigned project's existing directory, and submits scoped revisions there. No parallel analysis store in the factory. See [NextRoadmap](https://github.com/human-centered-computing/nextroadmap).
- **Human-Centered Transformation Architect (HCTA):** focus on people, affected communities, root needs, organizational/systemic change, participation, risk to rights, social/ethical context and measurable outcome hypotheses. Work with Analyst and technical Architect; maintain per-project transformation records in [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect); link reviewed findings and exact revisions into the relevant NextRoadmap project directory through the Analyst, linking authorized NextVoice/NextVote inputs and NextProject plans; NextResult measures actual outcomes and NextAudit independently verifies evidence. Human, AI and hybrid execution may support the role, but accountable human decisions and independent review remain mandatory where applicable. AI cannot substitute for stakeholders' participation or human authorization.
- **NextSecurity** is the independent private founding project-specific testing and security workspace for Test and Security specialists, with its own root standards and a separate folder per project. No competing NextTest. Keep executable product tests and fixes with the product repository, and reference exact artifacts/results from the authorized workspace. NextAudit independently reviews evidence; human approvers retain decision authority. No runtime integration or new privileges are claimed.


- **NextArchitecture**: The independent technical architecture workspace of NextLife, serving all HCC projects. Define reviewed architecture decisions, service boundaries, data and API/event contracts, interoperability, technical risks and reproducible design trade-offs. [Workspace](https://github.com/human-centered-computing/nextarchitecture). NextRoadmap owns needs and plans; HCTA leads human-centered transformation; NextArchitecture owns technical design records, not source code, approval or deployment.
- **NextDesign**: The independent user experience, interface design and accessibility workspace of NextLife, serving all HCC projects. Research human needs and tasks, design original interfaces, and evaluate usability, inclusion and localization. [Workspace](https://github.com/human-centered-computing/nextdesign). NextRoadmap owns requirements; NextDesign owns UX/UI design work and evidence. Product repositories own assets and implementation; NextSecurity independently verifies acceptance. Do not copy proprietary interfaces.
- **NextOpenSource**: The independent upstream and open-source adaptation workspace of NextLife, serving all HCC projects. Compare reusable software, Core repositories and native development; document provenance, license compatibility, maintenance, security and adaptation boundaries. [Workspace](https://github.com/human-centered-computing/nextopensource). NextRoadmap owns approved project analysis; NextOpenSource owns detailed upstream evaluations and provenance records. Product/Core repositories own adapted source. No fork, release, license grant or integration is automatically authorized.
- **NextDevOps**: The independent build, release preparation and operational continuity workspace of NextLife, serving all HCC projects. Plan reproducible builds, delivery, environments, observability, backup/restore and local continuity without autonomous production access. [Workspace](https://github.com/human-centered-computing/nextdevops). NextRoadmap owns planning; NextDevOps owns operational work records; actual CI/CD and environment configuration stay in the relevant authorized repository/environment. No deployment, credentials or production access by default.

See the [root role-to-workspace table](../README.md#roles-and-workspaces). All specialist workspace repositories are documentation-only; no runtime integrations or new privileges are claimed.

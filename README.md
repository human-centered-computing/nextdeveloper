[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextDeveloper

![Two people develop and review a copper-and-wood prototype, from sketch to test.](assets/module-cover.jpg)

[Revision-bound end-to-end delivery](docs/END-TO-END-DELIVERY.md) now adds real product checkout, 12 enforced human checkpoints, human/AI code intake, exact-commit publication and configured build/health/deploy/rollback. Enable explicitly per scoped task; the synthetic pilot remains available. Live institution rollout is a separate operator action.

The additive [twelve-module specialist workspace](docs/MODULE-WORKSPACES.md) provides role-scoped human/AI report submissions, independent human decisions and retained pipeline report history. Includes [12 example identities and permissions](config/module-access.example.json). Local pilot; report approval does not authorize product release.

## Release candidate 0.1.0-rc.1

The existing factory pilot now includes persisted multi-file project bundles and authenticated ZIP
export, stricter path/test validation, project-authorized pipeline delegation and read access,
non-login internal workers, and current-revision declared human/AI contribution counts. English
is the default UI language; Turkish, German and Arabic (RTL) remain selectable. Existing content
and development history are preserved. See [release and validation](docs/RELEASE-0.1.0-rc.1.md).

The Git baseline is synthetic, not a checkout of the named product repository. Generated test
execution is disabled by default; enabling it requires a separate disposable, credential-free
runner. Automated checks and AI notes never replace independent human release review.

Build: `mvn -B verify`. Python checks: `python3 -m unittest discover -s tests -v`.
Local pilot: `docker compose up -d --build`, then `./scripts/docker-smoke-test.sh`.
This is a private preview release candidate, not a production deployment.

**Human-centered software factory — human and AI collaboration, independent verification, open-source delivery.**

NextDeveloper is an independent Human-Centered Computing project. It coordinates software delivery; it does not own other products' code repositories or runtime. Every product has its own repository, maintainer, release cycle and license.

**Status:** Phase A software factory pilot implemented (`core/` zero-dependency Java 21 ND-01 domain + 12 acceptance tests; `service/` Spring Boot 3.4.5 + PostgreSQL 17 ND-02/03/04 persistent service with NextID OIDC JWT support, optional NextLog forwarding, autonomous isolated-Git workspace pipeline with bounded self-correction and exact-commit security scanning, plus deterministic mock and configurable local/cloud AI provider adapters; `ui/` 4-language NextLife subpath UI ready for `/nextdeveloper/`). Live cloud/local AI endpoints require operator-supplied runtime environment variables and fail closed when unconfigured; no GitHub write credentials, NextHuman Phase B service (`UNAVAILABLE_DEFERRED`), NextContribution blockchain (local mock only), or production deployment authorization yet.

## Roles and workspaces

| Role | Primary workspace | Responsibility | Detailed description |
|---|---|---|---|
| Orchestrator | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) | Task assignment, coordination, escalation | Coordinates the full delivery lifecycle: reads the authorized project scope, assigns work to the appropriate human, AI or hybrid specialist, manages dependencies, tracks handoffs and escalates unresolved issues or approval requirements. Links exact output revisions; cannot expand its own permissions, approve its own work or bypass human decisions. |
| Analyst | [NextRoadmap](https://github.com/human-centered-computing/nextroadmap) | Canonical project analysis and planning | Investigates the current state, human needs, requirements, gaps, alternatives, open-source reuse opportunities, risks, dependencies and acceptance criteria before implementation. Maintains the existing project directory in NextRoadmap, links reviewed specialist evidence and submits scoped updates for review. Analysis alone does not authorize development. |
| Human-Centered Transformation Architect | [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | Human needs, participatory transformation, rights and outcome criteria | Identifies root human and community needs, examines social, organizational, process and technical transformation alternatives (including no change), and protects participation, rights, inclusion and autonomy. Records baseline, target, benefit and harm indicators in its dedicated project workspace; supplies reviewed findings to NextRoadmap and coordinates outcome verification with NextResult and NextAudit. Does not replace technical architecture or human approval. |
| Architect | [NextArchitecture](https://github.com/human-centered-computing/nextarchitecture) | Technical ADRs, contracts and boundaries | Translates reviewed requirements and human-benefit objectives into technical architecture: domain and service boundaries, data ownership, API/event contracts, dependency decisions, performance, resilience and maintainability. Documents alternatives and trade-offs as Architecture Decision Records in NextArchitecture; submits decisions for review before implementation. |
| UX/UI designer | [NextDesign](https://github.com/human-centered-computing/nextdesign) | Original product UX/UI and accessibility | Researches authorized user needs and tasks; develops original user journeys, information architecture, interaction models, visual identities and prototypes. Defines accessibility, usability, keyboard navigation and localization criteria in NextDesign, evaluates alternatives with users where authorized and obtains human concept approval before implementation. Does not copy proprietary interfaces. |
| Developer | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [NextCode](https://github.com/human-centered-computing/nextroadmap/tree/main/NextCode) | Delivery coordination; source code stays in product repositories | Implements authorized requirements and reviewed technical/design decisions as scoped code, tests and documentation in the independent product repository. Uses the native or upstream-preserving adaptation track, records changes, limitations and reproducible verification, and submits pull requests for independent review. Cannot approve its own changes or release them autonomously. |
| Open-source specialist | [NextOpenSource](https://github.com/human-centered-computing/nextopensource) | Upstream/Core selection, license and adaptation evidence | Researches existing Core and upstream alternatives before recommending native development. Records exact upstream revisions, licenses, notices, provenance, maintenance, dependencies, security risks, extension/adaptation boundaries and update strategy in NextOpenSource. Preserves the upstream history and attribution, distinguishes localization and original product value, and submits the recommendation for review. |
| Test specialist | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Independent test and quality evidence | Plans and performs authorized independent functional, integration, regression, performance and accessibility verification against reviewed acceptance criteria. Records tested artifact revisions, reproducible methods, actual results, failures, limitations and retest evidence in the project folder of NextSecurity; executable tests stay with the product. Acceptance verification is separate from the author. |
| Security specialist | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Threat modeling, security evidence and remediation | Identifies threats, vulnerabilities, privacy and access risks, and supply-chain issues within an explicitly authorized scope. Records threat models, permitted checks, sanitized findings, remediation priorities and exact-revision retesting in NextSecurity; sensitive evidence stays in approved restricted channels. Has no default production access and does not authorize release. |
| Auditor | [NextAudit](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAudit) | Independent evidence review; no self-approval | Independently examines revision-specific evidence for compliance with approved requirements, human-centered principles, quality, security, licensing and governance. Records findings, conflicts of interest, limitations and a review conclusion in NextAudit when integrated; requests corrections or escalation where needed. Does not alter the reviewed output, audit its own work or replace required human approval. |
| DevOps | [NextDevOps](https://github.com/human-centered-computing/nextdevops) | Build, release readiness, rollback and operational continuity | Prepares reproducible builds, artifact provenance, environment prerequisites, delivery and rollback plans, monitoring, backup/restore and continuity evidence. Maintains project-specific operational records in NextDevOps and coordinates authorized verification with NextSecurity, NextAudit, NextMonitor and NextLog. Production deployment, credentials and release require separate human authorization. |
| Human approver | [NextApproval](https://github.com/human-centered-computing/nextroadmap/tree/main/NextApproval) | Authorized human-only decision; independent review required | An accountable, authorized human reviews the scope, risks, independent evidence, unresolved findings and the exact artifact revision before deciding to authorize, reject, defer or request corrections. Records the decision and rationale through the applicable approval process (NextApproval when integrated). A changed revision requires renewed review; AI cannot substitute for this role. |

All specialist roles except Human approver may be performed by authorized human, AI or hybrid actors. The latter is human-only. NextRoadmap, NextArchitecture, NextDesign, NextOpenSource, NextSecurity, NextDevOps and [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) are independent private documentation workspaces with root standards and project-specific directories; NextDeveloper coordinates and links exact revisions rather than duplicating records. NextCode, NextResult, NextAudit and NextApproval links identify planned module analysis until operational integrations are implemented. HCTA maintains project-specific transformation records in its dedicated workspace and links reviewed findings into canonical NextRoadmap analysis; it collaborates with NextVoice, NextVote, NextProject and independent NextResult/NextAudit outcome review; it is not the technical Architect. NextSecurity covers both testing and security, not a competing NextTest. No runtime integrations, autonomous production authority or verified service capabilities are implied.

## Architecture

- Java/Spring Boot modular core (Temporal is a candidate for durable workflows).
- Role-based human, AI and hybrid execution with independent review and human release approval.
- Replaceable AI providers: each adapter owns its configuration and capabilities; no mandatory model.
- Two tracks: native development and upstream-preserving open-source adaptation.
- GitHub-first project/code collaboration; validated local continuity and later NextLife integration.
- Original product-specific UX/UI, accessibility, reproducible tests, security and license review.
- Contribution evidence for NextContribution and independent audit for NextAudit; actual human impact assessed with NextResult when integrated.

See [architecture](docs/ARCHITECTURE.md), [roadmap](docs/ROADMAP.md), [roles](agents/README.md), [workflow](workflows/README.md), and [security](security/README.md).

The organization uses [HCC policies](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md), and proposed shared governance standards. The repository begins private (no existing project visibility changed); open-source release follows review. AGPL-3.0 is the default license; upstream components retain their applicable licenses.

Project-backed development, background jobs and upgrade instructions: [Project workspace repair](docs/PROJECT-WORKSPACE-REPAIR.md).

## API documentation portal and privacy policy

Module API and guide snapshots are available at `/nextdeveloper/<module-id>`, for example `/nextdeveloper/nextai`; `/nextdeveloper/docs` lists all institution modules. NextRoadmap links each module to its documents. The portal shows committed source revisions, original-language fallback, local downloads and an explicit notice when no API contract is published. It does not execute examples or grant API permissions. NextAI external masking is mandatory; institution-local masking is a management setting. Pause, external access and size controls also govern legacy assistance. See [API usage](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.md).

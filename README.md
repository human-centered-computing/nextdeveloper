# NextDeveloper

**Human-centered software factory — human and AI collaboration, independent verification, open-source delivery.**

[English](README.md) · [Türkçe](README.tr.md)

NextDeveloper is an independent Human-Centered Computing project. It coordinates software delivery; it does not own other products' code repositories or runtime. Every product has its own repository, maintainer, release cycle and license.

**Status:** Documentation and architecture foundation. No operational factory, deployed agents, enforced CI gates or offline recovery capability yet.

## Roles and workspaces

| Role | Primary workspace | Responsibility |
|---|---|---|
| Orchestrator | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) | Task assignment, coordination, escalation |
| Analyst | [NextRoadmap](https://github.com/human-centered-computing/nextroadmap) | Canonical project analysis and planning |
| Human-Centered Transformation Architect | [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | Human needs, participatory transformation, rights and outcome criteria |
| Architect | [NextArchitecture](https://github.com/human-centered-computing/nextarchitecture) | Technical ADRs, contracts and boundaries |
| UX/UI designer | [NextDesign](https://github.com/human-centered-computing/nextdesign) | Original product UX/UI and accessibility |
| Developer | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [NextCode](https://github.com/human-centered-computing/nextroadmap/tree/main/NextCode) | Delivery coordination; source code stays in product repositories |
| Open-source specialist | [NextOpenSource](https://github.com/human-centered-computing/nextopensource) | Upstream/Core selection, license and adaptation evidence |
| Test specialist | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Independent test and quality evidence |
| Security specialist | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Threat modeling, security evidence and remediation |
| Auditor | [NextAudit](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAudit) | Independent evidence review; no self-approval |
| DevOps | [NextDevOps](https://github.com/human-centered-computing/nextdevops) | Build, release readiness, rollback and operational continuity |
| Human approver | [NextApproval](https://github.com/human-centered-computing/nextroadmap/tree/main/NextApproval) | Authorized human-only decision; independent review required |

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

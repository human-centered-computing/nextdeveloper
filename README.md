# NextDeveloper

**Human-centered software factory — human and AI collaboration, independent verification, open-source delivery.**

[English](README.md) · [Türkçe](README.tr.md)

NextDeveloper is an independent Human-Centered Computing project. It coordinates software delivery; it does not own other products' code repositories or runtime. Every product has its own repository, maintainer, release cycle and license.

**Status:** Documentation and architecture foundation. No operational factory, deployed agents, enforced CI gates or offline recovery capability yet.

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

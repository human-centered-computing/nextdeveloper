# Core

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

**Status:** ND-01 dependency-free Java 21 domain core implemented (`org.hcc.nextdeveloper.core`) with all 12 synthetic acceptance tests (`Nd01AcceptanceTests`, ND-01-T01 through ND-01-T12). Zero external runtime dependencies.

Implements task, role, distinct human/AI/hybrid actor, scoped expiring grant, immutable artifact revision, independent check, stale-revision invalidation, idempotent replay, synthetic contribution evidence, and human-only approval/simulated-delivery contracts, plus versioned Phase A provider and integration ports (`AiProviderAdapter`, `NextContributionPort`, `NextHumanOversightPort`, `NextRoadmapPort`).

Domain-level checks do not replace runtime authentication, enforced GitHub branch protection, or production authorization. Products remain independent of this core at runtime.

See the [human–AI task and authorization contract](TASK-ROLE-CONTRACT.md) and the [Phase A persistent service](../service/README.md).

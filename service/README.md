# NextDeveloper Service (Phase A Pilot — ND-02 / ND-03 / ND-04 Mock)

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

**Status:** Local Phase A pilot service (synthetic data, mock AI providers, no live external credentials or production deployment authorization).

## Implemented in this module
- **ND-02 persistent workflow:** Spring Boot 3.4 / Java 21 service backed by PostgreSQL 17 with Flyway migrations (`V1__initial_schema.sql`), full aggregate rehydration across container restarts, idempotent event deduplication (`processed_events`), and transactional outbox (`outbox_events`).
- **ND-03 authorization & NextID OIDC integration:** Supports both NextID OIDC JWT Resource Server validation (`NEXTDEVELOPER_OIDC_ENABLED=true`, integrated with NextLife) and standalone local synthetic pilot header authentication (`X-ND-Actor-Id` + `X-ND-Actor-Token`, constant-time SHA-256 verification), scoped expiring/revocable project grants, strict separation of author, independent reviewer, and human approver, unconditional denial of AI approval/delivery, and optional fail-safe NextLog audit forwarding (`NEXTLOG_AUDIT_URL`).
- **ND-04 provider-neutral AI seam (mock only):** `AiProviderRouter` with two distinct synthetic mock adapters (`mock-codex`, `mock-gemini`) enforcing capability matching, data classification policy, budget ceilings, and bounded retries. Zero external API calls or live secrets.
- **ND-P01 Phase A contract seams & multilingual UI (`ui/`):** Versioned interfaces and transparent Phase A adapters for `NextContribution` (`LOCAL_MOCK_NOT_BLOCKCHAIN`), `NextHuman` (`UNAVAILABLE_DEFERRED`, never fabricating a positive evaluation), and `NextRoadmap` (read-only mock reference), plus a 4-language (TR/EN/DE/AR + RTL) base-path-aware web UI (`/` and `/nextdeveloper/`) with NextID PKCE (S256) login and NextLife module navigation (`/api/modules`).

## Local Docker run and verification
```bash
cp .env.example .env   # keep .env untracked; adjust local placeholder values if needed
docker compose up -d --build
./scripts/docker-smoke-test.sh
docker compose down -v
```

## Known limitations
- Authentication uses synthetic local pilot tokens rather than NextID/OIDC/mTLS.
- AI execution adapters are deterministic mocks; no commercial or local LLM is invoked.
- `DELIVERED` is a simulated workflow state only; no product repository writes or production deployments occur.
- `NextHuman` Phase B oversight is deferred (`UNAVAILABLE_DEFERRED`); independent human review and deterministic checks remain mandatory.

### NextID resource configuration

In OIDC mode, configure an explicit trusted issuer. Tokens used with protected
NextDeveloper routes must include `nextdeveloper-api` as an access-token
audience. The NextID client must add the audience explicitly before this revision
is installed. Existing operation, project and human-review checks still apply.
The standalone synthetic pilot is unchanged.

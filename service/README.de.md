# NextDeveloper Service (Phase-A-Pilot — ND-02 / ND-03 / ND-04 Mock)

> Übersetzungsstatus: KI-unterstützter Entwurf, menschliche Sprachprüfung ausstehend.

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

**Status:** Lokaler Phase-A-Pilotdienst (synthetische Daten, Mock-KI-Adapter; keine echten Zugangsdaten und keine Produktionsfreigabe).

## In diesem Modul umgesetzt
- **ND-02 persistenter Workflow:** Spring Boot 3.4 / Java 21 mit PostgreSQL 17, Flyway-Migrationen (`V1__initial_schema.sql`), vollständiger Zustandswiederherstellung nach Container-Neustarts, idempotenter Ereignisdeduplizierung (`processed_events`) und transaktionaler Outbox (`outbox_events`).
- **ND-03 Autorisierung & NextID-OIDC-Integration:** Unterstützt NextID-OIDC-JWT-Validierung (`NEXTDEVELOPER_OIDC_ENABLED=true` in NextLife) sowie lokale Pilot-Header-Authentifizierung (`X-ND-Actor-Id` + `X-ND-Actor-Token`), projektbezogene befristete/widerrufbare Berechtigungen, Trennung von Autor, unabhängigem Prüfer und menschlichem Freigeber sowie optionale NextLog-Audit-Weiterleitung (`NEXTLOG_AUDIT_URL`).
- **ND-04 anbieterneutrale KI-Schnittstelle (nur Mock):** `AiProviderRouter` mit zwei synthetischen Mock-Adaptern (`mock-codex`, `mock-gemini`), Fähigkeits- und Datenklassifizierungsprüfung, Budgetgrenzen und begrenzten Wiederholungen ohne externe API-Aufrufe.
- **ND-P01 Phase-A-Vertragsgrenzen & mehrsprachige Oberfläche (`ui/`):** Versionierte Schnittstellen für `NextContribution` (`LOCAL_MOCK_NOT_BLOCKCHAIN`), `NextHuman` (`UNAVAILABLE_DEFERRED`, keine vorgetäuschte positive Bewertung) und `NextRoadmap` sowie eine 4-sprachige Weboberfläche (`/` und `/nextdeveloper/`) mit NextID-PKCE-Login und NextLife-Modulmenü (`/api/modules`).

## Lokaler Docker-Test
```bash
cp .env.example .env   # .env niemals in Git einchecken
docker compose up -d --build
./scripts/docker-smoke-test.sh
docker compose down -v
```

## Bekannte Grenzen
- Lokale Pilot-Tokens statt NextID/OIDC/mTLS; deterministische Mock-KI-Adapter; `DELIVERED` ist nur ein simulierter Zustand; `NextHuman` Phase B ist explizit `UNAVAILABLE_DEFERRED`.

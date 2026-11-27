# NextDeveloper Local Git

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

> Diese Zusammenfassung ist ein noch zu prüfender Übersetzungsentwurf, keine vollständige Übersetzung. Maßgeblich für Details und Abnahmekriterien ist die [englische Quelle](README.md).

Vorgeschlagene Docker-Vorlagen, kein installierter/zertifizierter Dienst. Workstation Forgejo/SQLite Loopback, Server Forgejo/PostgreSQL 17 isoliertes Netz. Installation optional. Herkunft, Support, Version und Digest prüfen; .env lokal, Geheimnisse außerhalb Git, pull_policy: never. Separater minimaler DB-Anwendungsbenutzer, kein öffentliches 5432/Setup, TLS/VPN/Proxy nach Prüfung. Mensch-/Agentenkonten getrennt, main-Schutz und Runner prüfen. Produkt-PRs mit unabhängigem Review und menschlicher Freigabe; Ausfall lokal arbeiten oder warten, kontrollierter Abgleich. Git/LFS plus Metadaten-/Artefakt-Backups, Offline-Build/Test und Restore. Keine Installation autorisiert.

## Verweise aus dem Original

- [Workstation](workstation/compose.yaml)
- [Server](server/compose.yaml)
- [Forgejo releases](https://forgejo.org/releases/)
- [Docker installation documentation](https://forgejo.org/docs/v15.0/admin/installation/docker/)
- [official image](https://hub.docker.com/_/postgres)
- [branch protection](https://forgejo.org/docs/latest/user/repository/protection/)
- [repository permissions](https://forgejo.org/docs/v17.0/user/collaboration/repo-permissions/)
- [Human-Centered Computing](https://github.com/human-centered-computing)
- [security, recovery and sync plan](ACCEPTANCE.md)
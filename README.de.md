[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextDeveloper

![Zwei Personen entwickeln und prüfen einen Prototyp aus Holz und Kupfer, vom Entwurf bis zum Test.](assets/module-cover.jpg)

[Revisionsgebundene Auslieferung](docs/END-TO-END-DELIVERY.md) ergänzt echte Produkt-Repositories, zwölf verpflichtende menschliche Prüfpunkte, menschlichen/KI-Code sowie Veröffentlichung, Build, Healthcheck, Bereitstellung und Rollback über ein konfiguriertes Profil. Explizite Aktivierung je freigegebener Aufgabe; keine implizite Live-Bereitstellung. Anleitung auf Englisch.

> Übersetzungsstatus: KI-unterstützter Entwurf, menschliche Sprachprüfung ausstehend.

Der ergänzte [Arbeitsbereich für zwölf Module](docs/MODULE-WORKSPACES.md) bietet rollenbezogene Berichte von Menschen/KI, unabhängige menschliche Entscheidungen und gespeicherte Pipeline-Berichte. [Zwölf Beispielidentitäten](config/module-access.example.json) sind enthalten. Lokaler Pilot; Berichtsgenehmigung ist keine Produktfreigabe. Anleitung auf Englisch.

## Release-Kandidat 0.1.0-rc.1

Der bestehende Fabrikpilot bietet persistierte Mehrdatei-Projekte und authentifizierten ZIP-Export,
strengere Pfad-/Testvalidierung, projektgebundene Start- und Leserechte, interne Konten ohne
Anmeldung sowie deklarierte menschliche/KI-Beitragszahlen für die aktuelle Revision.
Englisch ist die Standardsprache; Türkisch, Deutsch und Arabisch (RTL) bleiben wählbar.
Inhalte und Entwicklungshistorie bleiben erhalten. [Release und Validierung](docs/RELEASE-0.1.0-rc.1.md) sind die kanonische englische Quelle.

Die Git-Basis ist synthetisch, kein Checkout des Produkt-Repositories. Generierte Tests sind
standardmäßig deaktiviert und benötigen eine separate kurzlebige Umgebung ohne Zugangsdaten.
Beitragszahlen sind keine verifizierte Urheberschaft, Aufwandsprozente oder Wirkungsnachweise.
Automatische Prüfungen und KI-Notizen ersetzen keine unabhängige menschliche Freigabe.
Build: `mvn -B verify`; Python: `python3 -m unittest discover -s tests -v`.
Lokaler Pilot: `docker compose up -d --build`, danach `./scripts/docker-smoke-test.sh`.
Privater Vorschau-Kandidat, keine Produktionsbereitstellung.

**Menschenzentrierte Softwarefabrik – Zusammenarbeit von Mensch und KI, unabhängige Verifikation und Open-Source-Lieferung.**

NextDeveloper ist ein eigenständiges HCC-Projekt zur Lieferkoordination; Produkt-Repositorys, Laufzeit, Maintainer, Releases und Lizenzen bleiben eigenständig.

**Status:** Phase-A-Softwarefabrik-Pilot umgesetzt (`core/` abhängigkeitsfreier Java-21-ND-01-Domänenkern + 12 Abnahmetests; `service/` Spring-Boot-3.4.5- + PostgreSQL-17-Dienst mit NextID-OIDC-JWT-Unterstützung, optionaler NextLog-Weiterleitung, autonomer isolierter Git-Pipeline mit begrenzter Selbstkorrektur und Exact-Commit-Sicherheitsprüfung sowie deterministischen Mock- und konfigurierbaren lokalen/Cloud-KI-Adaptern; `ui/` 4-sprachige NextLife-Oberfläche für `/nextdeveloper/`). Live-KI-Endpunkte erfordern vom Betreiber bereitgestellte Umgebungsvariablen und schließen bei fehlender Konfiguration sicher (fail-closed); noch keine GitHub-Schreibzugangsdaten, kein NextHuman-Phase-B-Dienst (`UNAVAILABLE_DEFERRED`), keine NextContribution-Blockchain (nur lokaler Mock) und keine Produktionsfreigabe.

## Rollen und Arbeitsbereiche

| Rolle | Primärer Arbeitsbereich | Verantwortung | Detaillierte Beschreibung |
|---|---|---|---|
| Orchestrator | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) | Aufgabenverteilung, Koordination, Eskalation | Koordiniert den vollständigen Lieferzyklus: liest genehmigten Umfang, weist menschlichen, KI- oder hybriden Fachkräften Aufgaben zu, verwaltet Abhängigkeiten und Übergaben, eskaliert offene Fragen und Genehmigungen. Verlinkt exakte Revisionen; keine Ausweitung eigener Rechte, Selbstfreigabe oder Umgehung menschlicher Entscheidungen. |
| Analyst | [NextRoadmap](https://github.com/human-centered-computing/nextroadmap) | Maßgebliche Analyse und Planung | Untersucht Ist-Zustand, menschliche Bedürfnisse, Anforderungen, Lücken, Alternativen, Open-Source-Wiederverwendung, Risiken, Abhängigkeiten und Abnahmekriterien vor Umsetzung. Pflegt bestehenden Projektordner in NextRoadmap, verlinkt geprüfte Fachbelege und legt begrenzte Änderungen zur Prüfung vor. Analyse allein autorisiert keine Entwicklung. |
| Human-Centered Transformation Architect | [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | Menschliche Bedürfnisse, partizipative Transformation, Rechte und Wirkungskriterien | Ermittelt grundlegende Bedürfnisse, untersucht soziale, organisatorische, prozessuale und technische Alternativen einschließlich Nichtveränderung, schützt Teilnahme, Rechte, Inklusion und Autonomie. Erfasst Ausgangslage, Ziel, Nutzen- und Schadensindikatoren im eigenen Projektbereich; liefert geprüfte Erkenntnisse an NextRoadmap und koordiniert Wirkungskontrolle mit NextResult und NextAudit. Ersetzt weder technische Architektur noch menschliche Freigabe. |
| Architect | [NextArchitecture](https://github.com/human-centered-computing/nextarchitecture) | Technische ADRs, Verträge und Grenzen | Überführt geprüfte Anforderungen und menschliche Nutzenziele in technische Architektur: Domänen- und Dienstgrenzen, Datenverantwortung, API-/Ereignisverträge, Abhängigkeiten, Leistung, Resilienz und Wartbarkeit. Dokumentiert Alternativen und Abwägungen als ADRs in NextArchitecture und legt sie vor Umsetzung zur Prüfung vor. |
| UX/UI designer | [NextDesign](https://github.com/human-centered-computing/nextdesign) | Eigenständiges Produktdesign und Barrierefreiheit | Erforscht autorisierte Nutzerbedürfnisse und Aufgaben; entwickelt eigene Nutzerreisen, Informationsarchitektur, Interaktion, visuelle Identität und Prototypen. Definiert Barrierefreiheit, Bedienbarkeit, Tastaturnavigation und Lokalisierung in NextDesign, prüft Alternativen mit Nutzern, soweit autorisiert, holt menschliche Konzeptfreigabe ein. Keine Kopie proprietärer Oberflächen. |
| Developer | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [NextCode](https://github.com/human-centered-computing/nextroadmap/tree/main/NextCode) | Lieferkoordination; Quellcode im Produkt-Repository | Implementiert autorisierte Anforderungen und geprüfte Technik-/Designentscheidungen als begrenzte Code-, Test- und Dokumentationsänderungen im eigenständigen Produkt-Repository. Nutzt Eigenentwicklung oder Upstream-erhaltende Anpassung, dokumentiert Änderungen, Grenzen und reproduzierbare Prüfung, reicht PRs zur unabhängigen Prüfung ein. Keine Selbstfreigabe oder autonome Veröffentlichung. |
| Open-source specialist | [NextOpenSource](https://github.com/human-centered-computing/nextopensource) | Upstream/Core-Auswahl, Lizenz- und Anpassungsbelege | Prüft Core- und Upstream-Alternativen vor Eigenentwicklung. Erfasst exakte Revisionen, Lizenzen, Hinweise, Herkunft, Wartung, Abhängigkeiten, Sicherheitsrisiken, Anpassungsgrenzen und Updatestrategie in NextOpenSource. Erhält Herkunft und Urhebernennung, trennt Lokalisierung und eigenen Produktwert und legt Empfehlung zur Prüfung vor. |
| Test specialist | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Unabhängige Test- und Qualitätsnachweise | Plant und führt autorisierte unabhängige Funktions-, Integrations-, Regressions-, Leistungs- und Barrierefreiheitstests anhand geprüfter Abnahmekriterien durch. Erfasst getestete Revisionen, reproduzierbare Methoden, Ergebnisse, Fehler, Grenzen und Wiederholungsnachweise in NextSecurity; ausführbare Tests bleiben beim Produkt. Abnahmeprüfung ist vom Autor getrennt. |
| Security specialist | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Bedrohungsmodellierung, Sicherheitsnachweise und Behebung | Identifiziert Bedrohungen, Schwachstellen, Datenschutz-, Zugriffs- und Lieferkettenrisiken im ausdrücklich genehmigten Rahmen. Dokumentiert Modelle, erlaubte Prüfungen, bereinigte Befunde, Prioritäten und Nachtests der exakten Revision in NextSecurity. Sensible Belege in zugelassenen geschützten Kanälen. Kein standardmäßiger Produktionszugriff oder Release-Recht. |
| Auditor | [NextAudit](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAudit) | Unabhängige Belegprüfung; keine Selbstfreigabe | Prüft revisionsbezogene Belege unabhängig gegen Anforderungen, menschenzentrierte Prinzipien, Qualität, Sicherheit, Lizenz und Governance. Dokumentiert Befunde, Interessen­konflikte, Grenzen und Schlussfolgerung nach Integration in NextAudit, verlangt ggf. Korrektur oder Eskalation. Ändert geprüfte Ergebnisse nicht, prüft eigene Arbeit nicht und ersetzt keine menschliche Freigabe. |
| DevOps | [NextDevOps](https://github.com/human-centered-computing/nextdevops) | Build, Freigabebereitschaft, Rollback und Betriebskontinuität | Bereitet reproduzierbare Builds, Artefaktherkunft, Umgebungsanforderungen, Lieferung, Rollback, Monitoring, Backup/Wiederherstellung und Kontinuitätsnachweise vor. Pflegt Projektakten in NextDevOps und koordiniert autorisierte Prüfung mit NextSecurity, NextAudit, NextMonitor und NextLog. Produktion, Zugangsdaten und Release nur mit gesonderter menschlicher Autorisierung. |
| Human approver | [NextApproval](https://github.com/human-centered-computing/nextroadmap/tree/main/NextApproval) | Autorisierte menschliche Entscheidung; unabhängige Prüfung nötig | Verantwortlicher autorisierter Mensch prüft Umfang, Risiken, unabhängige Belege, offene Befunde und exakte Artefaktrevision, genehmigt, lehnt ab, vertagt oder fordert Korrekturen. Dokumentiert Entscheidung und Begründung im geltenden Verfahren (NextApproval nach Integration). Neue Revision erfordert neue Prüfung; KI kann diese Rolle nicht ersetzen. |

Alle Fachrollen außer Human approver können autorisierte Menschen, KI oder hybride Akteure übernehmen. Freigabe ausschließlich menschlich. NextRoadmap, NextArchitecture, NextDesign, NextOpenSource, NextSecurity, NextDevOps und HCTA sind unabhängige private Dokumentationsbereiche mit zentralen Standards und Projektordnern; NextDeveloper koordiniert und verlinkt exakte Revisionen statt Duplikate. NextCode, NextResult, NextAudit und NextApproval verweisen auf geplante Modulanalysen, keine laufenden Integrationen. HCTA arbeitet mit NextVoice, NextVote, NextProject und unabhängiger Wirkungskontrolle; nicht technischer Architect. NextSecurity vereint Tests und Sicherheit, kein separates NextTest. Keine autonome Produktionsberechtigung.

## Architektur
- Modularer Java/Spring-Boot-Kern (Temporal als Kandidat für langlebige Workflows).
- Rollenbasierte menschliche, KI- und hybride Ausführung mit unabhängiger Prüfung und menschlicher Release-Freigabe.
- Austauschbare KI-Anbieter mit eigenen Adaptern und Fähigkeiten, kein Pflichtmodell.
- Eigenentwicklung und Upstream-erhaltende Open-Source-Anpassung.
- GitHub-zuerst, validierte lokale Kontinuität, spätere NextLife-Integration.
- Eigenständiges Produktdesign, Barrierefreiheit, reproduzierbare Tests, Sicherheits- und Lizenzprüfung.
- Beitragsbelege für NextContribution, unabhängige NextAudit-Prüfung und menschliche Wirkung über NextResult nach Integration.

[Architektur](docs/ARCHITECTURE.md) · [Roadmap](docs/ROADMAP.md) · [Rollen](agents/README.md) · [Workflow](workflows/README.md) · [Sicherheit](security/README.md).

[HCC-Richtlinien](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md) und gemeinsame Governance-Standards gelten. Das Repository ist zunächst privat; Open-Source-Freigabe nach Prüfung. Standardlizenz AGPL-3.0; Upstream-Komponenten behalten ihre jeweiligen Lizenzen.

## API-Dokumentationsportal und Datenschutz

Versionierte API-Dokumente und Leitfäden stehen unter `/nextdeveloper/<modul-id>`, etwa `/nextdeveloper/nextai`; `/nextdeveloper/docs` listet die Institutionsmodule. NextRoadmap verlinkt jedes Modul. Das Portal zeigt Quellrevision, Sprachfallback, lokale Downloads und fehlende API-Verträge ausdrücklich an. Es führt keine Beispiele aus und erteilt keine API-Rechte. Externe NextAI-Maskierung ist verpflichtend; interne Maskierung ist eine Verwaltungseinstellung. Pause, externe Freigabe und Grenzen gelten auch für ältere Assistenzendpunkte. [API-Nutzung, Englisch](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.md).

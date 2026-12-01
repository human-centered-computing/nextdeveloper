# Core

> Übersetzungsstatus: KI-unterstützter Entwurf, menschliche Sprachprüfung ausstehend.

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

**Status:** Abhängigkeitsfreier Java-21-Domänenkern ND-01 (`org.hcc.nextdeveloper.core`) mit allen 12 synthetischen Abnahmetests (`Nd01AcceptanceTests`, ND-01-T01 bis ND-01-T12) umgesetzt. Keine externen Laufzeitabhängigkeiten.

Implementiert Aufgaben-, Rollen-, getrennte Mensch-/KI-/Hybrid-Akteurs-, befristete Berechtigungs-, unveränderliche Artefaktrevisions-, unabhängige Prüf-, Wiederholungs-, synthetische Beitragsbeleg- und rein menschliche Freigaberegeln sowie versionierte Phase-A-Schnittstellen (`AiProviderAdapter`, `NextContributionPort`, `NextHumanOversightPort`, `NextRoadmapPort`).

Domänenprüfungen ersetzen keine Laufzeit-Authentifizierung, erzwungenen Branch-Schutz oder Produktionsautorisierung. Produkte bleiben zur Laufzeit unabhängig. Siehe [Vertrag für Mensch-KI-Aufgaben und Autorisierung](TASK-ROLE-CONTRACT.md) und [Phase-A-Service](../service/README.de.md).
# Roles and actor modes

A role is a responsibility; the actor may be human, AI, or hybrid. A human maintainer remains accountable. Assign separate scopes and credentials to authors, auditors and deployment actors.

| Role | Output | Constraint |
|---|---|---|
| Orchestrator | Task assignment, state and escalation | Cannot grant itself privileges |
| Analyst | Requirements and human benefit criteria | No unilateral scope expansion |
| Architect | ADRs, contracts and risk analysis | Reviewed before build |
| UX/UI designer | Distinct design alternatives and acceptance | Human approval of concept |
| Developer | Proposed code and tests | No self-approval or release |
| Open-source specialist | Upstream provenance, license, adapter plan | No concealed upstream patches |
| Test specialist | Repeatable functional/performance evidence | Separate from author for acceptance |
| Security specialist | Threat model and security evidence | No production access by default |
| Auditor | Independent revision-specific assessment | Cannot modify reviewed output or own gate |
| DevOps | Reproducible build and release preparation | No autonomous production deployment |
| Human approver | Recorded scope/risk/release decision | Human only; independent review still required |

An AI audit is evidence, not a substitute for a mandatory qualified human review. If such a human is unavailable, hold the release.

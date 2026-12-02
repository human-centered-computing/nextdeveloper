# Roadmap

## Implementation checkpoint — 2026-12-02

- [x] ND-01 Java domain with human/AI/hybrid attribution and revision-bound gates.
- [x] ND-02 JDBC/Flyway service, persisted evidence and transactional outbox pilot.
- [x] ND-04 two mock adapters plus optional configured cloud/local/host CLI adapters.
- [x] Bounded synthetic Git workflow, structured multi-file bundle and persisted ZIP export.
- [x] Current-revision declared human/AI segment and actor counts; English default and four-language resources.
- [x] Local Maven verification and regression tests; see release validation for exact results.
- [ ] Independent human review and merge of the complete implementation PR.
- [ ] Separate trusted disposable worker with network/credential isolation and resource quotas.
- [ ] Clone actual product revision, apply scoped edits without replacing existing files, publish a reviewed PR.
- [ ] Durable asynchronous runs, failure records, concurrency control, aggregate budget/time accounting.
- [ ] Project membership authorization for OIDC; full detail-string localization and accessibility audit.
- [ ] Comprehensive dependency/history/secret/license/SBOM review before public production release.
- [ ] Verified NextContribution receipts and NextResult outcome measurement.

The historical foundation phases below are preserved as design history; unchecked tasks are not
claims that their entire scope is still unimplemented. Implementation status above and actual
verification evidence take precedence.


## Phase 1 — Governance and architecture (current)
- [x] Establish independent repository with license.
- [ ] Human review of organization governance and NextLife architecture PRs.
- [ ] Review this repository foundation, confirm role separation, acceptance contract and publication scope.
- [ ] Configure verified branch rules, trusted checks and credentials; document feature availability.

## Phase 2 — Minimal workflow
- [ ] Review the proposed [task and authorization contract](../core/TASK-ROLE-CONTRACT.md); define portable task and evidence schemas, then implement Java modular core and GitHub adapter.
- [ ] Pilot workflow persistence, human task/approval and a provider adapter; test a second provider.
- [ ] Build local executable test scripts and isolated runner; evaluate Temporal.

## Phase 3 — Production tracks
- [ ] Native Java service pilot with independent review.
- [ ] Open-source adapter pilot; simulate upstream upgrade with unchanged customization.
- [ ] Prototype design approval, contribution and audit capture; review [NextContribution integration and its internal blockchain design](../contribution/BLOCKCHAIN.md), using synthetic off-chain evidence first.
- [ ] Prove failed checks prevent release and no actor can self-approve.

## Phase 4 — Recovery and evolution
- [ ] Restore Git/LFS and approved project metadata; independently run build/tests offline.
- [ ] Validate local backend and controlled synchronization; test human/local AI mode.
- [ ] Integrate independent NextLife services incrementally; verify compatibility. Evaluate permissioned blockchain options, independent validator governance, privacy and costs, then validate NextContribution proofs in a separately approved Docker pilot. No separate blockchain product.
- [ ] Human-approved open-source release after licensing, security and privacy audit.

No date or successful test is claimed until evidence exists.

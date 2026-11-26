# Roadmap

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

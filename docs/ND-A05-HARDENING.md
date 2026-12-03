# ND-A05 preliminary hardening — review candidate

This is an AI-assisted correction to the project-workspace draft, not independent approval.

- V8 replaces project-wide job authority with an inert grant marker excluded from normal authorization queries. The original verified session is held only in process memory until job completion; queued work is not automatically replayed after process loss. Required scope authority and NextProject source version/digest/institution are checked again at start and security checkpoints. Existing V7 active jobs are interrupted on upgrade; reauthorize deliberately.
- Job owner leases are extended by heartbeat; expired leases are interrupted conditionally. Terminal updates require the current owner and live lease. There is no claim of exactly-once external execution or interruption of an already in-flight model or host call.
- Direct delivery, legacy pipeline, and specialist approval routes check fresh NextProject source; module report authorization uses the same institution check as workflow authorization.
- External live NextRole project membership, fine-grained repository entitlements, immediate JWT revocation/introspection, durable secure service delegation across restarts, cancellation of running external calls, multi-instance delivery checkpoint reconciliation, and full CODE_ONLY/production acceptance are still open. No automatic release or human approval.
- New regression tests cover stale queued and legacy routes, revoked stored grants, lease expiry and retained grants across institution boundary. Existing mock/pilot tests remain, and the companion NextProject draft requires V2. CI and independent acceptance are required before merge. Shut down old API workers before migration; no live deployment performed.

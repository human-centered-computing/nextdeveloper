# PR #10 merge follow-up — 2026-12-02

The founder explicitly requested merging the tested NextDeveloper work on GitHub after the
local Docker deployment. Open automated review findings were checked before merge.

## Review fixes

- Task mutations now acquire a database row lock before rehydrating the aggregate and keep it
  through validation, persistence and transaction commit. Competing requests re-evaluate the
  committed state instead of overwriting a stale approval/revision snapshot.
- AI execution accepts only ASSIGNED or IN_PROGRESS tasks. A committed human stop/cancel,
  terminal state or pending review prevents a new provider invocation and execution event.
  An already-running synchronous provider call is not remotely cancellable; stop transactions
  serialize behind that call. Durable cancellation remains a later pipeline feature.
- Outbox events and the NextLife task summary now use the same project/classification visibility
  as task reads. Unauthorized events are excluded; filtering after the bounded recent window
  may return fewer than the requested number of events.

## Evidence

`mvn -B verify`: **34 Java tests passed**, zero failures/errors/skips (14 core, 20 service).
New integration regressions run competing transactions, verify the second transition waits and
rejects the stale operation, and verify human STOP_BLOCK/REJECT_CANCEL prevent further AI
execution. API regressions verify cross-project outbox and summary isolation. These host tests
use H2 in PostgreSQL mode; independent PostgreSQL concurrency verification remains useful.
GitHub Java 21 and repository guard checks must pass on the final follow-up commit before merge.

The `v0.1.0-rc.1` tag and its Docker deployment remain immutable historical validation evidence.
This follow-up is a new commit on the existing PR. Merge authorization does not certify production
readiness, verified authorship or human impact, and does not silently advance that local deployment.

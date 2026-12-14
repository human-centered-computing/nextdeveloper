# Pre-repository analysis brief

`GET /api/v1/projects/{projectId}/analysis-brief` retrieves a source-bound
planning brief. It does not require a repository, commit, task, Git broker,
provider, or delivery profile. NextDeveloper is not reporting that analysis
started, finished or was approved.

- The caller needs a valid NextID session for the `nextdeveloper-web` client,
  the `nextdeveloper-api` audience, and the explicit `nextdeveloper.create`
  role. NextDeveloper forwards the same verified token to the configured
  NextProject service; that service also enforces its normal project/institution
  read authorization. The export institution must match the token.
- The export must be a supported SHA-256 versioned snapshot and have the exact
  `project.development: {path: "NEXTDEVELOPER", moduleName: "NextExample"}`
  selection. A missing selection is not treated as authorized to prepare this
  new brief. The existing legacy task import is unchanged.
- `ANALYSIS_BRIEF_PREPARED` contains the canonical name, source tag/digest,
  project title, need, baseline, expected benefit, and the proposed
  Orchestrator → Analyst sequence. The input descriptions are source statements,
  not independently verified findings or permission to perform work.
- `analysisRequested`, `humanReviewed`, `persisted`, and
  `repositoryRequired` are all false for this preview. No task, account,
  approval, provider request, publication, or delivery is created. A future
  persisted analysis flow needs authorized specialist submission, independent
  review and source-change invalidation before there is a path to coding.

## Request a human analysis

Once the authorized reader has reviewed the brief, use
`POST /api/v1/projects/{projectId}/analysis-requests` with a UUID
`Idempotency-Key` and the brief's `canonicalModule` and `sourceDigest`. The
server re-fetches the same user's authorized NextProject export and rejects a
changed module or digest before persisting. A successful response is 201 with
`REQUESTED`; an identical replay under the same signed requester, institution,
project and key is 200 with the original request ID. Using the same key for a
new source snapshot is rejected rather than changing the queued record.

The database retains only institution, project, canonical module, source
digest, signed subject, request identity/time and status. No report text,
feedback, tokens or source text are retained. `REQUESTED` means pending a
human analyst, not approval, human review, or work executed. A later
authorization-controlled analyst workflow must reload and recheck the bound
source, and must not treat the request as approval to create a repository,
invoke AI, start development, publish or deploy.

## Private human drafts and decisions

The request owner with `nextdeveloper.create` can save a human-authored
analysis body with `POST /api/v1/projects/{project}/analysis-requests/{request}/drafts`.
Supply JSON `{"priorRevision":0,"body":"..."}` for the first draft, or the
returned revision number for the next one. Each save appends an immutable
revision; a stale prior revision is rejected rather than overwriting a draft.
Only analysis text belongs in the body. Do not paste credentials, raw
feedback, unrelated records, or restricted data. Do not render this text as
trusted HTML.

The owner or a human with `nextdeveloper.review` and the usual NextProject
read authorization can read a specific revision at `.../drafts/{revision}`
or read the latest at `.../drafts/latest`. Each read and write checks the
current NextProject institution, module and source digest before accessing the
request. A changed source stops access through these workflow routes; audited
historical access after a source change is not part of this interface.

A different authorized human reviewer may record one decision per current
revision via `POST .../drafts/{revision}/review` with the exact returned
`bodyDigest` and a `decision` of `ANALYSIS_APPROVED` or
`CHANGES_REQUESTED`. A new revision has no inherited review. Historical
approvals remain attached to the reviewed revision only. The analysis review
is not permission to export: every response has
`publicationAuthorized: false`, and no route here invokes Git, providers,
release or deployment. An explicit authorized export decision must be
handled separately.

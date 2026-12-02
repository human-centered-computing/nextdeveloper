# NextDeveloper 0.1.0-rc.1 — private preview

Date: 2026-12-02 (Europe/Istanbul). AGPL-3.0. This tag identifies a review candidate,
not a production deployment or an independent approval. The existing implementation PR #10
remains the review and merge path. Repository visibility and branch protection are unchanged.

## Included

- Existing Java 21 core, persistent Spring Boot/PostgreSQL workflow, role catalog, provider
  adapters, NextID integration seams and four-language operator UI retained.
- Existing uncommitted multi-file generation work completed with strict path, duplicate,
  size and runner validation; persisted output and authenticated ZIP export.
- Project/classification checks before pipeline delegation, task inspection and ZIP access;
  internal workers cannot authenticate with predictable credentials.
- Current-revision human/AI contribution segment and distinct actor counts, with explicit
  unverified status. Hybrid collaboration does not combine identities or credit uploaders.
- English default UI; Turkish, German and Arabic resources retained, including new controls.
- Generated code execution disabled by default. Mock synthetic execution remains available.
  Real generated tests require a separate disposable environment without credentials.
- Complete provider output retained up to 48,000 characters; empty/oversized output fails
  explicitly instead of silently truncating project JSON. Local producer prompts and output
  token limit support structured projects; live inference remains unverified.
- CI explicitly installs Java 21 and runs package verification, Python contracts and UI syntax.
- Docker build uses a dependency cache with the actual verify step, avoiding a separate
  reactor-wide `dependency:go-offline` prefetch that stalled during this validation.

## Reproduction

Prerequisites: Java 21+, Maven, Python 3, Node.js for UI syntax, Git; Docker/Compose and jq for
container integration. Maven requires dependency downloads on first build.

```sh
mvn -B verify
python3 -m unittest discover -s tests -v
node --check ui/public/app.js
bash -n scripts/docker-smoke-test.sh
python3 security/checks/repository_guard.py --repo . --revision "$(git rev-parse HEAD)"
```

```sh
API_PORT=18197 UI_PORT=18080 docker compose -p nd-rc-validation up -d --build
BASE_URL=http://127.0.0.1:18080 COMPOSE_PROJECT_NAME=nd-rc-validation ./scripts/docker-smoke-test.sh
API_PORT=18197 UI_PORT=18080 docker compose -p nd-rc-validation down
```

Use a separate test project and test database volume. The CLI bridge uses provider-specific read-only/planning
flags; it is not a host confidentiality sandbox and was not invoked in this validation. Do not run the restart smoke script
against a live operator deployment. Existing databases need backup before migration; V3 only
adds nullable generated output storage. Reverting the application to the earlier version does
not require dropping V3 data. Never remove a production volume as rollback.

## Validation evidence

- Host OpenJDK 26.0.1 compiling with Java 21 release target: `mvn -B verify` passed,
  **32 Java tests** (14 core, 18 service), zero failures/errors/skips; executable service JAR built.
- Python: **16 tests** passed (9 repository guard, 5 CLI bridge, 2 localization).
- JavaScript syntax, shell syntax and whitespace checks passed.
- Java 21 container build passed, including dependency-free core compilation and all 32 Java tests.
- Dedicated `nd-rc-validation` PostgreSQL 17/API/UI stack passed the smoke script: authentication,
  cross-project denial, idempotent contribution replay, two mock providers, failed-check and AI
  approval rejection, human approval, state/evidence recovery after restart, two-round synthetic
  correction, mandatory human gate, contribution counters and identical ZIP file contents after
  a second restart. Temporary 502 responses during restart were retried until health recovered.
- Java 21 API image: built locally; no container registry publication or production deployment.
- Exact candidate committed-tree guard is run after commit; the result and final SHA are recorded
  in the PR description. The portable guard covers limited patterns, not a full security audit.

The initial restricted host run failed on Mockito agent attachment and Maven cache/socket
permissions. Subclass mock configuration and an authorized verification run completed; no
failing result is presented as a pass. Cloud/CLI providers were not invoked with real tasks or
billed in this validation. Existing Gemini authorship is user-reported; Git history identifies
Murat DELEN commits, and no independent model-level authorship proof was available. Pre-existing
local edits were retained and extended with Codex assistance; neither model is credited as human.

## Remaining limits and release gates

This is a working local factory pilot, not a finished production autonomous factory. Its Git
workspace starts from synthetic files, not the declared product revision. Real source checkout,
scoped changes to existing products, GitHub PR adapters, independent acceptance execution and a
separate trusted worker remain necessary. Generated tests are not independent acceptance proof.

Synchronous pipelines lack durable failure/restart recovery and concurrency control. Budget
checks are per-call estimates, not verified aggregate spending limits. Provider review text is
advisory. OIDC realm-role permissions need project membership mapping. Some older UI detail
strings remain English. Browser accessibility and live OIDC end-to-end verification were not
performed. NextContribution receipts/blockchain and NextResult outcomes are not verified.

Before production/public release: independent human review of exact revision, comprehensive
secret/history/dependency/license/SBOM audit, enforced trusted review checks, external worker
isolation, backup/restore validation and authorization review. No autonomous merge or deployment.

# Project workspace repair — 2026-12-03

This repair follows NextRoadmap's [project-driven design](https://github.com/human-centered-computing/nextroadmap/blob/main/NextDeveloper/PROJECT-DRIVEN-FACTORY.md), [factory-first plan](https://github.com/human-centered-computing/nextroadmap/blob/main/NextDeveloper/FACTORY-FIRST-PLAN.md) and delivery-readiness analysis. It implements project intake and development execution; it does not complete every proposed institutional integration.

## Corrected behavior

- Import an authorized NextProject through its server-side `factory-export` endpoint. Store source version, digest, original need and institution separately from editable clarification. Repeated request keys return the existing task; changed source requires a new intake before approval/execution.
- Choose the actual product repository and explicit application directory. NextCode requires an application directory. Resolve the real Git revision on the trusted host. Specialist roles no longer redirect a product into the specialist documentation repository.
- Start in CODE_ONLY delivery mode without needing deployment credentials. Later attach an operator-controlled release profile; changed profile invalidates DevOps evidence. Existing deployment gates remain mandatory for release.
- Queue long operations with HTTP 202, persistent status and a short-lived, task-scoped human delegation. Poll/reload without repeating work. Restarted running jobs become INTERRUPTED, requiring a deliberate retry. No human bearer token is persisted in the job.
- Reject disabled providers before starting work. View permissions cannot write/review. A human session cannot impersonate a background AI identity; institution-bound projects require matching verified claims.
- Task reads only query cached NextHuman service status. They do not invoke model evaluation or fabricate passed privacy/accessibility/security checks. NextLog uses the contracted authentication header and minimized event fields.
- Scoped source transport reads only the selected application's regular UTF-8 files. The host applies changes on the exact base, retains siblings/unmentioned files and produces an incremental Git bundle. External tests execute the actual candidate. Traversal, symlink ancestry and cross-directory changes are rejected. Existing source limits still apply within the selected directory.

## Operator/user path

1. Run a compatible NextProject with the factory-export endpoint and configure the existing NextDeveloper integration URL/authentication. A project can be created manually through NextProject's API without inventing NextVoice feedback.
2. In NextDeveloper select the authorized project, product repository, canonical module and application directory. Review the immutable need, add clarification and measurable acceptance criteria; create the task.
3. Approve scope with an authorized human identity. Choose an enabled producer and a separate reviewer (or human review). Start the background operation and review its recorded result.
4. Approve each specialist report with an independent authorized person. Repeat through the developer candidate; inspect the exact revision and external test evidence. Completed reports remain in the task's history.
5. For deployment, configure the existing trusted-host release profile and enable delivery, attach that profile and complete all remaining human-controlled quality/release gates. CODE_ONLY is not a deployment success.

## Upgrade and validation

Deploy the matching NextProject backend first, then rebuild NextDeveloper API, UI and host bridge from this revision. Back up the database, apply Flyway V5–V7 through application startup, and check `/actuator/health` and `/api/v1/integrations/status`. Capabilities must include `project-workspace-v1`. Replacing repository files alone does not update already-running containers. Existing institution containers were not restarted during this validation.

Validation uses unit/integration suites plus `tests/acceptance/project_workspace.py --nextproject-jar /absolute/path/to/nextproject.jar`. The opt-in `--live-local-ai` flag uses the existing approved local NextAI route for synthetic developer code only; it needs a locally configured NextID/NextAI workload. Other specialist drafts and oversight status are explicit fixtures. The harness uses temporary PostgreSQL, the real Java services, trusted Git broker, a sibling-product repository, independent JWT identities and the real external test runner. It does not deploy into the institution stack. `--serve` retains the temporary UI until `/test/stop` is requested.

The 2026-12-03 live local run passed seven planning/developer stages with independent human decisions, generated a real Python calculator candidate (`72c27383524f1fea15b4556b53d3a513c84100f4` in the disposable fixture repository) and passed its external unittest. No NextHuman model evaluation occurred on task reads. This run proves intake-to-tested-candidate, not all twelve production release stages. The earlier delivery driver tests remain separate evidence.

## Remaining boundaries

Canonical `<Module>/<project UUID>.md` publication with a conflict-safe NextRoadmap broker, Council decisions, institutional maintenance inboxes and full production rollout are not implemented by this repair. The acceptance harness does not substitute fixture oversight or planning text for production evidence. Large/binary applications still need a reviewed transport policy beyond the bounded text workspace. NextProject's existing UI may still require feedback even though its API now supports manual projects.

Final local suites: 61 Java tests in NextDeveloper, 5 NextProject API tests, 33 Python contract/security/localization tests and the example product HTTP test passed. JavaScript syntax and Git whitespace checks passed. Tests requiring temporary HTTP sockets were run with local network access; the restricted execution mode cannot bind those sockets.

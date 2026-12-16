# Revision-bound module delivery handoff

The local workflow order is planning and design → scoped NextCode candidate →
isolated tests and local RUN/health → independent review of that exact revision →
explicitly authorized GitHub publication. Production deployment is separate and
comes after GitHub proof, not after a local RUN or save.

Existing managed-task routes under `/api/v1/tasks/{taskId}/delivery`:

- `GET` reads checkpoint status. It does not call the delivery bridge.
- `POST` initializes a permitted profile with a pinned product source.
- `POST /advance` continues to the next review checkpoint. The DEVOPS checkpoint
  verifies exact build and health with the trusted operator profile. The built-in
  driver verifies in a temporary Mac/Docker runtime and removes the container
  after probing it; this is not deployment.
- `POST /human-code` accepts a scoped, attributable human proposal when allowed.
- `POST /save-nextcode` saves approved local handoff material when bound to a
  specific NextCode application. It does not by itself publish to GitHub.
- `POST /publish` is an explicit authorized action, not invoked by RUN/TEST.
  The exact revision must already have independent approval. The standard
  GitHub path confirms a proposal branch; it does not imply merge to main.
- `POST /deploy` is separate and rejects everything except trusted exact
  GitHub repository/base commit/final commit/branch proof after approval. A local
  receipt, missing fields, ambiguous legacy data or stale proof leaves the
  status unchanged and does not reach the release driver.

Managed-task status adds `publicationState`:

| Value | Meaning |
| --- | --- |
| `NOT_RECORDED` | No storage receipt exists. |
| `LOCAL_NEXTCODE_AWAITING_GITHUB_APPROVAL` | The exact approved candidate was saved locally; GitHub approval/synchronization is still required. |
| `GITHUB_PROPOSAL_PUBLISHED` | The trusted storage receipt matches the exact reviewed proposal branch and commit; it does not claim a merge. |
| `UNVERIFIED` | Receipt is malformed, legacy, stale or does not match the current candidate. |

No route accepts a publication receipt supplied by the browser. The NextCode
to GitHub handoff still needs a separately authorized and verified synchronization
path; it does not fall back to GitHub automatically. The existing independent
specialist approval gates remain intact; grouping information together for the
reviewer does not convert an AI draft or an automated test into approval.

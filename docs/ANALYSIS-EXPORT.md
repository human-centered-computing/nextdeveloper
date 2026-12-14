# Analysis stays private until an approved export

The institutional database remains the authority for analysis, versions and reviews.
NextCode's workspace should display database-backed analyses under the same roles; a
local module and private analysis work do not need GitHub. Collaborative GitHub use is a
separate, explicit choice of an institution-approved repository, team access and reviewed
revision. It must not automatically copy private analysis into a local Git history, a
shared branch, or a release.

The existing approved Analyst report export remains a bounded, optional NextDeveloper
proposal to the **private** NextRoadmap destination:

1. Load the approved report's exact Markdown and SHA-256 through
   `GET /api/v1/tasks/{taskId}/roadmap/proposal-preview`. The preview does not call GitHub.
2. Inspect the private target and existing base/blob. The authorized operator confirms
   the exact proposed bytes, the report ID, destination, base and blob; then post
   `confirmPublication:true` with the preview's `reviewedDigest` to the proposal endpoint.
3. A changed report or changed Markdown requires fresh review. The broker can only
   propose a draft branch/PR in its fixed private scope; it cannot merge or publish
   a public release. Confidential and restricted analyses cannot enter this export path.

The older generic role-artifact publisher cannot export Analyst artifacts. This change
does not wire the pre-repository analysis store to the broker, grant access, activate a
broker, or transmit any real analysis.

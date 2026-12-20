# NextDeveloper desktop setup

Open the [desktop setup wizard](setup/index.html) from a static host that serves
the files together. The public page does not receive account details, credentials
or local machine metadata, and runs no Docker commands.

1. Select the modules you plan to develop. The default NextSetup profile is
   separate and locked, and every plan requires the NextDeveloper workspace. The wizard shows a deduplicated transitive plan for the
   selected targets. The catalog, shared by the browser and CLI, is
   [catalog.json](setup/catalog.json). This dependency plan describes the intended
   desktop workspace, not a verified deployable profile.
2. Verify local Docker and Compose. Download `nextdeveloper-setup.py` and
   `catalog.json` from the wizard, save together, then run the generated
   `python3 ./nextdeveloper-setup.py --module …` command without `--start-core`
   to read the plan. This makes no Docker changes.
3. On the same Mac, the explicitly selected `--start-core` path launches the
   [official pinned NextSetup v0.2.6 guided release](https://github.com/human-centered-computing/NextSetup/releases/tag/hc-nextsetup-v0.2.6),
   verifying its archive SHA-256 first. The private local wizard still requires
   an authorized profile and user approval. Windows and Linux use the
   [official NextSetup instructions](https://human-centered-computing.github.io/NextSetup/).
   Keep the private wizard link and credentials on that desktop.
4. Verify the existing approved module runtime. Local NextLife normally needs
   the gateway / NextDesign and NextID with an isolated database. For the
   integrated NextDeveloper flow also verify NextProject for scoped project
   selection, NextAI for approved provider access and NextShield for protected
   data. The public release installer does not establish or prove this full
   selected-module bundle. Never enable an unverified or out-of-scope module.
5. Open [NextDeveloper](http://nextlife.localhost/nextdeveloper) or its
   [Workspace](http://nextlife.localhost/nextdeveloper/alt-calisma), sign in with
   an already authorized account, select an authorized project (or create one
   if permitted), and start Analysis. A local page HTTP 200 is only a routing
   check, not authentication or integration acceptance.

## Local developer pilot

The selected-module source list links verified public GitHub repositories. For
other modules, use the GitHub repository directory and clone only a repository
you are authorized to access. Follow that module’s README to build and run it.

For an isolated development workspace, refer to the developer guide in
[NextSetup](https://github.com/human-centered-computing/NextSetup). The local
`superadmin` is a synthetic test identity with a unique password generated per
installation. It provides local test privileges only, not institution or
production access. Keep credentials on the local machine and out of GitHub.
The pilot starts the baseline, not every module in the catalog. Additional
services must be started and verified separately.

Project flow: Analysis → Design → NextCode → local RUN/TEST → independent
review of the exact revision → explicitly authorized GitHub publication.
Production settings and release remain separate. Protect the active Docker
profile and volumes; do not reinstall an existing environment to resolve
an individual dependency.

Local source checks: `node --test docs/setup/setup.test.cjs` and
`python3 scripts/test_nextdeveloper_setup.py`. Pages publishes only the five
allowlisted files, only on a manual main-branch workflow run after the repository
has separately authorized GitHub Actions as its Pages source.

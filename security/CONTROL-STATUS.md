# Security controls: initial implementation and limitations

## Observations (2026-11-26)

NextDeveloper is private. Its GitHub settings report that repository rulesets will not be enforced on this private repository unless the organization upgrades to GitHub Team. Do not change repository visibility or purchase a plan just to make the rule appear enabled. A different Git hosting backend must be tested before relying on it. Actions defaults currently grant read access to contents/packages; creating and approving PRs through Actions is disabled. All Actions are currently allowed, and full-SHA pinning is not globally required. Dependency graph and Dependabot alerts were off when inspected. This is a point-in-time observation, not a permanent guarantee.

## Portable advisory check

Run using Python 3 and Git, with no network or third-party Python dependencies:

    python3 -m unittest discover -s tests -p test_repository_guard.py
    python3 security/checks/repository_guard.py --repo . --revision "$(git rev-parse HEAD)"

For independent review, run the script from a separate, human-reviewed trusted checkout against the candidate repository and exact commit SHA. Treat missing scans, unsupported content and errors as blocking review. Do not execute untrusted candidate code in a trusted runner. The check inspects committed tree blobs, not untracked files, historical commits, external LFS contents or submodules; it flags restricted names, limited credential patterns, large blobs and special entries, not every possible secret or vulnerability. No secret value is printed. Inspect flagged files securely and rotate exposed credentials. Add a reviewed, pinned comprehensive secret scanner, history scanning, dependencies/license/SBOM checks and broader tests before publication.

The workflow is advisory: a contributor may be able to alter the workflow or guard itself on a proposed revision. It is not a trusted required status check until a separately controlled gate and branch protection are configured and validated. It runs on a GitHub-hosted runner with a read-only token, without persistent checkout credentials, and does not deploy. Do not supply privileged tokens, production secrets or self-hosted runner access to untrusted changes.

## Enforcement still required

- Restrict identities: agent workspaces must have no administrator, direct protected-branch write, approving review or deployment credentials. Assign an independently controlled reviewer identity and separately authorized human release decision, bound to the exact revision.
- Protect main: require PR, independent approval, stale approval dismissal, trusted status checks, no force push/deletion and no unauthorized bypass. Do not require an unavailable independent reviewer and lock out the sole maintainer; resolve identity and plan prerequisites before activating.
- Until enforced, agents should submit patches in isolated workspaces without reusable repository write credentials. Only a human-controlled integration process may publish reviewed patches. This is an operating requirement, not a claim that the mechanism is deployed.
- Validate isolation, restricted outbound access, secret handling and negative tests proving that unauthorized changes, stale approvals and failed checks cannot reach main or production.
- Use full SHA-pinned reviewed actions, local reproducible tests and independent recovery infrastructure. Enable dependency monitoring only with appropriate authorization and verify its coverage.

No production release is authorized by this baseline. Keep separate work on NextDeveloper's trusted execution broker and identity-aware approval gate.

# Security

Threat model before running agents. Isolate tasks in short-lived sandboxes with least privilege and bounded resources; deny production credentials, limit data exposure and outbound network; treat repository content and tools as untrusted inputs. Separate authors, reviewers and deployment credentials. Store secrets outside Git, pin validated dependencies, generate SBOM, protect main and review security rules. No self-approval, no policy bypass. Technical controls are planned and must be verified before use; see organization security policy.

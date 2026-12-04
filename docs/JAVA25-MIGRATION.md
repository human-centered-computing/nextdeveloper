# Java 25 migration evidence — nextdeveloper

Date: 2026-12-04. AI-assisted implementation; independent review pending.

The requesting human authorized local implementation and GitHub updates against NextRoadmap SOFTWARE-STANDARDS.md, and clarified that testing is on their computer with no live-server rollout. This is a manually prepared migration candidate, not a NextDeveloper workflow approval or a release.

## Change

Use Java 25 LTS for compilation and runtime, Maven 3.10.2 for the Docker build, and immutable official image digests. Existing application APIs and database migration files are unchanged. Existing CI uses the same Docker build stage; a scoped read-only PR workflow is added where absent.

Spring Boot 3.5.16 is the Java-25-compatible bridge. NextDeveloper and NextContribution move from 3.4.5; NextLog moves from 3.5.0. Spring Boot 4.2.0 is newer and remains a distinct compatibility migration involving Spring 7/Jackson 3 and test APIs. This record does not describe 3.5.16 as latest upstream or claim an indefinite support exception. Reassess support before release; see the central upgrade plan for that remaining work.

## Actual local checks

- `docker build -t nextroadmap-check/nextdeveloper:java25 .` succeeded, including `mvn verify` with tests enabled. 66 tests, no failures/errors/skips.
- The final image reported OpenJDK 25.0.5.1 LTS.
- Started on a newly created Docker `--internal` network, with no published host ports, no credentials from the workstation, no provider access and no existing data volumes.
- `/actuator/health` returned `UP`. A fresh PostgreSQL 18.7 database was created and Flyway migrations/startup succeeded.
- Temporary application containers, database container and network were removed after checks. The database used tmpfs.

## Limits and rollback

Local author-run tests are not independent acceptance, full authenticated browser integration, production provenance, a dependency CVE audit, or a data-upgrade rehearsal. PostgreSQL startup on an empty database does not establish 17→18 recovery or migration safety. No institution source lock, existing data volume, deployment target or production service was changed.

Review exact source revision, CI and integration evidence before merge/release. For a new isolated installation, revert the PR/image selection to the prior reviewed image if verification fails. Existing databases retain their own reviewed backup/restore and migration gates; never reuse a PostgreSQL data directory with another major version.

References: [platform standards](https://github.com/human-centered-computing/nextroadmap/blob/main/SOFTWARE-STANDARDS.md), [upgrade plan](https://github.com/human-centered-computing/nextroadmap/blob/main/NextLife-Framework/TECHNOLOGY-UPGRADE-PLAN.md), [Spring Java compatibility](https://docs.spring.io/spring-boot/3.5/system-requirements.html).

## Additional container alignment

The product's `ui/Dockerfile` also pins stable Nginx 1.30.8 by immutable digest, reusing the tested central NextDesign image. Local product-wrapper builds and isolated health/root/native-shell checks passed.

The credential-free test runner now uses a digest-pinned Python 3.15-slim image. Existing runner tests passed on actual Python 3.15.2, including child-environment secret isolation, rejected path traversal/secret filenames/arbitrary commands, health and successful/failing unittest execution. This does not change the API container’s distro-managed Python or authorize untrusted execution outside the documented runner boundaries.

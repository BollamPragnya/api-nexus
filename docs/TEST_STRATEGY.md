# Test strategy

The [Nexora journey](qa/TEST_PLAN.md) exercises the packaged server across a restart. Run it separately from the standard Playwright suite. See the [case index](qa/TEST_SCENARIOS.md).

Run the [README build](../README.md) from a clean state. Surefire runs JUnit 5 unit tests. Failsafe starts the packaged CLI in separate JVMs through PackagedCliIT. The reactor verify goal checks both suites. Keep fixtures deterministic and free of credentials.

- Engine tests cover equivalent YAML/JSON, stable ordering, field additions/removals, review decisions, input limits, malformed data, duplicate keys and blocked references.
- CLI tests exercise argument validation, I/O failures, text and JSON reports, exit codes and a bounded wait for child processes.
- Each module writes target/surefire-reports and target/site/jacoco/index.html. The CLI also writes target/failsafe-reports. JaCoCo measures instrumented JVMs only. Child CLI processes have separate process assertions.
- Backend CI runs clean verify. Contract CI packages the CLI, compares the PR contract to its Git base and checks the fixed examples. A nonzero PR comparison blocks the job. The known breaking demo must return 2. Hosted validation remains pending.

Mockito verifies rejection before DNS and WireMock verifies cross-origin redirect refusal. Playwright covers account activation and login, invitations, execution, comparison, collection and suite runs, monitoring, reports and release checks. Its three scenarios include multiple operations. No traces are retained by default because they could contain credentials. Job tests exercise competing workers and a previously persisted lease. A real crash and restart is still a coverage gap.

## Phase 1 matrix

RuleMatrixTest checks each matrix row and repeats the baseline against itself to detect false positives. Additional tests cover local references, recursion, bounded expansion, map ordering, security inheritance and header overrides. PackagedCliIT checks JSON fields and real process exit codes for every severity and malformed input. The compatibility workflow exercises the warning and informational examples in both directions.

## Phase 2 identity

Run the full wrapper verify goal with Docker, or use the Windows PostgreSQL script documented in README. The same IdentityIT cases run through Spring's real security filters and services. Testcontainers starts PostgreSQL when the dedicated test environment is absent. The script instead creates a temporary PostgreSQL cluster with random credentials. The Flyway migration is applied on every clean test database. No in-memory database substitutes are used.

Check CSRF, local activation, login and refresh, replay detection, password changes, JWT revocation, ownership, administrative access, audit filter and deactivation. Check OpenAPI generation alongside an engine comparison on the server classpath. The loopback HTTP scenario exercises a browser-style cookie jar against embedded Tomcat on a random port. Disable request dumps for authentication tests.

## Phase 3 boundaries

IdentityIT checks tenant isolation, expiry, cancellation, email binding, one-time acceptance, promotion and removal. The [Playwright suite](../automation-tests/README.md) uses separate cookie jars, a real backend, PostgreSQL and Vite production preview. Run the frontend checks listed in README. The frontend workflow checks lockfiles, lint, build and browser test types.

## Release checks

Run the isolated PostgreSQL verification script and repeat with -BrowserOnly. The release automation seeds a synthetic baseline and verifies client exits, output and token secrecy for all six [release cases](RELEASE_CHECKS.md). Hosted execution needs separate verification.

## Sandbox, Explorer and collections

Run mvn -B -ntp -f api-sandbox/pom.xml clean verify, then java infra/scripts/VerifySandbox.java. The HTTP cases use real sockets. DestinationTest rejects forbidden address classes and mixed answers. TransportTest exercises timeout, oversized responses and redirects on a disposable listener. IdentityIT checks redaction, encrypted credential storage and permissions. Browser tests start the sandbox and run the same seeded product through Explorer and a saved collection.

## Local hardening run

The Windows entry point is `powershell.exe -NoProfile -File infra/scripts/verify-local.ps1`. The optional -CaptureDemo switch captures four synthetic pages in automation-tests/test-results/demo before any credential is issued. Verify that capture contents exclude private data before sharing. The script uses npm ci and clean Maven builds. Run in a disposable source checkout.

The final clean verification measured line coverage of 33/36 for nexus-cli, 339/364 for nexus-engine and 1135/1248 for nexus-server. These are JaCoCo line counts for instrumented JVMs. They do not cover the sandbox, browser code or all error branches. No minimum was specified. WireMock validates redirect behavior on a real local socket. The Windows database fallback runs the same integration test class against standalone PostgreSQL 18. Docker-backed Testcontainers remains a separate execution path.

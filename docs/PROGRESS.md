# API Nexus progress

## 2026-12-28 — Sidebar account layout

Pinned identity, scoped badges and session actions below scrollable navigation. Long names and emails use ellipsis and title text. Authentication is unchanged. Frontend `npm run lint` and `npm run build` passed with existing bundle warnings. The first preview started before the build completed and missed the role badges. After build, `infra/scripts/verify-postgres.ps1 -BrowserOnly` passed 4/4 including the six-tab test and 1280 × 580 footer check. Mobile layout was not independently verified. Suggested commit: `fix(ui): keep scoped account details visible while navigating`.

## 2026-12-26 — Nexora QA regression

Added a serial Playwright journey, workspace page object, synthetic account fixtures, JVM restart test, expired access and public credential regression checks. Reserved test sandbox port 8197. Fixed credential alias validation, role guidance and the missing site icon. See [module results and evidence](qa/TEST_EXECUTION_REPORT.md).

From a fresh source snapshot ran `powershell.exe -NoProfile -File infra/scripts/verify-local.ps1` with 8 sandbox, 72 engine, 10 CLI, 38 server unit, 18 integration and 3 standard Playwright passes. Verified packaged seed, ten migrations, frontend install, lint, build and automation types. With NEXUS_QA=nexora and NEXUS_QA_CAPTURE=yes ran `powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly` with 20 passes including restart. Final total 169 passed, zero failures or skips. Earlier case 20 and three focused privacy failures resolved. Started local services with verified JARs. HTTP 200 from frontend, backend health and sandbox product.

Hold external release pending [scope and coverage decisions](qa/RELEASE_READINESS_REPORT.md). Docker unavailable. No hosted verification. Existing public documents need separate review. Suggested commit — test: exercise Nexora workflows and guard exportable credential names

## 2026-12-25 — Phase 13

The application sources, automation, fixtures, Compose manifest and verification scripts matched the tested copy after normalizing line endings. Rebuilt the working tree server with mvn -B -ntp -f backend/pom.xml -pl nexus-server -am -DskipTests package. The package step passed. Test results below come from the clean verification run.

The final screenshot framing change was followed by automation-tests npm.cmd exec -- tsc --noEmit and an isolated -BrowserOnly rerun. All three scenarios passed. The [demo](demo.gif) contains four decoded 1280 × 720 frames from the synthetic browser workflow.

Completed the local hardening pass. See [access matrix and limits](RELEASE_AUDIT.md). Added Mockito and WireMock boundary cases, anonymous and wrong-parent checks, admin-only secret template authoring, literal secret-bearing authorities, MIT license, ER and architecture diagrams, quick start and four-service Compose configuration. No tag, push or deployment.
- Created a disposable local repository from the source file list and cloned it without sharing Git objects. The user's original Git history was left untouched. Ran powershell.exe -NoProfile -File infra/scripts/verify-local.ps1 -CaptureDemo there. Exit 0. Eight sandbox tests, default-port packaged sandbox probe, 132 reactor tests (72 engine, 10 CLI, 33 server unit, 17 server integration), clean npm installs, frontend lint and build, automation type checks and three Playwright scenarios passed. No skipped Maven tests. See TEST_STRATEGY.md for JaCoCo counts. Large bundled Monaco and upstream Zod annotation warnings remain.
- docker-compose -f docker-compose.yml config --quiet passed with checksum-verified Compose 5.8.1 and temporary random configuration. All four workflows parsed with SnakeYAML and their twelve run blocks passed Git Bash -n. The backend workflow includes a disposable container smoke test.
- No Docker daemon was found on Windows or in Ubuntu WSL. Docker builds, live Compose startup and Testcontainers could not be verified. PostgreSQL 18 disposable clusters were used instead. Hosted Actions and branch enforcement remain unverified. No production readiness claim. Suggested commit — chore: harden tenant boundaries and verify the local platform from a clean checkout.

## 2026-12-25 — Phase 12

Added stored UTC workspace reports, Recharts trends, health, findings, activity, JSON and CSV. See ADR 012. Known samples yielded 20 ms p50, 29 ms p95, 75 percent pass rate and 50 percent availability.
- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -Incremental passed 129 tests. The -BrowserOnly run passed three scenarios including CSV download. Frontend npm.cmd run lint and npm.cmd run build and automation-tests npm.cmd exec -- tsc --noEmit passed.
- No data beyond stored runs is inferred. Suggested commit — feat: report workspace metrics and export safe CSV.

## 2026-12-25 — Phase 11

V009–V010 add persistent jobs, leases, Recharts health history and in-app alerts. See ADR 011. The default failure threshold is three. A crash recovers after lease expiration and does not guarantee exactly-once external effects.
- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -Incremental passed 128 tests. After V010, -ServerOnly -Incremental passed and -BrowserOnly passed three scenarios including a live schedule. Frontend npm.cmd run lint and npm.cmd run build and automation-tests npm.cmd exec -- tsc --noEmit passed.
- Suggested commit — feat: schedule monitored operations with durable claims and alerts.

## 2026-12-25 — Phase 10

Added V008, seven assertion types, data-driven collection suites, safe retries and Test Executions comparisons. See ADR 010. Fixed a nested type validation annotation compile error.
- ChecksTest passed all seven pairs. powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -ServerOnly -Incremental passed 117 tests and -BrowserOnly passed 3, including Product smoke. Frontend npm.cmd run lint and npm.cmd run build and automation-tests npm.cmd exec -- tsc --noEmit passed.
- The schema and path subsets are documented. Textual actuals show match outcomes for privacy. Suggested commit — feat: evaluate declarative suites with persisted run comparisons.

## 2026-12-25 — Phase 9

Added V007, ordered folder-based collection editor, scoped variables, environments, JSON exchange, encrypted workspace vault, sequential runs and history. See ADR 009. Public document fields must contain no credentials. Secret execution is admin-only.
- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 passed 119 tests. After adding PUT preflight support the -ServerOnly -Incremental rerun passed 109 tests. Frontend npm.cmd run lint and npm.cmd run build and automation-tests npm.cmd exec -- tsc --noEmit passed.
- The first -BrowserOnly run caught a hidden dependency graph node. Supplied initial graph dimensions, rebuilt and verified all 3 browser scenarios including the live collection. Suggested commit — feat: store collection templates and run scoped requests with vault references.

## 2026-12-25 — Phase 8

Implemented V006, pinned outbound transport and workspace API Explorer. See ADR 008 for limits and egress requirements. DestinationTest passed before building the HTTP client. TransportTest passed with real local redirects, timeout and response-size checks.
- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 passed 117 tests. The same command with -BrowserOnly passed 3 scenarios including a real seeded product through Explorer. Frontend npm.cmd run lint and npm.cmd run build and automation-tests npm.cmd exec -- tsc --noEmit passed.
- Limits are per process. External HTTPS and hosted CI were not exercised. Suggested commit — feat: protect outbound requests and expose scoped API Explorer.

## 2026-12-25 — Phase 7 packaged startup verification

Closed the earlier port verification gap. `java infra/scripts/VerifySandbox.java` exited 0. It started the packaged JAR with default settings, read the seeded product at 127.0.0.1:8081, checked HTTP 200 and the price of 850 cents and closed its child process. Suggested commit — test: verify packaged sandbox on its default port.

## 2026-12-25 — Phase 7

Added the standalone nexus-sandbox service, CRUD, fictional data, demo login and profile, reset and bounded failure simulations. Added live detail contracts and offline candidate variants. See [ADR 007](decisions/007-sandbox.md). Replaced default validation diagnostics with field-only errors after observing rejected input in logs.

- mvn -B -ntp -f api-sandbox/pom.xml clean verify passed 2 store tests and 6 HTTP cases on random loopback ports and packaged the executable JAR. Automatic execution policy blocked the separate PowerShell launch and cleanup check on port 8081 without giving a more specific reason. Default-port startup remains unverified.
- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 passed 96 tests with zero failures, errors or skips. Four engine fixture cases cover original, compatible, breaking and deprecated variants. The backend CI workflow now includes sandbox verification. Hosted execution is unverified.
- Scope limits include one active demo session, volatile data and detail-only live baseline schemas. No frontend changes. Phase 8 awaits request execution requirements and approval. Suggested commit — feat: add independent API sandbox and contract regression tests.

## 2026-12-25 — Phase 6

Implemented V005, release policy, evidence, audited admin promotion, scoped CI tokens, Governance UI, Node client and runner-local workflow. See ADR 006 and [release checks](RELEASE_CHECKS.md).

- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 passed 92 Maven tests using disposable PostgreSQL. Docker was unavailable.
- In frontend, npm.cmd run lint and npm.cmd run build passed. In automation-tests, npm.cmd exec -- tsc --noEmit passed.
- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed 3 scenarios in 39.8 seconds. The client returned 0 for compatible, 2 for breaking and review, and 1 for malformed input, unavailable service and revoked credentials.
- Local SnakeYAML parsing and unique job names passed for four workflows. Git Bash -n passed all ten run blocks via stdin. Hosted Actions, branch rules and the Docker runner remain unverified.
- Pause before Phase 7 for detailed Section 23 requirements. Suggested commit — feat: enforce release policy and verify scoped CI checks.

## 2026-12-25 — Phase 5

Added V004__impact.sql, workspace consumers and dependency coordinates, saved comparison snapshots, React Flow and a locally bundled Monaco diff. See ADR 005. Fixed missing controller path arguments, explicit Monaco import extensions and a Playwright label collision before advancing.

- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 passed 89 tests. The integration test removed email and distinguished exact, possible and unrelated consumers while preserving earlier unknown coverage. Two additional tests passed with mvn -B -ntp -f backend/pom.xml -pl nexus-server -am test -Dtest=ImpactTest -Dsurefire.failIfNoSpecifiedTests=false.
- frontend npm.cmd run lint and npm.cmd run build passed. automation-tests npm.cmd exec -- tsc --noEmit passed. The isolated -BrowserOnly run passed both scenarios including graph, diff and severity filter.
- Limitations include manually supplied mappings, latest 50 history entries in the UI and a large on-demand Monaco bundle. Next is governance. Suggested commit — feat: persist contract impact and visualize consumer dependencies.

## 2026-12-25 — Phase 4

Added V003__registry.sql, engine preview, scoped API registry and version endpoints, React UI, access controls and activity records. Confirmed developer authoring and admin-only baseline promotion. Base URLs are metadata only. Checksums cover the original UTF-8 contract. No database on the existing service was touched.

- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 passed 88 tests including JSON and YAML previews, malformed input, role and scope denial, duplicate registration, immutable rows and unchanged baseline on upload.
- frontend npm.cmd run lint and npm.cmd run build passed. automation-tests npm.cmd exec -- tsc --noEmit passed. The same PowerShell command with -BrowserOnly passed both Chrome scenarios including registry creation, preview, promotion and a second import.
- Next is consumer impact. Suggested commit — feat: register APIs and preserve immutable scoped OpenAPI versions.

## 2026-12-25 — Phase 3

Verified organizations, membership, 48-hour email-bound invitations and activity history under ADR 004. Added V002__workspaces.sql, workspace controller and service, platform account list, React UI, Playwright tests, CI definitions, docs and verification script. The initial UI test exposed an overescaped name pattern. Corrected it and verified the production bundle.

- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 exited 0 with 87 tests, including wrong account, expiry, cancellation, role changes and cross-workspace read/write denial.
- frontend npm.cmd ci, npm.cmd run lint and npm.cmd run build passed. Rollup stripped misplaced Zod annotations.
- automation-tests npm.cmd ci and npm.cmd exec -- tsc --noEmit passed. powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed both Chrome scenarios. Standalone temporary clusters shut down cleanly.

Manual link sharing, retained activity and organization-level transaction locks are intentional. Hosted CI and Docker are unverified. Next is the registry. Suggested commit — feat: enforce workspace isolation and add organization administration.

## 2026-12-24 — Phase 2

User approved Viewer registration, environment-based Super Admin bootstrap, local activation, admin-only deactivation, ten-minute bearer JWTs and seven-day rotating HttpOnly cookies with CSRF checks. Prepared permission, API and database contracts before the server implementation.

- Added nexus-server to the backend reactor with Spring Boot 3.5.16, Spring Security, PostgreSQL, Flyway 11.20.3, JPA, JDBC, validation, Actuator and Springdoc. V001__identity.sql creates accounts, login sessions, refresh-token history and audit events. No migrations were run on the existing Windows service.
- Added the identity endpoints, session checks, throttling, replay revocation, administrative permissions, audit events, correlation IDs, local activation page, configuration profiles, environment template, Dockerfile, Compose and CI validation. Updated README, AGENTS, specification, architecture, plans and tests. See [ADR 003](decisions/003-identity.md), [API](API_DESIGN.md), [database](DATABASE_DESIGN.md) and [permissions](SECURITY_DESIGN.md).
- Ran `mvn -B -ntp -f backend/pom.xml -pl nexus-server -am compile` successfully. Initial `powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -ServerOnly` attempts failed first on Failsafe class discovery, then on Hibernate validation of PostgreSQL CHAR. Pointed Failsafe to compiled classes and corrected the JDBC type mapping without editing the applied migration. The scoped rerun exited 0.
- Removed duplicate Swagger packages in the server, aligned Jackson, added explicit list DTOs, a shared-engine classpath test and a real HTTP test. Final `powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1` exited 0. The wrapper ran clean verify across all three modules. All 85 tests passed with zero failures, errors or skips. Engine 68, CLI 10, server 7. JaCoCo generated three HTML reports.
- On temporary PostgreSQL 18.0 Flyway applied v001. Embedded Tomcat served loopback HTTP on a random port. Verified actual login with CSRF cookie, ten-minute JWT lifetime, session listing, owner revocation and subsequent 401. MockMvc checks covered activation, password change, refresh rotation and replay, logout, deactivation, ownership, forbidden access, audit filters, health and OpenAPI generation. The script stopped and removed its own cluster.
- Verified `docker-compose -f docker-compose.yml config --quiet` with a temporary checksum-verified standalone Compose 5.8.1 executable and synthetic environment values. Exit 0. The temporary executable was removed. No Docker daemon was detected on Windows or in WSL. Container image build, Compose startup, actual Testcontainers execution and hosted GitHub Actions remain unverified. No remote push or deployment.

Limits include local-only activation, in-process login throttling, pending audit retention and no frontend token-storage implementation yet. Before Phase 3, confirm organization and workspace grants and invitation flow. Verify the Testcontainers path when a Docker runtime is available.

Suggested commit message — feat: add PostgreSQL identity, rotating sessions and authorization to API Nexus

## 2026-12-24 — Phase 1

Approved defaults and matrix-first implementation. Created [the rule matrix](COMPATIBILITY_RULES.md) before changing engine rules. Local checks passed. No push, tag, deployment, database migration or server work.

- Updated the Maven reactor, engine parser, Contract normalization, Rules evaluator, ComparisonReport and CLI rendering. Swagger Parser 2.1.49 validates bounded Jackson trees. Added guarded local references, five severities, deterministic IDs and rule set 1.0.
- Added RuleMatrixTest and extended engine and packaged CLI tests. Added v1-deprecated.yaml and v1-review.yaml. Updated compatibility-check.yml, README, AGENTS, specification, architecture, plan, testing strategy and ADR 002.
- Ran `mvn -B -ntp -f backend/pom.xml -pl nexus-engine compile` and `mvn -B -ntp -f backend/pom.xml -pl nexus-engine test` during parser and matrix development. Both exited 0. Aligned Jackson through its BOM and merged license resources after initial shade warnings.
- Final `mvn -B -ntp -f backend/pom.xml clean verify` and `.\\mvnw.cmd -B -ntp clean verify` from backend for the wrapper both exited 0. CompatibilityEngineTest 18, RuleMatrixTest 50, MainTest 3 and PackagedCliIT 7. Total 78 passed, zero failures, errors or skips.
- Ran the compatibility workflow Bash block against a temporary Git tree as in Phase 0. Compatible and deprecated edits exited 0. Review and breaking edits exited 2. Reverse deprecation emitted INFORMATIONAL and exited 0. Packaged tests verified malformed JSON and YAML exit 1. Hosted GitHub Actions remain unverified.
- Limits include exact path-template matching, review for advanced constraints and recursive schemas, contract-level findings for some unsupported features and treating Swagger diagnostics as processing errors. The matrix reconstructs missing section 16 using approved defaults.

Next decision is Phase 2 approval and identity requirements, including role permissions, initial admin setup, token storage, activation and container availability.

Suggested commit message — feat: validate OpenAPI contracts and classify directional changes

## 2026-12-24 — Phase 0

Approved fresh initialization and consolidated requirements draft. Local acceptance passed. Hosted workflow and real PR acceptance remain pending authorization.

### Changes

- Initialized main in the existing empty directory. No prior POM, starter tests or archive available for migration. No commits, remote, tags or deployment.
- Added root instructions, README, Git exclusions and line-ending rules. Preserved both guides under docs and checked SHA-256 against the originals. Added specification draft, architecture, plan, test strategy and ADR 001.
- Built backend/pom.xml, Maven Wrapper 3.9.16, nexus-engine and nexus-cli with Java 21.0.11. Added mock-specifications and two workflows under .github/workflows.
- No database migrations, server endpoints, frontend or live sandbox in this phase.

### Verification log

| Command or check | Result |
|---|---|
| mvn -B -q wrapper:wrapper -Dmaven=3.9.16 | Initial attempt failed without a POM. Generated wrapper after adding backend/pom.xml. |
| mvn -B -ntp -f backend/pom.xml wrapper:wrapper -Dmaven=3.9.16 verify | Exit 0 for initial reactor setup |
| mvn -B -ntp -f backend/pom.xml -pl nexus-engine compile | Exit 0 |
| mvn -B -ntp -f backend/pom.xml -pl nexus-engine verify | Exit 0, initial 16 engine tests |
| mvn -B -ntp -f backend/pom.xml clean verify | First run passed 23 tests. Final rerun after hardening and fixture isolation passed 25, exit 0. |
| .\\mvnw.cmd -B -ntp clean verify from backend | Exit 0, 25 tests after hardening, before fixture isolation |
| Final Surefire and Failsafe totals | 18 engine units, 3 CLI units, 4 JAR process cases. Zero failures, errors or skips. Both JaCoCo HTML reports generated. |
| Local YAML parsing of backend-ci.yml and compatibility-check.yml | Both parsed with jobs keys. No hosted runner execution. |

Manual CLI command from root in PowerShell

```powershell
foreach ($f in 'users/v1-compatible.yaml','users/v2-breaking.yaml','invalid/malformed.json') {
  java -jar backend/nexus-cli/target/nexus-cli.jar compare --baseline mock-specifications/users/v1.yaml --candidate "mock-specifications/$f" --json
  Write-Output $LASTEXITCODE
}
```

Observed PASS for nickname addition (0), FAIL for email removal (2), malformed JSON error (1).

Extracted the compatibility workflow Bash block into check.sh in a temporary Git repository with the JAR and fixtures. Used git add mock-specifications and git write-tree for BASE_SHA, RUNNER_TEMP=. and bash check.sh. An initial breaking edit exited 1 in a demo assertion before the PR comparison. Moved the base comparison first and isolated fixed fixture inputs. Reran unchanged (0), compatible (0) and removed email (2). These checks exercised the shell block locally with a Git tree, without a GitHub event or hosted checkout.

### Limitations and next action

Phase 0 only handles inline flat response properties. No full OpenAPI validation or local reference resolution yet. Quote YAML status keys. See README for limits. Phase 1 needs approval and clarification of sections 14 and 16 in the reconstructed specification. Verify Docker availability before Phase 2. Remote CI needs separate approval and a branch containing the tracked baseline.

Suggested commit message — feat: initialize API Nexus engine, CLI and local compatibility checks

## 2026-12-28 ? Independent account selection in Chrome

Implemented ADR 003 per-session refresh cookies, browser account discovery and logout, tab selection, role display, fresh caches on switch and shared-session revocation notifications. No schema migration. A selector without the corresponding valid cookie fails. The old shared cookie requires fresh sign-in. Use a trusted browser profile. The picker supports ten sessions. The six-role matrix is in SECURITY_DESIGN.md.

Windows checks in isolated source copies with disposable PostgreSQL, no development data or private services used for tests:

- powershell.exe -NoProfile -File infra/scripts/verify-local.ps1 passed sandbox (8), packaged sandbox and initial backend (140), then stopped at lint. Fixed preserved-error lint and Web Locks typing. Continued individual stages with npm.cmd ci --no-audit --no-fund, npm.cmd run lint and npm.cmd run build in frontend and npm.cmd ci --no-audit --no-fund and npm.cmd exec -- tsc --noEmit in automation-tests. All passed. Vite reports large bundles and removes unsupported annotations.
- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -ServerOnly -Incremental passed added expiry and mismatched-cookie tests. Initial Chrome failures exposed an ambiguous role locator, shared fixture CSRF state and JWT reads clearing the XSRF cookie. Scoped the assertion, isolated setup calls, preserved the CSRF cookie on bearer validation and added a regression assertion.
- powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -Incremental passed all 141 backend tests including 19 IdentityIT. powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed 4/4 standard Chrome journeys including six pages in one context, concurrent reloads, permission denials, revocation and logout. Expiry checked in Java. Local results do not establish hosted CI status.

- With NEXUS_QA=nexora, powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed 20/20 serial scenarios on a fresh cluster after the standard suite. No captures enabled.

Suggested commit: feat: isolate API Nexus account selection across browser tabs

## 2026-12-28 Automatic local registration

Dev/test registration creates an active Viewer and redirects to sign-in. Removed public activation routes. Existing inactive accounts stay inactive. Production self-registration stays disabled.

The workspace run could not clean the server JAR on Windows. In a fresh source copy, powershell.exe -NoProfile -File infra/scripts/verify-local.ps1 passed including 19 identity tests, frontend lint and build, automation types and four browser tests. Then with NEXUS_QA=nexora, powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed all 20 serial cases. Disposable databases, no captures. Local verification only.

Suggested commit — Activate local accounts at registration and redirect to sign-in.

## 2026-12-28 Sign-in form

Removed Switch account from sign-in and retained it in the authenticated shell. No session protocol changes. In the isolated verification copy, frontend npm.cmd run lint and npm.cmd run build passed with bundle size and dependency annotation warnings. Automation npm.cmd exec -- tsc --noEmit passed. Ran powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly twice, standard first (4 passed) then NEXUS_QA=nexora (20 passed). Reused verified backend packages with disposable databases. Local checks only.

Suggested commit — Remove account switching from the sign-in form.

## 2026-12-28 In-app organization and workspace invitations

V011 binds invitations to registered recipients and retires link tokens. The signed-in inbox supports accept and decline, dismissal, multiple invitations and 30-second polling. Administrators can revoke open invitations and resend after expiration or decline. ADR 004 covers grant checks.

Initial standalone browser runs lacked packaged sandbox and frontend assets. In a fresh source copy with disposable databases, powershell.exe -NoProfile -File infra/scripts/verify-local.ps1 passed sandbox packaging, backend verification, frontend lint and production build, automation types and all four standard browser tests including decline, reinvite, acceptance and session isolation. Then with NEXUS_QA=nexora, powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed all 20 serial cases. No hosted checks or existing database upgrades performed. Migration of historical invitations was not exercised with populated legacy data.

Suggested commit — Replace invitation links with an account-bound inbox.

Phase 1 - Trusted local API management. In isolated source copy powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -Incremental passed including 20 IdentityIT cases. Frontend npm.cmd run lint and npm.cmd run build, automation npm.cmd exec -- tsc --noEmit and powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed (4 tests). Local development only. Suggested commit: Manage local API origins in Accounts.

Phase 2 - Visual request editor. Frontend npm.cmd run lint and npm.cmd run build, automation npm.cmd exec -- tsc --noEmit and powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed (4 tests) in the isolated copy. Expanded visual creation scenario queued for the integrated run. Suggested commit: Add form-based collection editing.

Phase 3 - Environment selection and draft execution. Isolated powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -Incremental passed including 20 IdentityIT cases. Frontend npm.cmd run lint and npm.cmd run build, automation npm.cmd exec -- tsc --noEmit and powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed (4 tests including visual creation and draft Send). Secret-bearing previews hide body and headers. Suggested commit: Execute a single draft without persisting it.

## 2026-12-28 Collections phase 4

Added per-request outcomes, aggregate request time and error guidance to previews, collection runs and history. HTTP 2xx counts as success. Blocked-target guidance directs Super Admins to Accounts.

In the isolated source copy, powershell.exe -NoProfile -File infra/scripts/verify-local.ps1 passed sandbox, packaged sandbox, backend, npm installs, lint, production build and automation types. The initial standard suite timed out locating the environment select by label. Switched that test to the accessible combobox role. Repeated npm.cmd exec -- tsc --noEmit in automation-tests and powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly (4 passed), followed separately by the same command with NEXUS_QA=nexora (20 passed). Disposable databases and synthetic services only. No requests to the user's private API, no live development database changes, no hosted CI verification. V012 takes effect on backend startup. Existing server configuration remains read-only in Accounts.

Suggested commit - Explain blocked destinations and summarize collection runs.

## 2026-12-29 Git Bash backend launcher

Git Bash bash -n backend.sh and ./backend.sh in an isolated source copy passed. Verified missing-file rejection, CRLF, quoted literal values and the trusted-origin mapping. sh ./mvnw -B -ntp -pl nexus-server -am -DskipTests package built the real JAR. A mock Java launcher checked the final arguments and synthetic environment without starting a server or using a development database. No application code changed. Suggested commit - Add one-command Git Bash backend startup.

## 2026-12-29 Dashboard startup recovery

Retry a failed initial CSRF GET on network or server errors every three seconds up to 40 times. No extra POST retries. Git Bash bash -n backend/backend.sh and cd backend followed by ./backend.sh with a stub root launcher passed. Local health and proxied CSRF returned 200. Original browser failure was not directly observed.
In an isolated source copy npm.cmd run lint, npm.cmd run build, npm.cmd exec -- tsc --noEmit and powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly passed (4 standard including simulated 502 recovery). Separate NEXUS_QA=nexora run reported 20 passed but outer shell returned 1. Repeated the serial command with explicit exit reporting and confirmed 20 passed, PostgreSQL stopped, exit 0. Local only.
Suggested commit - Recover dashboard startup and support Git Bash from backend directory.

# Working on API Nexus

For Nexora regression work follow docs/qa/TEST_PLAN.md. Run the serial journey separately after the standard suite. Reserve 5196, 8196 and 8197 for tests. Keep raw logs, browser storage and credentials out of evidence.

Read docs/SPECIFICATION.md, docs/IMPLEMENTATION_GUIDE.md, docs/PROJECT_STRUCTURE_GUIDE.md and docs/PROGRESS.md first. The specification is a reconstruction. Confirm unresolved requirements before implementing affected features. Follow the implementation guide for sequence and the structure guide for module boundaries.

- Inspect Git state and preserve user changes. Work on one approved phase at a time. Present the plan and wait for approval before new phases.
- Keep Java 21 engine logic independent of Spring, persistence, CLI and network access. Use the same engine in CLI and server. Organize the server by feature.
- Add only functioning modules. Use synthetic contracts and the independent sandbox. No private APIs, personal data, paid dependencies, committed secrets or generated outputs.
- Validate input and handle errors. Enforce permissions and workspace scope server-side. Use new Flyway migrations only. Test relevant failure and security paths.
- Run the README verification commands after each milestone. Fix failures before proceeding. Record exact checks, results, limitations and suggested commit in docs/PROGRESS.md. Keep README, decisions and these instructions current.
- Do not push, publish, tag or deploy without explicit authorization. Local checks cannot establish hosted CI status.
- Keep docs/COMPATIBILITY_RULES.md and the matrix tests aligned. Preserve deterministic findings and exit codes. Never enable external Swagger resolution.
- Run full verification with Docker Testcontainers or infra/scripts/verify-postgres.ps1 on Windows. Never point tests at an existing development database. Keep automatic self-registration limited to dev/test.
- Follow docs/decisions/004-tenancy.md. Check the parent organization for every workspace. Keep JWTs in memory and clear inactive queries on scope changes. Run frontend lint, build and isolated Playwright tests after relevant edits.

- Phase 4 and later must reuse the offline engine for imports. Keep version rows immutable. Never promote by upload. Use RegistryService and WorkspaceService for parent scope and role checks.

- Follow ADRs 005 and 006. Recheck policy during promotion. Never log integration secrets. Keep the six release client cases in the isolated browser suite.
- Follow ADR 007 for the independent loopback sandbox. Keep synthetic fixtures aligned with HTTP tests and run mvn -B -ntp -f api-sandbox/pom.xml clean verify. Keep platform credentials and storage separate. Route all user-configured outbound traffic through ADR 008 controls. Phases 8–13 have local approval with defaults in docs/SPECIFICATION.md.

- Keep the collection vault key separate from JWT keys. Never include vault contents in templates, exports, histories or logs. Follow ADR 009. The optional -Incremental flag retains Maven build outputs while still creating a disposable database.

- Keep suites declarative. Follow ADR 010 and verify positive and negative checks for each assertion. Do not enable remote schema resolution, script execution or retries on unsafe methods.

- Preserve the PostgreSQL claim and owner checks in ADR 011. Do not hold a workspace transaction during a network call. Verify competing claims and alert thresholds.

- Keep ADR 012 metrics aligned with stored-data integration tests. Keep CSV formula defenses and workspace authorization on every report format.

- Run infra/scripts/verify-local.ps1 in a clean local checkout for release verification on Windows. Keep docs/RELEASE_AUDIT.md and the ER diagram aligned with endpoint and schema changes. Use only synthetic data for demo captures. Preserve the MIT license and require explicit permission for release actions.

- Preserve ADR 003 browser session isolation. Keep only a non-secret selector in sessionStorage. Exercise all six roles in one browser context, including concurrent rotations, before changing the session protocol.

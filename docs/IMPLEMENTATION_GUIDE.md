# API Nexus: Complete Implementation Guide

This one file replaces the earlier phase prompts and addendum.

## How to use it

1. Unzip `api-nexus.zip` (the starting code).
2. Save your full specification in it as `docs/SPECIFICATION.md`.
3. Save this file as `docs/IMPLEMENTATION_GUIDE.md`.
4. For each phase, start a new session with your coding assistant, paste the **Session starter**, then the phase prompt.
5. Check the result yourself, paste the **Review prompt**, then commit and tag.

Do the phases in order. Sections are numbered as in your specification.

## Where you are now

Already written: an OpenAPI comparison engine with a command line, 14 passing unit tests, sample specs and a GitHub Actions workflow. The Maven build and the workflow have **not** been run yet. Start with Phase 0.

## Session starter (paste every time)

```text
You are helping me build API Nexus. Read docs/SPECIFICATION.md and docs/IMPLEMENTATION_GUIDE.md, then inspect the existing code.

Rules:
- Do only the phase I give you. Where the guide and the specification differ on order, follow the guide.
- First show a short plan (files, database changes, APIs, tests) and wait for my approval.
- Work in small steps. After each step give me the commands to run and a commit message.
- Never say something works unless you ran it. Say what you could not run.
- No placeholder buttons, fake data shown as real, or empty modules for later phases.
- Free tools only, synthetic data only, everything runs locally. No secrets in Git.
- Every feature needs backend permission checks, input validation, error handling and tests.
- Every screen needs loading, empty, success, validation and error states.
- Change the database only through new Flyway migrations.
- Explain key design decisions so I can defend them in an interview.
```

## Review prompt (paste after every phase)

```text
Review this phase against its "Done when" list and the specification sections it covers. Look for bugs, security holes, missing permission checks, missing tests and unused code. Run all tests. Fix serious problems, update the README and docs, and list honestly what is still incomplete.
```

---

## Phase 0: Verify the starting code
**Covers:** setup, part of section 5.

```text
Phase 0. Run mvn -f engine/pom.xml verify and fix any failure. Push to GitHub and confirm the workflow passes. Walk me through the code. Then restructure into the monorepo from section 5: move the engine to a module under backend/, keep the CLI working, and update the workflow paths. Create other folders only when a phase needs them.
```
**Done when:** the build and workflow pass, and a pull request removing a response field fails.

## Phase 1: Complete the compatibility engine
**Covers:** 14 (parsing), 16.

```text
Phase 1. Finish the engine.
- Replace the SnakeYAML reader with Swagger Parser. Keep file size and nesting limits and keep external references disabled. Reject invalid OpenAPI 3.0 with clear errors.
- Cover every item in section 16: added endpoints, removed operations, changed methods, removed parameters, optional to required, parameter types, response properties removed and added, property types, required changes, media types, status codes, authentication, deprecation.
- Use severities BREAKING, COMPATIBLE, WARNING, REVIEW_REQUIRED, INFORMATIONAL.
- Each finding has all fields in section 16. Give findings structured method, path and field values for later matching.
- Treat requests and responses directionally. Unsupported constructs are REVIEW_REQUIRED.
- Test every rule, including cases that must not be flagged, and confirm output is identical across runs.
```
**Done when:** every section 16 item has a rule and a test. COMPATIBLE and INFORMATIONAL findings do not fail the CLI or CI.

## Phase 2: Backend foundation and authentication
**Covers:** 3, 4, 6, 25 (identity), 26.

```text
Phase 2. Create the Spring Boot modular monolith, packaged by feature, with PostgreSQL, Flyway and Docker Compose.
- Registration, login, logout, short-lived JWT access tokens, rotating and revocable refresh tokens, password hashing and change, profile, sessions, account activation and deactivation (automatic local activation, no paid email).
- Roles: Super Admin, Organization Admin, Workspace Admin, Developer, QA Engineer, Viewer. Write a permission table first.
- API standards from section 26: /api/v1, DTOs, validation, one error format, pagination, sorting, filtering, correlation IDs, OpenAPI documentation.
- Rate limiting on login, CORS, CSRF protection suited to how tokens are stored, redacted logs, audit log service.
- Separate dev, test and prod configuration, .env.example, Actuator health.
```
**Done when:** Testcontainers tests prove login, token rotation, revocation and forbidden access.

## Phase 3: Organizations, workspaces and frontend shell
**Covers:** 7, 27 (shell and administration).

```text
Phase 3.
- Organizations, settings, invitations, role assignment, workspaces, switching, membership, activity history.
- Enforce workspace isolation in every query.
- Create the React, TypeScript, Vite app with Tailwind, Material UI where useful, React Router, TanStack Query, Axios, React Hook Form and Zod.
- Original design with light and dark modes, protected routes, login, profile and administration screens (organization, users, roles, workspaces, audit logs).
- Show navigation items only for features that exist.
```
**Done when:** a test proves one workspace cannot read or change another's data.

## Phase 4: API registry and versions
**Covers:** 13, 14, 15.

```text
Phase 4.
- API registry with all fields and lifecycle statuses in section 13.
- Import OpenAPI 3.0 JSON and YAML; extract endpoints, parameters, schemas and authentication; show a preview.
- Immutable versions with labels, checksums, change notes, history, candidate and approved baseline, deprecation tracking.
- An upload never replaces the baseline. Only authorized users can promote.
- Screens: API Registry and API Versions.
```
**Done when:** tests prove versions cannot change and unauthorized promotion is refused.

## Phase 5: Consumers, impact and contract analysis
**Covers:** 17, 18, 27 (Contract Analysis, Dependency Explorer).

```text
Phase 5.
- Compare two stored versions using the engine and save the report.
- Consumers with owners; dependencies at API, endpoint, method, parameter and response field level.
- Impact report: exact matches separate from possible endpoint-level impacts, severity, owner, migration advice, and a clear "coverage unknown" state.
- Contract Analysis screen: version selectors, side-by-side view in Monaco, findings, severity filters, impact.
- Dependency graph between APIs and consumers.
```
**Done when:** removing a field shows exactly which registered consumer is affected.

## Phase 6: Governance, release checks and CI API
**Covers:** 19, 24.

```text
Phase 6.
- Policies: block breaking changes, review ambiguous ones, allow compatible ones, approval before promotion, exceptions with reason and expiry, migration plan for deprecations.
- Decisions PASS, FAIL, REVIEW_REQUIRED, with audit history.
- CI endpoint that takes a candidate spec, loads the baseline, compares, reports impact and returns the decision.
- Scoped, expiring, revocable integration tokens, stored hashed.
- Workflow examples: passing, failing, breaking candidate, service unavailable. All errors fail the job.
- A GitHub-hosted runner cannot reach my laptop. For the demo, start the service and database inside the job with synthetic seed data. Keep the CLI workflow too.
- Document how to make the check required.
```
**Done when:** all four workflow cases behave as described.

## Phase 7: Sandbox
**Covers:** 23.

```text
Phase 7. Build the separate api-sandbox service with every endpoint in section 23: users, products, orders, login and profile. Add the 400, 401, 403, 404, 429 and 500 responses, capped delay, invalid JSON and empty response. Use fictional data. Put original, compatible, breaking and deprecated OpenAPI files in mock-specifications/, with tests showing the platform detects each difference.
```
**Done when:** the whole demo runs without any external API.

## Phase 8: Request execution and API Explorer
**Covers:** 8, 28.

```text
Phase 8. Build SSRF protection first, with tests, then the feature.
- HTTP and HTTPS only; validate URLs and resolved addresses; connect to the validated address; recheck every redirect; block private, loopback, link-local and metadata addresses; allow only the configured sandbox as an exception.
- Limits on time, request size, response size and concurrency; rate limiting; no auth headers sent to unapproved redirects; document network egress control.
- All methods in section 8; path, query, headers, timeout; JSON, text, XML and form bodies.
- No auth, Basic, Bearer and API key.
- Response viewer: status, time, size, headers, formatted and raw body, connection, timeout and TLS errors.
- Execution history with secrets masked. Never simulate results.
```
**Done when:** tests block each forbidden address type and redirect, and real sandbox requests work.

## Phase 9: Collections and environments
**Covers:** 9, 10.

```text
Phase 9.
- Collections, nested folders, saved requests, duplicate, move, search, ordering.
- Documented JSON import and export; sequential execution with history.
- Environments (local to production and custom) and variables at workspace, collection, environment and request scope, with documented precedence.
- Encrypt stored secrets with a key from outside Git; mask them in UI, logs, history and exports.
```
**Done when:** precedence tests pass and no secret appears in logs or exports.

## Phase 10: Assertions and test suites
**Covers:** 11, 12.

```text
Phase 10.
- Extensible declarative assertion engine with all types in section 11. No user scripts. Block remote references in JSON Schema and limit expensive patterns.
- Store totals, passed, failed, skipped, duration, expected, actual and reason.
- Suites: smoke, functional, regression, negative, data-driven and collection-based; tags; retries; history; comparison of two runs.
- JSON and CSV dataset upload with size and row limits.
- Timeouts, concurrency and resource limits. Screens: Test Suites and Test Executions.
```
**Done when:** each assertion has passing and failing tests.

## Phase 11: Monitoring, scheduling and notifications
**Covers:** 20, 21.

```text
Phase 11.
- Monitors with target, interval, expected status, timeout, latency and failure thresholds; bounded retries; history; availability and response charts (Recharts).
- Spring Scheduler with persistent jobs for collections, suites, health checks and deprecation reminders.
- Prevent duplicate and overlapping runs, including after a restart.
- In-app notifications for failures and breaking changes.
- All monitor traffic uses the Phase 8 protections.
```
**Done when:** tests prove a job cannot run twice at once.

## Phase 12: Dashboard and reports
**Covers:** 22.

```text
Phase 12. Build the dashboard with every metric in section 22, calculated only from stored data, with date and workspace filters. Include health overview, trends, findings and recent activity. Export JSON and CSV, protecting CSV against formula injection. Define how pass rate, availability and percentiles are calculated.
```
**Done when:** dashboard numbers match known seed data.

## Phase 13: Hardening and portfolio release
**Covers:** 2, 5, 28, 29.

```text
Phase 13.
- Audit every item in section 28 and every endpoint's permissions.
- Testing: JUnit, Mockito, Testcontainers, WireMock, and Playwright flows for login, request execution, comparison and test runs.
- GitHub Actions for build and all tests; Docker Compose starts the whole system with one command.
- Docs: architecture, ER diagram, database decisions, API, testing, security, limitations.
- README: pitch, demo GIF, quick start, diagram, design decisions, comparison with oasdiff, openapi-diff and Pact.
- Check versions are compatible and documented, add LICENSE, tag v1.0.0.
```
**Done when:** a fresh clone runs by following the README alone.

## Optional extras (one at a time, after v1.0.0)

```text
Implement only this extra: [OAuth 2.0 | multipart upload | Postman import | parallel execution | OpenAPI 3.1 | Redis | email or Slack notifications | PDF reports]. Plan first, keep existing tests passing, add new tests.
```

## Note

Your specification, as shared, ends partway through section 29. Phase 13 fills the testing and delivery gaps. If your original has more, add it and ask the assistant to fit it into a phase.

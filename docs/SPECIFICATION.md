# API Nexus product specification

Draft reconstructed from the two supplied guides on 2026-12-24. The original numbered product specification was unavailable. References below identify gaps in that original. The implementation guide controls phase order and the structure guide controls architecture. Confirm outstanding decisions before implementing affected work.

## Purpose and boundaries

Help developers and QA teams test APIs, track consumers, compare contracts and make auditable release decisions. Use original UI design, free tools, synthetic data and an isolated sandbox. No dependency on Truerydo, company APIs or real customer data. Keep business functionality in one Spring Boot application.

## Approved local baseline

Compare two local UTF-8 OpenAPI 3.0.x documents. A removed flat JSON response property is breaking. An added optional scalar property is compatible. Ignore changes to info.version. Return structured method, path, response status, field, rule, explanation and severity. Sort deterministically. Report unsupported changes for review and reject unsafe or malformed input. Keep the engine reusable and free of network and filesystem operations.

Limit each document to 1 MiB and nesting to 40 levels. Disable external references and YAML aliases. Accept quoted YAML status keys. Emit human output or JSON. PASS exits 0, invalid input or processing errors exit 1, FAIL and REVIEW_REQUIRED exit 2. Breaking findings take precedence over review. These are Phase 0 implementation choices for the local demonstration.

## Requirements by capability

| Phase | Required behavior and evidence |
|---|---|
| 1 | Swagger Parser validates OpenAPI 3.0 JSON/YAML within resource limits. Resolve local references with cycle protection. Compare operations, methods, parameters, request and response fields, types, required flags, media types, statuses, authentication and deprecation directionally. Test every rule, counterexamples and reproducibility. Support BREAKING, COMPATIBLE, WARNING, REVIEW_REQUIRED and INFORMATIONAL. Compatible and informational results alone pass. |
| 2 | Register with automatic local activation, sign in/out, change password, edit profile, list and revoke sessions, deactivate accounts. Hash passwords, rotate revocable refresh tokens and issue short-lived JWTs. Test rotation, reuse, revocation and forbidden access with PostgreSQL Testcontainers. |
| 3 | Manage organizations, settings, invitations, roles, membership, workspace switching and audit history. Isolate every workspace query and clear frontend cache on switching. Test denied cross-workspace reads and writes. Provide protected login, profile and administration screens. |
| 4 | Register APIs and preview imports with endpoints, parameters, schemas and authentication. Store immutable versions with labels, checksums, notes, history and deprecation. Uploads create candidates. Only explicit authorized, audited promotion changes the approved baseline. |
| 5 | Persist comparison reports and consumer mappings by API, endpoint, method, parameter and response field. Distinguish exact, possible and unknown impact. Show owners, severity, migration advice, filters, Monaco side-by-side comparison and React Flow dependency graph. Test a removed field against known consumers. |
| 6 | Enforce release policies, approvals, expiring justified exceptions and migration plans. Audit PASS, FAIL and REVIEW_REQUIRED. Authenticate CI with scoped expiring revocable hashed tokens. Compare with stored baseline and include impact. Exercise passing, failing, breaking and unavailable cases in a seeded job. Fail closed on errors. Retain CLI checks. |
| 7 | Provide independent fictional users, products, orders, login and profile. Simulate 400, 401, 403, 404, 429, 500, bounded delay, invalid JSON and empty bodies. Version matching original, compatible, breaking and deprecated contracts. Document reset and demonstrate offline. |
| 8 | Verify outbound protections before enabling requests. Support path, query, headers, timeout, JSON, text, XML and form data, no auth, Basic, Bearer and API key. Show actual status, timing, size, headers, raw/formatted body and connection, timeout or TLS errors. Mask history. |
| 9 | Save, duplicate, move, search and order requests in nested collections. Import/export documented JSON and execute sequentially with history. Resolve workspace, collection, environment and request variables with tested precedence. Encrypt reversible secrets with external keys. Mask UI, logs, history and exports. |
| 10 | Run declarative assertions without scripts or remote schema references. Bound expensive patterns, datasets, time, concurrency and retries. Support smoke, functional, regression, negative, data-driven and collection suites, tags, JSON/CSV inputs, history and run comparison. Record totals, outcomes, duration, expected, actual and reasons. Test pass/fail per assertion. |
| 11 | Monitor status, latency, thresholds, retries, availability and history. Persist schedules for collections, suites, health and deprecation reminders. Prevent duplicate and overlapping runs across restarts. Notify in-app on failures and breaking changes. |
| 12 | Derive dashboard metrics and health trends from persisted, date-filtered workspace data. Define pass rates, availability and percentiles. Test against known seeds. Export JSON and formula-safe CSV. |
| 13 | Audit security and permissions. Verify builds, automation, one-command Compose startup and fresh checkout. Document architecture, ER diagram, database, APIs, security, tests, limitations, comparison with oasdiff, openapi-diff and Pact, demo and license. Release only with approval. |

## Cross-cutting acceptance

- Define permissions first for Super Admin, Organization Admin, Workspace Admin, Developer, QA Engineer and Viewer. Enforce authorization at backend boundaries. Apply login throttling, explicit CORS, storage-appropriate CSRF defenses, audit history and redacted logging.
- Use /api/v1, validated DTOs, consistent errors, correlation IDs, pagination, sorting, filtering, OpenAPI documentation and health checks. Separate dev, test and prod configuration. Use Flyway exclusively for schema changes.
- Use responsive original light/dark screens with keyboard access and loading, empty, validation, success and error states. Expose only functional navigation.
- Centralize outbound HTTP(S) execution. Validate resolved addresses, connect to validated destinations, recheck redirects and protect credentials. Deny private, loopback, link-local and metadata destinations including IPv6 equivalents, except the configured local/test sandbox. Limit time, payloads, concurrency and rates. Document egress isolation. Reuse controls in tests and monitors.
- Use synthetic data, reproducible builds and real process/API/UI tests. Keep generated files and secrets outside Git. Defer OAuth 2.0, multipart, Postman import, parallel runs, OpenAPI 3.1, Redis, email/Slack and PDF until separately approved after v1.

## Open decisions from missing sections

1. Phase 1 defaults approved. The [rule matrix](COMPATIBILITY_RULES.md) records severity, direction, reporting, path matching and reference support. It supersedes the flat-field baseline.
2. Phase 2 identity choices are recorded in [ADR 003](decisions/003-identity.md) and the [permission matrix](SECURITY_DESIGN.md). Phase 3 grants and invitations follow [ADR 004](decisions/004-tenancy.md). Keep history pending an agreed retention policy.
3. Phases 4–6 approved. API names are unique per workspace. Record description, owner, base URL and Draft, Active, Deprecated or Retired status. Developers and admins can import immutable candidates. Workspace and organization admins approve promotion. Use exact field matches, possible broader matches and unknown coverage when unmapped. See ADRs 005 and 006 for matching, expiring exceptions and scoped CI credentials.
4. Phase 7 follows [ADR 007](decisions/007-sandbox.md). Phase 8 follows [ADR 008](decisions/008-execution.md). Phase 9 uses versioned JSON and request over environment over collection over workspace precedence.
5. Approved Phases 10–12 include status, timing, size, header, body, JSON path and local schema assertions, two retries maximum, UTC scheduling, alerts after three consecutive failures, date-filtered stored counts, pass rate, availability, p50/p95 latency and JSON/CSV reports.
6. Phase 13 uses the guide's local hardening checklist, Java 21, Node 22, PostgreSQL 18, documented coverage gaps and MIT licensing. No push, tag or deployment.

Items marked for later phases remain pending. No original section text is implied.

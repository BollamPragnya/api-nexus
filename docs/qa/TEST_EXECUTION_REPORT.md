# API Nexus QA execution · 26 December 2026

Windows, Java 21, Maven, PostgreSQL 18, Node, Vite preview and Playwright on loopback. The source tree was uncommitted. A fresh temporary source copy excluded build outputs, development credentials and local data. Standard verification used verify-local.ps1. The separate Nexora run used verify-postgres.ps1 -BrowserOnly with NEXUS_QA=nexora. See the [reproduction steps](TEST_PLAN.md) and [case index](TEST_SCENARIOS.md).

| Final suite | Passed | Failed | Skipped |
|---|---:|---:|---:|
| Sandbox HTTP and store |8|0|0|
| Compatibility engine |72|0|0|
| CLI unit and packaged |10|0|0|
| Server unit |38|0|0|
| Server integration |18|0|0|
| Standard Playwright |3|0|0|
| Nexora browser and API journey |20|0|0|
| **Total** |**169**|**0**|**0**|

Zero blocked automated cases on the Windows path. Count each test once. Six local CI client inputs are part of one Playwright case. Docker was unavailable, so the alternative Testcontainers path was not run. On a Docker-enabled host with no test database overrides run `mvn -B -ntp -f backend/pom.xml clean verify`. Never use the development database for verification.

The packaged sandbox returned its expected seeded product on 8197. Flyway validated and applied 10 migrations through V010. Frontend and automation clean installs, lint, TypeScript checks and build passed. Vite warned about large chunks and removed unrecognized third-party annotation comments. Development frontend, backend health and sandbox product separately returned HTTP 200 on 5173, 8080 and 8081. No QA seeding there.

## Module results and evidence

| Area | Result and limit |
|---|---|
|Identity, organizations, workspaces|Passed 01–05 and standard UI cases. [Membership](evidence/team.png). Description retained in the test plan because the organization form only stores a name.|
|Explorer|Passed 06 and 18. [Live response](evidence/explorer.png). Product CRUD and all seven method dispatches covered. Sandbox PATCH rejection is expected.|
|Collections|Passed 07–08 and 20. Saved order reread, nested document round trip, secret reference and four-level precedence.|
|Suites|Passed 09–10. [Comparison](evidence/runs.png). Seven parameterized Java cases each checked a passing and failing value. The CSV missing product failed as designed after two attempts.|
|Registry and impact|Passed 11–13. [Persisted graph](evidence/dependencies.png). Four APIs, five Product versions, four consumers across services and exact, possible and unknown coverage.|
|Governance|Passed 14, local release client and controlled expiry and revocation checks. Exercised the built-in policy. No custom policy editor.|
|Monitoring|Passed 15 and 19 plus competing claims integration test. [Alert](evidence/monitoring.png). Malformed JSON with HTTP 200 counts as available for status checks. Parsing was checked separately.|
|Dashboard|Passed 16 for implemented metrics and JSON/CSV availability. [Report](evidence/health-report.png). Inventory and impact totals are absent.|
|Usability|Passed sampled navigation, search, filters, empty results, uploads, role guidance, light and [mobile dark](evidence/mobile-dark.png) views. No unexpected errors in the instrumented journey. Browser-initiated cancellations are excluded.|
|Security|See [security coverage](SECURITY_TEST_REPORT.md). Checks apply only to exercised roles, data and endpoints.|

## Independent calculations

Backend Engineering had 14 passing checks and one intentional failure across seven runs. The dashboard matched 14 / 15 = 93.33% and two breaking findings from two saved comparisons. Release Management had nine initial health runs plus two extra 500 checks. Two returned the expected status, giving 2 / 11 = 18.18%. The delayed collection was measured separately. Before restart, the test sorted stored request durations and interpolated between the neighbors of (n − 1) × p for p = 0.50 and 0.95. The 15 rows gave p50 of 20 ms and p95 of 267.3 ms. Both rounded values and the number of rows matched the browser. The earlier date range had zero requests.

## Retests

The pre-fix run passed 19 cases and failed case 20. The final run passed cases 17 and 20 including the role descriptions, no favicon error, and HTTP 400 plus no marker on reread for each credential alias. All five privacy unit cases passed. [Three defects](DEFECT_REPORT.md) fixed and retested, with no outstanding confirmed failures in this suite. See [remaining acceptance gaps](RELEASE_READINESS_REPORT.md).

# API Nexus

See the [Nexora QA report](docs/qa/TEST_EXECUTION_REPORT.md) for workflow evidence and limitations. Run the [isolated journey](docs/qa/TEST_PLAN.md) after standard verification.

API Nexus helps a team answer three questions before releasing an API change. What changed, which registered consumers depend on it, and did the candidate pass the release policy? Test the same workspace's requests against a fictional API, turn them into repeatable suites, and follow their health over time.

![API Nexus synthetic demo showing Explorer, dashboard, breaking change and release check](docs/demo.gif)

## Quick start

For an offline comparison, use the CLI instructions below. For the complete local demo, use Docker Compose as described under **Start with Docker Compose**. For a clean Windows verification without Docker, install Java 21, Maven 3.9.16, Node 22.20.0, PostgreSQL 18 in its standard location and Chrome. Keep ports 8197, 8196 and 5196 free. From the repository root run

```powershell
powershell.exe -NoProfile -File infra/scripts/verify-local.ps1
```

This rebuilds both Java projects, checks the packaged sandbox, provisions disposable PostgreSQL clusters, installs locked npm dependencies, runs lint and builds the UI, type-checks automation and runs Playwright. Initial dependency downloads need network access. Test traffic stays local. The script leaves no development server running.

## Architecture

```mermaid
flowchart LR
  UI[React workspace] --> Server[Spring Boot modular monolith]
  CI[CI client] --> Server
  Server --> DB[(PostgreSQL)]
  Server --> Engine[Offline Java compatibility engine]
  CLI[CLI] --> Engine
  Server --> Guard[Validated outbound HTTP]
  Guard --> Sandbox[Independent synthetic API]
```

See the [directional rule matrix](docs/COMPATIBILITY_RULES.md), [architecture decisions](docs/ARCHITECTURE.md), [data model](docs/DATABASE_DESIGN.md), [permissions audit](docs/RELEASE_AUDIT.md) and [verification record](docs/PROGRESS.md).

### Related tools

[oasdiff](https://github.com/oasdiff/oasdiff) detects OpenAPI differences and breaking changes. [OpenAPI Diff](https://github.com/OpenAPITools/openapi-diff) compares two OpenAPI descriptions. [Pact](https://docs.pact.io/) tests interactions between consumers and providers through contracts. API Nexus combines its own offline comparison rules with manually recorded consumer dependencies, explicit baseline approval and workspace execution history. It does not infer real consumer behavior from an OpenAPI file.

Licensed under the [MIT License](LICENSE).

## Run the CLI locally

Use a JDK 21 installation with JAVA_HOME configured. The first build needs network access to Maven Central. From the repository root in PowerShell, run

```powershell
Push-Location backend
.\mvnw.cmd -B -ntp -pl nexus-cli -am clean verify
Pop-Location
```

With Maven 3.9.16 installed, the equivalent root command is `mvn -B -ntp -f backend/pom.xml -pl nexus-cli -am clean verify`. On Linux use `(cd backend && sh mvnw -B -ntp -pl nexus-cli -am clean verify)`. No database or Docker is required for the CLI.

```powershell
$jar = 'backend/nexus-cli/target/nexus-cli.jar'
$users = 'mock-specifications/users'
java -jar $jar compare --baseline "$users/demo-baseline.yaml" --candidate "$users/v1-compatible.yaml"
$LASTEXITCODE
java -jar $jar compare --baseline "$users/demo-baseline.yaml" --candidate "$users/v2-breaking.yaml" --json
$LASTEXITCODE
```

The first comparison adds optional `nickname` and exits 0. The second removes `email` from the GET /users/me 200 response and intentionally exits 2. Omit `--json` for a human-readable report. Use the argument order shown.

| Exit | Meaning |
|---|---|
| 0 | PASS |
| 1 | Input, usage or processing error on stderr |
| 2 | FAIL or REVIEW_REQUIRED, distinguished in the report |

## Scope and limits

Use local UTF-8 .json, .yaml or .yml files up to 1 MiB each and 40 nesting levels. Use string keys and quote YAML response codes and ambiguous scalar keys. YAML aliases and external references are rejected. Use fictional inputs without credentials.

Swagger Parser validates OpenAPI 3.0.x input. The engine compares operations, parameters, bodies, nested properties, arrays, media types, statuses, authentication and deprecation. It follows bounded local JSON Pointer references. Making an input required breaks existing calls. Guaranteeing an existing response field is compatible.

Try `v1-deprecated.yaml` as the candidate for a warning, reverse the comparison for an informational finding or use `v1-review.yaml` to review a length constraint. JSON includes stable finding IDs, rule version, locations and before/after values. Breaking changes take precedence over review. Warnings, compatible and informational findings alone pass.

Recursive schemas, composition, unsupported validation constraints and server definitions may require review even when unchanged. Exact path matching treats renamed templates as removal and addition. See [parser limits and tradeoffs](docs/decisions/002-contract-comparison.md).

The demo fixtures are synthetic. The PR workflow compares `mock-specifications/users/v1.yaml` against the same path at the base revision. Keep `demo-baseline.yaml` fixed for regression checks. The base branch must already contain the tracked contract. Hosted CI and branch protection remain unverified.

See [progress](docs/PROGRESS.md), [architecture](docs/ARCHITECTURE.md), [test strategy](docs/TEST_STRATEGY.md), [draft requirements](docs/SPECIFICATION.md) and [phase plan](docs/IMPLEMENTATION_PLAN.md).

## Phase 2 server

Use Java 21 and PostgreSQL 18. Keep development data synthetic. Read the [permission matrix](docs/SECURITY_DESIGN.md), [API contract](docs/API_DESIGN.md) and [session design](docs/decisions/003-identity.md) first.

### Verify the full repository

With Docker running, use `mvn -B -ntp -f backend/pom.xml clean verify`. Integration tests start an isolated PostgreSQL Testcontainer. On Windows with PostgreSQL 18 installed and no Docker, run the following from the repository root.

```powershell
powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1
```

The script creates a separate temporary database cluster bound to loopback on a random port, runs the Maven Wrapper and disposes of that cluster. Supply `-PgBin` if the PostgreSQL installation differs. Do not point test settings at a persistent database.

### Start with Docker Compose

Copy .env.example to an ignored .env. Set POSTGRES_PASSWORD to a strong random value and JWT_SIGNING_KEY to Base64-encoded 32 random bytes. Before first startup, set NEXUS_ADMIN_EMAIL and NEXUS_ADMIN_PASSWORD to provision the first Super Admin. Use 12 or more characters within 72 UTF-8 bytes. Remove both bootstrap values after the first startup. No bootstrap credentials are built in. The server ignores bootstrap on a populated accounts table.

```powershell
docker compose config --quiet
docker compose up --build -d
Invoke-RestMethod http://localhost:8080/actuator/health
```

Open http://localhost:5173 after the backend is healthy. Compose serves the built frontend through nginx. The backend and sandbox share a network namespace so the sandbox stays on internal loopback. PostgreSQL is internal. The backend and UI host ports bind to loopback. Supply an independent NEXUS_VAULT_KEY for stored credentials. Stop with `docker compose down` to preserve data. The Compose configuration has been validated locally. Container startup still requires verification with a working Docker daemon.

### Start with a dedicated local database

In Git Bash, run `./backend.sh` from either the project root or the `backend` directory. Run it only once. Start PostgreSQL first and configure the root `.env` with the development profile and database settings. The script packages the backend with tests skipped, loads literal NAME=value entries and starts the server in the foreground. Press Ctrl+C to stop it.

For manual startup, build the full repository first. Set process environment variables POSTGRES_USER, POSTGRES_PASSWORD, JWT_SIGNING_KEY and optional bootstrap credentials as above. Set SPRING_DATASOURCE_URL to your dedicated database JDBC URL, for example `jdbc:postgresql://127.0.0.1:5432/api_nexus`. Flyway will migrate this database on startup. A standalone Java process does not load .env.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
java -jar backend/nexus-server/target/nexus-server-0.0.1-SNAPSHOT.jar
```

Use GET /v3/api-docs for the development OpenAPI document and GET /api/v1/auth/csrf before writes. Use the same browser hostname throughout. Keep access tokens in memory. The default prod profile requires APP_ALLOWED_ORIGIN and HTTPS cookies, disables documentation and declines self-registration until activation delivery exists.

## Local frontend without Compose

Use Node 22.20.0. Run the backend in dev mode as described above. From the repository root open another terminal and run

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run dev -- --host localhost --port 5173 --strictPort
```

Open [API Nexus](http://localhost:5173). Vite proxies /api to http://127.0.0.1:8080. Keep APP_ALLOWED_ORIGIN set to http://localhost:5173. Start the independent sandbox for the execution examples below.

1. Register a synthetic user, then sign in after the automatic redirect.
2. Create an organization and a workspace. Use the sidebar to switch organizations and workspaces, review roles or rename the current scope.
3. Under Members, invite another registered account. Sign in as the recipient and accept or decline from the popup or notification bell. Invitations expire in 48 hours.
4. Use Manage to change or remove access. Activity shows changes in the selected scope. Super Admins also have Accounts and Platform audit.

### Production build and browser verification

After building the backend and sandbox JARs, run from the root

```powershell
Push-Location frontend
npm.cmd ci
npm.cmd run lint
npm.cmd run build
Pop-Location
Push-Location automation-tests
npm.cmd ci
npm.cmd exec -- tsc --noEmit
Pop-Location
powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly
```

See [browser prerequisites](automation-tests/README.md) and [role policy](docs/decisions/004-tenancy.md).

## Registering an API

Open a workspace and select API Registry. Developers, workspace admins and organization admins can register an API, edit metadata and import OpenAPI 3.0 JSON or YAML. Use a synthetic file from mock-specifications/users. Review the operation details, schema and authentication preview, then save the candidate. The API Versions screen shows history and the SHA-256 checksum. Only a workspace or organization admin can explicitly promote a baseline. Keep real credentials out of specifications. Base URLs are metadata and are never fetched.

## Consumer impact

On an API, open Dependency Explorer, register a consumer and map a Response Field to GET /users/me, status 200, field email. Open Contract Analysis, select v1 and v2-breaking, and compare. The removed email field should show the registered consumer as an exact match. An endpoint-only mapping is possible impact. Absence of a mapping means coverage is unknown. Saved reports preserve the mappings at comparison time. Monaco loads on demand from the local application.

## Release governance

Use Governance to check a candidate against the baseline, record migration plans and review release history. Admins can issue scoped tokens and record exceptions. Promotion always requires explicit admin action. See [release checks and CI setup](docs/RELEASE_CHECKS.md) for the Node client and synthetic cases.

## Local API Sandbox

After packaging, run `java infra/scripts/VerifySandbox.java` with port 8081 free for a self-contained startup and seeded product check. This check stops its own process when finished.

Run from the repository root with Java 21 and Maven. The sandbox runs independently of the platform and Compose.

```sh
mvn -B -ntp -f api-sandbox/pom.xml clean verify
java -jar api-sandbox/target/nexus-sandbox-0.0.1-SNAPSHOT.jar
```

Open [the seeded product](http://127.0.0.1:8081/api/v1/products/1). Use only fictional data. Restart or POST /api/v1/reset to restore the seed and invalidate the demo token. See [routes, login, limits and contract exercises](docs/decisions/007-sandbox.md).

## API Explorer

Build the sandbox before running Playwright. Keep ports 8197, 8196 and 5196 free. For manual use, start the sandbox and dev server, select a workspace and open API Explorer. Send the default GET request to see the seeded product. See [network controls](docs/decisions/008-execution.md) before configuring any additional origin.

## Collections and environments

See [version 1 exchange format and vault setup](docs/decisions/009-collections.md). Store secrets only through the admin credential form. The default Sandbox collection works without a vault key.

## Test suites

Save the example Sandbox collection, open Test Suites, save Product smoke and run it. Compare runs in Test Executions. The [assertion and dataset reference](docs/decisions/010-suites.md) describes the supported syntax and safety limits.

## Monitoring

Workspace admins can create the default Product health schedule, refresh history and inspect latency, availability and notifications. Keep the sandbox running. See [schedule semantics and recovery](docs/decisions/011-monitoring.md).

## Dashboard and reports

Choose a workspace and open Dashboard. Filter by UTC dates and download JSON or CSV. See [metric definitions](docs/decisions/012-reports.md) for denominators and percentile calculations.

## Use multiple accounts in Chrome

Build and restart the server and frontend together. Older single-cookie clients need to sign in again. Use one trusted Chrome profile on localhost or HTTPS. Anyone using that profile can select its signed-in accounts.

1. Sign in and open a workspace. Check the sidebar for the email, platform role and current scope role.
2. In a fresh tab, sign in with a different account. In an existing tab use **Switch account ? Add account**. The first session remains available.
3. Reload both tabs. Each retains its account and route. A duplicated tab can inherit its source selector. Switching either tab opens the selected account at its own home and leaves other tabs alone.
4. **Sign out** ends that session everywhere it is selected. **Switch account ? Sign out of all accounts** ends browser sessions on this site after confirmation. Closing a tab does not revoke its server session.
5. To exercise permissions, invite test members from the workspace and compare with the [role matrix](docs/SECURITY_DESIGN.md). See [session lifecycle](docs/decisions/003-identity.md).

The browser picker supports ten live sessions. Use Chrome with Web Locks and BroadcastChannel enabled. Use a separate browser profile for a different person.

### Running a local API

In development, sign in as a Super Admin and open **Accounts > Trusted local APIs**. Enter a name and an origin like `http://localhost:5000`, then choose **Approve API**. Only approve synthetic test services. Every workspace can use these approvals. The API must run on the same machine as the backend. The host and port must match exactly. Removing a database approval takes effect on the next request. Server-configured entries are read-only. No environment file change is required for new approvals.

Open **Collections > New collection**. Name it, enter the approved base URL and choose **Add request**. Enter a path such as /products. **Send** tests the draft. **Save** persists it. **Run collection** executes all saved requests. To switch servers, save a named environment with another approved base URL, reopen the collection and select that environment. For a request using vault credentials, enter the full URL with a fixed host. Never store credentials in variables or request bodies.

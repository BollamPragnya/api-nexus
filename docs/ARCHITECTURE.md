# Architecture

The backend reactor builds com.apinexus modules at 0.0.1-SNAPSHOT with compiler release 21. Dependency versions and verification plugins live in backend/pom.xml.

## Local comparison path

1. nexus-cli Main validates flags and extensions, reads bounded files and selects a format.
2. SpecificationParser bounds Jackson JSON/YAML trees and validates them through Swagger Parser with resolution disabled. External references are rejected before Swagger receives input.
3. CompatibilityEngine builds two Contract instances. Each normalizes local references, parameters and security. Rules evaluates changes by operation and recursively compares request and response schemas. Each evaluation owns its findings. See [ADR 002](decisions/002-contract-comparison.md).
4. ComparisonReport contains immutable findings. Main formats the result and maps decisions to process exit codes.

The engine takes byte arrays and formats. It does no file, network or database I/O. No Spring dependencies are present. See [ADR 001](decisions/001-engine-boundary.md).

## Identity server

The Phase 2 nexus-server module runs Spring MVC and Resource Server security. Flyway creates PostgreSQL tables, JPA maps accounts and JdbcTemplate controls session rotation and audit writes in the same transactions. Controllers accept validated request records and return explicit response fields. The server uses Springdoc's Jakarta Swagger libraries for the shared engine. See [ADR 003](decisions/003-identity.md).

## Phase 3 client and tenancy

React and TypeScript call the Spring MVC application through Vite. React Router selects the scope, TanStack Query keys responses by scoped path and Axios handles CSRF and bearer authentication. Web Locks coordinate refresh when supported. The workspace service checks current SQL grants for every operation. See [ADR 004](decisions/004-tenancy.md). Services own transactions, authorization and cross-feature operations. Workspace-scoped repositories access PostgreSQL with Flyway-managed migrations. The server calls the same engine and persists reports. A shared outbound client enforces destination checks and limits for requests, suites and monitors. The independent Spring Boot sandbox uses fictional data and separate credentials.

Local ports are 5173 for the UI, 8080 for the backend and 8081 for the sandbox. Keep PostgreSQL internal unless loopback access is needed. The server defaults to loopback outside Compose.

## Implemented feature boundaries

| Module | Decision |
|---|---|
| CLI and offline engine | [Module boundary](decisions/001-engine-boundary.md) and [comparison](decisions/002-contract-comparison.md) |
| Auth and workspace | [Identity](decisions/003-identity.md) and [tenancy](decisions/004-tenancy.md) |
| Registry, impact and governance | [Consumer mapping](decisions/005-contract-impact.md) and [policy](decisions/006-release-policy.md) |
| Independent sandbox | [Synthetic HTTP contract](decisions/007-sandbox.md) |
| Execution, collection and suite | [Outbound guard](decisions/008-execution.md), [exchange](decisions/009-collections.md), [assertions](decisions/010-suites.md) |
| Monitor and reports | [Scheduler](decisions/011-monitoring.md) and [metrics](decisions/012-reports.md) |

Spring Boot 3.5.16 hosts the feature packages in one server. JDBC operations use the authenticated scope and Flyway owns the PostgreSQL schema. The executable sandbox is a second, isolated application with volatile data. nginx serves the production frontend in the local Compose configuration. Scheduled operations run inside the server. No queue, paid provider or private API is required.

## Account selection

The React client stores a session UUID per tab and an in-memory JWT. Selecting a session cancels queries, clears the cache and loads a fresh document at the account home. Reload restores the existing route through refresh and /me. Web Locks serialize refresh-cookie mutations across tabs and coordinate CSRF initialization. BroadcastChannel distributes revocations without transferring credentials. Spring matches each selector to an HttpOnly cookie and its PostgreSQL session before rotation. Existing login_sessions and refresh_tokens support this protocol without a migration.

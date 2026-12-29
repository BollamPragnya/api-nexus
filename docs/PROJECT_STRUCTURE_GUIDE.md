# API Nexus: Project Structure & Technical Implementation Guide

> Codex-ready companion to `docs/SPECIFICATION.md` and `docs/IMPLEMENTATION_GUIDE.md`.
> Purpose: establish a coherent monorepo, select the stack, preserve existing work, and implement the project phase by phase.

## 1. Project definition

| Item | Decision |
|---|---|
| Working name | API Nexus |
| Product | API Testing, Contract Compatibility, Change Impact & Release Governance Platform |
| Primary architecture | Java modular monolith with a separate demo sandbox |
| Repository | Single Git monorepo |
| Frontend | React, TypeScript and Vite |
| Backend | Java 21, Spring Boot, Maven |
| Persistence | PostgreSQL and Flyway |
| Compatibility analysis | Framework-independent Java library, shared by server and CLI |
| Demo data | Synthetic fixtures and independent API Sandbox |
| Deployment | Docker Compose for reproducible local execution; external deployment optional |

The application must not rely on Truerydo, private company APIs, paid services or real customer data. Public APIs are optional demonstrations only. The sandbox is the primary deterministic test environment. Do not copy the interface or branding of Postman. Build an original developer-tool experience.

## 2. Instructions for the coding agent

1. Read `docs/SPECIFICATION.md`, `docs/IMPLEMENTATION_GUIDE.md`, this file, and `docs/PROGRESS.md` if it exists.
2. Inspect the repository, Git status, POMs, configuration, source code and tests. Do not assume the initial engine or CLI has passed its tests.
3. Treat the specification as the product requirements, the implementation guide as the phase order, and this file as the target structural convention. Report unresolved contradictions before changing architecture.
4. Produce a short implementation plan and wait for approval. Work only on the approved phase, in small verifiable steps.
5. Preserve existing functioning code and uncommitted user work. Do not overwrite, reinitialize or force-push the repository.
6. Do not create empty modules, placeholder screens or fabricated API results simply to match the target tree.
7. Run relevant builds and tests; report what was actually run and what could not be verified. Update progress and documentation.
8. Never push, publish or deploy externally without explicit authorization.

If starting code is missing, tell the user. With approval, initialize a minimal fresh repository and implement the engine before claiming any existing functionality.

## 3. Target repository structure

This is the final target, not a requirement to scaffold every directory immediately.

```text
api-nexus/
├── AGENTS.md
├── README.md
├── CONTRIBUTING.md
├── CHANGELOG.md
├── LICENSE
├── .gitignore
├── .env.example
├── docker-compose.yml
├── backend/
│   ├── pom.xml                         # Maven parent + reactor
│   ├── nexus-engine/
│   │   ├── pom.xml
│   │   └── src/{main,test}/
│   ├── nexus-cli/
│   │   ├── pom.xml
│   │   └── src/{main,test}/
│   └── nexus-server/
│       ├── pom.xml
│       ├── Dockerfile
│       └── src/{main,test}/
├── frontend/
│   ├── package.json
│   ├── package-lock.json
│   ├── vite.config.ts
│   ├── tsconfig.json
│   ├── eslint.config.js
│   ├── index.html
│   ├── Dockerfile
│   ├── public/
│   └── src/
├── api-sandbox/
│   ├── pom.xml                         # Standalone demo Spring Boot project
│   ├── Dockerfile
│   └── src/{main,test}/
├── automation-tests/
│   ├── package.json
│   ├── package-lock.json
│   ├── playwright.config.ts
│   ├── tests/
│   ├── pages/
│   ├── fixtures/
│   ├── api-clients/
│   ├── test-data/
│   └── utilities/
├── mock-specifications/
│   ├── users/
│   ├── products/
│   ├── orders/
│   └── invalid/
├── docs/
│   ├── SPECIFICATION.md
│   ├── IMPLEMENTATION_GUIDE.md
│   ├── PROJECT_STRUCTURE_GUIDE.md
│   ├── ARCHITECTURE.md
│   ├── DATABASE_DESIGN.md
│   ├── API_DESIGN.md
│   ├── SECURITY_DESIGN.md
│   ├── UI_UX_PLAN.md
│   ├── TEST_STRATEGY.md
│   ├── IMPLEMENTATION_PLAN.md
│   ├── PROGRESS.md
│   ├── decisions/
│   └── diagrams/
├── infra/
│   ├── docker/
│   ├── nginx/                          # Optional reverse proxy
│   └── scripts/
└── .github/
    └── workflows/
        ├── backend-ci.yml
        ├── frontend-ci.yml
        ├── compatibility-check.yml
        └── playwright-ci.yml
```

The source trees abbreviated as `src/{main,test}/` are expanded in later sections. Do not put generated build outputs, credentials, local databases, test results or dependency caches into Git.

## 4. Module architecture and dependency rules

```mermaid
flowchart TD
    UI[React frontend] --> Server[Spring Boot nexus-server]
    Pipeline[CI pipeline] --> CLI[nexus-cli]
    Pipeline --> Server
    Server --> Engine[nexus-engine]
    CLI --> Engine
    Server --> DB[(PostgreSQL)]
    Server --> Egress[Secured HTTP execution service]
    Egress --> Sandbox[API Sandbox]
    Egress --> Approved[Authorized external API targets]
```

| Module | Owns | Must not own |
|---|---|---|
| nexus-engine | Parsing, normalizing, rules, immutable findings, comparison reports | Spring controllers, persistence, HTTP requests, organization state |
| nexus-cli | Command parsing, fixture inputs, report output, exit codes | Duplicate compatibility logic or database dependency |
| nexus-server | Authentication, tenancy, registry, API execution, test suites, governance, scheduling, persistence | A second compatibility engine |
| frontend | User experience and REST API clients | Database access, authoritative security decisions or secrets |
| api-sandbox | Demo REST endpoints, synthetic data, controlled failure simulation | Main platform database, real customers or privileged production behavior |
| automation-tests | UI and API black-box verification | Production business logic |
| mock-specifications | Versioned deterministic fixtures | Actual organization credentials or private data |

The server and CLI depend on the engine; the engine must never depend on the server or CLI. Keep server features as modules within one application. No Kafka, Kubernetes or separately deployed business microservices for version 1.

## 5. Technology stack and dependency strategy

### 5.1 Backend and engine

| Technology | Purpose | Timing |
|---|---|---|
| Java 21 LTS | Language baseline | Phase 0 |
| Maven | Multi-module builds and dependency management | Phase 0 |
| Swagger Parser | Parse supported OpenAPI 3.0 specifications | Phase 1 |
| Jackson | JSON/YAML handling | Phase 1 |
| Spring Boot + Spring MVC | Backend REST application | Phase 2 |
| Spring Security | Authentication and authorization | Phase 2 |
| JWT + rotating refresh tokens | User authentication | Phase 2 |
| Spring Data JPA / Hibernate | Persistence | Phase 2 |
| PostgreSQL / JSONB | Relational and structured contract data | Phase 2 |
| Flyway | Versioned database migrations | Phase 2 |
| Bean Validation | DTO and input validation | Phase 2 |
| Springdoc OpenAPI | Document server APIs | Phase 2 |
| Spring Boot Actuator | Application health | Phase 2 |
| WebClient | Secured outbound HTTP execution | Phase 8 |
| JSONPath | Structured JSON assertions | Phase 10 |
| JSON Schema validator | Response schema assertions | Phase 10 |
| Apache Commons CSV | Dataset imports | Phase 10 |
| Spring Scheduler | Persistent job orchestration | Phase 11 |
| SLF4J / Logback | Structured and redacted logs | Phase 2 |
| Redis | Optional cache / coordination only if justified | After v1 |

Choose and record stable, mutually compatible versions at implementation time. Pin Maven dependencies and plugin versions using parent dependency management. Use the official compatibility information for the selected Spring Boot line, Java version, Springdoc and database integrations. Set compiler release to 21. Add a Maven Wrapper where practical, or document minimum Maven version. Do not add optional libraries before their relevant phase.

### 5.2 Frontend

| Technology | Purpose |
|---|---|
| React + TypeScript | Interactive typed UI |
| Vite | Development server and build |
| React Router | Navigation |
| Tailwind CSS | Layout and visual design |
| Material UI | Complex accessible controls where useful |
| TanStack Query | Server state, cache and request lifecycle |
| Axios | Central HTTP client |
| React Hook Form + Zod | Forms and validation |
| Monaco Editor | API payload and contract diff editors |
| React Flow | Consumer dependency graph |
| Recharts | Monitoring and reporting visualization |
| Lucide React | Consistent icons |
| Zustand | Optional cross-feature client state; avoid unnecessary duplication |

Select one coherent theme and token system. Do not use overlapping UI libraries for every component. Use a supported Node.js LTS compatible with the selected frontend dependencies. Record it in `.nvmrc` or equivalent and lock versions via npm lockfiles. Prefer `npm ci` in CI.

### 5.3 Testing and delivery

- JUnit 5, Mockito, Testcontainers, WireMock and JaCoCo.
- Playwright + TypeScript for end-to-end UI and API tests.
- GitHub Actions for compilation, static checks, tests and compatibility gating.
- Docker and Docker Compose for local delivery.
- Nginx, Redis, Prometheus and Grafana are optional, not MVP prerequisites.

## 6. Maven module layout

Use `backend/pom.xml` as the backend reactor. The `api-sandbox` project is independently buildable. Initially list only modules that actually exist; the final backend reactor has:

```xml
<packaging>pom</packaging>
<modules>
  <module>nexus-engine</module>
  <module>nexus-cli</module>
  <module>nexus-server</module>
</modules>
```

Suggested identifiers:

| Module | Group ID | Artifact ID | Packaging |
|---|---|---|---|
| Reactor | com.apinexus | nexus-backend | pom |
| Engine | com.apinexus | nexus-engine | jar |
| CLI | com.apinexus | nexus-cli | executable jar |
| Server | com.apinexus | nexus-server | Spring Boot executable jar |
| Sandbox | com.apinexus | nexus-sandbox | Spring Boot executable jar |

Maintain a shared reactor version for backend modules. Use dependency management for Spring Boot and test libraries, but apply Spring Boot repackaging only to the application module, not the engine. Use a CLI packaging strategy with an explicit entry point and runtime dependencies. Use Surefire for unit tests and Failsafe or clearly documented conventions for integration tests. Keep the existing CLI invocation compatible or document the migration.

## 7. Nexus engine structure

```text
backend/nexus-engine/src/
├── main/java/com/apinexus/engine/
│   ├── parser/
│   ├── normalizer/
│   ├── model/
│   ├── comparison/
│   ├── classification/
│   ├── finding/
│   ├── report/
│   ├── exception/
│   └── rules/
│       ├── endpoint/
│       ├── parameter/
│       ├── request/
│       ├── response/
│       ├── schema/
│       ├── authentication/
│       └── deprecation/
└── test/
    ├── java/com/apinexus/engine/
    │   ├── parser/
    │   ├── comparison/
    │   └── rules/
    └── resources/specifications/
```

Suggested domain interfaces (names may adapt to the existing code):
- SpecificationParser: safe JSON/YAML parsing and validation.
- ContractNormalizer: stable operation, schema and parameter model.
- CompatibilityRule: deterministic rule evaluation.
- CompatibilityEngine: runs rules and assembles findings.
- ComparisonReport: contract locations, before/after, severity, explanations, rule-set version.

Use immutable models or Java records where appropriate. Compare directionally. Match method + canonical path and structured field identifiers. Handle local references within size/depth/cycle limits; disable arbitrary network reference resolution. Unsupported constructs must produce REVIEW_REQUIRED rather than an unjustified PASS. Deterministic sorting and stable identifiers enable reproducible fixtures.

## 8. Nexus CLI structure

```text
backend/nexus-cli/src/
├── main/java/com/apinexus/cli/
│   ├── Main.java
│   ├── command/
│   ├── input/
│   ├── output/
│   └── exitcode/
└── test/java/com/apinexus/cli/
```

The CLI reads two local spec files, calls the engine, emits a human-readable or JSON report and returns documented exit codes, for example 0 PASS, 2 blocking findings/review, 1 processing error. Preserve existing codes if already relied upon and update documented workflows accordingly. Do not duplicate parser or rule logic. Test exit codes, malformed inputs, incompatible contracts and allowed compatible changes.

## 9. Nexus server structure

```text
backend/nexus-server/src/
├── main/
│   ├── java/com/apinexus/server/
│   │   ├── ApiNexusApplication.java
│   │   ├── auth/
│   │   ├── user/
│   │   ├── organization/
│   │   ├── workspace/
│   │   ├── collection/
│   │   ├── request/
│   │   ├── environment/
│   │   ├── execution/
│   │   ├── assertion/
│   │   ├── testsuite/
│   │   ├── apiregistry/
│   │   ├── specification/
│   │   ├── versioning/
│   │   ├── compatibility/
│   │   ├── consumer/
│   │   ├── dependency/
│   │   ├── impact/
│   │   ├── governance/
│   │   ├── release/
│   │   ├── monitoring/
│   │   ├── scheduler/
│   │   ├── notification/
│   │   ├── reporting/
│   │   ├── integration/
│   │   ├── audit/
│   │   ├── security/
│   │   │   ├── jwt/
│   │   │   ├── authorization/
│   │   │   └── outbound/
│   │   ├── config/
│   │   └── common/
│   │       ├── exception/
│   │       ├── response/
│   │       ├── validation/
│   │       ├── pagination/
│   │       └── util/
│   └── resources/
│       ├── application.yml
│       ├── application-dev.yml
│       ├── application-test.yml
│       ├── application-prod.yml
│       ├── logback-spring.xml
│       └── db/migration/
└── test/
    ├── java/com/apinexus/server/
    └── resources/
```

Use package-by-feature, not a single shared controller/service/repository hierarchy. Example:

```text
collection/
├── controller/CollectionController.java
├── service/CollectionService.java
├── repository/CollectionRepository.java
├── entity/ApiCollection.java
├── dto/request/
├── dto/response/
├── mapper/
└── validation/
```

Only create abstraction layers where needed. Controllers validate DTOs and delegate; services enforce business rules and transactions; repositories enforce scoped queries; entities remain internal. Cross-feature calls use service boundaries. Avoid circular dependencies and placing feature-specific logic in common utilities.

Server comparison service loads approved and candidate specs, invokes nexus-engine, persists structured results and resolves registered consumer mappings. Baseline promotions are explicit and audit-logged.

### Persistence conventions
- Database migrations live in the server module; Flyway is the sole schema migration mechanism.
- Name migrations sequentially, e.g. `V001__identity.sql`, `V002__workspaces.sql`, `V003__api_registry.sql`. Never modify an applied migration.
- Use explicit workspace ownership, foreign keys, unique constraints and indexes on scoped lookup columns.
- Use JSONB selectively for contracts, assertion configurations and redacted execution artifacts.
- Enforce immutable API versions, audit critical changes and define retention/deletion policies for execution history.
- Use PostgreSQL in integration tests rather than relying on an in-memory substitute for PostgreSQL-specific behavior.
- Store secrets encrypted where reversible access is required; password and CI token verifiers use appropriate one-way hashing. Never log raw secrets.

## 10. Frontend structure

```text
frontend/src/
├── main.tsx
├── app/
│   ├── App.tsx
│   ├── providers/
│   └── router/
├── assets/
├── layouts/
│   ├── AuthLayout.tsx
│   └── DashboardLayout.tsx
├── features/
│   ├── auth/
│   ├── dashboard/
│   ├── organizations/
│   ├── workspaces/
│   ├── api-explorer/
│   ├── collections/
│   ├── environments/
│   ├── request-history/
│   ├── test-suites/
│   ├── test-executions/
│   ├── api-registry/
│   ├── api-versions/
│   ├── contract-analysis/
│   ├── dependencies/
│   ├── impact-analysis/
│   ├── governance/
│   ├── release-checks/
│   ├── monitoring/
│   ├── reports/
│   ├── notifications/
│   └── settings/
├── components/
│   ├── ui/
│   ├── forms/
│   ├── editors/
│   ├── charts/
│   ├── tables/
│   └── feedback/
├── services/api-client.ts
├── hooks/
├── store/
├── types/
├── constants/
├── utils/
├── styles/
└── theme/
```

Example feature: `features/api-registry/{pages,components,api,hooks,types,schemas}/`. Keep components and data fetching local to the feature unless genuinely shared. TanStack Query owns remote data; client state is reserved for UI state. Clear cache appropriately when workspace changes. Define loading, empty, validation, error and success states. Use an original responsive interface, meaningful navigation, light/dark tokens, keyboard-accessible controls and real backend data. Do not show unavailable actions or fake metrics.

Suggested route map: `/login`, `/workspaces/:workspaceId/overview`, `/explorer`, `/collections`, `/environments`, `/test-suites`, `/apis`, `/contracts`, `/dependencies`, `/governance`, `/monitoring`, `/reports`, `/settings` (workspace-scoped routes nested under the workspace prefix). Add only when corresponding implementation exists.

## 11. Independent API Sandbox and fixture organization

```text
api-sandbox/src/
├── main/
│   ├── java/com/apinexus/sandbox/
│   │   ├── SandboxApplication.java
│   │   ├── user/
│   │   ├── product/
│   │   ├── order/
│   │   ├── auth/
│   │   ├── simulation/
│   │   ├── versioning/
│   │   └── config/
│   └── resources/
│       ├── application.yml
│       └── data/
│           ├── users.json
│           ├── products.json
│           └── orders.json
└── test/
mock-specifications/
├── users/{v1.yaml,v1-compatible.yaml,v2-breaking.yaml}
├── products/{v1.yaml,v1-compatible.yaml,v2-breaking.yaml,v2-deprecated.yaml}
├── orders/{v1.yaml,v2-breaking.yaml}
└── invalid/
```

Implement deterministic CRUD/demo authentication and controlled failure responses (400, 401, 403, 404, 429, 500), empty body, invalid JSON and bounded delay. Use fake data, no real transactions. Document reset behavior. In-memory data is sufficient for initial sandbox, or use a separate data store if needed. It must not share the platform database or token signing keys. Use versioned specs that match the actual sandbox routes when demonstrating live contract changes; clearly label standalone comparison fixtures. Avoid exposing failure simulation publicly by default.

## 12. Automated testing structure

```text
automation-tests/
├── tests/
│   ├── ui/
│   │   ├── auth.spec.ts
│   │   ├── collections.spec.ts
│   │   ├── api-explorer.spec.ts
│   │   └── compatibility.spec.ts
│   ├── api/
│   │   ├── auth.api.spec.ts
│   │   ├── requests.api.spec.ts
│   │   └── governance.api.spec.ts
│   ├── smoke/
│   ├── regression/
│   └── security/
├── pages/
├── fixtures/
├── api-clients/
├── test-data/
├── utilities/
├── playwright.config.ts
├── package.json
└── README.md
```

Use Page Objects for repeatable interactions, test-scoped fixtures, isolated synthetic accounts/workspaces, deterministic seed data and assertions on real outcomes. Avoid fragile sleeps; use Playwright auto-waiting. Capture traces/screenshots on failure and keep artifacts outside Git. Unit tests mirror production package structure; integration tests cover PostgreSQL, auth, isolation, request execution and outbound restrictions. CLI tests verify real process decisions. Document test prerequisites.

## 13. Configuration, runtime and security

| Local process | Default proposed host port |
|---|---:|
| Frontend | 5173 |
| Main backend | 8080 |
| API Sandbox | 8081 |
| PostgreSQL | 5432 (optional host exposure) |
| Redis (optional) | 6379 (optional host exposure) |

Docker service names: `frontend`, `backend`, `sandbox`, `postgres`. Inside containers use service names rather than host localhost. Browser requests should go to an appropriate host origin or same-origin proxy. Bind private development services to loopback or keep internal; avoid exposing PostgreSQL publicly.

Example environment variable contract (names may be adjusted consistently in actual implementation):
```dotenv
POSTGRES_DB=api_nexus
POSTGRES_USER=nexus
POSTGRES_PASSWORD=
SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/api_nexus
JWT_SIGNING_KEY=
APP_SECRET_ENCRYPTION_KEY=
APP_SANDBOX_BASE_URL=http://sandbox:8081
APP_ALLOWED_ORIGINS=http://localhost:5173
VITE_API_BASE_URL=http://localhost:8080
```
Blank secret fields must be filled locally; do not commit actual values. Confirm every name is read by configuration and documented. Use strong keys, scoped tokens, revocation, redacted logging and backend authorization.

Outbound protection is a release gate, not a later cosmetic enhancement: restrict schemes, validate resolved destinations and each redirect, securely connect to the validated destination, block private/loopback/link-local/metadata ranges by default (including relevant IPv6 forms), limit time/body sizes/concurrency, and isolate network egress. Permit only an explicitly configured sandbox target in local/test environments. Do not forward credentials to unapproved destinations. Apply the same client to scheduled monitors and tests. Never execute arbitrary user scripts. Validate uploads and external references. Document unresolved risks and do not deploy the executor publicly until the controls are verified.

## 14. Local build and validation commands

These commands are the intended workflows after the corresponding modules have been implemented and configured. They are not claims of successful execution. Adapt to the actual existing layout, Maven Wrapper and OS.

```bash
# Phase 0: original starting engine, before restructuring (if it exists)
mvn -f engine/pom.xml verify

# Target backend reactor, once migrated
mvn -f backend/pom.xml verify

# Sandbox, once created
mvn -f api-sandbox/pom.xml verify

# Frontend, once package.json and scripts exist
cd frontend
npm ci
npm run lint
npm run build
cd ..

# Start configured local services, once Compose exists
docker compose config --quiet
docker compose up --build -d
docker compose ps

# End-to-end suite, once configured and services are healthy
cd automation-tests
npm ci
npx playwright install
npx playwright test
cd ..
```

Do not run destructive cleanup such as removing database volumes without authorization. Verify build artifacts, Actuator health, the sandbox demo, frontend loading, test reports and resulting compatibility decisions. Record commands, exit codes and failures in PROGRESS.md.

## 15. GitHub Actions and release layout

| Workflow | Purpose |
|---|---|
| backend-ci.yml | Compile/test reactor and independent sandbox when present |
| frontend-ci.yml | npm ci, lint, type checks, build |
| compatibility-check.yml | Verify known compatible/breaking fixtures; CLI first, server integration later |
| playwright-ci.yml | Start local test stack, await health, execute E2E tests, upload failure artifacts |

GitHub-hosted runners cannot normally reach a laptop development server. Run the demo stack within the job or use explicitly approved reachable infrastructure. Configure required status checks separately. Handle untrusted fork PRs without exposing secrets; never run untrusted code with privileged deployment tokens. Use minimal workflow permissions and pin actions according to documented policy.

Release checkpoints: `v0.1` is the self-contained contract intelligence demo after Phase 6; `v1.0` adds verified sandbox, request builder, suites, monitoring, dashboard and documentation after Phase 13. Tag only after validation and user approval.

## 16. Implementation order mapped to the existing guide

| Phase | Files/modules to introduce | Completion evidence |
|---|---|---|
| 0 | Existing engine/CLI -> backend reactor, docs, build workflows | Baseline and post-migration verification; compatible and breaking CLI demo |
| 1 | nexus-engine rules, parser, fixtures and tests | Supported rule matrix and deterministic findings |
| 2 | nexus-server, Flyway, auth, common, config | Login/token tests; no unauthorized access |
| 3 | organizations/workspaces, frontend shell | Cross-workspace access denied; original UI shell |
| 4 | registry/specification/versioning | Immutable uploads; authorized baseline promotion |
| 5 | dependency/impact/compatibility, contract views | Field-level registered consumer impact demo |
| 6 | governance/release/integration, CI workflow | PASS/FAIL/REVIEW decisions; CI failure handling |
| 7 | api-sandbox and fixtures | All key examples use independent local APIs |
| 8 | execution/security/outbound, API Explorer | Real sandbox requests; security test matrix |
| 9 | collections/environments | Variable precedence and secret redaction tests |
| 10 | assertion/testsuite, test results, E2E | Positive and negative assertions; dataset limits |
| 11 | monitoring/scheduler/notifications | Persistent job checks, no duplicate execution |
| 12 | dashboard/reporting | Metrics match stored data; safe exports |
| 13 | hardening, docs, all workflows | Fresh-checkout verified setup and release checklist |

If the starting engine is under `engine/`, first run the original build if feasible. Preserve the work, then migrate to `backend/nexus-engine` and `backend/nexus-cli` as appropriate, updating POMs, fixture paths, README commands and CI. Do not maintain two copies of the engine. Record migration and rerun tests. Confirm the CLI artifact and exit codes. Add server later when Phase 2 begins.

## 17. Required documentation and AGENTS.md

Save this guide as `docs/PROJECT_STRUCTURE_GUIDE.md` alongside the original specification and phase guide. Keep one canonical plan; do not overwrite existing docs without review.

Root `AGENTS.md` should provide repository-specific instructions:
- Read all three guides and current progress before coding.
- Work on one approved phase only.
- Follow module dependency rules; no duplicated business logic.
- Preserve user changes, do not push/deploy, do not commit secrets.
- Require validation, authorization and tests for each implemented feature.
- Run and report exact verification commands. Never fabricate results.
- Update docs and PROGRESS.md on completion; describe remaining limitations.

PROGRESS.md should contain date, phase, approved task, files changed, database migrations, test commands/results, open risks, next action and commit suggestion. Keep architectural decisions in docs/decisions and system/ER diagrams in docs/diagrams.

## 18. First prompt for Codex

Copy this prompt after placing the three documents in the repository.

```text
Act as a senior Java full-stack architect and implementation engineer for API Nexus.

Read docs/SPECIFICATION.md, docs/IMPLEMENTATION_GUIDE.md, docs/PROJECT_STRUCTURE_GUIDE.md, AGENTS.md (if present), and docs/PROGRESS.md (if present). Inspect existing code, POMs, tests, Git status, and workflow files.

Use the specification for product requirements, the implementation guide for phase order, and the project structure guide for folder organization, module dependency rules and technology choices.

Begin Phase 0 only. Identify the exact existing repository layout and current verified state. Present a short plan: existing files, build/test commands, proposed Maven reactor, migration strategy, configuration, risks and acceptance criteria. Wait for my approval before editing.

After approval, execute the Phase 0 checks, migrate existing code safely without duplicating it, update build/workflow paths and documentation, and verify behavior before and after. Create only the modules needed now. Do not implement future business phases.

If the starting code does not exist or any prerequisite is missing, explain exactly what is missing and propose the smallest next step. Never claim a build or test passed unless executed successfully.

Keep API Nexus completely independent of Truerydo and private APIs. Do not push, publish or deploy externally without my approval. Record all verified results and next actions in docs/PROGRESS.md.
```

## 19. Structural acceptance checklist

- [ ] Original repository inspected and user changes preserved.
- [ ] Maven reactor contains only implemented modules and builds successfully.
- [ ] Engine has no server/data-layer dependencies; server and CLI reuse engine.
- [ ] CLI still analyzes compatible and breaking fixtures.
- [ ] Tests and CI paths updated after migration.
- [ ] Frontend and sandbox independently build when introduced.
- [ ] Docker and local environment instructions match actual implementation.
- [ ] Secrets and build/test artifacts ignored; no real customer data.
- [ ] Workspace isolation and outbound execution security are verified in the relevant phases.
- [ ] Documentation and progress updated with real results.
- [ ] No unsupported feature or placeholder represented as complete.
- [ ] Final checkout can run from the README without private API access.

This is an implementation blueprint, not generated source code. Exact dependency versions, directory names in existing code, commands and completion status must be verified by Codex against the actual repository.

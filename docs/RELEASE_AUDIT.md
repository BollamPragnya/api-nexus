# Local release audit

See [Nexora release readiness](qa/RELEASE_READINESS_REPORT.md) for the subsequent workflow audit and outstanding coverage.

The supplied guides reference an unavailable Section 28. This inventory covers the implemented routes and the approved reconstructed requirements. It cannot certify parity with the missing original checklist. Review the implementation alongside the [security design](SECURITY_DESIGN.md), [tenant grants](decisions/004-tenancy.md) and [test strategy](TEST_STRATEGY.md).

## Access matrix

All application paths are under /api/v1 except actuator and Springdoc. Session-protected requests verify account activity, global role and live session. Unsafe browser methods require a CSRF cookie and header. CI uses a dedicated credential. Workspace routes require the parent organization and workspace to match. Organization admin rights extend across that organization. A platform admin has no automatic tenant authority.

| Endpoint group and operations | Caller |
|---|---|
| GET /actuator/health, /auth/csrf, /v3/api-docs | Public routing. API docs only enabled in development and test |
| POST /auth/register, /auth/login, /auth/refresh | CSRF. Automatic local account activation, credential verification or rotating refresh cookie respectively |
| GET /auth/accounts, POST /auth/logout-all | Match live refresh credentials per session. CSRF required for browser logout. Refresh also requires the matching sessionId selector. |
| POST /auth/logout, GET and PATCH /me, POST /me/password, GET and DELETE /me/sessions | Signed-in account, own resources only |
| GET and POST /admin/local-apis, DELETE /admin/local-apis/{id} | Super Admin. Dev/test only for approvals. Production returns disabled status on GET and rejects mutations. |
| GET /admin/accounts, PATCH account and GET /admin/audit | Super Admin. Protect privileged accounts against deactivation |
| GET and POST /organizations | Signed-in account lists own organizations and creates one as admin |
| GET organization workspaces, POST workspace | Filtered list. Organization admin creates |
| GET /invitations, POST /invitations/accept or /invitations/decline | Active recipient account, open unexpired invitation. Verify issuer privileges before granting access |
| PATCH organization or workspace, GET members and activity, PATCH or DELETE membership, GET, POST or DELETE invitations | [ADR 004](decisions/004-tenancy.md). Workspace members can read their own roster and activity. Management and administrator changes have distinct grants |
| GET APIs, versions, version source, consumers, dependencies, comparisons and report | Workspace member |
| POST and PATCH APIs, POST preview and versions, POST consumers and dependencies, DELETE dependency | Developer or tenant admin |
| POST comparisons and version checks | Developer, QA or tenant admin |
| GET evidence and checks | Workspace member |
| POST promotion and evidence, GET, POST and DELETE tokens | Tenant admin |
| POST /ci/workspaces/{workspace}/apis/{api}/check | Digest-verified live token for this API and workspace with an active, authorized issuer |
| GET executions, jobs, notifications, job history and reports including CSV | Workspace member |
| POST executions, GET, PUT and DELETE library, POST library/send and library/run, GET library/history, GET and PUT suites, POST suites/run, GET suite history and details | Developer, QA or tenant admin |
| PUT library/secrets, save or execute secret-dependent templates, POST jobs, PATCH schedule and POST manual run | Tenant admin. Job owner must retain active admin access at execution |
| Sandbox CRUD, simulations, reset and login | Separate synthetic local service. GET profile requires the current sandbox token |

## Security and reliability checks

- Scope construction uses the authenticated subject. The tenant grant view and organization lock are documented in ADR 004. Integration tests cover anonymous requests, wrong parents, expired and revoked credentials, membership removal, protected operations and cross-workspace resources.
- The engine accepts bounded OpenAPI 3.0 documents and rejects external reference resolution. The suite schema allowlist excludes scripts, references and regular expressions. CSV formula defenses apply to free text. Import only fictional values.
- HTTP execution validates destinations and every redirect. WireMock checks that a cross-origin redirect cannot receive the first request's credentials. Mockito verifies no resolver invocation for oversized bodies. No external API is needed to run the tests.
- Integration and vault credentials use distinct keys and storage mechanisms. Templates must use references. Vault keys and JWT signing keys must remain outside source control. Never log live HTTP payloads. Only capture screenshots of synthetic, credential-free screens.
- Scheduled operations share the executor and use transactional claim checks. Test with a real PostgreSQL instance. Limits and residual risks are described in ADRs 008–012.

## Remaining boundaries

There is no approved production activation delivery, retention duration, key rotation automation, distributed rate limiter or external egress firewall. Scheduled jobs reference the latest saved templates. Review grants and edits before enabling jobs. A process paused beyond the 15-minute lease can outlive its claim. Crash recovery does not guarantee exactly-once external effects. The UI uses text-based editors for collection and suite definitions and manually refreshed monitor history. The live sandbox models detail responses only. The tests do not cover every combination of role, endpoint, browser and transport failure. Local success does not establish hosted branch protection, container runtime behavior or production readiness.

Release actions are outside the current authorization. Do not push, publish, tag or deploy.

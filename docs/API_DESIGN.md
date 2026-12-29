# Phase 2 HTTP contract

Use /api/v1. GET /auth/csrf supplies a request token and cookie. Send the returned token in X-XSRF-TOKEN with cookies for writes. POST /auth/register, /auth/login and /auth/refresh are public. Use Authorization Bearer for POST /auth/logout, GET and PATCH /me, POST /me/password, GET /me/sessions, DELETE /me/sessions/{id}, PATCH /admin/accounts/{id} and GET /admin/audit. Send JSON. Use zero-based page and bounded size, ascending or descending time sort, and optional action filter for audit. Errors carry code, message and correlationId. Use X-Correlation-ID for tracing.

## Request bodies

| Route | Fields | Result |
|---|---|---|
| POST /auth/register | email, displayName, password | 201 with {"active":true} in dev/test |
| POST /auth/login | email, password | 200 accessToken, sessionId and HttpOnly nexus_refresh_{sessionId} |
| POST /auth/refresh?sessionId={uuid} | Matching refresh cookie and CSRF header | 200 replacement accessToken, sessionId and cookie |
| GET /auth/accounts | Browser refresh cookies | 200 array of sessionId, id, displayName, email and platform role for valid cookies |
| POST /auth/logout-all | Browser refresh cookies and CSRF header | 204 revokes sessions authenticated by those cookies |
| POST /auth/logout | No body | 204 revokes current session |
| PATCH /me | displayName | Updated profile |
| POST /me/password | currentPassword, newPassword | 204 revokes all sessions |
| DELETE /me/sessions/{id} | No body | 204 for an owned active session |
| PATCH /admin/accounts/{id} | active boolean | 204 for a non-super account |

Registration creates an active Viewer without starting a session. GET /me returns id, email, displayName and role. Session and audit lists accept page (0–100000), size (1–100, default 20) and sort (asc or desc). Audit accepts an exact action name. Invalid or expired credentials return 401, forbidden and CSRF failures return 403, duplicate registrations return 409 and login throttling returns 429.

Development example using a cookie jar in PowerShell

```powershell
$api = 'http://localhost:8080/api/v1'
$csrf = Invoke-RestMethod "$api/auth/csrf" -SessionVariable jar
$headers = @{ 'X-XSRF-TOKEN' = $csrf.token }
$login = Get-Credential -Message 'Synthetic account email and password'
$body = @{ email = $login.UserName; password = $login.GetNetworkCredential().Password } | ConvertTo-Json
$auth = Invoke-RestMethod "$api/auth/login" -Method Post -Headers $headers -WebSession $jar -ContentType application/json -Body $body
$headers.Authorization = "Bearer $($auth.accessToken)"
Invoke-RestMethod "$api/me" -Headers $headers -WebSession $jar
Invoke-RestMethod "$api/auth/logout" -Method Post -Headers $headers -WebSession $jar
```

## Phase 3 administration

All endpoints use the same /api/v1 authentication and CSRF contract. GET and POST /organizations list and create organizations. GET and POST /organizations/{org}/workspaces list authorized workspaces and create one. Supply a name with 1–80 characters. Use either /organizations/{org} or /organizations/{org}/workspaces/{workspace} as the scope below.

| Operation | Relative path | Behavior |
|---|---|---|
| PATCH | Scope itself | Update name |
| GET | /members | Directory with effective roles |
| PATCH or DELETE | /members/{accountId} | Supply role or remove access |
| GET or POST | /invitations | List invitation statuses or send an invitation by registered email and role. Returns an id |
| DELETE | /invitations/{id} | Revoke an outstanding invitation |
| GET | /activity | Newest 30 entries. Supply before with the last ID for older events |

GET /invitations lists the current account's pending invitations. POST /invitations/accept and POST /invitations/decline take {"id":"<uuid>"}. Acceptance returns organizationId and nullable workspaceId. Declining returns 204. Expired, closed or wrong-account invitations return 404. Duplicate outstanding invitations return 409. GET /admin/accounts supports page, size and sort for Super Admins.

## Phase 4 registry

Use /api/v1/organizations/{org}/workspaces/{workspace}/apis. GET lists APIs, POST creates and PATCH /{api} edits metadata. Supply name, description, owner, baseUrl and status (DRAFT, ACTIVE, DEPRECATED or RETIRED). POST /{api}/preview accepts a document with format JSON or YAML and a source string. POST /{api}/versions takes label, notes and document. GET the same path for history, append /{version} for source or POST /{version}/promote for explicit admin approval. Invalid inputs return 400, duplicates 409, insufficient permissions 403 and inaccessible scopes 404.

## Phase 5 comparisons

Under the workspace registry root, GET and POST /consumers list and create consumers with name and owner. Under /{api}, GET or POST /dependencies and DELETE /dependencies/{id} maintain mappings. Supply consumerId, kind, path, method, location, field and status. Use empty strings for unused coordinates. API, ENDPOINT, METHOD, PARAMETER and RESPONSE_FIELD are supported. Response fields use the engine field syntax and require an exact status. Header names are case-insensitive.

POST /{api}/comparisons takes baseline and candidate version UUIDs from this API. GET the same path for the latest 50 runs and append /{reportId} for the saved snapshot. All workspace roles can view. QA, developers and admins can run comparisons. Developers and admins can manage dependencies.

## Governance

Under /api/v1/organizations/{org}/workspaces/{workspace}/apis/{api}, GET /checks lists history. POST /versions/{id}/check evaluates policy. POST /versions/{id}/promote reruns policy and returns 409 when blocked. GET and POST /evidence and /tokens list and create records. DELETE /tokens/{id} revokes access.

POST /api/v1/ci/workspaces/{workspace}/apis/{api}/check accepts X-Nexus-Token and JSON containing format (JSON or YAML) and source (contract text). Require PASS and a matching checksum. See [client behavior](RELEASE_CHECKS.md).

## Request execution and saved documents

Use the scoped endpoints documented in [ADR 008](decisions/008-execution.md) and [ADR 009](decisions/009-collections.md). The sandbox has a separate [HTTP contract](decisions/007-sandbox.md).

## Suite, monitoring and report operations

All routes below inherit /api/v1/organizations/{org}/workspaces/{workspace}. See [permissions](RELEASE_AUDIT.md) for caller requirements.

- [Suites](decisions/010-suites.md) use GET and PUT /suites, POST /suites/run?name=..., GET /suites/history and /suites/history/{id}.
- [Monitoring](decisions/011-monitoring.md) uses GET and POST /jobs, GET /jobs/{id}, PATCH /jobs/{id}?enabled=true or false, POST /jobs/{id}/run and GET /jobs/notifications.
- [Reporting](decisions/012-reports.md) uses GET /reports and /reports/csv with from and to dates.

### Development origins and collection previews

Super Admins use GET /admin/local-apis to see whether local approvals are enabled and list configured and editable entries. POST with name and origin adds a trusted development API (201). DELETE /admin/local-apis/{id} removes a database approval (204). A duplicate returns 409.

POST /organizations/{org}/workspaces/{workspace}/library/send accepts a version 1 collection document containing a single item under document, and a saved environment name or empty string under environment. It executes without saving or adding a collection run. The execution log stores metadata only. The live result includes status, durationMs, bytes, error, headers and body. Credential-bearing requests return empty headers and body.

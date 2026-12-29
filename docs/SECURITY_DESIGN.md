# Phase 2 permission matrix

| Role | Own profile, password and sessions | Other users' sessions | Account activation and deactivation | Read platform audit |
|---|---|---|---|---|
| Super Admin | Yes | No | Other non-super users | Yes |
| Organization Admin | Yes | No | No | No |
| Workspace Admin | Yes | No | No | No |
| Developer | Yes | No | No | No |
| QA Engineer | Yes | No | No | No |
| Viewer | Yes | No | No | No |

Registration creates an inactive Viewer. A single-use link activates a pending account. The local demo returns the link to the registrant. This proves possession of the link only. Production must use an independent delivery channel. Bootstrap a Super Admin explicitly from environment credentials on an empty database. Membership-based roles and scoped grants are checked separately for each tenant. Never accept a registration role.

Use bearer access JWTs for ten minutes. Check the user and session in PostgreSQL on every protected request. Rotate opaque refresh tokens in an HttpOnly SameSite=Strict cookie with an absolute seven-day session lifetime. Reusing a consumed refresh token revokes the session. Require CSRF tokens for unsafe requests. Restrict CORS to the configured browser origin. Password changes and account deactivation revoke all sessions. Do not log bodies or token values.

## Phase 3 scope boundaries

See the [grant matrix](decisions/004-tenancy.md). Account roles control platform access. Tenant rights come from SQL memberships. Missing access returns 404. Insufficient privilege within a visible scope returns 403. In-app invitations require the authenticated recipient account. Invitation IDs alone grant no access. Access JWTs are held in memory. Local storage retains the theme. sessionStorage retains only the selected session UUID. See ADR 003.

## Release permissions

Workspace and organization admins approve promotion, record evidence and manage credentials. CI accepts only a scoped X-Nexus-Token on the check route. Verify expiration, revocation, issuer status and current admin privileges. Browser writes retain CSRF protection. See [ADR 006](decisions/006-release-policy.md).

## Local release verification

See [endpoint permissions and remaining boundaries](RELEASE_AUDIT.md). Do not reuse the development profile or the sandbox in a public environment.

## Role checks for the multi-tab demonstration

Each account can manage its own profile and sessions. Platform and tenant grants are independent. Ordinary organization members need explicit workspace access.

| Grant | Administration | Workspace actions | Limits to demonstrate |
|---|---|---|---|
| Super Admin | Accounts and Platform audit | Only with separate tenant grants | No implicit private workspace access |
| Organization Admin | Organization, workspaces, grants and activity | All workspace tools, vault, schedules and release approvals | Cannot remove or demote self |
| Workspace Admin | Assigned workspace, non-admin members | Registry, mappings, tests, vault, schedules, promotion and CI tokens | Cannot grant admin or manage parent organization |
| Developer | No member administration | Read reports, execute, edit collections, suites, APIs, versions and dependencies, compare and check releases | No promotion, vault execution or schedule management |
| QA Engineer | No member administration | Read reports and registry, execute, edit collections and suites, compare and check releases | No API imports, mapping edits, promotion or schedule management |
| Viewer | Read membership and activity | Read registry, saved reports and dashboard | No execution, editing or approval |

Switching sessions discards editor drafts. Role changes are authoritative on the server even when a tab still displays cached navigation. Use the same Chrome context for concurrent login tests and a separate context to model another browser.

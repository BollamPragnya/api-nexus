# ADR 003 — Stateful session revocation with short bearer tokens

Phase 2 uses Spring Boot 3.5.16 and Spring Security Resource Server on Java 21. See the [Boot requirements](https://docs.spring.io/spring-boot/3.5/system-requirements.html), [Springdoc compatibility matrix](https://springdoc.org/#faq) and [Spring Security CSRF reference](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html).

The user selected Viewer registration with immediate activation in dev/test only and separate sign-in, an explicit environment bootstrap, admin-only deactivation, a ten-minute access JWT in browser memory and an HttpOnly rotating refresh cookie. The browser flow below scopes this cookie per session.

An access token contains subject, issuer, token ID, session ID, role and expiration. Validate its signature and compare its session and role against the database. This adds a database read but makes logout, account suspension and password changes effective on the next request.

Refresh tokens have 256 random bits. Persist only SHA-256 digests, including consumed entries for replay detection. Lock the owner and session during rotation. A replay revokes the session and commits before the HTTP 401 response. Clients should coordinate refresh across tabs. Concurrent reuse intentionally ends the session. Expiration is seven days from login.

Cookie-based refresh requires CSRF protection. Keep the cookie host-only at /api/v1/auth. Require the masked CSRF header on every unsafe method. Local development uses HTTP on loopback. Production requires HTTPS and a specific browser origin. Use only same-site frontend and API hosts.

The first administrator is provisioned only on an empty database. Set both bootstrap variables before first startup, then remove them. Never elevate a registered account based on a matching address. Keep organization and workspace permissions out of the global role until scoped membership is available.

No paid email dependency is introduced. The local link uses the URL fragment so the token stays out of HTTP access logs. This does not establish email ownership. Production self-registration stays unavailable until an independent delivery channel exists.

## Multiple accounts in one trusted browser

Use one host-only HttpOnly SameSite Strict cookie named nexus_refresh_<session UUID> per login under /api/v1/auth. Secure remains mandatory in production. Only the UUID goes into sessionStorage. Existing single-cookie clients must reauthenticate. Old sessions expire or can be revoked from My profile.

The picker returns only active sessions with matching, unconsumed cookie digests. The selector alone grants no rights. A browser user can switch between all accounts signed in here. Tabs provide independent selection within one trust boundary. The client serializes account discovery, login, refresh and browser logout with a Web Lock. A tab coalesces its own refreshes. If rotation is interrupted, sign in again if replay protection invalidates the session.

Sign out revokes the JWT session. Sign out of all accounts revokes sessions proven by current cookies and expires those cookies, without revoking an unrelated device. Password changes and deactivation still revoke all sessions of that user. Revocation is enforced on the next request even when a tab misses a notification. A fresh tab shows sign-in. Account switching is available only after sign-in. Chrome can copy sessionStorage when duplicating a tab, and can restore tabs after restart. Explicitly sign out on shared machines.

Repeated validation of a stateless bearer JWT must not clear the shared XSRF cookie. Spring's CSRF authentication strategy still applies to non-JWT authentication. Cookie-authenticated writes remain CSRF protected. On a refresh 403 the client discards the cached CSRF value and requests another before a single retry. Never retry a rejected or ambiguous refresh credential on 401 or network failure.

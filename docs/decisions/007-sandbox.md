# ADR 007 — Local API Sandbox

Section 23 was unavailable. The user approved these routes, the in-memory reset model and a five-second delay ceiling. The standalone Java 21 Spring Boot application listens on 127.0.0.1 port 8081. It has no platform database, account, signing key or outbound service dependency. Use fictional data only. Keep the sandbox on a trusted local machine. CRUD and reset are deliberately public within this boundary.

## HTTP contract

All paths start with /api/v1. Send JSON on writes with a body. Each collection supports GET and POST. Append /{id} for GET, PUT (full replacement) and DELETE. Server-assigned integer IDs start at 1. Create returns 201, delete returns 204 and missing IDs return 404.

| Collection | Example POST body |
|---|---|
| /users | `{"name":"Demo Nova","email":"nova@example.invalid"}` |
| /products | `{"name":"Paper rocket","priceCents":250}` |
| /orders | `{"userId":1,"productId":1,"quantity":3}` |

Names are limited to 80 characters. Users need unique email addresses. Prices are nonnegative integer cents. Quantities range from 1 to 1000. Unknown references return 400. Duplicate emails and deletion of referenced records return 409. Each collection holds up to 1000 rows. Operations share a lock to keep resets and reference checks atomic.

POST /reset returns 204 and restores Demo Orbit, Lunar notebook (850 cents) and an order for two notebooks, each with ID 1. Restarting has the same effect. Reset discards all edits and the current token.

POST /login with `{"email":"orbit@example.invalid","password":"demo-only"}` returns accessToken and tokenType. Send `Authorization: Bearer <accessToken>` to GET /profile. Login uses the current email of user 1 and a public demonstration password. Only the latest token works. Deleting user 1, resetting or restarting invalidates it. This single-session model is intended solely for local testing.

| GET route | Behavior |
|---|---|
| /simulate/{status} | 400, 401, 403, 404, 429 or 500 with JSON. 429 includes Retry-After of one second. |
| /simulate/delay?ms=250 | Wait 0–5000 ms. Out-of-range values return 400. At most eight concurrent delays, then 429. |
| /simulate/invalid-json | 200 with intentionally truncated JSON |
| /simulate/empty | 204 without a body |

## Contract exercises

Under mock-specifications, use sandbox/users, products and orders. Each v1.yaml models the live GET detail response only. Compare against v1-compatible.yaml (adds label), v2-breaking.yaml (removes email, priceCents or quantity) and v2-deprecated.yaml (deprecates GET). Candidates are offline proposals. The server always serves v1. The older users folder models the standalone /users/me example.

Run the sandbox and engine checks in the repository so both can read the same fixtures. The sandbox HTTP tests compare live response keys and types with v1. The engine tests assert decisions and finding severities. The platform's release policy may require migration evidence even when the offline engine reports PASS with a deprecation warning.

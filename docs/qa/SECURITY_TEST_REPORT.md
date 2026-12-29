# Local security verification

Scope is synthetic data and loopback services only. No third-party services or developer accounts were used as test targets. See [execution results](TEST_EXECUTION_REPORT.md) for the status of each suite.

| Control | Evidence and expected outcome |
|---|---|
|Authentication|IdentityIT checks signed expired access with an otherwise live session, unauthenticated routes, HTTP logout, password changes and deactivation. Case 19 requires 401 after sign-out.|
|Refresh|IdentityIT checks HttpOnly, SameSite Strict, absence from JSON, CSRF denial (403), rotation and replay (401), followed by invalidated access and refresh.|
|Tenancy|Cases 01–05, 11–12 use real IDs across Nexora and Vertex. Hidden collections, memberships, versions and comparisons return 404. A platform admin is not automatically a member.|
|Least privilege|Viewer writes and execution, QA invitation management, workspace-admin peer grant and developer baseline promotion return 403. Invited roles match the saved grants. Malformed invitation returns 400 and replay returns 404.|
|Validation|Malformed OpenAPI returns 400. The UI rejects a text file and a file over 1 MiB. An outbound body of 1,048,577 bytes returns INVALID.|
|Delivery controls|Case 18 checks BLOCKED classifications for a non-sandbox loopback origin, a private address and an unapproved hostname. These are policy inputs, never intended network targets. Five simultaneous delayed calls yield four accepted calls and one 429. A further call after 60 counted operations is limited.|
|Secrets|Cases 06–08 and 18 compare the sandbox bearer against selected histories, library, export and captured JVM output. The export contains only a vault reference for the header. A sample platform access token is checked against the same output. Case 20 and LibraryPrivacyTest exercise public key rejection.|
|Release controls|IdentityIT ages exception and integration-token rows in the disposable database, checks scope and revocation. The local CLI test checks expected decisions, error exits and token absence in its captured output. Case 14 checks exception audit evidence.|

## Remaining risk

NEX-QA-01 affects previously accepted public values. Review pre-existing documents and exports before sharing. If credentials were ever saved in a public field, remove them and rotate them through their owner. No historical data was scanned or changed. The guard checks names, so innocuous names can still contain sensitive data. Sampled logs cannot establish universal redaction. This is functional security regression coverage. Production infrastructure, external ingress, other browser engines and all combinations of roles and resources remain outside this run.

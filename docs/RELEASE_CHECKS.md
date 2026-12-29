# Release checks

Register an API and import a baseline contract. A workspace or organization admin must explicitly promote the initial baseline. On the Governance tab run checks, view history, add time-limited exceptions or document migrations. The check never promotes a candidate. The API Versions promotion button reruns policy in a transaction. A failed promotion returns 409 and records the decision.

## Integration client

An admin issues a check-only token for one API from Governance. Copy it directly to a secret store. The raw value is shown once. Never use a production credential in an untrusted workflow. Set NEXUS_CI_TOKEN securely in the job environment. Set NEXUS_CHECK_URL to the absolute URL of the endpoint shown on that tab. Use HTTPS except for the loopback demo.

```sh
node infra/scripts/check-release.mjs mock-specifications/users/v1-compatible.yaml
```

The Node 22 client reads a UTF-8 OpenAPI file, sends JSON with source and format using the X-Nexus-Token header, checks the returned checksum and requires a PASS. Exit 0 means allowed. Exit 2 means FAIL or REVIEW_REQUIRED. Exit 1 means an error or unverifiable response. Do not use continue-on-error. Keep the independent CLI workflow enabled.

| Candidate or condition | Expected behavior with users/v1.yaml as baseline and no exceptions |
|---|---|
| users/v1-compatible.yaml | PASS, exit 0 |
| invalid/malformed.json | Rejected upload, exit 1 |
| users/v2-breaking.yaml | FAIL with email removed, exit 2 |
| users/v1-review.yaml | REVIEW_REQUIRED, exit 2 |
| Unavailable local service | Network error, exit 1 |
| Revoked integration token | HTTP 401, exit 1 |

The release-and-ui workflow builds the application and runs a temporary PostgreSQL service on the runner. Playwright starts the packaged server and frontend, registers a synthetic account, seeds a baseline and launches the actual Node client against each case. These checks assert expected outcomes. An intentional failure fixture should not turn the demonstration job red. The separate Contract compatibility workflow checks proposed edits of mock-specifications/users/v1.yaml against the base revision.

## Requiring checks

After authorization and a successful hosted run, open repository settings and create a branch ruleset targeting the default branch. Require status checks before merging. Select release-and-ui and contract-compatibility from the recorded workflow runs. The other jobs are backend-verify and frontend-verify. Protect changes to workflow definitions and the client with review. Verify enforcement with a disposable pull request. No hosted settings have been changed.

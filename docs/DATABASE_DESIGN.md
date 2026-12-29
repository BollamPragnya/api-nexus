# Phase 2 database plan

V001__identity.sql introduces accounts with unique normalized email and hashed authentication material, sessions owned by an account, a history of hashed refresh tokens per session and audit events with actor, target, correlation ID and timestamp. Index owner and event queries. Serialize credential changes through database locks. No automatic audit deletion until retention requirements are agreed. Hibernate validates Flyway-managed tables.

## V002__workspaces.sql

Composite foreign keys prevent linking a workspace member to a different parent. Removing organization membership cascades to workspace grants. The workspace_access view combines inherited administrators and explicit grants. Invitations store issuer, email, scope, role, recipient account, outcome and expiration. A closed timestamp prevents reuse. Activity persists across removals. Scope checks lock the parent organization for the transaction. This limits read concurrency.

## V003__registry.sql

API names are case-insensitively unique per workspace. Composite foreign keys enforce that the baseline comes from the same workspace and API. PostgreSQL rejects version updates and deletes. Promotion changes the registry pointer and adds tenant activity in one transaction. Version labels are unique per API. The import checksum covers the exact UTF-8 source. The last deprecation timestamp and activity preserve deprecation history.

## V004__impact.sql

Consumers belong to a workspace and can map to multiple APIs within it. Composite foreign keys constrain dependency and comparison rows. A comparison stores its original findings and matches as JSONB. Updating mappings does not rewrite previous impact reports.

## V005 governance

integration_tokens stores scoped digests and lifecycle metadata. release_evidence binds migration plans and expiring exceptions to an API, baseline and candidate checksum. release_checks records policy outcomes including blocked promotion attempts. Keep audit history pending a retention decision.

## V006 and V007

Executions are scoped to their actor and workspace and persist only method, outcome, elapsed time and byte count. Request documents use a composite workspace, kind and name key. JSONB preserves ordered request arrays. The vault stores authenticated ciphertext in a separate table. Collection runs snapshot only names, timing and outcomes.

## V008–V010

Suites keep editable definitions separate from timestamped summaries and assertion details. Jobs use a durable next due time and a unique lease per run. The finish transaction verifies lease ownership. Health checks, comparisons and release checks feed workspace notifications. Dashboard aggregates remain derived from underlying records.

## Logical ER diagram

```mermaid
erDiagram
  ACCOUNTS ||--o{ TRUSTED_LOCAL_APIS : approves
  ACCOUNTS ||--o{ INVITATIONS : issues
  ACCOUNTS |o--o{ INVITATIONS : receives
  ORGANIZATIONS ||--o{ INVITATIONS : scopes
  WORKSPACES |o--o{ INVITATIONS : targets
  ACCOUNTS ||--o{ LOGIN_SESSIONS : owns
  LOGIN_SESSIONS ||--o{ REFRESH_TOKENS : rotates
  ACCOUNTS ||--o{ ORGANIZATION_MEMBERS : holds
  ORGANIZATIONS ||--o{ ORGANIZATION_MEMBERS : grants
  ORGANIZATIONS ||--o{ WORKSPACES : contains
  WORKSPACES ||--o{ WORKSPACE_MEMBERS : grants
  ORGANIZATION_MEMBERS ||--o{ WORKSPACE_MEMBERS : qualifies
  WORKSPACES ||--o{ API_REGISTRY : owns
  API_REGISTRY ||--o{ API_VERSIONS : versions
  API_REGISTRY ||--o{ CONSUMER_DEPENDENCIES : exposes
  CONSUMERS ||--o{ CONSUMER_DEPENDENCIES : maps
  API_REGISTRY ||--o{ COMPARISONS : compares
  API_REGISTRY ||--o{ RELEASE_EVIDENCE : records
  API_REGISTRY ||--o{ RELEASE_CHECKS : evaluates
  API_REGISTRY ||--o{ INTEGRATION_TOKENS : scopes
  WORKSPACES ||--o{ EXECUTIONS : records
  WORKSPACES ||--o{ REQUEST_DOCUMENTS : saves
  WORKSPACES ||--o{ WORKSPACE_SECRETS : seals
  WORKSPACES ||--o{ COLLECTION_RUNS : records
  WORKSPACES ||--o{ TEST_SUITES : defines
  WORKSPACES ||--o{ SUITE_RUNS : records
  WORKSPACES ||--o{ JOBS : schedules
  JOBS ||--o{ JOB_RUNS : produces
  WORKSPACES ||--o{ NOTIFICATIONS : receives
```

Names in collection and suite run history are snapshots. Deleting or replacing a definition does not rewrite its historical summaries.

V011 replaces token hashes with recipient IDs and outcomes. Pending invitations with matching accounts transfer to their inboxes. Unmatched invitations close. Previously closed rows remain closed without inferring their outcome.

V012 stores server-wide trusted development origins with unique origin, name, approving account and timestamp.

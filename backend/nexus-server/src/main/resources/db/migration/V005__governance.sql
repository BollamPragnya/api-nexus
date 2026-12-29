CREATE TABLE integration_tokens (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    api_id uuid NOT NULL,
    issuer uuid NOT NULL REFERENCES accounts,
    name varchar(80) NOT NULL,
    digest char(64) UNIQUE NOT NULL,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    FOREIGN KEY(workspace_id,api_id) REFERENCES api_registry(workspace_id,id)
);
CREATE INDEX token_scope ON integration_tokens(workspace_id,api_id);

CREATE TABLE release_evidence (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    api_id uuid NOT NULL,
    baseline uuid NOT NULL,
    candidate uuid NOT NULL,
    checksum char(64) NOT NULL,
    actor uuid NOT NULL REFERENCES accounts,
    kind text NOT NULL CHECK(kind IN ('EXCEPTION','MIGRATION_PLAN')),
    reason varchar(1500) NOT NULL CHECK(length(btrim(reason))>0),
    expires_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((kind='EXCEPTION') = (expires_at IS NOT NULL)),
    FOREIGN KEY(workspace_id,api_id,baseline) REFERENCES api_versions(workspace_id,api_id,id),
    FOREIGN KEY(workspace_id,api_id,candidate) REFERENCES api_versions(workspace_id,api_id,id)
);
CREATE INDEX evidence_scope ON release_evidence(workspace_id,api_id,baseline,checksum);

CREATE TABLE release_checks (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    api_id uuid NOT NULL,
    baseline uuid,
    candidate uuid,
    checksum char(64) NOT NULL,
    actor uuid NOT NULL REFERENCES accounts,
    token_id uuid REFERENCES integration_tokens,
    action text NOT NULL,
    decision text NOT NULL CHECK(decision IN ('PASS','FAIL','REVIEW_REQUIRED')),
    reason text NOT NULL,
    checked_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(workspace_id,api_id) REFERENCES api_registry(workspace_id,id),
    FOREIGN KEY(workspace_id,api_id,baseline) REFERENCES api_versions(workspace_id,api_id,id),
    FOREIGN KEY(workspace_id,api_id,candidate) REFERENCES api_versions(workspace_id,api_id,id)
);
CREATE INDEX release_history ON release_checks(workspace_id,api_id,checked_at DESC);

CREATE TABLE organizations (
    id uuid PRIMARY KEY,
    name varchar(80) NOT NULL CHECK (btrim(name) <> ''),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE organization_members (
    organization_id uuid NOT NULL REFERENCES organizations,
    account_id uuid NOT NULL REFERENCES accounts,
    role text NOT NULL CHECK (role IN ('ORGANIZATION_ADMIN','MEMBER')),
    PRIMARY KEY (organization_id, account_id)
);
CREATE INDEX organization_accounts ON organization_members(account_id);
CREATE TABLE workspaces (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organizations,
    name varchar(80) NOT NULL CHECK (btrim(name) <> ''),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (organization_id, id)
);
CREATE UNIQUE INDEX workspace_names ON workspaces(organization_id, lower(name));
CREATE TABLE workspace_members (
    organization_id uuid NOT NULL,
    workspace_id uuid NOT NULL,
    account_id uuid NOT NULL,
    role text NOT NULL CHECK (role IN ('WORKSPACE_ADMIN','DEVELOPER','QA_ENGINEER','VIEWER')),
    PRIMARY KEY (workspace_id, account_id),
    FOREIGN KEY (organization_id, workspace_id) REFERENCES workspaces(organization_id, id),
    FOREIGN KEY (organization_id, account_id) REFERENCES organization_members ON DELETE CASCADE
);
CREATE INDEX workspace_accounts ON workspace_members(account_id, organization_id);

CREATE VIEW workspace_access AS
SELECT w.id AS workspace_id, w.organization_id, m.account_id,
       CASE WHEN m.role='ORGANIZATION_ADMIN' THEN m.role ELSE wm.role END AS role
FROM workspaces w JOIN organization_members m USING(organization_id)
LEFT JOIN workspace_members wm ON wm.workspace_id=w.id AND wm.account_id=m.account_id
WHERE m.role='ORGANIZATION_ADMIN' OR wm.role IS NOT NULL;

CREATE TABLE invitations (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organizations,
    workspace_id uuid,
    email varchar(254) NOT NULL,
    role text NOT NULL,
    issuer uuid NOT NULL REFERENCES accounts,
    token_hash char(64) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL DEFAULT now() + interval '48 hours',
    closed_at timestamptz,
    FOREIGN KEY (organization_id, workspace_id) REFERENCES workspaces(organization_id, id),
    CHECK ((workspace_id IS NULL AND role IN ('ORGANIZATION_ADMIN','MEMBER')) OR
           (workspace_id IS NOT NULL AND role IN ('WORKSPACE_ADMIN','DEVELOPER','QA_ENGINEER','VIEWER')))
);
CREATE INDEX open_invites ON invitations(organization_id, email) WHERE closed_at IS NULL;

CREATE TABLE tenant_activity (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organizations,
    workspace_id uuid,
    actor uuid NOT NULL REFERENCES accounts,
    action varchar(48) NOT NULL,
    detail varchar(254) NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (organization_id, workspace_id) REFERENCES workspaces(organization_id, id)
);
CREATE INDEX activity_scope ON tenant_activity(organization_id, workspace_id, id DESC);

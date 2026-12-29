CREATE TABLE accounts (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(email)),
    display_name varchar(80) NOT NULL,
    password_hash text NOT NULL,
    role varchar(32) NOT NULL CHECK (role IN ('SUPER_ADMIN','ORGANIZATION_ADMIN','WORKSPACE_ADMIN','DEVELOPER','QA_ENGINEER','VIEWER')),
    active boolean NOT NULL DEFAULT false,
    activation_hash char(64) UNIQUE,
    activation_until timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE login_sessions (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz
);
CREATE INDEX session_owner ON login_sessions(account_id, created_at DESC);

CREATE TABLE refresh_tokens (
    token_hash char(64) PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES login_sessions(id),
    consumed_at timestamptz
);
CREATE UNIQUE INDEX current_token ON refresh_tokens(session_id) WHERE consumed_at IS NULL;

CREATE TABLE audit_events (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    at_time timestamptz NOT NULL DEFAULT now(),
    actor uuid REFERENCES accounts(id),
    target uuid REFERENCES accounts(id),
    action varchar(48) NOT NULL,
    correlation_id varchar(64) NOT NULL
);
CREATE INDEX audit_time ON audit_events(at_time DESC);
CREATE INDEX audit_action ON audit_events(action, at_time DESC);

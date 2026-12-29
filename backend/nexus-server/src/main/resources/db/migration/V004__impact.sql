CREATE TABLE consumers (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL REFERENCES workspaces,
    name varchar(100) NOT NULL,
    owner varchar(120) NOT NULL,
    UNIQUE (workspace_id,id)
);
CREATE UNIQUE INDEX consumer_names ON consumers (workspace_id,lower(name));

CREATE TABLE consumer_dependencies (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    api_id uuid NOT NULL,
    consumer_id uuid NOT NULL,
    kind text NOT NULL CHECK(kind IN ('API','ENDPOINT','METHOD','PARAMETER','RESPONSE_FIELD')),
    path varchar(512) NOT NULL,
    method varchar(10) NOT NULL,
    location varchar(16) NOT NULL,
    field varchar(500) NOT NULL,
    status varchar(7) NOT NULL,
    FOREIGN KEY(workspace_id,api_id) REFERENCES api_registry(workspace_id,id),
    FOREIGN KEY(workspace_id,consumer_id) REFERENCES consumers(workspace_id,id)
);
CREATE UNIQUE INDEX dependency_coordinates ON consumer_dependencies
    (workspace_id,api_id,consumer_id,kind,md5(path),method,location,md5(field),status);

CREATE TABLE comparisons (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    api_id uuid NOT NULL,
    baseline uuid NOT NULL,
    candidate uuid NOT NULL,
    actor uuid NOT NULL REFERENCES accounts,
    created_at timestamptz NOT NULL DEFAULT now(),
    report jsonb NOT NULL,
    CHECK (baseline<>candidate),
    FOREIGN KEY (workspace_id,api_id,baseline) REFERENCES api_versions(workspace_id,api_id,id),
    FOREIGN KEY (workspace_id,api_id,candidate) REFERENCES api_versions(workspace_id,api_id,id)
);
CREATE INDEX comparison_history ON comparisons(workspace_id,api_id,created_at DESC);

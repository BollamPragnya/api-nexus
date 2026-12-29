CREATE TABLE api_registry (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL REFERENCES workspaces,
    name varchar(100) NOT NULL,
    description varchar(1000) NOT NULL,
    owner varchar(120) NOT NULL,
    base_url varchar(500) NOT NULL,
    status text NOT NULL CHECK (status IN ('DRAFT','ACTIVE','DEPRECATED','RETIRED')),
    deprecated_at timestamptz,
    baseline_id uuid,
    UNIQUE (workspace_id,id)
);
CREATE UNIQUE INDEX api_names ON api_registry(workspace_id,lower(name));

CREATE TABLE api_versions (
    id uuid PRIMARY KEY,
    workspace_id uuid NOT NULL,
    api_id uuid NOT NULL,
    label varchar(64) NOT NULL,
    notes varchar(2000) NOT NULL,
    checksum char(64) NOT NULL,
    format text NOT NULL CHECK (format IN ('JSON','YAML')),
    source text NOT NULL CHECK (octet_length(source) BETWEEN 1 AND 1048576),
    uploaded_by uuid NOT NULL REFERENCES accounts,
    uploaded_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (workspace_id,api_id) REFERENCES api_registry(workspace_id,id),
    UNIQUE (workspace_id,api_id,id),
    UNIQUE (workspace_id,api_id,label)
);
ALTER TABLE api_registry ADD FOREIGN KEY(workspace_id,id,baseline_id)
    REFERENCES api_versions(workspace_id,api_id,id);

CREATE FUNCTION reject_version_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'API contract versions are immutable';
END;
$$;
CREATE TRIGGER immutable_versions BEFORE UPDATE OR DELETE ON api_versions
    FOR EACH ROW EXECUTE FUNCTION reject_version_change();

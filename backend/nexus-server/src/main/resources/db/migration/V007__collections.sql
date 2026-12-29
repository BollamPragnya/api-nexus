create table request_documents (
 workspace_id uuid not null references workspaces,
 kind text not null, name varchar(80) not null, payload jsonb not null,
 primary key(workspace_id,kind,name)
);
create table workspace_secrets (
 workspace_id uuid not null references workspaces,
 name varchar(80) not null, sealed bytea not null,
 primary key(workspace_id,name)
);
create table collection_runs (
 id uuid primary key, workspace_id uuid not null references workspaces, actor uuid not null references accounts,
 name varchar(80) not null, environment varchar(80) not null, results jsonb not null,
 started timestamptz not null default now()
);

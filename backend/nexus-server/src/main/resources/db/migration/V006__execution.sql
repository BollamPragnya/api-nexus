create table executions (
 id uuid primary key, workspace_id uuid not null references workspaces, actor uuid not null references accounts,
 method text not null, status integer not null, duration_ms bigint not null, bytes integer not null,
 error text, started timestamptz not null default now()
);
create index execution_history on executions(workspace_id,started desc);

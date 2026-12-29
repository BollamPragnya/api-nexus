create table test_suites (
 workspace_id uuid references workspaces, name varchar(80), definition jsonb not null,
 primary key(workspace_id,name)
);
create table suite_runs (
 id uuid primary key, workspace_id uuid not null references workspaces, actor uuid not null references accounts,
 name varchar(80) not null, started timestamptz not null default now(), duration_ms bigint not null,
 total int not null, passed int not null, failed int not null, skipped int not null, results jsonb not null
);
create index suite_history on suite_runs(workspace_id,started desc);

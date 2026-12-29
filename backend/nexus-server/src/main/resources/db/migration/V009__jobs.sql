create table jobs (
 id uuid primary key, workspace_id uuid not null references workspaces, actor uuid not null references accounts,
 name varchar(80) not null, definition jsonb not null, interval_seconds integer not null check(interval_seconds>=60),
 next_due timestamptz not null default now(), lease_until timestamptz, lease uuid,
 enabled boolean not null default true, failures integer not null default 0,
 unique(workspace_id,name)
);
create index jobs_due on jobs(next_due) where enabled;
create table job_runs (
 id uuid primary key, job_id uuid not null references jobs, started timestamptz not null,
 duration_ms bigint not null, status integer not null, ok boolean not null, reason text not null, attempts integer not null
);
create index job_history on job_runs(job_id,started desc);
create table notifications (
 id uuid primary key default gen_random_uuid(), workspace_id uuid not null references workspaces,
 message text not null, created timestamptz not null default now()
);
create index workspace_alerts on notifications(workspace_id,created desc);
create function release_alert() returns trigger language plpgsql as $$
begin
 if new.decision='FAIL' then
    insert into notifications(workspace_id,message) values(new.workspace_id,'Release blocked for API '||new.api_id);
 end if;
 return new;
end $$;
create trigger release_alert after insert on release_checks for each row execute function release_alert();

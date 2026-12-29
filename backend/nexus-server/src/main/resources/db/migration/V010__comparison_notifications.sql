create function comparison_alert() returns trigger language plpgsql as $$
begin
 if new.report #>> '{comparison,decision}' = 'FAIL' then
    insert into notifications(workspace_id,message)
    values(new.workspace_id,'Breaking change detected for API '||new.api_id);
 end if;
 return new;
end $$;
create trigger comparison_alert after insert on comparisons for each row execute function comparison_alert();

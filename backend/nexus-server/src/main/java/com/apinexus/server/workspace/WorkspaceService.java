package com.apinexus.server.workspace;

import com.apinexus.server.common.Failure;
import java.time.Instant;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
public class WorkspaceService {
    record Space(UUID id, String name, String role) {}
    record Member(UUID id, String displayName, String email, String role, boolean active) {}
    record Pending(UUID id, String email, String role, Instant expiresAt, String status) {}
    record Incoming(UUID id, String organization, String workspace, String sender, String role, Instant expiresAt) {}
    record Event(long id, String actor, String action, String detail, Instant occurredAt) {}
    record Destination(UUID organizationId, UUID workspaceId) {}
    record Invite(UUID organizationId, UUID workspaceId, String email, String role, UUID issuer) {}
    record Scope(UUID org, UUID workspace, UUID actor) {
        boolean organization() { return workspace == null; }
    }

    private static final Set<String> BASIC = Set.of("VIEWER", "DEVELOPER", "QA_ENGINEER");
    private final JdbcClient sql;
    WorkspaceService(JdbcClient sql) { this.sql = sql; }

    public String require(UUID org, UUID workspace, UUID actor, String... allowed) {
        Objects.requireNonNull(workspace);
        String role = access(new Scope(org, workspace, actor));
        if (allowed.length != 0 && !Set.of(allowed).contains(role)) throw denied();
        return role;
    }

    public void record(UUID org, UUID workspace, UUID actor, String action, String detail) {
        require(org, workspace, actor);
        event(new Scope(org, workspace, actor), action, detail);
    }

    private static Failure missing() { return new Failure(NOT_FOUND, "Resource unavailable"); }
    private static Failure denied() { return new Failure(FORBIDDEN, "Insufficient permission"); }
    private static Failure conflict() { return new Failure(CONFLICT, "Name or membership already exists"); }

    List<Space> organizations(UUID actor) {
        return sql.sql("""
                select o.id,o.name,m.role from organizations o join organization_members m on o.id=m.organization_id
                where m.account_id=? order by o.created_at,o.id
                """).param(actor).query(Space.class).list();
    }

    List<Space> workspaces(UUID actor, UUID org) {
        access(new Scope(org, null, actor));
        return sql.sql("""
                select w.id,w.name,a.role from workspaces w join workspace_access a on a.workspace_id=w.id
                where w.organization_id=? and a.account_id=? order by w.created_at,w.id
                """).params(org, actor).query(Space.class).list();
    }

    // Serialize changes with the parent lock, then read current grants in the same transaction.
    private String access(Scope s) {
        sql.sql("select id from organizations where id=? for update").param(s.org)
                .query(UUID.class).optional().orElseThrow(WorkspaceService::missing);
        var query = s.organization()
                ? sql.sql("select role from organization_members where organization_id=? and account_id=?")
                    .params(s.org, s.actor)
                : sql.sql("select role from workspace_access where organization_id=? and workspace_id=? and account_id=?")
                    .params(s.org, s.workspace, s.actor);
        return query.query(String.class).optional().orElseThrow(WorkspaceService::missing);
    }

    private String manage(Scope s) {
        String role = access(s);
        if (!role.equals("ORGANIZATION_ADMIN") && !role.equals("WORKSPACE_ADMIN")) throw denied();
        return role;
    }

    private void grantable(Scope s, String actorRole, String role) {
        if (s.organization()) {
            if (!Set.of("MEMBER", "ORGANIZATION_ADMIN").contains(role)) throw denied();
        } else if (!BASIC.contains(role) &&
                !(actorRole.equals("ORGANIZATION_ADMIN") && role.equals("WORKSPACE_ADMIN"))) throw denied();
    }

    private void event(Scope s, String action, String detail) {
        sql.sql("insert into tenant_activity(organization_id,workspace_id,actor,action,detail) values (?,?,?,?,?)")
                .params(s.org, s.workspace, s.actor, action, detail).update();
    }

    Space createOrganization(UUID actor, String name) {
        UUID id = UUID.randomUUID();
        sql.sql("insert into organizations(id,name) values (?,?)").params(id, name).update();
        sql.sql("insert into organization_members values (?,?,'ORGANIZATION_ADMIN')").params(id, actor).update();
        event(new Scope(id, null, actor), "ORGANIZATION_CREATED", name);
        return new Space(id, name, "ORGANIZATION_ADMIN");
    }

    Space createWorkspace(UUID actor, UUID org, String name) {
        Scope parent = new Scope(org, null, actor);
        String role = manage(parent);
        UUID id = UUID.randomUUID();
        try {
            sql.sql("insert into workspaces(id,organization_id,name) values (?,?,?)").params(id, org, name).update();
        } catch (DuplicateKeyException ex) { throw conflict(); }
        event(parent, "WORKSPACE_CREATED", name);
        event(new Scope(org, id, actor), "WORKSPACE_CREATED", name);
        return new Space(id, name, role);
    }

    Space rename(Scope s, String name) {
        String role = manage(s);
        try {
            if (s.organization()) sql.sql("update organizations set name=? where id=?").params(name, s.org).update();
            else sql.sql("update workspaces set name=? where organization_id=? and id=?")
                    .params(name, s.org, s.workspace).update();
        } catch (DuplicateKeyException ex) { throw conflict(); }
        event(s, "RENAMED", name);
        return new Space(s.organization() ? s.org : s.workspace, name, role);
    }

    List<Member> members(Scope s) {
        if (s.organization()) manage(s); else access(s);
        String source = s.organization() ? "organization_members" : "workspace_access";
        return sql.sql("select a.id,a.display_name,a.email,m.role,a.active from " + source +
                " m join accounts a on m.account_id=a.id where m.organization_id=? " +
                (s.organization() ? "" : "and m.workspace_id=? ") + "order by lower(a.display_name),a.id")
                .params(s.organization() ? new Object[]{s.org} : new Object[]{s.org, s.workspace})
                .query(Member.class).list();
    }

    List<Event> activity(Scope s, long before) {
        if (s.organization()) manage(s); else access(s);
        return sql.sql("""
                select e.id,a.display_name as actor,e.action,e.detail,e.occurred_at
                from tenant_activity e join accounts a on a.id=e.actor
                where e.organization_id=? and e.workspace_id is not distinct from ? and e.id<?
                order by e.id desc limit 30
                """).params(s.org, s.workspace, before).query(Event.class).list();
    }

    void membership(Scope s, UUID target, String role) {
        String admin = manage(s);
        if (target.equals(s.actor)) throw denied();
        String old = access(new Scope(s.org, s.workspace, target));
        grantable(s, admin, old);
        if (role != null) grantable(s, admin, role);
        String email = sql.sql("select email from accounts where id=?").param(target).query(String.class).single();
        if (s.organization()) {
            if (role == null) sql.sql("delete from organization_members where organization_id=? and account_id=?")
                    .params(s.org, target).update();
            else sql.sql("update organization_members set role=? where organization_id=? and account_id=?")
                    .params(role, s.org, target).update();
        } else {
            if (role == null) sql.sql("delete from workspace_members where organization_id=? and workspace_id=? and account_id=?")
                    .params(s.org, s.workspace, target).update();
            else sql.sql("update workspace_members set role=? where organization_id=? and workspace_id=? and account_id=?")
                    .params(role, s.org, s.workspace, target).update();
        }
        sql.sql("""
                update invitations set closed_at=now(),outcome='REVOKED' where organization_id=? and closed_at is null
                and (issuer=? or email=?) and (? or workspace_id=?)
                """).params(s.org, target, email, s.organization(), s.workspace).update();
        event(s, role == null ? "MEMBER_REMOVED" : "ROLE_CHANGED", email + (role == null ? "" : " · " + role));
    }

    List<Incoming> inbox(UUID actor) {
        return sql.sql("""
                select i.id,o.name as organization,w.name as workspace,a.display_name as sender,i.role,i.expires_at
                from invitations i join organizations o on o.id=i.organization_id
                left join workspaces w on w.organization_id=o.id and w.id=i.workspace_id
                join accounts a on a.id=i.issuer and a.active
                where i.recipient=? and i.closed_at is null and i.expires_at>now()
                order by i.expires_at,i.id
                """).param(actor).query(Incoming.class).list();
    }

    List<Pending> pending(Scope s) {
        manage(s);
        return sql.sql("""
                select id,email,role,expires_at,
                coalesce(outcome,case when expires_at<=now() then 'EXPIRED' else 'PENDING' end) as status
                from invitations where organization_id=?
                and workspace_id is not distinct from ? and (closed_at is null or outcome in ('ACCEPTED','DECLINED'))
                order by expires_at desc
                """).params(s.org, s.workspace).query(Pending.class).list();
    }

    void cancel(Scope s, UUID id) {
        String admin = manage(s);
        String role = sql.sql("""
                select role from invitations where organization_id=? and workspace_id is not distinct from ?
                and id=? and closed_at is null and expires_at>now()
                """).params(s.org, s.workspace, id).query(String.class).optional().orElseThrow(WorkspaceService::missing);
        grantable(s, admin, role);
        sql.sql("update invitations set closed_at=now(),outcome='REVOKED' where organization_id=? and workspace_id is not distinct from ? and id=?")
                .params(s.org, s.workspace, id).update();
        event(s, "INVITATION_CANCELLED", role);
    }

    UUID invite(Scope s, String email, String role) {
        grantable(s, manage(s), role);
        if (members(s).stream().anyMatch(m -> m.email.equals(email)) ||
                pending(s).stream().anyMatch(i -> i.status.equals("PENDING") && i.email.equals(email))) {
            throw new Failure(CONFLICT, "Already a member or invited");
        }
        UUID recipient = sql.sql("select id from accounts where email=? and active").param(email)
                .query(UUID.class).optional().orElseThrow(() -> new Failure(BAD_REQUEST, "Enter a registered, active account email"));
        UUID id = UUID.randomUUID();
        sql.sql("""
                insert into invitations(id,organization_id,workspace_id,email,role,issuer,recipient)
                values (?,?,?,?,?,?,?)
                """).params(id, s.org, s.workspace, email, role, s.actor, recipient).update();
        event(s, "INVITATION_CREATED", email);
        return id;
    }

    Destination respond(UUID actor, UUID id, boolean accept) {
        UUID org = sql.sql("select organization_id from invitations where id=? and recipient=?").params(id, actor)
                .query(UUID.class).optional().orElseThrow(WorkspaceService::missing);
        sql.sql("select id from organizations where id=? for update").param(org).query(UUID.class).single();
        Invite i = sql.sql("""
                select i.organization_id,i.workspace_id,i.email,i.role,i.issuer from invitations i
                join accounts a on a.id=i.recipient and a.id=? and a.active
                join accounts issuer on issuer.id=i.issuer and issuer.active
                where i.organization_id=? and i.id=? and i.closed_at is null and i.expires_at>clock_timestamp()
                """).params(actor, org, id).query(Invite.class).optional().orElseThrow(WorkspaceService::missing);
        sql.sql("update invitations set closed_at=now(),outcome=? where organization_id=? and id=?")
                .params(accept ? "ACCEPTED" : "DECLINED", org, id).update();
        if (!accept) {
            event(new Scope(org, i.workspaceId, actor), "INVITATION_DECLINED", i.role);
            return new Destination(org, i.workspaceId);
        }
        Scope issuer = new Scope(org, i.workspaceId, i.issuer);
        grantable(issuer, manage(issuer), i.role);
        if (issuer.organization()) {
            int inserted = sql.sql("insert into organization_members values (?,?,?) on conflict do nothing")
                    .params(org, actor, i.role).update();
            if (inserted == 0) throw conflict();
        } else {
            sql.sql("insert into organization_members values (?,?,'MEMBER') on conflict do nothing").params(org, actor).update();
            int inserted = sql.sql("insert into workspace_members values (?,?,?,?) on conflict do nothing")
                    .params(org, i.workspaceId, actor, i.role).update();
            if (inserted == 0) throw conflict();
        }
        event(new Scope(org, i.workspaceId, actor), "INVITATION_ACCEPTED", i.role);
        return new Destination(org, i.workspaceId);
    }
}

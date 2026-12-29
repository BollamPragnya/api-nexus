package com.apinexus.server.audit;

import java.util.*;
import com.apinexus.server.common.Failure;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final JdbcTemplate db;

    public AuditService(JdbcTemplate db) { this.db = db; }

    public void record(UUID actor, UUID target, String action) {
        db.update("insert into audit_events(actor,target,action,correlation_id) values (?,?,?,?)",
                actor, target, action, Objects.requireNonNullElse(MDC.get("correlationId"), "bootstrap"));
    }

    public static String order(int page, int size, String sort) {
        if (page < 0 || page > 100000 || size < 1 || size > 100 || !Set.of("asc","desc").contains(sort)) {
            throw new Failure(HttpStatus.BAD_REQUEST, "Invalid page, size or sort");
        }
        return sort.equals("asc") ? " ASC" : " DESC";
    }

    public record Event(long id, java.time.Instant atTime, UUID actor, UUID target, String action,
                        String correlationId) {}

    public List<Event> events(int page, int size, String sort, String action) {
        String order = order(page, size, sort);
        if (!action.matches("[A-Z_]{0,48}")) throw new Failure(HttpStatus.BAD_REQUEST, "Invalid action");
        return db.query("""
                select id,at_time,actor,target,action,correlation_id from audit_events
                where (?='' or action=?) order by id
                """ + order + " limit ? offset ?", (row, index) -> new Event(row.getLong("id"),
                row.getTimestamp("at_time").toInstant(), row.getObject("actor", UUID.class),
                row.getObject("target", UUID.class), row.getString("action"), row.getString("correlation_id")),
                action, action, size, page * size);
    }
}

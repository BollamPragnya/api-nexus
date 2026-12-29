package com.apinexus.server.security.outbound;

import com.apinexus.server.audit.AuditService;
import com.apinexus.server.common.Failure;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/admin/local-apis")
public class LocalApis {
    record Entry(UUID id, String name, String origin) {}
    record Input(@NotBlank @Size(max=80) String name, @NotBlank @Size(max=32) String origin) {}
    private final Destination policy;
    private final JdbcClient db;
    private final AuditService audit;

    LocalApis(Destination policy, JdbcClient db, AuditService audit) {
        this.policy = policy;
        this.db = db;
        this.audit = audit;
    }

    @GetMapping
    Map<String,Object> list() {
        if (!policy.development()) return Map.of("enabled", false);
        var entries = new ArrayList<Entry>();
        for (String origin : policy.configured()) entries.add(new Entry(null, "Server configuration", origin));
        entries.addAll(db.sql("select id,name,origin from trusted_local_apis order by name,id").query(Entry.class).list());
        return Map.of("enabled", true, "entries", entries);
    }

    @PostMapping
    @Transactional
    @ResponseStatus(CREATED)
    Entry add(@Valid @RequestBody Input input, @AuthenticationPrincipal Jwt user, HttpServletRequest request) {
        if (!policy.development()) throw new Failure(NOT_FOUND, "Unavailable");
        if (!Destination.local(input.origin) || java.net.URI.create(input.origin).getPort() == request.getLocalPort())
            throw new Failure(BAD_REQUEST, "Use http://localhost:port or http://127.0.0.1:port for a separate local API");
        UUID actor = UUID.fromString(user.getSubject());
        Entry entry = new Entry(UUID.randomUUID(), input.name.strip(), input.origin);
        if (policy.configured().contains(input.origin) ||
            db.sql("insert into trusted_local_apis(id,name,origin,approved_by) values (?,?,?,?) on conflict do nothing")
                .params(entry.id, entry.name, entry.origin, actor).update() == 0)
            throw new Failure(CONFLICT, "This origin is already approved");
        audit.record(actor, null, "LOCAL_API_APPROVED");
        return entry;
    }

    @DeleteMapping("/{id}")
    @Transactional
    @ResponseStatus(NO_CONTENT)
    void remove(@PathVariable UUID id, @AuthenticationPrincipal Jwt user) {
        if (!policy.development() || db.sql("delete from trusted_local_apis where id=?").param(id).update() == 0)
            throw new Failure(NOT_FOUND, "Unavailable");
        audit.record(UUID.fromString(user.getSubject()), null, "LOCAL_API_REMOVED");
    }
}

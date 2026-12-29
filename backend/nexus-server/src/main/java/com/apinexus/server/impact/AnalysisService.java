package com.apinexus.server.impact;

import com.apinexus.engine.*;
import com.apinexus.server.apiregistry.RegistryService;
import com.apinexus.server.apiregistry.RegistryService.*;
import com.apinexus.server.common.Failure;
import com.apinexus.server.impact.Impact.Dependency;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
public class AnalysisService {
    record Consumer(UUID id,String name,String owner) {}
    record Input(@NotBlank @Size(max=100) String name,@NotBlank @Size(max=120) String owner) {}
    record Mapping(@NotNull UUID consumerId,@NotBlank String kind,@NotNull @Size(max=512) String path,
                   @NotNull @Size(max=10) String method,@NotNull @Size(max=16) String location,
                   @NotNull @Size(max=500) String field,@NotNull @Size(max=7) String status) {}
    record Pair(@NotNull UUID baseline,@NotNull UUID candidate) {}
    record Report(UUID id,UUID baseline,UUID candidate,Impact result) {}
    record History(UUID id,UUID baseline,UUID candidate,Instant createdAt) {}

    private final RegistryService registry;
    private final JdbcClient db;
    private final ObjectMapper json;
    AnalysisService(RegistryService registry,JdbcClient db,ObjectMapper json) {
        this.registry=registry; this.db=db; this.json=json;
    }

    List<Consumer> consumers(Scope s) {
        registry.read(s);
        return db.sql("select id,name,owner from consumers where workspace_id=? order by lower(name)")
                .param(s.workspace()).query(Consumer.class).list();
    }

    Consumer register(Scope s,Input input) {
        registry.write(s);
        try {
            Consumer c=db.sql("insert into consumers values (?,?,?,?) returning id,name,owner")
                    .params(UUID.randomUUID(),s.workspace(),input.name.strip(),input.owner.strip()).query(Consumer.class).single();
            registry.event(s,"CONSUMER_CREATED",c.name);
            return c;
        } catch(DuplicateKeyException ex) { throw new Failure(CONFLICT,"Consumer already exists"); }
    }

    static void validate(Mapping m) {
        boolean path=m.path.startsWith("/") && !m.path.contains("?") && !m.path.contains("#");
        boolean method=path && m.method.matches("GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS|TRACE");
        boolean noField=m.location.isEmpty() && m.field.isEmpty() && m.status.isEmpty();
        boolean valid=switch(m.kind) {
            case "API" -> m.path.isEmpty() && m.method.isEmpty() && noField;
            case "ENDPOINT" -> path && m.method.isEmpty() && noField;
            case "METHOD" -> method && noField;
            case "PARAMETER" -> method && !m.field.isBlank() && m.status.isEmpty()
                    && m.location.matches("query|header|cookie|path");
            case "RESPONSE_FIELD" -> method && !m.field.isBlank() && m.location.equals("response")
                    && m.status.matches("[1-5]([0-9]{2}|XX)|default");
            default -> false;
        };
        if(!valid) throw new Failure(BAD_REQUEST,"Invalid dependency coordinates");
    }

    void add(Scope s,UUID api,Mapping m) {
        registry.write(s);
        registry.get(s,api);
        validate(m);
        String field=m.location.equals("header")?m.field.toLowerCase(Locale.ROOT):m.field;
        try {
            int n=db.sql("""
                    insert into consumer_dependencies
                    select ?,workspace_id,?,id,?,?,?,?,?,? from consumers where workspace_id=? and id=?
                    """).params(UUID.randomUUID(),api,m.kind,m.path,m.method,m.location,field,m.status,
                            s.workspace(),m.consumerId).update();
            if(n==0) throw RegistryService.missing();
            registry.event(s,"DEPENDENCY_ADDED",api+" · "+m.consumerId);
        } catch(DuplicateKeyException ex) { throw new Failure(CONFLICT,"Dependency already registered"); }
    }

    void remove(Scope s,UUID api,UUID id) {
        registry.write(s);
        if(db.sql("delete from consumer_dependencies where workspace_id=? and api_id=? and id=?")
                .params(s.workspace(),api,id).update()==0) throw RegistryService.missing();
        registry.event(s,"DEPENDENCY_REMOVED",api+" · "+id);
    }

    List<Dependency> dependencies(Scope s,UUID api) {
        registry.get(s,api);
        return db.sql("""
                select d.id,d.consumer_id,c.name,c.owner,d.kind,d.path,d.method,d.location,d.field,d.status
                from consumer_dependencies d join consumers c on c.id=d.consumer_id and c.workspace_id=d.workspace_id
                where d.workspace_id=? and d.api_id=? order by lower(c.name),d.id
                """).params(s.workspace(),api).query(Dependency.class).list();
    }

    public Impact evaluate(Scope s,UUID api,UUID baseline,Document candidate) {
        Document base=registry.document(s,api,baseline);
        RegistryService.validate(candidate);
        var comparison=new CompatibilityEngine().compare(base.bytes(),base.format(),candidate.bytes(),candidate.format());
        return Impact.analyze(comparison,dependencies(s,api));
    }

    Report compare(Scope s,UUID api,Pair pair) throws JsonProcessingException {
        registry.analyze(s);
        if(pair.baseline.equals(pair.candidate)) throw new Failure(BAD_REQUEST,"Choose two different versions");
        var result=evaluate(s,api,pair.baseline,registry.document(s,api,pair.candidate));
        UUID id=UUID.randomUUID();
        db.sql("""
                insert into comparisons(id,workspace_id,api_id,baseline,candidate,actor,report)
                values (?,?,?,?,?,?,cast(? as jsonb))
                """).params(id,s.workspace(),api,pair.baseline,pair.candidate,s.actor(),json.writeValueAsString(result)).update();
        return new Report(id,pair.baseline,pair.candidate,result);
    }

    List<History> history(Scope s,UUID api) {
        registry.get(s,api);
        return db.sql("""
                select id,baseline,candidate,created_at from comparisons where workspace_id=? and api_id=?
                order by created_at desc limit 50
                """).params(s.workspace(),api).query(History.class).list();
    }

    Report report(Scope s,UUID api,UUID id) {
        registry.get(s,api);
        return db.sql("select baseline,candidate,report from comparisons where workspace_id=? and api_id=? and id=?")
                .params(s.workspace(),api,id).query((rs,n)->{
                    try { return new Report(id,rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),
                            json.readValue(rs.getString(3),Impact.class)); }
                    catch(JsonProcessingException ex) { throw new IllegalStateException(ex); }
                }).optional().orElseThrow(RegistryService::missing);
    }
}

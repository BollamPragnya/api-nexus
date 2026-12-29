package com.apinexus.server.monitor;

import com.apinexus.server.apiregistry.*;
import com.apinexus.server.apiregistry.RegistryService.Scope;
import com.apinexus.server.collection.CollectionsApi;
import com.apinexus.server.execution.*;
import com.apinexus.server.suite.Suites;
import com.apinexus.server.common.Failure;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.*;
import java.util.*;
import java.util.concurrent.*;
import java.time.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import static org.springframework.http.HttpStatus.*;

@Service
@EnableScheduling
public class Jobs {
    public enum Kind { HEALTH, COLLECTION, SUITE, DEPRECATION }
    public record Plan(@NotBlank @Size(max=80) String name,@NotNull Kind kind,@NotBlank @Size(max=4096) String target,
                       @NotNull @Size(max=80) String environment,@Min(60) @Max(2592000) int intervalSeconds,
                       @Min(100) @Max(599) int expectedStatus,@Min(1) @Max(10000) int timeout,
                       @Min(1) @Max(10000) int latency,@Min(1) @Max(20) int threshold,@Min(0) @Max(2) int retries) {}
    record Job(UUID id,UUID org,UUID workspace,UUID actor,String definition,int failures) {}
    record Outcome(boolean ok,int status,String reason,int attempts,long elapsed) {}
    private final JdbcClient db;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final RegistryService access;
    private final Suites suites;
    private final CollectionsApi library;
    private final Executions executions;
    private final Semaphore workers=new Semaphore(2);

    Jobs(JdbcClient db,TransactionTemplate tx,ObjectMapper json,RegistryService access,Suites suites,
         CollectionsApi library,Executions executions) {
        this.db=db; this.tx=tx; this.json=json; this.access=access;
        this.suites=suites; this.library=library; this.executions=executions;
    }

    UUID create(Scope s,Plan plan) throws Exception {
        access.admin(s);
        if(plan.kind()==Kind.HEALTH && (plan.target().contains("?") || plan.target().contains("@")))
            throw new Failure(BAD_REQUEST,"Health checks require credential-free URLs without a query");
        UUID id=UUID.randomUUID();
        int count=db.sql("insert into jobs(id,workspace_id,actor,name,definition,interval_seconds) values(?,?,?,?,?::jsonb,?) on conflict do nothing")
                .params(id,s.workspace(),s.actor(),plan.name(),json.writeValueAsString(plan),plan.intervalSeconds()).update();
        if(count==0) throw new Failure(CONFLICT,"Schedule name already exists");
        return id;
    }

    @Scheduled(fixedDelay=5000)
    public void tick() {
        for(UUID id:db.sql("select id from jobs where enabled and next_due<=now() and (lease_until is null or lease_until<=now()) order by next_due limit 2")
                .query(UUID.class).list()) {
            if(!workers.tryAcquire()) return;
            Thread.startVirtualThread(()->{
                try {run(id,false);} finally {workers.release();}
            });
        }
    }

    public boolean run(UUID id,boolean manual) {
        UUID lease=UUID.randomUUID();
        int claimed=db.sql("""
                update jobs set lease=?,lease_until=now()+interval '15 minutes',
                    next_due=now()+interval_seconds*interval '1 second'
                where id=? and enabled and (lease_until is null or lease_until<=now()) and (? or next_due<=now())
                """).params(lease,id,manual).update();
        if(claimed==0) return false;
        var job=db.sql("""
                select j.id,w.organization_id as org,j.workspace_id as workspace,j.actor,j.definition::text,j.failures
                from jobs j join workspaces w on j.workspace_id=w.id where j.id=?
                """).param(id).query(Job.class).single();
        Instant start=Instant.now();
        try {
            Plan plan=json.readValue(job.definition(),Plan.class);
            Outcome outcome;
            try {
                if(!db.sql("select active from accounts where id=?").param(job.actor()).query(Boolean.class).single())
                    throw new Failure(FORBIDDEN,"Inactive owner");
                var scope=new Scope(job.org(),job.workspace(),job.actor());
                access.admin(scope);
                outcome=execute(scope,plan,start);
            } catch(Exception denied) { outcome=new Outcome(false,0,"Job unavailable",1,elapsed(start)); }
            finish(job,lease,start,plan,outcome);
            return true;
        } catch(Exception ex) {throw new IllegalStateException("Job persistence failure");}
    }

    private static long elapsed(Instant start) {return Duration.between(start,Instant.now()).toMillis();}

    private Outcome execute(Scope s,Plan p,Instant start) throws Exception {
        switch(p.kind()) {
            case SUITE -> {
                var result=suites.run(s,p.target());
                return new Outcome(result.failed()+result.skipped()==0,0,"Suite",1,elapsed(start));
            }
            case COLLECTION -> {
                var results=library.run(s,new CollectionsApi.Target(p.target(),p.environment()));
                return new Outcome(results.stream().allMatch(x->x.status()>=200 && x.status()<400),0,"Collection",1,elapsed(start));
            }
            case DEPRECATION -> {
                int count=db.sql("select count(*) from api_registry where workspace_id=? and status='DEPRECATED'")
                        .param(s.workspace()).query(Integer.class).single();
                return new Outcome(true,0,count+" deprecated APIs",1,elapsed(start));
            }
            default -> {
                for(int attempt=1;;attempt++) {
                    var r=executions.run(s,new Transport.Input("GET",p.target(),Map.of(),"text/plain","",p.timeout()));
                    boolean ok=r.status()==p.expectedStatus() && r.durationMs()<=p.latency();
                    if(ok || attempt>p.retries()) return new Outcome(ok,r.status(),r.error()!=null?r.error():
                            ok?"Healthy":"Unexpected status or latency",attempt,r.durationMs());
                }
            }
        }
    }

    private void finish(Job j,UUID lease,Instant start,Plan p,Outcome result) {
        tx.executeWithoutResult(state->{
            int consecutive=result.ok()?0:j.failures()+1;
            if(db.sql("update jobs set lease=null,lease_until=null,failures=? where id=? and lease=?")
                    .params(consecutive,j.id(),lease).update()!=1) return;
            db.sql("insert into job_runs values(?,?,?,?,?,?,?,?)").params(lease,j.id(),java.sql.Timestamp.from(start),
                    result.elapsed(),result.status(),result.ok(),result.reason(),result.attempts()).update();
            if(consecutive==p.threshold() || p.kind()==Kind.DEPRECATION && result.ok() && !result.reason().startsWith("0 "))
                db.sql("insert into notifications(workspace_id,message) values(?,?)")
                        .params(j.workspace(),p.name()+" — "+result.reason()).update();
        });
    }
}

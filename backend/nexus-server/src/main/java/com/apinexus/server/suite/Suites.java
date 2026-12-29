package com.apinexus.server.suite;

import com.apinexus.server.apiregistry.*;
import com.apinexus.server.apiregistry.RegistryService.Scope;
import com.apinexus.server.collection.CollectionsApi;
import com.apinexus.server.collection.CollectionsApi.Target;
import com.apinexus.server.assertion.Checks;
import com.apinexus.server.assertion.Checks.Rule;
import com.apinexus.server.common.Failure;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.apache.commons.csv.CSVFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@RestController
@RequestMapping("/api/v1/organizations/{org}/workspaces/{workspace}/suites")
public class Suites extends Scoped {
    public record Definition(@NotBlank @Size(max=80) String name,
            @NotNull @Pattern(regexp="smoke|functional|regression|negative|data-driven|collection") String kind,
            @NotNull @Size(max=20) List<@NotBlank @Size(max=40) String> tags,
            @NotNull @Valid Target target,@Min(0) @Max(2) int retries,
            @NotEmpty @Size(max=20) List<@Valid @NotNull Rule> assertions,
            @NotNull @Pattern(regexp="JSON|CSV") String format,@NotNull @Size(max=65536) String dataset) {}
    public record Entry(int row,String request,int attempts,Checks.Check check) {}
    public record Summary(UUID id,int total,int passed,int failed,int skipped,long durationMs,List<Entry> entries) {}
    private final CollectionsApi library;
    private final RegistryService access;
    private final JdbcClient db;
    private final ObjectMapper json;

    Suites(CollectionsApi library,RegistryService access,JdbcClient db,ObjectMapper json) {
        this.library=library; this.access=access; this.db=db; this.json=json;
    }

    List<Map<String,String>> rows(Definition d) {
        if(d.dataset().isBlank()) return List.of(Map.of());
        try {
            if(d.dataset().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>65536) throw new IllegalArgumentException();
            List<Map<String,String>> data=new ArrayList<>();
            if(d.format().equals("CSV")) {
                try(var csv=CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get()
                        .parse(new java.io.StringReader(d.dataset()))) {
                    for(var record:csv) {
                        if(!record.isConsistent() || data.size()>=40) throw new IllegalArgumentException();
                        data.add(record.toMap());
                    }
                }
            } else data=json.readValue(d.dataset(),new TypeReference<List<Map<String,String>>>(){});
            if(data.isEmpty() || data.size()>40) throw new IllegalArgumentException();
            for(var row:data) row.forEach((k,v)->{
                if(!k.matches("[A-Za-z0-9_.-]{1,80}") || v==null || v.length()>8192) throw new IllegalArgumentException();
            });
            return data;
        } catch(Exception invalid) {throw new Failure(BAD_REQUEST,"Use up to 40 JSON or CSV rows within 64 KiB");}
    }

    @PutMapping
    void save(@ModelAttribute(value="scope",binding=false) Scope s,@Valid @RequestBody Definition d) throws Exception {
        access.analyze(s);
        rows(d);
        db.sql("insert into test_suites values(?,?,?::jsonb) on conflict(workspace_id,name) do update set definition=excluded.definition")
                .params(s.workspace(),d.name(),json.writeValueAsString(d)).update();
    }

    @GetMapping
    public List<Definition> list(@ModelAttribute(value="scope",binding=false) Scope s) {
        access.analyze(s);
        return db.sql("select definition::text from test_suites where workspace_id=? order by name").param(s.workspace())
                .query(String.class).list().stream().map(data->{
                    try{return json.readValue(data,Definition.class);}
                    catch(Exception e){throw new IllegalStateException();}
                }).toList();
    }

    @PostMapping("/run")
    public Summary run(@ModelAttribute(value="scope",binding=false) Scope s,@RequestParam String name) throws Exception {
        var d=list(s).stream().filter(x->x.name().equals(name)).findFirst().orElseThrow(RegistryService::missing);
        var items=library.items(s,d.target());
        var data=rows(d);
        if(items.isEmpty() || items.size()*data.size()*(d.retries()+1)>40)
            throw new Failure(BAD_REQUEST,"Require 1 to 40 requests including retries");
        long start=System.nanoTime();
        List<Entry> entries=new ArrayList<>();
        for(int row=0;row<data.size();row++) for(int i=0;i<items.size();i++) {
            var item=items.get(i);
            int attempts=0;
            List<Checks.Check> results=List.of();
            while(attempts<=d.retries() && (System.nanoTime()-start)<120000000000L) {
                attempts++;
                var response=library.send(s,d.target(),i,data.get(row));
                results=d.assertions().stream().map(rule->Checks.evaluate(rule,response)).toList();
                if(results.stream().allMatch(c->c.outcome().equals("PASSED")) ||
                        !Set.of("GET","HEAD","OPTIONS").contains(item.request().method())) break;
            }
            if(attempts==0) results=d.assertions().stream().map(a->new Checks.Check(a.type(),a.path(),a.expected(),
                    "","SKIPPED","Run time budget exhausted")).toList();
            for(var result:results) entries.add(new Entry(row+1,item.name(),attempts,result));
        }
        int passed=(int)entries.stream().filter(e->e.check().outcome().equals("PASSED")).count();
        int failed=(int)entries.stream().filter(e->e.check().outcome().equals("FAILED")).count();
        var summary=new Summary(UUID.randomUUID(),entries.size(),passed,failed,entries.size()-passed-failed,
                (System.nanoTime()-start)/1000000,entries);
        db.sql("insert into suite_runs(id,workspace_id,actor,name,duration_ms,total,passed,failed,skipped,results) values(?,?,?,?,?,?,?,?,?,?::jsonb)")
                .params(summary.id(),s.workspace(),s.actor(),name,summary.durationMs(),summary.total(),passed,failed,
                        summary.skipped(),json.writeValueAsString(entries)).update();
        return summary;
    }

    @GetMapping("/history")
    List<Map<String,Object>> history(@ModelAttribute(value="scope",binding=false) Scope s) {
        access.analyze(s);
        return db.sql("select id,name,started,duration_ms,total,passed,failed,skipped from suite_runs where workspace_id=? order by started desc limit 100")
                .param(s.workspace()).query().listOfRows();
    }

    @GetMapping("/history/{id}")
    List<Entry> details(@ModelAttribute(value="scope",binding=false) Scope s,@PathVariable UUID id) throws Exception {
        access.analyze(s);
        String raw=db.sql("select results::text from suite_runs where workspace_id=? and id=?")
                .params(s.workspace(),id).query(String.class).optional().orElseThrow(RegistryService::missing);
        return json.readValue(raw,new TypeReference<List<Entry>>(){});
    }
}

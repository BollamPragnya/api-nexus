package com.apinexus.server.collection;

import com.apinexus.server.apiregistry.*;
import com.apinexus.server.apiregistry.RegistryService.Scope;
import com.apinexus.server.common.Failure;
import com.apinexus.server.execution.*;
import com.fasterxml.jackson.databind.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@RestController
@RequestMapping("/api/v1/organizations/{org}/workspaces/{workspace}/library")
public class CollectionsApi extends Scoped {
    public record Item(@NotBlank @Size(max=80) String name,@NotNull @Size(max=256) String folder,
                       @NotNull Map<String,String> variables,@NotNull Transport.Input request) {}
    public record Document(@Min(1) @Max(1) int version,@Pattern(regexp="collection|environment|workspace") @NotNull String kind,
                           @NotBlank @Size(max=80) String name,@NotNull Map<String,String> variables,
                           @NotNull @Size(max=40) List<@Valid @NotNull Item> items) {}
    record Secret(@NotNull @Pattern(regexp="[A-Za-z0-9_.-]{1,80}") String name,@NotBlank @Size(max=4096) String value) {}
    public record Target(@NotBlank @Size(max=80) String collection,@NotNull @Size(max=80) String environment) {}
    public record Outcome(String name,int status,long durationMs,String error) {}
    private final RegistryService access;
    private final Executions executions;
    private final Vault vault;
    private final JdbcClient db;
    private final ObjectMapper json;

    CollectionsApi(RegistryService access,Executions executions,Vault vault,JdbcClient db,ObjectMapper json) {
        this.access=access; this.executions=executions; this.vault=vault; this.db=db; this.json=json;
    }

    @GetMapping
    List<Document> list(@ModelAttribute(value="scope",binding=false) Scope s) {
        access.analyze(s);
        return db.sql("select payload::text from request_documents where workspace_id=? order by kind,name")
                .param(s.workspace()).query(String.class).list().stream().map(this::parse).toList();
    }

    private Document parse(String data) {
        try {return json.readValue(data,Document.class);}
        catch(Exception e){throw new Failure(BAD_REQUEST,"Invalid document");}
    }

    private static void require(boolean valid) {
        if(!valid) throw new Failure(BAD_REQUEST,"Check document format and use secret references for credentials");
    }

    private void validate(Map<String,String> variables) {
        variables.forEach((k,v)->require(k.matches("[A-Za-z0-9_.-]{1,80}") && v!=null && v.length()<=8192
                && !k.toLowerCase(Locale.ROOT).replaceAll("[._-]", "")
                    .matches(".*(password|token|secret|apikey|bearer|authorization|cookie).*")));
    }

    @PutMapping
    void save(@ModelAttribute(value="scope",binding=false) Scope s,@Valid @RequestBody Document doc) throws Exception {
        String payload = checked(s,doc);
        db.sql("insert into request_documents values(?,?,?,?::jsonb) on conflict(workspace_id,kind,name) do update set payload=excluded.payload")
                .params(s.workspace(),doc.kind(),doc.name(),payload).update();
    }

    private String checked(Scope s, Document doc) throws Exception {
        access.analyze(s);
        validate(doc.variables());
        if(doc.kind().equals("workspace")) require(doc.name().equals("default"));
        if(!doc.kind().equals("collection")) require(doc.items().isEmpty());
        for(var item:doc.items()) {
            validate(item.variables());
            var r=item.request();
            require(r.method()!=null && r.method().matches("GET|POST|PUT|PATCH|DELETE|OPTIONS|HEAD")
                    && r.headers()!=null && r.body()!=null && r.url()!=null && r.media()!=null
                    && r.timeout()>0 && r.timeout()<=10000 && item.folder().split("/",-1).length<=12);
            r.headers().forEach((key,value)->require(value!=null && (value.matches("(Bearer |Basic )?@secret:[A-Za-z0-9_.-]{1,80}")
                    || !key.toLowerCase(Locale.ROOT).matches(".*(authorization|cookie|key|token|secret).*"))));
        }
        String payload=json.writeValueAsString(doc);
        require(payload.length()<=1048576);
        if(payload.contains("@secret:")) {
            access.admin(s);
            for(var item:doc.items()) {
                if(item.request().headers().values().stream().anyMatch(v->v.contains("@secret:"))) {
                    // Keep destination authority independent of caller-provided variables.
                    String url=item.request().url();
                    require(url.matches("https?://[A-Za-z0-9.\\-]+(:[0-9]+)?(/.*)?"));
                }
            }
        }
        return payload;
    }

    @DeleteMapping
    void delete(@ModelAttribute(value="scope",binding=false) Scope s,@RequestParam String kind,@RequestParam String name) {
        access.analyze(s);
        db.sql("delete from request_documents where workspace_id=? and kind=? and name=?")
                .params(s.workspace(),kind,name).update();
    }

    @PutMapping("/secrets")
    void secret(@ModelAttribute(value="scope",binding=false) Scope s,@Valid @RequestBody Secret secret) {
        access.admin(s);
        vault.save(s.workspace(),secret.name(),secret.value());
        access.event(s,"SECRET_UPDATED","Updated workspace credential");
    }

    private Document load(Scope s,String kind,String name) {
        return db.sql("select payload::text from request_documents where workspace_id=? and kind=? and name=?")
                .params(s.workspace(),kind,name).query(String.class).optional().map(this::parse)
                .orElseGet(()->{
                    if(kind.equals("workspace")) return new Document(1,kind,name,Map.of(),List.of());
                    throw RegistryService.missing();
                });
    }

    public List<Item> items(Scope s,Target target) {
        access.analyze(s);
        return load(s,"collection",target.collection()).items();
    }

    public Transport.Result send(Scope s,Target target,int index,Map<String,String> row) {
        var items=items(s,target);
        if(index<0 || index>=items.size()) throw new Failure(BAD_REQUEST,"Unknown request index");
        return execute(s,items.get(index),load(s,"collection",target.collection()).variables(),target.environment(),row);
    }

    record Draft(@NotNull @Valid Document document,@NotNull @Size(max=80) String environment) {}

    @PostMapping("/send")
    Transport.Result preview(@ModelAttribute(value="scope",binding=false) Scope s,
                             @Valid @RequestBody Draft draft) throws Exception {
        var document = draft.document();
        require(document.kind().equals("collection") && document.items().size()==1);
        checked(s,document);
        Item item = document.items().getFirst();
        var result = execute(s,item,document.variables(),draft.environment(),Map.of());
        // The target might echo a credential in any response field.
        if (item.request().headers().values().stream().anyMatch(value -> value.contains("@secret:")))
            return new Transport.Result(result.status(),result.durationMs(),result.bytes(),Map.of(),"",result.error());
        return result;
    }

    private Transport.Result execute(Scope s,Item item,Map<String,String> collection,String environment,
                                     Map<String,String> row) {
        var requestVars=new HashMap<>(item.variables());
        requestVars.putAll(row);
        var vars=new Variables(load(s,"workspace","default").variables(),collection,
                environment.isBlank()?Map.of():load(s,"environment",environment).variables(),requestVars);
        var req=item.request();
        Map<String,String> headers=new HashMap<>();
        for(var entry:req.headers().entrySet()) {
            String value=entry.getValue();
            if(value.matches("(Bearer |Basic )?@secret:[A-Za-z0-9_.-]{1,80}")) {
                access.admin(s);
                String[] parts=value.split("@secret:",2);
                value=parts[0]+vault.read(s.workspace(),parts[1]);
            } else value=vars.expand(value);
            headers.put(entry.getKey(),value);
        }
        return executions.run(s,new Transport.Input(req.method(),vars.expand(req.url()),headers,
                req.media(),vars.expand(req.body()),req.timeout()));
    }

    @PostMapping("/run")
    public List<Outcome> run(@ModelAttribute(value="scope",binding=false) Scope s,@Valid @RequestBody Target target) throws Exception {
        var items=items(s,target);
        require(!items.isEmpty());
        List<Outcome> results=new ArrayList<>();
        for(int i=0;i<items.size();i++) {
            var result=send(s,target,i,Map.of());
            results.add(new Outcome(items.get(i).name(),result.status(),result.durationMs(),result.error()));
        }
        db.sql("insert into collection_runs(id,workspace_id,actor,name,environment,results) values(?,?,?,?,?,?::jsonb)")
                .params(UUID.randomUUID(),s.workspace(),s.actor(),target.collection(),target.environment(),json.writeValueAsString(results)).update();
        return results;
    }

    @GetMapping("/history")
    List<Map<String,Object>> history(@ModelAttribute(value="scope",binding=false) Scope s) {
        access.analyze(s);
        return db.sql("select name,environment,started,results::text from collection_runs where workspace_id=? order by started desc limit 50")
                .param(s.workspace()).query().listOfRows();
    }
}

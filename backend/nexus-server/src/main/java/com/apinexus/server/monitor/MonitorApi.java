package com.apinexus.server.monitor;

import com.apinexus.server.apiregistry.*;
import com.apinexus.server.apiregistry.RegistryService.Scope;
import com.apinexus.server.common.Failure;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.CONFLICT;

@RestController
@RequestMapping("/api/v1/organizations/{org}/workspaces/{workspace}/jobs")
class MonitorApi extends Scoped {
    private final Jobs jobs;
    private final RegistryService access;
    private final JdbcClient db;
    MonitorApi(Jobs jobs,RegistryService access,JdbcClient db) {
        this.jobs=jobs; this.access=access; this.db=db;
    }

    @PostMapping
    UUID create(@ModelAttribute(value="scope",binding=false) Scope s,@Valid @RequestBody Jobs.Plan plan) throws Exception {
        return jobs.create(s,plan);
    }

    @GetMapping
    List<Map<String,Object>> list(@ModelAttribute(value="scope",binding=false) Scope s) {
        access.read(s);
        return db.sql("select id,name,next_due,enabled,failures,definition::text from jobs where workspace_id=? order by name")
                .param(s.workspace()).query().listOfRows();
    }

    @GetMapping("/notifications")
    List<Map<String,Object>> notifications(@ModelAttribute(value="scope",binding=false) Scope s) {
        access.read(s);
        return db.sql("select * from notifications where workspace_id=? order by created desc limit 100")
                .param(s.workspace()).query().listOfRows();
    }

    @GetMapping("/{id}")
    List<Map<String,Object>> history(@ModelAttribute(value="scope",binding=false) Scope s,@PathVariable UUID id) {
        access.read(s);
        return db.sql("select r.* from job_runs r join jobs j on j.id=r.job_id where j.workspace_id=? and j.id=? order by started desc limit 100")
                .params(s.workspace(),id).query().listOfRows();
    }

    @PatchMapping("/{id}")
    void toggle(@ModelAttribute(value="scope",binding=false) Scope s,@PathVariable UUID id,@RequestParam boolean enabled) {
        access.admin(s);
        if(db.sql("update jobs set enabled=? where id=? and workspace_id=?").params(enabled,id,s.workspace()).update()==0)
            throw RegistryService.missing();
    }

    @PostMapping("/{id}/run")
    void run(@ModelAttribute(value="scope",binding=false) Scope s,@PathVariable UUID id) {
        access.admin(s);
        if(db.sql("select id from jobs where id=? and workspace_id=?").params(id,s.workspace())
                .query(UUID.class).optional().isEmpty()) throw RegistryService.missing();
        if(!jobs.run(id,true)) throw new Failure(CONFLICT,"Schedule is paused or already running");
    }
}

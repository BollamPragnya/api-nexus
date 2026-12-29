package com.apinexus.server.execution;

import com.apinexus.server.apiregistry.*;
import com.apinexus.server.apiregistry.RegistryService.Scope;
import com.apinexus.server.common.Failure;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;

@RestController
@RequestMapping("/api/v1/organizations/{org}/workspaces/{workspace}/executions")
public class Executions extends Scoped {
    private final Transport transport;
    private final JdbcClient db;
    private final RegistryService access;
    private final Map<UUID,Window> windows=new HashMap<>();
    private static class Window {
        int running;
        final Queue<Long> starts=new ArrayDeque<>();
    }
    Executions(Transport transport,JdbcClient db,RegistryService access) {
        this.transport=transport; this.db=db; this.access=access;
    }

    @GetMapping
    List<Map<String,Object>> history(@ModelAttribute(value="scope",binding=false) Scope s) {
        access.read(s);
        return db.sql("select * from executions where workspace_id=? order by started desc limit 50")
                .param(s.workspace()).query().listOfRows();
    }

    @PostMapping
    public Transport.Result run(@ModelAttribute(value="scope",binding=false) Scope s,@RequestBody Transport.Input input) {
        access.analyze(s);
        synchronized(windows) {
            long cutoff=System.currentTimeMillis()-60000;
            windows.values().removeIf(w->w.running==0 && w.starts.stream().allMatch(t->t<=cutoff));
            var w=windows.computeIfAbsent(s.actor(), k->new Window());
            while(!w.starts.isEmpty() && w.starts.peek()<=cutoff) w.starts.remove();
            if(w.running>=4 || w.starts.size()>=60) throw new Failure(TOO_MANY_REQUESTS,"Execution limit reached");
            w.running++;
            w.starts.add(System.currentTimeMillis());
        }
        try {
            var result=transport.send(input);
            String method=input.method()!=null && input.method().matches("GET|HEAD|POST|PUT|PATCH|DELETE|OPTIONS")
                    ?input.method():"INVALID";
            db.sql("insert into executions(id,workspace_id,actor,method,status,duration_ms,bytes,error) values(?,?,?,?,?,?,?,?)")
                    .params(UUID.randomUUID(),s.workspace(),s.actor(),method,result.status(),result.durationMs(),
                            result.bytes(),result.error()).update();
            return result;
        } finally {
            synchronized(windows) { windows.get(s.actor()).running--; }
        }
    }
}

package com.apinexus.server.impact;

import com.apinexus.server.apiregistry.*;
import com.apinexus.server.apiregistry.RegistryService.Scope;
import com.apinexus.server.impact.AnalysisService.*;
import com.apinexus.server.impact.AnalysisService.Mapping;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(RegistryController.ROOT)
class AnalysisController extends Scoped {
    private final AnalysisService service;
    AnalysisController(AnalysisService service) { this.service=service; }

    @GetMapping("/consumers")
    List<Consumer> consumers(@ModelAttribute(value="scope",binding=false) Scope s) throws Exception {
        return service.consumers(s);
    }

    @PostMapping("/consumers")
    Consumer register(@ModelAttribute(value="scope",binding=false) Scope s,
            @Valid @RequestBody Input input) throws Exception {
        return service.register(s, input);
    }

    @GetMapping("/{api}/dependencies")
    List<Impact.Dependency> dependencies(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api) throws Exception {
        return service.dependencies(s, api);
    }

    @PostMapping("/{api}/dependencies")
    void add(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api,
            @Valid @RequestBody Mapping input) throws Exception {
        service.add(s, api, input);
    }

    @DeleteMapping("/{api}/dependencies/{id}")
    void remove(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api, @PathVariable UUID id) throws Exception {
        service.remove(s, api, id);
    }

    @PostMapping("/{api}/comparisons")
    Report compare(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api,
            @Valid @RequestBody Pair input) throws Exception {
        return service.compare(s, api, input);
    }

    @GetMapping("/{api}/comparisons")
    List<History> history(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api) throws Exception {
        return service.history(s, api);
    }

    @GetMapping("/{api}/comparisons/{id}")
    Report report(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api, @PathVariable UUID id) throws Exception {
        return service.report(s, api, id);
    }
}

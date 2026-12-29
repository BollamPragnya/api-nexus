package com.apinexus.server.governance;

import com.apinexus.server.apiregistry.*;
import com.apinexus.server.apiregistry.RegistryService.Scope;
import com.apinexus.server.governance.GovernanceService.*;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(RegistryController.ROOT)
class GovernanceController extends Scoped {
    private final GovernanceService service;
    GovernanceController(GovernanceService service) { this.service=service; }

    @PostMapping("/{api}/versions/{id}/promote")
    Result approve(@ModelAttribute(value="scope",binding=false) Scope s,@PathVariable UUID api,@PathVariable UUID id) {
        // Record refusals in the service transaction before returning an HTTP conflict.
        Result result=service.approve(s,api,id);
        if (!result.decision().equals("PASS")) {
            throw new com.apinexus.server.common.Failure(org.springframework.http.HttpStatus.CONFLICT,result.reason());
        }
        return result;
    }

    @GetMapping("/{api}/tokens")
    List<Token> tokens(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api) throws Exception {
        return service.tokens(s, api);
    }

    @PostMapping("/{api}/tokens")
    Issued issue(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api,
            @Valid @RequestBody TokenInput input) throws Exception {
        return service.issue(s, api, input);
    }

    @DeleteMapping("/{api}/tokens/{id}")
    void revoke(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api, @PathVariable UUID id) throws Exception {
        service.revoke(s, api, id);
    }

    @GetMapping("/{api}/evidence")
    List<Evidence> evidence(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api) throws Exception {
        return service.evidence(s, api);
    }

    @PostMapping("/{api}/evidence")
    void record(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api,
            @Valid @RequestBody EvidenceInput input) throws Exception {
        service.record(s, api, input);
    }

    @GetMapping("/{api}/checks")
    List<Entry> checks(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api) throws Exception {
        return service.checks(s, api);
    }

    @PostMapping("/{api}/versions/{id}/check")
    Result check(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api, @PathVariable UUID id) throws Exception {
        return service.check(s, api, id);
    }
}

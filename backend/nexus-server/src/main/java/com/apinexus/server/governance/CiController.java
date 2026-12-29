package com.apinexus.server.governance;

import com.apinexus.server.apiregistry.RegistryService.Document;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
class CiController {
    private final GovernanceService service;
    CiController(GovernanceService service) { this.service=service; }

    @PostMapping("/api/v1/ci/workspaces/{workspace}/apis/{api}/check")
    GovernanceService.Result check(@PathVariable UUID workspace,@PathVariable UUID api,
            @RequestHeader(value="X-Nexus-Token",required=false) String secret,@RequestBody @Valid Document document) {
        return service.ci(workspace,api,secret,document);
    }
}

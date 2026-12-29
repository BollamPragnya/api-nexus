package com.apinexus.server.apiregistry;

import com.apinexus.engine.ContractPreview;
import com.apinexus.server.apiregistry.RegistryService.*;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(RegistryController.ROOT)
public class RegistryController extends Scoped {
    public static final String ROOT="/api/v1/organizations/{org}/workspaces/{workspace}/apis";
    private final RegistryService service;
    RegistryController(RegistryService service) { this.service=service; }

    @GetMapping("")
    List<Api> list(@ModelAttribute(value="scope",binding=false) Scope s) {
        return service.list(s);
    }

    @PostMapping("")
    @ResponseStatus(HttpStatus.CREATED)
    Api create(@ModelAttribute(value="scope",binding=false) Scope s, @Valid @RequestBody Metadata input) {
        return service.save(s,null,input);
    }

    @PatchMapping("/{api}")
    Api update(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api, @Valid @RequestBody Metadata input) {
        return service.save(s,api,input);
    }

    @PostMapping("/{api}/preview")
    ContractPreview preview(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api, @Valid @RequestBody Document input) {
        return service.preview(s,api,input);
    }

    @GetMapping("/{api}/versions")
    List<Version> history(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api) {
        return service.versions(s,api);
    }

    @PostMapping("/{api}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    Version upload(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api, @Valid @RequestBody Candidate input) {
        return service.upload(s,api,input);
    }

    @GetMapping("/{api}/versions/{id}")
    Document source(@ModelAttribute(value="scope",binding=false) Scope s, @PathVariable UUID api, @PathVariable UUID id) {
        return service.document(s,api,id);
    }

}

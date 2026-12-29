package com.apinexus.server.apiregistry;

import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import com.apinexus.server.apiregistry.RegistryService.Scope;

public abstract class Scoped {
    @ModelAttribute("scope")
    public Scope scope(@PathVariable UUID org, @PathVariable UUID workspace, @AuthenticationPrincipal Jwt jwt) {
        return new Scope(org, workspace, UUID.fromString(jwt.getSubject()));
    }
}

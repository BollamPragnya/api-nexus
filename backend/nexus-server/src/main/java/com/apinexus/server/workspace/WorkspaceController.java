package com.apinexus.server.workspace;

import com.apinexus.server.workspace.WorkspaceService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class WorkspaceController {
    private static final String ORG = "/organizations/{org}";
    private static final String SPACE = ORG + "/workspaces/{workspace}";
    private final WorkspaceService service;

    WorkspaceController(WorkspaceService service) { this.service = service; }

    record Name(@NotBlank @Size(max=80) String name) {}
    record Grant(@NotBlank @Size(max=32) String role) {}
    record Invitation(@Email @NotBlank @Size(max=254) String email, @NotBlank @Size(max=32) String role) {}
    record Receipt(UUID id) {}
    record Decision(@NotNull UUID id) {}

    private static UUID user(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }

    @GetMapping("/organizations")
    List<Space> organizations(@AuthenticationPrincipal Jwt jwt) {
        return service.organizations(user(jwt));
    }

    @PostMapping("/organizations")
    @ResponseStatus(HttpStatus.CREATED)
    Space createOrganization(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Name input) {
        return service.createOrganization(user(jwt), input.name.strip());
    }

    @GetMapping(ORG + "/workspaces")
    List<Space> workspaces(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org) {
        return service.workspaces(user(jwt), org);
    }

    @PostMapping(ORG + "/workspaces")
    @ResponseStatus(HttpStatus.CREATED)
    Space createWorkspace(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org, @Valid @RequestBody Name input) {
        return service.createWorkspace(user(jwt), org, input.name.strip());
    }

    @GetMapping("/invitations")
    List<Incoming> inbox(@AuthenticationPrincipal Jwt jwt) {
        return service.inbox(user(jwt));
    }

    @PostMapping("/invitations/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Decision input) {
        service.respond(user(jwt), input.id, false);
    }

    @PostMapping("/invitations/accept")
    Destination accept(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Decision input) {
        return service.respond(user(jwt), input.id, true);
    }

    @PatchMapping({ORG, SPACE})
    Space rename(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org,
            @PathVariable(required=false) UUID workspace, @Valid @RequestBody Name input) {
        return service.rename(new Scope(org, workspace, user(jwt)), input.name.strip());
    }

    @GetMapping({ORG + "/members", SPACE + "/members"})
    List<Member> members(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org,
            @PathVariable(required=false) UUID workspace) {
        return service.members(new Scope(org, workspace, user(jwt)));
    }

    @GetMapping({ORG + "/activity", SPACE + "/activity"})
    List<Event> activity(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org,
            @PathVariable(required=false) UUID workspace, @RequestParam(defaultValue="9223372036854775807") long before) {
        return service.activity(new Scope(org, workspace, user(jwt)), before);
    }

    @PatchMapping({ORG + "/members/{id}", SPACE + "/members/{id}"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void role(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org,
            @PathVariable(required=false) UUID workspace, @PathVariable UUID id, @Valid @RequestBody Grant input) {
        service.membership(new Scope(org, workspace, user(jwt)), id, input.role);
    }

    @DeleteMapping({ORG + "/members/{id}", SPACE + "/members/{id}"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org,
            @PathVariable(required=false) UUID workspace, @PathVariable UUID id) {
        service.membership(new Scope(org, workspace, user(jwt)), id, null);
    }

    @GetMapping({ORG + "/invitations", SPACE + "/invitations"})
    List<Pending> pending(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org,
            @PathVariable(required=false) UUID workspace) {
        return service.pending(new Scope(org, workspace, user(jwt)));
    }

    @PostMapping({ORG + "/invitations", SPACE + "/invitations"})
    Receipt invite(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org,
            @PathVariable(required=false) UUID workspace, @Valid @RequestBody Invitation input) {
        return new Receipt(service.invite(new Scope(org, workspace, user(jwt)), input.email.toLowerCase(Locale.ROOT), input.role));
    }

    @DeleteMapping({ORG + "/invitations/{id}", SPACE + "/invitations/{id}"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID org,
            @PathVariable(required=false) UUID workspace, @PathVariable UUID id) {
        service.cancel(new Scope(org, workspace, user(jwt)), id);
    }
}

package com.apinexus.server.auth;

import com.apinexus.server.audit.AuditService;
import com.apinexus.server.common.Failure;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class IdentityController {
    private final IdentityService service;
    private final AuditService audit;
    private final LoginLimiter limiter;
    @Value("${app.secure}") private boolean secure;

    IdentityController(IdentityService service, AuditService audit, LoginLimiter limiter) {
        this.service = service;
        this.audit = audit;
        this.limiter = limiter;
    }

    record Registration(@Email @NotBlank @Size(max=254) String email, @NotBlank @Size(max=80) String displayName,
                        @NotBlank @Size(min=12,max=72) String password) {}
    record Login(@Email @NotBlank @Size(max=254) String email, @NotBlank @Size(max=72) String password) {}
    record Name(@NotBlank @Size(max=80) String displayName) {}
    record Password(@NotBlank @Size(max=72) String currentPassword, @NotBlank @Size(min=12,max=72) String newPassword) {}
    record State(@NotNull Boolean active) {}
    record Access(String accessToken, UUID sessionId) {}

    @GetMapping("/auth/csrf")
    Map<String,String> csrf(CsrfToken token) { return Map.of("token", token.getToken()); }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,Boolean> register(@Valid @RequestBody Registration input) {
        service.register(input.email, input.displayName, input.password);
        return Map.of("active", true);
    }

    @PostMapping("/auth/login")
    Access login(@Valid @RequestBody Login input, HttpServletRequest request, HttpServletResponse response) {
        limiter.check(request.getRemoteAddr());
        var cookies = credentials(request);
        var active = service.browserAccounts(cookies);
        if (active.size() >= 10)
            throw new Failure(HttpStatus.CONFLICT, "Sign out of a session before adding another account");
        cookies.keySet().stream().filter(id -> active.stream().noneMatch(a -> a.sessionId().equals(id)))
                .forEach(id -> cookie(response, id, "", 0));
        return respond(service.login(input.email, input.password), response);
    }

    private static final String PREFIX = "nexus_refresh_";

    private Map<UUID,String> credentials(HttpServletRequest request) {
        Map<UUID,String> result = new TreeMap<>();
        if (request.getCookies() == null) return result;
        for (Cookie c : request.getCookies()) {
            if (!c.getName().startsWith(PREFIX)) continue;
            String key = c.getName().substring(PREFIX.length());
            if (!key.matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}") || c.getValue().length()!=43) continue;
            if (result.put(UUID.fromString(key), c.getValue()) != null || result.size()>20)
                throw new Failure(HttpStatus.BAD_REQUEST, "Invalid session cookies");
        }
        return result;
    }

    @GetMapping("/auth/accounts")
    List<IdentityService.BrowserAccount> accounts(HttpServletRequest request) {
        return service.browserAccounts(credentials(request));
    }

    @PostMapping("/auth/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logoutAll(HttpServletRequest request, HttpServletResponse response) {
        var cookies = credentials(request);
        service.logoutBrowser(cookies);
        cookies.keySet().forEach(id -> cookie(response, id, "", 0));
    }

    @PostMapping("/auth/refresh")
    Access refresh(@RequestParam UUID sessionId, HttpServletRequest request, HttpServletResponse response) {
        return respond(service.refresh(sessionId, credentials(request).get(sessionId)), response);
    }

    private Access respond(IdentityService.Tokens tokens, HttpServletResponse response) {
        if (tokens == null) throw Failure.unauthorized();
        cookie(response, tokens.sessionId(), tokens.refresh(), tokens.lifetime());
        return new Access(tokens.access(), tokens.sessionId());
    }

    private void cookie(HttpServletResponse response, UUID sid, String token, long seconds) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(PREFIX + sid, token)
                .secure(secure).httpOnly(true).sameSite("Strict").path("/api/v1/auth").maxAge(seconds).build().toString());
    }

    private static UUID owner(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Jwt jwt, HttpServletResponse response) {
        service.revoke(owner(jwt), UUID.fromString(jwt.getClaimAsString("sid")));
        cookie(response, UUID.fromString(jwt.getClaimAsString("sid")), "", 0);
    }

    @GetMapping("/me")
    IdentityService.Profile profile(@AuthenticationPrincipal Jwt jwt) { return service.profile(owner(jwt)); }

    @PatchMapping("/me")
    IdentityService.Profile rename(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Name input) {
        return service.rename(owner(jwt), input.displayName);
    }

    @PostMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void password(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Password input, HttpServletResponse response) {
        service.password(owner(jwt), input.currentPassword, input.newPassword);
        cookie(response, UUID.fromString(jwt.getClaimAsString("sid")), "", 0);
    }

    @GetMapping("/me/sessions")
    List<IdentityService.Session> sessions(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size, @RequestParam(defaultValue="desc") String sort) {
        return service.sessions(owner(jwt), page, size, sort);
    }

    @DeleteMapping("/me/sessions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) { service.revoke(owner(jwt), id); }

    @GetMapping("/admin/accounts")
    List<IdentityService.Summary> directory(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size, @RequestParam(defaultValue="desc") String sort) {
        return service.directory(owner(jwt), page, size, sort);
    }

    @PatchMapping("/admin/accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void state(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody State input) {
        service.active(owner(jwt), id, input.active);
    }

    @GetMapping("/admin/audit")
    List<AuditService.Event> events(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size,
            @RequestParam(defaultValue="desc") String sort, @RequestParam(defaultValue="") String action) {
        return audit.events(page, size, sort, action);
    }
}

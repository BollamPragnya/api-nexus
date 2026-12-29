package com.apinexus.sandbox.auth;

import com.apinexus.sandbox.config.SandboxStore;
import com.apinexus.sandbox.user.User;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class AuthController {
    record Credentials(@NotBlank @Email String email, @NotBlank String password) {}
    record Session(String accessToken, String tokenType) {}
    private final SandboxStore store;

    AuthController(SandboxStore store) {
        this.store = store;
    }

    @PostMapping("/login")
    Session login(@Valid @RequestBody Credentials credentials) {
        return new Session(store.login(credentials.email(), credentials.password()), "Bearer");
    }

    @GetMapping("/profile")
    SandboxStore.Row<User> profile(@RequestHeader(value = "Authorization", required = false) String header) {
        return store.profile(header);
    }
}

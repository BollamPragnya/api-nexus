package com.apinexus.sandbox.user;

import jakarta.validation.constraints.*;

public record User(@NotBlank @Size(max = 80) String name,
        @NotBlank @Email @Size(max = 160) String email) {}

package com.apinexus.sandbox.order;

import jakarta.validation.constraints.*;

public record Order(@NotNull @Positive Integer userId,
        @NotNull @Positive Integer productId,
        @NotNull @Min(1) @Max(1000) Integer quantity) {}

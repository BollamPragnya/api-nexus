package com.apinexus.sandbox.product;

import jakarta.validation.constraints.*;

public record Product(@NotBlank @Size(max = 80) String name,
        @NotNull @PositiveOrZero Integer priceCents) {}

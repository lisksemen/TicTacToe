package com.flamingo.engine.api.dto;

import com.flamingo.engine.domain.Symbol;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record MoveRequest(
        @NotNull Symbol symbol,
        @Min(0) @Max(2) int row,
        @Min(0) @Max(2) int col
) {}

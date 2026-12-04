package org.od.ing.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record GameCreateRequest(@NotNull UUID listId,
                                @Min(1) @Max(60) int rounds,
                                @Min(3) @Max(6) int targetCount,
                                boolean penaltyEnabled,
                                @Min(2) @Max(6) Integer maxPlayers) {
}
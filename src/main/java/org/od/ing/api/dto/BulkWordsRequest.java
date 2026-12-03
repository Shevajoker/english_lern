package org.od.ing.api.dto;

import jakarta.validation.constraints.NotBlank;

public record BulkWordsRequest(@NotBlank String text) {
}
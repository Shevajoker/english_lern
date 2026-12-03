package org.od.ing.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ListCreateRequest(@NotBlank @Size(min = 1, max = 64) String name) {
}
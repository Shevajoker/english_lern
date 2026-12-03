package org.od.ing.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record DeviceRequest(UUID deviceId,
                            @NotBlank @Size(min = 2, max = 32) String nickname) {
}
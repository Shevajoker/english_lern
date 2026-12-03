package org.od.ing.api.dto;

import java.util.UUID;

public record DeviceResponse(UUID deviceId, PlayerView player) {
}
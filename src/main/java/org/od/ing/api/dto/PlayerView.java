package org.od.ing.api.dto;

import java.util.UUID;

public record PlayerView(UUID id, String nickname, String token) {
}
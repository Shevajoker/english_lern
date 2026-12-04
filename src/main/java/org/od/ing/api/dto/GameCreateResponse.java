package org.od.ing.api.dto;

public record GameCreateResponse(String code, String joinUrl, int maxPlayers) {
}
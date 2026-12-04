package org.od.ing.api.dto;

import java.util.List;
import java.util.UUID;

public record GameView(String code, String status, int rounds, int targetCount,
                       boolean penaltyEnabled, int maxPlayers, List<PlayerSlot> players) {

    public record PlayerSlot(UUID id, String nickname, String role) {
    }
}
package org.od.ing.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class GamePlayerKey implements Serializable {

    private UUID gameId;
    private UUID playerId;

    public GamePlayerKey() {
    }

    public GamePlayerKey(UUID gameId, UUID playerId) {
        this.gameId = gameId;
        this.playerId = playerId;
    }

    public UUID getGameId() {
        return gameId;
    }

    public void setGameId(UUID gameId) {
        this.gameId = gameId;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public void setPlayerId(UUID playerId) {
        this.playerId = playerId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GamePlayerKey key)) return false;
        return Objects.equals(gameId, key.gameId) && Objects.equals(playerId, key.playerId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(gameId, playerId);
    }
}
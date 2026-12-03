package org.od.ing.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class PlayerWordStatKey implements Serializable {

    private UUID playerId;
    private UUID wordId;

    public PlayerWordStatKey() {
    }

    public PlayerWordStatKey(UUID playerId, UUID wordId) {
        this.playerId = playerId;
        this.wordId = wordId;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public void setPlayerId(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID getWordId() {
        return wordId;
    }

    public void setWordId(UUID wordId) {
        this.wordId = wordId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PlayerWordStatKey key)) return false;
        return Objects.equals(playerId, key.playerId) && Objects.equals(wordId, key.wordId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(playerId, wordId);
    }
}
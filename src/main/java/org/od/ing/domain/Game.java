package org.od.ing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "game")
@Getter
@Setter
@NoArgsConstructor
public class Game {

    public enum Status { WAITING, PLAYING, FINISHED, CANCELLED }

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "code", nullable = false, unique = true)
    private String code;

    @Column(name = "host_player_id", nullable = false)
    private UUID hostPlayerId;

    @Column(name = "list_id", nullable = false)
    private UUID listId;

    @Column(name = "rounds", nullable = false)
    private int rounds;

    @Column(name = "target_count", nullable = false)
    private int targetCount;

    @Column(name = "penalty_enabled", nullable = false)
    private boolean penaltyEnabled;

    @Column(name = "max_players", nullable = false)
    private int maxPlayers;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
}
package org.od.ing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "game_player")
@IdClass(GamePlayerKey.class)
@Getter
@Setter
@NoArgsConstructor
public class GamePlayer {

    public static final String ROLE_HOST = "HOST";
    public static final String ROLE_GUEST = "GUEST";

    @Id
    @Column(name = "game_id")
    private UUID gameId;

    @Id
    @Column(name = "player_id")
    private UUID playerId;

    @Column(name = "role", nullable = false)
    private String role;

    @Column(name = "score", nullable = false)
    private int score;
}
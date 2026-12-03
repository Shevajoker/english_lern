package org.od.ing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "round")
@Getter
@Setter
@NoArgsConstructor
public class Round {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "game_id", nullable = false)
    private UUID gameId;

    @Column(name = "index", nullable = false)
    private int index;

    @Column(name = "word_id", nullable = false)
    private UUID wordId;

    @Column(name = "correct_target_id", nullable = false)
    private long correctTargetId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "targets_snapshot", nullable = false, columnDefinition = "jsonb")
    private String targetsSnapshot;

    @Column(name = "t_reveal")
    private Instant tReveal;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "winner_player_id")
    private UUID winnerPlayerId;

    @Column(name = "winner_eff_ms")
    private Integer winnerEffMs;
}
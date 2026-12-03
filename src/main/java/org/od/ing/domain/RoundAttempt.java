package org.od.ing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "round_attempt")
@Getter
@Setter
@NoArgsConstructor
public class RoundAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "round_id", nullable = false)
    private UUID roundId;

    @Column(name = "player_id", nullable = false)
    private UUID playerId;

    @Column(name = "target_id", nullable = false)
    private long targetId;

    @Column(name = "server_receive_at", nullable = false)
    private Instant serverReceiveAt;

    @Column(name = "eff_ms")
    private Integer effMs;

    @Column(name = "correct", nullable = false)
    private boolean correct;
}
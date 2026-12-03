package org.od.ing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "player_word_stat")
@IdClass(PlayerWordStatKey.class)
@Getter
@Setter
@NoArgsConstructor
public class PlayerWordStat {

    @Id
    @Column(name = "player_id")
    private UUID playerId;

    @Id
    @Column(name = "word_id")
    private UUID wordId;

    @Column(name = "errors", nullable = false)
    private int errors;

    @Column(name = "times_seen", nullable = false)
    private int timesSeen;

    @Column(name = "last_seen")
    private Instant lastSeen;
}
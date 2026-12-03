package org.od.ing.game;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ScoreResolverTest {

    private final UUID p1 = UUID.randomUUID();
    private final UUID p2 = UUID.randomUUID();

    @Test
    void effSubtractsHalfRtt() {
        long eff = ScoreResolver.eff(10_000, 400, 0);
        assertThat(eff).isEqualTo(9_800);
    }

    @Test
    void effIsClampedToRevealLowerBound() {
        long eff = ScoreResolver.eff(10_000, 100_000, 9_500);
        assertThat(eff).isEqualTo(9_500);
    }

    @Test
    void effIsClampedToReceiveUpperBound() {
        long eff = ScoreResolver.eff(10_000, -500, 0);
        assertThat(eff).isEqualTo(10_000);
    }

    @Test
    void zeroRttMeansEffEqualsReceive() {
        assertThat(ScoreResolver.eff(777, 0, 0)).isEqualTo(777);
    }

    @Test
    void higherScoreWinsRegardlessOfReactions() {
        ScoreResolver.RankedWinner winner = ScoreResolver.rank(
                Map.of(p1, 2, p2, 1),
                Map.of(p1, List.of(9_000L, 8_000L), p2, List.of(100L)));
        assertThat(winner.playerId()).isEqualTo(p1);
    }

    @Test
    void equalScoreBrokenByLowerReactionSum() {
        ScoreResolver.RankedWinner winner = ScoreResolver.rank(
                Map.of(p1, 1, p2, 1),
                Map.of(p1, List.of(1_000L), p2, List.of(900L)));
        assertThat(winner.playerId()).isEqualTo(p2);
        assertThat(winner.totalReactionMs()).isEqualTo(900L);
    }

    @Test
    void perfectlyEqualRankingIsNull() {
        ScoreResolver.RankedWinner winner = ScoreResolver.rank(
                Map.of(p1, 1, p2, 1),
                Map.of(p1, List.of(500L), p2, List.of(500L)));
        assertThat(winner).isNull();
    }
}
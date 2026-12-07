package org.od.ing.game;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RoundEngineTest {

    private final UUID p1 = UUID.randomUUID();
    private final UUID p2 = UUID.randomUUID();

    private static class RecordingListener implements RoundEngine.Listener {
        final List<String> events = new ArrayList<>();
        RoundEngine.RoundResult lastResult;
        RoundEngine.GameOverResult gameOver;
        UUID penaltyPlayer;
        long penaltyUntil;
        int prepares;
        int reveals;

        @Override
        public void onRoundPrepare(int round, long serverTime, long revealIn,
                                   List<TargetGenerator.Target> targets) {
            prepares++;
            events.add("prepare:" + round);
        }

        @Override
        public void onRoundReveal(int round, String word) {
            reveals++;
            events.add("reveal:" + round);
        }

        @Override
        public void onPenalty(UUID playerId, long until) {
            penaltyPlayer = playerId;
            penaltyUntil = until;
            events.add("penalty");
        }

        @Override
        public void onRoundResult(RoundEngine.RoundResult result) {
            lastResult = result;
            events.add("result:" + result.round());
        }

        @Override
        public void onGameOver(RoundEngine.GameOverResult result) {
            gameOver = result;
            events.add("gameover");
        }
    }

    private static class FakeSource implements RoundContentSource {
        private final List<RoundContentSource.RoundContent> contents;

        FakeSource(List<RoundContentSource.RoundContent> contents) {
            this.contents = contents;
        }

        @Override
        public java.util.Optional<RoundContentSource.RoundContent> nextRound(int round) {
            int index = round - 1;
            if (index < 0 || index >= contents.size()) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(contents.get(index));
        }
    }

    private static RoundContentSource.RoundContent content(int round, String en, String ru, String otherRu) {
        UUID wordId = UUID.randomUUID();
        List<TargetGenerator.Target> targets = List.of(
                new TargetGenerator.Target(1, ru, wordId),
                new TargetGenerator.Target(2, otherRu, UUID.randomUUID()));
        return new RoundContentSource.RoundContent(round,
                new RoundContentSource.WordData(wordId, en, ru), targets, 1);
    }

    private RoundEngine engine(ManualScheduler scheduler, RoundContentSource source,
                               RecordingListener listener, boolean penalty) {
        return new RoundEngine(scheduler, source, listener, List.of(p1, p2), 2, penalty);
    }

    private void toFight(ManualScheduler scheduler) {
        scheduler.advance(GameTiming.ANNOUNCE_MS + GameTiming.COUNTDOWN_MS);
    }

    @Test
    void fullLifecycleThroughAllPhases() {
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = engine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"),
                        content(2, "dog", "собака", "кот"))), listener, true);

        engine.start();
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.ANNOUNCE);
        assertThat(listener.events).containsExactly("prepare:1");

        scheduler.advance(GameTiming.ANNOUNCE_MS - 1);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.ANNOUNCE);
        scheduler.advance(1);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.COUNTDOWN);

        scheduler.advance(GameTiming.COUNTDOWN_MS - 1);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.COUNTDOWN);
        scheduler.advance(1);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.FIGHT);
        assertThat(listener.events).containsExactly("prepare:1", "reveal:1");

        engine.shoot(p1, 1, 1, scheduler.now(), 200);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.RESOLVED);
        assertThat(listener.lastResult.winnerId()).isEqualTo(p1);
        assertThat(listener.lastResult.score()).containsEntry(p1, 1).containsEntry(p2, 0);
        assertThat(listener.lastResult.reactionMs()).isNotNull();

        engine.nextRound();
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.ANNOUNCE);
        assertThat(engine.currentRound()).isEqualTo(2);

        toFight(scheduler);
        scheduler.advance(GameTiming.FIGHT_MS);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.RESOLVED);
        assertThat(listener.lastResult.winnerId()).isNull();
        assertThat(listener.lastResult.round()).isEqualTo(2);

        engine.nextRound();
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.GAME_OVER);
        assertThat(listener.gameOver).isNotNull();
        assertThat(listener.gameOver.winnerId()).isEqualTo(p1);
        assertThat(listener.gameOver.misses()).hasSize(1);
        assertThat(listener.gameOver.misses().get(0).round()).isEqualTo(2);
        assertThat(listener.gameOver.finalScores()).containsEntry(p1, 1).containsEntry(p2, 0);
    }

    @Test
    void drawByTimeoutGivesNoPoints() {
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = engine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"))), listener, true);

        engine.start();
        toFight(scheduler);
        scheduler.advance(GameTiming.FIGHT_MS);

        assertThat(listener.lastResult).isNotNull();
        assertThat(listener.lastResult.winnerId()).isNull();
        assertThat(listener.lastResult.reactionMs()).isNull();
        assertThat(listener.lastResult.score()).containsEntry(p1, 0).containsEntry(p2, 0);
        assertThat(listener.lastResult.attempts()).isEmpty();
    }

    @Test
    void tapsOutsideFightPhaseAreIgnored() {
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = engine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"))), listener, true);

        engine.shoot(p1, 1, 1, scheduler.now(), 0);
        engine.start();
        engine.shoot(p1, 1, 1, scheduler.now(), 0);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.ANNOUNCE);

        scheduler.advance(GameTiming.ANNOUNCE_MS);
        engine.shoot(p1, 1, 1, scheduler.now(), 0);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.COUNTDOWN);

        toFight(scheduler);
        engine.shoot(p1, 99, 1, scheduler.now(), 0);
        engine.shoot(p1, 2, 1, scheduler.now(), 0);
        assertThat(listener.lastResult).isNull();

        engine.shoot(p1, 1, 1, scheduler.now(), 0);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);
        assertThat(listener.lastResult.attempts()).hasSize(1);
        assertThat(listener.lastResult.winnerId()).isEqualTo(p1);

        engine.shoot(p1, 1, 2, scheduler.now(), 0);
        assertThat(listener.lastResult.attempts()).hasSize(1);
        assertThat(listener.penaltyPlayer).isNull();
    }

    @Test
    void wrongTapAppliesPenaltyAndBlocksTaps() {
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = engine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"))), listener, true);

        engine.start();
        toFight(scheduler);

        engine.shoot(p2, 1, 2, scheduler.now(), 100);
        assertThat(listener.penaltyPlayer).isEqualTo(p2);
        assertThat(listener.penaltyUntil).isEqualTo(scheduler.now() + GameTiming.PENALTY_MS);
        assertThat(listener.lastResult).isNull();

        engine.shoot(p2, 1, 2, scheduler.now(), 100);
        engine.shoot(p2, 1, 1, scheduler.now(), 100);
        assertThat(listener.lastResult).isNull();

        scheduler.advance(GameTiming.PENALTY_MS + 1);
        engine.shoot(p1, 1, 1, scheduler.now(), 100);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);
        assertThat(listener.lastResult.attempts()).hasSize(2);
        assertThat(listener.lastResult.winnerId()).isEqualTo(p1);
    }

    @Test
    void penaltyDisabledAllowsImmediateRetries() {
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = engine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"))), listener, false);

        engine.start();
        toFight(scheduler);

        engine.shoot(p2, 1, 2, scheduler.now(), 100);
        assertThat(listener.penaltyPlayer).isNull();
        engine.shoot(p2, 1, 1, scheduler.now(), 100);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);
        assertThat(listener.lastResult.winnerId()).isEqualTo(p2);
        assertThat(listener.lastResult.attempts()).hasSize(2);
    }

    @Test
    void lateTapAfterResolutionIsDropped() {
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = engine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"))), listener, true);

        engine.start();
        toFight(scheduler);
        engine.shoot(p1, 1, 1, scheduler.now(), 100);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);
        int attemptsAfterClose = listener.lastResult.attempts().size();

        engine.shoot(p2, 1, 1, scheduler.now(), 100);
        assertThat(listener.lastResult.attempts()).hasSize(attemptsAfterClose);
        assertThat(listener.lastResult.winnerId()).isEqualTo(p1);
    }

    @Test
    void effectiveTimeIsClampedToReveal() {
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = engine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"))), listener, true);

        engine.start();
        long prepareTime = scheduler.now();
        toFight(scheduler);
        long tReveal = prepareTime + GameTiming.ANNOUNCE_MS + GameTiming.COUNTDOWN_MS;

        engine.shoot(p1, 1, 1, scheduler.now(), 1_000_000);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);

        assertThat(listener.lastResult.reactionMs()).isZero();
        assertThat(listener.lastResult.reactionMs()).isLessThanOrEqualTo(GameTiming.FIGHT_MS);
    }

    @Test
    void lowerReactionWinsFinalRankingOnEqualScores() {
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = engine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"),
                        content(2, "dog", "собака", "кот"))), listener, true);

        engine.start();
        toFight(scheduler);
        engine.shoot(p2, 1, 1, scheduler.now(), 0);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);
        engine.nextRound();

        toFight(scheduler);
        scheduler.advance(700);
        engine.shoot(p1, 2, 1, scheduler.now(), 0);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);
        engine.nextRound();

        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.GAME_OVER);
        assertThat(listener.gameOver.finalScores()).containsEntry(p1, 1).containsEntry(p2, 1);
        assertThat(listener.gameOver.winnerId()).isNotNull();
        assertThat(listener.gameOver.avgReactionMs()).isNotNull();
    }

    @Test
    void staleFightTimeoutDoesNotKillNextRound() {
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = engine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"),
                        content(2, "dog", "собака", "кот"))), listener, true);

        engine.start();
        long round1Start = scheduler.now();
        toFight(scheduler);
        engine.shoot(p1, 1, 1, scheduler.now(), 0);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.RESOLVED);
        assertThat(listener.lastResult.round()).isEqualTo(1);

        engine.nextRound();
        long round2Start = scheduler.now();
        toFight(scheduler);
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.FIGHT);

        // таймаут раунда 1 (round1Start + 18800) срабатывает во время боя раунда 2 —
        // до фикса он закрывал раунд 2 с пустыми попытками
        long staleTimeoutAt = round1Start
                + GameTiming.ANNOUNCE_MS + GameTiming.COUNTDOWN_MS + GameTiming.FIGHT_MS;
        scheduler.advance(staleTimeoutAt - scheduler.now());
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.FIGHT);
        assertThat(listener.lastResult.round()).isEqualTo(1);

        // штатный таймаут раунда 2 закрывает его вовремя
        long round2TimeoutAt = round2Start
                + GameTiming.ANNOUNCE_MS + GameTiming.COUNTDOWN_MS + GameTiming.FIGHT_MS;
        scheduler.advance(round2TimeoutAt - scheduler.now());
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.RESOLVED);
        assertThat(listener.lastResult.round()).isEqualTo(2);
        assertThat(listener.lastResult.winnerId()).isNull();
    }

    @Test
    void threePlayerRoundWinnerByEffectiveReactionAndStandings() {
        UUID p3 = UUID.randomUUID();
        ManualScheduler scheduler = new ManualScheduler();
        RecordingListener listener = new RecordingListener();
        RoundEngine engine = new RoundEngine(scheduler,
                new FakeSource(List.of(content(1, "cat", "кот", "собака"))), listener,
                List.of(p1, p2, p3), 1, true);

        engine.start();
        toFight(scheduler);
        scheduler.advance(20);
        engine.shoot(p1, 1, 1, scheduler.now(), 0);
        scheduler.advance(70);
        engine.shoot(p2, 1, 1, scheduler.now(), 600);
        engine.shoot(p3, 1, 2, scheduler.now(), 0);
        scheduler.advance(GameTiming.CLOSE_GRACE_MS);

        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.RESOLVED);
        assertThat(listener.lastResult.attempts()).hasSize(3);
        assertThat(listener.lastResult.winnerId()).isEqualTo(p2);
        assertThat(listener.lastResult.reactionMs()).isZero();
        assertThat(listener.lastResult.score())
                .containsEntry(p1, 0)
                .containsEntry(p2, 1)
                .containsEntry(p3, 0);

        engine.nextRound();
        assertThat(engine.phase()).isEqualTo(RoundEngine.Phase.GAME_OVER);
        assertThat(listener.gameOver.winnerId()).isEqualTo(p2);
        assertThat(listener.gameOver.standings()).hasSize(3);
        assertThat(listener.gameOver.standings().get(0).playerId()).isEqualTo(p2);
        assertThat(listener.gameOver.standings().get(0).score()).isEqualTo(1);
        assertThat(listener.gameOver.standings().get(0).reactionMsSum()).isZero();
        assertThat(listener.gameOver.finalScores())
                .containsEntry(p1, 0)
                .containsEntry(p2, 1)
                .containsEntry(p3, 0);
    }
}
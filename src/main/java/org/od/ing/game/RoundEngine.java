package org.od.ing.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class RoundEngine {

    public enum Phase { IDLE, ANNOUNCE, COUNTDOWN, FIGHT, RESOLVED, GAME_OVER }

    public interface Listener {
        void onRoundPrepare(int round, long serverTime, long revealIn,
                            List<TargetGenerator.Target> targets);

        void onRoundReveal(int round, String word);

        void onPenalty(UUID playerId, long until);

        void onRoundResult(RoundResult result);

        void onGameOver(GameOverResult result);
    }

    public record Attempt(UUID playerId, long targetId, long effMs, boolean correct,
                      long serverReceiveAt) {
    }

    public record RoundResult(int round, UUID wordId, long correctTargetId,
                              List<TargetGenerator.Target> targets, UUID winnerId, Long reactionMs,
                              List<Attempt> attempts, Map<UUID, Integer> score) {
    }

    public record MissedRound(int round, String en) {
    }

    public record ReviewWord(String en, String ru) {
    }

    public record Standing(UUID playerId, int score, long reactionMsSum) {
    }

    public record GameOverResult(UUID winnerId, Long avgReactionMs, List<MissedRound> misses,
                                 List<ReviewWord> reviewWords, Map<UUID, Integer> finalScores,
                                 List<Standing> standings) {
    }

    private record PlayedRound(int round, UUID wordId, String en, String ru, UUID winnerId,
                               Long reactionMs, List<Attempt> attempts) {
    }

    private final GameScheduler scheduler;
    private final RoundContentSource source;
    private final Listener listener;
    private final List<UUID> playerIds;
    private final int totalRounds;
    private final boolean penaltyEnabled;

    private Phase phase = Phase.IDLE;
    private int currentRound;
    private RoundContentSource.RoundContent content;
    private long tReveal;
    private boolean closing;
    private final List<GameScheduler.Cancellable> roundTimers = new ArrayList<>();
    private final Map<UUID, Long> penaltyUntil = new HashMap<>();
    private final Map<UUID, Integer> scores = new LinkedHashMap<>();
    private final List<Attempt> currentAttempts = new ArrayList<>();
    private final List<PlayedRound> played = new ArrayList<>();

    public RoundEngine(GameScheduler scheduler, RoundContentSource source, Listener listener,
                       List<UUID> playerIds, int totalRounds, boolean penaltyEnabled) {
        this.scheduler = scheduler;
        this.source = source;
        this.listener = listener;
        this.playerIds = List.copyOf(playerIds);
        this.totalRounds = totalRounds;
        this.penaltyEnabled = penaltyEnabled;
        for (UUID id : this.playerIds) {
            scores.put(id, 0);
        }
    }

    public Phase phase() {
        return phase;
    }

    public int currentRound() {
        return currentRound;
    }

    public void start() {
        nextRound();
    }

    public void shoot(UUID playerId, int round, long targetId, long serverReceiveAt, long rttMs) {
        if (phase != Phase.FIGHT || content == null || round != currentRound) {
            return;
        }
        if (!scores.containsKey(playerId)) {
            return;
        }
        Long until = penaltyUntil.get(playerId);
        if (until != null && until > serverReceiveAt) {
            return;
        }
        boolean correct = targetId == content.correctTargetId();
        long reaction = ScoreResolver.eff(serverReceiveAt, rttMs, tReveal) - tReveal;
        currentAttempts.add(new Attempt(playerId, targetId, reaction, correct, serverReceiveAt));
        if (!correct) {
            if (penaltyEnabled) {
                long penaltyUntilAt = serverReceiveAt + GameTiming.PENALTY_MS;
                penaltyUntil.put(playerId, penaltyUntilAt);
                listener.onPenalty(playerId, penaltyUntilAt);
            }
            return;
        }
        if (!closing) {
            closing = true;
            scheduler.schedule(this::resolveRound, GameTiming.CLOSE_GRACE_MS);
        }
    }

    public void nextRound() {
        if (phase == Phase.GAME_OVER) {
            return;
        }
        currentRound++;
        if (currentRound > totalRounds) {
            finishGame();
            return;
        }
        var maybe = source.nextRound(currentRound);
        if (maybe.isEmpty()) {
            finishGame();
            return;
        }
        content = maybe.get();
        currentAttempts.clear();
        penaltyUntil.clear();
        closing = false;
        cancelRoundTimers();
        phase = Phase.ANNOUNCE;
        long now = scheduler.now();
        final int round = currentRound;
        tReveal = now + GameTiming.ANNOUNCE_MS + GameTiming.COUNTDOWN_MS;
        listener.onRoundPrepare(round, now, GameTiming.COUNTDOWN_MS, content.targets());
        roundTimers.add(scheduler.schedule(() -> {
            if (round != currentRound || phase != Phase.ANNOUNCE) {
                return;
            }
            phase = Phase.COUNTDOWN;
        }, GameTiming.ANNOUNCE_MS));
        roundTimers.add(scheduler.schedule(() -> {
            if (round != currentRound) {
                return;
            }
            if (phase == Phase.COUNTDOWN || phase == Phase.ANNOUNCE) {
                phase = Phase.FIGHT;
                listener.onRoundReveal(round, content.word().en());
            }
        }, GameTiming.ANNOUNCE_MS + GameTiming.COUNTDOWN_MS));
        roundTimers.add(scheduler.schedule(() -> {
            if (round != currentRound || phase != Phase.FIGHT) {
                return;
            }
            resolveRound();
        }, GameTiming.ANNOUNCE_MS + GameTiming.COUNTDOWN_MS + GameTiming.FIGHT_MS));
    }

    private void cancelRoundTimers() {
        for (GameScheduler.Cancellable timer : roundTimers) {
            timer.cancel();
        }
        roundTimers.clear();
    }

    private void resolveRound() {
        if (phase != Phase.FIGHT) {
            return;
        }
        cancelRoundTimers();
        phase = Phase.RESOLVED;
        List<Attempt> correct = currentAttempts.stream()
                .filter(Attempt::correct)
                .sorted(Comparator.comparingLong(Attempt::effMs))
                .toList();
        UUID winner = null;
        Long reactionMs = null;
        if (!correct.isEmpty()) {
            winner = correct.get(0).playerId();
            reactionMs = correct.get(0).effMs();
            scores.merge(winner, 1, Integer::sum);
        }
        RoundResult result = new RoundResult(currentRound, content.word().wordId(),
                content.correctTargetId(), content.targets(), winner, reactionMs,
                List.copyOf(currentAttempts), Map.copyOf(scores));
        played.add(new PlayedRound(currentRound, content.word().wordId(), content.word().en(),
                content.word().ru(), winner, reactionMs, List.copyOf(currentAttempts)));
        listener.onRoundResult(result);
    }

    public void forceGameOver(UUID technicalWinner) {
        if (phase == Phase.GAME_OVER) {
            return;
        }
        cancelRoundTimers();
        phase = Phase.GAME_OVER;
        listener.onGameOver(buildGameOver(technicalWinner));
    }

    private void finishGame() {
        if (phase == Phase.GAME_OVER) {
            return;
        }
        phase = Phase.GAME_OVER;
        listener.onGameOver(buildGameOver(null));
    }

    private GameOverResult buildGameOver(UUID forcedWinner) {
        Map<UUID, List<Long>> reactions = new HashMap<>();
        for (UUID id : playerIds) {
            reactions.put(id, new ArrayList<>());
        }
        for (PlayedRound round : played) {
            if (round.winnerId() != null && round.reactionMs() != null) {
                reactions.get(round.winnerId()).add(round.reactionMs());
            }
        }
        ScoreResolver.RankedWinner ranked = ScoreResolver.rank(scores, reactions);
        UUID winnerId = forcedWinner != null ? forcedWinner
                : (ranked == null ? null : ranked.playerId());
        Long avg = null;
        if (winnerId != null) {
            List<Long> winnerReactions = reactions.get(winnerId);
            if (!winnerReactions.isEmpty()) {
                avg = winnerReactions.stream().mapToLong(Long::longValue).sum() / winnerReactions.size();
            }
        }
        List<MissedRound> misses = played.stream()
                .filter(r -> r.winnerId() == null)
                .map(r -> new MissedRound(r.round(), r.en()))
                .toList();
        Map<String, ReviewWord> review = new LinkedHashMap<>();
        for (PlayedRound round : played) {
            boolean interesting = round.winnerId() == null
                    || round.attempts().stream().anyMatch(a -> !a.correct());
            if (interesting) {
                review.putIfAbsent(round.en(), new ReviewWord(round.en(), round.ru()));
            }
        }
        List<UUID> ordered = ScoreResolver.order(scores, reactions);
        List<Standing> standings = new ArrayList<>();
        for (UUID id : ordered) {
            standings.add(new Standing(id, scores.getOrDefault(id, 0),
                    ScoreResolver.reactionSum(id, reactions)));
        }
        return new GameOverResult(winnerId, avg, misses,
                List.copyOf(review.values()), Map.copyOf(scores), List.copyOf(standings));
    }

    public Map<UUID, Integer> scores() {
        return Map.copyOf(scores);
    }

    public List<PlayedRoundSnapshot> playedRounds() {
        List<PlayedRoundSnapshot> out = new ArrayList<>();
        for (PlayedRound round : played) {
            out.add(new PlayedRoundSnapshot(round.round(), round.wordId(), round.en(), round.ru(),
                    round.winnerId(), round.reactionMs(), round.attempts()));
        }
        return out;
    }

    public record PlayedRoundSnapshot(int round, UUID wordId, String en, String ru, UUID winnerId,
                                      Long reactionMs, List<Attempt> attempts) {
    }
}
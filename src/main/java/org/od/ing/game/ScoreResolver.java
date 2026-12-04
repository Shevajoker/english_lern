package org.od.ing.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ScoreResolver {

    public record RankedWinner(UUID playerId, long totalReactionMs) {
    }

    public static long eff(long serverReceiveAt, long rttMs, long tReveal) {
        long raw = serverReceiveAt - rttMs / 2;
        return Math.max(tReveal, Math.min(serverReceiveAt, raw));
    }

    public static UUID winnerByReaction(List<UUID> candidates,
                                        Map<UUID, List<Long>> reactionsByPlayer) {
        UUID best = null;
        long bestSum = Long.MAX_VALUE;
        for (UUID candidate : candidates) {
            long sum = reactionsByPlayer.getOrDefault(candidate, List.of()).stream()
                    .mapToLong(Long::longValue).sum();
            if (sum < bestSum) {
                bestSum = sum;
                best = candidate;
            }
        }
        return best;
    }

    public static List<UUID> order(Map<UUID, Integer> scores, Map<UUID, List<Long>> reactions) {
        List<UUID> ordered = new ArrayList<>(scores.keySet());
        ordered.sort(Comparator
                .comparingInt((UUID id) -> scores.getOrDefault(id, 0)).reversed()
                .thenComparingLong(id -> reactions.getOrDefault(id, List.of()).stream()
                        .mapToLong(Long::longValue).sum()));
        return ordered;
    }

    public static long reactionSum(UUID playerId, Map<UUID, List<Long>> reactions) {
        return reactions.getOrDefault(playerId, List.of()).stream()
                .mapToLong(Long::longValue).sum();
    }

    public static RankedWinner rank(Map<UUID, Integer> scores, Map<UUID, List<Long>> reactions) {
        List<UUID> ordered = order(scores, reactions);
        UUID first = ordered.isEmpty() ? null : ordered.get(0);
        if (first == null) {
            return null;
        }
        if (ordered.size() > 1) {
            UUID second = ordered.get(1);
            int firstScore = scores.getOrDefault(first, 0);
            int secondScore = scores.getOrDefault(second, 0);
            long firstSum = reactions.getOrDefault(first, List.of()).stream().mapToLong(Long::longValue).sum();
            long secondSum = reactions.getOrDefault(second, List.of()).stream().mapToLong(Long::longValue).sum();
            if (firstScore == secondScore && firstSum == secondSum) {
                return null;
            }
        }
        return new RankedWinner(first, reactions.getOrDefault(first, List.of()).stream()
                .mapToLong(Long::longValue).sum());
    }
}
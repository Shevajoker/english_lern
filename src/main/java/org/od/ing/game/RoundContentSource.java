package org.od.ing.game;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoundContentSource {

    record WordData(UUID wordId, String en, String ru) {
    }

    record RoundContent(int round, WordData word, List<TargetGenerator.Target> targets,
                        long correctTargetId) {
    }

    Optional<RoundContent> nextRound(int round);
}
package org.od.ing.game;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToLongFunction;

public class SnapshotWordSource implements RoundContentSource {

    private final List<WordData> words;
    private final int targetCount;
    private final TargetGenerator generator;
    private final Random random;
    private final ToLongFunction<UUID> errorWeight;
    private final Set<UUID> usedOnce = new HashSet<>();

    public SnapshotWordSource(List<WordData> words, int targetCount, TargetGenerator generator,
                              Random random, ToLongFunction<UUID> errorWeight) {
        this.words = List.copyOf(words);
        this.targetCount = targetCount;
        this.generator = generator;
        this.random = random;
        this.errorWeight = errorWeight;
    }

    @Override
    public Optional<RoundContent> nextRound(int round) {
        if (words.isEmpty()) {
            return Optional.empty();
        }
        WordData word = pick();
        List<TargetGenerator.WordRef> others = words.stream()
                .map(w -> new TargetGenerator.WordRef(w.wordId(), w.ru()))
                .toList();
        TargetGenerator.Generated generated =
                generator.generate(new TargetGenerator.CorrectWord(word.wordId(), word.en(), word.ru()),
                        others, targetCount, random);
        return Optional.of(new RoundContent(round, word, generated.targets(), generated.correctTargetId()));
    }

    private WordData pick() {
        List<WordData> unplayed = words.stream()
                .filter(w -> !usedOnce.contains(w.wordId()))
                .toList();
        if (!unplayed.isEmpty()) {
            WordData word = unplayed.get(random.nextInt(unplayed.size()));
            usedOnce.add(word.wordId());
            return word;
        }
        long total = 0;
        long[] weights = new long[words.size()];
        for (int i = 0; i < words.size(); i++) {
            long weight = Math.max(0, errorWeight.applyAsLong(words.get(i).wordId())) + 1;
            weights[i] = weight;
            total += weight;
        }
        long roll = (long) (random.nextDouble() * total);
        for (int i = 0; i < words.size(); i++) {
            roll -= weights[i];
            if (roll < 0) {
                return words.get(i);
            }
        }
        return words.get(words.size() - 1);
    }
}
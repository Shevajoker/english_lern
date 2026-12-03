package org.od.ing.game;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class TargetGeneratorTest {

    private final TargetGenerator generator = new TargetGenerator();

    private static List<TargetGenerator.WordRef> listWords(String... rus) {
        List<TargetGenerator.WordRef> words = new ArrayList<>();
        for (String ru : rus) {
            words.add(new TargetGenerator.WordRef(UUID.randomUUID(), ru));
        }
        return words;
    }

    @Test
    void distractorsAreNeverOwnTranslation() {
        UUID correctId = UUID.randomUUID();
        for (int seed = 0; seed < 50; seed++) {
            TargetGenerator.CorrectWord correct = new TargetGenerator.CorrectWord(correctId, "cat", "кот");
            TargetGenerator.Generated generated =
                    generator.generate(correct, listWords("собака", "мышь", "лошадь"), 3, new Random(seed));
            assertThat(generated.targets()).hasSize(3);
            Set<String> texts = generated.targets().stream()
                    .map(TargetGenerator.Target::text)
                    .collect(Collectors.toSet());
            assertThat(texts).hasSize(3);
            assertThat(texts).contains("кот");
            assertThat(texts).isSubsetOf("кот", "собака", "мышь", "лошадь");
        }
    }

    @Test
    void smallListFallsBackToSystemPool() {
        UUID correctId = UUID.randomUUID();
        TargetGenerator.CorrectWord correct = new TargetGenerator.CorrectWord(correctId, "cat", "кот");
        TargetGenerator.Generated generated =
                generator.generate(correct, listWords("собака"), 5, new Random(7));

        assertThat(generated.targets()).hasSize(5);
        Set<String> texts = generated.targets().stream()
                .map(TargetGenerator.Target::text)
                .collect(Collectors.toSet());
        assertThat(texts).hasSize(5);
        assertThat(texts).contains("кот", "собака");
        assertThat(texts).doesNotContain("кот".toUpperCase());
    }

    @Test
    void correctTargetIdPointsAtCorrectText() {
        for (int seed = 0; seed < 20; seed++) {
            UUID correctId = UUID.randomUUID();
            TargetGenerator.CorrectWord correct = new TargetGenerator.CorrectWord(correctId, "cat", "кот");
            TargetGenerator.Generated generated =
                    generator.generate(correct, listWords("собака", "мышь", "лошадь"), 4, new Random(seed));
            long correctIdOut = generated.correctTargetId();
            assertThat(correctIdOut).isBetween(1L, 4L);
            TargetGenerator.Target target = generated.targets().stream()
                    .filter(t -> t.id() == correctIdOut)
                    .findFirst()
                    .orElseThrow();
            assertThat(target.text()).isEqualTo("кот");
            assertThat(target.sourceWordId()).isEqualTo(correctId);
        }
    }

    @Test
    void idsAreSequentialAndUnique() {
        TargetGenerator.Generated generated = generator.generate(
                new TargetGenerator.CorrectWord(UUID.randomUUID(), "cat", "кот"),
                listWords("собака", "мышь"), 3, new Random(1));
        List<Long> ids = generated.targets().stream()
                .map(TargetGenerator.Target::id)
                .sorted()
                .toList();
        assertThat(ids).containsExactly(1L, 2L, 3L);
    }

    @Test
    void ownWordRefInListIsExcludedEvenIfSameText() {
        UUID correctId = UUID.randomUUID();
        List<TargetGenerator.WordRef> words = new ArrayList<>();
        words.add(new TargetGenerator.WordRef(correctId, "кот"));
        words.add(new TargetGenerator.WordRef(UUID.randomUUID(), "кот"));
        words.add(new TargetGenerator.WordRef(UUID.randomUUID(), "собака"));

        TargetGenerator.Generated generated = generator.generate(
                new TargetGenerator.CorrectWord(correctId, "cat", "кот"), words, 3, new Random(3));

        Set<String> texts = generated.targets().stream()
                .map(TargetGenerator.Target::text)
                .collect(Collectors.toSet());
        assertThat(texts).hasSize(3);
        assertThat(texts).contains("кот", "собака");
        assertThat(texts).allMatch(t -> !t.isBlank());
    }

    @Test
    void systemPoolHasEnoughEntries() {
        TargetGenerator.Generated generated = generator.generate(
                new TargetGenerator.CorrectWord(UUID.randomUUID(), "cat", "кот"),
                List.of(), 5, new Random(42));
        assertThat(generated.targets()).hasSize(5);
        Set<String> texts = generated.targets().stream()
                .map(TargetGenerator.Target::text)
                .collect(Collectors.toSet());
        assertThat(texts).hasSize(5);
        assertThat(texts).contains("кот");
    }
}
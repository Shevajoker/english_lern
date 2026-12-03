package org.od.ing.domain;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class GameCodeGeneratorTest {

    private final GameCodeGenerator generator = new GameCodeGenerator();

    @Test
    void codeHasFixedLengthAndAllowedAlphabet() {
        for (int i = 0; i < 1000; i++) {
            String code = generator.next();
            assertThat(code).hasSize(GameCodeGenerator.LENGTH);
            assertThat(code).matches("[" + GameCodeGenerator.ALPHABET + "]{" + GameCodeGenerator.LENGTH + "}");
        }
    }

    @Test
    void codesAreUniqueInPracticalBatch() {
        GameCodeGenerator deterministic = new GameCodeGenerator(new Random(42));
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 5000; i++) {
            codes.add(deterministic.next());
        }
        assertThat(codes).hasSize(5000);
    }

    @Test
    void alphabetHasNoConfusingCharacters() {
        assertThat(GameCodeGenerator.ALPHABET)
                .doesNotContain("0", "O", "1", "I");
    }
}
package org.od.ing.game;

import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

@Component
public class TargetGenerator {

    public record CorrectWord(UUID wordId, String en, String ru) {
    }

    public record WordRef(UUID wordId, String ru) {
    }

    public record Target(long id, String text, UUID sourceWordId) {
    }

    public record Generated(List<Target> targets, long correctTargetId) {
    }

    private final List<String> poolRu;

    public TargetGenerator() {
        this.poolRu = loadPool();
    }

    public Generated generate(CorrectWord correct, List<WordRef> otherWords, int targetCount, Random random) {
        Set<String> used = new LinkedHashSet<>();
        used.add(normalize(correct.ru()));
        List<String> distractors = new ArrayList<>();

        List<WordRef> shuffled = new ArrayList<>(otherWords);
        Collections.shuffle(shuffled, random);
        for (WordRef word : shuffled) {
            if (distractors.size() >= targetCount - 1) {
                break;
            }
            if (word.wordId().equals(correct.wordId())) {
                continue;
            }
            if (used.add(normalize(word.ru()))) {
                distractors.add(word.ru());
            }
        }

        if (distractors.size() < targetCount - 1) {
            List<String> pool = new ArrayList<>(poolRu);
            Collections.shuffle(pool, random);
            for (String ru : pool) {
                if (distractors.size() >= targetCount - 1) {
                    break;
                }
                if (used.add(normalize(ru))) {
                    distractors.add(ru);
                }
            }
        }

        List<String> texts = new ArrayList<>();
        texts.add(correct.ru());
        texts.addAll(distractors);
        Collections.shuffle(texts, random);

        List<Target> targets = new ArrayList<>(texts.size());
        long correctId = -1;
        for (int i = 0; i < texts.size(); i++) {
            long id = i + 1;
            String text = texts.get(i);
            UUID source;
            if (text.equals(correct.ru())) {
                correctId = id;
                source = correct.wordId();
            } else {
                source = sourceOf(text, otherWords);
            }
            targets.add(new Target(id, text, source));
        }
        return new Generated(targets, correctId);
    }

    private static UUID sourceOf(String text, List<WordRef> otherWords) {
        for (WordRef word : otherWords) {
            if (word.ru().equals(text)) {
                return word.wordId();
            }
        }
        return null;
    }

    private static String normalize(String s) {
        return s.trim().toLowerCase(Locale.ROOT);
    }

    private static List<String> loadPool() {
        InputStream in = TargetGenerator.class.getClassLoader().getResourceAsStream("system-pool.txt");
        if (in == null) {
            return List.of();
        }
        List<String> pool = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int sep = line.indexOf(" - ");
                if (sep > 0 && sep + 3 < line.length()) {
                    String ru = line.substring(sep + 3).trim();
                    if (!ru.isEmpty()) {
                        pool.add(ru);
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return List.copyOf(pool);
    }
}
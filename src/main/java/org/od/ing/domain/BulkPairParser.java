package org.od.ing.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class BulkPairParser {

    private static final String PRIMARY_SEPARATOR = " - ";

    private BulkPairParser() {
    }

    public record Pair(String en, String ru) {
    }

    public record Rejected(int line, String text, String reason) {

        public static final String NO_SEPARATOR = "no_separator";
        public static final String EMPTY = "empty";
        public static final String DUPLICATE = "duplicate";
    }

    public record Result(List<Pair> pairs, List<Rejected> rejected) {
    }

    public static Result parse(String text) {
        List<Pair> pairs = new ArrayList<>();
        List<Rejected> rejected = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return new Result(pairs, rejected);
        }
        Set<String> seen = new LinkedHashSet<>();
        String[] lines = text.split("\\R", -1);
        for (int i = 0; i < lines.length; i++) {
            String original = lines[i];
            String trimmed = original.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String normalized = normalizeDashes(trimmed);
            int sep = normalized.indexOf(PRIMARY_SEPARATOR);
            String en;
            String ru;
            if (sep >= 0) {
                en = normalized.substring(0, sep).trim();
                ru = normalized.substring(sep + PRIMARY_SEPARATOR.length()).trim();
            } else {
                int fallback = lastWhitespacePrecededDash(normalized);
                if (fallback < 0) {
                    rejected.add(new Rejected(i + 1, trimmed, Rejected.NO_SEPARATOR));
                    continue;
                }
                en = normalized.substring(0, fallback).trim();
                ru = normalized.substring(fallback + 1).trim();
            }
            if (en.isEmpty() || ru.isEmpty()) {
                rejected.add(new Rejected(i + 1, trimmed, Rejected.EMPTY));
                continue;
            }
            if (!seen.add(en.toLowerCase(Locale.ROOT))) {
                rejected.add(new Rejected(i + 1, trimmed, Rejected.DUPLICATE));
                continue;
            }
            pairs.add(new Pair(en, ru));
        }
        return new Result(pairs, rejected);
    }

    private static String normalizeDashes(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u2013' || c == '\u2014' || c == '\u2212') {
                sb.append('-');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static int lastWhitespacePrecededDash(String s) {
        for (int i = s.length() - 1; i > 0; i--) {
            if (s.charAt(i) == '-' && Character.isWhitespace(s.charAt(i - 1))) {
                return i;
            }
        }
        return -1;
    }
}
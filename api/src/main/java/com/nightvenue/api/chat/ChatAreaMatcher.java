package com.nightvenue.api.chat;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Deterministic whole-token/whole-phrase matcher for venue area names.
 *
 * Pure helper: no Spring, no database access, no fuzzy or substring matching.
 * It only consumes the rows already returned by
 * {@code ChatRepository.findActivePublicTables(venueId)}, so no extra query is needed.
 */
final class ChatAreaMatcher {

    private static final Pattern NON_WORD_RUN = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");

    private ChatAreaMatcher() {
    }

    /** Aggregated minimum-spend facts of one resolved area. */
    record AreaFacts(String displayName,
                     boolean hasZeroMinimumSpend,
                     long minPositiveSpend,
                     long maxPositiveSpend) {

        boolean hasPositiveMinimumSpend() {
            return minPositiveSpend > 0;
        }

        boolean allValuesZero() {
            return !hasPositiveMinimumSpend();
        }

        boolean positiveValuesIdentical() {
            return hasPositiveMinimumSpend() && minPositiveSpend == maxPositiveSpend;
        }
    }

    sealed interface Match permits NoMatch, Matched, Ambiguous {
    }

    record NoMatch() implements Match {
    }

    record Matched(AreaFacts area) implements Match {
    }

    record Ambiguous(List<String> displayNames) implements Match {
    }

    static Match match(String message, List<PublicTableInfo> tables) {
        if (message == null || message.isBlank() || tables == null || tables.isEmpty()) {
            return new NoMatch();
        }
        List<String> messageTokens = tokenize(normalize(message));
        if (messageTokens.isEmpty()) {
            return new NoMatch();
        }

        List<Hit> hits = new ArrayList<>();
        for (Candidate candidate : candidates(tables)) {
            collectHits(candidate, messageTokens, hits);
        }
        if (hits.isEmpty()) {
            return new NoMatch();
        }

        // Overlapping hits describe the same mention; separate mentions are separate areas.
        Map<String, Candidate> resolved = new LinkedHashMap<>();
        for (Mention mention : mergeOverlapping(hits)) {
            for (Candidate candidate : mention.bestCandidates()) {
                resolved.put(candidate.key(), candidate);
            }
        }
        if (resolved.size() == 1) {
            return new Matched(resolved.values().iterator().next().facts());
        }
        List<String> names = new ArrayList<>(new TreeSet<>(
                resolved.values().stream().map(Candidate::displayName).toList()));
        return new Ambiguous(names);
    }

    /** NFKC, lower-cased, punctuation/whitespace runs collapsed to one space. */
    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC);
        String lowered = nfkc.toLowerCase(Locale.ROOT);
        return NON_WORD_RUN.matcher(lowered).replaceAll(" ").trim();
    }

    private static List<Candidate> candidates(List<PublicTableInfo> tables) {
        Map<String, Candidate> byKey = new LinkedHashMap<>();
        for (PublicTableInfo table : tables) {
            String raw = table.area();
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String key = normalize(raw);
            if (key.isEmpty()) {
                continue;
            }
            Candidate candidate = byKey.get(key);
            if (candidate == null) {
                candidate = new Candidate(key, raw);
                byKey.put(key, candidate);
            }
            candidate.add(table.minimumSpend());
        }
        return new ArrayList<>(byKey.values());
    }

    private static List<String> tokenize(String normalized) {
        if (normalized.isEmpty()) {
            return List.of();
        }
        return List.of(normalized.split(" "));
    }

    private static void collectHits(Candidate candidate, List<String> messageTokens, List<Hit> hits) {
        List<String> candidateTokens = candidate.tokens();
        int size = candidateTokens.size();
        for (int start = 0; start + size <= messageTokens.size(); start++) {
            boolean matches = true;
            for (int offset = 0; offset < size; offset++) {
                if (!messageTokens.get(start + offset).equals(candidateTokens.get(offset))) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                hits.add(new Hit(candidate, start, start + size - 1));
            }
        }
    }

    private static List<Mention> mergeOverlapping(List<Hit> hits) {
        List<Hit> sorted = new ArrayList<>(hits);
        sorted.sort(Comparator.comparingInt(Hit::start).thenComparingInt(Hit::end));
        List<Mention> mentions = new ArrayList<>();
        Mention current = null;
        int currentEnd = -1;
        for (Hit hit : sorted) {
            if (current != null && hit.start() <= currentEnd) {
                current.add(hit);
                currentEnd = Math.max(currentEnd, hit.end());
            } else {
                current = new Mention();
                current.add(hit);
                mentions.add(current);
                currentEnd = hit.end();
            }
        }
        return mentions;
    }

    private static final class Candidate {
        private final String key;
        private final String displayName;
        private final List<String> tokens;
        private boolean hasZero;
        private long minPositive = Long.MAX_VALUE;
        private long maxPositive;

        Candidate(String key, String displayName) {
            this.key = key;
            this.displayName = displayName;
            this.tokens = tokenize(key);
        }

        void add(long minimumSpend) {
            if (minimumSpend <= 0) {
                hasZero = true;
            } else {
                minPositive = Math.min(minPositive, minimumSpend);
                maxPositive = Math.max(maxPositive, minimumSpend);
            }
        }

        AreaFacts facts() {
            long min = minPositive == Long.MAX_VALUE ? 0 : minPositive;
            return new AreaFacts(displayName, hasZero, min, maxPositive);
        }

        String key() {
            return key;
        }

        String displayName() {
            return displayName;
        }

        List<String> tokens() {
            return tokens;
        }
    }

    private record Hit(Candidate candidate, int start, int end) {
        int length() {
            return end - start + 1;
        }
    }

    private static final class Mention {
        private final List<Hit> hits = new ArrayList<>();

        void add(Hit hit) {
            hits.add(hit);
        }

        /** Longest candidate of this mention; several of equal length stay ambiguous. */
        List<Candidate> bestCandidates() {
            int best = 0;
            for (Hit hit : hits) {
                best = Math.max(best, hit.length());
            }
            Map<String, Candidate> byKey = new LinkedHashMap<>();
            for (Hit hit : hits) {
                if (hit.length() == best) {
                    byKey.put(hit.candidate().key(), hit.candidate());
                }
            }
            return new ArrayList<>(byKey.values());
        }
    }
}

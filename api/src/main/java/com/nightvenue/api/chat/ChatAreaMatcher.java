package com.nightvenue.api.chat;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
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
    private static final Pattern QUERY_WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+(?:[-'’][\\p{L}\\p{M}\\p{N}]+)*");
    private static final Pattern APPROVED_SUFFIX = Pattern.compile(
            "^([\\p{L}\\p{M}\\p{N}]+?)(?:-nya|nya|lah|['’]s)$", Pattern.CASE_INSENSITIVE);
    private static final Set<String> AREA_CONNECTORS = Set.of(
            "and", "dan", "or", "atau", "vs", "versus", "plus", "serta");
    private static final Set<String> ALTERNATIVE_CONNECTORS = Set.of("or", "atau");
    private static final Set<String> CONJUNCTIVE_CONNECTORS = Set.of("and", "dan");
    private static final Set<String> AREA_CANDIDATE_LINKERS = Set.of("with");
    private static final Set<String> AREA_EXCLUSION_MARKERS = Set.of(
            "bukan", "selain", "tanpa", "kecuali", "except", "without", "exclude");
    private static final Set<String> AREA_MARKERS = Set.of("area", "zona", "zone");
    private static final Set<String> CLAUSE_OPENERS = Set.of(
            "apa", "apakah", "bagaimana", "berapa", "dimana", "kapan", "siapa", "tidak", "bukan", "no",
            "what", "when", "where", "how", "why", "who", "which", "whether", "if", "is", "are",
            "am", "do", "does", "did", "can", "could", "will", "would", "should", "may", "might",
            "have", "has", "had");
    private static final Set<String> CONNECTOR_FILLERS = Set.of("the", "a", "an", "area", "zona", "zone", "juga");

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

    sealed interface Match permits NoMatch, Matched, Ambiguous, Partial {
        List<String> unresolvedTokens();
        List<String> conjoinedUnresolvedTokens();
        List<String> areaMarkerFollowers();
    }

    record NoMatch(List<String> unresolvedTokens, List<String> conjoinedUnresolvedTokens,
                   List<String> areaMarkerFollowers) implements Match {
    }

    record Matched(AreaFacts area, List<String> unresolvedTokens,
                   List<String> conjoinedUnresolvedTokens, List<String> areaMarkerFollowers) implements Match {
    }

    record Ambiguous(List<String> displayNames, List<String> unresolvedTokens,
                     List<String> conjoinedUnresolvedTokens, List<String> areaMarkerFollowers) implements Match {
    }

    record Partial(List<String> displayNames, List<String> unresolvedTokens,
                   List<String> conjoinedUnresolvedTokens, List<String> areaMarkerFollowers) implements Match {
    }

    /** Multi-area breakdown for MINIMUM_SPEND without altering single-area Match semantics. */
    record MultiAreaAnalysis(List<AreaFacts> exactAreas,
                             List<String> partialDisplayNames,
                             List<String> excludedDisplayNames,
                             boolean hasConjunctiveConnector,
                             boolean hasAlternativeConnector,
                             boolean hasUnresolvedAlternativeConnector,
                             boolean hasAreaExclusionNegation,
                             boolean hasAdjacentUnresolvedAreaCandidate) {
    }

    static MultiAreaAnalysis analyzeMultiArea(String message, List<PublicTableInfo> tables) {
        if (message == null || message.isBlank() || tables == null || tables.isEmpty()) {
            return new MultiAreaAnalysis(List.of(), List.of(), List.of(), false, false, false, false, false);
        }
        List<QueryWord> words = queryWords(message);
        if (words.isEmpty()) {
            return new MultiAreaAnalysis(List.of(), List.of(), List.of(), false, false, false, false, false);
        }
        TokenView exactView = tokenView(words, false);
        TokenView suffixView = tokenView(words, true);
        List<Hit> hits = new ArrayList<>();
        for (Candidate candidate : candidates(tables)) {
            collectHits(candidate, exactView, suffixView, hits);
        }
        List<Hit> allHits = List.copyOf(hits);
        hits.removeIf(hit -> isCommonNounClauseHit(hit, words, allHits));

        List<Mention> mentions = mergeOverlapping(hits);
        Map<String, AreaFacts> exactByKey = new LinkedHashMap<>();
        List<String> partialNames = new ArrayList<>();
        for (Mention mention : mentions) {
            if (mention.hasExactHit()) {
                for (Candidate c : mention.bestCandidates()) {
                    exactByKey.putIfAbsent(c.key(), c.facts());
                }
            } else {
                for (Candidate c : mention.bestCandidates()) {
                    if (!partialNames.contains(c.displayName())) {
                        partialNames.add(c.displayName());
                    }
                }
            }
        }

        boolean hasConjunctive = false;
        boolean hasAlternative = false;
        for (int i = 0; i + 1 < mentions.size(); i++) {
            int betweenStart = mentions.get(i).end() + 1;
            int betweenEnd = mentions.get(i + 1).start();
            for (int w = betweenStart; w < betweenEnd; w++) {
                List<String> toks = words.get(w).exactTokens();
                if (toks.size() == 1) {
                    if (CONJUNCTIVE_CONNECTORS.contains(toks.get(0))) {
                        hasConjunctive = true;
                    } else if (ALTERNATIVE_CONNECTORS.contains(toks.get(0))) {
                        hasAlternative = true;
                    }
                }
            }
        }

        boolean hasUnresolvedAlternative = false;
        for (Mention mention : mentions) {
            int after = mention.end() + 1;
            if (after < words.size()) {
                List<String> afterTokens = words.get(after).exactTokens();
                if (afterTokens.size() == 1 && ALTERNATIVE_CONNECTORS.contains(afterTokens.get(0))) {
                    hasUnresolvedAlternative = true;
                    break;
                }
            }
            int before = mention.start() - 1;
            if (before >= 0) {
                List<String> beforeTokens = words.get(before).exactTokens();
                if (beforeTokens.size() == 1 && ALTERNATIVE_CONNECTORS.contains(beforeTokens.get(0))) {
                    hasUnresolvedAlternative = true;
                    break;
                }
            }
        }

        boolean hasExclusion = false;
        List<String> excludedNames = new ArrayList<>();
        for (Mention mention : mentions) {
            int prev = mention.start() - 1;
            if (prev >= 0) {
                List<String> prevTokens = words.get(prev).exactTokens();
                if (prevTokens.size() == 1 && AREA_EXCLUSION_MARKERS.contains(prevTokens.get(0))) {
                    hasExclusion = true;
                    for (Candidate c : mention.bestCandidates()) {
                        if (!excludedNames.contains(c.displayName())) {
                            excludedNames.add(c.displayName());
                        }
                    }
                }
            }
        }

        boolean hasAdjacentUnresolvedAreaCandidate =
                hasAdjacentUnresolvedAreaCandidate(words, mentions, allHits);

        return new MultiAreaAnalysis(
                List.copyOf(exactByKey.values()),
                List.copyOf(partialNames),
                List.copyOf(excludedNames),
                hasConjunctive,
                hasAlternative,
                hasUnresolvedAlternative,
                hasExclusion,
                hasAdjacentUnresolvedAreaCandidate);
    }

    /**
     * Conservative heuristic: after an exact area, only an unmatched capitalized token,
     * optionally preceded by "with", is treated as a possible second area. Lowercase names
     * may be missed and capitalized residual words may be clarified; clause punctuation,
     * connectors, and known area hits are excluded.
     */
    private static boolean hasAdjacentUnresolvedAreaCandidate(List<QueryWord> words, List<Mention> mentions,
                                                               List<Hit> allHits) {
        for (Mention mention : mentions) {
            if (!mention.hasExactHit()) {
                continue;
            }
            int candidateIndex = mention.end() + 1;
            if (candidateIndex < words.size()
                    && words.get(candidateIndex).exactTokens().size() == 1
                    && AREA_CANDIDATE_LINKERS.contains(words.get(candidateIndex).exactTokens().get(0))) {
                candidateIndex++;
            }
            if (candidateIndex >= words.size()) {
                continue;
            }
            QueryWord candidate = words.get(candidateIndex);
            if (candidate.separatorBefore().contains("/")
                    || hasClausePunctuation(candidate.separatorBefore())
                    || !candidate.startsWithUppercase()
                    || (candidate.exactTokens().size() == 1
                    && (AREA_CONNECTORS.contains(candidate.exactTokens().get(0))
                    || CLAUSE_OPENERS.contains(candidate.exactTokens().get(0))
                    || AREA_MARKERS.contains(candidate.exactTokens().get(0))))) {
                continue;
            }
            int unresolvedIndex = candidateIndex;
            if (allHits.stream().anyMatch(hit -> hit.start() <= unresolvedIndex && hit.end() >= unresolvedIndex)) {
                continue;
            }
            return true;
        }
        return false;
    }

    static Match match(String message, List<PublicTableInfo> tables) {
        if (message == null || message.isBlank() || tables == null || tables.isEmpty()) {
            return new NoMatch(List.of(), List.of(), List.of());
        }
        List<QueryWord> words = queryWords(message);
        if (words.isEmpty()) {
            return new NoMatch(List.of(), List.of(), List.of());
        }

        TokenView exactView = tokenView(words, false);
        TokenView suffixView = tokenView(words, true);
        List<Hit> hits = new ArrayList<>();
        for (Candidate candidate : candidates(tables)) {
            collectHits(candidate, exactView, suffixView, hits);
        }
        List<Hit> allHits = List.copyOf(hits);
        hits.removeIf(hit -> isCommonNounClauseHit(hit, words, allHits));

        List<Mention> mentions = mergeOverlapping(hits);
        List<Candidate> resolved = new ArrayList<>();
        boolean hasExactMention = false;
        boolean[] mentionedWords = new boolean[words.size()];
        for (Mention mention : mentions) {
            hasExactMention |= mention.hasExactHit();
            for (int i = mention.start(); i <= mention.end(); i++) {
                mentionedWords[i] = true;
            }
            for (Candidate candidate : mention.bestCandidates()) {
                if (resolved.stream().noneMatch(existing -> existing.key().equals(candidate.key()))) {
                    resolved.add(candidate);
                }
            }
        }

        List<String> unresolved = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            if (!mentionedWords[i]) {
                unresolved.addAll(words.get(i).exactTokens());
            }
        }
        List<String> unresolvedTokens = List.copyOf(unresolved);
        List<String> conjoinedUnresolved = conjoinedUnresolved(words, mentions, mentionedWords);
        List<String> conjoinedUnresolvedTokens = conjoinedUnresolved.stream().distinct().toList();

        if (resolved.isEmpty()) {
            return new NoMatch(unresolvedTokens, List.of(), areaMarkerFollowers(words));
        }
        if (resolved.size() > 1) {
            List<String> names = new ArrayList<>(new TreeSet<>(
                    resolved.stream().map(Candidate::displayName).toList()));
            return new Ambiguous(names, unresolvedTokens, conjoinedUnresolvedTokens, List.of());
        }
        Candidate only = resolved.get(0);
        if (hasExactMention) {
            return new Matched(only.facts(), unresolvedTokens, conjoinedUnresolvedTokens, List.of());
        }
        return new Partial(List.of(only.displayName()), unresolvedTokens, conjoinedUnresolvedTokens, List.of());
    }

    private static List<String> conjoinedUnresolved(List<QueryWord> words, List<Mention> mentions,
                                                     boolean[] mentionedWords) {
        List<String> result = new ArrayList<>();
        for (Mention mention : mentions) {
            int beforeConnector = mention.start() - 1;
            if (beforeConnector >= 0 && isWordConnector(words.get(beforeConnector))) {
                collectWordConnectorWords(words, mentionedWords, beforeConnector, -1, result);
            }
            if (mention.start() > 0 && isSymbolConnector(words.get(mention.start()).separatorBefore())) {
                collectSymbolConnectorWord(words, mentionedWords, mention.start() - 1, -1, result);
            }

            int afterConnector = mention.end() + 1;
            if (afterConnector < words.size() && isWordConnector(words.get(afterConnector))) {
                collectWordConnectorWords(words, mentionedWords, afterConnector, 1, result);
            }
            if (afterConnector < words.size()
                    && isSymbolConnector(words.get(afterConnector).separatorBefore())) {
                collectSymbolConnectorWord(words, mentionedWords, afterConnector, 1, result);
            }
        }
        return result;
    }

    private static boolean isWordConnector(QueryWord word) {
        return word.exactTokens().size() == 1 && AREA_CONNECTORS.contains(word.exactTokens().get(0));
    }

    private static boolean isSymbolConnector(String separator) {
        return separator.indexOf('&') >= 0 || separator.indexOf(',') >= 0;
    }

    private static void collectWordConnectorWords(List<QueryWord> words, boolean[] mentionedWords,
                                                  int connector, int step, List<String> result) {
        int index = connector + step;
        if (index < 0 || index >= words.size() || startsClause(words, index, step)) return;
        if (step > 0 && hasArticleNounClause(words, index)) return;
        collectAdjacentWords(words, mentionedWords, index, step, 3, result);
    }

    private static boolean startsClause(List<QueryWord> words, int index, int step) {
        int cursor = index;
        while (cursor >= 0 && cursor < words.size() && isConnectorFiller(words.get(cursor))) {
            cursor += step;
        }
        return cursor >= 0 && cursor < words.size() && words.get(cursor).exactTokens().size() == 1
                && CLAUSE_OPENERS.contains(words.get(cursor).exactTokens().get(0));
    }

    private static boolean isConnectorFiller(QueryWord word) {
        return word.exactTokens().size() == 1 && CONNECTOR_FILLERS.contains(word.exactTokens().get(0));
    }

    private static boolean hasArticleNounClause(List<QueryWord> words, int index) {
        if (!List.of("the", "a", "an").contains(words.get(index).exactTokens().get(0))) return false;
        int noun = index + 1;
        return noun + 1 < words.size() && words.get(noun).exactTokens().equals(List.of("bar"))
                && words.get(noun + 1).separatorBefore().contains(",");
    }

    private static void collectSymbolConnectorWord(List<QueryWord> words, boolean[] mentionedWords,
                                                   int index, int step, List<String> result) {
        if (index < 0 || index >= words.size() || startsClause(words, index, step)) return;
        if (!mentionedWords[index]) result.addAll(words.get(index).exactTokens());
    }

    private static void collectAdjacentWords(List<QueryWord> words, boolean[] mentionedWords,
                                             int index, int step, int limit, List<String> result) {
        for (int count = 0; count < limit && index >= 0 && index < words.size(); count++, index += step) {
            if (hasClausePunctuation(words.get(index).separatorBefore())) break;
            if (mentionedWords[index]) break;
            result.addAll(words.get(index).exactTokens());
        }
    }

    private static boolean hasClausePunctuation(String separator) {
        return separator.chars().anyMatch(ch -> ".,;:?!".indexOf(ch) >= 0);
    }

    private static boolean isCommonNounClauseHit(Hit hit, List<QueryWord> words, List<Hit> allHits) {
        // Ignore a common-noun "the bar, ..." only when it follows a connector after another area.
        return hit.type() == HitType.PARTIAL && hit.length() == 1 && hit.start() >= 3
                && isWordConnector(words.get(hit.start() - 2))
                && allHits.stream().anyMatch(previous -> previous != hit && previous.type() != HitType.PARTIAL
                        && previous.end() == hit.start() - 3)
                && List.of("the", "a", "an").contains(words.get(hit.start() - 1).exactTokens().get(0))
                && hit.end() + 1 < words.size()
                && words.get(hit.end() + 1).separatorBefore().contains(",");
    }

    private static List<String> areaMarkerFollowers(List<QueryWord> words) {
        List<String> followers = new ArrayList<>();
        for (int i = 0; i + 1 < words.size(); i++) {
            List<String> tokens = words.get(i).exactTokens();
            if (tokens.size() == 1 && AREA_MARKERS.contains(tokens.get(0))) {
                followers.addAll(words.get(i + 1).exactTokens());
            }
        }
        return followers;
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
            String displayName = raw.trim();
            String key = displayName.toLowerCase(Locale.ROOT);
            if (key.isEmpty()) {
                continue;
            }
            Candidate candidate = byKey.get(key);
            if (candidate == null) {
                candidate = new Candidate(key, displayName);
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

    private static List<QueryWord> queryWords(String message) {
        String normalized = Normalizer.normalize(message, Normalizer.Form.NFKC);
        Matcher matcher = QUERY_WORD.matcher(normalized);
        List<QueryWord> words = new ArrayList<>();
        int previousEnd = 0;
        while (matcher.find()) {
            String raw = matcher.group();
            String separator = normalized.substring(previousEnd, matcher.start());
            String suffixBase = null;
            Matcher suffixMatcher = APPROVED_SUFFIX.matcher(raw);
            if (suffixMatcher.matches()) {
                suffixBase = normalize(suffixMatcher.group(1));
            }
            words.add(new QueryWord(tokenize(normalize(raw)),
                    suffixBase == null ? List.of() : tokenize(suffixBase), separator,
                    Character.isUpperCase(raw.codePointAt(0))));
            previousEnd = matcher.end();
        }
        return words;
    }

    private static TokenView tokenView(List<QueryWord> words, boolean applySuffix) {
        List<String> tokens = new ArrayList<>();
        List<Integer> owners = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            QueryWord word = words.get(i);
            List<String> wordTokens = applySuffix && !word.suffixTokens().isEmpty()
                    ? word.suffixTokens() : word.exactTokens();
            for (String token : wordTokens) {
                tokens.add(token);
                owners.add(i);
            }
        }
        return new TokenView(tokens, owners);
    }

    private static void collectHits(Candidate candidate, TokenView exactView, TokenView suffixView,
                                    List<Hit> hits) {
        List<String> candidateTokens = candidate.tokens();
        collectExact(candidate, candidateTokens, exactView, HitType.EXACT, hits);
        collectExact(candidate, candidateTokens, suffixView, HitType.SUFFIX_NORMALIZED, hits);
        collectPartials(candidate, candidateTokens, exactView, hits);
        collectPartials(candidate, candidateTokens, suffixView, hits);
    }

    private static void collectPartials(Candidate candidate, List<String> candidateTokens,
                                        TokenView view, List<Hit> hits) {
        if (candidateTokens.size() > 1) {
            for (int start = 0; start < view.tokens().size(); start++) {
                for (int length = 1; length < candidateTokens.size(); length++) {
                    if (start + length <= view.tokens().size()) {
                        List<String> queryPart = view.tokens().subList(start, start + length);
                        if (candidateTokens.subList(0, length).equals(queryPart)
                                || candidateTokens.subList(candidateTokens.size() - length, candidateTokens.size())
                                        .equals(queryPart)) {
                            hits.add(new Hit(candidate, view.owners().get(start),
                                    view.owners().get(start + length - 1), length, HitType.PARTIAL));
                        }
                    }
                }
            }
        }
    }

    private static void collectExact(Candidate candidate, List<String> candidateTokens,
                                     TokenView view, HitType type, List<Hit> hits) {
        int size = candidateTokens.size();
        for (int start = 0; start + size <= view.tokens().size(); start++) {
            boolean matches = true;
            for (int offset = 0; offset < size; offset++) {
                if (!view.tokens().get(start + offset).equals(candidateTokens.get(offset))) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                hits.add(new Hit(candidate, view.owners().get(start),
                        view.owners().get(start + size - 1), size, type));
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
            this.tokens = tokenize(normalize(key));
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

    private enum HitType {
        PARTIAL,
        SUFFIX_NORMALIZED,
        EXACT
    }

    private record Hit(Candidate candidate, int start, int end, int matchedLength, HitType type) {
        int length() {
            return matchedLength;
        }
    }

    private record QueryWord(List<String> exactTokens, List<String> suffixTokens, String separatorBefore,
                             boolean startsWithUppercase) {
    }

    private record TokenView(List<String> tokens, List<Integer> owners) {
    }

    private static final class Mention {
        private final List<Hit> hits = new ArrayList<>();
        private int start = Integer.MAX_VALUE;
        private int end = -1;

        void add(Hit hit) {
            hits.add(hit);
            start = Math.min(start, hit.start());
            end = Math.max(end, hit.end());
        }

        int start() {
            return start;
        }

        int end() {
            return end;
        }

        boolean hasExactHit() {
            return hits.stream().anyMatch(hit -> hit.type() != HitType.PARTIAL);
        }

        /** Prefer raw exact, suffix-normalized exact, then partial overlap; keep longest ties. */
        List<Candidate> bestCandidates() {
            int best = 0;
            HitType bestType = HitType.PARTIAL;
            for (Hit hit : hits) {
                if (hit.type().ordinal() > bestType.ordinal()) {
                    bestType = hit.type();
                    best = hit.length();
                } else if (hit.type() == bestType) {
                    best = Math.max(best, hit.length());
                }
            }
            Map<String, Candidate> byKey = new LinkedHashMap<>();
            for (Hit hit : hits) {
                if (hit.type() == bestType && hit.length() == best) {
                    byKey.put(hit.candidate().key(), hit.candidate());
                }
            }
            return new ArrayList<>(byKey.values());
        }
    }
}

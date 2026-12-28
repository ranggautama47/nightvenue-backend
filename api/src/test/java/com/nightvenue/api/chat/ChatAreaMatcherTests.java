package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChatAreaMatcherTests {

    private static List<PublicTableInfo> tables(String... areaAndSpend) {
        java.util.List<PublicTableInfo> rows = new java.util.ArrayList<>();
        for (int i = 0; i < areaAndSpend.length; i += 2) {
            rows.add(new PublicTableInfo(areaAndSpend[i], Long.parseLong(areaAndSpend[i + 1]), "AVAILABLE"));
        }
        return rows;
    }

    @Test
    void uniqueVipMatchResolvesFacts() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "Minimum spend VIP berapa?", tables("VIP", "5000000"));

        assertInstanceOf(ChatAreaMatcher.Matched.class, match);
        ChatAreaMatcher.AreaFacts facts = ((ChatAreaMatcher.Matched) match).area();
        assertEquals("VIP", facts.displayName());
        assertFalse(facts.hasZeroMinimumSpend());
        assertEquals(5_000_000L, facts.minPositiveSpend());
        assertEquals(5_000_000L, facts.maxPositiveSpend());
        assertTrue(facts.positiveValuesIdentical());
    }

    @Test
    void vipNeverMatchesVvip() {
        assertInstanceOf(ChatAreaMatcher.NoMatch.class,
                ChatAreaMatcher.match("minimum spend VVIP berapa?", tables("VIP", "5000000")));
        assertInstanceOf(ChatAreaMatcher.NoMatch.class,
                ChatAreaMatcher.match("minimum spend VIP berapa?", tables("VVIP", "5000000")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"VIP", "VIP-nya", "VIPnya", "VIPnya,", "VIPlah", "VIP's"})
    void approvedTerminalSuffixesNormalizeOnlyTheAreaCandidate(String query) {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(query, tables("VIP", "5000000"));
        assertInstanceOf(ChatAreaMatcher.Matched.class, match, query);
    }

    @Test
    void suffixNormalizationDoesNotMatchBareSOrRepeatedSuffixes() {
        assertEquals(List.of("VIP Lounge"), ((ChatAreaMatcher.Partial) ChatAreaMatcher.match(
                "VIP-nya", tables("VIP Lounge", "5000000"))).displayNames());
        assertInstanceOf(ChatAreaMatcher.Matched.class,
                ChatAreaMatcher.match("VIPnya", tables("VIPnya", "9000000")));
        ChatAreaMatcher.Match exactNameWins = ChatAreaMatcher.match(
                "VIPnya", tables("VIP", "5000000", "VIPnya", "9000000"));
        assertInstanceOf(ChatAreaMatcher.Matched.class, exactNameWins);
        assertEquals("VIPnya", ((ChatAreaMatcher.Matched) exactNameWins).area().displayName());
        assertInstanceOf(ChatAreaMatcher.NoMatch.class,
                ChatAreaMatcher.match("VIPS", tables("VIP", "5000000")));
        assertInstanceOf(ChatAreaMatcher.NoMatch.class,
                ChatAreaMatcher.match("VIPnyanya", tables("VIP", "5000000")));
    }

    @Test
    void hyphenatedAndSpacedAreaKeysStayAmbiguousWhenTokensNormalizeEqually() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "minimum spend VIP-Lounge berapa?",
                tables("VIP-Lounge", "5000000", "VIP Lounge", "7000000"));

        assertInstanceOf(ChatAreaMatcher.Ambiguous.class, match);
        assertEquals(List.of("VIP Lounge", "VIP-Lounge"),
                ((ChatAreaMatcher.Ambiguous) match).displayNames());
    }

    @Test
    void uniqueTokenBoundaryPartialAreaIsReturnedForClarification() {
        assertEquals(List.of("VIP Lounge"), ((ChatAreaMatcher.Partial) ChatAreaMatcher.match(
                "minimum spend VIP", tables("VIP Lounge", "5000000"))).displayNames());
        assertEquals(List.of("Main Floor"), ((ChatAreaMatcher.Partial) ChatAreaMatcher.match(
                "minimum spend floor", tables("Main Floor", "0"))).displayNames());
        assertEquals(List.of("Bar Side"), ((ChatAreaMatcher.Partial) ChatAreaMatcher.match(
                "minimum spend Bar", tables("Bar Side", "0"))).displayNames());
    }

    @Test
    void vipSuggestsVipLoungeWhenOnlyVipLoungeStored() {
        assertEquals(List.of("VIP Lounge"), ((ChatAreaMatcher.Partial) ChatAreaMatcher.match(
                "minimum spend VIP berapa?", tables("VIP Lounge", "5000000"))).displayNames());
    }

    @Test
    void vipLoungeWinsForOverlappingExactPhraseWhenBothExist() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "minimum spend VIP Lounge berapa?", tables("VIP", "1000000", "VIP Lounge", "7000000"));

        assertInstanceOf(ChatAreaMatcher.Matched.class, match);
        assertEquals("VIP Lounge", ((ChatAreaMatcher.Matched) match).area().displayName());
        assertEquals(7_000_000L, ((ChatAreaMatcher.Matched) match).area().minPositiveSpend());
    }

    @Test
    void plainVipStillMatchesWhenBothExist() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "minimum spend VIP berapa?", tables("VIP", "1000000", "VIP Lounge", "7000000"));

        assertInstanceOf(ChatAreaMatcher.Matched.class, match);
        assertEquals("VIP", ((ChatAreaMatcher.Matched) match).area().displayName());
        assertEquals(1_000_000L, ((ChatAreaMatcher.Matched) match).area().minPositiveSpend());
    }

    @Test
    void mainFloorMatchesAsCompleteMultiWordPhrase() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "minimum spend main floor berapa?", tables("Main Floor", "0"));

        assertInstanceOf(ChatAreaMatcher.Matched.class, match);
        assertEquals("Main Floor", ((ChatAreaMatcher.Matched) match).area().displayName());
    }

    @Test
    void caseAndPunctuationAreNormalized() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "Minimum spend, VIP?!", tables("VIP", "5000000"));

        assertInstanceOf(ChatAreaMatcher.Matched.class, match);
        assertEquals("VIP", ((ChatAreaMatcher.Matched) match).area().displayName());
    }

    @Test
    void leadingTrailingAndRepeatedWhitespaceAreNormalized() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "   minimum    spend     VIP   ", tables("VIP", "5000000"));

        assertInstanceOf(ChatAreaMatcher.Matched.class, match);
        assertEquals("VIP", ((ChatAreaMatcher.Matched) match).area().displayName());
    }

    @Test
    void unicodeNormalizationApplies() {
        ChatAreaMatcher.Match fullWidth = ChatAreaMatcher.match(
                "minimum spend \uFF36\uFF29\uFF30", tables("VIP", "5000000"));
        assertInstanceOf(ChatAreaMatcher.Matched.class, fullWidth);

        ChatAreaMatcher.Match combining = ChatAreaMatcher.match(
                "minimum spend Cafe\u0301", tables("Caf\u00e9", "5000000"));
        assertInstanceOf(ChatAreaMatcher.Matched.class, combining);
        assertEquals("Caf\u00e9", ((ChatAreaMatcher.Matched) combining).area().displayName());
    }

    @Test
    void normalizedDuplicateNamesAggregateIntoOneCandidate() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "minimum spend VIP berapa?", tables("VIP", "1000000", "vip ", "3000000"));

        assertInstanceOf(ChatAreaMatcher.Matched.class, match);
        ChatAreaMatcher.AreaFacts facts = ((ChatAreaMatcher.Matched) match).area();
        assertEquals("VIP", facts.displayName());
        assertEquals(1_000_000L, facts.minPositiveSpend());
        assertEquals(3_000_000L, facts.maxPositiveSpend());
    }

    @Test
    void dirtyAreaNamesTrimAndDeduplicateCaseInsensitivelyKeepingFirstSpelling() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "VIP", tables("  vip ", "1000000", "VIP", "3000000", "vip", "5000000"));
        assertInstanceOf(ChatAreaMatcher.Matched.class, match);
        ChatAreaMatcher.AreaFacts facts = ((ChatAreaMatcher.Matched) match).area();
        assertEquals("vip", facts.displayName());
        assertEquals(1_000_000L, facts.minPositiveSpend());
        assertEquals(5_000_000L, facts.maxPositiveSpend());
    }

    @Test
    void separatelyMentionedDistinctAreasAreAmbiguous() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "minimum spend VIP atau Main Floor berapa?", tables("VIP", "5000000", "Main Floor", "0"));

        assertInstanceOf(ChatAreaMatcher.Ambiguous.class, match);
        assertEquals(List.of("Main Floor", "VIP"),
                ((ChatAreaMatcher.Ambiguous) match).displayNames());
    }

    @Test
    void exactAndPartialAreaMentionsAreResolvedTogether() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "minimum spend VIP and Bar berapa?", tables("VIP", "5000000", "Bar Side", "0"));

        assertInstanceOf(ChatAreaMatcher.Ambiguous.class, match);
        assertEquals(List.of("Bar Side", "VIP"),
                ((ChatAreaMatcher.Ambiguous) match).displayNames());
    }

    @Test
    void sameAreaMentionedTwiceIsNotAmbiguous() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "minimum spend VIP, berapa VIP lagi?", tables("VIP", "5000000"));

        assertInstanceOf(ChatAreaMatcher.Matched.class, match);
        assertEquals("VIP", ((ChatAreaMatcher.Matched) match).area().displayName());
    }

    @Test
    void equalLengthOverlappingPhrasesAreAmbiguous() {
        ChatAreaMatcher.Match match = ChatAreaMatcher.match(
                "minimum spend VIP Bar VIP", tables("VIP Bar", "5000000", "Bar VIP", "7000000"));

        assertInstanceOf(ChatAreaMatcher.Ambiguous.class, match);
        assertEquals(List.of("Bar VIP", "VIP Bar"),
                ((ChatAreaMatcher.Ambiguous) match).displayNames());
    }

    @Test
    void blankMessageNullAreasAndEmptyTablesProduceNoMatch() {
        assertInstanceOf(ChatAreaMatcher.NoMatch.class,
                ChatAreaMatcher.match("   ", tables("VIP", "5000000")));
        assertInstanceOf(ChatAreaMatcher.NoMatch.class,
                ChatAreaMatcher.match(null, tables("VIP", "5000000")));
        assertInstanceOf(ChatAreaMatcher.NoMatch.class,
                ChatAreaMatcher.match("minimum spend VIP", List.of()));
        assertInstanceOf(ChatAreaMatcher.NoMatch.class,
                ChatAreaMatcher.match("minimum spend VIP", tables(null, "5000000")));
        assertInstanceOf(ChatAreaMatcher.NoMatch.class,
                ChatAreaMatcher.match("minimum spend !!!", tables("VIP", "5000000")));
    }

    @Test
    void analyzeMultiAreaPreservesOrderAndDeduplicatesExactAreas() {
        ChatAreaMatcher.MultiAreaAnalysis analysis = ChatAreaMatcher.analyzeMultiArea(
                "Minimum spend Bar Side dan VIP dan Bar Side berapa?",
                tables("VIP", "5000000", "Bar Side", "0"));

        assertEquals(List.of("Bar Side", "VIP"),
                analysis.exactAreas().stream().map(ChatAreaMatcher.AreaFacts::displayName).toList());
        assertTrue(analysis.partialDisplayNames().isEmpty());
        assertTrue(analysis.hasConjunctiveConnector());
        assertFalse(analysis.hasAlternativeConnector());
        assertFalse(analysis.hasAreaExclusionNegation());
    }

    @Test
    void analyzeMultiAreaDetectsAlternativeConnectorOnlyBetweenAreas() {
        ChatAreaMatcher.MultiAreaAnalysis alt = ChatAreaMatcher.analyzeMultiArea(
                "Bandingkan minimum spend VIP atau Main Floor?",
                tables("VIP", "5000000", "Main Floor", "0"));
        assertTrue(alt.hasAlternativeConnector());

        ChatAreaMatcher.MultiAreaAnalysis conj = ChatAreaMatcher.analyzeMultiArea(
                "VIP dan Bar Side tidak ada minimum spend kan?",
                tables("VIP", "5000000", "Bar Side", "0"));
        assertTrue(conj.hasConjunctiveConnector());
        assertFalse(conj.hasAlternativeConnector());
        assertFalse(conj.hasAreaExclusionNegation());
    }

    @Test
    void analyzeMultiAreaDetectsAreaExclusionWithoutBlockingPredicateNegation() {
        List<PublicTableInfo> rows = tables("VIP", "5000000", "Bar Side", "0");
        assertTrue(ChatAreaMatcher.analyzeMultiArea("Bukan VIP, Bar Side.", rows).hasAreaExclusionNegation());
        assertTrue(ChatAreaMatcher.analyzeMultiArea("VIP, bukan Bar Side.", rows).hasAreaExclusionNegation());
        assertFalse(ChatAreaMatcher.analyzeMultiArea(
                "VIP dan Bar Side tidak ada minimum spend kan?", rows).hasAreaExclusionNegation());
    }

    @Test
    void adjacentUnresolvedAreaCandidateMustBeCapitalizedAndNotMatchKnownArea() {
        List<PublicTableInfo> rows = tables("VIP", "5000000", "Bar Side", "0");

        assertTrue(ChatAreaMatcher.analyzeMultiArea("VIP Skybox", rows)
                .hasAdjacentUnresolvedAreaCandidate());
        assertTrue(ChatAreaMatcher.analyzeMultiArea("VIP with Skybox", rows)
                .hasAdjacentUnresolvedAreaCandidate());
        assertFalse(ChatAreaMatcher.analyzeMultiArea("VIP/Skybox", rows)
                .hasAdjacentUnresolvedAreaCandidate());
        assertFalse(ChatAreaMatcher.analyzeMultiArea("VIP / Skybox", rows)
                .hasAdjacentUnresolvedAreaCandidate());
        assertFalse(ChatAreaMatcher.analyzeMultiArea("VIP dengan Skybox", rows)
                .hasAdjacentUnresolvedAreaCandidate());
        assertFalse(ChatAreaMatcher.analyzeMultiArea("VIP with Bar", rows)
                .hasAdjacentUnresolvedAreaCandidate());
        assertFalse(ChatAreaMatcher.analyzeMultiArea("VIP, apa saja syaratnya?", rows)
                .hasAdjacentUnresolvedAreaCandidate());
        assertFalse(ChatAreaMatcher.analyzeMultiArea(
                "Do you have a minimum spend for VIP? I'm curious", rows)
                .hasAdjacentUnresolvedAreaCandidate());
        assertFalse(ChatAreaMatcher.analyzeMultiArea("VIP and what time do you open?", rows)
                .hasAdjacentUnresolvedAreaCandidate());
        assertFalse(ChatAreaMatcher.analyzeMultiArea("Is VIP, and the bar, open late?", rows)
                .hasAdjacentUnresolvedAreaCandidate());
    }
}

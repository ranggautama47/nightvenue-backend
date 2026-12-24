package com.nightvenue.api.chat;

import com.nightvenue.api.auth.AuthExceptions.VenueNotFound;
import com.nightvenue.api.businessday.BusinessDateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ChatServiceTests {

    private static final BigDecimal THETA = new BigDecimal("0.2663504950761663");
    private static final Instant FIXED_NOW = Instant.parse("2026-06-01T20:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final long VENUE_ID = 42L;
    private static final PublicVenueProfile VENUE =
            new PublicVenueProfile("Moon Harbor", "North District", "{\"mon\":[\"18:00\",\"02:00\"]}");

    private ChatRepository chatRepository;
    private ChatClassifierClient classifierClient;
    private ChatAnswerService answerService;
    private ChatFallbackMatcher fallbackMatcher;
    private ChatService service;

    @BeforeEach
    void setUp() {
        chatRepository = mock(ChatRepository.class);
        classifierClient = mock(ChatClassifierClient.class);
        answerService = mock(ChatAnswerService.class);
        fallbackMatcher = mock(ChatFallbackMatcher.class);

        ChatProperties props = new ChatProperties();
        props.setConfidenceThreshold(THETA);
        ChatRoutingPolicy routingPolicy = new ChatRoutingPolicy(props);

        service = new ChatService(
                chatRepository,
                classifierClient,
                routingPolicy,
                answerService,
                fallbackMatcher,
                FIXED_CLOCK
        );

        when(chatRepository.findActivePublicVenue(VENUE_ID)).thenReturn(Optional.of(VENUE));
        when(answerService.refusalAnswer()).thenReturn("Refusal");
        when(answerService.advancedAiRequiredAnswer()).thenReturn("Advanced AI required");
    }

    @Test
    void localIntentAtExactThetaRoutesLocalAndLogsAllFields() {
        when(classifierClient.classify("jam buka"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OPENING_HOURS, THETA, "v1"), 12));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.OPENING_HOURS, "jam buka"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Jam operasional: Senin 18:00-02:00"));

        ChatResponse response = service.handle(VENUE_ID, "jam buka");

        assertEquals("LOCAL", response.route());
        assertEquals("OPENING_HOURS", response.intent());
        assertEquals(0, THETA.compareTo(response.confidence()));
        assertEquals("v1", response.modelVersion());
        verify(answerService).answerLocalResult(VENUE_ID, VENUE, ChatIntent.OPENING_HOURS, "jam buka");

        ArgumentCaptor<ChatRouteLogEntry> captor = ArgumentCaptor.forClass(ChatRouteLogEntry.class);
        verify(chatRepository, times(1)).insertChatRouteLog(captor.capture());
        ChatRouteLogEntry log = captor.getValue();
        assertEquals(VENUE_ID, log.venueId());
        assertEquals("LOCAL", log.route());
        assertEquals("OPENING_HOURS", log.intent());
        assertEquals(0, THETA.compareTo(log.confidence()));
        assertTrue(log.mlAvailable());
        assertEquals(12, log.classifierMs());
        assertNull(log.llmProvider());
        assertNull(log.llmMs());
        assertNull(log.inputTokens());
        assertNull(log.outputTokens());
        assertNull(log.estimatedCostUsd());
        assertEquals(FIXED_NOW, log.createdAt());
    }

    @Test
    void localIntentJustBelowThetaRoutesAdvancedAiRequired() {
        BigDecimal below = new BigDecimal("0.2663504950761662");
        when(classifierClient.classify("jam buka"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OPENING_HOURS, below, "v1"), 10));

        ChatResponse response = service.handle(VENUE_ID, "jam buka");

        assertEquals("ADVANCED_AI_REQUIRED", response.route());
        verify(answerService, never()).answerLocalResult(anyLong(), any(), any(), anyString());
        verify(answerService).advancedAiRequiredAnswer();
        verify(chatRepository, times(1)).insertChatRouteLog(any());
    }

    @Test
    void advancedConversationAtConfidenceOneRoutesAdvancedAiRequired() {
        when(classifierClient.classify("rekomendasi"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.ADVANCED_CONVERSATION, BigDecimal.ONE, "v1"), 15));

        ChatResponse response = service.handle(VENUE_ID, "rekomendasi");

        assertEquals("ADVANCED_AI_REQUIRED", response.route());
        verify(answerService, never()).answerLocalResult(anyLong(), any(), any(), anyString());
        verify(answerService).advancedAiRequiredAnswer();
    }

    @Test
    void outOfScopeAtOrAboveThetaRoutesRefused() {
        when(classifierClient.classify("siapa presiden"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OUT_OF_SCOPE, THETA, "v1"), 8));

        ChatResponse response = service.handle(VENUE_ID, "siapa presiden");

        assertEquals("REFUSED", response.route());
        verify(answerService, never()).answerLocalResult(anyLong(), any(), any(), anyString());
        verify(answerService).refusalAnswer();
    }

    @Test
    void outOfScopeBelowThetaRoutesAdvancedAiRequired() {
        BigDecimal below = new BigDecimal("0.2663504950761662");
        when(classifierClient.classify("apa kabar"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OUT_OF_SCOPE, below, "v1"), 8));

        ChatResponse response = service.handle(VENUE_ID, "apa kabar");

        assertEquals("ADVANCED_AI_REQUIRED", response.route());
        verify(answerService, never()).answerLocalResult(anyLong(), any(), any(), anyString());
        verify(answerService).advancedAiRequiredAnswer();
    }

    @Test
    void classifierUnavailableWithFallbackMatchRoutesFallback() {
        when(classifierClient.classify("jam buka"))
                .thenReturn(new ChatClassifierOutcome(null, 2001));
        when(fallbackMatcher.match("jam buka"))
                .thenReturn(Optional.of(ChatFallbackCategory.OPENING_HOURS));
        when(answerService.answerFallbackResult(VENUE_ID, VENUE, ChatFallbackCategory.OPENING_HOURS, "jam buka"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Jam operasional fallback"));

        ChatResponse response = service.handle(VENUE_ID, "jam buka");

        assertEquals("FALLBACK", response.route());
        assertNull(response.intent());
        assertNull(response.confidence());
        assertNull(response.modelVersion());
        verify(answerService).answerFallbackResult(VENUE_ID, VENUE, ChatFallbackCategory.OPENING_HOURS, "jam buka");

        ArgumentCaptor<ChatRouteLogEntry> captor = ArgumentCaptor.forClass(ChatRouteLogEntry.class);
        verify(chatRepository, times(1)).insertChatRouteLog(captor.capture());
        ChatRouteLogEntry log = captor.getValue();
        assertEquals("FALLBACK", log.route());
        assertNull(log.intent());
        assertNull(log.confidence());
        assertFalse(log.mlAvailable());
        assertEquals(2001, log.classifierMs());
    }

    @Test
    void classifierUnavailableWithoutFallbackMatchRoutesAdvancedAiRequired() {
        when(classifierClient.classify("pertanyaan acak"))
                .thenReturn(new ChatClassifierOutcome(null, 50));
        when(fallbackMatcher.match("pertanyaan acak")).thenReturn(Optional.empty());

        ChatResponse response = service.handle(VENUE_ID, "pertanyaan acak");

        assertEquals("ADVANCED_AI_REQUIRED", response.route());
        assertNull(response.intent());
        assertNull(response.confidence());
        assertNull(response.modelVersion());

        ArgumentCaptor<ChatRouteLogEntry> captor = ArgumentCaptor.forClass(ChatRouteLogEntry.class);
        verify(chatRepository, times(1)).insertChatRouteLog(captor.capture());
        ChatRouteLogEntry log = captor.getValue();
        assertEquals("ADVANCED_AI_REQUIRED", log.route());
        assertNull(log.intent());
        assertNull(log.confidence());
        assertFalse(log.mlAvailable());
        assertEquals(50, log.classifierMs());
    }

    @Test
    void venueNotFoundThrowsWithoutCallingClassifierOrInsert() {
        when(chatRepository.findActivePublicVenue(999L)).thenReturn(Optional.empty());

        assertThrows(VenueNotFound.class, () -> service.handle(999L, "jam buka"));
        verifyNoInteractions(classifierClient);
        verify(chatRepository, never()).insertChatRouteLog(any());
    }

    @Test
    void routeLogInsertFailureThrowsChatServiceUnavailable() {
        when(classifierClient.classify("jam buka"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OPENING_HOURS, THETA, "v1"), 5));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.OPENING_HOURS, "jam buka"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Jam operasional"));
        doThrow(new DataAccessResourceFailureException("db down"))
                .when(chatRepository).insertChatRouteLog(any());

        assertThrows(ChatServiceUnavailable.class, () -> service.handle(VENUE_ID, "jam buka"));
    }

    @Test
    void chatRequestToStringRedactsMessage() {
        ChatRequest req = new ChatRequest(1L, "SUPER_SECRET_MESSAGE_123");
        String str = req.toString();
        assertFalse(str.contains("SUPER_SECRET_MESSAGE_123"));
        assertTrue(str.contains("1"));
    }

    @Test
    void localRoutePassesOriginalMessageToAnswerService() {
        when(classifierClient.classify("Minimum spend VIP berapa?"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.MINIMUM_SPEND, THETA, "v1"), 7));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "Minimum spend VIP berapa?"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Minimum spend area VIP Rp 5.000.000."));

        ChatResponse response = service.handle(VENUE_ID, "Minimum spend VIP berapa?");

        assertEquals("LOCAL", response.route());
        assertEquals("Minimum spend area VIP Rp 5.000.000.", response.answer());
        assertEquals(List.of(), response.quickReplies());
        verify(answerService).answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "Minimum spend VIP berapa?");
    }

    @Test
    void fallbackRoutePassesOriginalMessageToAnswerService() {
        when(classifierClient.classify("minimum spend vip berapa?"))
                .thenReturn(new ChatClassifierOutcome(null, 2001));
        when(fallbackMatcher.match("minimum spend vip berapa?"))
                .thenReturn(Optional.of(ChatFallbackCategory.MINIMUM_SPEND));
        when(answerService.answerFallbackResult(VENUE_ID, VENUE, ChatFallbackCategory.MINIMUM_SPEND,
                "minimum spend vip berapa?"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Minimum spend area VIP Rp 5.000.000."));

        ChatResponse response = service.handle(VENUE_ID, "minimum spend vip berapa?");

        assertEquals("FALLBACK", response.route());
        assertEquals("Minimum spend area VIP Rp 5.000.000.", response.answer());
        assertEquals(List.of(), response.quickReplies());
        verify(answerService).answerFallbackResult(VENUE_ID, VENUE, ChatFallbackCategory.MINIMUM_SPEND,
                "minimum spend vip berapa?");
    }

    @Test
    void localAndFallbackRoutesForwardQuickRepliesFromAnswerService() {
        List<QuickReply> chips = List.of(
                new QuickReply("Bar Side", "Berapa minimum spend area Bar Side?")
        );
        when(classifierClient.classify("minimum spend Bar berapa?"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.MINIMUM_SPEND, THETA, "v1"), 7));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend Bar berapa?"))
                .thenReturn(new ChatAnswerService.AnswerResult("Apakah yang Anda maksud area Bar Side?", chips));

        ChatResponse localResponse = service.handle(VENUE_ID, "minimum spend Bar berapa?");
        assertEquals("LOCAL", localResponse.route());
        assertEquals(chips, localResponse.quickReplies());

        when(classifierClient.classify("minimum spend Bar fallback?"))
                .thenReturn(new ChatClassifierOutcome(null, 2001));
        when(fallbackMatcher.match("minimum spend Bar fallback?"))
                .thenReturn(Optional.of(ChatFallbackCategory.MINIMUM_SPEND));
        when(answerService.answerFallbackResult(VENUE_ID, VENUE, ChatFallbackCategory.MINIMUM_SPEND,
                "minimum spend Bar fallback?"))
                .thenReturn(new ChatAnswerService.AnswerResult("Apakah yang Anda maksud area Bar Side?", chips));

        ChatResponse fallbackResponse = service.handle(VENUE_ID, "minimum spend Bar fallback?");
        assertEquals("FALLBACK", fallbackResponse.route());
        assertEquals(chips, fallbackResponse.quickReplies());
    }

    @Test
    void chatResponseNormalizesNullQuickRepliesToEmptyList() {
        ChatResponse response = new ChatResponse("ok", "LOCAL", "OPENING_HOURS", THETA, "v1", null);
        assertEquals(List.of(), response.quickReplies());
    }

    @Test
    void chatRequestToStringOmitsLastIntent() {
        ChatRequest req = new ChatRequest(1L, "VIP", "MINIMUM_SPEND");
        String str = req.toString();
        assertFalse(str.contains("MINIMUM_SPEND"));
        assertFalse(str.contains("lastIntent"));
        assertFalse(str.contains("VIP"));
        assertTrue(str.contains("1"));
    }

    @Test
    void minimumSpendContinuationOverridesEffectiveIntentWhileKeepingRawIntentInResponseAndLog() {
        List<PublicTableInfo> tables = List.of(
                new PublicTableInfo("VIP", 5_000_000L, "AVAILABLE"),
                new PublicTableInfo("Main Floor", 0L, "AVAILABLE"),
                new PublicTableInfo("Bar Side", 0L, "AVAILABLE")
        );
        when(chatRepository.findActivePublicTables(VENUE_ID)).thenReturn(tables);

        ChatAnswerService realAnswerService = new ChatAnswerService(
                chatRepository, mock(ChatVenueTimeRepository.class), mock(BusinessDateService.class));
        ChatProperties props = new ChatProperties();
        props.setConfidenceThreshold(THETA);
        ChatService serviceWithRealAnswers = new ChatService(
                chatRepository, classifierClient, new ChatRoutingPolicy(props),
                realAnswerService, fallbackMatcher, FIXED_CLOCK);

        when(classifierClient.classify("VIP"))
                .thenReturn(new ChatClassifierOutcome(new ChatClassification(ChatIntent.VENUE_AREA, THETA, "v1"), 5));
        when(classifierClient.classify("area Main Floor"))
                .thenReturn(new ChatClassifierOutcome(new ChatClassification(ChatIntent.VENUE_AREA, THETA, "v1"), 5));
        when(classifierClient.classify("area Bar Side"))
                .thenReturn(new ChatClassifierOutcome(new ChatClassification(ChatIntent.VENUE_AREA, THETA, "v1"), 5));

        ChatResponse vip = serviceWithRealAnswers.handle(VENUE_ID, "VIP", Optional.empty(), "MINIMUM_SPEND");
        assertEquals("LOCAL", vip.route());
        assertEquals("VENUE_AREA", vip.intent());
        assertTrue(vip.answer().contains("5.000.000"), "Expected VIP minimum spend price: " + vip.answer());

        ChatResponse mainFloor = serviceWithRealAnswers.handle(VENUE_ID, "area Main Floor", Optional.empty(), "MINIMUM_SPEND");
        assertEquals("LOCAL", mainFloor.route());
        assertEquals("VENUE_AREA", mainFloor.intent());
        assertFalse(mainFloor.answer().contains("Rp 0"), "Must not print Rp 0: " + mainFloor.answer());
        assertTrue(mainFloor.answer().contains("minimum spend"),
                "Expected minimum-spend answer for Main Floor: " + mainFloor.answer());

        ChatResponse barSide = serviceWithRealAnswers.handle(VENUE_ID, "area Bar Side", Optional.empty(), "MINIMUM_SPEND");
        assertEquals("LOCAL", barSide.route());
        assertEquals("VENUE_AREA", barSide.intent());
        assertFalse(barSide.answer().contains("Rp 0"), "Must not print Rp 0: " + barSide.answer());
        assertTrue(barSide.answer().contains("minimum spend"),
                "Expected minimum-spend answer for Bar Side: " + barSide.answer());

        ArgumentCaptor<ChatRouteLogEntry> captor = ArgumentCaptor.forClass(ChatRouteLogEntry.class);
        verify(chatRepository, times(3)).insertChatRouteLog(captor.capture());
        assertTrue(captor.getAllValues().stream().allMatch(log -> "VENUE_AREA".equals(log.intent())));
    }

    @Test
    void venueAreaQuestionWithoutAreaMatchDoesNotUseMinimumSpendContinuation() {
        String message = "Berapa pajak yang dikenakan di venue ini?";
        BigDecimal confidence = new BigDecimal("0.2799");
        when(chatRepository.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
                new PublicTableInfo("VIP", 5_000_000L, "AVAILABLE")
        ));
        when(classifierClient.classify(message))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.VENUE_AREA, confidence, "v1"), 7));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.VENUE_AREA, message))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Informasi venue tersedia."));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, message))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Minimum spend VIP Rp 5.000.000."));

        ChatResponse response = service.handle(VENUE_ID, message, Optional.empty(), "MINIMUM_SPEND");

        assertTrue(confidence.compareTo(THETA) > 0);
        assertEquals("LOCAL", response.route());
        assertEquals("VENUE_AREA", response.intent());
        assertFalse(response.answer().contains("5.000.000"));
        verify(chatRepository).findActivePublicTables(VENUE_ID);
        verify(answerService).answerLocalResult(VENUE_ID, VENUE, ChatIntent.VENUE_AREA, message);
        verify(answerService, never()).answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, message);
    }

    @Test
    void invalidOrMissingHintDoesNotOverrideVenueArea() {
        List<PublicTableInfo> tables = List.of(
                new PublicTableInfo("VIP", 5_000_000L, "AVAILABLE")
        );
        when(chatRepository.findActivePublicTables(VENUE_ID)).thenReturn(tables);
        when(classifierClient.classify("VIP"))
                .thenReturn(new ChatClassifierOutcome(new ChatClassification(ChatIntent.VENUE_AREA, THETA, "v1"), 5));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.VENUE_AREA, "VIP"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Area yang tersedia: VIP"));

        for (String hint : new String[]{null, "", "   ", "OPENING_HOURS", "minimum_spend"}) {
            ChatResponse response = service.handle(VENUE_ID, "VIP", Optional.empty(), hint);
            assertEquals("LOCAL", response.route());
            assertEquals("VENUE_AREA", response.intent());
            assertEquals("Area yang tersedia: VIP", response.answer());
        }
        verify(answerService, never()).answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "VIP");
    }

    @Test
    void validHintDoesNotOverrideNonLocalOrNonVenueAreaPaths() {
        BigDecimal below = new BigDecimal("0.2663504950761662");

        when(classifierClient.classify("Bar Side"))
                .thenReturn(new ChatClassifierOutcome(new ChatClassification(ChatIntent.OUT_OF_SCOPE, THETA, "v1"), 5));
        ChatResponse oos = service.handle(VENUE_ID, "Bar Side", Optional.empty(), "MINIMUM_SPEND");
        assertEquals("REFUSED", oos.route());
        assertEquals("OUT_OF_SCOPE", oos.intent());

        when(classifierClient.classify("VIP"))
                .thenReturn(new ChatClassifierOutcome(new ChatClassification(ChatIntent.ADVANCED_CONVERSATION, BigDecimal.ONE, "v1"), 5));
        ChatResponse adv = service.handle(VENUE_ID, "VIP", Optional.empty(), "MINIMUM_SPEND");
        assertEquals("ADVANCED_AI_REQUIRED", adv.route());
        assertEquals("ADVANCED_CONVERSATION", adv.intent());

        when(classifierClient.classify("area VIP"))
                .thenReturn(new ChatClassifierOutcome(new ChatClassification(ChatIntent.VENUE_AREA, below, "v1"), 5));
        ChatResponse belowTheta = service.handle(VENUE_ID, "area VIP", Optional.empty(), "MINIMUM_SPEND");
        assertEquals("ADVANCED_AI_REQUIRED", belowTheta.route());
        assertEquals("VENUE_AREA", belowTheta.intent());

        when(classifierClient.classify("VIP down"))
                .thenReturn(new ChatClassifierOutcome(null, 50));
        when(fallbackMatcher.match("VIP down")).thenReturn(Optional.empty());
        ChatResponse down = service.handle(VENUE_ID, "VIP down", Optional.empty(), "MINIMUM_SPEND");
        assertEquals("ADVANCED_AI_REQUIRED", down.route());
        assertNull(down.intent());

        verify(answerService, never()).answerLocalResult(anyLong(), any(), any(), anyString());
    }

    @Test
    void disallowedFillersAndUnsafeMessagesDoNotOverrideVenueArea() {
        List<PublicTableInfo> tables = List.of(
                new PublicTableInfo("VIP", 5_000_000L, "AVAILABLE"),
                new PublicTableInfo("Main Floor", 0L, "AVAILABLE")
        );
        when(chatRepository.findActivePublicTables(VENUE_ID)).thenReturn(tables);

        List<String> rejected = List.of(
                "VIP dong",
                "VIP, ya!",
                "VIP dan Main Floor",
                "VVIP",
                "bukan VIP",
                "VIP menu apa",
                "VIP ada promo",
                "VIP untuk reservasi",
                "alamat VIP"
        );
        for (String message : rejected) {
            when(classifierClient.classify(message))
                    .thenReturn(new ChatClassifierOutcome(new ChatClassification(ChatIntent.VENUE_AREA, THETA, "v1"), 5));
            when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.VENUE_AREA, message))
                    .thenReturn(ChatAnswerService.AnswerResult.plain("Area list"));

            ChatResponse response = service.handle(VENUE_ID, message, Optional.empty(), "MINIMUM_SPEND");
            assertEquals("LOCAL", response.route(), "Unexpected route for: " + message);
            assertEquals("VENUE_AREA", response.intent(), "Unexpected intent for: " + message);
            verify(answerService, never()).answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, message);
        }
    }
}

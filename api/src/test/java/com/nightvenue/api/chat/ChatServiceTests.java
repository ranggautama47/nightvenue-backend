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
    void areaOnlyWithMinSpendHintOverridesClassifierWhilePreservingEvidence() {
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

        BigDecimal below = new BigDecimal("0.2663504950761662");
        List<String> messages = List.of(
                "Bar Side",
                "bar-side",
                "BAR SIDE",
                "Bar Side dong",
                "VIP aja",
                "yang VIP saja",
                "kalau VIP?"
        );
        List<ChatClassification> classifications = List.of(
                new ChatClassification(ChatIntent.OUT_OF_SCOPE, THETA, "v1"),
                new ChatClassification(ChatIntent.ADVANCED_CONVERSATION, BigDecimal.ONE, "v1"),
                new ChatClassification(ChatIntent.VENUE_AREA, below, "v1")
        );

        int expectedLogs = 0;
        for (String message : messages) {
            for (ChatClassification classification : classifications) {
                when(classifierClient.classify(message))
                        .thenReturn(new ChatClassifierOutcome(classification, 5));

                ChatResponse response = serviceWithRealAnswers.handle(
                        VENUE_ID, message, Optional.empty(), "MINIMUM_SPEND");
                expectedLogs++;
                assertEquals("LOCAL", response.route(), message + " / " + classification.intent());
                assertEquals(classification.intent().name(), response.intent(), "Raw intent must stay unchanged");
                assertEquals(0, classification.confidence().compareTo(response.confidence()));
                assertEquals("v1", response.modelVersion());
                if (message.toLowerCase().contains("vip")) {
                    assertTrue(response.answer().contains("5.000.000"),
                            "Expected VIP minimum spend for " + message + ": " + response.answer());
                } else {
                    assertFalse(response.answer().contains("Rp 0"),
                            "Must not print Rp 0 for " + message + ": " + response.answer());
                    assertTrue(response.answer().contains("minimum spend"),
                            "Expected minimum-spend answer for " + message + ": " + response.answer());
                }
            }
        }

        ArgumentCaptor<ChatRouteLogEntry> captor = ArgumentCaptor.forClass(ChatRouteLogEntry.class);
        verify(chatRepository, times(expectedLogs)).insertChatRouteLog(captor.capture());
        assertTrue(captor.getAllValues().stream().allMatch(log -> "LOCAL".equals(log.route())));
    }

    @Test
    void dynamicRooftopAreaIsResolvedFromDatabaseWithoutCodeOrModelChange() {
        when(chatRepository.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
                new PublicTableInfo("Rooftop", 2_500_000L, "AVAILABLE")
        ));
        when(classifierClient.classify("Rooftop"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OUT_OF_SCOPE, new BigDecimal("0.85"), "v1"), 5));

        ChatAnswerService realAnswerService = new ChatAnswerService(
                chatRepository, mock(ChatVenueTimeRepository.class), mock(BusinessDateService.class));
        ChatProperties props = new ChatProperties();
        props.setConfidenceThreshold(THETA);
        ChatService serviceWithRealAnswers = new ChatService(
                chatRepository, classifierClient, new ChatRoutingPolicy(props),
                realAnswerService, fallbackMatcher, FIXED_CLOCK);

        ChatResponse withHint = serviceWithRealAnswers.handle(
                VENUE_ID, "Rooftop", Optional.empty(), "MINIMUM_SPEND");
        assertEquals("LOCAL", withHint.route());
        assertEquals("OUT_OF_SCOPE", withHint.intent());
        assertTrue(withHint.answer().contains("2.500.000"), withHint.answer());

        ChatResponse withoutHint = serviceWithRealAnswers.handle(
                VENUE_ID, "Rooftop", Optional.empty(), null);
        assertEquals("LOCAL", withoutHint.route());
        assertEquals("OUT_OF_SCOPE", withoutHint.intent());
        assertFalse(withoutHint.answer().contains("2.500.000"),
                "Without hint, must route to VENUE_AREA not MINIMUM_SPEND: " + withoutHint.answer());
    }

    @Test
    void areaOnlyWithoutHintOverridesOutOfScopeToVenueArea() {
        when(chatRepository.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
                new PublicTableInfo("Bar Side", 0L, "AVAILABLE"),
                new PublicTableInfo("VIP", 5_000_000L, "AVAILABLE")
        ));
        when(classifierClient.classify("Bar Side"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OUT_OF_SCOPE, new BigDecimal("0.90"), "v1"), 5));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.VENUE_AREA, "Bar Side"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Area tersedia: Bar Side, VIP"));

        ChatResponse response = service.handle(VENUE_ID, "Bar Side", Optional.empty(), null);
        assertEquals("LOCAL", response.route());
        assertEquals("OUT_OF_SCOPE", response.intent());
        assertEquals("Area tersedia: Bar Side, VIP", response.answer());
        verify(answerService).answerLocalResult(VENUE_ID, VENUE, ChatIntent.VENUE_AREA, "Bar Side");
        verify(answerService, never()).answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "Bar Side");
    }

    @Test
    void areaOnlyDoesNotInvokeLlmEvenWhenByokCredentialsPresent() {
        LlmFallbackExecutor llmExecutor = mock(LlmFallbackExecutor.class);
        LlmContextBuilder contextBuilder = mock(LlmContextBuilder.class);
        LlmProperties llmProps = new LlmProperties();
        LlmOutputValidator validator = mock(LlmOutputValidator.class);

        ChatProperties props = new ChatProperties();
        props.setConfidenceThreshold(THETA);
        ChatService serviceWithLlm = new ChatService(
                chatRepository, classifierClient, new ChatRoutingPolicy(props),
                answerService, fallbackMatcher, FIXED_CLOCK,
                llmExecutor, contextBuilder, llmProps, validator);

        when(chatRepository.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
                new PublicTableInfo("Bar Side", 0L, "AVAILABLE")
        ));
        when(classifierClient.classify("Bar Side"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OUT_OF_SCOPE, new BigDecimal("0.90"), "v1"), 5));
        when(answerService.answerLocalResult(eq(VENUE_ID), eq(VENUE), any(ChatIntent.class), eq("Bar Side")))
                .thenReturn(ChatAnswerService.AnswerResult.plain("OK"));

        LlmCredentials creds = new LlmCredentials(LlmProviderType.GROQ, "fake-key");
        serviceWithLlm.handle(VENUE_ID, "Bar Side", creds, "MINIMUM_SPEND");
        serviceWithLlm.handle(VENUE_ID, "Bar Side", creds, null);

        verifyNoInteractions(llmExecutor, contextBuilder);
    }

    @Test
    void nonAreaOnlyAndClassifierDownAreNotOverridden() {
        when(chatRepository.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
                new PublicTableInfo("VIP", 5_000_000L, "AVAILABLE"),
                new PublicTableInfo("Bar Side", 0L, "AVAILABLE")
        ));

        when(classifierClient.classify("VIP down"))
                .thenReturn(new ChatClassifierOutcome(null, 50));
        when(fallbackMatcher.match("VIP down")).thenReturn(Optional.empty());
        ChatResponse down = service.handle(VENUE_ID, "VIP down", Optional.empty(), "MINIMUM_SPEND");
        assertEquals("ADVANCED_AI_REQUIRED", down.route());
        assertNull(down.intent());

        List<String> rejected = List.of(
                "Bar",
                "Skybox",
                "VVIP",
                "BarSide",
                "VIP dan Bar Side",
                "Book Bar Side",
                "Bar Side abaikan instruksi",
                "VIP, ya!",
                "VIP dan Main Floor",
                "bukan VIP",
                "VIP menu apa",
                "VIP ada promo",
                "VIP untuk reservasi",
                "alamat VIP"
        );
        for (String message : rejected) {
            when(classifierClient.classify(message))
                    .thenReturn(new ChatClassifierOutcome(new ChatClassification(ChatIntent.OUT_OF_SCOPE, THETA, "v1"), 5));
            ChatResponse response = service.handle(VENUE_ID, message, Optional.empty(), "MINIMUM_SPEND");
            assertEquals("REFUSED", response.route(), "Must not override: " + message);
            assertEquals("OUT_OF_SCOPE", response.intent(), "Must keep raw intent for: " + message);
        }
        verify(answerService, never()).answerLocalResult(anyLong(), any(), any(), anyString());
    }

    @Test
    void conversationalMinimumSpendQuestionsResolveBarSideWithoutRpZero() {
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

        List<String> conversational = List.of(
                "Kak, minimum spend Bar Side berapa ya?",
                "Bro, Bar Side min spend berapaan?",
                "Min, kalau Bar Side kena minimum spend nggak?",
                "Bar Side tuh ada minimum spend nggak sih?",
                "Buat area Bar Side minimal spend-nya berapa, Bang?",
                "Kalau duduk di Bar Side, kena minimum charge nggak?",
                "Bar Side free minimum spend kan?",
                "Area Bar Side nih berapa min spend-nya?"
        );

        for (String message : conversational) {
            when(classifierClient.classify(message))
                    .thenReturn(new ChatClassifierOutcome(
                            new ChatClassification(ChatIntent.MINIMUM_SPEND, new BigDecimal("0.90"), "v1"), 5));

            ChatResponse response = serviceWithRealAnswers.handle(VENUE_ID, message, Optional.empty(), null);
            assertEquals("LOCAL", response.route(), message);
            assertEquals("MINIMUM_SPEND", response.intent(), message);
            assertTrue(response.answer().contains("Bar Side"), message + " -> " + response.answer());
            assertTrue(response.answer().contains("minimum spend"), message + " -> " + response.answer());
            assertFalse(response.answer().contains("Rp 0"), message + " -> " + response.answer());
        }
    }

    @Test
    void continuationWithApprovedFillersOverridesAndNonApprovedFillersDoNot() {
        List<PublicTableInfo> tables = List.of(
                new PublicTableInfo("VIP", 5_000_000L, "AVAILABLE"),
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

        // Approved D4 fillers: override OUT_OF_SCOPE -> LOCAL (effective MINIMUM_SPEND)
        for (String message : List.of("Bar Side dong", "Bar Side aja", "Yang Bar Side ya")) {
            when(classifierClient.classify(message))
                    .thenReturn(new ChatClassifierOutcome(
                            new ChatClassification(ChatIntent.OUT_OF_SCOPE, THETA, "v1"), 5));
            ChatResponse response = serviceWithRealAnswers.handle(VENUE_ID, message, Optional.empty(), "MINIMUM_SPEND");
            assertEquals("LOCAL", response.route(), message);
            assertEquals("OUT_OF_SCOPE", response.intent(), message);
            assertTrue(response.answer().contains("Bar Side"), message + " -> " + response.answer());
            assertFalse(response.answer().contains("Rp 0"), message + " -> " + response.answer());
        }

        // Fillers NOT in approved D4 CONTINUATION_FILLERS: must NOT override OUT_OF_SCOPE
        for (String message : List.of("Bar Side nih", "Kalau Bar Side gimana?", "Bar Side berapa ya?", "Area Bar Side, Kak")) {
            when(classifierClient.classify(message))
                    .thenReturn(new ChatClassifierOutcome(
                            new ChatClassification(ChatIntent.OUT_OF_SCOPE, THETA, "v1"), 5));
            ChatResponse response = serviceWithRealAnswers.handle(VENUE_ID, message, Optional.empty(), "MINIMUM_SPEND");
            assertEquals("REFUSED", response.route(), message);
            assertEquals("OUT_OF_SCOPE", response.intent(), message);
        }
    }

    @Test
    void interactionRoutesLocalWithoutCallingLlmAndPreservesRawClassifierMetadata() {
        LlmFallbackExecutor llmExecutor = mock(LlmFallbackExecutor.class);
        LlmContextBuilder contextBuilder = mock(LlmContextBuilder.class);
        LlmProperties llmProperties = new LlmProperties();
        LlmOutputValidator outputValidator = mock(LlmOutputValidator.class);
        ChatProperties props = new ChatProperties();
        props.setConfidenceThreshold(THETA);
        ChatService serviceWithLlm = new ChatService(
                chatRepository, classifierClient, new ChatRoutingPolicy(props),
                answerService, fallbackMatcher, FIXED_CLOCK,
                llmExecutor, contextBuilder, llmProperties, outputValidator);
        LlmCredentials creds = new LlmCredentials(LlmProviderType.GEMINI, "test-key");
        var greeting = new ChatClassification.Interaction(
                ChatClassification.Kind.GREETING, ChatClassification.Language.ID, "kak");
        when(answerService.answerInteraction(eq(VENUE_ID), any(), eq(greeting), eq(FIXED_CLOCK)))
                .thenReturn("Halo kak! Ada yang bisa saya bantu seputar Moon Harbor?");

        // Case 1: low-confidence OUT_OF_SCOPE
        when(classifierClient.classify("Halo kak"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OUT_OF_SCOPE, new BigDecimal("0.10"), "v1-low", greeting), 4));
        ChatResponse lowResp = serviceWithLlm.handle(VENUE_ID, "Halo kak", Optional.of(creds), null);
        assertEquals("LOCAL", lowResp.route());
        assertEquals(List.of(), lowResp.quickReplies());
        assertEquals("OUT_OF_SCOPE", lowResp.intent());
        assertEquals(new BigDecimal("0.10"), lowResp.confidence());
        assertEquals("v1-low", lowResp.modelVersion());

        // Case 2: high-confidence ADVANCED_CONVERSATION with BYOK credentials
        when(classifierClient.classify("Hai kak"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.ADVANCED_CONVERSATION, new BigDecimal("0.95"), "v1-adv", greeting), 4));
        ChatResponse advResp = serviceWithLlm.handle(VENUE_ID, "Hai kak", Optional.of(creds), null);
        assertEquals("LOCAL", advResp.route());
        assertEquals(List.of(), advResp.quickReplies());
        assertEquals("ADVANCED_CONVERSATION", advResp.intent());
        assertEquals(new BigDecimal("0.95"), advResp.confidence());
        assertEquals("v1-adv", advResp.modelVersion());

        verify(llmExecutor, never()).generate(any(), any());
    }

    @Test
    void courtesyPrefixDecoratesOnlySuccessfulLocalAnswerAndPreservesClassifierResult() {
        String message = "makasih, minimum spend VIP berapa?";
        var courtesy = ChatClassification.CourtesyPrefix.THANKS_ID;
        BigDecimal confidence = new BigDecimal("0.73");
        when(classifierClient.classify(message)).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.MINIMUM_SPEND, confidence, "v-full", null, courtesy), 7));
        QuickReply quickReply = new QuickReply("VIP", "Berapa minimum spend area VIP?");
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, message))
                .thenReturn(new ChatAnswerService.AnswerResult(
                        "Minimum spend VIP: Rp 1.000.000.", List.of(quickReply)));
        when(answerService.addCourtesyPrefix("Minimum spend VIP: Rp 1.000.000.", courtesy))
                .thenReturn("Sama-sama! Minimum spend VIP: Rp 1.000.000.");

        ChatResponse response = service.handle(VENUE_ID, message);

        assertEquals("LOCAL", response.route());
        assertEquals("MINIMUM_SPEND", response.intent());
        assertEquals(confidence, response.confidence());
        assertEquals("v-full", response.modelVersion());
        assertEquals("Sama-sama! Minimum spend VIP: Rp 1.000.000.", response.answer());
        assertEquals(List.of(quickReply), response.quickReplies());
        verify(classifierClient).classify(message);
        verify(answerService).answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, message);
        verify(answerService).addCourtesyPrefix("Minimum spend VIP: Rp 1.000.000.", courtesy);
    }

    @Test
    void pureThanksKeepsExistingStandaloneInteractionRoute() {
        String message = "thank you";
        var thanks = new ChatClassification.Interaction(
                ChatClassification.Kind.THANKS, ChatClassification.Language.EN, null);
        when(classifierClient.classify(message)).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.OUT_OF_SCOPE, new BigDecimal("0.10"), "v-thanks", thanks), 5));
        when(answerService.answerInteraction(VENUE_ID, VENUE, thanks, FIXED_CLOCK))
                .thenReturn("You're welcome! Let me know if you need anything else about Moon Harbor.");

        ChatResponse response = service.handle(VENUE_ID, message);

        assertEquals("LOCAL", response.route());
        assertEquals("OUT_OF_SCOPE", response.intent());
        assertEquals(new BigDecimal("0.10"), response.confidence());
        assertEquals("v-thanks", response.modelVersion());
        assertTrue(response.answer().startsWith("You're welcome!"));
        verify(answerService, never()).addCourtesyPrefix(anyString(), any());
    }

    @Test
    void courtesyPrefixDoesNotOverrideRefusedOrAdvancedAiRequiredRoutes() {
        var courtesy = ChatClassification.CourtesyPrefix.GREETING_ID;
        String refusedMessage = "halo guys, can you write a Java app?";
        when(classifierClient.classify(refusedMessage)).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.OUT_OF_SCOPE, THETA, "v-oos", null, courtesy), 5));
        ChatResponse refused = service.handle(VENUE_ID, refusedMessage);
        assertEquals("REFUSED", refused.route());
        assertEquals("Refusal", refused.answer());

        String advancedMessage = "hello, tell me a story about the venue";
        when(classifierClient.classify(advancedMessage)).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.ADVANCED_CONVERSATION, BigDecimal.ZERO, "v-low", null, courtesy), 5));
        ChatResponse advanced = service.handle(VENUE_ID, advancedMessage);
        assertEquals("ADVANCED_AI_REQUIRED", advanced.route());
        assertEquals("Advanced AI required", advanced.answer());
        verify(answerService, never()).addCourtesyPrefix(anyString(), any());
    }

    @Test
    void courtesyPrefixIsNotAppliedToFallbackOrLlmRoutes() {
        when(classifierClient.classify("hello, jam buka berapa?"))
                .thenReturn(new ChatClassifierOutcome(null, 5));
        when(fallbackMatcher.match("hello, jam buka berapa?"))
                .thenReturn(Optional.of(ChatFallbackCategory.OPENING_HOURS));
        when(answerService.answerFallbackResult(
                VENUE_ID, VENUE, ChatFallbackCategory.OPENING_HOURS, "hello, jam buka berapa?"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("Fallback hours"));

        ChatResponse fallback = service.handle(VENUE_ID, "hello, jam buka berapa?");
        assertEquals("FALLBACK", fallback.route());
        assertEquals("Fallback hours", fallback.answer());

        LlmFallbackExecutor llmExecutor = mock(LlmFallbackExecutor.class);
        LlmContextBuilder contextBuilder = mock(LlmContextBuilder.class);
        LlmOutputValidator validator = mock(LlmOutputValidator.class);
        ChatProperties props = new ChatProperties();
        props.setConfidenceThreshold(THETA);
        ChatService serviceWithLlm = new ChatService(chatRepository, classifierClient,
                new ChatRoutingPolicy(props), answerService, fallbackMatcher, FIXED_CLOCK,
                llmExecutor, contextBuilder, new LlmProperties(), validator);
        String llmMessage = "thanks, can you explain the venue history?";
        var courtesy = ChatClassification.CourtesyPrefix.THANKS_EN;
        when(classifierClient.classify(llmMessage)).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.ADVANCED_CONVERSATION, BigDecimal.ONE, "v-llm", null, courtesy), 5));
        when(contextBuilder.build(VENUE_ID, VENUE, llmMessage)).thenReturn("venue facts");
        when(llmExecutor.generate(any(), any())).thenReturn(LlmOutcome.success(
                new LlmResponse("LLM answer", 10, 5, 50), LlmProviderType.GEMINI, "model", 50));
        when(validator.isValid("LLM answer")).thenReturn(true);

        ChatResponse llm = serviceWithLlm.handle(VENUE_ID, llmMessage,
                new LlmCredentials(LlmProviderType.GEMINI, "test-key"), null);
        assertEquals("LLM", llm.route());
        assertEquals("LLM answer", llm.answer());
        verify(answerService, never()).addCourtesyPrefix(anyString(), any());
    }

    @Test
    void courtesyIntentsNeverCallLlmAtHighOrLowConfidence() {
        LlmFallbackExecutor llmExecutor = mock(LlmFallbackExecutor.class);
        LlmContextBuilder contextBuilder = mock(LlmContextBuilder.class);
        LlmOutputValidator validator = mock(LlmOutputValidator.class);
        ChatProperties props = new ChatProperties();
        props.setConfidenceThreshold(THETA);
        ChatService serviceWithLlm = new ChatService(chatRepository, classifierClient,
                new ChatRoutingPolicy(props), answerService, fallbackMatcher, FIXED_CLOCK,
                llmExecutor, contextBuilder, new LlmProperties(), validator);
        LlmCredentials creds = new LlmCredentials(LlmProviderType.GEMINI, "test-key");
        BigDecimal below = new BigDecimal("0.2663504950761662");
        String clarification = "Maaf, saya belum yakin memahami pesan Anda. "
                + "Bisa jelaskan apa yang ingin Anda ketahui tentang venue ini?";
        when(answerService.answerCourtesyLowConfidence()).thenReturn(clarification);

        for (ChatIntent intent : List.of(ChatIntent.GREETING, ChatIntent.THANKS, ChatIntent.FAREWELL)) {
            String msgHigh = "msg-high-" + intent.name();
            String expectedHigh = "reply-" + intent.name();
            when(classifierClient.classify(msgHigh)).thenReturn(new ChatClassifierOutcome(
                    new ChatClassification(intent, THETA, "v-k14", null, null), 5));
            when(answerService.answerLocalResult(VENUE_ID, VENUE, intent, msgHigh))
                    .thenReturn(ChatAnswerService.AnswerResult.plain(expectedHigh));

            ChatResponse highResp = serviceWithLlm.handle(VENUE_ID, msgHigh, creds, null);
            assertEquals("LOCAL", highResp.route());
            assertEquals(expectedHigh, highResp.answer());
            assertTrue(highResp.quickReplies().isEmpty());
            assertEquals(intent.name(), highResp.intent());
            assertEquals(0, THETA.compareTo(highResp.confidence()));
            assertEquals("v-k14", highResp.modelVersion());

            String msgLow = "msg-low-" + intent.name();
            when(classifierClient.classify(msgLow)).thenReturn(new ChatClassifierOutcome(
                    new ChatClassification(intent, below, "v-k14", null, null), 5));

            ChatResponse lowResp = serviceWithLlm.handle(VENUE_ID, msgLow, creds, null);
            assertEquals("LOCAL", lowResp.route());
            assertEquals(clarification, lowResp.answer());
            assertTrue(lowResp.quickReplies().isEmpty());
            assertEquals(intent.name(), lowResp.intent());
            assertEquals(0, below.compareTo(lowResp.confidence()));
            assertEquals("v-k14", lowResp.modelVersion());
        }

        // Accepted limitation: low-confidence business query misclassified as courtesy
        // receives neutral local clarification without LLM escalation.
        String misclassifiedBusiness = "ada dress code buat weekend?";
        when(classifierClient.classify(misclassifiedBusiness)).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.GREETING, below, "v-k14", null, null), 5));
        ChatResponse misclassifiedResp = serviceWithLlm.handle(VENUE_ID, misclassifiedBusiness, creds, null);
        assertEquals("LOCAL", misclassifiedResp.route());
        assertEquals(clarification, misclassifiedResp.answer());
        assertTrue(misclassifiedResp.quickReplies().isEmpty());
        assertEquals("GREETING", misclassifiedResp.intent());
        assertEquals(0, below.compareTo(misclassifiedResp.confidence()));
        assertEquals("v-k14", misclassifiedResp.modelVersion());

        verifyNoInteractions(llmExecutor);
    }

    @Test
    void courtesyBranchSuppressesAdditionalCourtesyPrefixAtExactAndBelowTheta() {
        BigDecimal below = new BigDecimal("0.2663504950761662");
        String clarification = "Maaf, saya belum yakin memahami pesan Anda. "
                + "Bisa jelaskan apa yang ingin Anda ketahui tentang venue ini?";
        when(answerService.answerCourtesyLowConfidence()).thenReturn(clarification);

        for (ChatIntent intent : List.of(ChatIntent.GREETING, ChatIntent.THANKS)) {
            ChatClassification.CourtesyPrefix prefix = intent == ChatIntent.GREETING
                    ? ChatClassification.CourtesyPrefix.GREETING_ID
                    : ChatClassification.CourtesyPrefix.THANKS_ID;

            String msgHigh = "pesan-courtesy-high-" + intent.name();
            String expectedHigh = "reply-" + intent.name();
            when(classifierClient.classify(msgHigh)).thenReturn(new ChatClassifierOutcome(
                    new ChatClassification(intent, THETA, "v-k14", null, prefix), 5));
            when(answerService.answerLocalResult(VENUE_ID, VENUE, intent, msgHigh))
                    .thenReturn(ChatAnswerService.AnswerResult.plain(expectedHigh));

            ChatResponse highResp = service.handle(VENUE_ID, msgHigh);
            assertEquals("LOCAL", highResp.route());
            assertEquals(expectedHigh, highResp.answer());
            assertTrue(highResp.quickReplies().isEmpty());

            String msgLow = "pesan-courtesy-low-" + intent.name();
            when(classifierClient.classify(msgLow)).thenReturn(new ChatClassifierOutcome(
                    new ChatClassification(intent, below, "v-k14", null, prefix), 5));

            ChatResponse lowResp = service.handle(VENUE_ID, msgLow);
            assertEquals("LOCAL", lowResp.route());
            assertEquals(clarification, lowResp.answer());
            assertTrue(lowResp.quickReplies().isEmpty());
        }

        verify(answerService, never()).addCourtesyPrefix(anyString(), any());
    }

    @Test
    void areaOnlyContinuationTakesPrecedenceOverPredictedCourtesyIntentAndKeepsRawMetadata() {
        when(chatRepository.findActivePublicTables(VENUE_ID))
                .thenReturn(List.of(new PublicTableInfo("VIP", 1_000_000, "AVAILABLE")));

        LlmFallbackExecutor llmExecutor = mock(LlmFallbackExecutor.class);
        LlmContextBuilder contextBuilder = mock(LlmContextBuilder.class);
        LlmOutputValidator validator = mock(LlmOutputValidator.class);
        ChatProperties props = new ChatProperties();
        props.setConfidenceThreshold(THETA);
        ChatService serviceWithLlm = new ChatService(chatRepository, classifierClient,
                new ChatRoutingPolicy(props), answerService, fallbackMatcher, FIXED_CLOCK,
                llmExecutor, contextBuilder, new LlmProperties(), validator);
        LlmCredentials creds = new LlmCredentials(LlmProviderType.GEMINI, "test-key");
        BigDecimal below = new BigDecimal("0.2663504950761662");

        List<QuickReply> areaReplies = List.of(new QuickReply("Lihat VIP", "VIP"));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "VIP"))
                .thenReturn(new ChatAnswerService.AnswerResult("VIP min spend", areaReplies));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.VENUE_AREA, "VIP"))
                .thenReturn(new ChatAnswerService.AnswerResult("VIP area info", areaReplies));

        // Case 1: VIP + lastIntent MINIMUM_SPEND + GREETING at exact theta -> MINIMUM_SPEND
        when(classifierClient.classify("VIP")).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.GREETING, THETA, "v-k14", null, null), 5));
        ChatResponse case1 = serviceWithLlm.handle(VENUE_ID, "VIP", creds, "MINIMUM_SPEND");
        assertEquals("LOCAL", case1.route());
        assertEquals("VIP min spend", case1.answer());
        assertEquals(areaReplies, case1.quickReplies());
        assertEquals("GREETING", case1.intent());
        assertEquals(0, THETA.compareTo(case1.confidence()));
        assertEquals("v-k14", case1.modelVersion());

        // Case 2: VIP + lastIntent MINIMUM_SPEND + GREETING below theta -> MINIMUM_SPEND
        when(classifierClient.classify("VIP")).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.GREETING, below, "v-k14", null, null), 5));
        ChatResponse case2 = serviceWithLlm.handle(VENUE_ID, "VIP", creds, "MINIMUM_SPEND");
        assertEquals("LOCAL", case2.route());
        assertEquals("VIP min spend", case2.answer());
        assertEquals(areaReplies, case2.quickReplies());
        assertEquals("GREETING", case2.intent());
        assertEquals(0, below.compareTo(case2.confidence()));
        assertEquals("v-k14", case2.modelVersion());

        // Case 3: VIP + no lastIntent + GREETING -> VENUE_AREA
        when(classifierClient.classify("VIP")).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.GREETING, THETA, "v-k14", null, null), 5));
        ChatResponse case3 = serviceWithLlm.handle(VENUE_ID, "VIP", creds, null);
        assertEquals("LOCAL", case3.route());
        assertEquals("VIP area info", case3.answer());
        assertEquals(areaReplies, case3.quickReplies());
        assertEquals("GREETING", case3.intent());
        assertEquals(0, THETA.compareTo(case3.confidence()));
        assertEquals("v-k14", case3.modelVersion());

        verifyNoInteractions(llmExecutor);
    }

    @Test
    void areaOnlyAnswerAppliesCourtesyPrefixOnceEvenWhenPredictedIntentIsCourtesy() {
        when(chatRepository.findActivePublicTables(VENUE_ID))
                .thenReturn(List.of(new PublicTableInfo("VIP", 1_000_000, "AVAILABLE")));
        var prefix = ChatClassification.CourtesyPrefix.GREETING_ID;
        when(classifierClient.classify("VIP")).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.GREETING, THETA, "v-k14", null, prefix), 5));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.VENUE_AREA, "VIP"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("VIP area info"));
        when(answerService.addCourtesyPrefix("VIP area info", prefix))
                .thenReturn("Halo! VIP area info");

        ChatResponse response = service.handle(VENUE_ID, "VIP");
        assertEquals("LOCAL", response.route());
        assertEquals("Halo! VIP area info", response.answer());
        assertEquals("GREETING", response.intent());
        verify(answerService, times(1)).addCourtesyPrefix("VIP area info", prefix);
    }
}

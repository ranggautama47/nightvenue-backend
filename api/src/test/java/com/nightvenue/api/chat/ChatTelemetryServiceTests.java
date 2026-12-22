package com.nightvenue.api.chat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ChatTelemetryServiceTests {

    private static final BigDecimal THETA = new BigDecimal("0.2663504950761663");
    private static final Instant FIXED_NOW = Instant.parse("2026-06-01T20:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final long VENUE_ID = 42L;
    private static final PublicVenueProfile VENUE =
            new PublicVenueProfile("Moon Harbor", "North District", "{\"mon\":[\"18:00\",\"02:00\"]}");
    private static final LlmCredentials GEMINI_CREDS =
            new LlmCredentials(LlmProviderType.GEMINI, "fake-gemini-key-for-tests-0001");
    private static final String GEMINI_MODEL = "gemini-4-hydrogen";
    private static final String GROQ_MODEL = "openai/gpt-oss-20b";

    private ChatRepository chatRepository;
    private ChatClassifierClient classifierClient;
    private ChatAnswerService answerService;
    private ChatFallbackMatcher fallbackMatcher;
    private ChatRoutingPolicy routingPolicy;
    private LlmFallbackExecutor llmFallbackExecutor;
    private LlmContextBuilder llmContextBuilder;
    private LlmProperties llmProperties;
    private LlmOutputValidator llmOutputValidator;
    private ChatService service;

    @BeforeEach
    void setUp() {
        chatRepository = mock(ChatRepository.class);
        classifierClient = mock(ChatClassifierClient.class);
        answerService = mock(ChatAnswerService.class);
        fallbackMatcher = mock(ChatFallbackMatcher.class);
        llmFallbackExecutor = mock(LlmFallbackExecutor.class);
        llmContextBuilder = mock(LlmContextBuilder.class);
        llmProperties = new LlmProperties();
        llmOutputValidator = new LlmOutputValidator(llmProperties);

        ChatProperties chatProps = new ChatProperties();
        chatProps.setConfidenceThreshold(THETA);
        routingPolicy = new ChatRoutingPolicy(chatProps);

        service = buildService(fixtureEstimator());

        when(chatRepository.findActivePublicVenue(VENUE_ID)).thenReturn(Optional.of(VENUE));
        when(answerService.refusalAnswer()).thenReturn("Refusal");
        when(answerService.advancedAiRequiredAnswer()).thenReturn("Advanced AI required");
        when(llmContextBuilder.build(anyLong(), any(), any())).thenReturn("Venue: Moon Harbor");
    }

    private ChatService buildService(LlmCostEstimator estimator) {
        return new ChatService(
                chatRepository,
                classifierClient,
                routingPolicy,
                answerService,
                fallbackMatcher,
                FIXED_CLOCK,
                llmFallbackExecutor,
                llmContextBuilder,
                llmProperties,
                llmOutputValidator,
                estimator);
    }

    private static LlmCostEstimator fixtureEstimator() {
        // TEST FIXTURE, not a real price
        LlmPricingProperties props = new LlmPricingProperties();
        props.setVersion("fixture-v1");
        props.setEntries(List.of(
                fixtureEntry(LlmProviderType.GEMINI, GEMINI_MODEL),
                fixtureEntry(LlmProviderType.GROQ, GROQ_MODEL)));
        return new LlmCostEstimator(props);
    }

    private static LlmPricingProperties.Entry fixtureEntry(LlmProviderType provider, String model) {
        LlmPricingProperties.Entry entry = new LlmPricingProperties.Entry();
        entry.setProvider(provider);
        entry.setModel(model);
        entry.setInputPerMillionUsd(new BigDecimal("1.000000"));
        entry.setOutputPerMillionUsd(new BigDecimal("2.000000"));
        return entry;
    }

    private void classifyAdvancedConversation() {
        when(classifierClient.classify(anyString()))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.ADVANCED_CONVERSATION, new BigDecimal("0.95"), "v1"), 15));
    }

    private ChatRouteLogEntry captureLog() {
        ArgumentCaptor<ChatRouteLogEntry> captor = ArgumentCaptor.forClass(ChatRouteLogEntry.class);
        verify(chatRepository).insertChatRouteLog(captor.capture());
        return captor.getValue();
    }

    @Test
    void localRouteRecordsNoLlmTelemetry() {
        when(classifierClient.classify("jam buka"))
                .thenReturn(new ChatClassifierOutcome(
                        new ChatClassification(ChatIntent.OPENING_HOURS, THETA, "v1"), 5));
        when(answerService.answerLocalResult(VENUE_ID, VENUE, ChatIntent.OPENING_HOURS, "jam buka"))
                .thenReturn(ChatAnswerService.AnswerResult.plain("18:00-02:00"));

        ChatResponse response = service.handle(VENUE_ID, "jam buka", GEMINI_CREDS);

        assertEquals("LOCAL", response.route());
        ChatRouteLogEntry log = captureLog();
        assertNull(log.llmProvider());
        assertNull(log.llmModel());
        assertNull(log.inputTokens());
        assertNull(log.outputTokens());
        assertNull(log.estimatedCostUsd());
        assertNull(log.pricingVersion());
    }

    @Test
    void llmSuccessRecordsModelTokensCostAndVersion() {
        classifyAdvancedConversation();
        when(llmFallbackExecutor.generate(eq(GEMINI_CREDS), any()))
                .thenReturn(LlmOutcome.success(
                        new LlmResponse("Coba Negroni di Moon Harbor.", 268, 85, 180L),
                        LlmProviderType.GEMINI, GEMINI_MODEL, 185L));

        ChatResponse response = service.handle(VENUE_ID, "rekomendasi koktail", GEMINI_CREDS);

        assertEquals("LLM", response.route());
        assertEquals("Coba Negroni di Moon Harbor.", response.answer());
        ChatRouteLogEntry log = captureLog();
        assertEquals("GEMINI", log.llmProvider());
        assertEquals(GEMINI_MODEL, log.llmModel());
        assertEquals(268, log.inputTokens());
        assertEquals(85, log.outputTokens());
        assertEquals(0, new BigDecimal("0.000438").compareTo(log.estimatedCostUsd()));
        assertEquals("fixture-v1", log.pricingVersion());
    }

    @Test
    void validatorRejectionRecordsBilledTokensModelAndCost() {
        classifyAdvancedConversation();
        when(llmFallbackExecutor.generate(eq(GEMINI_CREDS), any()))
                .thenReturn(LlmOutcome.success(
                        new LlmResponse("```json\n{\"bad\":true}\n```", 268, 85, 50L),
                        LlmProviderType.GEMINI, GEMINI_MODEL, 55L));

        ChatResponse response = service.handle(VENUE_ID, "rekomendasi koktail", GEMINI_CREDS);

        assertEquals("ADVANCED_AI_REQUIRED", response.route());
        assertEquals("Advanced AI required", response.answer());
        ChatRouteLogEntry log = captureLog();
        assertEquals("GEMINI", log.llmProvider());
        assertEquals(GEMINI_MODEL, log.llmModel());
        assertEquals(268, log.inputTokens());
        assertEquals(85, log.outputTokens());
        assertEquals(0, new BigDecimal("0.000438").compareTo(log.estimatedCostUsd()));
        assertEquals("fixture-v1", log.pricingVersion());
    }

    @Test
    void executorFailureLeavesTelemetryNull() {
        classifyAdvancedConversation();
        when(llmFallbackExecutor.generate(eq(GEMINI_CREDS), any()))
                .thenReturn(LlmOutcome.failure(LlmFailureKind.PROVIDER_UNAVAILABLE, 120L));

        ChatResponse response = service.handle(VENUE_ID, "rekomendasi koktail", GEMINI_CREDS);

        assertEquals("ADVANCED_AI_REQUIRED", response.route());
        ChatRouteLogEntry log = captureLog();
        assertEquals("GEMINI", log.llmProvider());
        assertNotNull(log.llmMs());
        assertNull(log.llmModel());
        assertNull(log.inputTokens());
        assertNull(log.outputTokens());
        assertNull(log.estimatedCostUsd());
        assertNull(log.pricingVersion());
    }

    @Test
    void fallbackSecondModelWinsIsRecorded() {
        classifyAdvancedConversation();
        when(llmFallbackExecutor.generate(eq(GEMINI_CREDS), any()))
                .thenReturn(LlmOutcome.success(
                        new LlmResponse("Jawaban dari model kedua.", 268, 85, 180L),
                        LlmProviderType.GROQ, GROQ_MODEL, 185L));

        service.handle(VENUE_ID, "rekomendasi koktail", GEMINI_CREDS);

        ChatRouteLogEntry log = captureLog();
        assertEquals("GROQ", log.llmProvider());
        assertEquals(GROQ_MODEL, log.llmModel());
        assertEquals(268, log.inputTokens());
        assertEquals(85, log.outputTokens());
        assertEquals(0, new BigDecimal("0.000438").compareTo(log.estimatedCostUsd()));
    }

    @Test
    void unsetRateRecordsTokensButNoCostOrVersion() {
        service = buildService(new LlmCostEstimator(new LlmPricingProperties()));
        classifyAdvancedConversation();
        when(llmFallbackExecutor.generate(eq(GEMINI_CREDS), any()))
                .thenReturn(LlmOutcome.success(
                        new LlmResponse("ok", 268, 85, 180L),
                        LlmProviderType.GEMINI, GEMINI_MODEL, 185L));

        service.handle(VENUE_ID, "rekomendasi koktail", GEMINI_CREDS);

        ChatRouteLogEntry log = captureLog();
        assertEquals(GEMINI_MODEL, log.llmModel());
        assertEquals(268, log.inputTokens());
        assertEquals(85, log.outputTokens());
        assertNull(log.estimatedCostUsd());
        assertNull(log.pricingVersion());
    }

    @Test
    void executorThrowsLeavesTelemetryNullExceptProviderAndTiming() {
        classifyAdvancedConversation();
        when(llmFallbackExecutor.generate(eq(GEMINI_CREDS), any()))
                .thenThrow(new IllegalStateException("boom"));

        ChatResponse response = service.handle(VENUE_ID, "rekomendasi koktail", GEMINI_CREDS);

        assertEquals("ADVANCED_AI_REQUIRED", response.route());
        ChatRouteLogEntry log = captureLog();
        assertEquals("GEMINI", log.llmProvider());
        assertNotNull(log.llmMs());
        assertNull(log.llmModel());
        assertNull(log.inputTokens());
        assertNull(log.outputTokens());
        assertNull(log.estimatedCostUsd());
        assertNull(log.pricingVersion());
    }

    @Test
    void routeLogToStringOmitsKeyAndCustomerMessage() {
        String message = "CUSTOMER_MESSAGE_PROBE_9f3a";
        classifyAdvancedConversation();
        when(llmFallbackExecutor.generate(eq(GEMINI_CREDS), any()))
                .thenReturn(LlmOutcome.success(
                        new LlmResponse("ok", 268, 85, 180L),
                        LlmProviderType.GEMINI, GEMINI_MODEL, 185L));

        service.handle(VENUE_ID, message, GEMINI_CREDS);

        String printed = captureLog().toString();
        assertFalse(printed.contains(GEMINI_CREDS.apiKey()));
        assertFalse(printed.contains(message));
    }
}

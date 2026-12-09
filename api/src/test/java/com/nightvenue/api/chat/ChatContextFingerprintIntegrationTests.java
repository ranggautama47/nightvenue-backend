package com.nightvenue.api.chat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatContextFingerprintIntegrationTests {

    private static final long VENUE_ID = 42L;
    private static final String CONTEXT = "Venue context sentinel: private venue facts";
    private static final String MESSAGE = "Customer message sentinel: private question";
    private static final String FAKE_KEY = "fake-unit-test-key-only";
    private static final PublicVenueProfile VENUE =
            new PublicVenueProfile("Venue", "Address", "{}");

    @ParameterizedTest
    @EnumSource(LlmProviderType.class)
    void recordsDigestOfExactContextPassedThroughSelectedAdapter(LlmProviderType provider)
            throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ChatRepository repository = spy(new ChatRepository(jdbc));
        doReturn(Optional.of(VENUE)).when(repository).findActivePublicVenue(VENUE_ID);

        AtomicReference<String> insertedSql = new AtomicReference<>();
        AtomicReference<Object[]> insertedValues = new AtomicReference<>();
        doAnswer(invocation -> {
            insertedSql.set(invocation.getArgument(0));
            insertedValues.set(Arrays.copyOfRange(
                    invocation.getArguments(), 1, invocation.getArguments().length));
            return 1;
        }).when(jdbc).update(anyString(), any(Object[].class));

        LlmProperties properties = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);
        LlmResponse providerResponse = new LlmResponse("A plain text answer.", 3, 2, 5L);
        when(gemini.generate(any(), any(), anyString(), anyInt())).thenReturn(providerResponse);
        when(groq.generate(any(), any(), anyString(), anyInt())).thenReturn(providerResponse);
        LlmFallbackExecutor executor = new LlmFallbackExecutor(properties, gemini, groq);

        ChatClassifierClient classifier = mock(ChatClassifierClient.class);
        when(classifier.classify(MESSAGE)).thenReturn(new ChatClassifierOutcome(
                new ChatClassification(ChatIntent.ADVANCED_CONVERSATION,
                        new BigDecimal("0.95"), "test"), 2));
        ChatAnswerService answers = mock(ChatAnswerService.class);
        when(answers.advancedAiRequiredAnswer()).thenReturn("Advanced AI required");
        LlmContextBuilder contextBuilder = mock(LlmContextBuilder.class);
        when(contextBuilder.build(eq(VENUE_ID), eq(VENUE), eq(MESSAGE))).thenReturn(CONTEXT);
        ChatProperties chatProperties = new ChatProperties();
        chatProperties.setConfidenceThreshold(new BigDecimal("0.26635"));
        ChatRoutingPolicy routing = new ChatRoutingPolicy(chatProperties);
        LlmOutputValidator validator = new LlmOutputValidator(properties);
        ChatService service = new ChatService(repository, classifier, routing, answers,
                mock(ChatFallbackMatcher.class), Clock.systemUTC(), executor,
                contextBuilder, properties, validator);
        LlmCredentials credentials = new LlmCredentials(provider, FAKE_KEY);

        ChatResponse response = service.handle(VENUE_ID, MESSAGE, credentials);

        assertEquals("LLM", response.route());
        assertEquals("A plain text answer.", response.answer());
        ArgumentCaptor<LlmRequest> requestCaptor = ArgumentCaptor.forClass(LlmRequest.class);
        if (provider == LlmProviderType.GROQ) {
            verify(groq).generate(eq(credentials), requestCaptor.capture(), anyString(), anyInt());
            verifyNoInteractions(gemini);
        } else {
            verify(gemini).generate(eq(credentials), requestCaptor.capture(), anyString(), anyInt());
            verifyNoInteractions(groq);
        }
        assertEquals(CONTEXT, requestCaptor.getValue().venueContext());
        assertEquals(MESSAGE, requestCaptor.getValue().userMessage());

        ArgumentCaptor<ChatRouteLogEntry> logCaptor = ArgumentCaptor.forClass(ChatRouteLogEntry.class);
        verify(repository).insertChatRouteLog(logCaptor.capture());
        ChatRouteLogEntry log = logCaptor.getValue();
        String expectedHash = sha256(CONTEXT);
        assertEquals(expectedHash, log.contextSha256());
        assertEquals(15, insertedValues.get().length);
        assertEquals(expectedHash, insertedValues.get()[14]);
        assertTrue(insertedSql.get().contains("context_sha256"));

        String persistedTelemetry = log + insertedSql.get() + Arrays.toString(insertedValues.get());
        assertFalse(persistedTelemetry.contains(CONTEXT));
        assertFalse(persistedTelemetry.contains(MESSAGE));
        assertFalse(persistedTelemetry.contains(FAKE_KEY));
    }

    private static String sha256(String value) throws Exception {
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return java.util.HexFormat.of().formatHex(digest);
    }
}

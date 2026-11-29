package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LlmRoundDTests {

    private static final LlmRequest REQUEST = new LlmRequest(
            "Be concise.", "Venue: Moon Harbor", "Recommend a cocktail.", 2048);

    @Test
    void modelDefaultsAndOutputLimitUseApprovedRoundDValues() {
        LlmProperties properties = new LlmProperties();
        assertEquals(2048, properties.getMaxOutputTokens());
        assertEquals(4000, properties.getMaxContextCodePoints());
        assertEquals(java.util.List.of(
                "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite"),
                properties.getGeminiModels());
        assertEquals(java.util.List.of(
                "openai/gpt-oss-20b", "openai/gpt-oss-120b"),
                properties.getGroqModels());
        assertFalse(new LlmOutputValidator(properties).isValid("x".repeat(1501)));
    }

    @Test
    void geminiRateLimitFallsBackToNextDistinctGeminiModel() {
        LlmProperties properties = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);
        LlmProviderException first = new LlmProviderException(LlmFailureKind.PROVIDER_RATE_LIMITED);
        LlmResponse success = new LlmResponse("ok", 10, 20, 5);

        when(gemini.generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt()))
                .thenThrow(first);
        when(gemini.generate(any(), eq(REQUEST), eq("gemini-3.8-flash"), anyInt()))
                .thenReturn(success);

        LlmFallbackExecutor executor = new LlmFallbackExecutor(properties, gemini, groq);
        LlmOutcome outcome = executor.generate(
                new LlmCredentials(LlmProviderType.GEMINI, "gemini-key"), REQUEST);

        assertTrue(outcome.succeeded());
        assertEquals("gemini-3.8-flash", outcome.model());
        assertEquals("ok", outcome.response().text());
        verify(gemini, times(1)).generate(any(), eq(REQUEST),
                eq("gemini-4-hydrogen"), anyInt());
        verify(gemini, times(1)).generate(any(), eq(REQUEST),
                eq("gemini-3.8-flash"), anyInt());
        verifyNoInteractions(groq);
    }

    @Test
    void allGeminiRateLimitsRemainTerminalRateLimitAndNeverCrossProviders() {
        LlmProperties properties = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        when(gemini.generate(any(), eq(REQUEST), anyString(), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.PROVIDER_RATE_LIMITED));

        LlmFallbackExecutor executor = new LlmFallbackExecutor(properties, gemini, groq);
        LlmOutcome outcome = executor.generate(
                new LlmCredentials(LlmProviderType.GEMINI, "gemini-key"), REQUEST);

        assertFalse(outcome.succeeded());
        assertEquals(LlmFailureKind.PROVIDER_RATE_LIMITED, outcome.failureKind());
        verify(gemini, times(3)).generate(any(), eq(REQUEST), anyString(), anyInt());
        verifyNoInteractions(groq);
    }

    @Test
    void groqUsesOnlyConfiguredGroqListAndNeverCallsGemini() {
        LlmProperties properties = new LlmProperties();
        properties.setGroqModels(java.util.List.of(
                "openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.8-27b"));
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        when(groq.generate(any(), eq(REQUEST), eq("openai/gpt-oss-20b"), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.PROVIDER_UNAVAILABLE));
        when(groq.generate(any(), eq(REQUEST), eq("openai/gpt-oss-120b"), anyInt()))
                .thenReturn(new LlmResponse("ok", 10, 20, 5));

        LlmOutcome outcome = new LlmFallbackExecutor(properties, gemini, groq).generate(
                new LlmCredentials(LlmProviderType.GROQ, "groq-key"), REQUEST);

        assertTrue(outcome.succeeded());
        assertEquals("openai/gpt-oss-120b", outcome.model());
        verifyNoInteractions(gemini);
    }
}

package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LlmFallbackExecutorTests {

    private static final String FAKE_GEMINI_KEY = "test-key-do-not-use-0001";
    private static final String FAKE_GROQ_KEY = "test-key-do-not-use-0002";
    private static final LlmRequest REQUEST = new LlmRequest(
            "Be concise.", "Venue: Moon Harbor", "Recommend a cocktail.", 2048);

    @Test
    void defaultsMatchApprovedOrderAndExcludeQwen() {
        LlmProperties props = new LlmProperties();
        assertEquals(List.of("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite"),
                props.getGeminiModels());
        assertEquals(List.of("openai/gpt-oss-20b", "openai/gpt-oss-120b"),
                props.getGroqModels());
        assertFalse(props.getGroqModels().contains("qwen/qwen3.8-27b"));
    }

    @Test
    void qwenAttemptedOnlyWhenExplicitlyConfiguredAsThirdGroqModel() {
        LlmProperties props = new LlmProperties();
        props.setGroqModels(List.of("openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.8-27b"));
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        when(groq.generate(any(), eq(REQUEST), eq("openai/gpt-oss-20b"), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.PROVIDER_UNAVAILABLE));
        when(groq.generate(any(), eq(REQUEST), eq("openai/gpt-oss-120b"), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.PROVIDER_RATE_LIMITED));
        when(groq.generate(any(), eq(REQUEST), eq("qwen/qwen3.8-27b"), anyInt()))
                .thenReturn(new LlmResponse("ok", 10, 20, 5));

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq)
                .generate(new LlmCredentials(LlmProviderType.GROQ, FAKE_GROQ_KEY), REQUEST);

        assertTrue(outcome.succeeded());
        assertEquals("qwen/qwen3.8-27b", outcome.model());
        verifyNoInteractions(gemini);
    }

    @ParameterizedTest
    @EnumSource(value = LlmFailureKind.class,
            names = {"PROVIDER_RATE_LIMITED", "PROVIDER_UNAVAILABLE", "MALFORMED_RESPONSE"})
    void fallbackEligibleKindsAdvanceToNextDistinctModel(LlmFailureKind kind) {
        LlmProperties props = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        when(gemini.generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt()))
                .thenThrow(new LlmProviderException(kind));
        when(gemini.generate(any(), eq(REQUEST), eq("gemini-3.8-flash"), anyInt()))
                .thenReturn(new LlmResponse("fallback ok", 5, 5, 10));

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertTrue(outcome.succeeded());
        assertEquals("gemini-3.8-flash", outcome.model());
        verify(gemini, times(2)).generate(any(), eq(REQUEST), anyString(), anyInt());
        verifyNoInteractions(groq);
    }

    @ParameterizedTest
    @EnumSource(value = LlmFailureKind.class,
            names = {"KEY_REJECTED", "BULKHEAD_FULL", "BLOCKED_OUTPUT", "EMPTY_OUTPUT", "TRUNCATED_OUTPUT"})
    void terminalKindsStopAfterSingleAttempt(LlmFailureKind kind) {
        LlmProperties props = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        when(gemini.generate(any(), eq(REQUEST), anyString(), anyInt()))
                .thenThrow(new LlmProviderException(kind));

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertFalse(outcome.succeeded());
        assertEquals(kind, outcome.failureKind());
        verify(gemini, times(1)).generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt());
        verifyNoInteractions(groq);
    }

    @Test
    void capsAtThreeAttemptsDeduplicatesModelsAndReturnsLastFailureKind() {
        LlmProperties props = new LlmProperties();
        props.setGeminiModels(List.of("m1", "m1", "m2", "m3", "m4"));
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        when(gemini.generate(any(), eq(REQUEST), eq("m1"), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.PROVIDER_UNAVAILABLE));
        when(gemini.generate(any(), eq(REQUEST), eq("m2"), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.PROVIDER_RATE_LIMITED));
        when(gemini.generate(any(), eq(REQUEST), eq("m3"), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.MALFORMED_RESPONSE));

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertFalse(outcome.succeeded());
        assertEquals(LlmFailureKind.MALFORMED_RESPONSE, outcome.failureKind());
        verify(gemini, times(1)).generate(any(), eq(REQUEST), eq("m1"), anyInt());
        verify(gemini, times(1)).generate(any(), eq(REQUEST), eq("m2"), anyInt());
        verify(gemini, times(1)).generate(any(), eq(REQUEST), eq("m3"), anyInt());
        verify(gemini, never()).generate(any(), eq(REQUEST), eq("m4"), anyInt());
    }

    @Test
    void shrinksAttemptTimeoutAndStopsOnDeadlineExhaustion() {
        LlmProperties props = new LlmProperties();
        props.setTimeoutMs(10000);
        props.setTotalDeadlineMs(15000);
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        AtomicLong nowNanos = new AtomicLong(1_000_000_000L);
        List<Integer> seenTimeouts = new ArrayList<>();

        when(gemini.generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt()))
                .thenAnswer(inv -> {
                    seenTimeouts.add(inv.getArgument(3));
                    nowNanos.addAndGet(7_000L * 1_000_000L);
                    throw new LlmProviderException(LlmFailureKind.PROVIDER_UNAVAILABLE);
                });
        when(gemini.generate(any(), eq(REQUEST), eq("gemini-3.8-flash"), anyInt()))
                .thenAnswer(inv -> {
                    seenTimeouts.add(inv.getArgument(3));
                    nowNanos.addAndGet(9_000L * 1_000_000L);
                    throw new LlmProviderException(LlmFailureKind.PROVIDER_UNAVAILABLE);
                });

        LlmFallbackExecutor executor = new LlmFallbackExecutor(props, gemini, groq, nowNanos::get);
        LlmOutcome outcome = executor.generate(
                new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertFalse(outcome.succeeded());
        assertEquals(LlmFailureKind.TIMEOUT, outcome.failureKind());
        assertEquals(List.of(10000, 8000), seenTimeouts);
        verify(gemini, never()).generate(any(), eq(REQUEST), eq("gemini-3.5-flash-lite"), anyInt());
    }

    @Test
    void timeoutOnFirstModelFallsBackToNextWhenDeadlineRemains() {
        LlmProperties props = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);
        AtomicLong nowNanos = new AtomicLong(1_000_000_000L);

        when(gemini.generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt()))
                .thenAnswer(inv -> {
                    nowNanos.addAndGet(3_000L * 1_000_000L);
                    throw new LlmProviderException(LlmFailureKind.TIMEOUT);
                });
        when(gemini.generate(any(), eq(REQUEST), eq("gemini-3.8-flash"), anyInt()))
                .thenReturn(new LlmResponse("timeout fallback ok", 5, 5, 10));

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq, nowNanos::get)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertTrue(outcome.succeeded());
        assertEquals("gemini-3.8-flash", outcome.model());
        verify(gemini, times(1)).generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt());
        verify(gemini, times(1)).generate(any(), eq(REQUEST), eq("gemini-3.8-flash"), anyInt());
    }

    @Test
    void attemptTimeoutShrinksToRemainingDeadline() {
        LlmProperties props = new LlmProperties();
        props.setTimeoutMs(10000);
        props.setTotalDeadlineMs(15000);
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);
        AtomicLong nowNanos = new AtomicLong(1_000_000_000L);
        List<Integer> seenTimeouts = new ArrayList<>();

        when(gemini.generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt()))
                .thenAnswer(inv -> {
                    seenTimeouts.add(inv.getArgument(3));
                    nowNanos.addAndGet(7_000L * 1_000_000L);
                    throw new LlmProviderException(LlmFailureKind.TIMEOUT);
                });
        when(gemini.generate(any(), eq(REQUEST), eq("gemini-3.8-flash"), anyInt()))
                .thenAnswer(inv -> {
                    seenTimeouts.add(inv.getArgument(3));
                    return new LlmResponse("ok", 5, 5, 10);
                });

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq, nowNanos::get)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertTrue(outcome.succeeded());
        assertEquals(List.of(10000, 8000), seenTimeouts);
        assertEquals("gemini-3.8-flash", outcome.model());
    }

    @Test
    void noNextModelCallWhenDeadlineExhaustedAfterTimeout() {
        LlmProperties props = new LlmProperties();
        props.setTimeoutMs(10000);
        props.setTotalDeadlineMs(15000);
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);
        AtomicLong nowNanos = new AtomicLong(1_000_000_000L);

        when(gemini.generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt()))
                .thenAnswer(inv -> {
                    nowNanos.addAndGet(15_000L * 1_000_000L);
                    throw new LlmProviderException(LlmFailureKind.TIMEOUT);
                });

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq, nowNanos::get)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertFalse(outcome.succeeded());
        assertEquals(LlmFailureKind.TIMEOUT, outcome.failureKind());
        verify(gemini, times(1)).generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt());
        verify(gemini, never()).generate(any(), eq(REQUEST), eq("gemini-3.8-flash"), anyInt());
    }

    @Test
    void timeoutOnFinalAllowedModelIsTerminal() {
        LlmProperties props = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        when(gemini.generate(any(), eq(REQUEST), eq("gemini-4-hydrogen"), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.TIMEOUT));
        when(gemini.generate(any(), eq(REQUEST), eq("gemini-3.8-flash"), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.TIMEOUT));
        when(gemini.generate(any(), eq(REQUEST), eq("gemini-3.5-flash-lite"), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.TIMEOUT));

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertFalse(outcome.succeeded());
        assertEquals(LlmFailureKind.TIMEOUT, outcome.failureKind());
        verify(gemini, times(3)).generate(any(), eq(REQUEST), anyString(), anyInt());
    }

    @Test
    void geminiTimeoutNeverCallsGroq() {
        LlmProperties props = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        when(gemini.generate(any(), eq(REQUEST), anyString(), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.TIMEOUT));

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertFalse(outcome.succeeded());
        assertEquals(LlmFailureKind.TIMEOUT, outcome.failureKind());
        verifyNoInteractions(groq);
    }

    @Test
    void noModelIsCalledTwiceAcrossTimeoutUnavailableSuccess() {
        LlmProperties props = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);
        List<String> sequence = new ArrayList<>();

        when(gemini.generate(any(), eq(REQUEST), anyString(), anyInt()))
                .thenAnswer(inv -> {
                    String model = inv.getArgument(2);
                    sequence.add(model);
                    if ("gemini-4-hydrogen".equals(model)) {
                        throw new LlmProviderException(LlmFailureKind.TIMEOUT);
                    }
                    if ("gemini-3.8-flash".equals(model)) {
                        throw new LlmProviderException(LlmFailureKind.PROVIDER_UNAVAILABLE);
                    }
                    return new LlmResponse("ok", 5, 5, 10);
                });

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertTrue(outcome.succeeded());
        assertEquals(List.of("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite"),
                sequence);
        assertEquals(sequence.size(), new java.util.HashSet<>(sequence).size());
        verifyNoInteractions(groq);
    }

    @Test
    void totalElapsedNeverExceedsDeadline() {
        LlmProperties props = new LlmProperties();
        props.setTimeoutMs(10000);
        props.setTotalDeadlineMs(15000);
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);
        AtomicLong nowNanos = new AtomicLong(1_000_000_000L);
        AtomicLong consumedMs = new AtomicLong();

        when(gemini.generate(any(), eq(REQUEST), anyString(), anyInt()))
                .thenAnswer(inv -> {
                    int timeoutMs = inv.getArgument(3);
                    consumedMs.addAndGet(timeoutMs);
                    nowNanos.addAndGet(timeoutMs * 1_000_000L);
                    throw new LlmProviderException(LlmFailureKind.TIMEOUT);
                });

        LlmOutcome outcome = new LlmFallbackExecutor(props, gemini, groq, nowNanos::get)
                .generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertFalse(outcome.succeeded());
        assertEquals(LlmFailureKind.TIMEOUT, outcome.failureKind());
        assertTrue(consumedMs.get() <= props.getTotalDeadlineMs());
        verify(gemini, times(2)).generate(any(), eq(REQUEST), anyString(), anyInt());
    }

    @Test
    void isolatesProvidersAndHandlesUnexpectedRuntimeExceptionWithoutLeakingMessage() {
        LlmProperties props = new LlmProperties();
        GeminiAdapter gemini = mock(GeminiAdapter.class);
        GroqAdapter groq = mock(GroqAdapter.class);

        when(gemini.generate(any(), eq(REQUEST), anyString(), anyInt()))
                .thenThrow(new RuntimeException("INTERNAL_SECRET_DIAGNOSTIC"));

        LlmFallbackExecutor executor = new LlmFallbackExecutor(props, gemini, groq);
        LlmOutcome outcome = executor.generate(
                new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), REQUEST);

        assertFalse(outcome.succeeded());
        assertEquals(LlmFailureKind.PROVIDER_UNAVAILABLE, outcome.failureKind());
        assertFalse(outcome.toString().contains("INTERNAL_SECRET_DIAGNOSTIC"));
        verify(gemini, times(1)).generate(any(), eq(REQUEST), anyString(), anyInt());
        verifyNoInteractions(groq);

        when(groq.generate(argThat(c -> FAKE_GROQ_KEY.equals(c.apiKey())), eq(REQUEST), anyString(), anyInt()))
                .thenReturn(new LlmResponse("groq ok", 1, 1, 2));
        LlmOutcome groqOutcome = executor.generate(
                new LlmCredentials(LlmProviderType.GROQ, FAKE_GROQ_KEY), REQUEST);
        assertTrue(groqOutcome.succeeded());
        verify(gemini, times(1)).generate(any(), any(), anyString(), anyInt());
    }
}

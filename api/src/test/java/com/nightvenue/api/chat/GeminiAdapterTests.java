package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class GeminiAdapterTests {

    private static final String SENTINEL = "NV_BYOK_SENTINEL_9xKq2";
    private static final String OTHER_KEY = "NV_OTHER_KEY_4mNp8";
    private static final LlmCredentials CREDS = new LlmCredentials(LlmProviderType.GEMINI, SENTINEL);
    private static final LlmRequest REQUEST = new LlmRequest(
            "Be helpful and concise.",
            "Venue: Moon Harbor",
            "What cocktails do you recommend?",
            256
    );

    @Test
    void hydrogenAndFlashModelsSendApprovedThinkingConfigShape() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props),
                    "gemini-4-hydrogen", stub.baseUrl());

            for (String model : java.util.List.of(
                    "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite")) {
                stub.respond(200, "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}");
                adapter.generate(CREDS, REQUEST, model);
                JsonNode json = JsonMapper.builder().build().readTree(stub.lastRequest().body());
                JsonNode thinking = json.at("/generationConfig/thinkingConfig");
                if ("gemini-4-hydrogen".equals(model)) {
                    assertEquals("MEDIUM", thinking.get("thinkingLevel").stringValue());
                    assertTrue(json.at("/generationConfig/temperature").isMissingNode());
                    assertTrue(json.at("/generationConfig/topP").isMissingNode());
                    assertTrue(json.at("/generationConfig/topK").isMissingNode());
                } else {
                    assertTrue(thinking.isMissingNode());
                }
                assertFalse(json.toString().contains("thinkingBudget"));
                assertFalse(json.toString().contains("MINIMAL"));
                assertEquals(256, json.at("/generationConfig/maxOutputTokens").intValue());
                assertEquals(REQUEST.systemInstruction(),
                        json.at("/systemInstruction/parts/0/text").stringValue());
                String userTurn = json.at("/contents/0/parts/0/text").stringValue();
                assertTrue(userTurn.contains(REQUEST.venueContext()));
                assertTrue(userTurn.contains(REQUEST.userMessage()));
                assertFalse(json.toString().contains(SENTINEL));
            }
        }
    }

    @Test
    void publicConstructorRejectsEmptyModelList() {
        LlmProperties props = new LlmProperties();
        props.setGeminiModels(java.util.List.of());
        assertThrows(IllegalStateException.class,
                () -> new GeminiAdapter(props, new LlmBulkhead(props)));
    }

    @Test
    void successParsesPartsThoughtsAndUsageVariants() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            LlmBulkhead bulkhead = new LlmBulkhead(props);
            GeminiAdapter adapter = new GeminiAdapter(props, bulkhead, "gemini-4-hydrogen", stub.baseUrl());

            stub.respond(200, """
                    {
                      "candidates": [{
                        "finishReason": "STOP",
                        "content": {
                          "parts": [
                            {"text": "hidden thought", "thought": true},
                            {"text": "Try the "},
                            {"text": "Negroni."}
                          ]
                        }
                      }],
                      "usageMetadata": {
                        "promptTokenCount": 42,
                        "candidatesTokenCount": 10,
                        "thoughtsTokenCount": 5
                      }
                    }
                    """);

            LlmResponse withThoughts = adapter.generate(CREDS, REQUEST);
            assertEquals("Try the Negroni.", withThoughts.text());
            assertEquals(42, withThoughts.inputTokens());
            assertEquals(15, withThoughts.outputTokens());
            assertTrue(withThoughts.latencyMs() >= 0);

            stub.respond(200, """
                    {
                      "candidates": [{
                        "finishReason": "STOP",
                        "content": {"parts": [{"text": "Only candidates."}]}
                      }],
                      "usageMetadata": {
                        "promptTokenCount": 20,
                        "candidatesTokenCount": 7
                      }
                    }
                    """);
            LlmResponse withoutThoughts = adapter.generate(CREDS, REQUEST);
            assertEquals("Only candidates.", withoutThoughts.text());
            assertEquals(20, withoutThoughts.inputTokens());
            assertEquals(7, withoutThoughts.outputTokens());

            stub.respond(200, """
                    {
                      "candidates": [{
                        "finishReason": "STOP",
                        "content": {"parts": [{"text": "No usage."}]}
                      }]
                    }
                    """);
            LlmResponse withoutUsage = adapter.generate(CREDS, REQUEST);
            assertEquals("No usage.", withoutUsage.text());
            assertNull(withoutUsage.inputTokens());
            assertNull(withoutUsage.outputTokens());
        }
    }

    @Test
    void wireFormatSendsExpectedPathHeadersAndBodyWithoutKeyLeak() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props), "gemini-4-hydrogen", stub.baseUrl());
            stub.respond(200, """
                    {"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"ok"}]}}]}
                    """);

            adapter.generate(CREDS, REQUEST);

            LlmProviderStub.RecordedRequest recorded = stub.lastRequest();
            assertEquals("POST", recorded.method());
            assertEquals("/v1beta/models/gemini-4-hydrogen:generateContent", recorded.path());
            assertEquals(SENTINEL, recorded.header("x-goog-api-key"));
            assertNull(recorded.header("authorization"));
            assertEquals("application/json", recorded.header("content-type"));
            assertTrue(recorded.body().contains("Be helpful and concise."));
            assertTrue(recorded.body().contains("256"));
            JsonNode json = JsonMapper.builder().build().readTree(recorded.body());
            assertEquals("MEDIUM", json.at("/generationConfig/thinkingConfig/thinkingLevel").stringValue());
            assertEquals(256, json.at("/generationConfig/maxOutputTokens").intValue());
            assertTrue(json.at("/systemInstruction/parts/0/text").stringValue()
                    .contains("Be helpful"));
            assertTrue(json.at("/contents/0/parts/0/text").stringValue()
                    .contains("Moon Harbor"));
            assertFalse(json.toString().contains("thinkingBudget"));
            assertFalse(json.toString().contains("MINIMAL"));
            assertFalse(recorded.body().contains(SENTINEL));
            assertFalse(recorded.path().contains(SENTINEL));
        }
    }

    @Test
    void statusMappingMatchesContract() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props), "gemini-4-hydrogen", stub.baseUrl());

            assertFailureStatus(stub, adapter, 401, "{}", LlmFailureKind.KEY_REJECTED);
            assertFailureStatus(stub, adapter, 403, "{}", LlmFailureKind.KEY_REJECTED);
            assertFailureStatus(stub, adapter, 400, "{\"error\":{\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}", LlmFailureKind.KEY_REJECTED);
            assertFailureStatus(stub, adapter, 400, "{\"error\":{\"message\":\"bad request\"}}", LlmFailureKind.PROVIDER_UNAVAILABLE);
            assertFailureStatus(stub, adapter, 429, "{}", LlmFailureKind.PROVIDER_RATE_LIMITED);
            assertFailureStatus(stub, adapter, 500, "{}", LlmFailureKind.PROVIDER_UNAVAILABLE);
            assertFailureStatus(stub, adapter, 503, "{}", LlmFailureKind.PROVIDER_UNAVAILABLE);
            assertFailureStatus(stub, adapter, 204, "", LlmFailureKind.MALFORMED_RESPONSE);
        }
    }

    @Test
    void bodyParsingFailuresMapToExpectedKinds() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props), "gemini-4-hydrogen", stub.baseUrl());

            assertFailureStatus(stub, adapter, 200, "{bad json", LlmFailureKind.MALFORMED_RESPONSE);
            assertFailureStatus(stub, adapter, 200, "[]", LlmFailureKind.MALFORMED_RESPONSE);
            assertFailureStatus(stub, adapter, 200, "", LlmFailureKind.MALFORMED_RESPONSE);
            assertFailureStatus(stub, adapter, 200, "{}", LlmFailureKind.EMPTY_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"candidates\":[]}", LlmFailureKind.EMPTY_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"   \"}]}}]}", LlmFailureKind.EMPTY_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}", LlmFailureKind.BLOCKED_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"candidates\":[{\"finishReason\":\"SAFETY\",\"content\":{\"parts\":[]}}]}", LlmFailureKind.BLOCKED_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\",\"content\":{\"parts\":[{\"text\":\"cut\"}]}}]}", LlmFailureKind.TRUNCATED_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}", LlmFailureKind.MALFORMED_RESPONSE);
            assertFailureStatus(stub, adapter, 200, "{\"candidates\":[{\"finishReason\":\"OTHER_UNKNOWN\"}]}", LlmFailureKind.MALFORMED_RESPONSE);
        }
    }

    @Test
    void responseSizeLimitEnforcedForContentLengthAndChunked() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            props.setMaxResponseBytes(4096);
            props.setTimeoutMs(3000);
            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props), "gemini-4-hydrogen", stub.baseUrl());

            String baseJson = "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}";
            int pad = 4096 - baseJson.getBytes(StandardCharsets.UTF_8).length;
            String exact = baseJson + " ".repeat(pad);
            stub.respond(200, exact);
            assertEquals("ok", adapter.generate(CREDS, REQUEST).text());

            stub.respond(200, exact + " ");
            assertFailure(adapter, LlmFailureKind.MALFORMED_RESPONSE);

            byte[] overChunked = (exact + " ").getBytes(StandardCharsets.UTF_8);
            stub.respondChunked(200, overChunked);
            assertFailure(adapter, LlmFailureKind.MALFORMED_RESPONSE);

            byte[] huge = ("{\"text\":\"" + "x".repeat(4096 * 100) + "\"}").getBytes(StandardCharsets.UTF_8);
            stub.respondChunked(200, huge);
            long started = System.nanoTime();
            assertFailure(adapter, LlmFailureKind.MALFORMED_RESPONSE);
            long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
            assertTrue(elapsedMs < 3000L);
        }
    }

    @Test
    void timeoutsAndConnectionRefusedAreHandledQuickly() throws Exception {
        LlmProperties props = new LlmProperties();
        props.setTimeoutMs(1000);
        props.setConnectTimeoutMs(500);

        try (LlmProviderStub stub = new LlmProviderStub()) {
            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props), "gemini-4-hydrogen", stub.baseUrl());
            stub.respond(200, "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}");
            stub.delayBody(2500);
            long started = System.nanoTime();
            assertFailure(adapter, LlmFailureKind.TIMEOUT);
            assertTrue((System.nanoTime() - started) / 1_000_000L < 2500L);
        }

        try (LlmProviderStub stub = new LlmProviderStub()) {
            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props), "gemini-4-hydrogen", stub.baseUrl());
            stub.respond(200, "{}");
            stub.delayHeaders(2500);
            assertFailure(adapter, LlmFailureKind.TIMEOUT);
        }

        String closedUrl;
        try (LlmProviderStub closedStub = new LlmProviderStub()) {
            closedUrl = closedStub.baseUrl();
        }
        GeminiAdapter closedAdapter = new GeminiAdapter(props, new LlmBulkhead(props), "gemini-4-hydrogen", closedUrl);
        long started = System.nanoTime();
        LlmProviderException ex = assertThrows(LlmProviderException.class, () -> closedAdapter.generate(CREDS, REQUEST));
        assertNull(ex.getCause());
        assertTrue(ex.kind() == LlmFailureKind.PROVIDER_UNAVAILABLE || ex.kind() == LlmFailureKind.TIMEOUT);
        assertFalse(ex.getMessage().contains(SENTINEL));
        assertTrue((System.nanoTime() - started) / 1_000_000L < 2000L);
    }

    @Test
    void redirectIsNeverFollowed() throws Exception {
        try (LlmProviderStub stubA = new LlmProviderStub();
             LlmProviderStub stubB = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props), "gemini-4-hydrogen", stubA.baseUrl());
            stubA.respondRedirect(302, stubB.baseUrl() + "/target");

            assertFailure(adapter, LlmFailureKind.PROVIDER_UNAVAILABLE);
            assertEquals(0, stubB.requestCount());
        }
    }

    @Test
    void providerIsolationRejectsOtherProviderWithoutTouchingStubOrBulkhead() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            LlmBulkhead bulkhead = new LlmBulkhead(props);
            GeminiAdapter adapter = new GeminiAdapter(props, bulkhead, "gemini-4-hydrogen", stub.baseUrl());
            LlmCredentials wrong = new LlmCredentials(LlmProviderType.GROQ, OTHER_KEY);

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> adapter.generate(wrong, REQUEST));
            assertFalse(ex.getMessage().contains(OTHER_KEY));
            assertEquals(0, stub.requestCount());
            assertEquals(props.getMaxConcurrencyGlobal(), bulkhead.availableGlobal());
        }
    }

    @Test
    void constructorValidatesModelIdentifier() {
        LlmProperties props = new LlmProperties();
        LlmBulkhead bulkhead = new LlmBulkhead(props);

        for (String badModel : new String[]{"", "a/b", "a?b", "a:b", "a b", "bad model"}) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new GeminiAdapter(props, bulkhead, badModel, "http://127.0.0.1:1"));
            if (!badModel.isEmpty()) {
                assertFalse(ex.getMessage().contains(badModel));
            }
        }
    }

    @Test
    void bulkheadIntegrationRejectsConcurrentCallAndReleasesOnSuccessAndFailure() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            props.setMaxConcurrencyGlobal(1);
            props.setMaxConcurrencyPerProvider(1);
            props.setTimeoutMs(5000);
            LlmBulkhead bulkhead = new LlmBulkhead(props);
            GeminiAdapter adapter = new GeminiAdapter(props, bulkhead, "gemini-4-hydrogen", stub.baseUrl());

            stub.respond(200, "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"first\"}]}}]}");
            stub.delayBody(1500);

            CompletableFuture<LlmResponse> firstCall = CompletableFuture.supplyAsync(() -> adapter.generate(CREDS, REQUEST));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (stub.requestCount() < 1 && System.nanoTime() < deadline) {
                Thread.sleep(10);
            }
            assertEquals(1, stub.requestCount());

            assertFailure(adapter, LlmFailureKind.BULKHEAD_FULL);
            assertEquals(1, stub.requestCount());

            assertEquals("first", firstCall.get(5, TimeUnit.SECONDS).text());
            assertEquals(1, bulkhead.availableGlobal());

            stub.delayBody(0);
            assertEquals("first", adapter.generate(CREDS, REQUEST).text());

            stub.respond(500, "{}");
            assertFailure(adapter, LlmFailureKind.PROVIDER_UNAVAILABLE);
            assertEquals(1, bulkhead.availableGlobal());
        }
    }

    private static void assertFailureStatus(
            LlmProviderStub stub,
            GeminiAdapter adapter,
            int status,
            String body,
            LlmFailureKind expected) {
        stub.respond(status, body);
        assertFailure(adapter, expected);
    }

    private static void assertFailure(GeminiAdapter adapter, LlmFailureKind expected) {
        LlmProviderException ex = assertThrows(LlmProviderException.class, () -> adapter.generate(CREDS, REQUEST));
        assertNull(ex.getCause());
        assertEquals(expected, ex.kind());
        assertEquals(expected.name(), ex.getMessage());
        assertFalse(ex.getMessage().contains(SENTINEL));
    }
}

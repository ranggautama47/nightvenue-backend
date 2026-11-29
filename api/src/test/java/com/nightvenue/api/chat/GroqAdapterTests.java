package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class GroqAdapterTests {

    private static final String SENTINEL = "NV_BYOK_SENTINEL_9xKq2";
    private static final String OTHER_KEY = "NV_OTHER_KEY_4mNp8";
    private static final LlmCredentials CREDS = new LlmCredentials(LlmProviderType.GROQ, SENTINEL);
    private static final LlmRequest REQUEST = new LlmRequest(
            "Be helpful and concise.",
            "Venue: Moon Harbor",
            "What cocktails do you recommend?",
            256
    );

    @Test
    void successParsesContentIgnoresReasoningAndHandlesUsageVariants() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            GroqAdapter adapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", stub.baseUrl());

            stub.respond(200, """
                    {
                      "choices": [{
                        "finish_reason": "stop",
                        "message": {
                          "content": "Try the Negroni.",
                          "reasoning": "internal chain of thought"
                        }
                      }],
                      "usage": {
                        "prompt_tokens": 30,
                        "completion_tokens": 12
                      }
                    }
                    """);

            LlmResponse withUsage = adapter.generate(CREDS, REQUEST);
            assertEquals("Try the Negroni.", withUsage.text());
            assertEquals(30, withUsage.inputTokens());
            assertEquals(12, withUsage.outputTokens());
            assertTrue(withUsage.latencyMs() >= 0);

            stub.respond(200, """
                    {
                      "choices": [{
                        "finish_reason": "stop",
                        "message": {"content": "No usage."}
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
            GroqAdapter adapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", stub.baseUrl());
            stub.respond(200, """
                    {"choices":[{"finish_reason":"stop","message":{"content":"ok"}}]}
                    """);

            adapter.generate(CREDS, REQUEST);

            LlmProviderStub.RecordedRequest recorded = stub.lastRequest();
            assertEquals("POST", recorded.method());
            assertEquals("/openai/v1/chat/completions", recorded.path());
            assertEquals("Bearer " + SENTINEL, recorded.header("authorization"));
            assertNull(recorded.header("x-goog-api-key"));
            assertEquals("application/json", recorded.header("content-type"));
            assertTrue(recorded.body().contains("Be helpful and concise."));
            assertTrue(recorded.body().contains("256"));
            assertTrue(recorded.body().contains("openai/gpt-oss-20b"));
            assertTrue(recorded.body().contains("\"stream\":false"));
            assertFalse(recorded.body().contains(SENTINEL));
            assertFalse(recorded.path().contains(SENTINEL));
        }
    }

    @Test
    void perCallModelWireFormatUsesJsonFieldsAndNeverLeaksKey() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            GroqAdapter adapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", stub.baseUrl());
            stub.respond(200, """
                    {"choices":[{"finish_reason":"stop","message":{"content":"ok"}}]}
                    """);

            adapter.generate(CREDS, REQUEST, "openai/gpt-oss-120b");

            LlmProviderStub.RecordedRequest recorded = stub.lastRequest();
            assertEquals("Bearer " + SENTINEL, recorded.header("authorization"));
            JsonNode json = JsonMapper.builder().build().readTree(recorded.body());
            assertEquals("openai/gpt-oss-120b", json.get("model").stringValue());
            assertEquals(256, json.get("max_completion_tokens").intValue());
            assertFalse(json.get("stream").booleanValue());
            assertFalse(json.toString().contains(SENTINEL));
        }
    }

    @Test
    void publicConstructorRejectsEmptyModelList() {
        LlmProperties props = new LlmProperties();
        props.setGroqModels(java.util.List.of());
        assertThrows(IllegalStateException.class,
                () -> new GroqAdapter(props, new LlmBulkhead(props)));
    }

    @Test
    void statusMappingMatchesContract() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            GroqAdapter adapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", stub.baseUrl());

            assertFailureStatus(stub, adapter, 401, "{}", LlmFailureKind.KEY_REJECTED);
            assertFailureStatus(stub, adapter, 403, "{}", LlmFailureKind.KEY_REJECTED);
            assertFailureStatus(stub, adapter, 400, "{}", LlmFailureKind.PROVIDER_UNAVAILABLE);
            assertFailureStatus(stub, adapter, 422, "{}", LlmFailureKind.PROVIDER_UNAVAILABLE);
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
            GroqAdapter adapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", stub.baseUrl());

            assertFailureStatus(stub, adapter, 200, "{bad json", LlmFailureKind.MALFORMED_RESPONSE);
            assertFailureStatus(stub, adapter, 200, "[]", LlmFailureKind.MALFORMED_RESPONSE);
            assertFailureStatus(stub, adapter, 200, "", LlmFailureKind.MALFORMED_RESPONSE);
            assertFailureStatus(stub, adapter, 200, "{}", LlmFailureKind.EMPTY_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"choices\":[]}", LlmFailureKind.EMPTY_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{}}]}", LlmFailureKind.EMPTY_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"  \"}}]}", LlmFailureKind.EMPTY_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"choices\":[{\"finish_reason\":\"content_filter\",\"message\":{\"content\":\"\"}}]}", LlmFailureKind.BLOCKED_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"cut\"}}]}", LlmFailureKind.TRUNCATED_OUTPUT);
            assertFailureStatus(stub, adapter, 200, "{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}", LlmFailureKind.MALFORMED_RESPONSE);
            assertFailureStatus(stub, adapter, 200, "{\"choices\":[{\"finish_reason\":\"tool_calls\",\"message\":{\"content\":null}}]}", LlmFailureKind.MALFORMED_RESPONSE);
        }
    }

    @Test
    void responseSizeLimitEnforcedForContentLengthAndChunked() throws Exception {
        try (LlmProviderStub stub = new LlmProviderStub()) {
            LlmProperties props = new LlmProperties();
            props.setMaxResponseBytes(4096);
            props.setTimeoutMs(3000);
            GroqAdapter adapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", stub.baseUrl());

            String baseJson = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"ok\"}}]}";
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
            GroqAdapter adapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", stub.baseUrl());
            stub.respond(200, "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"ok\"}}]}");
            stub.delayBody(2500);
            long started = System.nanoTime();
            assertFailure(adapter, LlmFailureKind.TIMEOUT);
            assertTrue((System.nanoTime() - started) / 1_000_000L < 2500L);
        }

        try (LlmProviderStub stub = new LlmProviderStub()) {
            GroqAdapter adapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", stub.baseUrl());
            stub.respond(200, "{}");
            stub.delayHeaders(2500);
            assertFailure(adapter, LlmFailureKind.TIMEOUT);
        }

        String closedUrl;
        try (LlmProviderStub closedStub = new LlmProviderStub()) {
            closedUrl = closedStub.baseUrl();
        }
        GroqAdapter closedAdapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", closedUrl);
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
            GroqAdapter adapter = new GroqAdapter(props, new LlmBulkhead(props), "openai/gpt-oss-20b", stubA.baseUrl());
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
            GroqAdapter adapter = new GroqAdapter(props, bulkhead, "openai/gpt-oss-20b", stub.baseUrl());
            LlmCredentials wrong = new LlmCredentials(LlmProviderType.GEMINI, OTHER_KEY);

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> adapter.generate(wrong, REQUEST));
            assertFalse(ex.getMessage().contains(OTHER_KEY));
            assertEquals(0, stub.requestCount());
            assertEquals(props.getMaxConcurrencyGlobal(), bulkhead.availableGlobal());
        }
    }

    @Test
    void constructorValidatesModelIdentifierAndAllowsSlash() {
        LlmProperties props = new LlmProperties();
        LlmBulkhead bulkhead = new LlmBulkhead(props);

        assertDoesNotThrow(() -> new GroqAdapter(props, bulkhead, "openai/gpt-oss-20b", "http://127.0.0.1:1"));

        for (String badModel : new String[]{"", "a?b", "a:b", "a b", "bad model"}) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new GroqAdapter(props, bulkhead, badModel, "http://127.0.0.1:1"));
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
            GroqAdapter adapter = new GroqAdapter(props, bulkhead, "openai/gpt-oss-20b", stub.baseUrl());

            stub.respond(200, "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"first\"}}]}");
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
            GroqAdapter adapter,
            int status,
            String body,
            LlmFailureKind expected) {
        stub.respond(status, body);
        assertFailure(adapter, expected);
    }

    private static void assertFailure(GroqAdapter adapter, LlmFailureKind expected) {
        LlmProviderException ex = assertThrows(LlmProviderException.class, () -> adapter.generate(CREDS, REQUEST));
        assertNull(ex.getCause());
        assertEquals(expected, ex.kind());
        assertEquals(expected.name(), ex.getMessage());
        assertFalse(ex.getMessage().contains(SENTINEL));
    }
}

package com.nightvenue.api.chat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.nightvenue.api.TestcontainersConfig;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "nightvenue.seed.enabled=true",
                "spring.data.redis.timeout=PT1S",
                "nightvenue.chat.llm.total-deadline-ms=1000"
        })
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
@Import({TestcontainersConfig.class, ChatLlmGapIntegrationTests.StubConfig.class})
class ChatLlmGapIntegrationTests {

    private static final String CHAT_URL = "/api/v1/chat";
    private static final String FIXTURE_PREFIX = "CHATLLMGAP-";
    private static final String FAKE_KEY = "fake-gemini-gap-test-key-0001";
    private static final String INTERNAL_TOKEN = "test-ml-internal-token-gap";
    private static final String FIRST_MODEL = "gemini-4-hydrogen";
    private static final String SECOND_MODEL = "gemini-3.8-flash";
    private static final HttpProviderStub providerStub = new HttpProviderStub();
    private static ChatClassifierStub classifierStub;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired ChatProperties chatProperties;

    private int originalRateLimit;
    private long venueId;

    @BeforeAll
    static void startClassifierStub() throws Exception {
        classifierStub = new ChatClassifierStub();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("nightvenue.ml.service-url", () -> classifierStub.url());
        registry.add("nightvenue.ml.internal-token", () -> INTERNAL_TOKEN);
        registry.add("nightvenue.chat.llm.gemini-models", () -> FIRST_MODEL + "," + SECOND_MODEL);
    }

    @AfterAll
    static void stopStubs() {
        providerStub.close();
        if (classifierStub != null) classifierStub.close();
    }

    @BeforeEach
    void setUp() {
        originalRateLimit = chatProperties.getRateLimitPerMin();
        chatProperties.setRateLimitPerMin(1000);
        redis.getConnectionFactory().getConnection().serverCommands().flushDb();
        cleanupFixtures();
        providerStub.clear();
        providerStub.respond("/v1beta/models/" + FIRST_MODEL + ":generateContent", 200,
                geminiResponse("A safe reply.", 12, 4));
        providerStub.respond("/v1beta/models/" + SECOND_MODEL + ":generateContent", 200,
                geminiResponse("Fallback reply.", 15, 5));
        classifierStub.respond(200,
                "{\"intent\":\"ADVANCED_CONVERSATION\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}");

        Timestamp now = Timestamp.from(Instant.now());
        String code = FIXTURE_PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        venueId = jdbc.queryForObject("""
                INSERT INTO venues (code, name, address, timezone, business_day_cutoff_hour, tax_rate_bps,
                    service_charge_bps, void_manager_approval_threshold, opening_hours, is_active, created_at, updated_at)
                VALUES (?, 'Synthetic Venue', 'GAP_CONTEXT_SENTINEL_7F3A', 'Asia/Jakarta', 6, 0, 0, 500000,
                    ?::jsonb, true, ?, ?)
                RETURNING id
                """, Long.class, code, "{\"mon\":[\"18:00\",\"02:00\"]}", now, now);
    }

    @AfterEach
    void tearDown() {
        chatProperties.setRateLimitPerMin(originalRateLimit);
        cleanupFixtures();
    }

    @Test
    void llmTimeoutReturnsGenericAdvancedAiRequired() throws Exception {
        providerStub.delayHeaders("/v1beta/models/" + FIRST_MODEL + ":generateContent", 2500);

        String response = mvc.perform(chatRequest("timeout test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("ADVANCED_AI_REQUIRED"))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("belum tersedia")))
                .andReturn().getResponse().getContentAsString();

        assertFalse(response.contains(FAKE_KEY));
        var row = jdbc.queryForMap("SELECT llm_provider, llm_ms, input_tokens, output_tokens "
                + "FROM chat_route_logs WHERE venue_id = ?", venueId);
        assertEquals("GEMINI", row.get("llm_provider"));
        assertNotNull(row.get("llm_ms"));
        assertNull(row.get("input_tokens"));
        assertNull(row.get("output_tokens"));
        assertEquals(1, providerStub.requests().size(), "Timed out request must not be retried past deadline");
    }

    @Test
    void sameProviderFallbackSecondModelWins() throws Exception {
        providerStub.respond("/v1beta/models/" + FIRST_MODEL + ":generateContent", 503,
                "{\"error\":\"unavailable\"}");

        mvc.perform(chatRequest("fallback test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("LLM"))
                .andExpect(jsonPath("$.answer").value("Fallback reply."));

        String model = jdbc.queryForObject(
                "SELECT llm_model FROM chat_route_logs WHERE venue_id = ?", String.class, venueId);
        assertEquals(SECOND_MODEL, model);
        assertEquals(List.of(
                        "/v1beta/models/" + FIRST_MODEL + ":generateContent",
                        "/v1beta/models/" + SECOND_MODEL + ":generateContent"),
                providerStub.requests().stream().map(RecordedRequest::path).toList());
    }

    @Test
    void validatorRejectionDegradesToAdvancedAiRequired() throws Exception {
        String rejectedText = "```json\n{\"bad\":true}\n```";
        providerStub.respond("/v1beta/models/" + FIRST_MODEL + ":generateContent", 200,
                geminiResponse(rejectedText, 40, 12));

        String response = mvc.perform(chatRequest("validator test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("ADVANCED_AI_REQUIRED"))
                .andReturn().getResponse().getContentAsString();

        assertFalse(response.contains(rejectedText));
        var row = jdbc.queryForMap("SELECT input_tokens, output_tokens, llm_model "
                + "FROM chat_route_logs WHERE venue_id = ?", venueId);
        assertEquals(40, ((Number) row.get("input_tokens")).intValue());
        assertEquals(12, ((Number) row.get("output_tokens")).intValue());
        assertEquals(FIRST_MODEL, row.get("llm_model"));
    }

    @Test
    void llmPathLogsNeverContainMessageSentinelPromptContextOrKey() throws Exception {
        String sentinel = "NV_GAP_LOG_SENTINEL_" + UUID.randomUUID();
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        Level originalLevel = root.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.setLevel(Level.DEBUG);
        root.addAppender(appender);
        try {
            mvc.perform(chatRequest(sentinel))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.route").value("LLM"));

            assertTrue(providerStub.requests().stream().anyMatch(r -> r.body().contains(sentinel)),
                    "Recorded provider request must contain the classified customer prompt");
            assertTrue(providerStub.requests().stream().anyMatch(r -> r.body().contains("GAP_CONTEXT_SENTINEL_7F3A")),
                    "Provider request must contain venue context, otherwise the log check is vacuous");
            String logs = formattedLogs(appender);
            assertFalse(logs.contains(sentinel), "Customer message leaked to logs");
            assertFalse(logs.contains(FAKE_KEY), "BYOK key leaked to logs");
            assertFalse(logs.contains("GAP_CONTEXT_SENTINEL_7F3A"), "Venue context leaked to logs");
        } finally {
            root.detachAppender(appender);
            appender.stop();
            root.setLevel(originalLevel);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class StubConfig {
        @Bean
        @Primary
        GeminiAdapter geminiAdapter(LlmProperties properties, LlmBulkhead bulkhead) {
            return new GeminiAdapter(properties, bulkhead, FIRST_MODEL, providerStub.baseUrl());
        }

        @Bean
        @Primary
        GroqAdapter groqAdapter(LlmProperties properties, LlmBulkhead bulkhead) {
            return new GroqAdapter(properties, bulkhead, "openai/gpt-oss-20b", "http://127.0.0.1:1");
        }
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder chatRequest(String message) {
        return post(CHAT_URL)
                .header(LlmCredentials.HEADER_PROVIDER, "gemini")
                .header(LlmCredentials.HEADER_KEY, FAKE_KEY)
                .contentType("application/json")
                .content("{\"venueId\":" + venueId + ",\"message\":\"" + message + "\"}");
    }

    private void cleanupFixtures() {
        jdbc.update("DELETE FROM chat_route_logs WHERE venue_id IN (SELECT id FROM venues WHERE code LIKE ?)",
                FIXTURE_PREFIX + "%");
        jdbc.update("DELETE FROM venues WHERE code LIKE ?", FIXTURE_PREFIX + "%");
    }

    private static String geminiResponse(String text, int inputTokens, int outputTokens) {
        return "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":"
                + "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"")
                        .replace("\n", "\\n").replace("\r", "\\r") + "\""
                + "}]}}],\"usageMetadata\":{\"promptTokenCount\":" + inputTokens
                + ",\"candidatesTokenCount\":" + outputTokens + "}}";
    }

    private static String formattedLogs(ListAppender<ILoggingEvent> appender) {
        StringBuilder logs = new StringBuilder();
        for (ILoggingEvent event : appender.list) {
            logs.append(event.getFormattedMessage()).append('\n');
            if (event.getThrowableProxy() != null) {
                var throwable = event.getThrowableProxy();
                logs.append(throwable.getClassName()).append(": ").append(throwable.getMessage()).append('\n');
                if (throwable.getStackTraceElementProxyArray() != null) {
                    for (var frame : throwable.getStackTraceElementProxyArray()) {
                        logs.append(frame.getSTEAsString()).append('\n');
                    }
                }
            }
        }
        return logs.toString();
    }

    private record RecordedRequest(String path, String body) {}

    private static final class HttpProviderStub implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor = Executors.newCachedThreadPool();
        private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        private volatile String firstPath = "/v1beta/models/" + FIRST_MODEL + ":generateContent";
        private volatile int firstStatus = 200;
        private volatile String firstBody = geminiResponse("A safe reply.", 12, 4);
        private volatile String secondPath = "/v1beta/models/" + SECOND_MODEL + ":generateContent";
        private volatile int secondStatus = 200;
        private volatile String secondBody = geminiResponse("Fallback reply.", 15, 5);
        private volatile String delayedPath = "";
        private volatile long delayMs;

        private HttpProviderStub() {
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException e) {
                throw new IllegalStateException("Could not start local provider stub", e);
            }
            server.setExecutor(executor);
            server.createContext("/", this::handle);
            server.start();
        }

        String baseUrl() { return "http://127.0.0.1:" + server.getAddress().getPort(); }

        void clear() { requests.clear(); delayedPath = ""; delayMs = 0; }

        void respond(String path, int status, String body) {
            if (path.equals(firstPath)) { firstStatus = status; firstBody = body; }
            else if (path.equals(secondPath)) { secondStatus = status; secondBody = body; }
            else throw new IllegalArgumentException("Unknown Gemini model path: " + path);
        }

        void delayHeaders(String path, long millis) {
            delayedPath = path;
            delayMs = millis;
            if (!path.equals(firstPath) && !path.equals(secondPath)) {
                throw new IllegalArgumentException("Unknown Gemini model path: " + path);
            }
        }

        List<RecordedRequest> requests() { return List.copyOf(requests); }

        private void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(new RecordedRequest(path, requestBody));
            try {
                if (path.equals(delayedPath) && delayMs > 0) {
                    Thread.sleep(delayMs);
                }
                int status = path.equals(firstPath) ? firstStatus : path.equals(secondPath) ? secondStatus : 404;
                String body = path.equals(firstPath) ? firstBody : path.equals(secondPath) ? secondBody : "{}";
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                try (OutputStream output = exchange.getResponseBody()) { output.write(bytes); }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                exchange.close();
            } catch (IOException e) {
                exchange.close();
            }
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }
}

package com.nightvenue.api.chat;

import com.nightvenue.api.TestcontainersConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "nightvenue.seed.enabled=true",
                "spring.data.redis.timeout=PT1S",
                "server.tomcat.remoteip.internal-proxies=127[.]0[.]0[.]1",
                "APP_CORS_ALLOWED_ORIGINS=https://app.nightvenue.test"
        })
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class ChatLlmIntegrationTests {

    private static final String CHAT_URL = "/api/v1/chat";
    private static final String FIXTURE_PREFIX = "CHATLLM-";
    private static final String INTERNAL_TOKEN = "test-ml-internal-token-xyz";
    private static final String FAKE_KEY = "test-key-do-not-use-0001";
    private static final String ALLOWED_ORIGIN = "https://app.nightvenue.test";
    private static final String OPENING_HOURS_JSON = "{\"mon\":[\"18:00\",\"02:00\"]}";

    private static ChatClassifierStub stub;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired ChatProperties chatProperties;

    @MockitoBean GeminiAdapter geminiAdapter;
    @MockitoBean GroqAdapter groqAdapter;

    private int originalRateLimit;
    private long activeVenueId;

    @BeforeAll
    static void startStub() throws Exception {
        stub = new ChatClassifierStub();
    }

    @AfterAll
    static void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    @DynamicPropertySource
    static void registerMlProperties(DynamicPropertyRegistry registry) {
        registry.add("nightvenue.ml.service-url", () -> stub.url());
        registry.add("nightvenue.ml.internal-token", () -> INTERNAL_TOKEN);
    }

    @BeforeEach
    void setUp() {
        originalRateLimit = chatProperties.getRateLimitPerMin();
        chatProperties.setRateLimitPerMin(1000);
        redis.getConnectionFactory().getConnection().serverCommands().flushDb();
        cleanupFixtures();

        stub.delayHeaders(0);
        stub.delayBody(0);
        stub.respond(200, "{\"intent\":\"ADVANCED_CONVERSATION\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}");

        Timestamp now = Timestamp.from(Instant.now());
        String code = FIXTURE_PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        activeVenueId = jdbc.queryForObject("""
                INSERT INTO venues (code, name, address, timezone, business_day_cutoff_hour, tax_rate_bps,
                    service_charge_bps, void_manager_approval_threshold, opening_hours, is_active, created_at, updated_at)
                VALUES (?, 'Moon Harbor', 'North District', 'Asia/Jakarta', 6, 0, 0, 500000, ?::jsonb, true, ?, ?)
                RETURNING id
                """, Long.class, code, OPENING_HOURS_JSON, now, now);
    }

    @AfterEach
    void tearDown() {
        chatProperties.setRateLimitPerMin(originalRateLimit);
        cleanupFixtures();
    }

    private void cleanupFixtures() {
        jdbc.update("DELETE FROM chat_route_logs WHERE venue_id IN (SELECT id FROM venues WHERE code LIKE ?)", FIXTURE_PREFIX + "%");
        jdbc.update("DELETE FROM venues WHERE code LIKE ?", FIXTURE_PREFIX + "%");
    }

    @Test
    void llmSuccessPersistsRouteLogOutsideTransactionWithoutKeyLeak() throws Exception {
        when(geminiAdapter.generate(any(), any(), anyString(), anyInt()))
                .thenAnswer(inv -> {
                    assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
                    return new LlmResponse("Try our signature Negroni.", 45, 18, 90L);
                });

        String body = mvc.perform(post(CHAT_URL)
                        .header(LlmCredentials.HEADER_PROVIDER, "gemini")
                        .header(LlmCredentials.HEADER_KEY, FAKE_KEY)
                        .contentType("application/json")
                        .content("{\"venueId\":" + activeVenueId + ",\"message\":\"rekomendasi koktail\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("LLM"))
                .andExpect(jsonPath("$.answer").value("Try our signature Negroni."))
                .andReturn().getResponse().getContentAsString();

        assertFalse(body.contains(FAKE_KEY));

        var row = jdbc.queryForMap("SELECT * FROM chat_route_logs WHERE venue_id = ?", activeVenueId);
        assertEquals("LLM", row.get("route"));
        assertEquals("GEMINI", row.get("llm_provider"));
        assertNotNull(row.get("llm_ms"));
        assertEquals(45, row.get("input_tokens"));
        assertEquals(18, row.get("output_tokens"));
        assertNull(row.get("estimated_cost_usd"));
        assertFalse(row.toString().contains(FAKE_KEY));
    }

    @Test
    void llmFailureReturnsGeneric200AndPersistsProviderAndTimingWithNullTokens() throws Exception {
        when(geminiAdapter.generate(any(), any(), anyString(), anyInt()))
                .thenThrow(new LlmProviderException(LlmFailureKind.KEY_REJECTED));

        String body = mvc.perform(post(CHAT_URL)
                        .header(LlmCredentials.HEADER_PROVIDER, "gemini")
                        .header(LlmCredentials.HEADER_KEY, FAKE_KEY)
                        .contentType("application/json")
                        .content("{\"venueId\":" + activeVenueId + ",\"message\":\"rekomendasi koktail\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("ADVANCED_AI_REQUIRED"))
                .andReturn().getResponse().getContentAsString();

        assertFalse(body.contains(FAKE_KEY));

        var row = jdbc.queryForMap("SELECT * FROM chat_route_logs WHERE venue_id = ?", activeVenueId);
        assertEquals("ADVANCED_AI_REQUIRED", row.get("route"));
        assertEquals("GEMINI", row.get("llm_provider"));
        assertNotNull(row.get("llm_ms"));
        assertNull(row.get("input_tokens"));
        assertNull(row.get("output_tokens"));
    }

    @Test
    void invalidByokHeadersReturn422WithoutLeakingValues() throws Exception {
        for (String intentJson : new String[]{
                "{\"intent\":\"OPENING_HOURS\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}",
                "{\"intent\":\"OUT_OF_SCOPE\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}"
        }) {
            stub.respond(200, intentJson);
            assert422WithoutLeak("gemini", null);
            assert422WithoutLeak(null, FAKE_KEY);
            assert422WithoutLeak("openai-bad-provider", FAKE_KEY);
            assert422WithoutLeak("gemini", "bad key " + FAKE_KEY);
        }
        verifyNoInteractions(geminiAdapter, groqAdapter);
    }

    @Test
    void nonEligibleRoutesAndMissingCredentialsNeverInvokeProviderDouble() throws Exception {
        stub.respond(200, "{\"intent\":\"OPENING_HOURS\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}");
        mvc.perform(post(CHAT_URL)
                        .header(LlmCredentials.HEADER_PROVIDER, "gemini")
                        .header(LlmCredentials.HEADER_KEY, FAKE_KEY)
                        .contentType("application/json")
                        .content("{\"venueId\":" + activeVenueId + ",\"message\":\"jam buka\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("LOCAL"));

        stub.respond(200, "{\"intent\":\"OUT_OF_SCOPE\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}");
        mvc.perform(post(CHAT_URL)
                        .header(LlmCredentials.HEADER_PROVIDER, "gemini")
                        .header(LlmCredentials.HEADER_KEY, FAKE_KEY)
                        .contentType("application/json")
                        .content("{\"venueId\":" + activeVenueId + ",\"message\":\"siapa presiden\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("REFUSED"));

        stub.respond(503, "down");
        mvc.perform(post(CHAT_URL)
                        .header(LlmCredentials.HEADER_PROVIDER, "gemini")
                        .header(LlmCredentials.HEADER_KEY, FAKE_KEY)
                        .contentType("application/json")
                        .content("{\"venueId\":" + activeVenueId + ",\"message\":\"jam buka\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("FALLBACK"));

        stub.respond(200, "{\"intent\":\"ADVANCED_CONVERSATION\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}");
        mvc.perform(post(CHAT_URL)
                        .contentType("application/json")
                        .content("{\"venueId\":" + activeVenueId + ",\"message\":\"rekomendasi\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("ADVANCED_AI_REQUIRED"));

        verifyNoInteractions(geminiAdapter, groqAdapter);
    }

    @Test
    void corsPreflightAllowsByokHeaders() throws Exception {
        mvc.perform(options(CHAT_URL)
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "x-ai-provider,x-ai-key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Headers", org.hamcrest.Matchers.containsStringIgnoringCase("x-ai-provider")))
                .andExpect(header().string("Access-Control-Allow-Headers", org.hamcrest.Matchers.containsStringIgnoringCase("x-ai-key")));
    }

    private void assert422WithoutLeak(String provider, String key) throws Exception {
        var req = post(CHAT_URL)
                .contentType("application/json")
                .content("{\"venueId\":" + activeVenueId + ",\"message\":\"jam buka\"}");
        if (provider != null) {
            req.header(LlmCredentials.HEADER_PROVIDER, provider);
        }
        if (key != null) {
            req.header(LlmCredentials.HEADER_KEY, key);
        }
        String body = mvc.perform(req)
                .andExpect(status().isUnprocessableEntity())
                .andReturn().getResponse().getContentAsString();
        assertFalse(body.contains(FAKE_KEY));
        if (provider != null && provider.contains("openai")) {
            assertFalse(body.contains(provider));
        }
    }
}

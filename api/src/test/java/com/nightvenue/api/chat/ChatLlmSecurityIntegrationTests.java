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

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "nightvenue.seed.enabled=true",
                "spring.data.redis.timeout=PT1S"
        })
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
@Import({TestcontainersConfig.class, ChatLlmSecurityIntegrationTests.StubConfig.class})
class ChatLlmSecurityIntegrationTests {

    private static final String CHAT_URL = "/api/v1/chat";
    private static final String FIXTURE_PREFIX = "CHATLLMSEC-";
    private static final String FAKE_KEY = "fake-gemini-key-for-tests-0001";
    private static final String INTERNAL_TOKEN = "test-ml-internal-token-xyz";
    private static LlmProviderStub providerStub;
    private static ChatClassifierStub classifierStub;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired ChatProperties chatProperties;

    private int originalRateLimit;
    private long venueId;

    @BeforeAll
    static void startStubs() throws Exception {
        providerStub = new LlmProviderStub();
        classifierStub = new ChatClassifierStub();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("nightvenue.ml.service-url", () -> classifierStub.url());
        registry.add("nightvenue.ml.internal-token", () -> INTERNAL_TOKEN);
    }

    @AfterAll
    static void stopStubs() {
        if (providerStub != null) providerStub.close();
        if (classifierStub != null) classifierStub.close();
    }

    @BeforeEach
    void setUp() {
        originalRateLimit = chatProperties.getRateLimitPerMin();
        chatProperties.setRateLimitPerMin(1000);
        redis.getConnectionFactory().getConnection().serverCommands().flushDb();
        cleanupFixtures();

        providerStub.respond(500, "{\"error\":\"echo " + FAKE_KEY + "\"}");
        classifierStub.respond(200,
                "{\"intent\":\"ADVANCED_CONVERSATION\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}");

        Timestamp now = Timestamp.from(Instant.now());
        String code = FIXTURE_PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        venueId = jdbc.queryForObject("""
                INSERT INTO venues (code, name, address, timezone, business_day_cutoff_hour, tax_rate_bps,
                    service_charge_bps, void_manager_approval_threshold, opening_hours, is_active, created_at, updated_at)
                VALUES (?, 'Synthetic Venue', 'Synthetic Address', 'Asia/Jakarta', 6, 0, 0, 500000, ?::jsonb, true, ?, ?)
                RETURNING id
                """, Long.class, code, "{\"mon\":[\"18:00\",\"02:00\"]}", now, now);
    }

    @AfterEach
    void tearDown() {
        chatProperties.setRateLimitPerMin(originalRateLimit);
        cleanupFixtures();
    }

    @Test
    void providerEchoFailureKeyAbsentFromEveryPersistedRouteLogColumn() throws Exception {
        String response = mvc.perform(post(CHAT_URL)
                        .header(LlmCredentials.HEADER_PROVIDER, "gemini")
                        .header(LlmCredentials.HEADER_KEY, FAKE_KEY)
                        .contentType("application/json")
                        .content("{\"venueId\":" + venueId + ",\"message\":\"rekomendasi koktail\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertFalse(response.contains(FAKE_KEY));
        var row = jdbc.queryForMap("SELECT * FROM chat_route_logs WHERE venue_id = ?", venueId);
        for (var entry : row.entrySet()) { Object value = entry.getValue();
            assertFalse(value != null && value.toString().contains(FAKE_KEY), "Fake key found in column: " + entry.getKey());
        }
    }

    @Test
    void messageSentinelAbsentFromEveryPersistedRouteLogColumn() throws Exception {
        String sentinel = "NV_MESSAGE_SENTINEL_" + UUID.randomUUID();
        String plantedMarker = "SCAN_" + UUID.randomUUID().toString().substring(0, 30);

        jdbc.update("""
                INSERT INTO chat_route_logs (venue_id, route, intent, ml_available, created_at)
                VALUES (?, 'LOCAL', ?, true, ?)
                """, venueId, plantedMarker, Timestamp.from(Instant.now()));
        try {
            var plantedRows = jdbc.query("""
                    SELECT to_jsonb(r)::text
                    FROM chat_route_logs r
                    WHERE r.venue_id = ? AND r.intent = ?
                    ORDER BY r.id DESC
                    LIMIT 1
                    """, (rs, rowNum) -> rs.getString(1), venueId, plantedMarker);
            assertTrue(plantedRows.stream().anyMatch(row -> row.contains(plantedMarker)),
                    "Whole-row scan must detect a marker stored in the intent column");
        } finally {
            jdbc.update("DELETE FROM chat_route_logs WHERE venue_id = ? AND intent = ?", venueId, plantedMarker);
        }

        Long beforeRequests = jdbc.queryForObject(
                "SELECT COALESCE(MAX(id), 0) FROM chat_route_logs WHERE venue_id = ?", Long.class, venueId);

        classifierStub.respond(200,
                "{\"intent\":\"OPENING_HOURS\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}");
        mvc.perform(post(CHAT_URL)
                        .contentType("application/json")
                        .content("{\"venueId\":" + venueId + ",\"message\":\"" + sentinel + " local\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("LOCAL"));

        classifierStub.respond(200,
                "{\"intent\":\"ADVANCED_CONVERSATION\",\"confidence\":0.95,\"modelVersion\":\"k-v1\"}");
        providerStub.respond(200, """
                {"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"A safe reply."}]}}],
                 "usageMetadata":{"promptTokenCount":12,"candidatesTokenCount":4}}
                """);
        mvc.perform(post(CHAT_URL)
                        .header(LlmCredentials.HEADER_PROVIDER, "gemini")
                        .header(LlmCredentials.HEADER_KEY, FAKE_KEY)
                        .contentType("application/json")
                        .content("{\"venueId\":" + venueId + ",\"message\":\"" + sentinel + " llm\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.route").value("LLM"));

        var rows = jdbc.query("""
                SELECT to_jsonb(r)::text
                FROM chat_route_logs r
                WHERE r.venue_id = ? AND r.id > ?
                ORDER BY r.id DESC
                LIMIT 2
                """, (rs, rowNum) -> rs.getString(1), venueId, beforeRequests);
        assertEquals(2, rows.size(), "Expected one whole-row result for each request");
        assertFalse(rows.stream().anyMatch(row -> row.contains(sentinel)),
                "Message sentinel must be absent from every column of both route-log rows");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class StubConfig {
        @Bean
        @Primary
        GeminiAdapter geminiAdapter(LlmProperties properties, LlmBulkhead bulkhead) {
            return new GeminiAdapter(properties, bulkhead, "gemini-4-hydrogen", providerStub.baseUrl());
        }

        @Bean
        @Primary
        GroqAdapter groqAdapter(LlmProperties properties, LlmBulkhead bulkhead) {
            return new GroqAdapter(properties, bulkhead, "openai/gpt-oss-20b",
                    "http://127.0.0.1:1");
        }
    }

    private void cleanupFixtures() {
        jdbc.update("DELETE FROM chat_route_logs WHERE venue_id IN (SELECT id FROM venues WHERE code LIKE ?)",
                FIXTURE_PREFIX + "%");
        jdbc.update("DELETE FROM venues WHERE code LIKE ?", FIXTURE_PREFIX + "%");
    }
}

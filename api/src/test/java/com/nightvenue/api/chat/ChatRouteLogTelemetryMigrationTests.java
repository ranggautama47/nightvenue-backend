package com.nightvenue.api.chat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class ChatRouteLogTelemetryMigrationTests {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:17.4-alpine"));

    static JdbcTemplate jdbc;

    @BeforeAll
    static void init() {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
    }

    @AfterEach
    void cleanupFixtures() {
        jdbc.update("DELETE FROM chat_route_logs WHERE venue_id IN (SELECT id FROM venues WHERE code LIKE ?)",
                "TELEM-%");
        jdbc.update("DELETE FROM venues WHERE code LIKE ?", "TELEM-%");
    }

    @Test
    void v14ColumnsAreNullableWithExpectedTypesAndLengths() {
        assertEquals("character varying", jdbc.queryForObject("""
                SELECT data_type FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'chat_route_logs' AND column_name = 'llm_model'
                """, String.class));
        assertEquals(80, jdbc.queryForObject("""
                SELECT character_maximum_length FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'chat_route_logs' AND column_name = 'llm_model'
                """, Integer.class));
        assertEquals("YES", jdbc.queryForObject("""
                SELECT is_nullable FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'chat_route_logs' AND column_name = 'llm_model'
                """, String.class));

        assertEquals("character varying", jdbc.queryForObject("""
                SELECT data_type FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'chat_route_logs' AND column_name = 'pricing_version'
                """, String.class));
        assertEquals(40, jdbc.queryForObject("""
                SELECT character_maximum_length FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'chat_route_logs' AND column_name = 'pricing_version'
                """, Integer.class));
        assertEquals("YES", jdbc.queryForObject("""
                SELECT is_nullable FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'chat_route_logs' AND column_name = 'pricing_version'
                """, String.class));
    }

    @Test
    void modelCheckRejectsModelWithoutProvider() {
        long venueId = insertVenue();
        Timestamp now = Timestamp.from(Instant.now());
        DataIntegrityViolationException violation = assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        INSERT INTO chat_route_logs
                            (venue_id, route, intent, confidence, ml_available, classifier_ms,
                             llm_provider, llm_ms, input_tokens, output_tokens, estimated_cost_usd, created_at,
                             llm_model)
                        VALUES (?, 'LLM', 'GENERAL', 0.5, true, 1, NULL, NULL, NULL, NULL, NULL, ?, 'gemini-4-hydrogen')
                        """, venueId, now));
        assertConstraint(violation, "ck_chat_route_logs_llm_model");
    }

    @Test
    void pricingVersionCheckRejectsVersionWithoutCost() {
        long venueId = insertVenue();
        Timestamp now = Timestamp.from(Instant.now());
        DataIntegrityViolationException violation = assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        INSERT INTO chat_route_logs
                            (venue_id, route, intent, confidence, ml_available, classifier_ms,
                             llm_provider, llm_ms, input_tokens, output_tokens, estimated_cost_usd, created_at,
                             pricing_version)
                        VALUES (?, 'LLM', 'GENERAL', 0.5, true, 1, 'GEMINI', NULL, NULL, NULL, NULL, ?, 'fixture-v1')
                        """, venueId, now));
        assertConstraint(violation, "ck_chat_route_logs_pricing_version");
    }

    @Test
    void repositoryPersistsModelVersionAndCost() {
        long venueId = insertVenue();
        Instant createdAt = Instant.parse("2026-11-30T12:00:00Z");
        ChatRepository repository = new ChatRepository(jdbc);
        repository.insertChatRouteLog(new ChatRouteLogEntry(
                venueId, "LLM", "GENERAL", new BigDecimal("0.9000"), true, 5, "GEMINI", 34,
                268, 85, new BigDecimal("0.000438"), createdAt, "gemini-4-hydrogen", "fixture-v1"));

        var row = jdbc.queryForMap("""
                SELECT llm_model, pricing_version, estimated_cost_usd
                FROM chat_route_logs WHERE venue_id = ? AND created_at = ?
                """, venueId, Timestamp.from(createdAt));
        assertEquals("gemini-4-hydrogen", row.get("llm_model"));
        assertEquals("fixture-v1", row.get("pricing_version"));
        assertEquals(0, new BigDecimal("0.000438").compareTo((BigDecimal) row.get("estimated_cost_usd")));
    }

    @Test
    void oldTwelveArgEntryInsertsNullTelemetryColumns() {
        long venueId = insertVenue();
        Instant createdAt = Instant.parse("2026-11-30T13:00:00Z");
        ChatRepository repository = new ChatRepository(jdbc);
        repository.insertChatRouteLog(new ChatRouteLogEntry(
                venueId, "LOCAL", "GENERAL", new BigDecimal("0.9000"), true, 5,
                null, null, null, null, null, createdAt));

        var row = jdbc.queryForMap("""
                SELECT llm_model, pricing_version FROM chat_route_logs
                WHERE venue_id = ? AND created_at = ?
                """, venueId, Timestamp.from(createdAt));
        assertNull(row.get("llm_model"));
        assertNull(row.get("pricing_version"));
    }

    private long insertVenue() {
        Timestamp now = Timestamp.from(Instant.now());
        String code = "TELEM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return jdbc.queryForObject("""
                INSERT INTO venues (code, name, address, timezone, business_day_cutoff_hour, tax_rate_bps,
                    service_charge_bps, void_manager_approval_threshold, opening_hours, is_active, created_at, updated_at)
                VALUES (?, ?, 'Addr', 'Asia/Jakarta', 6, 0, 0, 500000, '{}'::jsonb, true, ?, ?)
                RETURNING id
                """, Long.class, code, "Telemetry Venue " + code, now, now);
    }

    private static void assertConstraint(Throwable throwable, String constraintName) {
        StringBuilder text = new StringBuilder();
        Throwable current = throwable;
        while (current != null) {
            if (current.getMessage() != null) {
                text.append(current.getMessage()).append('\n');
            }
            for (StackTraceElement element : current.getStackTrace()) {
                text.append(element.toString()).append('\n');
            }
            current = current.getCause();
        }
        assertTrue(text.toString().contains(constraintName),
                "Expected constraint '" + constraintName + "' but got: " + throwable);
    }
}

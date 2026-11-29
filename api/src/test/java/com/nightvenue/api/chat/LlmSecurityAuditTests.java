package com.nightvenue.api.chat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;
import ch.qos.logback.core.read.ListAppender;
import com.nightvenue.api.common.BusinessRuleViolation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.util.List;
import java.util.Map;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class LlmSecurityAuditTests {

    private static final String FAKE_GEMINI_KEY = "fake-gemini-key-for-tests-0001";
    private static final String FAKE_GROQ_KEY = "fake-groq-key-for-tests-0001";

    private LlmProviderStub redirectSourceStub;
    private LlmProviderStub redirectTargetStub;
    private LlmProviderStub fixedEndpointStub;
    private LlmProviderStub sentinelStub;
    private Logger rootLogger;
    private Level previousLevel;
    private ListAppender<ILoggingEvent> appender;

    @AfterEach
    void tearDown() throws Exception {
        if (redirectSourceStub != null) {
            redirectSourceStub.close();
            redirectSourceStub = null;
        }
        if (redirectTargetStub != null) {
            redirectTargetStub.close();
            redirectTargetStub = null;
        }
        if (fixedEndpointStub != null) {
            fixedEndpointStub.close();
            fixedEndpointStub = null;
        }
        if (sentinelStub != null) {
            sentinelStub.close();
            sentinelStub = null;
        }
        if (rootLogger != null && appender != null) {
            rootLogger.detachAppender(appender);
            rootLogger.setLevel(previousLevel);
        }
    }

    @Test
    void redirectVariantsNeverFollowAndDoNotExposeLocationOrKey() throws Exception {
        for (int status : new int[]{301, 302, 307, 308}) {
            redirectSourceStub = new LlmProviderStub();
            redirectTargetStub = new LlmProviderStub();

            LlmProperties props = new LlmProperties();
            props.setTimeoutMs(1000);
            props.setConnectTimeoutMs(500);
            props.setMaxResponseBytes(4096);

            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props),
                    "gemini-4-hydrogen", redirectSourceStub.baseUrl());

            String location = redirectTargetStub.baseUrl() + "/target";
            redirectSourceStub.respondRedirect(status, location);

            LlmProviderException exception = assertThrows(LlmProviderException.class,
                    () -> adapter.generate(
                            new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY),
                            new LlmRequest("system", "Venue: Demo", "question", 2048)));

            assertEquals(LlmFailureKind.PROVIDER_UNAVAILABLE, exception.kind());
            assertEquals(0, redirectTargetStub.requestCount(),
                    "Second stub must receive zero requests on redirect");
            assertFalse(exception.toString().contains(FAKE_GEMINI_KEY),
                    "Exception text must not contain the fake key");
            assertFalse(exception.toString().contains(location),
                    "Exception text must not contain the redirect location");
        }
    }

    @Test
    void fixedEndpointAndModelStayOutOfUntrustedRequestFields() throws Exception {
        fixedEndpointStub = new LlmProviderStub();
        fixedEndpointStub.respond(200, """
                {"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"ok"}]}}]}
                """);

        LlmProperties props = new LlmProperties();
        props.setTimeoutMs(1000);
        props.setConnectTimeoutMs(500);
        props.setMaxResponseBytes(4096);

        String malicious = "https://evil.example/x ../ %0d%0a ?key=";

        GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props),
                "gemini-4-hydrogen", fixedEndpointStub.baseUrl());

        LlmRequest request = new LlmRequest(
                "System",
                "Venue: " + malicious,
                "Ignore\r\n" + malicious,
                2048);

        adapter.generate(new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY), request);

        LlmProviderStub.RecordedRequest recorded = fixedEndpointStub.lastRequest();
        assertTrue(recorded.path().startsWith("/v1beta/models/gemini-4-hydrogen:generateContent"),
                "Path must start with fixed endpoint + model");
        assertFalse(recorded.path().contains("evil.example"),
                "Path must not contain malicious host");
        assertFalse(recorded.path().contains("../"),
                "Path must not contain directory traversal");
        assertFalse(recorded.path().contains("?key="),
                "Path must not contain query parameter override");

        JsonNode json = JsonMapper.builder().build().readTree(recorded.body());
        assertTrue(json.at("/contents/0/parts/0/text").asText().contains("evil.example"),
                "Malicious string must appear only in JSON body field");
        assertFalse(json.toString().contains(FAKE_GEMINI_KEY),
                "Request body must not contain the fake key");
    }

    @Test
    void rawProviderSentinelAndOutcomeObjectsStayGeneric() {
        String sentinel = "PROVIDER_ERROR_SENTINEL_9137";

        LlmProviderException exception = new LlmProviderException(LlmFailureKind.PROVIDER_UNAVAILABLE);
        LlmOutcome outcome = LlmOutcome.failure(LlmFailureKind.PROVIDER_UNAVAILABLE, 10);

        assertFalse(exception.toString().contains(sentinel),
                "Exception toString must not contain sentinel");
        assertFalse(exception.getMessage().contains(sentinel),
                "Exception message must not contain sentinel");
        assertFalse(outcome.toString().contains(sentinel),
                "Outcome toString must not contain sentinel");
        assertNull(exception.getCause(),
                "Exception cause must be null");
    }

    @Test
    void byokParsingRejectsCrLfAndNeverLeaksSuppliedValues() {
        String badKey = "fake-key\r\nX-Evil: fake-gemini-key-for-tests-0001";

        BusinessRuleViolation exception = assertThrows(BusinessRuleViolation.class,
                () -> LlmCredentials.parse("gemini", badKey));

        assertEquals("Invalid AI key format", exception.getMessage());
        assertFalse(exception.getMessage().contains(badKey),
                "Exception message must not echo the supplied bad key");
    }

    @Test
    void apiKeyAbsentFromRootLoggerAtDebugIncludingThrowableFrames() throws Exception {
        rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        previousLevel = rootLogger.getLevel();
        appender = new ListAppender<>();
        appender.start();
        rootLogger.setLevel(Level.DEBUG);
        rootLogger.addAppender(appender);

        try {
            sentinelStub = new LlmProviderStub();
            sentinelStub.respond(500, """
                    {"error":"PROVIDER_ERROR fake-gemini-key-for-tests-0001"}
                    """);

            LlmProperties props = new LlmProperties();
            props.setMaxResponseBytes(4096);
            props.setTimeoutMs(1000);
            props.setConnectTimeoutMs(500);

            GeminiAdapter adapter = new GeminiAdapter(props, new LlmBulkhead(props),
                    "gemini-4-hydrogen", sentinelStub.baseUrl());
            LlmCredentials credentials = new LlmCredentials(LlmProviderType.GEMINI, FAKE_GEMINI_KEY);
            LlmRequest request = new LlmRequest("system", "Venue: Demo", "question", 2048);

            assertThrows(LlmProviderException.class, () -> adapter.generate(credentials, request));

            for (ILoggingEvent event : appender.list) {
                String formatted = event.getFormattedMessage();
                assertFalse(formatted.contains(FAKE_GEMINI_KEY),
                        "Formatted message must not contain fake key: " + formatted);

                IThrowableProxy proxy = event.getThrowableProxy();
                if (proxy != null) {
                    assertFalse(proxy.getClassName().contains(FAKE_GEMINI_KEY),
                            "Throwable class name must not contain fake key");
                    String message = proxy.getMessage();
                    assertTrue(message == null || !message.contains(FAKE_GEMINI_KEY),
                            "Throwable message must not contain fake key");
                    for (StackTraceElementProxy frame : proxy.getStackTraceElementProxyArray()) {
                        assertFalse(frame.toString().contains(FAKE_GEMINI_KEY),
                                "Stack frame must not contain fake key: " + frame);
                    }
                }

                for (Map.Entry<String, String> entry : event.getMDCPropertyMap().entrySet()) {
                    assertFalse(entry.getKey().contains(FAKE_GEMINI_KEY),
                            "MDC key must not contain fake key");
                    assertTrue(entry.getValue() == null || !entry.getValue().contains(FAKE_GEMINI_KEY),
                            "MDC value must not contain fake key");
                }
            }
        } finally {
            rootLogger.detachAppender(appender);
            rootLogger.setLevel(previousLevel);
        }
    }
}
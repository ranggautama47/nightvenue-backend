package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class ChatLlmEligibilityTests {

    private static final BigDecimal THETA = new BigDecimal("0.2663504950761663");

    @Test
    void advancedAiRequiredWithAvailableClassifierAndCredentialsEligibleExceptOutOfScopeAndCourtesy() {
        for (ChatIntent intent : ChatIntent.values()) {
            boolean expected = intent != ChatIntent.OUT_OF_SCOPE && !intent.isCourtesy();
            assertEquals(expected,
                    ChatLlmEligibility.shouldAttempt(ChatRoute.ADVANCED_AI_REQUIRED, true, intent, true),
                    "intent=" + intent);
        }
    }

    @Test
    void nullBaseRouteAlwaysReturnsFalse() {
        for (ChatIntent intent : ChatIntent.values()) {
            for (boolean classifierAvailable : new boolean[]{false, true}) {
                for (boolean hasCredentials : new boolean[]{false, true}) {
                    assertFalse(ChatLlmEligibility.shouldAttempt(null, classifierAvailable, intent, hasCredentials));
                }
            }
        }
        assertFalse(ChatLlmEligibility.shouldAttempt(null, true, null, true));
    }

    @Test
    void missingCredentialsUnavailableClassifierNullIntentOrOtherRoutesAlwaysFalse() {
        for (ChatIntent intent : ChatIntent.values()) {
            assertFalse(ChatLlmEligibility.shouldAttempt(ChatRoute.ADVANCED_AI_REQUIRED, true, intent, false));
            assertFalse(ChatLlmEligibility.shouldAttempt(ChatRoute.ADVANCED_AI_REQUIRED, false, intent, true));
        }
        assertFalse(ChatLlmEligibility.shouldAttempt(ChatRoute.ADVANCED_AI_REQUIRED, true, null, true));

        for (ChatRoute route : new ChatRoute[]{ChatRoute.LOCAL, ChatRoute.FALLBACK, ChatRoute.REFUSED, ChatRoute.LLM}) {
            assertFalse(ChatLlmEligibility.shouldAttempt(route, true, ChatIntent.ADVANCED_CONVERSATION, true));
            assertFalse(ChatLlmEligibility.shouldAttempt(route, true, ChatIntent.OPENING_HOURS, true));
        }
    }

    @Test
    void integrationWithRealChatRoutingPolicy() {
        ChatProperties props = new ChatProperties();
        props.setConfidenceThreshold(THETA);
        ChatRoutingPolicy policy = new ChatRoutingPolicy(props);

        ChatRoute advHigh = policy.route(new ChatClassification(ChatIntent.ADVANCED_CONVERSATION, BigDecimal.ONE, "v1"));
        assertEquals(ChatRoute.ADVANCED_AI_REQUIRED, advHigh);
        assertTrue(ChatLlmEligibility.shouldAttempt(advHigh, true, ChatIntent.ADVANCED_CONVERSATION, true));

        BigDecimal below = new BigDecimal("0.2663504950761662");
        ChatRoute localBelow = policy.route(new ChatClassification(ChatIntent.OPENING_HOURS, below, "v1"));
        assertEquals(ChatRoute.ADVANCED_AI_REQUIRED, localBelow);
        assertTrue(ChatLlmEligibility.shouldAttempt(localBelow, true, ChatIntent.OPENING_HOURS, true));

        ChatRoute oosBelow = policy.route(new ChatClassification(ChatIntent.OUT_OF_SCOPE, below, "v1"));
        assertEquals(ChatRoute.ADVANCED_AI_REQUIRED, oosBelow);
        assertFalse(ChatLlmEligibility.shouldAttempt(oosBelow, true, ChatIntent.OUT_OF_SCOPE, true));

        ChatRoute localExact = policy.route(new ChatClassification(ChatIntent.OPENING_HOURS, THETA, "v1"));
        assertEquals(ChatRoute.LOCAL, localExact);
        assertFalse(ChatLlmEligibility.shouldAttempt(localExact, true, ChatIntent.OPENING_HOURS, true));

        ChatRoute oosExact = policy.route(new ChatClassification(ChatIntent.OUT_OF_SCOPE, THETA, "v1"));
        assertEquals(ChatRoute.REFUSED, oosExact);
        assertFalse(ChatLlmEligibility.shouldAttempt(oosExact, true, ChatIntent.OUT_OF_SCOPE, true));
    }
}

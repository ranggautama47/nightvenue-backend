package com.nightvenue.api.chat;

import com.nightvenue.api.common.BusinessRuleViolation;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class LlmCredentialsTests {

    private static final String SENTINEL = "NV_BYOK_SENTINEL_9xKq2";

    @Test
    void parseReturnsEmptyWhenBothHeadersAreNull() {
        assertEquals(Optional.empty(), LlmCredentials.parse(null, null));
    }

    @Test
    void parseRejectsSingleHeaderWithPairingMessage() {
        BusinessRuleViolation providerOnly = assertThrows(BusinessRuleViolation.class,
                () -> LlmCredentials.parse("gemini", null));
        assertEquals("Both X-AI-Provider and X-AI-Key must be provided together", providerOnly.getMessage());

        BusinessRuleViolation keyOnly = assertThrows(BusinessRuleViolation.class,
                () -> LlmCredentials.parse(null, SENTINEL));
        assertEquals("Both X-AI-Provider and X-AI-Key must be provided together", keyOnly.getMessage());
        assertFalse(keyOnly.getMessage().contains(SENTINEL));
    }

    @Test
    void parseNormalizesSupportedProvidersAndStripsKey() {
        LlmCredentials geminiLower = LlmCredentials.parse("gemini", " " + SENTINEL + "\t").orElseThrow();
        assertEquals(LlmProviderType.GEMINI, geminiLower.provider());
        assertEquals(SENTINEL, geminiLower.apiKey());

        LlmCredentials groqPadded = LlmCredentials.parse(" Groq ", SENTINEL).orElseThrow();
        assertEquals(LlmProviderType.GROQ, groqPadded.provider());

        LlmCredentials geminiUpper = LlmCredentials.parse("GEMINI", SENTINEL).orElseThrow();
        assertEquals(LlmProviderType.GEMINI, geminiUpper.provider());
    }

    @Test
    void parseRejectsUnsupportedOrBlankProviderWithoutLeakingValue() {
        for (String badProvider : new String[]{"openai", "", "  "}) {
            BusinessRuleViolation ex = assertThrows(BusinessRuleViolation.class,
                    () -> LlmCredentials.parse(badProvider, SENTINEL));
            assertEquals("Unsupported AI provider", ex.getMessage());
            assertFalse(ex.getMessage().contains(SENTINEL));
            if (!badProvider.isEmpty()) {
                assertFalse(ex.getMessage().contains(badProvider));
            }
        }
    }

    @Test
    void parseEnforcesCheckOrderPairingBeforeProviderBeforeKey() {
        BusinessRuleViolation pairingWins = assertThrows(BusinessRuleViolation.class,
                () -> LlmCredentials.parse("openai", null));
        assertEquals("Both X-AI-Provider and X-AI-Key must be provided together", pairingWins.getMessage());

        BusinessRuleViolation providerWins = assertThrows(BusinessRuleViolation.class,
                () -> LlmCredentials.parse("openai", "bad key " + SENTINEL));
        assertEquals("Unsupported AI provider", providerWins.getMessage());
    }

    @Test
    void parseAccepts512CharKey() {
        String key512 = "a".repeat(512);
        LlmCredentials creds = LlmCredentials.parse("gemini", key512).orElseThrow();
        assertEquals(512, creds.apiKey().length());
    }

    @Test
    void parseRejectsInvalidKeysWithoutLeakingSentinel() {
        String[] invalidKeys = new String[]{
                "",
                "   ",
                "a".repeat(513),
                SENTINEL + " space",
                SENTINEL + "\tmid",
                SENTINEL + "\rmid",
                SENTINEL + "\nmid",
                SENTINEL + "\0",
                SENTINEL + "\u007F",
                SENTINEL + "\u00E9"
        };
        for (String badKey : invalidKeys) {
            BusinessRuleViolation ex = assertThrows(BusinessRuleViolation.class,
                    () -> LlmCredentials.parse("gemini", badKey));
            assertEquals("Invalid AI key format", ex.getMessage());
            assertFalse(ex.getMessage().contains(SENTINEL));
        }
    }

    @Test
    void toStringRedactsApiKey() {
        LlmCredentials creds = new LlmCredentials(LlmProviderType.GROQ, SENTINEL);
        String str = creds.toString();
        assertEquals("LlmCredentials[provider=GROQ, apiKey=[REDACTED]]", str);
        assertFalse(str.contains(SENTINEL));
    }

    @Test
    void directConstructorAcceptsValidBoundsAndRejectsInvalidInputsWithoutLeakingKey() {
        LlmCredentials oneChar = new LlmCredentials(LlmProviderType.GEMINI, "k");
        assertEquals("k", oneChar.apiKey());

        LlmCredentials maxChar = new LlmCredentials(LlmProviderType.GROQ, "z".repeat(512));
        assertEquals(512, maxChar.apiKey().length());

        LlmCredentials valid = new LlmCredentials(LlmProviderType.GEMINI, SENTINEL);
        assertEquals(SENTINEL, valid.apiKey());

        IllegalArgumentException nullProvider = assertThrows(IllegalArgumentException.class,
                () -> new LlmCredentials(null, SENTINEL));
        assertFalse(nullProvider.getMessage().contains(SENTINEL));

        String[] invalidDirectKeys = new String[]{
                null,
                "",
                " " + SENTINEL,
                SENTINEL + " ",
                SENTINEL + " mid",
                SENTINEL + "\t",
                SENTINEL + "\n",
                SENTINEL + "\u0001",
                SENTINEL + "\u00E9",
                "x".repeat(513)
        };
        for (String badKey : invalidDirectKeys) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> new LlmCredentials(LlmProviderType.GEMINI, badKey));
            assertFalse(ex.getMessage().contains(SENTINEL));
            if (badKey != null && !badKey.isEmpty()) {
                assertFalse(ex.getMessage().contains(badKey));
            }
        }
    }
}

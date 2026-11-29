package com.nightvenue.api.chat;

import com.nightvenue.api.common.BusinessRuleViolation;

import java.util.Locale;
import java.util.Optional;

public record LlmCredentials(LlmProviderType provider, String apiKey) {

    public static final String HEADER_PROVIDER = "X-AI-Provider";
    public static final String HEADER_KEY = "X-AI-Key";
    private static final int MAX_KEY_LENGTH = 512;

    public LlmCredentials {
        if (provider == null || !isValidKey(apiKey)) {
            throw new IllegalArgumentException("Invalid LLM credentials");
        }
    }

    public static Optional<LlmCredentials> parse(String providerHeader, String keyHeader) {
        if (providerHeader == null && keyHeader == null) {
            return Optional.empty();
        }
        if (providerHeader == null || keyHeader == null) {
            throw new BusinessRuleViolation("Both X-AI-Provider and X-AI-Key must be provided together");
        }
        LlmProviderType provider = parseProvider(providerHeader);
        String strippedKey = keyHeader.strip();
        if (!isValidKey(strippedKey)) {
            throw new BusinessRuleViolation("Invalid AI key format");
        }
        return Optional.of(new LlmCredentials(provider, strippedKey));
    }

    private static LlmProviderType parseProvider(String rawProvider) {
        String normalized = rawProvider.strip().toUpperCase(Locale.ROOT);
        if ("GEMINI".equals(normalized)) {
            return LlmProviderType.GEMINI;
        }
        if ("GROQ".equals(normalized)) {
            return LlmProviderType.GROQ;
        }
        throw new BusinessRuleViolation("Unsupported AI provider");
    }

    private static boolean isValidKey(String key) {
        if (key == null || key.isEmpty() || key.length() > MAX_KEY_LENGTH) {
            return false;
        }
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return "LlmCredentials[provider=" + provider + ", apiKey=[REDACTED]]";
    }
}

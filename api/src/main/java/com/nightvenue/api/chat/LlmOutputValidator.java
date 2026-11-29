package com.nightvenue.api.chat;

import org.springframework.stereotype.Component;

@Component
public final class LlmOutputValidator {

    public static final int EXISTING_CHAT_RESPONSE_CODE_POINT_LIMIT = 1500;

    private final LlmProperties properties;

    public LlmOutputValidator(LlmProperties properties) {
        this.properties = properties;
    }

    public boolean isValid(String answer) {
        if (answer == null || answer.isBlank()) {
            return false;
        }
        if (answer.contains("```") || answer.contains("~~~")) {
            return false;
        }
        int limit = Math.min(EXISTING_CHAT_RESPONSE_CODE_POINT_LIMIT,
                properties.getMaxOutputCodePoints());
        return answer.codePointCount(0, answer.length()) <= limit;
    }

    public void validate(String answer) {
        if (!isValid(answer)) {
            throw new LlmProviderException(LlmFailureKind.TRUNCATED_OUTPUT);
        }
    }
}

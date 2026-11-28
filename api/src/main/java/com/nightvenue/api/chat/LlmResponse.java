package com.nightvenue.api.chat;

public record LlmResponse(
        String text,
        Integer inputTokens,
        Integer outputTokens,
        long latencyMs
) {
    public LlmResponse {
        if (text == null) {
            throw new IllegalArgumentException("text must not be null");
        }
        if (inputTokens != null && inputTokens < 0) {
            throw new IllegalArgumentException("inputTokens must be null or >= 0");
        }
        if (outputTokens != null && outputTokens < 0) {
            throw new IllegalArgumentException("outputTokens must be null or >= 0");
        }
        if (latencyMs < 0) {
            throw new IllegalArgumentException("latencyMs must be >= 0");
        }
    }

    @Override
    public String toString() {
        return "LlmResponse[textLength=" + text.length()
                + ", inputTokens=" + inputTokens
                + ", outputTokens=" + outputTokens
                + ", latencyMs=" + latencyMs + "]";
    }
}

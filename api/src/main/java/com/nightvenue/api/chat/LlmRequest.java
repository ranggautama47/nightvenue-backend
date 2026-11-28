package com.nightvenue.api.chat;

public record LlmRequest(
        String systemInstruction,
        String venueContext,
        String userMessage,
        int maxOutputTokens
) {
    public LlmRequest {
        if (systemInstruction == null || venueContext == null || userMessage == null) {
            throw new IllegalArgumentException("systemInstruction, venueContext, and userMessage must not be null");
        }
        if (maxOutputTokens < 1) {
            throw new IllegalArgumentException("maxOutputTokens must be at least 1");
        }
    }

    @Override
    public String toString() {
        return "LlmRequest[systemInstructionLength=" + systemInstruction.length()
                + ", venueContextLength=" + venueContext.length()
                + ", userMessageLength=" + userMessage.length()
                + ", maxOutputTokens=" + maxOutputTokens + "]";
    }
}

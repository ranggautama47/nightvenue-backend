package com.nightvenue.api.chat;

public record LlmOutcome(
        LlmResponse response,
        LlmProviderType provider,
        String model,
        LlmFailureKind failureKind,
        long elapsedMs
) {
    public boolean succeeded() {
        return response != null && failureKind == null;
    }

    public static LlmOutcome success(LlmResponse response, LlmProviderType provider,
                                     String model, long elapsedMs) {
        return new LlmOutcome(response, provider, model, null, elapsedMs);
    }

    public static LlmOutcome failure(LlmFailureKind kind, long elapsedMs) {
        return new LlmOutcome(null, null, null, kind, elapsedMs);
    }
}

package com.nightvenue.api.chat;

public final class ChatLlmEligibility {

    private ChatLlmEligibility() {
    }

    public static boolean shouldAttempt(
            ChatRoute baseRoute,
            boolean classifierAvailable,
            ChatIntent intent,
            boolean hasCredentials
    ) {
        if (baseRoute != ChatRoute.ADVANCED_AI_REQUIRED
                || !classifierAvailable
                || intent == null
                || !hasCredentials) {
            return false;
        }
        return ChatRoutingPolicy.llmEligible(intent);
    }
}

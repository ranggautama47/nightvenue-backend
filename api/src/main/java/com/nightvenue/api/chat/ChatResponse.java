package com.nightvenue.api.chat;

import java.math.BigDecimal;
import java.util.List;

public record ChatResponse(
        String answer,
        String route,
        String intent,
        BigDecimal confidence,
        String modelVersion,
        List<QuickReply> quickReplies
) {
    public ChatResponse {
        quickReplies = quickReplies == null ? List.of() : List.copyOf(quickReplies);
    }
}

package com.nightvenue.api.chat;

import java.math.BigDecimal;
import java.util.Objects;

public record ChatClassification(
        ChatIntent intent,
        BigDecimal confidence,
        String modelVersion,
        Interaction interaction,
        CourtesyPrefix courtesyPrefix) {

    public ChatClassification(ChatIntent intent, BigDecimal confidence, String modelVersion) {
        this(intent, confidence, modelVersion, null, null);
    }

    public ChatClassification(ChatIntent intent, BigDecimal confidence, String modelVersion,
                              Interaction interaction) {
        this(intent, confidence, modelVersion, interaction, null);
    }

    public enum Kind { GREETING, FAREWELL, THANKS }

    public enum Language { ID, EN }

    public enum CourtesyPrefix { GREETING_ID, GREETING_EN, THANKS_ID, THANKS_EN }

    public record Interaction(Kind kind, Language language, String salutation) {
        public Interaction {
            Objects.requireNonNull(kind, "kind must not be null");
            Objects.requireNonNull(language, "language must not be null");
        }
    }
}

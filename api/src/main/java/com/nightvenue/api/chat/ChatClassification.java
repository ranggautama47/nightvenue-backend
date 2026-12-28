package com.nightvenue.api.chat;

import java.math.BigDecimal;
import java.util.Objects;

public record ChatClassification(
        ChatIntent intent,
        BigDecimal confidence,
        String modelVersion,
        Interaction interaction) {

    public ChatClassification(ChatIntent intent, BigDecimal confidence, String modelVersion) {
        this(intent, confidence, modelVersion, null);
    }

    public enum Kind { GREETING, FAREWELL }

    public enum Language { ID, EN }

    public record Interaction(Kind kind, Language language, String salutation) {
        public Interaction {
            Objects.requireNonNull(kind, "kind must not be null");
            Objects.requireNonNull(language, "language must not be null");
        }
    }
}

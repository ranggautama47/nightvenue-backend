package com.nightvenue.api.chat;

import java.util.Optional;

public enum ChatIntent {
    OPENING_HOURS,
    VENUE_AREA,
    MENU_INFORMATION,
    BOTTLE_KEEPING,
    MINIMUM_SPEND,
    PROMOTION,
    TABLE_AVAILABILITY,
    RESERVATION,
    GENERAL_VENUE_INFORMATION,
    GREETING,
    FAREWELL,
    THANKS,
    ADVANCED_CONVERSATION,
    OUT_OF_SCOPE;

    public boolean isLocal() {
        return switch (this) {
            case OPENING_HOURS,
                 VENUE_AREA,
                 MENU_INFORMATION,
                 BOTTLE_KEEPING,
                 MINIMUM_SPEND,
                 PROMOTION,
                 TABLE_AVAILABILITY,
                 RESERVATION,
                 GENERAL_VENUE_INFORMATION,
                 GREETING,
                 FAREWELL,
                 THANKS -> true;
            case ADVANCED_CONVERSATION,
                 OUT_OF_SCOPE -> false;
        };
    }

    public boolean isCourtesy() {
        return switch (this) {
            case GREETING, FAREWELL, THANKS -> true;
            case OPENING_HOURS,
                 VENUE_AREA,
                 MENU_INFORMATION,
                 BOTTLE_KEEPING,
                 MINIMUM_SPEND,
                 PROMOTION,
                 TABLE_AVAILABILITY,
                 RESERVATION,
                 GENERAL_VENUE_INFORMATION,
                 ADVANCED_CONVERSATION,
                 OUT_OF_SCOPE -> false;
        };
    }

    public static Optional<ChatIntent> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(raw));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}

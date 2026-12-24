package com.nightvenue.api.chat;

public record ChatRequest(Long venueId, String message, String lastIntent) {
    public ChatRequest(Long venueId, String message) {
        this(venueId, message, null);
    }

    @Override
    public String toString() {
        return "ChatRequest[venueId=" + venueId + ", message=[REDACTED]]";
    }
}

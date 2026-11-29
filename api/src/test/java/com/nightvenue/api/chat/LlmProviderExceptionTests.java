package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LlmProviderExceptionTests {

    @Test
    void everyFailureKindHasNullCauseAndKindNameMessage() {
        for (LlmFailureKind kind : LlmFailureKind.values()) {
            LlmProviderException ex = new LlmProviderException(kind);
            assertNull(ex.getCause());
            assertEquals(kind.name(), ex.getMessage());
            assertEquals(kind, ex.kind());
        }
    }

    @Test
    void nullFailureKindThrowsNullPointerException() {
        assertThrows(NullPointerException.class, () -> new LlmProviderException(null));
    }
}

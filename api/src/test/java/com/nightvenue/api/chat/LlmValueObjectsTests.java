package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LlmValueObjectsTests {

    @Test
    void llmRequestRejectsInvalidArgumentsAndToStringHidesContent() {
        LlmRequest req = new LlmRequest("SECRET_SYS", "SECRET_CTX", "SECRET_MSG", 256);
        String str = req.toString();
        assertFalse(str.contains("SECRET_SYS"));
        assertFalse(str.contains("SECRET_CTX"));
        assertFalse(str.contains("SECRET_MSG"));
        assertTrue(str.contains("10"));
        assertTrue(str.contains("256"));

        assertThrows(IllegalArgumentException.class, () -> new LlmRequest(null, "ctx", "msg", 1));
        assertThrows(IllegalArgumentException.class, () -> new LlmRequest("sys", null, "msg", 1));
        assertThrows(IllegalArgumentException.class, () -> new LlmRequest("sys", "ctx", null, 1));
        assertThrows(IllegalArgumentException.class, () -> new LlmRequest("sys", "ctx", "msg", 0));
        assertThrows(IllegalArgumentException.class, () -> new LlmRequest("sys", "ctx", "msg", -5));
    }

    @Test
    void llmResponseRejectsInvalidArgumentsAndToStringHidesText() {
        LlmResponse res = new LlmResponse("SECRET_REPLY", 12, 34, 150L);
        String str = res.toString();
        assertFalse(str.contains("SECRET_REPLY"));
        assertTrue(str.contains("12"));
        assertTrue(str.contains("34"));
        assertTrue(str.contains("150"));

        LlmResponse nullTokens = new LlmResponse("", null, null, 0L);
        assertNull(nullTokens.inputTokens());
        assertNull(nullTokens.outputTokens());

        assertThrows(IllegalArgumentException.class, () -> new LlmResponse(null, 1, 1, 0L));
        assertThrows(IllegalArgumentException.class, () -> new LlmResponse("ok", -1, 1, 0L));
        assertThrows(IllegalArgumentException.class, () -> new LlmResponse("ok", 1, -1, 0L));
        assertThrows(IllegalArgumentException.class, () -> new LlmResponse("ok", 1, 1, -1L));
    }
}

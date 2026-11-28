package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LlmBulkheadTests {

    @Test
    void enforcesGlobalAndPerProviderLimitsWithoutLeakingPermits() {
        LlmProperties props = new LlmProperties();
        props.setMaxConcurrencyGlobal(2);
        props.setMaxConcurrencyPerProvider(1);
        LlmBulkhead bulkhead = new LlmBulkhead(props);

        assertEquals(2, bulkhead.availableGlobal());
        assertEquals(1, bulkhead.availableFor(LlmProviderType.GEMINI));
        assertEquals(1, bulkhead.availableFor(LlmProviderType.GROQ));

        LlmBulkhead.Permit geminiPermit = bulkhead.acquire(LlmProviderType.GEMINI);
        assertEquals(1, bulkhead.availableGlobal());
        assertEquals(0, bulkhead.availableFor(LlmProviderType.GEMINI));

        LlmProviderException perProviderFull = assertThrows(LlmProviderException.class,
                () -> bulkhead.acquire(LlmProviderType.GEMINI));
        assertEquals(LlmFailureKind.BULKHEAD_FULL, perProviderFull.kind());
        assertEquals("BULKHEAD_FULL", perProviderFull.getMessage());
        assertNull(perProviderFull.getCause());
        assertEquals(1, bulkhead.availableGlobal());
        assertEquals(0, bulkhead.availableFor(LlmProviderType.GEMINI));

        LlmBulkhead.Permit groqPermit = bulkhead.acquire(LlmProviderType.GROQ);
        assertEquals(0, bulkhead.availableGlobal());
        assertEquals(0, bulkhead.availableFor(LlmProviderType.GROQ));

        LlmProviderException globalFull = assertThrows(LlmProviderException.class,
                () -> bulkhead.acquire(LlmProviderType.GROQ));
        assertEquals(LlmFailureKind.BULKHEAD_FULL, globalFull.kind());
        assertNull(globalFull.getCause());

        geminiPermit.close();
        geminiPermit.close();
        assertEquals(1, bulkhead.availableGlobal());
        assertEquals(1, bulkhead.availableFor(LlmProviderType.GEMINI));

        groqPermit.close();
        groqPermit.close();
        assertEquals(2, bulkhead.availableGlobal());
        assertEquals(1, bulkhead.availableFor(LlmProviderType.GROQ));
    }
}

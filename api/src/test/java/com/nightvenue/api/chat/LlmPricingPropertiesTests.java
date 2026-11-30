package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LlmPricingPropertiesTests {

    private static LlmPricingProperties.Entry entry(LlmProviderType provider, String model,
                                                     BigDecimal inputPerMillion,
                                                     BigDecimal outputPerMillion) {
        LlmPricingProperties.Entry entry = new LlmPricingProperties.Entry();
        entry.setProvider(provider);
        entry.setModel(model);
        entry.setInputPerMillionUsd(inputPerMillion);
        entry.setOutputPerMillionUsd(outputPerMillion);
        return entry;
    }

    @Test
    void emptyDefaultIsValid() {
        LlmPricingProperties props = new LlmPricingProperties();
        assertTrue(props.getEntries().isEmpty());
        assertNull(props.getVersion());
        assertDoesNotThrow(props::validate);
        assertDoesNotThrow(props::afterPropertiesSet);
    }

    @Test
    void negativeRateRejected() {
        // TEST FIXTURE, not a real price
        LlmPricingProperties props = new LlmPricingProperties();
        props.setVersion("fixture-v1");
        props.setEntries(List.of(entry(LlmProviderType.GEMINI, "gemini-4-hydrogen",
                new BigDecimal("-0.1"), BigDecimal.ZERO)));
        assertThrows(IllegalStateException.class, props::validate);
    }

    @Test
    void nonEmptyEntriesWithoutVersionRejected() {
        // TEST FIXTURE, not a real price
        LlmPricingProperties props = new LlmPricingProperties();
        props.setEntries(List.of(entry(LlmProviderType.GEMINI, "gemini-4-hydrogen",
                BigDecimal.ONE, BigDecimal.ONE)));
        assertThrows(IllegalStateException.class, props::validate);
    }

    @Test
    void versionLongerThan40Rejected() {
        // TEST FIXTURE, not a real price
        LlmPricingProperties props = new LlmPricingProperties();
        props.setVersion("v".repeat(41));
        props.setEntries(List.of(entry(LlmProviderType.GEMINI, "gemini-4-hydrogen",
                BigDecimal.ONE, BigDecimal.ONE)));
        assertThrows(IllegalStateException.class, props::validate);
    }

    @Test
    void duplicateProviderAndModelRejected() {
        // TEST FIXTURE, not a real price
        LlmPricingProperties props = new LlmPricingProperties();
        props.setVersion("fixture-v1");
        props.setEntries(List.of(
                entry(LlmProviderType.GEMINI, "gemini-4-hydrogen", BigDecimal.ONE, BigDecimal.ONE),
                entry(LlmProviderType.GEMINI, "gemini-4-hydrogen", BigDecimal.ONE, BigDecimal.ONE)));
        assertThrows(IllegalStateException.class, props::validate);
    }
}

package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class LlmCostEstimatorTests {

    private static LlmPricingProperties propertiesWithRate(LlmProviderType provider, String model,
                                                            BigDecimal inputPerMillion,
                                                            BigDecimal outputPerMillion) {
        LlmPricingProperties props = new LlmPricingProperties();
        props.setVersion("fixture-v1");
        LlmPricingProperties.Entry entry = new LlmPricingProperties.Entry();
        entry.setProvider(provider);
        entry.setModel(model);
        entry.setInputPerMillionUsd(inputPerMillion);
        entry.setOutputPerMillionUsd(outputPerMillion);
        props.setEntries(List.of(entry));
        return props;
    }

    @Test
    void estimateUsesFixtureRatesAndScalesToSixDecimals() {
        // TEST FIXTURE, not a real price
        LlmCostEstimator estimator = new LlmCostEstimator(propertiesWithRate(
                LlmProviderType.GEMINI, "gemini-4-hydrogen",
                new BigDecimal("1.000000"), new BigDecimal("2.000000")));
        Optional<LlmCostEstimator.Estimate> result =
                estimator.estimate(LlmProviderType.GEMINI, "gemini-4-hydrogen", 268, 85);
        assertTrue(result.isPresent());
        assertEquals(0, new BigDecimal("0.000438").compareTo(result.get().costUsd()));
        assertEquals(6, result.get().costUsd().scale());
        assertEquals("fixture-v1", result.get().pricingVersion());
    }

    @Test
    void estimateRoundsHalfUpAtSixthDecimal() {
        // TEST FIXTURE, not a real price
        LlmCostEstimator estimator = new LlmCostEstimator(propertiesWithRate(
                LlmProviderType.GROQ, "test-model", new BigDecimal("0.5"), BigDecimal.ZERO));
        Optional<LlmCostEstimator.Estimate> result =
                estimator.estimate(LlmProviderType.GROQ, "test-model", 1, 0);
        assertTrue(result.isPresent());
        assertEquals(0, new BigDecimal("0.000001").compareTo(result.get().costUsd()));
    }

    @Test
    void estimateUsesProvidedTokenCountsAsGiven() {
        // TEST FIXTURE, not a real price
        LlmCostEstimator estimator = new LlmCostEstimator(propertiesWithRate(
                LlmProviderType.GROQ, "test-model",
                new BigDecimal("1.000000"), new BigDecimal("2.000000")));
        Optional<LlmCostEstimator.Estimate> result =
                estimator.estimate(LlmProviderType.GROQ, "test-model", 53, 292);
        assertTrue(result.isPresent());
        assertEquals(0, new BigDecimal("0.000637").compareTo(result.get().costUsd()));
    }

    @Test
    void unsetRateReturnsEmpty() {
        // TEST FIXTURE, not a real price
        LlmPricingProperties props = propertiesWithRate(
                LlmProviderType.GEMINI, "gemini-4-hydrogen", null, new BigDecimal("2.000000"));
        LlmCostEstimator estimator = new LlmCostEstimator(props);
        assertTrue(estimator.estimate(LlmProviderType.GEMINI, "gemini-4-hydrogen", 268, 85).isEmpty());
    }

    @Test
    void nullTokenReturnsEmpty() {
        // TEST FIXTURE, not a real price
        LlmCostEstimator estimator = new LlmCostEstimator(propertiesWithRate(
                LlmProviderType.GEMINI, "gemini-4-hydrogen",
                new BigDecimal("1.000000"), new BigDecimal("2.000000")));
        assertTrue(estimator.estimate(LlmProviderType.GEMINI, "gemini-4-hydrogen", null, 85).isEmpty());
        assertTrue(estimator.estimate(LlmProviderType.GEMINI, "gemini-4-hydrogen", 268, null).isEmpty());
    }

    @Test
    void negativeTokenReturnsEmpty() {
        // TEST FIXTURE, not a real price
        LlmCostEstimator estimator = new LlmCostEstimator(propertiesWithRate(
                LlmProviderType.GEMINI, "gemini-4-hydrogen",
                new BigDecimal("1.000000"), new BigDecimal("2.000000")));
        assertTrue(estimator.estimate(LlmProviderType.GEMINI, "gemini-4-hydrogen", -1, 85).isEmpty());
        assertTrue(estimator.estimate(LlmProviderType.GEMINI, "gemini-4-hydrogen", 268, -1).isEmpty());
    }

    @Test
    void unknownModelReturnsEmpty() {
        // TEST FIXTURE, not a real price
        LlmCostEstimator estimator = new LlmCostEstimator(propertiesWithRate(
                LlmProviderType.GEMINI, "gemini-4-hydrogen",
                new BigDecimal("1.000000"), new BigDecimal("2.000000")));
        assertTrue(estimator.estimate(LlmProviderType.GEMINI, "other-model", 268, 85).isEmpty());
    }

    @Test
    void providerMismatchReturnsEmpty() {
        // TEST FIXTURE, not a real price
        LlmCostEstimator estimator = new LlmCostEstimator(propertiesWithRate(
                LlmProviderType.GEMINI, "gemini-4-hydrogen",
                new BigDecimal("1.000000"), new BigDecimal("2.000000")));
        assertTrue(estimator.estimate(LlmProviderType.GROQ, "gemini-4-hydrogen", 268, 85).isEmpty());
    }
}

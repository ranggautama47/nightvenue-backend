package com.nightvenue.api.chat;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

@Component
public class LlmCostEstimator {

    private static final BigDecimal ONE_MILLION = BigDecimal.valueOf(1_000_000L);

    private final LlmPricingProperties properties;

    public LlmCostEstimator(LlmPricingProperties properties) {
        this.properties = properties;
    }

    public Optional<Estimate> estimate(LlmProviderType provider, String model,
                                       Integer inputTokens, Integer outputTokens) {
        if (properties == null || provider == null || model == null
                || inputTokens == null || outputTokens == null
                || inputTokens < 0 || outputTokens < 0) {
            return Optional.empty();
        }
        LlmPricingProperties.Entry match = null;
        for (LlmPricingProperties.Entry entry : properties.getEntries()) {
            if (entry != null && entry.getProvider() == provider && model.equals(entry.getModel())) {
                match = entry;
                break;
            }
        }
        if (match == null || match.getInputPerMillionUsd() == null
                || match.getOutputPerMillionUsd() == null) {
            return Optional.empty();
        }
        BigDecimal inputCost = BigDecimal.valueOf(inputTokens.longValue())
                .multiply(match.getInputPerMillionUsd());
        BigDecimal outputCost = BigDecimal.valueOf(outputTokens.longValue())
                .multiply(match.getOutputPerMillionUsd());
        BigDecimal cost = inputCost.add(outputCost).divide(ONE_MILLION, 6, RoundingMode.HALF_UP);
        return Optional.of(new Estimate(cost, properties.getVersion()));
    }

    public record Estimate(BigDecimal costUsd, String pricingVersion) {
    }
}

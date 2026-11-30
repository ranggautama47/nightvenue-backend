package com.nightvenue.api.chat;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@ConfigurationProperties(prefix = "nightvenue.chat.llm-pricing")
public class LlmPricingProperties implements InitializingBean {

    private String version;
    private String source;
    private String effectiveDate;
    private List<Entry> entries = new ArrayList<>();

    public LlmPricingProperties() {
    }

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    public void validate() {
        List<Entry> current = entries == null ? List.of() : entries;
        Set<String> seen = new HashSet<>();
        for (Entry entry : current) {
            if (entry == null || entry.getProvider() == null || isBlank(entry.getModel())) {
                throw new IllegalStateException("nightvenue.chat.llm-pricing.entries needs provider and model");
            }
            BigDecimal input = entry.getInputPerMillionUsd();
            BigDecimal output = entry.getOutputPerMillionUsd();
            if ((input != null && input.signum() < 0) || (output != null && output.signum() < 0)) {
                throw new IllegalStateException("nightvenue.chat.llm-pricing rates must not be negative");
            }
            if (!seen.add(entry.getProvider().name() + "|" + entry.getModel())) {
                throw new IllegalStateException("nightvenue.chat.llm-pricing.entries has a duplicate provider and model");
            }
        }
        if (!current.isEmpty() && (isBlank(version) || version.length() > 40)) {
            throw new IllegalStateException("nightvenue.chat.llm-pricing.version is required and at most 40 characters");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getEffectiveDate() { return effectiveDate; }
    public void setEffectiveDate(String effectiveDate) { this.effectiveDate = effectiveDate; }
    public List<Entry> getEntries() { return entries == null ? List.of() : entries; }
    public void setEntries(List<Entry> entries) { this.entries = entries == null ? new ArrayList<>() : new ArrayList<>(entries); }

    public static class Entry {
        private LlmProviderType provider;
        private String model;
        private BigDecimal inputPerMillionUsd;
        private BigDecimal outputPerMillionUsd;

        public LlmProviderType getProvider() { return provider; }
        public void setProvider(LlmProviderType provider) { this.provider = provider; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public BigDecimal getInputPerMillionUsd() { return inputPerMillionUsd; }
        public void setInputPerMillionUsd(BigDecimal inputPerMillionUsd) {
            this.inputPerMillionUsd = inputPerMillionUsd;
        }
        public BigDecimal getOutputPerMillionUsd() { return outputPerMillionUsd; }
        public void setOutputPerMillionUsd(BigDecimal outputPerMillionUsd) {
            this.outputPerMillionUsd = outputPerMillionUsd;
        }
    }
}

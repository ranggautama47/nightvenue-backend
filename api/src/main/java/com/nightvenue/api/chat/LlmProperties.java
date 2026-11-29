package com.nightvenue.api.chat;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Component
@ConfigurationProperties(prefix = "nightvenue.chat.llm")
public final class LlmProperties implements InitializingBean {

    private static final int MAX_MODELS_PER_PROVIDER = 3;
    private static final Pattern GEMINI_MODEL_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$");
    private static final Pattern GROQ_MODEL_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._/-]{0,79}$");

    private int connectTimeoutMs = 3000;
    private int timeoutMs = 10000;
    private int totalDeadlineMs = 15000;
    private int maxConcurrencyGlobal = 16;
    private int maxConcurrencyPerProvider = 8;
    private int maxOutputTokens = 2048;
    private int maxOutputCodePoints = 1500;
    private int maxContextCodePoints = 4000;
    private int maxResponseBytes = 65536;
    private List<String> geminiModels = List.of(
            "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite");
    private List<String> groqModels = List.of(
            "openai/gpt-oss-20b", "openai/gpt-oss-120b");

    public LlmProperties() {
    }

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    public void validate() {
        if (totalDeadlineMs < 1000 || totalDeadlineMs > 60000) {
            throw new IllegalStateException("nightvenue.chat.llm.totalDeadlineMs must be between 1000 and 60000");
        }
        if (timeoutMs < 1000 || timeoutMs > 60000) {
            throw new IllegalStateException("nightvenue.chat.llm.timeoutMs must be between 1000 and 60000");
        }
        if (connectTimeoutMs < 500 || connectTimeoutMs > timeoutMs) {
            throw new IllegalStateException("nightvenue.chat.llm.connectTimeoutMs must be between 500 and timeoutMs");
        }
        if (maxConcurrencyGlobal < 1 || maxConcurrencyGlobal > 256) {
            throw new IllegalStateException("nightvenue.chat.llm.maxConcurrencyGlobal must be between 1 and 256");
        }
        if (maxConcurrencyPerProvider < 1 || maxConcurrencyPerProvider > maxConcurrencyGlobal) {
            throw new IllegalStateException("nightvenue.chat.llm.maxConcurrencyPerProvider must be between 1 and maxConcurrencyGlobal");
        }
        if (maxOutputTokens < 1 || maxOutputTokens > 4096) {
            throw new IllegalStateException("nightvenue.chat.llm.maxOutputTokens must be between 1 and 4096");
        }
        if (maxOutputCodePoints < 100 || maxOutputCodePoints > 10000) {
            throw new IllegalStateException("nightvenue.chat.llm.maxOutputCodePoints must be between 100 and 10000");
        }
        if (maxContextCodePoints < 500 || maxContextCodePoints > 20000) {
            throw new IllegalStateException("nightvenue.chat.llm.maxContextCodePoints must be between 500 and 20000");
        }
        if (maxResponseBytes < 4096 || maxResponseBytes > 1048576) {
            throw new IllegalStateException("nightvenue.chat.llm.maxResponseBytes must be between 4096 and 1048576");
        }
        validateModels("nightvenue.chat.llm.geminiModels", geminiModels, GEMINI_MODEL_PATTERN);
        validateModels("nightvenue.chat.llm.groqModels", groqModels, GROQ_MODEL_PATTERN);
    }

    private static void validateModels(String key, List<String> models, Pattern pattern) {
        if (models == null || models.isEmpty() || models.size() > MAX_MODELS_PER_PROVIDER) {
            throw new IllegalStateException(key + " must contain 1 to " + MAX_MODELS_PER_PROVIDER + " models");
        }
        Set<String> seen = new HashSet<>();
        for (String model : models) {
            if (model == null || !pattern.matcher(model).matches()) {
                throw new IllegalStateException(key + " contains an invalid model identifier");
            }
            if (!seen.add(model)) {
                throw new IllegalStateException(key + " must not contain duplicate models");
            }
        }
    }

    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
    public int getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(int timeoutMs) { this.timeoutMs = timeoutMs; }
    public int getTotalDeadlineMs() { return totalDeadlineMs; }
    public void setTotalDeadlineMs(int totalDeadlineMs) { this.totalDeadlineMs = totalDeadlineMs; }
    public int getMaxConcurrencyGlobal() { return maxConcurrencyGlobal; }
    public void setMaxConcurrencyGlobal(int maxConcurrencyGlobal) { this.maxConcurrencyGlobal = maxConcurrencyGlobal; }
    public int getMaxConcurrencyPerProvider() { return maxConcurrencyPerProvider; }
    public void setMaxConcurrencyPerProvider(int maxConcurrencyPerProvider) { this.maxConcurrencyPerProvider = maxConcurrencyPerProvider; }
    public int getMaxOutputTokens() { return maxOutputTokens; }
    public void setMaxOutputTokens(int maxOutputTokens) { this.maxOutputTokens = maxOutputTokens; }
    public int getMaxOutputCodePoints() { return maxOutputCodePoints; }
    public void setMaxOutputCodePoints(int maxOutputCodePoints) { this.maxOutputCodePoints = maxOutputCodePoints; }
    public int getMaxContextCodePoints() { return maxContextCodePoints; }
    public void setMaxContextCodePoints(int maxContextCodePoints) { this.maxContextCodePoints = maxContextCodePoints; }
    public int getMaxResponseBytes() { return maxResponseBytes; }
    public void setMaxResponseBytes(int maxResponseBytes) { this.maxResponseBytes = maxResponseBytes; }
    public List<String> getGeminiModels() { return geminiModels == null ? List.of() : geminiModels; }
    public void setGeminiModels(List<String> geminiModels) {
        this.geminiModels = geminiModels == null ? null : Collections.unmodifiableList(new ArrayList<>(geminiModels));
    }
    public List<String> getGroqModels() { return groqModels == null ? List.of() : groqModels; }
    public void setGroqModels(List<String> groqModels) {
        this.groqModels = groqModels == null ? null : Collections.unmodifiableList(new ArrayList<>(groqModels));
    }

    @Override
    public String toString() {
        return "LlmProperties{connectTimeoutMs=" + connectTimeoutMs
                + ", timeoutMs=" + timeoutMs
                + ", totalDeadlineMs=" + totalDeadlineMs
                + ", maxConcurrencyGlobal=" + maxConcurrencyGlobal
                + ", maxConcurrencyPerProvider=" + maxConcurrencyPerProvider
                + ", maxOutputTokens=" + maxOutputTokens
                + ", maxOutputCodePoints=" + maxOutputCodePoints
                + ", maxContextCodePoints=" + maxContextCodePoints
                + ", maxResponseBytes=" + maxResponseBytes + "}";
    }
}

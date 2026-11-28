package com.nightvenue.api.chat;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "nightvenue.chat.llm")
public final class LlmProperties implements InitializingBean {

    private int connectTimeoutMs = 3000;
    private int timeoutMs = 10000;
    private int maxConcurrencyGlobal = 16;
    private int maxConcurrencyPerProvider = 8;
    private int maxOutputTokens = 512;
    private int maxOutputCodePoints = 1500;
    private int maxContextCodePoints = 4000;
    private int maxResponseBytes = 65536;

    public LlmProperties() {
    }

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    public void validate() {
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
    }

    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
    public int getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(int timeoutMs) { this.timeoutMs = timeoutMs; }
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

    @Override
    public String toString() {
        return "LlmProperties{connectTimeoutMs=" + connectTimeoutMs
                + ", timeoutMs=" + timeoutMs
                + ", maxConcurrencyGlobal=" + maxConcurrencyGlobal
                + ", maxConcurrencyPerProvider=" + maxConcurrencyPerProvider
                + ", maxOutputTokens=" + maxOutputTokens
                + ", maxOutputCodePoints=" + maxOutputCodePoints
                + ", maxContextCodePoints=" + maxContextCodePoints
                + ", maxResponseBytes=" + maxResponseBytes + "}";
    }
}

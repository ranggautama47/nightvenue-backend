package com.nightvenue.api.chat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LlmPropertiesTests {

    @Test
    void defaultsMatchApprovedValuesAndValidatePasses() {
        LlmProperties props = new LlmProperties();
        assertEquals(3000, props.getConnectTimeoutMs());
        assertEquals(10000, props.getTimeoutMs());
        assertEquals(16, props.getMaxConcurrencyGlobal());
        assertEquals(8, props.getMaxConcurrencyPerProvider());
        assertEquals(2048, props.getMaxOutputTokens());
        assertEquals(1500, props.getMaxOutputCodePoints());
        assertEquals(4000, props.getMaxContextCodePoints());
        assertEquals(65536, props.getMaxResponseBytes());

        assertDoesNotThrow(props::validate);
        assertDoesNotThrow(props::afterPropertiesSet);
    }

    @Test
    void timeoutMsBoundsAndCrossFieldConnectTimeout() {
        LlmProperties minProps = new LlmProperties();
        minProps.setTimeoutMs(1000);
        minProps.setConnectTimeoutMs(500);
        assertDoesNotThrow(minProps::validate);

        LlmProperties equalProps = new LlmProperties();
        equalProps.setTimeoutMs(1000);
        equalProps.setConnectTimeoutMs(1000);
        assertDoesNotThrow(equalProps::validate);

        LlmProperties maxProps = new LlmProperties();
        maxProps.setTimeoutMs(60000);
        maxProps.setConnectTimeoutMs(60000);
        assertDoesNotThrow(maxProps::validate);

        LlmProperties belowTimeout = new LlmProperties();
        belowTimeout.setTimeoutMs(999);
        assertThrows(IllegalStateException.class, belowTimeout::validate);

        LlmProperties aboveTimeout = new LlmProperties();
        aboveTimeout.setTimeoutMs(60001);
        assertThrows(IllegalStateException.class, aboveTimeout::validate);

        LlmProperties belowConnect = new LlmProperties();
        belowConnect.setConnectTimeoutMs(499);
        assertThrows(IllegalStateException.class, belowConnect::validate);

        LlmProperties connectExceedsTimeout = new LlmProperties();
        connectExceedsTimeout.setTimeoutMs(5000);
        connectExceedsTimeout.setConnectTimeoutMs(5001);
        assertThrows(IllegalStateException.class, connectExceedsTimeout::validate);
    }

    @Test
    void concurrencyBoundsAndCrossFieldPerProvider() {
        LlmProperties minProps = new LlmProperties();
        minProps.setMaxConcurrencyGlobal(1);
        minProps.setMaxConcurrencyPerProvider(1);
        assertDoesNotThrow(minProps::validate);

        LlmProperties maxProps = new LlmProperties();
        maxProps.setMaxConcurrencyGlobal(256);
        maxProps.setMaxConcurrencyPerProvider(256);
        assertDoesNotThrow(maxProps::validate);

        LlmProperties belowGlobal = new LlmProperties();
        belowGlobal.setMaxConcurrencyGlobal(0);
        assertThrows(IllegalStateException.class, belowGlobal::validate);

        LlmProperties aboveGlobal = new LlmProperties();
        aboveGlobal.setMaxConcurrencyGlobal(257);
        assertThrows(IllegalStateException.class, aboveGlobal::validate);

        LlmProperties belowPerProvider = new LlmProperties();
        belowPerProvider.setMaxConcurrencyPerProvider(0);
        assertThrows(IllegalStateException.class, belowPerProvider::validate);

        LlmProperties perProviderExceedsGlobal = new LlmProperties();
        perProviderExceedsGlobal.setMaxConcurrencyGlobal(8);
        perProviderExceedsGlobal.setMaxConcurrencyPerProvider(9);
        assertThrows(IllegalStateException.class, perProviderExceedsGlobal::validate);
    }

    @Test
    void tokenCodePointAndResponseByteBounds() {
        LlmProperties minProps = new LlmProperties();
        minProps.setMaxOutputTokens(1);
        minProps.setMaxOutputCodePoints(100);
        minProps.setMaxContextCodePoints(500);
        minProps.setMaxResponseBytes(4096);
        assertDoesNotThrow(minProps::validate);

        LlmProperties maxProps = new LlmProperties();
        maxProps.setMaxOutputTokens(4096);
        maxProps.setMaxOutputCodePoints(10000);
        maxProps.setMaxContextCodePoints(20000);
        maxProps.setMaxResponseBytes(1048576);
        assertDoesNotThrow(maxProps::validate);

        LlmProperties badTokensLow = new LlmProperties();
        badTokensLow.setMaxOutputTokens(0);
        assertThrows(IllegalStateException.class, badTokensLow::validate);

        LlmProperties badTokensHigh = new LlmProperties();
        badTokensHigh.setMaxOutputTokens(4097);
        assertThrows(IllegalStateException.class, badTokensHigh::validate);

        LlmProperties badOutCpLow = new LlmProperties();
        badOutCpLow.setMaxOutputCodePoints(99);
        assertThrows(IllegalStateException.class, badOutCpLow::validate);

        LlmProperties badOutCpHigh = new LlmProperties();
        badOutCpHigh.setMaxOutputCodePoints(10001);
        assertThrows(IllegalStateException.class, badOutCpHigh::validate);

        LlmProperties badCtxCpLow = new LlmProperties();
        badCtxCpLow.setMaxContextCodePoints(499);
        assertThrows(IllegalStateException.class, badCtxCpLow::validate);

        LlmProperties badCtxCpHigh = new LlmProperties();
        badCtxCpHigh.setMaxContextCodePoints(20001);
        assertThrows(IllegalStateException.class, badCtxCpHigh::validate);

        LlmProperties badBytesLow = new LlmProperties();
        badBytesLow.setMaxResponseBytes(4095);
        assertThrows(IllegalStateException.class, badBytesLow::validate);

        LlmProperties badBytesHigh = new LlmProperties();
        badBytesHigh.setMaxResponseBytes(1048577);
        assertThrows(IllegalStateException.class, badBytesHigh::validate);
    }

    @Test
    void afterPropertiesSetDelegatesToValidate() {
        LlmProperties invalid = new LlmProperties();
        invalid.setTimeoutMs(500);
        assertThrows(IllegalStateException.class, invalid::afterPropertiesSet);
    }

    @Test
    void totalDeadlineBoundsAndModelListValidation() {
        LlmProperties minDeadline = new LlmProperties();
        minDeadline.setTotalDeadlineMs(1000);
        assertDoesNotThrow(minDeadline::validate);

        LlmProperties maxDeadline = new LlmProperties();
        maxDeadline.setTotalDeadlineMs(60000);
        assertDoesNotThrow(maxDeadline::validate);

        LlmProperties lowDeadline = new LlmProperties();
        lowDeadline.setTotalDeadlineMs(999);
        assertThrows(IllegalStateException.class, lowDeadline::validate);

        LlmProperties highDeadline = new LlmProperties();
        highDeadline.setTotalDeadlineMs(60001);
        assertThrows(IllegalStateException.class, highDeadline::validate);

        LlmProperties emptyGemini = new LlmProperties();
        emptyGemini.setGeminiModels(List.of());
        assertThrows(IllegalStateException.class, emptyGemini::validate);

        LlmProperties nullGemini = new LlmProperties();
        nullGemini.setGeminiModels(null);
        assertThrows(IllegalStateException.class, nullGemini::validate);

        LlmProperties tooManyGemini = new LlmProperties();
        tooManyGemini.setGeminiModels(List.of("m1", "m2", "m3", "m4"));
        assertThrows(IllegalStateException.class, tooManyGemini::validate);

        LlmProperties dupGemini = new LlmProperties();
        dupGemini.setGeminiModels(List.of("gemini-4-hydrogen", "gemini-4-hydrogen"));
        assertThrows(IllegalStateException.class, dupGemini::validate);

        LlmProperties invalidGemini = new LlmProperties();
        invalidGemini.setGeminiModels(List.of("bad/model"));
        assertThrows(IllegalStateException.class, invalidGemini::validate);

        LlmProperties emptyGroq = new LlmProperties();
        emptyGroq.setGroqModels(List.of());
        assertThrows(IllegalStateException.class, emptyGroq::validate);

        LlmProperties invalidGroq = new LlmProperties();
        invalidGroq.setGroqModels(List.of("bad?model"));
        assertThrows(IllegalStateException.class, invalidGroq::validate);
    }

    @Test
    void bindsCommaSeparatedModelListsViaSpringBinder() {
        MapConfigurationPropertySource source = new MapConfigurationPropertySource(Map.of(
                "nightvenue.chat.llm.gemini-models", "gemini-4-hydrogen,gemini-3.8-flash",
                "nightvenue.chat.llm.groq-models", "openai/gpt-oss-20b,openai/gpt-oss-120b,qwen/qwen3.8-27b",
                "nightvenue.chat.llm.total-deadline-ms", "15000",
                "nightvenue.chat.llm.max-output-tokens", "2048"
        ));
        LlmProperties bound = new Binder(source)
                .bind("nightvenue.chat.llm", LlmProperties.class)
                .get();
        assertEquals(List.of("gemini-4-hydrogen", "gemini-3.8-flash"), bound.getGeminiModels());
        assertEquals(List.of("openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.8-27b"),
                bound.getGroqModels());
        assertEquals(15000, bound.getTotalDeadlineMs());
        assertEquals(2048, bound.getMaxOutputTokens());
        assertDoesNotThrow(bound::validate);
    }
}

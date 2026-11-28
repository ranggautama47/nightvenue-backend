package com.nightvenue.api.chat;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

@Component
public final class GroqAdapter implements LlmProvider {

    private static final String DEFAULT_BASE_URL = "https://api.groq.com";
    private static final Pattern MODEL_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._/-]{0,79}$");

    private final LlmProperties props;
    private final LlmBulkhead bulkhead;
    private final String model;
    private final URI endpoint;
    private final HttpClient httpClient;

    @Autowired
    public GroqAdapter(
            LlmProperties props,
            LlmBulkhead bulkhead,
            @Value("${nightvenue.chat.llm.groq.model:openai/gpt-oss-20b}") String model) {
        this(props, bulkhead, model, DEFAULT_BASE_URL);
    }

    GroqAdapter(LlmProperties props, LlmBulkhead bulkhead, String model, String baseUrl) {
        this.props = Objects.requireNonNull(props, "props must not be null");
        this.bulkhead = Objects.requireNonNull(bulkhead, "bulkhead must not be null");
        if (model == null || !MODEL_PATTERN.matcher(model).matches()) {
            throw new IllegalArgumentException("Invalid Groq model identifier");
        }
        Objects.requireNonNull(baseUrl, "baseUrl must not be null");
        this.model = model;
        this.endpoint = URI.create(baseUrl + "/openai/v1/chat/completions");
        this.httpClient = LlmHttpSupport.newClient(props);
    }

    @Override
    public LlmProviderType type() {
        return LlmProviderType.GROQ;
    }

    @Override
    public LlmResponse generate(LlmCredentials credentials, LlmRequest request) throws LlmProviderException {
        Objects.requireNonNull(credentials, "credentials must not be null");
        Objects.requireNonNull(request, "request must not be null");
        if (credentials.provider() != LlmProviderType.GROQ) {
            throw new IllegalArgumentException("Credentials do not belong to this provider");
        }

        try (LlmBulkhead.Permit permit = bulkhead.acquire(LlmProviderType.GROQ)) {
            long started = System.nanoTime();
            String requestBody = buildRequestBody(request);
            LlmHttpSupport.Exchange exchange = LlmHttpSupport.post(
                    httpClient,
                    endpoint,
                    Map.of("Authorization", "Bearer " + credentials.apiKey()),
                    requestBody,
                    props);

            checkStatus(exchange.status());
            return parseSuccess(exchange.body(), started);
        }
    }

    private String buildRequestBody(LlmRequest request) {
        var mapper = LlmHttpSupport.mapper();
        ObjectNode root = mapper.createObjectNode();
        root.put("model", model);

        ArrayNode messages = root.putArray("messages");
        ObjectNode systemMessage = messages.addObject();
        systemMessage.put("role", "system");
        systemMessage.put("content", request.systemInstruction());

        ObjectNode userMessage = messages.addObject();
        userMessage.put("role", "user");
        userMessage.put("content", LlmHttpSupport.composeUserTurn(request));

        root.put("max_completion_tokens", request.maxOutputTokens());
        root.put("stream", false);

        return mapper.writeValueAsString(root);
    }

    private static void checkStatus(int status) {
        if (status == 200) {
            return;
        }
        if (status == 401 || status == 403) {
            throw new LlmProviderException(LlmFailureKind.KEY_REJECTED);
        }
        if (status == 429) {
            throw new LlmProviderException(LlmFailureKind.PROVIDER_RATE_LIMITED);
        }
        if (status > 200 && status < 300) {
            throw new LlmProviderException(LlmFailureKind.MALFORMED_RESPONSE);
        }
        throw new LlmProviderException(LlmFailureKind.PROVIDER_UNAVAILABLE);
    }

    private static LlmResponse parseSuccess(byte[] body, long startedNano) {
        JsonNode root = LlmHttpSupport.parseJsonObjectOrThrow(body);

        JsonNode choices = root.get("choices");
        if (choices == null || !choices.isArray() || choices.isEmpty()) {
            throw new LlmProviderException(LlmFailureKind.EMPTY_OUTPUT);
        }

        JsonNode first = choices.get(0);
        if (first == null || !first.isObject()) {
            throw new LlmProviderException(LlmFailureKind.MALFORMED_RESPONSE);
        }

        JsonNode finishReasonNode = first.get("finish_reason");
        if (finishReasonNode == null || !finishReasonNode.isString()) {
            throw new LlmProviderException(LlmFailureKind.MALFORMED_RESPONSE);
        }
        String finishReason = finishReasonNode.stringValue();
        if ("length".equals(finishReason)) {
            throw new LlmProviderException(LlmFailureKind.TRUNCATED_OUTPUT);
        }
        if ("content_filter".equals(finishReason)) {
            throw new LlmProviderException(LlmFailureKind.BLOCKED_OUTPUT);
        }
        if (!"stop".equals(finishReason)) {
            throw new LlmProviderException(LlmFailureKind.MALFORMED_RESPONSE);
        }

        JsonNode contentNode = first.path("message").get("content");
        if (contentNode == null || !contentNode.isString()) {
            throw new LlmProviderException(LlmFailureKind.EMPTY_OUTPUT);
        }
        String text = contentNode.stringValue();
        if (text.strip().isEmpty()) {
            throw new LlmProviderException(LlmFailureKind.EMPTY_OUTPUT);
        }

        Integer inputTokens = null;
        Integer outputTokens = null;
        JsonNode usage = root.get("usage");
        if (usage != null && usage.isObject()) {
            inputTokens = LlmHttpSupport.nonNegativeIntOrNull(usage.get("prompt_tokens"));
            outputTokens = LlmHttpSupport.nonNegativeIntOrNull(usage.get("completion_tokens"));
        }

        long latencyMs = Math.max(0L, (System.nanoTime() - startedNano) / 1_000_000L);
        return new LlmResponse(text, inputTokens, outputTokens, latencyMs);
    }
}

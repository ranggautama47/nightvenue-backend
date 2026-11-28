package com.nightvenue.api.chat;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public final class GeminiAdapter implements LlmProvider {

    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com";
    private static final String HYDROGEN_MODEL = "gemini-4-hydrogen";
    private static final String HYDROGEN_THINKING_LEVEL = "MEDIUM";
    private static final Pattern MODEL_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$");
    private static final Set<String> BLOCKED_FINISH_REASONS = Set.of(
            "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "IMAGE_SAFETY"
    );

    private final LlmProperties props;
    private final LlmBulkhead bulkhead;
    private final String baseUrl;
    private final String model;
    private final HttpClient httpClient;

    @Autowired
    public GeminiAdapter(LlmProperties props, LlmBulkhead bulkhead) {
        this(props, bulkhead,
                firstModelOrThrow(Objects.requireNonNull(props, "props must not be null").getGeminiModels()),
                DEFAULT_BASE_URL);
    }

    GeminiAdapter(LlmProperties props, LlmBulkhead bulkhead, String model, String baseUrl) {
        this.props = Objects.requireNonNull(props, "props must not be null");
        this.bulkhead = Objects.requireNonNull(bulkhead, "bulkhead must not be null");
        if (model == null || !MODEL_PATTERN.matcher(model).matches()) {
            throw new IllegalArgumentException("Invalid Gemini model identifier");
        }
        Objects.requireNonNull(baseUrl, "baseUrl must not be null");
        this.baseUrl = baseUrl;
        this.model = model;
        this.httpClient = LlmHttpSupport.newClient(props);
    }

    private static String firstModelOrThrow(List<String> models) {
        if (models == null || models.isEmpty()) {
            throw new IllegalStateException("Gemini model list must not be empty");
        }
        return models.get(0);
    }

    @Override
    public LlmProviderType type() {
        return LlmProviderType.GEMINI;
    }

    @Override
    public LlmResponse generate(LlmCredentials credentials, LlmRequest request) throws LlmProviderException {
        return generate(credentials, request, model);
    }

    public LlmResponse generate(LlmCredentials credentials, LlmRequest request, String perCallModel)
            throws LlmProviderException {
        return generate(credentials, request, perCallModel, props.getTimeoutMs());
    }

    public LlmResponse generate(LlmCredentials credentials, LlmRequest request, String perCallModel,
                                int attemptTimeoutMs) throws LlmProviderException {
        Objects.requireNonNull(credentials, "credentials must not be null");
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(perCallModel, "perCallModel must not be null");
        if (!MODEL_PATTERN.matcher(perCallModel).matches()) {
            throw new IllegalArgumentException("Invalid Gemini model identifier");
        }
        if (credentials.provider() != LlmProviderType.GEMINI) {
            throw new IllegalArgumentException("Credentials do not belong to this provider");
        }

        try (LlmBulkhead.Permit permit = bulkhead.acquire(LlmProviderType.GEMINI)) {
            long started = System.nanoTime();
            String requestBody = buildRequestBody(request, perCallModel);
            URI perCallEndpoint = URI.create(baseUrl + "/v1beta/models/" + perCallModel + ":generateContent");
            LlmHttpSupport.Exchange exchange = LlmHttpSupport.post(
                    httpClient,
                    perCallEndpoint,
                    Map.of("x-goog-api-key", credentials.apiKey()),
                    requestBody,
                    props,
                    attemptTimeoutMs);

            checkStatus(exchange);
            return parseSuccess(exchange.body(), started);
        }
    }

    private String buildRequestBody(LlmRequest request, String perCallModel) {
        var mapper = LlmHttpSupport.mapper();
        ObjectNode root = mapper.createObjectNode();

        ObjectNode systemInstruction = root.putObject("systemInstruction");
        ArrayNode sysParts = systemInstruction.putArray("parts");
        sysParts.addObject().put("text", request.systemInstruction());

        ArrayNode contents = root.putArray("contents");
        ObjectNode userContent = contents.addObject();
        userContent.put("role", "user");
        ArrayNode userParts = userContent.putArray("parts");
        userParts.addObject().put("text", LlmHttpSupport.composeUserTurn(request));

        ObjectNode generationConfig = root.putObject("generationConfig");
        generationConfig.put("maxOutputTokens", request.maxOutputTokens());
        if (HYDROGEN_MODEL.equals(perCallModel)) {
            generationConfig.putObject("thinkingConfig")
                    .put("thinkingLevel", HYDROGEN_THINKING_LEVEL);
        }

        return mapper.writeValueAsString(root);
    }

    private static void checkStatus(LlmHttpSupport.Exchange exchange) {
        int status = exchange.status();
        if (status == 200) {
            return;
        }
        if (status == 401 || status == 403) {
            throw new LlmProviderException(LlmFailureKind.KEY_REJECTED);
        }
        if (status == 400) {
            String raw = exchange.body() == null ? "" : new String(exchange.body(), StandardCharsets.UTF_8);
            if (raw.contains("API_KEY_INVALID")) {
                throw new LlmProviderException(LlmFailureKind.KEY_REJECTED);
            }
            throw new LlmProviderException(LlmFailureKind.PROVIDER_UNAVAILABLE);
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

        JsonNode promptFeedback = root.get("promptFeedback");
        if (promptFeedback != null && promptFeedback.isObject()) {
            JsonNode blockReason = promptFeedback.get("blockReason");
            if (blockReason != null && blockReason.isString() && !blockReason.stringValue().isEmpty()) {
                throw new LlmProviderException(LlmFailureKind.BLOCKED_OUTPUT);
            }
        }

        JsonNode candidates = root.get("candidates");
        if (candidates == null || !candidates.isArray() || candidates.isEmpty()) {
            throw new LlmProviderException(LlmFailureKind.EMPTY_OUTPUT);
        }

        JsonNode first = candidates.get(0);
        if (first == null || !first.isObject()) {
            throw new LlmProviderException(LlmFailureKind.MALFORMED_RESPONSE);
        }

        JsonNode finishReasonNode = first.get("finishReason");
        if (finishReasonNode == null || !finishReasonNode.isString()) {
            throw new LlmProviderException(LlmFailureKind.MALFORMED_RESPONSE);
        }
        String finishReason = finishReasonNode.stringValue();
        if ("MAX_TOKENS".equals(finishReason)) {
            throw new LlmProviderException(LlmFailureKind.TRUNCATED_OUTPUT);
        }
        if (BLOCKED_FINISH_REASONS.contains(finishReason)) {
            throw new LlmProviderException(LlmFailureKind.BLOCKED_OUTPUT);
        }
        if (!"STOP".equals(finishReason)) {
            throw new LlmProviderException(LlmFailureKind.MALFORMED_RESPONSE);
        }

        StringBuilder sb = new StringBuilder();
        JsonNode parts = first.path("content").path("parts");
        if (parts.isArray()) {
            for (JsonNode part : parts) {
                JsonNode thought = part.get("thought");
                if (thought != null && thought.isBoolean() && thought.booleanValue()) {
                    continue;
                }
                JsonNode textNode = part.get("text");
                if (textNode != null && textNode.isString()) {
                    sb.append(textNode.stringValue());
                }
            }
        }
        String text = sb.toString();
        if (text.strip().isEmpty()) {
            throw new LlmProviderException(LlmFailureKind.EMPTY_OUTPUT);
        }

        Integer inputTokens = null;
        Integer outputTokens = null;
        JsonNode usage = root.get("usageMetadata");
        if (usage != null && usage.isObject()) {
            inputTokens = LlmHttpSupport.nonNegativeIntOrNull(usage.get("promptTokenCount"));
            Integer candidatesTokens = LlmHttpSupport.nonNegativeIntOrNull(usage.get("candidatesTokenCount"));
            if (candidatesTokens != null) {
                Integer thoughtsTokens = LlmHttpSupport.nonNegativeIntOrNull(usage.get("thoughtsTokenCount"));
                outputTokens = candidatesTokens + (thoughtsTokens != null ? thoughtsTokens : 0);
            }
        }

        long latencyMs = Math.max(0L, (System.nanoTime() - startedNano) / 1_000_000L);
        return new LlmResponse(text, inputTokens, outputTokens, latencyMs);
    }
}

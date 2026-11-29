package com.nightvenue.api.chat;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongSupplier;

@Component
public final class LlmFallbackExecutor {

    private static final int MAX_ATTEMPTS = 3;
    private static final Set<LlmFailureKind> FALLBACK_ELIGIBLE = Set.of(
            LlmFailureKind.PROVIDER_UNAVAILABLE,
            LlmFailureKind.MALFORMED_RESPONSE,
            LlmFailureKind.PROVIDER_RATE_LIMITED,
            LlmFailureKind.TIMEOUT);

    private final LlmProperties properties;
    private final GeminiAdapter geminiAdapter;
    private final GroqAdapter groqAdapter;
    private final LongSupplier nanoTimeSupplier;

    @Autowired
    public LlmFallbackExecutor(LlmProperties properties, GeminiAdapter geminiAdapter, GroqAdapter groqAdapter) {
        this(properties, geminiAdapter, groqAdapter, System::nanoTime);
    }

    LlmFallbackExecutor(
            LlmProperties properties,
            GeminiAdapter geminiAdapter,
            GroqAdapter groqAdapter,
            LongSupplier nanoTimeSupplier) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.geminiAdapter = Objects.requireNonNull(geminiAdapter, "geminiAdapter must not be null");
        this.groqAdapter = Objects.requireNonNull(groqAdapter, "groqAdapter must not be null");
        this.nanoTimeSupplier = Objects.requireNonNull(nanoTimeSupplier, "nanoTimeSupplier must not be null");
    }

    public LlmOutcome generate(LlmCredentials credentials, LlmRequest request) {
        Objects.requireNonNull(credentials, "credentials must not be null");
        Objects.requireNonNull(request, "request must not be null");

        long started = nanoTimeSupplier.getAsLong();
        long deadlineNanos = started + (long) properties.getTotalDeadlineMs() * 1_000_000L;
        List<String> models = modelsFor(credentials.provider());
        if (models.isEmpty()) {
            return failure(LlmFailureKind.PROVIDER_UNAVAILABLE, started);
        }

        Set<String> attempted = new LinkedHashSet<>();
        LlmFailureKind lastFallbackKind = null;
        for (int attempt = 0; attempt < MAX_ATTEMPTS && attempted.size() < models.size(); attempt++) {
            long remainingNanos = deadlineNanos - nanoTimeSupplier.getAsLong();
            if (remainingNanos <= 0) {
                return failure(LlmFailureKind.TIMEOUT, started);
            }
            int attemptTimeoutMs = (int) Math.min(
                    (long) properties.getTimeoutMs(),
                    remainingNanos / 1_000_000L);
            if (attemptTimeoutMs < 1) {
                return failure(LlmFailureKind.TIMEOUT, started);
            }

            String model = nextDistinctModel(models, attempted);
            if (model == null) {
                break;
            }
            attempted.add(model);

            try {
                LlmResponse response = credentials.provider() == LlmProviderType.GEMINI
                        ? geminiAdapter.generate(credentials, request, model, attemptTimeoutMs)
                        : groqAdapter.generate(credentials, request, model, attemptTimeoutMs);
                long elapsed = elapsedMs(started);
                return LlmOutcome.success(response, credentials.provider(), model, elapsed);
            } catch (LlmProviderException exception) {
                if (!FALLBACK_ELIGIBLE.contains(exception.kind())) {
                    return failure(exception.kind(), started);
                }
                lastFallbackKind = exception.kind();
            } catch (RuntimeException exception) {
                return failure(LlmFailureKind.PROVIDER_UNAVAILABLE, started);
            }
        }
        return failure(lastFallbackKind == null
                ? LlmFailureKind.PROVIDER_UNAVAILABLE
                : lastFallbackKind, started);
    }

    private List<String> modelsFor(LlmProviderType provider) {
        List<String> configured = provider == LlmProviderType.GEMINI
                ? properties.getGeminiModels()
                : properties.getGroqModels();
        List<String> distinct = new ArrayList<>();
        for (String model : configured) {
            if (model != null && !model.isBlank() && !distinct.contains(model)) {
                distinct.add(model);
            }
        }
        return distinct.stream().limit(MAX_ATTEMPTS).toList();
    }

    private static String nextDistinctModel(List<String> models, Set<String> attempted) {
        for (String model : models) {
            if (!attempted.contains(model)) {
                return model;
            }
        }
        return null;
    }

    private LlmOutcome failure(LlmFailureKind kind, long started) {
        return LlmOutcome.failure(kind, elapsedMs(started));
    }

    private long elapsedMs(long started) {
        return Math.max(0L, (nanoTimeSupplier.getAsLong() - started) / 1_000_000L);
    }
}

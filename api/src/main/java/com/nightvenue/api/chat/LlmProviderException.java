package com.nightvenue.api.chat;

import java.util.Objects;

public final class LlmProviderException extends RuntimeException {

    private final LlmFailureKind kind;

    // No cause on purpose: ApiExceptionHandler resolves handlers through the cause chain and a provider/IO cause could leak or be remapped.
    public LlmProviderException(LlmFailureKind kind) {
        super(Objects.requireNonNull(kind, "kind must not be null").name());
        this.kind = kind;
    }

    public LlmFailureKind kind() {
        return kind;
    }
}

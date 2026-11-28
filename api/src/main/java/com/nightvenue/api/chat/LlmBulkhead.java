package com.nightvenue.api.chat;

import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public final class LlmBulkhead {

    private final Semaphore global;
    private final EnumMap<LlmProviderType, Semaphore> perProvider;

    public LlmBulkhead(LlmProperties properties) {
        Objects.requireNonNull(properties, "properties must not be null");
        this.global = new Semaphore(properties.getMaxConcurrencyGlobal());
        this.perProvider = new EnumMap<>(LlmProviderType.class);
        for (LlmProviderType type : LlmProviderType.values()) {
            this.perProvider.put(type, new Semaphore(properties.getMaxConcurrencyPerProvider()));
        }
    }

    public Permit acquire(LlmProviderType type) {
        Objects.requireNonNull(type, "type must not be null");
        if (!global.tryAcquire()) {
            throw new LlmProviderException(LlmFailureKind.BULKHEAD_FULL);
        }
        Semaphore provider = perProvider.get(type);
        if (!provider.tryAcquire()) {
            global.release();
            throw new LlmProviderException(LlmFailureKind.BULKHEAD_FULL);
        }
        return new Permit(global, provider);
    }

    int availableGlobal() {
        return global.availablePermits();
    }

    int availableFor(LlmProviderType type) {
        return perProvider.get(Objects.requireNonNull(type, "type must not be null")).availablePermits();
    }

    public static final class Permit implements AutoCloseable {
        private final Semaphore global;
        private final Semaphore provider;
        private final AtomicBoolean released = new AtomicBoolean(false);

        private Permit(Semaphore global, Semaphore provider) {
            this.global = global;
            this.provider = provider;
        }

        @Override
        public void close() {
            if (released.compareAndSet(false, true)) {
                provider.release();
                global.release();
            }
        }
    }
}

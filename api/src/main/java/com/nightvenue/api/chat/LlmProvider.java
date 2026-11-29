package com.nightvenue.api.chat;

/**
 * Provider adapter contract for BYOK LLM generation.
 * Implementations must send the key only to their own provider,
 * never log it, never follow redirects, and never retry.
 */
public interface LlmProvider {

    LlmProviderType type();

    LlmResponse generate(LlmCredentials credentials, LlmRequest request) throws LlmProviderException;
}

# Phase 10.7 — Chat Security, Privacy, and OpenAPI Matrix

**Scope:** Scoped code and test review of `POST /api/v1/chat` and its supporting chat/LLM components. This is **not** a production-wide audit of all database tables or all production log sinks.

| # | Requirement | Implementation (`file:line`) | Test Evidence (`Class#method`) | OpenAPI / Status |
|---|---|---|---|---|
| 1 | API key privacy (`X-AI-Key`, `X-AI-Provider`) | `ChatController.java:25-27,41`; `LlmCredentials.java`; `ChatService.java` (key passed in-memory only) | `ChatLlmGapIntegrationTests` / `ChatServiceTests` (`nv_full7`, `nv_full8` key sentinel checks) | Documented in `api/src/main/resources/static/openapi.yaml` |
| 2 | Message and venue-context privacy | `ChatService.java` (no message/context persisted or logged at INFO/DEBUG) | `ChatServiceTests` / `ChatLlmGapIntegrationTests` (message & venue-context sentinel checks) | N/A |
| 3 | Route-log column privacy (no message, no key, no context) | `ChatRouteLogRepository.java` / V14 migration (`route`, `intent`, `llm_provider`, `context_sha256`, tokens) | `ChatRouteLogRepositoryIntegrationTests` / `ChatLlmGapIntegrationTests` | N/A |
| 4 | Rate limit 429 (+ `Retry-After`) | `ChatRateLimitInterceptor.java` (10 req/min/IP) | `ChatRateLimitIntegrationTests` (`nv_full7`) | `429` in `openapi.yaml` |
| 5 | Redis unavailable 503 sanitized | `ChatRateLimitInterceptor.java:41` (`throw new ChatServiceUnavailable()`), `ChatApiExceptionHandler.java:14` | `ChatRateLimitIntegrationTests` | `503` in `openapi.yaml` |
| 6 | Route-log insert failure 503 fail-closed | `ChatService.java:219` (`throw new ChatServiceUnavailable()`), no answer returned | `ChatServiceTests#routeLogInsertFailureThrowsChatServiceUnavailable` (`ChatServiceTests.java:208-217`) | `503` in `openapi.yaml` |
| 7 | Provider timeout/failure -> HTTP 200 `ADVANCED_AI_REQUIRED` | `LlmFallbackExecutor.java:44-80`, `ChatService.java` | `ChatLlmGapIntegrationTests` (`nv_full8` local HTTP stub) | `200` in `openapi.yaml` |
| 8 | Same-provider fallback (`MAX_ATTEMPTS = 3`, `totalDeadlineMs`) | `LlmFallbackExecutor.java:16,49,57-58,105` | `ChatLlmGapIntegrationTests` (stubbed HTTP); live-provider fallback **NOT TESTED** | N/A |
| 9 | Validator rejection (billed tokens still recorded, ADR-026) | `ChatService.java`, `LlmResponseValidator.java` | `ChatLlmGapIntegrationTests` (`nv_full8`) | `200` (`ADVANCED_AI_REQUIRED`) |
| 10 | Unknown-intent behavior (ADR-025 PENDING 3) | `ChatRoutingPolicy.java` | `ChatRoutingPolicyTests` (`nv_full7`) | ADR-025 PENDING 3 remains OPEN |
| 11 | `ChatServiceUnavailable` thrown WITHOUT cause (ADR-025) | `ChatRateLimitInterceptor.java:41`, `ChatService.java:219`, `ChatServiceUnavailable.java:6` | `ChatServiceTests#routeLogInsertFailureThrowsChatServiceUnavailable` | `503` sanitized |
| 12 | Invalid Bearer 401 documentation & implementation | Spring Security filter chain | `IMPLEMENTATION ONLY — NO TEST EVIDENCE` (for 401 OpenAPI doc parity) | **401 missing in `openapi.yaml`** |
| 13 | OpenAPI request/response schema & status-code consistency | `ChatController.java:24-42`, `api/src/main/resources/static/openapi.yaml` | `IMPLEMENTATION ONLY — NO TEST EVIDENCE` (hand-written static YAML, no springdoc) | `200/400/422/429/503` documented; `401` missing |
| 14 | PRD `FR-CHAT-12` and `OD-9` (no server-held LLM key) | `docs/PRD.md:305` (`FR-CHAT-12`), `LlmCredentials.java` (`OD-9`) | `OD-9`: `ChatServiceTests`; `FR-CHAT-12` UI button: **OPEN (no frontend)** | `FR-CHAT-12` deferred to frontend |

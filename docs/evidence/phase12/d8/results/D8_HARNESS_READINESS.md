# D8 HTTP Harness Readiness

- Baseline app: http://127.0.0.1:18081/actuator/health/readiness — UP; readiness group includes readinessState, db, redis.
- Baseline PostgreSQL: nv-d8-pg-base, 127.0.0.1:55432 — pg_isready accepted.
- Baseline Redis: nv-d8-redis-base, 127.0.0.1:56379 — PONG.
- Baseline classifier stub: http://127.0.0.1:19081 — UP; matching-token auth probe accepted.
- PR1 app: http://127.0.0.1:18082/actuator/health/readiness — UP; readiness group includes readinessState, db, redis.
- PR1 PostgreSQL: nv-d8-pg-pr1, 127.0.0.1:55433 — pg_isready accepted.
- PR1 Redis: nv-d8-redis-pr1, 127.0.0.1:56380 — PONG.
- PR1 classifier stub: http://127.0.0.1:19082 — UP; matching-token auth probe accepted.
- Classifier contract: POST /ml/chat/classify; request {message}; response fields intent, confidence, requiresLlm, modelVersion; authentication header X-Internal-Token.
- Tokens: distinct temporary random values, process-scoped; values not stored or printed. App and matching stub receive the same value in each environment.
- LLM credentials: no Gemini, Groq, or OpenAI key environment variables present at launch; no X-AI headers sent.
- D8 evaluation requests sent: 0. Fixture was not reinserted.
- One non-dataset auth canary per app returned HTTP 200; route logs showed LOCAL / GENERAL_VENUE_INFORMATION / classifier available=true, confirming app-to-matching-stub authentication.
- Stub harness SHA-256: 5AEE19783DC0201E1B42844656BA13204EC8649AB9433F36A094A97079EA8808



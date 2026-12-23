# Phase 12 PR2-B1 Backend Runtime Verification Report

- Date (UTC): 2026-12-22
- Repository: `nightvenue-backend`
- Branch / HEAD: `main` / `5d4f7624a235c7eaf22248320b2858b6f828e6de` (expected `5d4f762`)
- Working tree: clean (`## main...origin/main`)
- Scope: read-only runtime verification of `POST http://localhost:8080/api/v1/chat` (venueId 2) using the actual Model K classifier. No source, docs, schema, model, theta, or config changes.

## 1. Pre-flight

| Check | Result |
|---|---|
| `git branch --show-current` | `main` |
| `git rev-parse --short HEAD` | `5d4f762` |
| `git status --short --branch` | `## main...origin/main` (clean) |
| `docker compose ps` | api, ml-service, postgres, redis all `Up ... (healthy)` |
| API readiness `GET http://localhost:8080/actuator/health/readiness` | HTTP 200 |
| ML service internal health `GET http://localhost:8000/health` (via `docker compose exec ml-service`) | HTTP 200 `{"status":"ok","service":"ml-service"}` |
| ML Python runtime | Python 3.12.9 |

Note: ml-service port 8000 is not published to the host (internal only), so health was checked inside the container.

## 2. Runtime test matrix (R1–R12)

Request pacing: 65 s initial wait, 8 s interval between requests. Case timestamps UTC.

| ID | Request summary | HTTP | Route | Intent | Confidence | quickReplies | Observation |
|---|---|---|---|---|---|---|---|
| R1 | venue 2, "Jam buka venue ini sampai jam berapa?" | 200 | LOCAL | OPENING_HOURS | 0.9755 | 0 | Opening-hours schedule returned (Mon–Sun, 18:00–02:00/03:00). PASS |
| R2 | venue 2, "Minimum spend VIP berapa?" | 200 | LOCAL | MINIMUM_SPEND | 0.9936 | 0 | "Untuk area VIP, minimum spend-nya Rp 5.000.000." PASS |
| R3 | venue 2, "Minimum spend VIP dan Main Floor berapa?" | 200 | LOCAL | MINIMUM_SPEND | 0.8687 | 2 | Two clarification quickReplies: Main Floor, VIP. PASS |
| R4 | venue 2, "Area apa saja yang ada di venue ini?" | 200 | LOCAL | VENUE_AREA | 0.7072 | 0 | "Area yang tersedia di Lantern Quarter: Main Floor, VIP, Bar Side." PASS |
| R5 | venue 2, "Berapa pajak yang dikenakan di venue ini?" | 200 | LOCAL | VENUE_AREA | 0.2799 | 0 | Classified as VENUE_AREA and answered with area list. Reproduces FINDING-01 (OPEN classifier-quality finding). |
| R6 | venue 2, "asdf qwerty zxcv" | 200 | REFUSED | OUT_OF_SCOPE | 0.5251 | 0 | Refusal message; no LLM provider/tokens. PASS (recorded as expected safe refusal) |
| R7 | venue 999999, "jam buka?" | 404 | n/a | n/a | n/a | n/a | `Venue not found`; no route log row. PASS |
| R8 | venue 2, 501-character message | 422 | n/a | n/a | n/a | n/a | `message must not exceed 500 code points`; no route log row. PASS |
| R9 | venue 2, "Minimum spend VVIP berapa?" | 200 | LOCAL | MINIMUM_SPEND | 0.9901 | 3 | Unknown-area clarification: "Area yang Anda maksud belum dapat dipastikan. Area aktif: Main Floor, VIP, Bar Side. Silakan pilih salah satu area tersebut." Does not silently return VIP price. PASS |
| R10 | venue 2, "Minimum spend VIPnya berapa?" | 200 | LOCAL | MINIMUM_SPEND | 0.9937 | 0 | "Untuk area VIP, minimum spend-nya Rp 5.000.000." PASS |
| R11 | venue 2, "Minimum spend Bar berapa?" | 200 | LOCAL | MINIMUM_SPEND | 0.9955 | 1 | "Apakah yang Anda maksud area Bar Side?" + Bar Side quickReply. PASS |
| R12 | venue 2, "Minimum spend Skybox berapa?" | 200 | LOCAL | MINIMUM_SPEND | 0.9947 | 3 | Safe unknown-area clarification listing Main Floor, VIP, Bar Side. PASS |

All 10 successful chat responses reported `modelVersion`: `chat-modelk-lr-d98a37b805f0f770`.

## 3. QuickReplies assertions

- R3: exactly 2 quickReplies:
  - `{"label":"Main Floor","message":"Berapa minimum spend area Main Floor?"}`
  - `{"label":"VIP","message":"Berapa minimum spend area VIP?"}`
- R9: exactly 3 quickReplies (Main Floor, VIP, Bar Side) with the same continuation messages; safe unknown-area clarification for VVIP; no VIP price returned.
- R11: exactly 1 quickReply: Bar Side (`"Berapa minimum spend area Bar Side?"`); answer asks "Apakah yang Anda maksud area Bar Side?".
- R12: exactly 3 quickReplies (Main Floor, VIP, Bar Side); safe unknown-area clarification for Skybox.
- R1, R2, R4, R5, R6, R10: `quickReplies: []`.

## 4. Database verification

Queried via `docker compose exec -T postgres sh -c 'psql -U "$POSTGRES_USER" -d nightvenue ...'`.

- Baseline before tests: 12 rows, max id 12 (routes: LOCAL 9, FALLBACK 2, REFUSED 1).
- After tests: 22 rows total; 10 new rows id 13–22, created 14:32:09Z–14:34:01Z.
- All 10 new positive chat rows: `ml_available = true`; `classifier_ms` populated (19–534 ms); `llm_provider`, `input_tokens`, `output_tokens` all NULL.
- R7 (venue 999999) and R8 (501-char message): no new `chat_route_logs` rows (no normal successful chat responses created).
- R6 (`OUT_OF_SCOPE`): row id 18, route `REFUSED`, intent `OUT_OF_SCOPE`, confidence 0.5251, `ml_available = true`, and `llm_provider IS NULL`, `input_tokens IS NULL`, `output_tokens IS NULL`.
- Previous classifier-down controls (kept separate, not counted as new tests): id 2 and id 3, route `FALLBACK`, intent NULL, confidence NULL, `ml_available = false`, created 2026-12-22 13:45:41Z and 13:45:51Z.
- `chat_route_logs` schema (16 columns) has no message-text column. The only column matching a `%message%/%text%/%content%` search is `context_sha256` (matches `text` inside "context"), which is a SHA-256 hash column, not message text; it is NULL for all 10 new rows.

## 5. Privacy verification

- Command used:
  - `printf ... > test_phrases.txt` with all 12 actual test-message phrases (R8 represented by a 20-char `a` prefix).
  - `docker compose logs --no-color api > api-container.log 2>&1` (complete available API container logs; no time-window restriction).
  - `grep -F -c -f test_phrases.txt api-container.log` and `grep -F -n ... > privacy_matches.txt`.
- API log lines searched: 45.
- Number of matches: 0.
- `privacy_matches.txt`: empty.
- Caveat: this negative log search covers only the available API container logs for the listed phrases; it does not prove absence of message text in every other form of storage, telemetry, or log location.

## 6. Model K identity evidence

- `modelVersion` in all 10 successful responses: `chat-modelk-lr-d98a37b805f0f770`.
- DB new rows all `ml_available = true` with non-null `classifier_ms`, evidencing real classifier involvement.
- ML service internal logs show `POST /ml/chat/classify HTTP/1.1 200 OK`.
- ML service health endpoint returned 200; container Python 3.12.9.

## 7. Known findings

- **FINDING-01 (OPEN — classifier quality):** R5 tax question `"Berapa pajak yang dikenakan di venue ini?"` was classified as `VENUE_AREA` (confidence 0.2799) and answered with the area list. Reproduces the known classifier-quality finding. No Model K or theta changes made.
- **FINDING-02 (UNVERIFIED):** BR-24 behavior with an actual BYOK key was not verified at runtime. No credentials used or invented.
- **FINDING-03 (UNVERIFIED):** Frontend `quickReplies` consumption/rendering was not verified.

## 8. Evidence folder

`C:\Users\rangg\AppData\Local\Temp\nightvenue-pr2b1-runtime-pyh5ql0y`

Contents:
- `results.jsonl` — full per-request records (case ID, timestamp, payload, HTTP status, complete raw body, parsed fields).
- `report.md` — this report.
- `api-container.log` — complete available API container logs captured for privacy search.
- `test_phrases.txt`, `privacy_matches.txt` — search inputs and match output (empty).
- `db_rows.txt` — full `chat_route_logs` rows after tests.

## 9. Final disposition

- **PR2-B1 backend runtime verification (PR2-B1-specific acceptance): PASS.** All PR2-B1 quickReplies/routing behaviors (R2, R3, R9, R10, R11, R12) and endpoint/refusal/validation behaviors (R1, R4, R6, R7, R8) match expected runtime behavior using actual Model K; DB and log checks pass.
- **FINDING-01 (classifier quality for tax question): OPEN.** Tracked separately as a pre-existing/known classifier-quality issue; not a PR2-B1 quickReplies implementation failure.
- **FINDING-02 (BR-24 BYOK runtime): UNVERIFIED.**
- **FINDING-03 (frontend quickReplies rendering): UNVERIFIED.**
- Phase 12 is NOT declared complete by this verification. PR2-B2 remains DEFERRED under the PM decision dated 2026-12-22.

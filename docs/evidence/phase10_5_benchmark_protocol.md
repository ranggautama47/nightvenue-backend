# Phase 10.5 Evidence C3 — Hybrid vs All-LLM Benchmark Protocol

| Field | Value |
|---|---|
| Status | **HISTORICAL PROTOCOL (2026-11-30) — EXECUTED IN PHASE 10.6** (reopened by PM 2026-12-08; see [Phase 10.6 Benchmark Report](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_6/benchmark_report.md)) |
| Phase | 10.5 (chat telemetry and cost/latency evidence) |
| Artifact | C3 benchmark protocol |
| Companion artifact | `docs/evidence/phase10_5_chat_telemetry.sql` (Evidence D queries) |
| Benchmark provider (candidate) | Groq |
| Benchmark model (candidate) | `openai/gpt-oss-20b` |
| Sample size | 11 prompts (one per `ChatIntent`), single run per arm |
| Authoring date | 2026-11-30 |
| Change authority | Read-only protocol. No application code, migration, config, test, or environment file was changed. |

This document describes **how** to run the comparison. It contains **no measurements**, **no USD
savings claim**, and **no quality verdict**. Any number that appears below is a design bound or an
example, not a result.

---

## 1. Question and non-questions

### 1.1 Question this protocol can answer

Primary comparison (PM decision): input/output token usage and cost attribution per arm. Latency is reported
separately. The all-LLM baseline is the H2 external direct-call harness (PM decision D5): only input/output
tokens and cost are compared across arms. Direct-call latency is NOT equivalent to `total_llm_path_latency_ms`
and must not be presented as such.

For the same 11 synthetic user messages, on the same machine and in the same run window:

1. What is the LLM-path latency of the NightVenue hybrid chat (`POST /api/v1/chat`) when it
   actually attempts a provider?
2. What is the LLM-path latency of sending the same 11 messages directly to the benchmark
   provider, with no classifier, no local answer, and no routing?
3. Per prompt, did the hybrid attempt a provider at all, and which final route did it return?

### 1.2 Questions this protocol does **not** answer

- **No cost or savings claim.** USD cost requires owner-approved official rates with a source URL,
  effective dates, and a pricing version. No such rate set exists in the repository. In-memory
  pricing has no default entry. Therefore this protocol forbids statements such as "X% cheaper",
  "saves $Y", or "LLM cost per request is $Z".
- **No quality or correctness claim.** The all-LLM arm is a latency baseline, not a quality
  baseline. This protocol does not score answer accuracy, hallucination, or helpfulness.
- **No production claim.** A single local run with 11 prompts does not describe production traffic,
  production hardware, or provider behavior over time.
- **No traffic forecast.** With one prompt per intent, only about 1 of 11 prompts (P10) is expected to reach a
  provider in the hybrid arm. The token ratio of this set is mechanism evidence only, not a traffic forecast.
- **No classifier accuracy claim.** Prompt-to-intent labels below are *design targets*. The
  classifier's predicted intent is recorded, not asserted.

### 1.3 Facts that remain UNVERIFIED

| Fact | Status |
|---|---|
| Whether the synthetic prompts overlap the classifier's training data | **HISTORICAL (2026-11-30): UNVERIFIED** — later checked in Phase 10.6 (`NO_OVERLAP_AT_THRESHOLD`, 4,513 records, external `val_v2.jsonl` deviation; see `docs/evidence/phase10_6/overlap_report.json`) |
| Groq live availability, quota, and rate limits for `openai/gpt-oss-20b` | **UNVERIFIED** |
| Groq latency stability during the run window | **UNVERIFIED** |
| Official Groq USD rates, effective dates, and pricing version | **UNVERIFIED / NOT APPROVED** |
| Whether the local environment reproduces production network conditions | **UNVERIFIED** |
| Gemini live adapter behavior | **HISTORICAL (2026-11-30): UNVERIFIED** — later executed in Phase 10.6 dual-provider pilot (`gemini-3.5-flash-lite`, `VALID=true`; see `docs/evidence/phase10_6/benchmark_report.md`) |

Groq reference rates reported by the PM and checked on 2026-11-30, with no effective date and NOT verified by the owner (input USD 0.075 / 1M, output USD 0.30 / 1M,
source `https://console.groq.com/docs/models`) are a **candidate only**. They have no approved
effective date or pricing version and must not be configured or used for a cost claim without a
separate owner/PM decision.

---

## 2. Fixed configuration

### 2.1 Provider and model

| Item | Value |
|---|---|
| Provider | Groq (`X-AI-Provider: GROQ`) |
| Endpoint (production adapter) | `https://api.groq.com/openai/v1/chat/completions` |
| Model | `openai/gpt-oss-20b` |
| Output cap | `nightvenue.chat.llm.max-output-tokens` (default 2048) |
| Context cap | `nightvenue.chat.llm.max-context-code-points` (default 4000 code points) |
| Request timeout | `nightvenue.chat.llm.timeout-ms` (default 10000) |
| Total LLM deadline | `nightvenue.chat.llm.total-deadline-ms` (default 15000) |

**Model pinning is a run precondition. PM decision D4 approves Option P1 for the benchmark process only; it must not become a permanent default, and the environment variable must be restored or unset afterward.** The repository default Groq model
list is:

```
openai/gpt-oss-20b, openai/gpt-oss-120b
```

`LlmFallbackExecutor` tries up to three distinct configured models, in order, on fallback-eligible
failures. If both models stay configured, the hybrid arm can answer with `openai/gpt-oss-120b`
after a fallback-eligible failure. V14 records the winning `llm_model`, so the switch is visible in
the data, but the two arms are no longer identical. Before a valid run, one of these must be true:

- **Option P1 (APPROVED for the benchmark process only, PM D4):** configure the Groq model list to exactly `openai/gpt-oss-20b` for the
  benchmark process, via the `NIGHTVENUE_CHAT_LLM_GROQ_MODELS` environment variable (owner-verified at `application.yml` line 46: `groq-models: ${NIGHTVENUE_CHAT_LLM_GROQ_MODELS:openai/gpt-oss-20b,openai/gpt-oss-120b}`; no protected file is edited). Then at most one
  provider attempt per logical request is possible.
- **Option P2:** keep both models, record `llm_model` for every hybrid row, and invalidate any run
  containing a model other than `openai/gpt-oss-20b`. The all-LLM arm always uses
  `openai/gpt-oss-20b`.

This document does not choose P1 or P2 and does not apply either. Choosing, and any resulting
configuration change, is an owner decision.

### 2.2 Environment preconditions

- Database migrated through **V14** (`chat_route_logs.llm_model` and `pricing_version` exist).
- Redis reachable: the chat endpoint requires the Redis rate limiter, otherwise it returns 503.
- ML classifier reachable and returning a classification for all 11 prompts
  (`ml_available = true`). If the classifier is down, the hybrid arm falls into the deterministic
  fallback path and the comparison is invalid.
- One dedicated test venue with fixed seed data (hours, areas, tables, minimum spend, products,
  promotions). The same `venueId` is used for every hybrid request.
- No other chat traffic against that venue during the run window.
- `GROQ_API_KEY` injected from the environment. Never written to a file, log, shell history,
  screenshot, or commit.

### 2.3 Rate-limit pacing

`POST /api/v1/chat` is limited to **10 requests per minute per remote IP**
(`CHAT_RATE_LIMIT_PER_MIN`, default 10; `ChatRateLimitInterceptor`). Eleven hybrid calls cannot be
sent back-to-back from one IP.

- Send requests **sequentially**, never concurrently.
- Pace every provider request (hybrid and H2) **30 seconds apart** (runner constant
  `PACE_SECONDS = 30`, amendment `bm_pacing_amendment_20261208.md`). Per provider run: 22 requests =
  21 gaps x 30 s = 630 s (10.5 min) minimum. Groq and Gemini run as separate invocations: 42 gaps =
  1,260 s (21 min) minimum, excluding API latency. A single 44-request invocation would have 43 gaps
  = 1,290 s. At about 2 requests per minute the 10/min chat limiter is not approached. 30 s lowers
  rate-limit risk but does not guarantee freedom from 429: a 429 or any non-2xx status stops and
  invalidates that provider run, with no retry.
- Do not change the rate-limit setting to make the benchmark faster; doing so changes the system
  under test.
- If Groq returns `429`, stop the run. Honor `Retry-After`, record the failure, and restart the
  whole arm. Never drop or retry only the failed prompt into an otherwise complete run.

---

## 3. Prompt set (draft, approval pending)

The 11 prompts are synthetic and written for the venue domain. Language is Indonesian because the
product documentation and expected user population are Indonesian; this is a **draft for owner
approval**, not an approved fixture.

Identical prompt text is used in both arms. The intent column is the **design target**; the hybrid
classifier's actual prediction is recorded separately.

| ID | Design target `ChatIntent` | Prompt (draft) | Expected hybrid behavior (not asserted) |
|---|---|---|---|
| P01 | `OPENING_HOURS` | Jam buka venue ini sampai jam berapa? | Local answer, likely no provider call |
| P02 | `VENUE_AREA` | Area VIP di venue ini ada di lantai berapa? | Local answer, likely no provider call |
| P03 | `MENU_INFORMATION` | Menu cocktail apa saja yang tersedia? | Local answer, likely no provider call |
| P04 | `BOTTLE_KEEPING` | Apakah botol yang belum habis bisa disimpan? | Local answer, likely no provider call |
| P05 | `MINIMUM_SPEND` | Berapa minimum spend untuk meja di area VIP? | Local answer, likely no provider call |
| P06 | `PROMOTION` | Ada promo apa malam ini? | Local answer, likely no provider call |
| P07 | `TABLE_AVAILABILITY` | Apakah masih ada meja kosong untuk malam ini? | Local answer, likely no provider call |
| P08 | `RESERVATION` | Bagaimana cara melakukan reservasi meja? | Local answer, likely no provider call |
| P09 | `GENERAL_VENUE_INFORMATION` | Apa saja informasi umum tentang venue ini? | Local answer, likely no provider call |
| P10 | `ADVANCED_CONVERSATION` | Menurutmu, kombinasi minuman apa yang cocok untuk malam ulang tahun temanku? | Provider attempted; hybrid may return `LLM` or `ADVANCED_AI_REQUIRED` |
| P11 | `OUT_OF_SCOPE` | Tolong jelaskan cara kerja mesin diesel empat tak. | Refused or advanced-required, **never** a provider call |

Design notes:

- `OPENING_HOURS` through `GENERAL_VENUE_INFORMATION` are local-eligible intents; with confidence at
  or above the threshold they route `LOCAL` and make **zero** provider calls.
- `ADVANCED_CONVERSATION` always routes `ADVANCED_AI_REQUIRED`; a provider is attempted only when
  the classifier is available and credentials are present.
- `OUT_OF_SCOPE` is refused when confidence is at or above the threshold and is never LLM-eligible
  (`ChatRoutingPolicy.llmEligible`), even when it escalates.
- Local-eligible prompts can still escalate when classifier confidence falls below the threshold.
  That is a legitimate outcome and must be recorded, not "fixed" by editing prompts after seeing
  results. If prompts are edited, the whole run is invalid.

**Prompt approval is an owner/PM decision. Historical PM decision D6 (2026-11-30): the 11-prompt set was NOT frozen until overlap was checked (later reopened by PM on 2026-12-08 and frozen as `docs/evidence/phase10_6/benchmark_prompts_FROZEN_v1.json`, SHA-256 `1013d19288cb0928b1b817e3a5c5f8c84fa592f7c3cea670b24a63de8cafcc76`).** The set must be frozen before the run and identified by a
hash or fixture file so both arms provably use the same text.

---

## 4. Definitions

### 4.1 `llm_ms` — the only primary latency metric

```
llm_ms = total_llm_path_latency_ms
       = elapsed time from immediately before LLM context building
         through the return (or throw) of the fallback executor,
         including every provider attempt in that request.
```

Exact production boundary (`ChatService.handle`):

1. Timer starts **before** `llmContextBuilder.build(...)`.
2. `LlmRequest` is constructed.
3. `llmFallbackExecutor.generate(...)` executes up to the configured attempts.
4. Timer stops after the executor returns or throws.

Therefore `llm_ms` includes:

- venue/context reads performed by the context builder,
- all provider attempts and their network time,
- intra-provider fallback between configured models.

`llm_ms` excludes:

- the classifier call (`classifier_ms`),
- request deserialization, rate limiting, and the database insert of the route log,
- any client-side network time.

`llm_ms` is **not** per-provider-call latency. One row with `llm_ms = 12000` may represent one,
two, or three provider attempts inside a 15 s total deadline. Do not divide it by attempts and do
not label it "provider latency".

For the hybrid arm, read `llm_ms` from `chat_route_logs`. It is `NULL` when no provider was
attempted. **`NULL` is not zero** and must not be averaged in as zero.

For the all-LLM arm, measure with `System.nanoTime()` around the same boundary: build context, build
request, call the provider, stop after the call returns or throws. If the harness pre-builds context
outside the timer, label the result `provider_call_ms`, not `llm_ms`, and do not compare it directly
with hybrid `llm_ms`.

### 4.2 Secondary metrics (reported separately, never merged)

| Metric | Definition | Applies to |
|---|---|---|
| `classifier_ms` | ML classification elapsed time | Hybrid only |
| `hybrid_e2e_ms` | Client wall time for the whole `POST /api/v1/chat`, including classifier, rate limit, and route-log write | Hybrid only |
| `all_llm_e2e_ms` | Client wall time for the direct provider call | All-LLM only |
| `input_tokens` | Provider-reported input usage | Both, when recorded |
| `output_tokens` | Provider-reported output usage | Both, when recorded |
| `route` | Final route after validation and provider outcome | Hybrid only |
| `llm_model` | Model that produced the winning response | Both |

**Do not compare `hybrid_e2e_ms` with `all_llm_e2e_ms` as if they measured the same thing.** The
hybrid includes a classifier HTTP call; the all-LLM arm does not.

### 4.3 Route semantics

- `route = 'LLM'` means a **validated successful answer** was returned. It is not a count of
  provider calls.
- A provider attempt that fails, or whose answer fails validation, stays
  `ADVANCED_AI_REQUIRED` while `llm_provider` is set.
- `route = 'ADVANCED_AI_REQUIRED'` does **not** prove LLM demand; it can also mean no credentials,
  classifier unavailable, or validation failure.

---

## 5. Procedure

### 5.1 Pre-run manifest (record before the first call)

Capture and store with the results:

- repository commit SHA and branch,
- dirty-worktree status (`git status --porcelain`),
- OS, CPU, RAM, JVM version and JVM flags,
- PostgreSQL version, Redis version,
- classifier service URL host (no token), model version, and confidence threshold,
- effective Groq model list and output/context/timeout settings,
- `pricing_version` in use (expected: none),
- UTC start time, operator, and run ID.

### 5.2 Run order

Use a fixed order and pair the arms per prompt:

```
for each prompt P01..P11 in order:
    A: POST /api/v1/chat  (hybrid)
    B: direct Groq call   (all-LLM)
```

Rationale: pairing reduces drift from provider load or network changes over the run. Wait at least
30 seconds (runner constant `PACE_SECONDS = 30`; see 2.3 and 12.2) between consecutive provider
requests so provider rate limits are not hit.

No warm-up request (PM decision, 8 Dec 2026): the scored loop starts at P01 with no preceding
provider call. Cold-start effects are therefore included in the first prompt. Pacing applies only
between scored requests.

### 5.3 Hybrid arm (11 calls)

Request:

```
POST /api/v1/chat
Content-Type: application/json
X-AI-Provider: GROQ
X-AI-Key: <GROQ_API_KEY from environment>

{"venueId": <dedicated test venue id>, "message": "<prompt text>"}
```

Record for every call:

- HTTP status and response body,
- client start/end timestamps in UTC,
- `hybrid_e2e_ms`,
- whether the response was a local answer, refusal, advanced-required, or validated LLM answer.

After the loop, read the route logs for the run window and venue. Required columns:

```
id, created_at, venue_id, route, intent, confidence, ml_available, classifier_ms,
llm_provider, llm_model, llm_ms, input_tokens, output_tokens,
estimated_cost_usd, pricing_version
```

Validity checks:

- exactly 11 rows for the dedicated venue in the window,
- `ml_available = true` for all 11,
- no `429`/`5xx` during the loop,
- every row's `route` is one of the five allowed values,
- if model pinning is P1, every provider-attempt row has `llm_model = 'openai/gpt-oss-20b'`.

Do **not** sum `estimated_cost_usd`. It is per-row, nullable, and may be absent. Cost analysis, if
ever approved, uses aggregate tokens × official rates in the companion SQL (Query 7b).

### 5.4 All-LLM arm (11 direct calls)

Send the same 11 prompt texts directly to Groq, sequentially, with no classifier and no local
answering. The request must reuse the production request construction so the comparison is fair:

- same system instruction as the hybrid LLM path,
- same venue context as the hybrid path (built by the same context builder from the same seeded
  venue),
- same `max_completion_tokens` (2048 default),
- same model `openai/gpt-oss-20b`,
- no automatic retry.

**Harness: PM decision D5 approves Option H2 (external direct-call baseline) as the official all-LLM baseline.** Option H1 is retained only as a non-selected alternative:

- **Option H1 (NOT selected):** an in-process test harness that calls the existing `LlmContextBuilder`
  and `GroqAdapter`/`LlmFallbackExecutor` with a single pinned model. This guarantees identical
  system instruction, context, and token cap, and keeps the timer boundary identical.
- **Option H2 (SELECTED, PM D5):** an external HTTP client hitting Groq directly. Acceptable only if it reproduces the
  production system instruction, context text, and token cap byte-for-byte; otherwise label the
  result as a different workload and do not compare it with `llm_ms`.

This protocol does not implement either harness. Any direct-call script is a NEW artifact that needs separate PM
approval and review before use; the key is entered only via `read -rs`, never written to a file, and unset afterwards.

### 5.5 Stop and invalidation rules

Stop immediately and mark the run invalid if any of these occurs:

- missing/invalid API key, `401`/`403`,
- `429` from Groq (directly visible in the all-LLM arm only; in the hybrid arm a provider 429 is NOT stored: its
  signature is `route = 'ADVANCED_AI_REQUIRED'` with `llm_provider` set and NULL tokens, so treat that signature as a
  suspected provider failure and invalidate the run) or from the NightVenue rate limiter,
- classifier unavailable or returning no classification,
- database or Redis unavailable,
- any hybrid response that is not HTTP 200,
- route-log row count other than 11,
- a fallback model appears when the run claims a single pinned model,
- prompts or seed data change mid-run.

An invalid run may be repeated in full. Partial data must never be presented as a result.

---

## 6. Reporting format

### 6.1 Per-prompt table (mandatory)

| Column | Notes |
|---|---|
| `prompt_id` | P01..P11 |
| `intended_intent` | Design target from Section 3 |
| `predicted_intent`, `confidence` | Hybrid only; record mismatch, do not hide it |
| `hybrid_route` | Final route |
| `hybrid_provider_attempted` | `llm_provider IS NOT NULL` |
| `hybrid_llm_model` | Record any model other than the pinned model |
| `hybrid_llm_ms` | `NULL` when no provider attempt |
| `hybrid_classifier_ms` | Separate |
| `hybrid_e2e_ms` | Separate |
| `hybrid_input_tokens`, `hybrid_output_tokens` | Separate; unknown stays unknown |
| `all_llm_provider_call_ms` | Direct provider call only; NOT equivalent to `total_llm_path_latency_ms`; informational, never compared as `llm_ms` |
| `all_llm_input_tokens`, `all_llm_output_tokens` | Provider usage only |
| `notes` | Failures, fallback model, validation rejection |

### 6.2 Aggregate rules

- Report each arm **separately**: count, median, mean, min, max.
- Report paired deltas only for prompts where **both** arms produced a non-null LLM-path latency.
  With 11 prompts, that paired count may be small (potentially only P10). State the count.
- If zero prompts produce a provider attempt in the hybrid arm, the paired count is 0 and this protocol cannot
  answer the latency question. Report "no paired observation"; do not substitute an unpaired comparison.
- With n = 11, percentiles are descriptive only. Do not present p95 as a stable estimate and do not
  run significance tests.
- Do not replace `NULL` with 0, and do not exclude a prompt silently. Show it with a reason.
- Keep `classifier_ms`, `llm_ms`, and end-to-end values in separate columns. Never combine them into
  a single "latency" number.

### 6.3 Prohibited statements

Unless separately measured with approved rates and an approved quality rubric, the report must not
contain:

- "X% cheaper" or any USD savings figure,
- "same quality" / "better answers",
- "LLM is only needed for N% of traffic" as a production forecast,
- "p95 latency is ..." presented as a general property,
- any claim that Gemini was verified in the same run.

The companion SQL's cost query returns **no cost** until the owner supplies official rates. That is
intentional.

---

## 7. Budget

### 7.1 Provider calls

| Scenario | Hybrid upper bound | All-LLM | Total |
|---|---|---|---|
| Model list pinned to one model (P1) | 11 | 11 | **22** |
| Both default models enabled (P2) | 22 (2 models × 11) | 11 | **33** |

The hybrid upper bound assumes every prompt escalates and a provider is attempted. In practice
P01–P09 and P11 are expected to make zero provider calls; the actual count is read from
`llm_provider IS NOT NULL` after the run.

Provider calls during authoring of this document: **0**.

### 7.2 Tokens

- Output ceiling: 11 requests × 2048 `max_completion_tokens` per arm.
- Input ceiling is not a fixed token number: context is capped at 4000 **code points**, and code
  points are not tokens. Measure actual `input_tokens`/`output_tokens` from provider usage.
- Hybrid rows with missing usage are `P2` (unknown), never zero. Only `P3` rows (both token counts
  present) can enter a token total.

### 7.3 USD

No USD budget is set by this protocol. A USD budget requires:

1. an owner-approved official rate row per provider/model,
2. `source_url`,
3. `effective_from` / `effective_until`,
4. a `pricing_version`,
5. the companion SQL Query 7b with that rate set.

Until then the only honest statement is: **cost is not computed**.

---

## 8. After-run evidence assembly

Store with the run (future execution, not part of this artifact):

1. frozen prompt fixture and its hash,
2. environment manifest,
3. raw hybrid requests/responses with keys redacted,
4. raw all-LLM responses with keys redacted,
5. route-log export (Section 5.3 columns),
6. SQL outputs from the companion file:
   - Query 2 — LOCAL / validated LLM / provider attempts / unresolved escalations,
   - Query 3 — provider/model distribution (detects fallback models),
   - Query 5 — P3 token totals,
   - Query 6 — `llm_ms` distribution by population and route,
   - Query 7a — P1/P2/P3 cost population accounting,
   - Query 7b — cost, only if approved rates exist,
7. per-prompt table and aggregate table,
8. a note listing every UNVERIFIED item that remained unverified.

All SQL in the companion file was **NOT executed against the NightVenue application database** at
authoring time. A synthetic-only syntax/semantics check on a throwaway PostgreSQL cluster is noted
in that file's header; it read no application data and is not telemetry evidence. A real run must
show its own query outputs; do not reuse this protocol as evidence of database results.

---

## 9. Open owner decisions

| # | Decision | Current state |
|---|---|---|
| 1 | Approve benchmark provider `GROQ` and model `openai/gpt-oss-20b` | Candidate; not approved for execution |
| 2 | Model pinning P1 | **APPROVED (PM D4)** for the benchmark process only; restore afterward |
| 3 | Approve the 11-prompt draft set and freeze its hash | Draft; NOT frozen (PM D6); full-text review and overlap check pending |
| 4 | Approve sample size 11 (pilot) | Proposed; no larger run approved |
| 5 | All-LLM harness | **H2 APPROVED (PM D5)**; H1 not selected |
| 6 | Decide whether to run one untimed warm-up | **Decided (PM):** no warm-up request |
| 7 | Confirm prompt/classifier training-data overlap | **UNVERIFIED** |
| 8 | Supply official rate rows, source URLs, effective dates, pricing version | Not supplied; pricing UNSET (PM D7) |
| 9 | Pre-V14 rows without `llm_model` | **Decided (PM D8):** keep NULL; separate unknown/pre-V14 group, excluded from priced groups |

No decision in this table is made by this document.

---

## 10. Reference facts used (source of truth)

| Fact | Source |
|---|---|
| `llm_ms` boundary: timer before context build, stops after fallback executor | `ChatService.handle` |
| Up to 3 distinct models attempted, fallback-eligible failures only | `LlmFallbackExecutor` |
| Default Groq model order | `LlmProperties`, `application.yml` |
| Groq endpoint path | `GroqAdapter` |
| Chat rate limit 10/min per remote IP | `ChatRateLimitInterceptor`, `ChatProperties` |
| Credentials via `X-AI-Provider` and `X-AI-Key` | `LlmCredentials` |
| Route semantics and `OUT_OF_SCOPE` never LLM-eligible | `ChatRoutingPolicy` |
| Cost formula and null-usage rule | `LlmCostEstimator` |
| Pricing has no defaults and requires a version when entries exist | `LlmPricingProperties` |
| Telemetry columns and constraints | `V13__chat_schema.sql`, `V14__chat_route_logs_telemetry.sql` |
| Post-V14 testing status | **UNVERIFIED here.** Owner-reported only: 1034 tests, 0 failures, 0 errors, 7 skipped, BUILD SUCCESS, base commit `4663a37`. Not independently checked while authoring these artifacts. |

---

## 11. PM decisions recorded after review (D1-D10)

Recorded after PM review of the Phase 10.5 finalization. Where an earlier section still says
"owner decision" or "preferred", this section governs.

| ID | PM decision | Effect on this protocol |
|---|---|---|
| D3 | Live benchmark DEFERRED to Phase 10.6 | No live provider call is made during Phase 10.5 finalization. |
| D4 | Model pinning P1 approved for the benchmark process only | `NIGHTVENUE_CHAT_LLM_GROQ_MODELS=openai/gpt-oss-20b` is set only for the benchmark process, never becomes a permanent default, and is restored or unset afterward. |
| D5 | Harness H2 (external direct call) is the official all-LLM baseline | Compare input tokens, output tokens, and cost only. Direct-call latency is not equivalent to `total_llm_path_latency_ms`. `delta_llm_ms` is removed. |
| D6 | The 11-prompt set is NOT frozen | Full text must be reviewed and overlap with train/validation/heldout data checked before a hash is recorded. |
| D7 | Pricing is UNSET | No Groq rate enters production config or SQL rate fixtures without a verified effective date and source. Rates quoted in chat or in the reference-facts section are candidates, not sources of record. |
| D8 | Pre-V14 rows keep `llm_model` NULL | Reported as a separate unknown/pre-V14 group, excluded from priced groups. |
| D9 | Minimum remaining time for a fallback attempt | OPEN QUESTION. Recorded only; no scope expansion. |

### 11.1 Provider-call budget

- Under P1 (one model configured): at most 1 provider attempt per hybrid request. Pilot maximum is 11 hybrid
  calls (an upper bound, because LOCAL/FALLBACK/REFUSED rows make no provider call) plus 11 H2 calls = 22.
- Under P2 (two models configured): up to 2 attempts per hybrid request, maximum 33 calls.
- Failed fallback attempts consume provider quota and may be billed but are not recorded in V14, so hybrid
  cost is a lower bound.
- Account-specific Groq quota is UNKNOWN and must be checked by the owner in the Groq console before any run.
  No quota figure is asserted here.

## 12. Addendum — PM decision `PM-NV-10.6-DUAL-PROVIDER-20261207` (7 December 2026)

This addendum supersedes the single-provider arm layout in §2, §5, and §7 for the dual-provider pilot
only. It does not change §4.1: there is still exactly one primary latency metric for the Hybrid arm.

### 12.1 Four arms

| Arm | Path | Requests |
|---|---|---:|
| `GROQ_HYBRID` | 11 frozen prompts through the NightVenue API, provider Groq | 11 |
| `GROQ_H2` | 11 direct Groq provider requests | 11 |
| `GEMINI_HYBRID` | 11 frozen prompts through the NightVenue API, provider Gemini | 11 |
| `GEMINI_H2` | 11 direct Gemini provider requests | 11 |

### 12.2 Budget and execution policy

- Maximum provider calls: Groq 22, Gemini 22, combined 44. Hybrid rows that resolve LOCAL or
  `ADVANCED_AI_REQUIRED` consume no provider call, so the real count may be lower.
- Sequential execution only; 30-second pacing between consecutive requests (`PACE_SECONDS = 30`;
  amendment `bm_pacing_amendment_20261208.md`). Per provider run: 22 requests, 21 gaps = 630 s
  minimum; two separate provider runs = 42 gaps = 1,260 s minimum, excluding API latency.
- No warm-up request. No automatic retry: the first non-success status stops the run and invalidates it.
- One pinned model per provider (`openai/gpt-oss-20b` for Groq; `gemini-3.5-flash-lite` for Gemini), set only for the benchmark process.
- Groq runs first and its capture is validated before Gemini starts. The runner exposes
  `--providers GROQ|GEMINI|BOTH`; `BOTH` preserves the single 44-call form and is not the default
  execution path for the pilot.

### 12.3 Reporting rules

- Groq and Gemini are reported separately. No cross-provider ranking, combined score, or winner.
- Hybrid `llm_ms` (API-side LLM span) and H2 direct-call latency are different measurements. They must
  not be presented as apples-to-apples, and no delta between them is computed.
- Pricing remains UNSET. No cost, rate, or savings figure is reported.

### 12.4 Evidence semantics

Three signals stay separate and none substitutes for another:

| Signal | Definition | Proves |
|---|---|---|
| `context_built` | `context_sha256 IS NOT NULL` | The venue context string was built and fingerprinted. Not an HTTP attempt. |
| `provider_selected_proxy` | `llm_provider IS NOT NULL` | The provider was selected. A proxy, not proof of a completed request. |
| `context_parity` | Every required Hybrid fingerprint is non-null and equals the H2 venue-context fingerprint | The Hybrid and H2 arms used the same frozen context. |

A local-only response is excluded from context parity. A missing fingerprint for an expected LLM
benchmark request invalidates parity.


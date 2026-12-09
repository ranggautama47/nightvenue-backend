# Phase 10.6 — Dual-Provider Benchmark Report

**Status:** Executed and route-log validated (`VALID=true` for Groq and Gemini)  
**Phase status:** `Phase 10.6 = ACCEPTED_WITH_DEVIATIONS` (Phase 10 overall remains `IN PROGRESS`)  
**Protocol reference:** [phase10_5_benchmark_protocol.md](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_5_benchmark_protocol.md)

---

## 1. Scope and Authorization

This report records the execution of the Phase 10.6 dual-provider benchmark (Groq and Gemini) using the frozen 11-prompt set under the reopened PM decision (2026-12-08) and the 30-second pacing amendment.

- **Groq run ID:** `dual_129b1594a6bc` (2026-12-09 02:40:28–02:51:14 UTC)
- **Gemini run ID:** `dual_1e97d909e54b` (2026-12-09 03:08:58–03:19:42 UTC)

## 2. Frozen Prompt Identity and Hash

- **File:** [benchmark_prompts_FROZEN_v1.json](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_6/benchmark_prompts_FROZEN_v1.json)
- **SHA-256:** `1013d19288cb0928b1b817e3a5c5f8c84fa592f7c3cea670b24a63de8cafcc76`
- **Sample size:** 11 prompts (one per `ChatIntent`).

## 3. Overlap Result and External `val_v2.jsonl` Deviation

- **Authoritative engine report:** [overlap_report.json](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_6/overlap_report.json)
- **SHA-256:** `c099b8dd4be10ade5c444c6743e93d03a69ae811d68c8370dc7fd653c1b4a5bb`
- **Result:** `NO_OVERLAP_AT_THRESHOLD`
  - `exact_count`: `0`
  - `near_count`: `0`
  - `near` threshold: `0.85`
  - `total_records`: `4513`
  - `required_set_complete`: `true`
- **Documented deviation:** `val_v2.jsonl` was sourced from `C:/Users/rangg/nv_backup_phase10_2/val_v2.jsonl` outside the repository (SHA-256: `827d5c10d10bb8f027b20b568de3f7b93e4cfd5f6462e0a765c5b56c3f0d65b0`).
- **Note:** This records the overlap engine invocation and its external validation-data deviation; it does not claim the standard CLI checker passed.

## 4. Runtime Model Pins

- **Groq:** `openai/gpt-oss-20b`
- **Gemini:** `gemini-3.5-flash-lite`

## 5. Pacing and Runner Operations

- **Pacing:** 30 seconds between consecutive requests.
- **Operations per provider:** 22 runner operations total:
  - 11 Hybrid requests to NightVenue (`POST /api/v1/chat`)
  - 11 direct H2 provider calls
- Not all 22 operations are direct provider calls; 11 go through the NightVenue Hybrid endpoint and 11 go directly to the H2 provider.

## 6. Groq Capture, Route Logs, Validation, and Hashes

- **Run ID:** `dual_129b1594a6bc`
- **Window:** 2026-12-09 02:40:28–02:51:14 UTC
- **Capture:** [groq/capture.json](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_6/groq/capture.json) — SHA-256: `baa55e4434e403c3955f6757e2a29a9407b953671b93b78b93da92b61b14db5e` (`complete=true`, 22 operations, all HTTP 200, all H2 `model_usage=VERIFIED`)
- **Route logs:** [groq/routelogs.json](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_6/groq/routelogs.json) — SHA-256: `beca3152453f207c0c8fec245a35461436450a7af512b6b264068b4b034ea174` (11 rows; 0 missing fields; 0 LLM rows without tokens; 0 LLM rows with NULL context)
- **Validation:** [groq/validated.json](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_6/groq/validated.json) — SHA-256: `cb65d5251927da2be5f6b56f979207756f65644b56961d8663ac12360534f8c65` (`valid=true`)
- **Owner-reported corroboration:** Groq Console reported 12 API calls (owner-reported corroboration, not a machine-generated capture field).

## 7. Gemini Capture, Route Logs, Validation, and Hashes

- **Run ID:** `dual_1e97d909e54b`
- **Window:** 2026-12-09 03:08:58–03:19:42 UTC
- **Capture:** [gemini/capture.json](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_6/gemini/capture.json) — SHA-256: `2fc1d4bd0782354f2b947a2b5d327986948af988336dfd77285d900f50422a9a` (`complete=true`, 22 operations, all HTTP 200, all H2 `model_usage=VERIFIED`)
- **Route logs:** [gemini/routelogs.json](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_6/gemini/routelogs.json) — SHA-256: `51014500b33ae688f2046561cfcb3e9aecea3a1d7f76ee01353a15df6c8980d7` (11 rows; 0 missing fields; 0 LLM rows without tokens; 0 LLM rows with NULL context)
- **Validation:** [gemini/validated.json](file:///c:/Users/rangg/Documents/studikasus_hollywings/nightvenue-backend/docs/evidence/phase10_6/gemini/validated.json) — SHA-256: `c5bd24dab993cb7acbf2aa57c49db8b844c63a77b04d8218e25dd47b6cad0023` (`valid=true`)
- **Console check:** Gemini Console usage was not independently checked.

## 8. Context Parity

- Both runs recorded the same venue-context SHA-256: `edce3afd01c73e501674bf54ffaa6e1ae5af74d0ef9aea9943d72f97214ecf50`.
- Only one LLM-routed Hybrid row per provider had a context fingerprint (limited sample).

## 9. Route Results per Provider

For each provider (11 Hybrid requests):
- `LOCAL`: 9
- `LLM`: 1
- `REFUSED`: 1

## 10. Pricing

- **Status:** `UNSET`
- No USD cost or savings claims are made.

## 11. Limitations

- 11 prompts are a small integration/latency pilot, not a quality evaluation.
- Fixture routing proportions are not production traffic proportions.
- Direct H2 latency is not apples-to-apples with Hybrid `llm_ms`.
- No model superiority or production accuracy claim is made.
- Same-provider live fallback remains untested.

## 12. Failed Earlier Attempt

- `bm_live_groq_20261209` is preserved as a failed pre-fix attempt and is not mixed into the successful benchmark results above.

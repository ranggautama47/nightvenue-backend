# Evidence D — Hybrid chat cost and routing

- **Status:** NOT COMPUTABLE for cost/savings; PARTIALLY VERIFIED for historical routing and usage evidence.
- **Repository HEAD:** `9c5f440740b748163c9a51e259843df07c090ee2`.
- **Sources and calculation:** `docs/evidence/phase10_6/benchmark_report.md`, provider `capture.json` and `routelogs.json`; `docs/evidence/phase10_7/byok_demo_20261211_144401/`. Read-only summarizer: `summarize_phase10_chat_metrics.ps1`; original script output: `phase10_chat_metric_summary.txt`.

Phase 10.6 historical pilot: 11 Hybrid requests/provider; validated routes per provider: LOCAL=9, LLM=1, REFUSED=1. Separate direct H2 calls also ran 11/provider. Groq direct H2 observed 8,624 input and 2,323 output tokens; provider latency min/median/max 580/887/1,102 ms. Gemini direct H2 observed 9,211 input and 714 output tokens; provider latency min/median/max 559/820/1,731 ms. These are small historical pilot observations, not Phase 11 or production measurements. Direct H2 calls are not comparable to Hybrid route latency; the validated route logs record local classifier latency (`classifier_ms`): Groq n=9, min/median/max 28/47/386 ms; Gemini n=9, 30/50/228 ms. Each provider has only one Hybrid LLM route in this pilot: `llm_ms` was 3,331 ms for Groq and 1,392 ms for Gemini (one observation each). These are historical Phase 10.6 data; classifier time is not end-to-end local-answer latency, and one LLM sample/provider is not a distribution. Comparable local-answer and LLM latency distributions are not established.

A separate Phase 10.7 BYOK archive records one successful Groq LLM-routed request with 791 input and 453 output tokens. It does not supply comparable local-vs-LLM cost evidence.

Pricing remains `UNSET`; captured cost and savings fields are null. USD cost and savings percentage are **NOT COMPUTABLE** until Owner provides approved official rates, source URL, effective date/version, and comparable local-vs-LLM request, token, and latency data. No price, cost, or savings percentage is inferred.

AI model/version: NOT VERIFIED.


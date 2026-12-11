# Phase 10.7 Evidence Directory

- [security_matrix.md](./security_matrix.md) — Scoped code/test security, privacy, and OpenAPI contract matrix for `POST /api/v1/chat`.
- [ci_runs.md](./ci_runs.md) — GitHub Actions CI run tracker (`PARTIAL` — `ci-ml.yml` push run #14 `SUCCESS`; `ci-api.yml`, `docker.yml`, `secret-scan.yml` awaiting Draft PR targeting `main`).
- [no_key_demo_20261210/](./no_key_demo_20261210/) — Archived no-BYOK API demo evidence (`2026-12-10T08:53:58Z`, `demo_no_key_capture_v5.sh` SHA `60cd7fa87dc41668a4075be00b4225b3dc03e65cf58c71102c491f4e4c77d526`, venue 2, S1 `bm-01` HTTP 200 `LOCAL`/`OPENING_HOURS` [answer truncated to 300 chars; full original S1 answer NOT verified], S2 `bm-10` HTTP 200 `ADVANCED_AI_REQUIRED`/`ADVANCED_CONVERSATION`, baseline 0 -> final 2 rows IDs 24 & 25, `llm_provider` NULL, `context_sha256` NULL, secret scan 0; 4 files pass `SHA256SUMS` verification). Console transcript, video, and BYOK remain `NOT RUN` (BYOK `NOT AUTHORIZED`).

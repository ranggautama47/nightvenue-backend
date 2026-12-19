# Phase 11 — evidence completion and cross-file audit

## Baseline and scope

- Branch: `chore/phase11-hardening`.
- HEAD: `9c5f440740b748163c9a51e259843df07c090ee2` (`origin/main` at task start).
- Pre-existing README change was preserved. No production/test source, migration, index, runtime configuration, CI file, PRD, DECISIONS, or PHASES file was changed. No DoD item is checked or claimed complete.
- AI model/version: NOT VERIFIED.

## Status table

| Work item | Status | Evidence | Blocker / limitation |
|---|---|---|---|
| Bukti A | PARTIALLY VERIFIED | Ten `InventoryConcurrencyTests` runs; 1,000 operations total, 110 successes, 890 expected rejections, 0 unexpected errors. Local parallel API: 50 samples; p50/p95/p99 373.0617/512.9784/518.6898 ms; 1 success, 49 expected HTTP 409, unexpected error rate 0.0. | One inventory item is deducted ten times under reference `ORDER_ITEM/9000`; 10 ledger deltas of -1.000 reconcile stock from 10 to 0. The migration index is ordinary, non-unique. API latency is one local seeded run, not production. |
| Bukti B | PARTIALLY VERIFIED | Two identical local webhook deliveries both HTTP 200; payment/order each transition once (version 0→1), one event, one settlement audit; aggregate inventory quantity, ledger row count and negative-stock count unchanged. | Provider endpoint was a local mock. No PK-based inventory/ledger snapshot was obtained. Retry failed before Compose startup with Docker Engine `Access is denied`. |
| Bukti C | PARTIALLY VERIFIED | Hand-labeled validation set, 11-class validation confusion matrix, baselines, synthetic forecast held-out results and limitations documented. v1 held-out OOS recall 89/100 is historical; v2 is UNVERIFIED in this checkout. | Independent v2 artifact/provenance is outside repository; validation was used for theta selection; no production accuracy. |
| Bukti D | NOT COMPUTABLE | Historical Phase 10.6 routing/token observations retained; see `evidence_D_hybrid_cost.md`. | Provider pricing remains UNSET and comparable costs/latencies are unavailable. |
| EXPLAIN | PARTIALLY VERIFIED | Current HEAD raw output contains seven demo and seven synthetic plans on PostgreSQL 17.4; 15 Flyway successes, and API startup output reports V1–V15. Synthetic insert output matches 100,000 ledger, order-item, and payment rows. | Synthetic Q3/Q4 output uses `order_id=2` while current SQL uses `:synth_order_id`; Q5 output uses literal shift 1 vs `:synth_shift_id`. Exact SQL/output correspondence is unverified for these queries. Historical run provenance is separated; results are scratch-only. |
| README local run / health | PARTIALLY VERIFIED | Historical raw outputs record four healthy services, `/actuator/health` UP, and ML health `ok` for the isolated run. Separate Docker checks here show Compose v2.40.3 installed, but Engine access denied. | Current retry could not run. Existing runner writes into an already populated output directory and would overwrite artifacts. |
| Public deployment | BLOCKED | No deployment performed. | ADR-019 remains Proposed; no approved host, secrets or deploy authorization. |
| Final cross-file audit | PARTIALLY VERIFIED | PRD §10, ADR-016/017/019, PHASES, README, DECISIONS, and evidence reviewed. | Owner/PM review and remaining evidence acceptance pending. |
| CORE_PORTFOLIO_READY | BLOCKED | A and B evidence is attached and the local operational checks ran. | ADR-017 core gate also requires deployment and the Owner understanding gate; neither is met. Evidence A documents repeated mutation of one inventory item. |
| FULL_NIGHTVENUE_READY | BLOCKED | C evidence and D status are documented. | Core gate unmet; D remains NOT COMPUTABLE. |

## Test evidence and commands

The repeated test runner was `docs/evidence/phase11/tools/run_inventory_concurrency_10x.ps1`, invoking the Maven `InventoryConcurrencyTests` target ten consecutive times. Exact per-run summary:

| Run | Tests | Failures | Errors | Skipped | Suite seconds |
|---:|---:|---:|---:|---:|---:|
| 1 | 5 | 0 | 0 | 0 | 70.64 |
| 2 | 5 | 0 | 0 | 0 | 47.31 |
| 3 | 5 | 0 | 0 | 0 | 45.81 |
| 4 | 5 | 0 | 0 | 0 | 46.22 |
| 5 | 5 | 0 | 0 | 0 | 74.73 |
| 6 | 5 | 0 | 0 | 0 | 45.81 |
| 7 | 5 | 0 | 0 | 0 | 48.00 |
| 8 | 5 | 0 | 0 | 0 | 51.83 |
| 9 | 5 | 0 | 0 | 0 | 88.72 |
| 10 | 5 | 0 | 0 | 0 | 57.97 |

OWNER-REPORTED LOCAL RUN: Owner reports `InventoryConcurrencyTests,XenditWebhookIntegrationTests`: 23 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS, approximately 1m32s. This review did not rerun that combined command.

Executed verification commands/workflows:

- OWNER-REPORTED LOCAL RUN: `InventoryConcurrencyTests,XenditWebhookIntegrationTests`: 23 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS, approximately 1m32s. This review did not run the combined command. The ten-run artifacts are pre-existing evidence.
- Existing artifacts record a successful isolated `run_local_api_evidence.ps1` run, followed by cleanup. During this review, the script was read in full and not executed because its output paths already exist. Independent `docker info` and `docker compose version` checks show Compose v2.40.3 installed; Engine access fails with `permission denied while trying to connect to the Docker API at npipe:////./pipe/docker_engine` and `open //./docker_engine: Access is denied`. The stored retry error is `docker compose up failed with exit 1`; it produced no new snapshot.
- Existing successful local-run artifacts report PostgreSQL 17.4, Flyway V1–V15 at v15, `/actuator/health` `UP`, and ML health `ok`; this review did not rerun the stack.
- Stored EXPLAIN output is raw PostgreSQL output, but current SQL/output ID mismatch prevents full seven-query provenance verification. See `explain_review.md`.
- Read-only summarizers: `summarize_inventory_test_durations.ps1` and `summarize_phase10_chat_metrics.ps1`; outputs are attached. Durations from Surefire are not request latency.
- `git diff --check` is to be run after final documentation edits; no tests/build/migration/deployment are part of this reporting pass.

## Cross-file findings and governance

- README and PRD §10 require evidence rather than readiness assertions. README links the Phase 11 artifacts; local health and synthetic measurements are identified as such.
- ADR-016 evidence scope and ADR-017 readiness gates still require Owner/PM interpretation. `CORE_PORTFOLIO_READY` is not established by test success alone.
- ADR-019 is Proposed; hosting/deployment remains blocked. No public health check was attempted.
- Phase 11 remains `NOT STARTED`; Phase 12 remains `IN PROGRESS`; ADR-028 remains `PROPOSED`; PR2/PR3 are not authorized. D1–D6 and D8 were not changed. D7’s limited PR1 deviation does not authorize a later PR. No DoD boxes were checked.
- The internal deduction test applies reference `ORDER_ITEM/9000` to one ingredient quantity and its one inventory item. Ten successful calls mutate that same item and append ten `SALE_DEDUCT` entries with equal reference/type/item identity. No schema or implementation change was made.

## Owner deployment checklist — BLOCKED

1. Decide and approve the hosting architecture and operating-cost limits under ADR-019.
2. Separately approve any live Xendit traffic; no provider traffic is included in this evidence.
3. Put required credentials in the deployment secret manager: database URL/user/password, `JWT_SECRET`, `ML_INTERNAL_TOKEN`, Redis URL/credentials, trusted proxy and CORS values, and callback token. Add `XENDIT_SECRET_KEY` only if live provider use is approved. Set `NIGHTVENUE_SEED_ENABLED=false`, `AUTH_COOKIE_SECURE=true`, and `NIGHTVENUE_OPENAPI_PUBLIC=false` for the public environment. No secret values are recorded here.
4. Provision persistent PostgreSQL and Redis, private service networking, backups, and monitoring; verify migration policy for V1–V15.
5. Approve the deployment target, release artifact, rollback procedure, and operational owner; then deploy through the Owner-approved process.
6. After deployment, check HTTP 200 and `status: UP` from `/actuator/health` and `/actuator/health/readiness`; check internal ML health from the private network. Review logs for secrets and migration failures.
7. Owner performs an authorized smoke test; PM reviews evidence and explicitly accepts relevant DoD gates before any readiness statement.

AI model/version: NOT VERIFIED.

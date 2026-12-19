# Evidence B — Webhook idempotency

- **Status:** PARTIALLY VERIFIED.
- **Repository HEAD:** `9c5f440740b748163c9a51e259843df07c090ee2`; branch `chore/phase11-hardening`.
- **Source:** `api/src/test/java/com/nightvenue/api/payment/XenditWebhookIntegrationTests.java` plus local seeded API runner `tools/run_local_api_evidence.ps1`.
- **Environment:** Docker Postgres 17.4, Flyway V1–V15, Redis 7.4.2, local API and ML service. The provider status endpoint was a local mock; no live Xendit traffic occurred.
- **Raw output:** `webhook_test_output.txt`, `webhook_test_report.xml`, and `tools/api_evidence_run_20261219_114546/webhook_duplicate_snapshots.json` (latest run 2026-12-19).
- **Previous run:** `tools/api_evidence_run/webhook_duplicate_snapshots.json` (historical; no per-PK inventory/ledger comparison).

The integration tests' sequential and concurrent duplicate callback cases passed: payment became PAID; one payment event and one `PAYMENT_SETTLED` audit record were recorded. The tests use no inventory rows, so the direct local API run also exercised the same webhook twice against a seeded database.

**Latest run (2026-12-19)** — `tools/api_evidence_run_20261219_114546/` captured complete pre-webhook and post-webhook `inventory_items` rows (`id`, `quantity`, `version`) and `inventory_transactions` rows (`id`, `inventory_item_id`, `type`, `reference_type`, `reference_id`) as JSON, then compared row IDs and changed inventory values.

The runner recorded two identical webhook deliveries, both HTTP 200. Before/after values in the captured snapshot:

| Field | Before | After |
|---|---:|---:|
| Payment status / version | PENDING / 0 | PAID / 1 |
| Order status / version | OPEN / 0 | PAID / 1 |
| Payment event count | 0 | 1 |
| `PAYMENT_SETTLED` audit count | 0 | 1 |
| Sum of inventory quantities | 12,853,925.000 | 12,853,925.000 |
| Inventory ledger row count | 6,241 | 6,241 |
| Inventory items row count | 120 | 120 |
| Added inventory item IDs | 0 | — |
| Removed inventory item IDs | 0 | — |
| Changed quantity/version inventory rows | 0 | — |
| Ledger rows added | 0 | — |
| Ledger rows removed | 0 | — |
| Negative inventory item count | 0 | 0 |

Provider status API used local mock (two `GET /v3/payment_requests/pr-p11-d2db408f2cdc47578a8c` → 200); no live Xendit traffic occurred.

Owner run command (from repository root):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File docs/evidence/phase11/tools/run_local_api_evidence.ps1
```

The default output directory is a new dated `tools/api_evidence_run_YYYYMMDD_HHMMSS/` folder. Owner may override it with `-OutputDir <path>`. The existing `tools/api_evidence_run/` is not reused. No older folder was deleted.

The provider API was a local mock returning the same successful status twice. This does not verify live provider connectivity or production deployment behavior. Evidence remains PARTIALLY VERIFIED per ADR-016 scope (local seeded run only).

AI model/version: NOT VERIFIED.

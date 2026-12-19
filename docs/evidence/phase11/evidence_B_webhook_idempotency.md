# Evidence B — Webhook idempotency

- **Status:** PARTIALLY VERIFIED.
- **Repository HEAD:** `9c5f440740b748163c9a51e259843df07c090ee2`; branch `chore/phase11-hardening`.
- **Source:** `api/src/test/java/com/nightvenue/api/payment/XenditWebhookIntegrationTests.java` plus local seeded API runner `tools/run_local_api_evidence.ps1`.
- **Environment:** Docker Postgres 17.4, Flyway V1–V15, Redis 7.4.2, local API and ML service. The provider status endpoint was a local mock; no live Xendit traffic occurred.
- **Raw output:** `webhook_test_output.txt`, `webhook_test_report.xml`, and `tools/api_evidence_run/webhook_duplicate_snapshots.json`.

The integration tests' sequential and concurrent duplicate callback cases passed: payment became PAID; one payment event and one `PAYMENT_SETTLED` audit record were recorded. The tests use no inventory rows, so the direct local API run also exercised the same webhook twice against a seeded database.

The local runner recorded two identical webhook deliveries, both HTTP 200. Before/after values in the captured snapshot were:

| Field | Before | After |
|---|---:|---:|
| Payment status / version | PENDING / 0 | PAID / 1 |
| Order status / version | OPEN / 0 | PAID / 1 |
| Payment event count | 0 | 1 |
| `PAYMENT_SETTLED` audit count | 0 | 1 |
| Sum of inventory quantities | 12,853,971.000 | 12,853,971.000 |
| Inventory ledger row count | 6,241 | 6,241 |
| Negative inventory item count | 0 | 0 |

The stored prior run verifies one payment and order transition, duplicate no-op for event/audit creation, unchanged aggregate inventory quantity and unchanged ledger row count. It does not contain inventory rows keyed by primary key or ledger rows keyed by primary key. The updated runner will capture complete pre-webhook and post-webhook `inventory_items` rows (`id`, `quantity`, `version`) and `inventory_transactions` rows (`id`, `inventory_item_id`, `type`, `reference_type`, `reference_id`) as JSON, then compare row IDs and changed inventory values. The runner refuses to start if `webhook_duplicate_snapshots.json` already exists, preventing overwrite of the prior output.

Owner run command (from repository root):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File docs/evidence/phase11/tools/run_local_api_evidence.ps1
```

The default output directory is a new dated `tools/api_evidence_run_YYYYMMDD_HHMMSS/` folder. Owner may override it with `-OutputDir <path>`. The existing `tools/api_evidence_run/` is not reused. No run was performed for this update. The earlier retry failed before Compose startup because the Docker Engine pipe returned `permission denied ... open //./docker_engine: Access is denied`. Evidence remains PARTIALLY VERIFIED pending Owner execution and review.

The provider API was a local mock returning the same successful status twice. This does not verify live provider connectivity or production deployment behavior.

AI model/version: NOT VERIFIED.

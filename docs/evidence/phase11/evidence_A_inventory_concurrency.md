# Evidence A — Inventory concurrency

- **Status:** PARTIALLY VERIFIED.
- **Repository HEAD:** `9c5f440740b748163c9a51e259843df07c090ee2`; branch `chore/phase11-hardening`.
- **Sources:** `api/src/test/java/com/nightvenue/api/inventory/InventoryConcurrencyTests.java`; `api/src/main/java/com/nightvenue/api/inventory/InventoryDeductService.java`; local API runner and raw outputs in `tools/`.
- **Environment:** Java 21.0.12.1; Maven 3.9.9; Testcontainers PostgreSQL 17.4 and Redis 7.4.2. Local API evidence used Docker Postgres 17.4, Flyway V1–V15, and repository dev seeder.

## Ten repeated test runs

`run_inventory_concurrency_10x.ps1` invoked `InventoryConcurrencyTests` ten consecutive times. Each run had 5 tests, 0 failures, 0 errors, 0 skipped, and BUILD SUCCESS. Raw output is retained in `tools/inventory_concurrency_runs/run_01.txt` through `run_10.txt`; the CSV summary is `tools/inventory_concurrency_10x_summary.csv`. Suite durations include test setup and are not request latency.

| Run | Tests | Failures | Errors | Skipped | Suite duration (s) |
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

## Request and ledger evidence

One parallel local API run sent 50 concurrent adjustment requests using the same expected version. Raw per-request samples and summary are in `tools/api_evidence_run/inventory_latency.json`: total 50, HTTP 200 success 1, expected HTTP 409 rejection 49, unexpected errors 0, error rate 0.0 (unexpected errors / total requests), latency sample count 50, p50 373.0617 ms, p95 512.9784 ms, p99 518.6898 ms. This is one local seeded run, not a general production estimate.

The corresponding SQL state output is `tools/api_evidence_run/inventory_state_after_latency.json`: item 1 quantity/version `250000.000|0` → `250001.000|1`; ledger rows 6240 → 6241; item ledger rows 7 → 8; duplicate reference groups 0 → 0. The adjustment endpoint does not use a reference tuple, so this observation does not resolve duplicate-reference behavior for internal deductions.

Across the concurrency test’s two scenarios, each run performs 50 concurrent versioned adjustments (1 success, 49 conflicts) and 50 internal deductions against stock 10 (10 committed, 40 insufficient-stock conflicts). Per run: 100 operations, 11 successes, 89 expected rejections, 0 unexpected errors. Across 10 runs: 1,000 operations, 110 successes, 890 expected rejections, 0 unexpected errors. The test assertions establish final stock is nonnegative and adjustment mutates once.

**Ledger mutation finding:** `fiftyInternalDeductsStockForTenExactlyTenSuccessFortyConflict` calls `deductForReference("ORDER_ITEM", 9_000L, ...)` 50 times. Every call receives exactly one `IngredientQty(ingredientId, 1.000)`; the fixture creates one `inventoryItemId` for that ingredient at that bar location. Ten calls commit, so each run inserts 10 `SALE_DEDUCT` rows sharing `reference_type=ORDER_ITEM`, `reference_id=9000`, and the same `inventory_item_id`. There is one distinct inventory item, and that item is mutated ten times. Each delta is `-1.000`; balances run from `9.000` through `0.000`, matching the stock change from `10.000` to `0.000`. This is repeated deduction against the same ingredient/item, not multi-ingredient deduction for one order item. The test does not assert reference idempotency/uniqueness. `InventoryDeductService` sorts the supplied lines, deducts each, then inserts its ledger row; there is no duplicate-reference guard in that flow. Evidence is source plus the test assertions/results recorded in the run artifacts; the test does not emit a captured per-row ID listing. This is a finding, not a code change.

**Identity and schema:** The migration defines `ix_inventory_transactions_ref` as an ordinary, non-unique index on `(reference_type, reference_id)`. It is neither a unique index nor a unique constraint. The service's only idempotency behavior is whatever the caller provides outside this service; this method has no guard keyed by `(reference_type, reference_id, inventory_item_id, type)`. The stress test establishes that this tuple can repeat.

**Caller guard:** Service-level guard: none. The add-item endpoint requires `Idempotency-Key` (`api/src/main/java/com/nightvenue/api/pos/OrderController.java:43-51`); `OrderService.java:198-216` reserves the scoped key and replays the stored response for a retry with the same key and payload. Its parent-order lock at `OrderService.java:222` serializes add-item requests but does not deduplicate a client retry that uses a new key. The SERVE caller, `api/src/main/java/com/nightvenue/api/pos/OrderLifecycleService.java:139-152`, does not call `InventoryDeductService`; it locks the parent order, requires `ORDERED`, then conditionally changes status to `SERVED`. Simultaneous SERVE requests serialize; the second conflicts before any deduction. **OPEN PM DECISION:** decide whether repeated logical add-item requests sent with different idempotency keys require additional protection, and whether to add service-level idempotency for alternate/future callers. This evidence does not classify the observed direct-service test as a production bug.

## Limits

Path redaction note: local paths were replaced with `<REPO_ROOT>`; measured values were not changed. The test class and local API run do not establish a production error rate or production latency. The local API latency distribution has 50 samples from one synthetic seeded run. The ten test durations are suite durations, not per-request latency. Status remains PARTIALLY VERIFIED pending the OPEN PM DECISION above.

AI model/version: NOT VERIFIED.

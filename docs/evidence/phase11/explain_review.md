# Phase 11 Explain Review

## Current HEAD rerun — 2026-12-19

- **Status:** PARTIALLY VERIFIED for the executed scratch queries on HEAD `9c5f440740b748163c9a51e259843df07c090ee2` (`chore/phase11-hardening`). `psql` expands `:synth_order_id` and `:synth_shift_id` client-side before sending the SQL. The stored raw output includes `\echo :synth_order_id :synth_shift_id` output showing `2 1`, confirming the resolved synthetic IDs. Q3 returned 100,000 rows from the 100,000 inserted order items for `order_id=2`; Q4 and Q5 each returned 100,000 payment rows for `order_id=2` / `shift_id=1`, matching the 100,000 inserted payments. This establishes count consistency and ID resolution.
- **Runtime:** Docker `postgres:17.4-alpine`; API startup log reports PostgreSQL 17.4 and Flyway successfully applied V1–V15, schema version v15. `postgres_flyway_version.txt` records `15`.
- **SQL and raw output:** [`tools/explain_head.sql`](tools/explain_head.sql) and [`tools/api_evidence_run_20261219_114546/explain_head_output.txt`](tools/api_evidence_run_20261219_114546/explain_head_output.txt). The SQL contains seven demo and seven synthetic queries; the raw output contains 14 actual execution plans. The `\echo` output shows `synth_order_id=2`, `synth_shift_id=1`.
- **Source references at HEAD:** `ChatRepository.findActivePublicTables` `api/src/main/java/com/nightvenue/api/chat/ChatRepository.java:52`; `findActiveProductsWithCategory` line 62; `OrderRepository.calculateSubtotal` `api/src/main/java/com/nightvenue/api/pos/OrderRepository.java:189`; `PaymentRepository.sumActiveByOrder` `api/src/main/java/com/nightvenue/api/payment/PaymentRepository.java:60`; `ShiftRepository.sumPaidCash` `api/src/main/java/com/nightvenue/api/shift/ShiftRepository.java:42`; `InventoryRepository.findByVenue` `api/src/main/java/com/nightvenue/api/inventory/InventoryRepository.java:22`; `InventoryRepository.transactions` `api/src/main/java/com/nightvenue/api/inventory/InventoryRepository.java:139`.
- **Observed demo plans (7 queries):** Q1 Seq Scan + Sort, 12 rows, 0.202 ms; Q2 Hash Join + Seq Scans, 20 rows, 0.305 ms; Q3 Seq Scan, 0 rows (order_id=1 has no items), 0.035 ms; Q4 Seq Scan, 0 rows, 0.086 ms; Q5 Seq Scan, 0 rows, 0.075 ms; Q6 Hash Joins + Seq Scans, 60 rows, 0.304 ms; Q7 Index Scan on `ix_inventory_transactions_item_created` + Sort, 8 rows, 0.130 ms.
- **Observed SINTETIS plans (7 queries):** Q1 PK Index Scan on `venue_tables_pkey`, 20,012 rows, 12.558 ms; Q2 Nested Loop with Product PK Index Scan + Category PK Index Scan (memoized), 5,020 rows, 6.539 ms; Q3 Seq Scan on `order_items`, 100,000 rows, 30.667 ms (`order_id=2`); Q4 Seq Scan on `payments`, 100,000 rows, 39.872 ms (`order_id=2`); Q5 Seq Scan on `payments`, 100,000 rows, 43.876 ms (`shift_id=1`); Q6 Hash Joins + Seq Scans, 5,060 rows, 9.116 ms; Q7 Backward PK Index Scan on `inventory_transactions_pkey`, 50 rows, 0.081 ms (`item_id=1`).
- These values describe only the seeded and synthetic scratch run at the stated HEAD; they are not production workload measurements. Index changes remain proposals requiring separate PM/Owner approval. No new index or migration was added.

## Previous HEAD rerun — 2026-12-18 (historical)

- **Status:** PARTIALLY VERIFIED for the executed scratch queries on HEAD `9c5f440740b748163c9a51e259843df07c090ee2` (`chore/phase11-hardening`). `psql` expands `:synth_order_id` and `:synth_shift_id` client-side before sending the SQL. The stored raw output shows Q3 returning 100,000 rows from the 100,000 inserted order items; Q4 and Q5 each return 100,000 payment rows, matching the 100,000 inserted payments. This supports consistency by row counts (**INFERRED**); the raw output does not echo the variable values, so it does not directly prove the resolved IDs. The SQL now includes `\echo :synth_order_id :synth_shift_id` for the next run. No new EXPLAIN run was made.
- **Runtime:** Docker `postgres:17.4-alpine`; API startup log reports PostgreSQL 17.4 and Flyway successfully applied V1–V15, schema version v15. The raw runtime query reports 15 successful Flyway rows; `max(version)` returns the text value `9` because the version column is varchar, so that value is not interpreted as latest migration.
- **SQL and raw output:** [`tools/explain_head.sql`](tools/explain_head.sql) and [`tools/api_evidence_run/explain_head_output.txt`](tools/api_evidence_run/explain_head_output.txt). The SQL contains seven demo and seven synthetic queries; the raw output contains 14 actual plans. For synthetic Q3, Q4, and Q5, `psql` variable expansion is client-side. Output row counts match the corresponding inserts (100,000 order items and 100,000 payments), so ID consistency is inferred. The output does not echo the expanded IDs; the added `\echo` will expose them on the next run.
- **Observed demo plans:** Q1 sequential scan, 12 rows, 0.190 ms; Q2 hash join with sequential scans, 20 rows, 0.217 ms; Q3–Q5 sequential scans with zero matching order/payment/shift rows, 0.052/0.282/0.131 ms; Q6 hash joins/sequential scans, 60 rows, 0.397 ms; Q7 existing item/created index scan plus sort, 8 rows, 0.188 ms.
- **Observed SINTETIS plans:** Q1 venue-table PK index scan, 20,012 rows, 15.363 ms; Q2 product/category PK index scans, 5,020 rows, 7.194 ms; Q3 order_items sequential scan, 100,000 rows, 29.044 ms; Q4/Q5 payments sequential scan, 100,000 rows, 29.304/30.025 ms; Q6 hash joins/sequential scans, 5,060 rows from 5,120 inventory items, 9.268 ms; Q7 backward inventory_transactions PK scan, 50 rows, 0.132 ms.
- These values describe only the seeded and synthetic scratch run at the stated HEAD; they are not production workload measurements. Index changes remain proposals requiring separate PM/Owner approval.

## Historical provenance — separate run

The following details belong to the historical EXPLAIN review run and are **not** provenance for the current HEAD rerun above:

## Environment and datasets

- Branch: `chore/phase11-explain-review`, based on fetched `origin/main` at `942a1ac2eeff1e5fa228dc0704f8b9e037a33ea9`.
- PostgreSQL: Docker image `postgres:17.4-alpine`; server reported PostgreSQL 17.4.
- Flyway validated/applied V1–V15 unchanged in both scratch databases: demo `nightvenue` and `nightvenue_synthetic`.
- Demo database populated by repository `DemoDataSeeder` under profile `dev`. Observed counts: 2 venues, 24 venue tables, 40 products, 6,240 inventory transactions. It contained no order, order-item, payment, or shift rows; those demo EXPLAIN runs therefore measured empty-result paths.
- Synthetic database contains the same demo seed plus SINTETIS inserts below. Totals after inserts: `venue_tables` 20,024; `products` 5,040; `inventory_items` 5,120; `inventory_transactions` 106,240; `orders` 1; `order_items` 100,000; `payments` 100,000; `cashier_shifts` 1. Added SINTETIS counts: 20,000 venue tables, 5,000 products, 5,000 ingredients, 5,000 inventory items, 100,000 inventory transactions, 1 order, 100,000 order items, 1 shift, 100,000 payments.
- This is a controlled scratch workload, not production telemetry or a production-like distribution. The same SQL and literal IDs were used in both historical datasets (`venue_id=1`, `order_id=1`, `shift_id=1`, `inventory_item_id=1`).

For the separate current HEAD rerun, `tools/api_evidence_run/explain_head_output.txt` is the raw source for the reported actual plans. It contains PostgreSQL 17.4 output and evidence of 15 successful Flyway history rows. The runtime text query's `max(version)` value `9` is lexical on a varchar column and is not evidence of the latest migration; API startup output is the cited source for V1–V15. The output records 100,000 inserted rows each for synthetic inventory transactions, order items, and payments, matching the SQL's `generate_series(1, 100000)` statements. Synthetic Q3's 100,000 result rows match inserted order items; Q4/Q5 each return 100,000 payment rows, matching inserted payments. This establishes count consistency only; resolved variable values are not present in the stored output.

## Current HEAD query selection and source references

This table describes the current HEAD rerun only. The historical review branch and baseline are documented separately above; historical plan timings and counts must not be attributed to current HEAD.

Seven reads were selected across chat, order totals, payment/shift aggregates, inventory listing and ledger history. No production query-frequency statistics were available or measured.

| ID | Repository query | Source `file:line` | Existing relevant indexes | Demo scan | SINTETIS scan | Notes |
|---|---|---|---|---|---|---|
| Q1 | Active public tables by venue | `api/src/main/java/com/nightvenue/api/chat/ChatRepository.java:52-59` | `venue_tables_pkey`; `uq_venue_tables_venue_code (venue_id, code)` | Seq Scan + Sort | Index Scan on `venue_tables_pkey` | Synthetic returned 20,012 rows for venue 1. PK scan preserves `ORDER BY id` but does not directly narrow by venue/active. |
| Q2 | Active products with category by venue | `api/src/main/java/com/nightvenue/api/chat/ChatRepository.java:62-71` | `products_pkey`; `uq_products_venue_sku`; `product_categories_pkey`; category name unique index | Seq Scans + Sort | Product PK Index Scan; category PK Index Scan | Synthetic returned 5,020 rows. Generated products were all active; sparse-active selectivity was not measured. |
| Q3 | Order subtotal excluding voided items | `api/src/main/java/com/nightvenue/api/pos/OrderRepository.java:189-195` | `order_items_pkey`; `ix_order_items_order_id (order_id)` | Seq Scan, zero matches | Seq Scan, 100,000 matches | All SINTETIS order items belonged to one order; sequential scan was observed at full-table selectivity. |
| Q4 | Sum pending/paid payments by order | `api/src/main/java/com/nightvenue/api/payment/PaymentRepository.java:60-67` | `payments_pkey`; `ix_payments_order_status (order_id,status)` | Seq Scan, zero matches | Seq Scan, 100,000 matches | All SINTETIS payments belonged to one order and matched. |
| Q5 | Sum paid cash by shift | `api/src/main/java/com/nightvenue/api/shift/ShiftRepository.java:42-47` | `payments_pkey`; `ix_payments_shift_id (shift_id)` | Seq Scan, zero matches | Seq Scan, 100,000 matches | All SINTETIS payments were CASH/PAID for one shift; this concentrated distribution is not representative. |
| Q6 | Inventory listing by venue, no optional filters | `api/src/main/java/com/nightvenue/api/inventory/InventoryRepository.java:22-44` | `inventory_items_pkey`; unique `(location_id,ingredient_id)`; stock-location PK/unique `(venue_id,name)`; ingredients PK/unique SKU | Seq Scans + Sort | Seq Scans + Sort | SINTETIS returned 5,060 rows from 5,120 inventory items; broad selectivity favors scans in this observed plan. |
| Q7 | Recent ledger transactions for item, limit 50 | `api/src/main/java/com/nightvenue/api/inventory/InventoryRepository.java:139-153` | `inventory_transactions_pkey`; `ix_inventory_transactions_item_created (inventory_item_id,created_at)`; business-date and reference indexes | Item/created Index Scan + Sort | Backward PK Index Scan | Existing item/created index does not order by `id`. In SINTETIS, the newest 100,000 rows were for item 1, so the backward PK scan found 50 quickly; result is data-order-specific. |

## Index proposals (not approved)

- **PROPOSAL:** Consider `(inventory_item_id, id DESC)` for Q7 only if a representative workload confirms this path matters; the current index orders by `created_at`, while the query orders by `id`.
- **PROPOSAL:** Venue/active/order indexes for Q1/Q2 and covering/composite indexes for Q4/Q5 need realistic selectivity and PM/Owner approval. Broad-match scans here do not justify a migration by themselves.
- No application index or migration was changed. Only existing Flyway V1–V15 were applied to scratch databases.

## Query SQL executed

The following script ran against both databases. Every query used `EXPLAIN (ANALYZE, BUFFERS)`; `ANALYZE` refreshed planner statistics first.

```sql
\set ON_ERROR_STOP on
\pset pager off
\echo 'ANALYZE selected tables'
ANALYZE venue_tables;
ANALYZE products;
ANALYZE product_categories;
ANALYZE order_items;
ANALYZE payments;
ANALYZE cashier_shifts;
ANALYZE inventory_items;
ANALYZE stock_locations;
ANALYZE ingredients;
ANALYZE inventory_transactions;
\echo 'INDEX CATALOG'
SELECT tablename, indexname, indexdef FROM pg_indexes WHERE schemaname = 'public' AND tablename IN ('venue_tables','products','product_categories','order_items','payments','cashier_shifts','inventory_items','stock_locations','ingredients','inventory_transactions') ORDER BY tablename,indexname;
\echo 'Q1 ChatRepository.findActivePublicTables venue_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT area, minimum_spend, status FROM venue_tables WHERE venue_id = 1 AND is_active = true ORDER BY id;
\echo 'Q2 ChatRepository.findActiveProductsWithCategory venue_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT p.name, c.name AS category_name, p.price FROM products p JOIN product_categories c ON c.id = p.category_id WHERE p.venue_id = 1 AND p.is_active = true ORDER BY p.id;
\echo 'Q3 OrderRepository.calculateSubtotal order_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT COALESCE(SUM(line_total), 0) FROM order_items WHERE order_id = 1 AND status != 'VOIDED';
\echo 'Q4 PaymentRepository.sumActiveByOrder order_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT COALESCE(SUM(amount), 0) FROM payments WHERE order_id = 1 AND status IN ('PENDING', 'PAID');
\echo 'Q5 ShiftRepository.sumPaidCash shift_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT COALESCE(SUM(amount), 0) FROM payments WHERE shift_id = 1 AND method = 'CASH' AND status = 'PAID';
\echo 'Q6 InventoryRepository.findByVenue venue_id=1 location_id=null ingredient_id=null'
EXPLAIN (ANALYZE, BUFFERS) SELECT i.id, i.location_id, l.name AS location_name, l.type AS location_type, l.venue_id, i.ingredient_id, g.sku AS ingredient_sku, g.name AS ingredient_name, g.unit, i.quantity, i.reorder_level, i.version FROM inventory_items i JOIN stock_locations l ON l.id = i.location_id JOIN ingredients g ON g.id = i.ingredient_id WHERE l.venue_id = 1 ORDER BY i.id;
\echo 'Q7 InventoryRepository.transactions item_id=1 limit=50'
EXPLAIN (ANALYZE, BUFFERS) SELECT id, inventory_item_id, type, delta, balance_after, business_date, reference_type, reference_id, reason, created_by, created_at FROM inventory_transactions WHERE inventory_item_id = 1 ORDER BY id DESC LIMIT 50;

```

## Synthetic data SQL executed

This insert script ran only in `nightvenue_synthetic`; its INSERT and ANALYZE output is included in the SINTETIS psql evidence below.

```sql
\set ON_ERROR_STOP on
BEGIN;
INSERT INTO venue_tables (venue_id, code, area, capacity, minimum_spend, status, is_active, version)
SELECT 1, 'SINT-' || lpad(g::text, 6, '0'), 'SINTETIS', 4, 0, 'AVAILABLE', true, 0
FROM generate_series(1, 20000) AS g;
INSERT INTO products (venue_id, category_id, sku, name, price, is_bottle_keepable, bottle_volume_ml, is_active, version, created_at, updated_at)
SELECT 1, (SELECT min(id) FROM product_categories), 'SYN-' || lpad(g::text, 6, '0'), 'Synthetic Product ' || g, 1000, false, NULL, true, 0, now(), now()
FROM generate_series(1, 5000) AS g;
INSERT INTO ingredients (sku, name, unit, is_active)
SELECT 'SYN-ING-' || lpad(g::text, 6, '0'), 'Synthetic Ingredient ' || g, 'ML', true
FROM generate_series(1, 5000) AS g;
INSERT INTO inventory_items (location_id, ingredient_id, quantity, reorder_level, version, updated_at)
SELECT 1, i.id, 100, 10, 0, now()
FROM ingredients i WHERE i.sku LIKE 'SYN-ING-%';
INSERT INTO inventory_transactions (inventory_item_id, type, delta, balance_after, business_date, reference_type, reference_id, reason, created_by, created_at)
SELECT (SELECT min(id) FROM inventory_items), 'PURCHASE_IN', 1, 100, current_date - (g % 90), 'SEED', NULL, 'SINTETIS EXPLAIN review', NULL, now() - (g || ' seconds')::interval
FROM generate_series(1, 100000) AS g;
INSERT INTO cashier_shifts (venue_id, cashier_id, business_date, status, opening_float, opened_at, version, created_at, updated_at, submitted_at, expected_cash, actual_cash, variance, submit_note)
VALUES (1, 3, current_date, 'SUBMITTED', 0, now(), 0, now(), now(), now(), 10000000, 10000000, 0, 'SINTETIS EXPLAIN review')
RETURNING id AS synth_shift_id \gset
INSERT INTO orders (venue_id, order_number, table_id, customer_id, cashier_id, business_date, status, subtotal, discount_amount, service_charge_amount, tax_amount, total_due, paid_total, minimum_spend_snapshot, opened_at, closed_at, created_at, updated_at, version)
VALUES (1, 'SYN-EXPLAIN-0001', NULL, NULL, 3, current_date, 'PAID', 10000000, 0, 0, 0, 10000000, 10000000, 0, now(), now(), now(), now(), 0)
RETURNING id AS synth_order_id \gset
INSERT INTO order_items (order_id, product_id, item_type, product_name_snapshot, unit_price_snapshot, quantity, line_total, status, created_at, updated_at)
SELECT :synth_order_id, 1, 'PRODUCT', 'Synthetic Item', 100, 1, 100, 'SERVED', now(), now()
FROM generate_series(1, 100000);
INSERT INTO payments (order_id, venue_id, business_date, shift_id, method, amount, status, paid_at, created_by, created_at, updated_at)
SELECT :synth_order_id, 1, current_date, :synth_shift_id, 'CASH', 100, 'PAID', now(), 3, now(), now()
FROM generate_series(1, 100000);
COMMIT;
ANALYZE venue_tables;
ANALYZE products;
ANALYZE product_categories;
ANALYZE inventory_items;
ANALYZE stock_locations;
ANALYZE ingredients;
ANALYZE inventory_transactions;
ANALYZE orders;
ANALYZE order_items;
ANALYZE payments;
ANALYZE cashier_shifts;
SELECT 'synthetic_venue_tables_added', 20000;
SELECT 'synthetic_products_added', 5000;
SELECT 'synthetic_ingredients_added', 5000;
SELECT 'synthetic_inventory_items_added', 5000;
SELECT 'synthetic_inventory_transactions_added', 100000;
SELECT 'synthetic_order_items_added', 100000;
SELECT 'synthetic_payments_added', 100000;

```

## Original psql output — demo database

```text
Pager usage is off.
ANALYZE selected tables
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
INDEX CATALOG
       tablename        |                 indexname                  |                                                                           indexdef                                                                           
------------------------+--------------------------------------------+--------------------------------------------------------------------------------------------------------------------------------------------------------------
 cashier_shifts         | cashier_shifts_pkey                        | CREATE UNIQUE INDEX cashier_shifts_pkey ON public.cashier_shifts USING btree (id)
 cashier_shifts         | ix_cashier_shifts_open_venue_business_date | CREATE INDEX ix_cashier_shifts_open_venue_business_date ON public.cashier_shifts USING btree (venue_id, business_date) WHERE ((status)::text = 'OPEN'::text)
 cashier_shifts         | uq_cashier_shifts_one_open_per_cashier     | CREATE UNIQUE INDEX uq_cashier_shifts_one_open_per_cashier ON public.cashier_shifts USING btree (cashier_id) WHERE ((status)::text = 'OPEN'::text)
 ingredients            | ingredients_pkey                           | CREATE UNIQUE INDEX ingredients_pkey ON public.ingredients USING btree (id)
 ingredients            | ingredients_sku_key                        | CREATE UNIQUE INDEX ingredients_sku_key ON public.ingredients USING btree (sku)
 inventory_items        | inventory_items_pkey                       | CREATE UNIQUE INDEX inventory_items_pkey ON public.inventory_items USING btree (id)
 inventory_items        | uq_inventory_location_ingredient           | CREATE UNIQUE INDEX uq_inventory_location_ingredient ON public.inventory_items USING btree (location_id, ingredient_id)
 inventory_transactions | inventory_transactions_pkey                | CREATE UNIQUE INDEX inventory_transactions_pkey ON public.inventory_transactions USING btree (id)
 inventory_transactions | ix_inventory_transactions_business_date    | CREATE INDEX ix_inventory_transactions_business_date ON public.inventory_transactions USING btree (business_date)
 inventory_transactions | ix_inventory_transactions_item_created     | CREATE INDEX ix_inventory_transactions_item_created ON public.inventory_transactions USING btree (inventory_item_id, created_at)
 inventory_transactions | ix_inventory_transactions_ref              | CREATE INDEX ix_inventory_transactions_ref ON public.inventory_transactions USING btree (reference_type, reference_id)
 order_items            | ix_order_items_order_id                    | CREATE INDEX ix_order_items_order_id ON public.order_items USING btree (order_id)
 order_items            | order_items_pkey                           | CREATE UNIQUE INDEX order_items_pkey ON public.order_items USING btree (id)
 payments               | ix_payments_order_status                   | CREATE INDEX ix_payments_order_status ON public.payments USING btree (order_id, status)
 payments               | ix_payments_shift_id                       | CREATE INDEX ix_payments_shift_id ON public.payments USING btree (shift_id)
 payments               | payments_pkey                              | CREATE UNIQUE INDEX payments_pkey ON public.payments USING btree (id)
 payments               | uq_payments_provider_idempotency_key       | CREATE UNIQUE INDEX uq_payments_provider_idempotency_key ON public.payments USING btree (provider_idempotency_key)
 payments               | uq_payments_provider_order_id              | CREATE UNIQUE INDEX uq_payments_provider_order_id ON public.payments USING btree (provider_order_id)
 payments               | uq_payments_provider_reference_id          | CREATE UNIQUE INDEX uq_payments_provider_reference_id ON public.payments USING btree (provider_reference_id) WHERE (provider_reference_id IS NOT NULL)
 payments               | uq_payments_xendit_provider_request_id     | CREATE UNIQUE INDEX uq_payments_xendit_provider_request_id ON public.payments USING btree (provider_request_id) WHERE (provider_request_id IS NOT NULL)
 product_categories     | product_categories_name_key                | CREATE UNIQUE INDEX product_categories_name_key ON public.product_categories USING btree (name)
 product_categories     | product_categories_pkey                    | CREATE UNIQUE INDEX product_categories_pkey ON public.product_categories USING btree (id)
 products               | products_pkey                              | CREATE UNIQUE INDEX products_pkey ON public.products USING btree (id)
 products               | uq_products_venue_sku                      | CREATE UNIQUE INDEX uq_products_venue_sku ON public.products USING btree (venue_id, sku)
 stock_locations        | stock_locations_pkey                       | CREATE UNIQUE INDEX stock_locations_pkey ON public.stock_locations USING btree (id)
 stock_locations        | uq_one_bar_per_venue                       | CREATE UNIQUE INDEX uq_one_bar_per_venue ON public.stock_locations USING btree (venue_id) WHERE ((type)::text = 'BAR'::text)
 stock_locations        | uq_stock_locations_venue_name              | CREATE UNIQUE INDEX uq_stock_locations_venue_name ON public.stock_locations USING btree (venue_id, name)
 venue_tables           | uq_venue_tables_venue_code                 | CREATE UNIQUE INDEX uq_venue_tables_venue_code ON public.venue_tables USING btree (venue_id, code)
 venue_tables           | venue_tables_pkey                          | CREATE UNIQUE INDEX venue_tables_pkey ON public.venue_tables USING btree (id)
(29 rows)

Q1 ChatRepository.findActivePublicTables venue_id=1
                                                  QUERY PLAN                                                   
---------------------------------------------------------------------------------------------------------------
 Sort  (cost=1.52..1.55 rows=12 width=34) (actual time=0.069..0.071 rows=12 loops=1)
   Sort Key: id
   Sort Method: quicksort  Memory: 25kB
   Buffers: shared hit=1
   ->  Seq Scan on venue_tables  (cost=0.00..1.30 rows=12 width=34) (actual time=0.017..0.021 rows=12 loops=1)
         Filter: (is_active AND (venue_id = 1))
         Rows Removed by Filter: 12
         Buffers: shared hit=1
 Planning:
   Buffers: shared hit=55
 Planning Time: 0.719 ms
 Execution Time: 0.150 ms
(12 rows)

Q2 ChatRepository.findActiveProductsWithCategory venue_id=1
                                                           QUERY PLAN                                                            
---------------------------------------------------------------------------------------------------------------------------------
 Sort  (cost=3.13..3.18 rows=20 width=42) (actual time=0.178..0.198 rows=20 loops=1)
   Sort Key: p.id
   Sort Method: quicksort  Memory: 26kB
   Buffers: shared hit=2
   ->  Hash Join  (cost=1.07..2.70 rows=20 width=42) (actual time=0.148..0.177 rows=20 loops=1)
         Hash Cond: (p.category_id = c.id)
         Buffers: shared hit=2
         ->  Seq Scan on products p  (cost=0.00..1.50 rows=20 width=40) (actual time=0.013..0.019 rows=20 loops=1)
               Filter: (is_active AND (venue_id = 1))
               Rows Removed by Filter: 20
               Buffers: shared hit=1
         ->  Hash  (cost=1.03..1.03 rows=3 width=18) (actual time=0.049..0.050 rows=3 loops=1)
               Buckets: 1024  Batches: 1  Memory Usage: 9kB
               Buffers: shared hit=1
               ->  Seq Scan on product_categories c  (cost=0.00..1.03 rows=3 width=18) (actual time=0.006..0.007 rows=3 loops=1)
                     Buffers: shared hit=1
 Planning:
   Buffers: shared hit=88
 Planning Time: 1.234 ms
 Execution Time: 0.302 ms
(20 rows)

Q3 OrderRepository.calculateSubtotal order_id=1
                                                QUERY PLAN                                                 
-----------------------------------------------------------------------------------------------------------
 Aggregate  (cost=0.01..0.01 rows=1 width=32) (actual time=0.611..0.613 rows=1 loops=1)
   ->  Seq Scan on order_items  (cost=0.00..0.00 rows=1 width=8) (actual time=0.009..0.010 rows=0 loops=1)
         Filter: (((status)::text <> 'VOIDED'::text) AND (order_id = 1))
 Planning:
   Buffers: shared hit=19 read=2
 Planning Time: 0.848 ms
 Execution Time: 0.821 ms
(7 rows)

Q4 PaymentRepository.sumActiveByOrder order_id=1
                                               QUERY PLAN                                               
--------------------------------------------------------------------------------------------------------
 Aggregate  (cost=0.01..0.01 rows=1 width=32) (actual time=0.030..0.031 rows=1 loops=1)
   ->  Seq Scan on payments  (cost=0.00..0.00 rows=1 width=8) (actual time=0.019..0.019 rows=0 loops=1)
         Filter: (((status)::text = ANY ('{PENDING,PAID}'::text[])) AND (order_id = 1))
 Planning:
   Buffers: shared hit=17 read=7
 Planning Time: 2.240 ms
 Execution Time: 0.178 ms
(7 rows)

Q5 ShiftRepository.sumPaidCash shift_id=1
                                                QUERY PLAN                                                
----------------------------------------------------------------------------------------------------------
 Aggregate  (cost=0.01..0.01 rows=1 width=32) (actual time=0.016..0.017 rows=1 loops=1)
   ->  Seq Scan on payments  (cost=0.00..0.00 rows=1 width=8) (actual time=0.010..0.011 rows=0 loops=1)
         Filter: ((shift_id = 1) AND ((method)::text = 'CASH'::text) AND ((status)::text = 'PAID'::text))
 Planning:
   Buffers: shared hit=11
 Planning Time: 0.215 ms
 Execution Time: 0.058 ms
(7 rows)

Q6 InventoryRepository.findByVenue venue_id=1 location_id=null ingredient_id=null
                                                             QUERY PLAN                                                             
------------------------------------------------------------------------------------------------------------------------------------
 Sort  (cost=9.55..9.70 rows=60 width=90) (actual time=0.163..0.168 rows=60 loops=1)
   Sort Key: i.id
   Sort Method: quicksort  Memory: 31kB
   Buffers: shared hit=5
   ->  Hash Join  (cost=2.75..7.78 rows=60 width=90) (actual time=0.081..0.131 rows=60 loops=1)
         Hash Cond: (i.ingredient_id = g.id)
         Buffers: shared hit=5
         ->  Hash Join  (cost=1.07..5.92 rows=60 width=62) (actual time=0.043..0.075 rows=60 loops=1)
               Hash Cond: (i.location_id = l.id)
               Buffers: shared hit=4
               ->  Seq Scan on inventory_items i  (cost=0.00..4.20 rows=120 width=40) (actual time=0.009..0.018 rows=120 loops=1)
                     Buffers: shared hit=3
               ->  Hash  (cost=1.05..1.05 rows=2 width=30) (actual time=0.017..0.018 rows=2 loops=1)
                     Buckets: 1024  Batches: 1  Memory Usage: 9kB
                     Buffers: shared hit=1
                     ->  Seq Scan on stock_locations l  (cost=0.00..1.05 rows=2 width=30) (actual time=0.007..0.008 rows=2 loops=1)
                           Filter: (venue_id = 1)
                           Rows Removed by Filter: 2
                           Buffers: shared hit=1
         ->  Hash  (cost=1.30..1.30 rows=30 width=36) (actual time=0.021..0.021 rows=30 loops=1)
               Buckets: 1024  Batches: 1  Memory Usage: 11kB
               Buffers: shared hit=1
               ->  Seq Scan on ingredients g  (cost=0.00..1.30 rows=30 width=36) (actual time=0.003..0.007 rows=30 loops=1)
                     Buffers: shared hit=1
 Planning:
   Buffers: shared hit=118
 Planning Time: 2.000 ms
 Execution Time: 0.284 ms
(28 rows)

Q7 InventoryRepository.transactions item_id=1 limit=50
                                                                                  QUERY PLAN                                                                                  
------------------------------------------------------------------------------------------------------------------------------------------------------------------------------
 Limit  (cost=19.00..19.02 rows=7 width=588) (actual time=0.655..0.657 rows=7 loops=1)
   Buffers: shared hit=6
   ->  Sort  (cost=19.00..19.02 rows=7 width=588) (actual time=0.653..0.654 rows=7 loops=1)
         Sort Key: id DESC
         Sort Method: quicksort  Memory: 25kB
         Buffers: shared hit=6
         ->  Index Scan using ix_inventory_transactions_item_created on inventory_transactions  (cost=0.28..18.91 rows=7 width=588) (actual time=0.636..0.639 rows=7 loops=1)
               Index Cond: (inventory_item_id = 1)
               Buffers: shared hit=6
 Planning:
   Buffers: shared hit=71
 Planning Time: 1.302 ms
 Execution Time: 0.722 ms
(13 rows)


```

## Original psql output — SINTETIS database

```text
Pager usage is off.
ANALYZE selected tables
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
ANALYZE
INDEX CATALOG
       tablename        |                 indexname                  |                                                                           indexdef                                                                           
------------------------+--------------------------------------------+--------------------------------------------------------------------------------------------------------------------------------------------------------------
 cashier_shifts         | cashier_shifts_pkey                        | CREATE UNIQUE INDEX cashier_shifts_pkey ON public.cashier_shifts USING btree (id)
 cashier_shifts         | ix_cashier_shifts_open_venue_business_date | CREATE INDEX ix_cashier_shifts_open_venue_business_date ON public.cashier_shifts USING btree (venue_id, business_date) WHERE ((status)::text = 'OPEN'::text)
 cashier_shifts         | uq_cashier_shifts_one_open_per_cashier     | CREATE UNIQUE INDEX uq_cashier_shifts_one_open_per_cashier ON public.cashier_shifts USING btree (cashier_id) WHERE ((status)::text = 'OPEN'::text)
 ingredients            | ingredients_pkey                           | CREATE UNIQUE INDEX ingredients_pkey ON public.ingredients USING btree (id)
 ingredients            | ingredients_sku_key                        | CREATE UNIQUE INDEX ingredients_sku_key ON public.ingredients USING btree (sku)
 inventory_items        | inventory_items_pkey                       | CREATE UNIQUE INDEX inventory_items_pkey ON public.inventory_items USING btree (id)
 inventory_items        | uq_inventory_location_ingredient           | CREATE UNIQUE INDEX uq_inventory_location_ingredient ON public.inventory_items USING btree (location_id, ingredient_id)
 inventory_transactions | inventory_transactions_pkey                | CREATE UNIQUE INDEX inventory_transactions_pkey ON public.inventory_transactions USING btree (id)
 inventory_transactions | ix_inventory_transactions_business_date    | CREATE INDEX ix_inventory_transactions_business_date ON public.inventory_transactions USING btree (business_date)
 inventory_transactions | ix_inventory_transactions_item_created     | CREATE INDEX ix_inventory_transactions_item_created ON public.inventory_transactions USING btree (inventory_item_id, created_at)
 inventory_transactions | ix_inventory_transactions_ref              | CREATE INDEX ix_inventory_transactions_ref ON public.inventory_transactions USING btree (reference_type, reference_id)
 order_items            | ix_order_items_order_id                    | CREATE INDEX ix_order_items_order_id ON public.order_items USING btree (order_id)
 order_items            | order_items_pkey                           | CREATE UNIQUE INDEX order_items_pkey ON public.order_items USING btree (id)
 payments               | ix_payments_order_status                   | CREATE INDEX ix_payments_order_status ON public.payments USING btree (order_id, status)
 payments               | ix_payments_shift_id                       | CREATE INDEX ix_payments_shift_id ON public.payments USING btree (shift_id)
 payments               | payments_pkey                              | CREATE UNIQUE INDEX payments_pkey ON public.payments USING btree (id)
 payments               | uq_payments_provider_idempotency_key       | CREATE UNIQUE INDEX uq_payments_provider_idempotency_key ON public.payments USING btree (provider_idempotency_key)
 payments               | uq_payments_provider_order_id              | CREATE UNIQUE INDEX uq_payments_provider_order_id ON public.payments USING btree (provider_order_id)
 payments               | uq_payments_provider_reference_id          | CREATE UNIQUE INDEX uq_payments_provider_reference_id ON public.payments USING btree (provider_reference_id) WHERE (provider_reference_id IS NOT NULL)
 payments               | uq_payments_xendit_provider_request_id     | CREATE UNIQUE INDEX uq_payments_xendit_provider_request_id ON public.payments USING btree (provider_request_id) WHERE (provider_request_id IS NOT NULL)
 product_categories     | product_categories_name_key                | CREATE UNIQUE INDEX product_categories_name_key ON public.product_categories USING btree (name)
 product_categories     | product_categories_pkey                    | CREATE UNIQUE INDEX product_categories_pkey ON public.product_categories USING btree (id)
 products               | products_pkey                              | CREATE UNIQUE INDEX products_pkey ON public.products USING btree (id)
 products               | uq_products_venue_sku                      | CREATE UNIQUE INDEX uq_products_venue_sku ON public.products USING btree (venue_id, sku)
 stock_locations        | stock_locations_pkey                       | CREATE UNIQUE INDEX stock_locations_pkey ON public.stock_locations USING btree (id)
 stock_locations        | uq_one_bar_per_venue                       | CREATE UNIQUE INDEX uq_one_bar_per_venue ON public.stock_locations USING btree (venue_id) WHERE ((type)::text = 'BAR'::text)
 stock_locations        | uq_stock_locations_venue_name              | CREATE UNIQUE INDEX uq_stock_locations_venue_name ON public.stock_locations USING btree (venue_id, name)
 venue_tables           | uq_venue_tables_venue_code                 | CREATE UNIQUE INDEX uq_venue_tables_venue_code ON public.venue_tables USING btree (venue_id, code)
 venue_tables           | venue_tables_pkey                          | CREATE UNIQUE INDEX venue_tables_pkey ON public.venue_tables USING btree (id)
(29 rows)

Q1 ChatRepository.findActivePublicTables venue_id=1
                                                                QUERY PLAN                                                                 
-------------------------------------------------------------------------------------------------------------------------------------------
 Index Scan using venue_tables_pkey on venue_tables  (cost=0.29..848.71 rows=20012 width=34) (actual time=0.021..6.639 rows=20012 loops=1)
   Filter: (is_active AND (venue_id = 1))
   Rows Removed by Filter: 12
   Buffers: shared hit=323
 Planning:
   Buffers: shared hit=47
 Planning Time: 0.472 ms
 Execution Time: 7.904 ms
(8 rows)

Q2 ChatRepository.findActiveProductsWithCategory venue_id=1
                                                                        QUERY PLAN                                                                         
-----------------------------------------------------------------------------------------------------------------------------------------------------------
 Nested Loop  (cost=0.42..356.02 rows=5020 width=48) (actual time=0.237..4.157 rows=5020 loops=1)
   Buffers: shared hit=108
   ->  Index Scan using products_pkey on products p  (cost=0.28..242.48 rows=5020 width=46) (actual time=0.136..1.672 rows=5020 loops=1)
         Filter: (is_active AND (venue_id = 1))
         Rows Removed by Filter: 20
         Buffers: shared hit=102
   ->  Memoize  (cost=0.14..0.16 rows=1 width=18) (actual time=0.000..0.000 rows=1 loops=5020)
         Cache Key: p.category_id
         Cache Mode: logical
         Hits: 5017  Misses: 3  Evictions: 0  Overflows: 0  Memory Usage: 1kB
         Buffers: shared hit=6
         ->  Index Scan using product_categories_pkey on product_categories c  (cost=0.13..0.15 rows=1 width=18) (actual time=0.009..0.009 rows=1 loops=3)
               Index Cond: (id = p.category_id)
               Buffers: shared hit=6
 Planning:
   Buffers: shared hit=71
 Planning Time: 0.810 ms
 Execution Time: 5.060 ms
(18 rows)

Q3 OrderRepository.calculateSubtotal order_id=1
                                                       QUERY PLAN                                                        
-------------------------------------------------------------------------------------------------------------------------
 Aggregate  (cost=3289.00..3289.01 rows=1 width=32) (actual time=26.635..26.636 rows=1 loops=1)
   Buffers: shared hit=1539
   ->  Seq Scan on order_items  (cost=0.00..3039.00 rows=100000 width=8) (actual time=0.020..17.778 rows=100000 loops=1)
         Filter: (((status)::text <> 'VOIDED'::text) AND (order_id = 1))
         Buffers: shared hit=1539
 Planning:
   Buffers: shared hit=37
 Planning Time: 0.570 ms
 Execution Time: 26.890 ms
(9 rows)

Q4 PaymentRepository.sumActiveByOrder order_id=1
                                                      QUERY PLAN                                                      
----------------------------------------------------------------------------------------------------------------------
 Aggregate  (cost=3569.00..3569.01 rows=1 width=32) (actual time=29.240..29.243 rows=1 loops=1)
   Buffers: shared hit=1819
   ->  Seq Scan on payments  (cost=0.00..3319.00 rows=100000 width=8) (actual time=0.013..20.772 rows=100000 loops=1)
         Filter: (((status)::text = ANY ('{PENDING,PAID}'::text[])) AND (order_id = 1))
         Buffers: shared hit=1819
 Planning:
   Buffers: shared hit=29
 Planning Time: 0.459 ms
 Execution Time: 29.310 ms
(9 rows)

Q5 ShiftRepository.sumPaidCash shift_id=1
                                                      QUERY PLAN                                                      
----------------------------------------------------------------------------------------------------------------------
 Aggregate  (cost=3819.00..3819.01 rows=1 width=32) (actual time=34.886..34.888 rows=1 loops=1)
   Buffers: shared hit=1819
   ->  Seq Scan on payments  (cost=0.00..3569.00 rows=100000 width=8) (actual time=0.019..25.003 rows=100000 loops=1)
         Filter: ((shift_id = 1) AND ((method)::text = 'CASH'::text) AND ((status)::text = 'PAID'::text))
         Buffers: shared hit=1819
 Planning:
   Buffers: shared hit=12
 Planning Time: 0.335 ms
 Execution Time: 34.961 ms
(9 rows)

Q6 InventoryRepository.findByVenue venue_id=1 location_id=null ingredient_id=null
                                                              QUERY PLAN                                                              
--------------------------------------------------------------------------------------------------------------------------------------
 Sort  (cost=449.78..456.18 rows=2560 width=105) (actual time=8.021..8.303 rows=5060 loops=1)
   Sort Key: i.id
   Sort Method: quicksort  Memory: 863kB
   Buffers: shared hit=106
   ->  Hash Join  (cost=166.25..304.86 rows=2560 width=105) (actual time=2.223..5.711 rows=5060 loops=1)
         Hash Cond: (i.ingredient_id = g.id)
         Buffers: shared hit=106
         ->  Hash Join  (cost=1.07..132.95 rows=2560 width=63) (actual time=0.039..1.938 rows=5060 loops=1)
               Hash Cond: (i.location_id = l.id)
               Buffers: shared hit=54
               ->  Seq Scan on inventory_items i  (cost=0.00..104.20 rows=5120 width=41) (actual time=0.009..0.399 rows=5120 loops=1)
                     Buffers: shared hit=53
               ->  Hash  (cost=1.05..1.05 rows=2 width=30) (actual time=0.016..0.017 rows=2 loops=1)
                     Buckets: 1024  Batches: 1  Memory Usage: 9kB
                     Buffers: shared hit=1
                     ->  Seq Scan on stock_locations l  (cost=0.00..1.05 rows=2 width=30) (actual time=0.009..0.010 rows=2 loops=1)
                           Filter: (venue_id = 1)
                           Rows Removed by Filter: 2
                           Buffers: shared hit=1
         ->  Hash  (cost=102.30..102.30 rows=5030 width=50) (actual time=2.140..2.140 rows=5030 loops=1)
               Buckets: 8192  Batches: 1  Memory Usage: 496kB
               Buffers: shared hit=52
               ->  Seq Scan on ingredients g  (cost=0.00..102.30 rows=5030 width=50) (actual time=0.004..0.723 rows=5030 loops=1)
                     Buffers: shared hit=52
 Planning:
   Buffers: shared hit=80
 Planning Time: 0.937 ms
 Execution Time: 8.793 ms
(28 rows)

Q7 InventoryRepository.transactions item_id=1 limit=50
                                                                                 QUERY PLAN                                                                                 
----------------------------------------------------------------------------------------------------------------------------------------------------------------------------
 Limit  (cost=0.29..2.62 rows=50 width=95) (actual time=0.139..0.153 rows=50 loops=1)
   Buffers: shared hit=4
   ->  Index Scan Backward using inventory_transactions_pkey on inventory_transactions  (cost=0.29..4650.49 rows=99862 width=95) (actual time=0.137..0.147 rows=50 loops=1)
         Filter: (inventory_item_id = 1)
         Buffers: shared hit=4
 Planning:
   Buffers: shared hit=61
 Planning Time: 0.474 ms
 Execution Time: 0.189 ms
(9 rows)


```

## Limitations and provenance

- AI model/version: NOT VERIFIED.
- No tests were run. Spring Boot was started only to run Flyway and the repository seeder; Maven compiled application/test sources as part of spring-boot:run, but test execution was skipped.
- The demo fixtures contain no orders, payments, or cashier shifts, so Q3–Q5 demo plans show empty-result behavior. SINTETIS rows for these paths were concentrated on one order/shift; query plans and observed execution times must not be generalized to production.
- No DoD item was checked or marked complete.


\set ON_ERROR_STOP on
\pset pager off
\echo 'HEAD DEMO DATA — ANALYZE + EXPLAIN (ANALYZE, BUFFERS)'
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
\echo 'DEMO Q1 ChatRepository.findActivePublicTables venue_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT area, minimum_spend, status FROM venue_tables WHERE venue_id = 1 AND is_active = true ORDER BY id;
\echo 'DEMO Q2 ChatRepository.findActiveProductsWithCategory venue_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT p.name, c.name AS category_name, p.price FROM products p JOIN product_categories c ON c.id = p.category_id WHERE p.venue_id = 1 AND p.is_active = true ORDER BY p.id;
\echo 'DEMO Q3 OrderRepository.calculateSubtotal order_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT COALESCE(SUM(line_total), 0) FROM order_items WHERE order_id = 1 AND status != 'VOIDED';
\echo 'DEMO Q4 PaymentRepository.sumActiveByOrder order_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT COALESCE(SUM(amount), 0) FROM payments WHERE order_id = 1 AND status IN ('PENDING', 'PAID');
\echo 'DEMO Q5 ShiftRepository.sumPaidCash shift_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT COALESCE(SUM(amount), 0) FROM payments WHERE shift_id = 1 AND method = 'CASH' AND status = 'PAID';
\echo 'DEMO Q6 InventoryRepository.findByVenue venue_id=1 location_id=null ingredient_id=null'
EXPLAIN (ANALYZE, BUFFERS) SELECT i.id, i.location_id, l.name AS location_name, l.type AS location_type, l.venue_id, i.ingredient_id, g.sku AS ingredient_sku, g.name AS ingredient_name, g.unit, i.quantity, i.reorder_level, i.version FROM inventory_items i JOIN stock_locations l ON l.id = i.location_id JOIN ingredients g ON g.id = i.ingredient_id WHERE l.venue_id = 1 ORDER BY i.id;
\echo 'DEMO Q7 InventoryRepository.transactions item_id=1 limit=50'
EXPLAIN (ANALYZE, BUFFERS) SELECT id, inventory_item_id, type, delta, balance_after, business_date, reference_type, reference_id, reason, created_by, created_at FROM inventory_transactions WHERE inventory_item_id = 1 ORDER BY id DESC LIMIT 50;
\echo 'SYNTHETIC DATASET — inserts are synthetic and run only in this ephemeral demo-seeded database'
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
\echo :synth_order_id :synth_shift_id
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
ANALYZE order_items;
ANALYZE payments;
ANALYZE cashier_shifts;
ANALYZE inventory_items;
ANALYZE stock_locations;
ANALYZE ingredients;
ANALYZE inventory_transactions;
SELECT 'synthetic_venue_tables_added', 20000;
SELECT 'synthetic_products_added', 5000;
SELECT 'synthetic_ingredients_added', 5000;
SELECT 'synthetic_inventory_items_added', 5000;
SELECT 'synthetic_inventory_transactions_added', 100000;
SELECT 'synthetic_order_items_added', 100000;
SELECT 'synthetic_payments_added', 100000;
\echo 'SYNTHETIC Q1 ChatRepository.findActivePublicTables venue_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT area, minimum_spend, status FROM venue_tables WHERE venue_id = 1 AND is_active = true ORDER BY id;
\echo 'SYNTHETIC Q2 ChatRepository.findActiveProductsWithCategory venue_id=1'
EXPLAIN (ANALYZE, BUFFERS) SELECT p.name, c.name AS category_name, p.price FROM products p JOIN product_categories c ON c.id = p.category_id WHERE p.venue_id = 1 AND p.is_active = true ORDER BY p.id;
\echo 'SYNTHETIC Q3 OrderRepository.calculateSubtotal synthetic order'
EXPLAIN (ANALYZE, BUFFERS) SELECT COALESCE(SUM(line_total), 0) FROM order_items WHERE order_id = :synth_order_id AND status != 'VOIDED';
\echo 'SYNTHETIC Q4 PaymentRepository.sumActiveByOrder synthetic order'
EXPLAIN (ANALYZE, BUFFERS) SELECT COALESCE(SUM(amount), 0) FROM payments WHERE order_id = :synth_order_id AND status IN ('PENDING', 'PAID');
\echo 'SYNTHETIC Q5 ShiftRepository.sumPaidCash synthetic shift'
EXPLAIN (ANALYZE, BUFFERS) SELECT COALESCE(SUM(amount), 0) FROM payments WHERE shift_id = :synth_shift_id AND method = 'CASH' AND status = 'PAID';
\echo 'SYNTHETIC Q6 InventoryRepository.findByVenue venue_id=1 location_id=null ingredient_id=null'
EXPLAIN (ANALYZE, BUFFERS) SELECT i.id, i.location_id, l.name AS location_name, l.type AS location_type, l.venue_id, i.ingredient_id, g.sku AS ingredient_sku, g.name AS ingredient_name, g.unit, i.quantity, i.reorder_level, i.version FROM inventory_items i JOIN stock_locations l ON l.id = i.location_id JOIN ingredients g ON g.id = i.ingredient_id WHERE l.venue_id = 1 ORDER BY i.id;
\echo 'SYNTHETIC Q7 InventoryRepository.transactions item_id=1 limit=50'
EXPLAIN (ANALYZE, BUFFERS) SELECT id, inventory_item_id, type, delta, balance_after, business_date, reference_type, reference_id, reason, created_by, created_at FROM inventory_transactions WHERE inventory_item_id = 1 ORDER BY id DESC LIMIT 50;

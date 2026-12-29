-- ==============================================================================
-- Repeatable Dev Seed: 90 Days of Realistic Retail Sales History (dev profile ONLY)
-- Includes weekend seasonality + 2 planted demand spikes so AI forecasting &
-- anomaly detection demonstrate real behavior immediately!
-- Guarded with NOT EXISTS so re-running Flyway never duplicates history.
-- ==============================================================================

DO $$
DECLARE
    v_wh_blr UUID;
    v_wh_mum UUID;
    v_sku_1  UUID;
    v_sku_2  UUID;
    v_sku_3  UUID;
    v_day    DATE;
    v_idx    INT;
    v_qty    INT;
    v_so_id  UUID;
    v_seq    BIGINT;
    v_price  NUMERIC(14,2);
BEGIN
    -- Only seed if no HISTORICAL_IMPORT rows exist yet
    IF EXISTS (SELECT 1 FROM sales_orders WHERE source = 'HISTORICAL_IMPORT' LIMIT 1) THEN
        RETURN;
    END IF;

    SELECT id INTO v_wh_blr FROM warehouses WHERE code = 'WH-BLR-01' LIMIT 1;
    SELECT id INTO v_wh_mum FROM warehouses WHERE code = 'WH-MUM-01' LIMIT 1;
    SELECT id, selling_price INTO v_sku_1, v_price FROM products WHERE sku = 'SKU-EL-1001' LIMIT 1;
    SELECT id INTO v_sku_2 FROM products WHERE sku = 'SKU-EL-1002' LIMIT 1;
    SELECT id INTO v_sku_3 FROM products WHERE sku = 'SKU-HK-2001' LIMIT 1;

    IF v_wh_blr IS NULL OR v_sku_1 IS NULL THEN
        RETURN;
    END IF;

    -- 90 days for SKU-EL-1001 @ WH-BLR-01 (weekly weekend bump + mild upward trend + 2 spikes!)
    FOR v_idx IN 0..89 LOOP
        v_day := CURRENT_DATE - (90 - v_idx);
        v_qty := 8
            + CASE WHEN EXTRACT(DOW FROM v_day) IN (0, 6) THEN 5 ELSE 0 END
            + (v_idx / 25)
            + ((v_idx * 7) % 3);

        -- Plant 2 realistic flash-sale spikes for anomaly detection demo
        IF v_idx = 42 THEN v_qty := 38; END IF;
        IF v_idx = 78 THEN v_qty := 44; END IF;

        v_seq := nextval('sales_order_number_seq');
        INSERT INTO sales_orders (order_number, warehouse_id, status, source, order_date, total_amount, notes)
        VALUES ('HIST-' || EXTRACT(YEAR FROM v_day)::INT || '-' || LPAD(v_seq::TEXT, 5, '0'),
                v_wh_blr, 'CONFIRMED', 'HISTORICAL_IMPORT', v_day, v_qty * v_price, 'Seeded 90d demo history')
        RETURNING id INTO v_so_id;

        INSERT INTO sales_order_items (sales_order_id, product_id, quantity, unit_price)
        VALUES (v_so_id, v_sku_1, v_qty, v_price);
    END LOOP;

    -- 90 days for SKU-EL-1002 @ WH-BLR-01
    IF v_sku_2 IS NOT NULL THEN
        SELECT selling_price INTO v_price FROM products WHERE id = v_sku_2;
        FOR v_idx IN 0..89 LOOP
            v_day := CURRENT_DATE - (90 - v_idx);
            v_qty := 14
                + CASE WHEN EXTRACT(DOW FROM v_day) IN (5, 6) THEN 6 ELSE 0 END
                + ((v_idx * 5) % 4);
            IF v_idx = 65 THEN v_qty := 55; END IF;

            v_seq := nextval('sales_order_number_seq');
            INSERT INTO sales_orders (order_number, warehouse_id, status, source, order_date, total_amount, notes)
            VALUES ('HIST-' || EXTRACT(YEAR FROM v_day)::INT || '-' || LPAD(v_seq::TEXT, 5, '0'),
                    v_wh_blr, 'CONFIRMED', 'HISTORICAL_IMPORT', v_day, v_qty * v_price, 'Seeded 90d demo history')
            RETURNING id INTO v_so_id;

            INSERT INTO sales_order_items (sales_order_id, product_id, quantity, unit_price)
            VALUES (v_so_id, v_sku_2, v_qty, v_price);
        END LOOP;
    END IF;

    -- 60 days for SKU-HK-2001 @ WH-MUM-01
    IF v_wh_mum IS NOT NULL AND v_sku_3 IS NOT NULL THEN
        SELECT selling_price INTO v_price FROM products WHERE id = v_sku_3;
        FOR v_idx IN 0..59 LOOP
            v_day := CURRENT_DATE - (60 - v_idx);
            v_qty := 18
                + CASE WHEN EXTRACT(DOW FROM v_day) IN (0, 6) THEN 7 ELSE -1 END
                + ((v_idx * 3) % 5);

            v_seq := nextval('sales_order_number_seq');
            INSERT INTO sales_orders (order_number, warehouse_id, status, source, order_date, total_amount, notes)
            VALUES ('HIST-' || EXTRACT(YEAR FROM v_day)::INT || '-' || LPAD(v_seq::TEXT, 5, '0'),
                    v_wh_mum, 'CONFIRMED', 'HISTORICAL_IMPORT', v_day, v_qty * v_price, 'Seeded 60d demo history')
            RETURNING id INTO v_so_id;

            INSERT INTO sales_order_items (sales_order_id, product_id, quantity, unit_price)
            VALUES (v_so_id, v_sku_3, v_qty, v_price);
        END LOOP;
    END IF;
END $$;

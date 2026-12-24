-- ==============================================================================
-- Repeatable Dev Seed Data (ONLY runs when Spring profile = 'dev')
-- Uses ON CONFLICT DO NOTHING so re-running never duplicates records.
-- ==============================================================================

-- Categories
INSERT INTO categories (name) VALUES
    ('Electronics'),
    ('Home & Kitchen'),
    ('Office Supplies'),
    ('Apparel')
ON CONFLICT (name) DO NOTHING;

-- Warehouses
INSERT INTO warehouses (code, name, city, country, timezone) VALUES
    ('WH-BLR-01', 'Bengaluru Central Fulfillment', 'Bengaluru', 'India', 'Asia/Kolkata'),
    ('WH-MUM-01', 'Mumbai West Hub', 'Mumbai', 'India', 'Asia/Kolkata'),
    ('WH-DEL-01', 'Delhi NCR Regional Depot', 'Gurugram', 'India', 'Asia/Kolkata')
ON CONFLICT (code) DO NOTHING;

-- Suppliers
INSERT INTO suppliers (code, name, contact_email, phone, default_lead_time_days) VALUES
    ('SUP-APEX', 'Apex Electronics Pvt Ltd', 'orders@apexelectronics.example', '+91-80-5550101', 7),
    ('SUP-NOVA', 'Nova Home Essentials', 'supply@novahome.example', '+91-22-5550202', 10),
    ('SUP-CREST', 'Crest Commercial Goods', 'procurement@crestgoods.example', '+91-124-5550303', 5)
ON CONFLICT (code) DO NOTHING;

-- Products (SKUs)
INSERT INTO products (sku, name, description, category_id, unit_of_measure, unit_cost, selling_price, safety_stock, default_reorder_qty)
SELECT v.sku, v.name, v.description, c.id, v.uom, v.cost, v.price, v.safety, v.reorder
FROM (VALUES
    ('SKU-EL-1001', 'Wireless Noise-Canceling Headphones', 'Over-ear Bluetooth 5.3 headphones with 40h battery', 'Electronics', 'UNIT', 3200.00, 5499.00, 20, 60),
    ('SKU-EL-1002', 'USB-C 7-in-1 Hub', 'HDMI 4K, PD 100W, Ethernet and SD card adapter', 'Electronics', 'UNIT', 1100.00, 2199.00, 30, 100),
    ('SKU-EL-1003', 'Mechanical Keyboard (TKL)', 'Hot-swappable brown switches, white backlight', 'Electronics', 'UNIT', 2400.00, 4299.00, 15, 45),
    ('SKU-HK-2001', 'Insulated Steel Water Bottle 1L', 'Double-wall vacuum flask, matte black', 'Home & Kitchen', 'UNIT', 380.00, 899.00, 40, 120),
    ('SKU-HK-2002', 'Pour-Over Coffee Carafe 600ml', 'Borosilicate glass carafe with reusable filter', 'Home & Kitchen', 'UNIT', 520.00, 1199.00, 25, 80),
    ('SKU-OF-3001', 'Ergonomic Monitor Stand', 'Aluminum riser with cable tray and drawer', 'Office Supplies', 'UNIT', 950.00, 1899.00, 20, 50),
    ('SKU-OF-3002', 'Hardcover Dotted Notebook A5', '120gsm acid-free paper, 192 pages', 'Office Supplies', 'PACK', 180.00, 449.00, 50, 200),
    ('SKU-AP-4001', 'Breathable Cotton Crew T-Shirt', 'Combed organic cotton, unisex regular fit', 'Apparel', 'UNIT', 260.00, 699.00, 35, 150)
) AS v(sku, name, description, category_name, uom, cost, price, safety, reorder)
JOIN categories c ON c.name = v.category_name
ON CONFLICT (sku) DO NOTHING;

-- Product-Supplier Links
INSERT INTO product_suppliers (product_id, supplier_id, supplier_unit_cost, lead_time_days, min_order_qty, is_preferred)
SELECT p.id, s.id, v.unit_cost, v.lead_time, v.moq, v.preferred
FROM (VALUES
    ('SKU-EL-1001', 'SUP-APEX', 3200.00, 7, 20, TRUE),
    ('SKU-EL-1002', 'SUP-APEX', 1100.00, 5, 30, TRUE),
    ('SKU-EL-1003', 'SUP-APEX', 2400.00, 9, 15, TRUE),
    ('SKU-HK-2001', 'SUP-NOVA', 380.00, 10, 50, TRUE),
    ('SKU-HK-2002', 'SUP-NOVA', 520.00, 12, 25, TRUE),
    ('SKU-OF-3001', 'SUP-CREST', 950.00, 5, 15, TRUE),
    ('SKU-OF-3002', 'SUP-CREST', 180.00, 4, 50, TRUE),
    ('SKU-AP-4001', 'SUP-CREST', 260.00, 8, 40, TRUE)
) AS v(sku, sup_code, unit_cost, lead_time, moq, preferred)
JOIN products p ON p.sku = v.sku
JOIN suppliers s ON s.code = v.sup_code
ON CONFLICT (product_id, supplier_id) DO NOTHING;

-- Initial Inventory Balances (intentionally includes a couple of low-stock SKUs!)
INSERT INTO inventory_balances (product_id, warehouse_id, on_hand_qty, reserved_qty)
SELECT p.id, w.id, v.on_hand, v.reserved
FROM (VALUES
    ('SKU-EL-1001', 'WH-BLR-01', 45, 5),
    ('SKU-EL-1001', 'WH-MUM-01', 12, 2),   -- Low stock (below safety stock 20)
    ('SKU-EL-1002', 'WH-BLR-01', 120, 15),
    ('SKU-EL-1002', 'WH-DEL-01', 80, 10),
    ('SKU-EL-1003', 'WH-BLR-01', 18, 4),   -- Low available stock (14 < safety 15)
    ('SKU-HK-2001', 'WH-MUM-01', 210, 20),
    ('SKU-HK-2001', 'WH-DEL-01', 95, 5),
    ('SKU-HK-2002', 'WH-BLR-01', 40, 0),
    ('SKU-OF-3001', 'WH-DEL-01', 55, 8),
    ('SKU-OF-3002', 'WH-BLR-01', 320, 40),
    ('SKU-AP-4001', 'WH-MUM-01', 25, 5)    -- Low stock (below safety stock 35)
) AS v(sku, wh_code, on_hand, reserved)
JOIN products p ON p.sku = v.sku
JOIN warehouses w ON w.code = v.wh_code
ON CONFLICT (product_id, warehouse_id) DO NOTHING;

-- ==============================================================================
-- V3: Immutable Stock Movement Ledger, Purchase Orders, Sales Orders & Alerts
-- ==============================================================================

CREATE SEQUENCE po_number_seq START 1 INCREMENT 1;
CREATE SEQUENCE sales_order_number_seq START 1 INCREMENT 1;

-- Append-only ledger: EVERY change to inventory_balances MUST write a row here.
-- Never UPDATE or DELETE rows from stock_movements.
CREATE TABLE stock_movements (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id       UUID         NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    warehouse_id     UUID         NOT NULL REFERENCES warehouses (id) ON DELETE RESTRICT,
    movement_type    VARCHAR(32)  NOT NULL,
    quantity_delta   INTEGER      NOT NULL,
    balance_after    INTEGER      NOT NULL,
    reference_type   VARCHAR(40)  NOT NULL,
    reference_id     UUID,
    idempotency_key  VARCHAR(120),
    reason           TEXT,
    performed_by     UUID REFERENCES users (id) ON DELETE SET NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_stock_movements_idempotency UNIQUE (idempotency_key),
    CONSTRAINT chk_sm_type CHECK (movement_type IN (
        'RECEIPT', 'SALE', 'TRANSFER_OUT', 'TRANSFER_IN',
        'ADJUSTMENT_IN', 'ADJUSTMENT_OUT', 'RESERVE', 'RELEASE'
    )),
    CONSTRAINT chk_sm_delta_nonzero CHECK (quantity_delta <> 0),
    CONSTRAINT chk_sm_balance_after_non_negative CHECK (balance_after >= 0)
);

CREATE INDEX idx_sm_product_warehouse_created
    ON stock_movements (product_id, warehouse_id, created_at DESC);
CREATE INDEX idx_sm_reference ON stock_movements (reference_type, reference_id);
CREATE INDEX idx_sm_created_at ON stock_movements (created_at DESC);

-- Purchase Orders
CREATE TABLE purchase_orders (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    po_number               VARCHAR(40)    NOT NULL,
    supplier_id             UUID           NOT NULL REFERENCES suppliers (id) ON DELETE RESTRICT,
    warehouse_id            UUID           NOT NULL REFERENCES warehouses (id) ON DELETE RESTRICT,
    status                  VARCHAR(32)    NOT NULL DEFAULT 'DRAFT',
    expected_delivery_date  DATE,
    total_amount            NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    notes                   TEXT,
    created_by              UUID REFERENCES users (id) ON DELETE SET NULL,
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_purchase_orders_number UNIQUE (po_number),
    CONSTRAINT chk_po_status CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED'
    )),
    CONSTRAINT chk_po_total_non_negative CHECK (total_amount >= 0)
);

CREATE INDEX idx_po_status ON purchase_orders (status);
CREATE INDEX idx_po_warehouse ON purchase_orders (warehouse_id);

CREATE TABLE purchase_order_items (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    purchase_order_id  UUID           NOT NULL REFERENCES purchase_orders (id) ON DELETE CASCADE,
    product_id         UUID           NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    ordered_qty        INTEGER        NOT NULL,
    received_qty       INTEGER        NOT NULL DEFAULT 0,
    unit_cost          NUMERIC(14, 2) NOT NULL,
    CONSTRAINT uq_po_item_product UNIQUE (purchase_order_id, product_id),
    CONSTRAINT chk_poi_ordered_positive CHECK (ordered_qty > 0),
    CONSTRAINT chk_poi_received_valid CHECK (received_qty >= 0 AND received_qty <= ordered_qty),
    CONSTRAINT chk_poi_cost_non_negative CHECK (unit_cost >= 0)
);

-- Sales Orders / Historical Demand (feeds AI Forecasting in Milestone 6)
CREATE TABLE sales_orders (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number  VARCHAR(40)    NOT NULL,
    warehouse_id  UUID           NOT NULL REFERENCES warehouses (id) ON DELETE RESTRICT,
    status        VARCHAR(24)    NOT NULL DEFAULT 'CONFIRMED',
    source        VARCHAR(24)    NOT NULL DEFAULT 'LIVE',
    order_date    DATE           NOT NULL,
    total_amount  NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    notes         TEXT,
    created_by    UUID REFERENCES users (id) ON DELETE SET NULL,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_sales_orders_number UNIQUE (order_number),
    CONSTRAINT chk_so_status CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    CONSTRAINT chk_so_source CHECK (source IN ('LIVE', 'HISTORICAL_IMPORT')),
    CONSTRAINT chk_so_total_non_negative CHECK (total_amount >= 0)
);

CREATE INDEX idx_so_warehouse_date ON sales_orders (warehouse_id, order_date DESC);

CREATE TABLE sales_order_items (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sales_order_id  UUID           NOT NULL REFERENCES sales_orders (id) ON DELETE CASCADE,
    product_id      UUID           NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    quantity        INTEGER        NOT NULL,
    unit_price      NUMERIC(14, 2) NOT NULL,
    CONSTRAINT chk_soi_qty_positive CHECK (quantity > 0),
    CONSTRAINT chk_soi_price_non_negative CHECK (unit_price >= 0)
);

CREATE INDEX idx_soi_product_id ON sales_order_items (product_id);

-- Reorder Alerts (deduplicated per SKU+warehouse while open/acknowledged)
CREATE TABLE reorder_alerts (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id               UUID        NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    warehouse_id             UUID        NOT NULL REFERENCES warehouses (id) ON DELETE RESTRICT,
    alert_type               VARCHAR(32) NOT NULL,
    severity                 VARCHAR(16) NOT NULL,
    current_available_qty    INTEGER     NOT NULL,
    safety_stock_qty         INTEGER     NOT NULL,
    suggested_order_qty      INTEGER     NOT NULL,
    status                   VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at              TIMESTAMPTZ,
    CONSTRAINT chk_ra_type CHECK (alert_type IN ('LOW_STOCK', 'STOCKOUT')),
    CONSTRAINT chk_ra_severity CHECK (severity IN ('MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_ra_status CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'RESOLVED'))
);

CREATE UNIQUE INDEX uq_ra_active_product_warehouse
    ON reorder_alerts (product_id, warehouse_id)
    WHERE status IN ('OPEN', 'ACKNOWLEDGED');

CREATE INDEX idx_ra_open_severity
    ON reorder_alerts (warehouse_id, severity)
    WHERE status = 'OPEN';

-- Seed initial reorder alerts for the 3 already-low-stock dev items
INSERT INTO reorder_alerts (product_id, warehouse_id, alert_type, severity, current_available_qty, safety_stock_qty, suggested_order_qty, status)
SELECT
    ib.product_id,
    ib.warehouse_id,
    CASE WHEN (ib.on_hand_qty - ib.reserved_qty) = 0 THEN 'STOCKOUT' ELSE 'LOW_STOCK' END,
    CASE
        WHEN (ib.on_hand_qty - ib.reserved_qty) = 0 THEN 'CRITICAL'
        WHEN (ib.on_hand_qty - ib.reserved_qty) < (p.safety_stock * 0.5) THEN 'HIGH'
        ELSE 'MEDIUM'
    END,
    (ib.on_hand_qty - ib.reserved_qty),
    p.safety_stock,
    GREATEST(p.default_reorder_qty, p.safety_stock - (ib.on_hand_qty - ib.reserved_qty)),
    'OPEN'
FROM inventory_balances ib
JOIN products p ON p.id = ib.product_id
WHERE (ib.on_hand_qty - ib.reserved_qty) < p.safety_stock
ON CONFLICT DO NOTHING;

-- ==============================================================================
-- V4: AI Demand Forecasts & Detected Anomalies
-- ==============================================================================

CREATE TABLE demand_forecasts (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id         UUID           NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    warehouse_id       UUID           NOT NULL REFERENCES warehouses (id) ON DELETE RESTRICT,
    forecast_date      DATE           NOT NULL,
    predicted_qty      NUMERIC(12, 2) NOT NULL,
    lower_bound        NUMERIC(12, 2) NOT NULL,
    upper_bound        NUMERIC(12, 2) NOT NULL,
    model_name         VARCHAR(64)    NOT NULL,
    model_version      VARCHAR(32)    NOT NULL,
    confidence_level   VARCHAR(16)    NOT NULL,
    mae                NUMERIC(12, 2),
    recommended_safety INTEGER        NOT NULL DEFAULT 0,
    notes              TEXT,
    generated_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_df_product_wh_date UNIQUE (product_id, warehouse_id, forecast_date),
    CONSTRAINT chk_df_qty_non_negative CHECK (predicted_qty >= 0 AND lower_bound >= 0 AND upper_bound >= 0),
    CONSTRAINT chk_df_confidence CHECK (confidence_level IN ('LOW', 'MEDIUM', 'HIGH'))
);

CREATE INDEX idx_df_lookup ON demand_forecasts (product_id, warehouse_id, generated_at DESC);

CREATE TABLE demand_anomalies (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id    UUID           NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    warehouse_id  UUID           NOT NULL REFERENCES warehouses (id) ON DELETE RESTRICT,
    anomaly_date  DATE           NOT NULL,
    actual_qty    NUMERIC(12, 2) NOT NULL,
    expected_qty  NUMERIC(12, 2) NOT NULL,
    score         NUMERIC(8, 2)  NOT NULL,
    severity      VARCHAR(16)    NOT NULL,
    explanation   TEXT           NOT NULL,
    detected_at   TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_da_product_wh_date UNIQUE (product_id, warehouse_id, anomaly_date),
    CONSTRAINT chk_da_severity CHECK (severity IN ('MEDIUM', 'HIGH'))
);

CREATE INDEX idx_da_warehouse_date ON demand_anomalies (warehouse_id, anomaly_date DESC);

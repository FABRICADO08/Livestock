ALTER TABLE medication_stock
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE farm_inventory_items (
    id VARCHAR(64) PRIMARY KEY,
    owner_email VARCHAR(320) NOT NULL,
    item_type VARCHAR(20) NOT NULL,
    name VARCHAR(180) NOT NULL,
    batch_number VARCHAR(100),
    unit VARCHAR(32) NOT NULL,
    reorder_level NUMERIC(14, 3) NOT NULL DEFAULT 0,
    supplier VARCHAR(255),
    expiry_date VARCHAR(10),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_farm_inventory_item_type CHECK (item_type IN ('FEED', 'CONSUMABLE')),
    CONSTRAINT ck_farm_inventory_reorder_level CHECK (reorder_level >= 0),
    CONSTRAINT ck_farm_inventory_expiry_date CHECK (expiry_date IS NULL OR expiry_date ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$')
);
CREATE INDEX idx_farm_inventory_owner_active ON farm_inventory_items (owner_email, active);
CREATE INDEX idx_farm_inventory_expiry ON farm_inventory_items (expiry_date);

CREATE TABLE inventory_movements (
    id VARCHAR(64) PRIMARY KEY,
    farm_inventory_item_id VARCHAR(64),
    medication_stock_id VARCHAR(64),
    owner_email VARCHAR(320) NOT NULL,
    movement_type VARCHAR(12) NOT NULL,
    quantity_delta NUMERIC(14, 3) NOT NULL,
    movement_date VARCHAR(10) NOT NULL,
    supplier VARCHAR(255),
    reference VARCHAR(180),
    notes TEXT,
    camp_reference VARCHAR(120),
    livestock_id VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_inventory_movement_item_ref CHECK (
        (farm_inventory_item_id IS NOT NULL AND medication_stock_id IS NULL)
        OR (farm_inventory_item_id IS NULL AND medication_stock_id IS NOT NULL)
    ),
    CONSTRAINT ck_inventory_movement_type CHECK (
        movement_type IN ('OPENING', 'RECEIPT', 'USAGE', 'ADJUSTMENT', 'WASTAGE')
    ),
    CONSTRAINT ck_inventory_movement_delta CHECK (quantity_delta <> 0),
    CONSTRAINT ck_inventory_movement_date CHECK (movement_date ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$'),
    CONSTRAINT fk_inventory_movement_farm_item FOREIGN KEY (farm_inventory_item_id)
        REFERENCES farm_inventory_items(id) ON DELETE RESTRICT,
    CONSTRAINT fk_inventory_movement_medication FOREIGN KEY (medication_stock_id)
        REFERENCES medication_stock(id) ON DELETE RESTRICT,
    CONSTRAINT fk_inventory_movement_livestock FOREIGN KEY (livestock_id)
        REFERENCES livestock(id) ON DELETE SET NULL
);
CREATE INDEX idx_inventory_movements_farm_item_date
    ON inventory_movements (farm_inventory_item_id, movement_date DESC, created_at DESC);
CREATE INDEX idx_inventory_movements_medication_date
    ON inventory_movements (medication_stock_id, movement_date DESC, created_at DESC);
CREATE INDEX idx_inventory_movements_owner_date
    ON inventory_movements (owner_email, movement_date DESC);

-- Preserve current medication quantities as opening movements before stock is derived from the ledger.
INSERT INTO inventory_movements (
    id, medication_stock_id, owner_email, movement_type, quantity_delta,
    movement_date, supplier, reference, notes, created_at, updated_at, version
)
SELECT
    'med-opening-' || id,
    id,
    owner_email,
    'OPENING',
    quantity::NUMERIC(14, 3),
    TO_CHAR(CURRENT_DATE, 'YYYY-MM-DD'),
    supplier,
    'Migration opening balance',
    'Initial stock carried into the movement ledger',
    NOW(),
    NOW(),
    0
FROM medication_stock
WHERE quantity > 0;

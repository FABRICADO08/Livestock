CREATE TABLE farm_transaction_allocations (
    id VARCHAR(64) PRIMARY KEY,
    transaction_id VARCHAR(64) NOT NULL,
    livestock_id VARCHAR(64),
    owner_email VARCHAR(320) NOT NULL,
    allocated_amount NUMERIC(14, 2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_farm_transaction_allocations_amount CHECK (allocated_amount > 0),
    CONSTRAINT fk_farm_transaction_allocations_transaction FOREIGN KEY (transaction_id)
        REFERENCES farm_transactions(id) ON DELETE CASCADE,
    CONSTRAINT fk_farm_transaction_allocations_livestock FOREIGN KEY (livestock_id)
        REFERENCES livestock(id) ON DELETE SET NULL,
    CONSTRAINT uq_farm_transaction_allocations_pair UNIQUE (transaction_id, livestock_id)
);

CREATE INDEX idx_farm_transaction_allocations_livestock
    ON farm_transaction_allocations (livestock_id, created_at DESC);
CREATE INDEX idx_farm_transaction_allocations_owner
    ON farm_transaction_allocations (owner_email, transaction_id);

CREATE TABLE animal_valuations (
    id VARCHAR(64) PRIMARY KEY,
    livestock_id VARCHAR(64) NOT NULL,
    owner_email VARCHAR(320) NOT NULL,
    estimated_value NUMERIC(14, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'ZAR',
    valuation_date VARCHAR(10) NOT NULL,
    source VARCHAR(180) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_animal_valuations_value CHECK (estimated_value > 0),
    CONSTRAINT ck_animal_valuations_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_animal_valuations_date CHECK (valuation_date ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$'),
    CONSTRAINT fk_animal_valuations_livestock FOREIGN KEY (livestock_id)
        REFERENCES livestock(id) ON DELETE CASCADE
);

CREATE INDEX idx_animal_valuations_livestock_date
    ON animal_valuations (livestock_id, valuation_date DESC, created_at DESC);
CREATE INDEX idx_animal_valuations_owner
    ON animal_valuations (owner_email, livestock_id);

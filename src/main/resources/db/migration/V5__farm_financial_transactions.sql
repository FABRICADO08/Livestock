CREATE TABLE farm_transactions (
    id VARCHAR(64) PRIMARY KEY,
    owner_email VARCHAR(320) NOT NULL,
    transaction_type VARCHAR(10) NOT NULL,
    transaction_date VARCHAR(10) NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'ZAR',
    category VARCHAR(80) NOT NULL,
    description TEXT,
    payment_method VARCHAR(80),
    livestock_id VARCHAR(64),
    supplier VARCHAR(180),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_farm_transactions_type CHECK (transaction_type IN ('INCOME', 'EXPENSE')),
    CONSTRAINT ck_farm_transactions_amount CHECK (amount > 0),
    CONSTRAINT ck_farm_transactions_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_farm_transactions_date CHECK (transaction_date ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$'),
    CONSTRAINT fk_farm_transactions_livestock FOREIGN KEY (livestock_id)
        REFERENCES livestock(id) ON DELETE SET NULL
);

CREATE INDEX idx_farm_transactions_owner_date
    ON farm_transactions (owner_email, transaction_date DESC);
CREATE INDEX idx_farm_transactions_owner_category
    ON farm_transactions (owner_email, category);

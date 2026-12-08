CREATE TABLE medication_products (
    id varchar(64) PRIMARY KEY,
    owner_email varchar(320) NOT NULL,
    product_name varchar(180) NOT NULL,
    batch_number varchar(120),
    quantity numeric(14,3) NOT NULL DEFAULT 0 CHECK (quantity >= 0),
    unit varchar(40) NOT NULL,
    expiry_date varchar(10),
    supplier varchar(180),
    low_stock_threshold numeric(14,3) NOT NULL DEFAULT 0 CHECK (low_stock_threshold >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT medication_products_expiry_format CHECK (
        expiry_date IS NULL OR expiry_date ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$'
    )
);
CREATE INDEX medication_products_owner_name_idx
    ON medication_products (lower(owner_email), lower(product_name));
CREATE INDEX medication_products_expiry_idx
    ON medication_products (expiry_date);

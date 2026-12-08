-- Medication inventory and treatment withdrawal metadata.
CREATE TABLE medication_stock (
  id varchar(64) PRIMARY KEY,
  product_name varchar(180) NOT NULL,
  batch_number varchar(100) NOT NULL,
  quantity double precision NOT NULL CHECK (quantity >= 0),
  unit varchar(32) NOT NULL,
  expiry_date varchar(10) NOT NULL,
  supplier varchar(255),
  low_stock_threshold double precision NOT NULL DEFAULT 0 CHECK (low_stock_threshold >= 0),
  owner_email varchar(320) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX medication_stock_owner_idx ON medication_stock (owner_email);
CREATE INDEX medication_stock_expiry_idx ON medication_stock (expiry_date);

ALTER TABLE health_records
  ADD COLUMN medication_id varchar(64) REFERENCES medication_stock(id) ON DELETE RESTRICT,
  ADD COLUMN medication_name varchar(180),
  ADD COLUMN medication_batch varchar(100),
  ADD COLUMN quantity_used double precision,
  ADD COLUMN quantity_unit varchar(32),
  ADD COLUMN meat_withdrawal_days integer,
  ADD COLUMN milk_withdrawal_days integer,
  ADD COLUMN meat_release_date varchar(10),
  ADD COLUMN milk_release_date varchar(10);
CREATE INDEX health_records_medication_idx ON health_records (medication_id);
CREATE INDEX health_records_meat_release_idx ON health_records (meat_release_date);

ALTER TABLE health_record_audit
  ADD COLUMN medication_id varchar(64),
  ADD COLUMN medication_name varchar(180),
  ADD COLUMN medication_batch varchar(100),
  ADD COLUMN quantity_used double precision,
  ADD COLUMN quantity_unit varchar(32),
  ADD COLUMN meat_withdrawal_days integer,
  ADD COLUMN milk_withdrawal_days integer,
  ADD COLUMN meat_release_date varchar(10),
  ADD COLUMN milk_release_date varchar(10);

ALTER TABLE health_records
  ADD CONSTRAINT health_records_quantity_used_nonnegative
    CHECK (quantity_used IS NULL OR quantity_used >= 0),
  ADD CONSTRAINT health_records_meat_withdrawal_nonnegative
    CHECK (meat_withdrawal_days IS NULL OR meat_withdrawal_days >= 0),
  ADD CONSTRAINT health_records_milk_withdrawal_nonnegative
    CHECK (milk_withdrawal_days IS NULL OR milk_withdrawal_days >= 0);

ALTER TABLE medication_stock ADD COLUMN version integer NOT NULL DEFAULT 0;

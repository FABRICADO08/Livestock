CREATE TABLE medication_treatments (
    id varchar(64) PRIMARY KEY,
    health_record_id varchar(64) NOT NULL UNIQUE REFERENCES health_records(id) ON DELETE RESTRICT,
    product_id varchar(64) NOT NULL REFERENCES medication_products(id) ON DELETE RESTRICT,
    livestock_id varchar(64) NOT NULL REFERENCES livestock(id) ON DELETE CASCADE,
    owner_email varchar(320) NOT NULL,
    quantity_used numeric(14,3) NOT NULL CHECK (quantity_used > 0),
    meat_withdrawal_days integer NOT NULL DEFAULT 0 CHECK (meat_withdrawal_days >= 0),
    milk_withdrawal_days integer NOT NULL DEFAULT 0 CHECK (milk_withdrawal_days >= 0),
    meat_release_date varchar(10) NOT NULL,
    milk_release_date varchar(10) NOT NULL
);
CREATE INDEX medication_treatments_animal_release_idx
    ON medication_treatments (livestock_id, meat_release_date, milk_release_date);
CREATE INDEX medication_treatments_owner_idx
    ON medication_treatments (lower(owner_email));

-- PostgreSQL baseline schema for the Livestock application.
-- IDs remain strings to preserve existing Mongo ObjectId values during import.
-- Fresh installs start with an empty Neon PostgreSQL database; Flyway creates the schema at startup.

CREATE TABLE users (
  id varchar(64) PRIMARY KEY,
  email varchar(320) NOT NULL,
  name varchar(255),
  phone varchar(80),
  google_id varchar(255),
  role varchar(32) NOT NULL DEFAULT 'USER',
  created_at timestamptz,
  last_login timestamptz
);
CREATE UNIQUE INDEX users_email_ci_uq ON users (lower(email));
CREATE INDEX users_google_id_idx ON users (google_id);

CREATE TABLE livestock (
  id varchar(64) PRIMARY KEY,
  species varchar(120), breed varchar(160), age integer, weight double precision,
  health_status varchar(80), gender varchar(32), classification varchar(80),
  date_of_birth varchar(32), acquisition_date varchar(32), production_type varchar(100),
  vaccination_status varchar(100), location varchar(255), color_markings varchar(255),
  dam_id varchar(64), sire_id varchar(64),
  ownership_history jsonb NOT NULL DEFAULT '[]'::jsonb,
  rfid_tag varchar(100), rfid_tag_normalized varchar(100),
  id_tag varchar(120), id_tag_normalized varchar(120), notes text,
  registration_date timestamptz,
  created_by varchar(320), updated_by varchar(320),
  created_by_email varchar(320), updated_by_email varchar(320),
  created_at timestamptz, updated_at timestamptz,
  for_sale boolean DEFAULT true, price double precision,
  status varchar(32) NOT NULL DEFAULT 'ACTIVE',
  photo_urls jsonb NOT NULL DEFAULT '[]'::jsonb,
  CONSTRAINT livestock_dam_not_self_ck CHECK (dam_id IS NULL OR dam_id <> id),
  CONSTRAINT livestock_sire_not_self_ck CHECK (sire_id IS NULL OR sire_id <> id),
  CONSTRAINT livestock_dam_sire_distinct_ck CHECK (dam_id IS NULL OR sire_id IS NULL OR dam_id <> sire_id)
);
CREATE INDEX livestock_status_idx ON livestock (status);
CREATE INDEX livestock_owner_idx ON livestock (lower(created_by_email));
CREATE UNIQUE INDEX livestock_id_tag_normalized_uq ON livestock (id_tag_normalized) WHERE id_tag_normalized IS NOT NULL;
CREATE UNIQUE INDEX livestock_rfid_tag_normalized_uq ON livestock (rfid_tag_normalized) WHERE rfid_tag_normalized IS NOT NULL;
CREATE INDEX livestock_species_breed_idx ON livestock (species, breed);
CREATE INDEX livestock_dam_idx ON livestock (dam_id);
CREATE INDEX livestock_sire_idx ON livestock (sire_id);

CREATE TABLE health_records (
  id varchar(64) PRIMARY KEY, livestock_id varchar(64) NOT NULL REFERENCES livestock(id) ON DELETE CASCADE,
  type varchar(80), record_date varchar(32), vet varchar(255), notes text,
  next_due_date varchar(32), created_by_email varchar(320), created_at timestamptz
);
CREATE INDEX health_records_livestock_idx ON health_records (livestock_id);
CREATE INDEX health_records_due_idx ON health_records (next_due_date);

CREATE TABLE weight_records (
  id varchar(64) PRIMARY KEY, livestock_id varchar(64) NOT NULL REFERENCES livestock(id) ON DELETE CASCADE,
  weight double precision, unit varchar(12) DEFAULT 'kg', weight_kg double precision, measured_at varchar(32),
  notes text, source varchar(120), created_by_email varchar(320), created_at timestamptz,
  updated_by_email varchar(320), updated_at timestamptz, deleted boolean NOT NULL DEFAULT false,
  deleted_by_email varchar(320), deleted_at timestamptz,
  change_history jsonb NOT NULL DEFAULT '[]'::jsonb
);
CREATE INDEX weight_records_livestock_date_idx ON weight_records (livestock_id, measured_at);
CREATE INDEX weight_records_deleted_idx ON weight_records (deleted);

CREATE TABLE purchase_requests (
  id varchar(64) PRIMARY KEY, livestock_id varchar(64), animal_summary varchar(500),
  species varchar(120), breed varchar(160), seller_email varchar(320), seller_name varchar(255),
  buyer_email varchar(320), buyer_name varchar(255), price double precision,
  status varchar(32) NOT NULL DEFAULT 'PENDING', created_at timestamptz, resolved_at timestamptz, resolved_by varchar(255)
);
CREATE INDEX purchase_requests_status_idx ON purchase_requests (status);
CREATE INDEX purchase_requests_buyer_idx ON purchase_requests (lower(buyer_email));
CREATE INDEX purchase_requests_seller_idx ON purchase_requests (lower(seller_email));
CREATE INDEX purchase_requests_animal_status_idx ON purchase_requests (livestock_id, status);

CREATE TABLE notifications (
  id varchar(64) PRIMARY KEY, recipient_email varchar(320) NOT NULL, type varchar(80),
  title varchar(500), message text, link text, read_flag boolean NOT NULL DEFAULT false, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX notifications_recipient_read_idx ON notifications (lower(recipient_email), read_flag);
CREATE INDEX notifications_recipient_created_idx ON notifications (lower(recipient_email), created_at DESC);

CREATE TABLE breeding_records (
  id varchar(64) PRIMARY KEY, livestock_id varchar(64) NOT NULL REFERENCES livestock(id) ON DELETE CASCADE,
  event_type varchar(40) NOT NULL, event_date varchar(32) NOT NULL, expected_birth_date varchar(32),
  sire_id varchar(64), outcome varchar(40), notes text, offspring_ids jsonb NOT NULL DEFAULT '[]'::jsonb,
  created_by_email varchar(320), created_at timestamptz, updated_at timestamptz
);
CREATE INDEX breeding_records_livestock_date_idx ON breeding_records (livestock_id, event_date);
CREATE INDEX breeding_records_due_idx ON breeding_records (event_type, expected_birth_date);

-- Replaces Mongo GridFS for new uploads. Existing GridFS blobs must be imported
-- Animal photos uploaded after the fresh-database cutover are stored in this table.
CREATE TABLE animal_photos (
  id varchar(64) PRIMARY KEY, livestock_id varchar(64) NOT NULL REFERENCES livestock(id) ON DELETE CASCADE,
  content_type varchar(80) NOT NULL, file_name varchar(255), image_data bytea NOT NULL,
  created_by_email varchar(320), created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX animal_photos_livestock_idx ON animal_photos (livestock_id);

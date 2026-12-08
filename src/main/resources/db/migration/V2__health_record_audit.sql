-- Immutable audit snapshots for animal health-record create, update and delete actions.
CREATE TABLE health_record_audit (
  id varchar(64) PRIMARY KEY,
  record_id varchar(64) NOT NULL,
  livestock_id varchar(64) NOT NULL REFERENCES livestock(id) ON DELETE CASCADE,
  action varchar(24) NOT NULL,
  changed_by_email varchar(320) NOT NULL,
  changed_at timestamptz NOT NULL DEFAULT now(),
  record_type varchar(80),
  record_date varchar(32),
  provider varchar(255),
  notes text,
  next_due_date varchar(32)
);
CREATE INDEX health_record_audit_record_changed_idx
  ON health_record_audit (record_id, changed_at DESC);
CREATE INDEX health_record_audit_livestock_changed_idx
  ON health_record_audit (livestock_id, changed_at DESC);

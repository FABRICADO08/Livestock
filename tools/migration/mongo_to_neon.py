#!/usr/bin/env python3
"""Idempotent MongoDB/GridFS -> Neon PostgreSQL importer.

Dry-run is the default. Pass --apply only after taking and verifying a source backup.
The importer never deletes or updates records in MongoDB.
"""
from __future__ import annotations

import argparse
import json
import os
import sys
from datetime import date, datetime, timezone
from decimal import Decimal
from typing import Any

import psycopg
from psycopg import sql
from psycopg.types.json import Jsonb
from pymongo import MongoClient
from bson import ObjectId
from gridfs import GridFS

class ImportPreflightError(Exception):
    def __init__(self, report: dict[str, Any]):
        super().__init__("Import preflight conflicts detected; transaction rolled back")
        self.report = report


COLLECTIONS: dict[str, tuple[str, dict[str, str], set[str]]] = {
    "users": ("users", {
        "id": "_id", "email": "email", "name": "name", "phone": "phone",
        "google_id": "google_id", "role": "role", "created_at": "created_at",
        "last_login": "last_login",
    }, set()),
    "livestock": ("livestock", {
        "id": "_id", "species": "species", "breed": "breed", "age": "age",
        "weight": "weight", "health_status": "health_status", "gender": "gender",
        "classification": "classification", "date_of_birth": "date_of_birth",
        "acquisition_date": "acquisition_date", "production_type": "production_type",
        "vaccination_status": "vaccination_status", "location": "location",
        "color_markings": "color_markings", "dam_id": "dam_id", "sire_id": "sire_id",
        "ownership_history": "ownership_history", "rfid_tag": "rfid_tag",
        "rfid_tag_normalized": "rfid_tag_normalized", "id_tag": "id_tag",
        "id_tag_normalized": "id_tag_normalized", "notes": "notes",
        "registration_date": "registration_date", "created_by": "created_by",
        "updated_by": "updated_by", "created_by_email": "created_by_email",
        "updated_by_email": "updated_by_email", "created_at": "created_at",
        "updated_at": "updated_at", "for_sale": "for_sale", "price": "price",
        "status": "status", "photo_urls": "photo_urls",
    }, {"ownership_history", "photo_urls"}),
    "health_records": ("health_records", {
        "id": "_id", "livestock_id": "livestock_id", "type": "type",
        "record_date": "record_date", "vet": "vet", "notes": "notes",
        "next_due_date": "next_due_date", "created_by_email": "created_by_email",
        "created_at": "created_at",
    }, set()),
    "weight_records": ("weight_records", {
        "id": "_id", "livestock_id": "livestock_id", "weight": "weight",
        "unit": "unit", "weight_kg": "weight_kg", "measured_at": "measured_at",
        "notes": "notes", "source": "source", "created_by_email": "created_by_email",
        "created_at": "created_at", "updated_by_email": "updated_by_email",
        "updated_at": "updated_at", "deleted": "deleted",
        "deleted_by_email": "deleted_by_email", "deleted_at": "deleted_at",
        "change_history": "change_history",
    }, {"change_history"}),
    "purchase_requests": ("purchase_requests", {
        "id": "_id", "livestock_id": "livestock_id", "animal_summary": "animal_summary",
        "species": "species", "breed": "breed", "seller_email": "seller_email",
        "seller_name": "seller_name", "buyer_email": "buyer_email",
        "buyer_name": "buyer_name", "price": "price", "status": "status",
        "created_at": "created_at", "resolved_at": "resolved_at",
        "resolved_by": "resolved_by",
    }, set()),
    "notifications": ("notifications", {
        "id": "_id", "recipient_email": "recipient_email", "type": "type",
        "title": "title", "message": "message", "link": "link",
        "read_flag": "read_flag", "created_at": "created_at",
    }, set()),
    "breeding_records": ("breeding_records", {
        "id": "_id", "livestock_id": "livestock_id", "event_type": "event_type",
        "event_date": "event_date", "expected_birth_date": "expected_birth_date",
        "sire_id": "sire_id", "outcome": "outcome", "notes": "notes",
        "offspring_ids": "offspring_ids", "created_by_email": "created_by_email",
        "created_at": "created_at", "updated_at": "updated_at",
    }, {"offspring_ids"}),
}

def normalize(value: Any) -> Any:
    if isinstance(value, ObjectId):
        return str(value)
    if isinstance(value, datetime):
        return value.replace(tzinfo=timezone.utc) if value.tzinfo is None else value.astimezone(timezone.utc)
    if isinstance(value, date):
        return value.isoformat()
    if isinstance(value, Decimal):
        return float(value)
    if isinstance(value, dict):
        return {str(k): normalize(v) for k, v in value.items()}
    if isinstance(value, (list, tuple)):
        return [normalize(v) for v in value]
    if isinstance(value, bytes):
        return value.hex()
    return value

def map_document(source_name: str, doc: dict[str, Any]) -> dict[str, Any]:
    _, mapping, _ = COLLECTIONS[source_name]
    row = {target: normalize(doc.get(source_field)) for target, source_field in mapping.items()}
    if not row.get("id"):
        raise ValueError(f"{source_name}: encountered a record without _id")
    if source_name == "users":
        row["role"] = row.get("role") or "USER"
    elif source_name == "livestock":
        row["date_of_birth"] = normalize_date_text(doc.get("date_of_birth"))
        row["acquisition_date"] = normalize_date_text(doc.get("acquisition_date"))
        row["ownership_history"] = row.get("ownership_history") or []
        row["photo_urls"] = row.get("photo_urls") or []
        # Recompute these values using the same canonical rule as Livestock setters.
        row["id_tag_normalized"] = normalize_tag(row.get("id_tag"))
        row["rfid_tag_normalized"] = normalize_tag(row.get("rfid_tag"))
        row["status"] = row.get("status") or "ACTIVE"
        if "for_sale" not in doc:
            row["for_sale"] = True
    elif source_name == "health_records":
        row["record_date"] = normalize_date_text(doc.get("record_date"))
        row["next_due_date"] = normalize_date_text(doc.get("next_due_date"))
    elif source_name == "weight_records":
        row["measured_at"] = normalize_date_text(doc.get("measured_at"))
        row["change_history"] = row.get("change_history") or []
        row["unit"] = row.get("unit") or "kg"
        if row["deleted"] is None:
            row["deleted"] = False
    elif source_name == "purchase_requests":
        row["status"] = row.get("status") or "PENDING"
    elif source_name == "breeding_records":
        row["event_date"] = normalize_date_text(doc.get("event_date"))
        row["expected_birth_date"] = normalize_date_text(doc.get("expected_birth_date"))
        row["offspring_ids"] = row.get("offspring_ids") or []
    elif source_name == "notifications":
        if row["read_flag"] is None:
            row["read_flag"] = False
        if row["created_at"] is None:
            row["created_at"] = stable_created_at(doc.get("_id"))
    return row


def stable_created_at(source_id: Any) -> datetime:
    if isinstance(source_id, ObjectId):
        return source_id.generation_time.astimezone(timezone.utc)
    if ObjectId.is_valid(str(source_id)):
        return ObjectId(str(source_id)).generation_time.astimezone(timezone.utc)
    # Deterministic fallback for legacy notifications without a timestamp or ObjectId.
    return datetime(1970, 1, 1, tzinfo=timezone.utc)


def normalize_tag(value: Any) -> str | None:
    if value is None:
        return None
    normalized = str(value).strip().upper()
    return normalized or None


def normalize_date_text(value: Any) -> str | None:
    """Keep date-only domain fields compatible with their VARCHAR API/schema contract."""
    normalized = normalize(value)
    if isinstance(normalized, datetime):
        return normalized.date().isoformat()
    if normalized is None:
        return None
    return str(normalized)


def normalize_email(value: Any) -> str | None:
    if value is None:
        return None
    normalized = str(value).strip().casefold()
    return normalized or None


def photo_id_from_url(url: Any) -> str | None:
    if not isinstance(url, str) or not url.strip():
        return None
    candidate = url.rstrip("/").split("/")[-1]
    return candidate or None

def collect_photo_references(animals: Any) -> tuple[dict[str, str], set[str]]:
    """Return photo -> animal ownership and IDs referenced by multiple animals."""
    owners: dict[str, str] = {}
    ambiguous: set[str] = set()
    for animal in animals:
        animal_id = str(animal["_id"])
        for url in animal.get("photo_urls") or []:
            photo_id = photo_id_from_url(url)
            if not photo_id:
                continue
            previous_owner = owners.get(photo_id)
            if previous_owner and previous_owner != animal_id:
                ambiguous.add(photo_id)
            else:
                owners[photo_id] = animal_id
    return owners, ambiguous


def insert_row(conn: psycopg.Connection, table: str, row: dict[str, Any], json_columns: set[str], apply: bool) -> str:
    """Insert only into configured tables/columns using safely quoted identifiers."""
    columns = list(row)
    values = [
        Jsonb(row[column]) if column in json_columns and row[column] is not None else row[column]
        for column in columns
    ]
    table_id = sql.Identifier(table)
    id_column = sql.Identifier("id")
    existing = conn.execute(
        sql.SQL("SELECT 1 FROM {} WHERE {} = %s").format(table_id, id_column),
        (row["id"],),
    ).fetchone()
    comparable_columns = [column for column in columns if column != "id"]
    predicates = sql.SQL(" AND ").join(
        sql.SQL("{} IS NOT DISTINCT FROM %s").format(sql.Identifier(column))
        for column in comparable_columns
    )
    compare_values = [
        Jsonb(row[column]) if column in json_columns and row[column] is not None else row[column]
        for column in comparable_columns
    ]
    if existing:
        matches = conn.execute(
            sql.SQL("SELECT 1 FROM {} WHERE {} = %s AND {}").format(
                table_id, id_column, predicates
            ),
            [row["id"], *compare_values],
        ).fetchone()
        return "existing" if matches else "conflict"
    if not apply:
        return "inserted"
    quoted_columns = sql.SQL(", ").join(sql.Identifier(column) for column in columns)
    placeholders = sql.SQL(", ").join(sql.Placeholder() for _ in columns)
    statement = sql.SQL(
        "INSERT INTO {} ({}) VALUES ({}) ON CONFLICT ({}) DO NOTHING"
    ).format(table_id, quoted_columns, placeholders, id_column)
    inserted = conn.execute(statement, values).rowcount == 1
    if inserted:
        return "inserted"
    # A concurrent importer may have inserted this ID between preflight and insert.
    matches = conn.execute(
        sql.SQL("SELECT 1 FROM {} WHERE {} = %s AND {}").format(
            table_id, id_column, predicates
        ),
        [row["id"], *compare_values],
    ).fetchone()
    return "existing" if matches else "conflict"

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="write to PostgreSQL; otherwise perform a dry run")
    parser.add_argument("--batch-size", type=int, default=250)
    args = parser.parse_args()
    mongo_uri = os.getenv("MONGO_MIGRATION_URI")
    mongo_db_name = os.getenv("MONGO_MIGRATION_DATABASE")
    pg_dsn = os.getenv("NEON_DATABASE_URL")
    if not mongo_uri or not mongo_db_name or not pg_dsn:
        parser.error("Set MONGO_MIGRATION_URI, MONGO_MIGRATION_DATABASE and NEON_DATABASE_URL in the environment")
    if args.batch_size < 1:
        parser.error("--batch-size must be positive")

    mongo = MongoClient(mongo_uri, serverSelectionTimeoutMS=10000)
    source = mongo[mongo_db_name]
    # Fail fast before touching the target if either endpoint is unreachable.
    mongo.admin.command("ping")
    counts: dict[str, dict[str, int]] = {}
    source_livestock_ids = {
        str(doc["_id"]) for doc in source["livestock"].find({}, {"_id": 1})
    }
    seen_id_tags: dict[str, str] = {}
    seen_rfid_tags: dict[str, str] = {}
    seen_user_emails: dict[str, str] = {}
    with psycopg.connect(pg_dsn, sslmode="require") as conn:
        with conn.transaction():
            for source_name, (table, mapping, json_columns) in COLLECTIONS.items():
                read = inserted = existing = conflicts = 0
                for doc in source[source_name].find({}).batch_size(args.batch_size):
                    read += 1
                    row = map_document(source_name, doc)
                    if source_name == "notifications" and not normalize_email(row.get("recipient_email")):
                        raise RuntimeError(
                            f"Notification record {row['id']!r} has no recipient_email; resolve before importing"
                        )
                    if source_name == "users":
                        normalized_email = normalize_email(row.get("email"))
                        if not normalized_email:
                            raise RuntimeError(f"User record {row['id']!r} has no email; resolve before importing")
                        if normalized_email in seen_user_emails and seen_user_emails[normalized_email] != row["id"]:
                            raise RuntimeError(
                                f"Case-insensitive duplicate user email exists on source records "
                                f"{seen_user_emails[normalized_email]!r} and {row['id']!r}; resolve before importing"
                            )
                        seen_user_emails[normalized_email] = row["id"]
                        target_user = conn.execute(
                            "SELECT id FROM users WHERE lower(email) = %s", (normalized_email,)
                        ).fetchone()
                        if target_user and target_user[0] != row["id"]:
                            raise RuntimeError(
                                f"Neon already contains a user with a matching case-insensitive email "
                                f"under a different ID ({target_user[0]!r}); resolve before importing"
                            )
                    if source_name == "livestock":
                        for parent_field in ("dam_id", "sire_id"):
                            parent_id = row.get(parent_field)
                            if parent_id and parent_id not in source_livestock_ids:
                                raise RuntimeError(
                                    f"Livestock record {row['id']!r} references missing {parent_field} "
                                    f"{parent_id!r}; resolve source integrity before importing"
                                )
                        for field, seen, label in (
                            ("id_tag_normalized", seen_id_tags, "ID"),
                            ("rfid_tag_normalized", seen_rfid_tags, "RFID"),
                        ):
                            tag = row.get(field)
                            if tag and tag in seen and seen[tag] != row["id"]:
                                raise RuntimeError(
                                    f"Duplicate normalized {label} tag {tag!r} on source records "
                                    f"{seen[tag]!r} and {row['id']!r}; resolve before importing"
                                )
                            if tag:
                                seen[tag] = row["id"]
                                target_match = conn.execute(
                                    sql.SQL("SELECT id FROM livestock WHERE {} = %s").format(
                                        sql.Identifier(field)
                                    ),
                                    (tag,),
                                ).fetchone()
                                if target_match and target_match[0] != row["id"]:
                                    raise RuntimeError(
                                        f"Neon already has normalized {label} tag {tag!r} on livestock "
                                        f"{target_match[0]!r}; source record {row['id']!r} cannot be imported"
                                    )
                    if source_name in {"health_records", "weight_records", "breeding_records"}:
                        animal_id = row.get("livestock_id")
                        if not animal_id or animal_id not in source_livestock_ids:
                            raise RuntimeError(
                                f"{source_name} record {row['id']!r} references missing livestock_id "
                                f"{animal_id!r}; resolve source integrity before importing"
                            )
                    state = insert_row(conn, table, row, json_columns, args.apply)
                    if state == "inserted":
                        inserted += 1
                    elif state == "existing":
                        existing += 1
                    else:
                        conflicts += 1
                counts[source_name] = {
                    "source": read, "inserted": inserted, "already_present": existing,
                    "conflicting_existing_ids": conflicts,
                    "reconciled": inserted + existing == read and conflicts == 0
                }

            livestock_photo_refs, ambiguous_photo_refs = collect_photo_references(
                source["livestock"].find({}, {"_id": 1, "photo_urls": 1})
            )

            # Detect broken photo URLs before importing: every referenced GridFS ID
            # must exist, and one blob must not be assigned to multiple animals.
            gridfs_ids = {str(item["_id"]) for item in source["fs.files"].find({}, {"_id": 1})}
            missing_photo_refs = len(set(livestock_photo_refs) - gridfs_ids)
            photo_read = photo_imported = photo_existing = photo_orphaned = photo_conflicts = 0
            photo_conflicts += len(ambiguous_photo_refs)
            fs = GridFS(source)
            for file_doc in source["fs.files"].find({}).batch_size(args.batch_size):
                photo_read += 1
                photo_id = str(file_doc["_id"])
                animal_id = livestock_photo_refs.get(photo_id)
                if not animal_id:
                    photo_orphaned += 1
                    continue
                grid_file = fs.get(file_doc["_id"])
                data = grid_file.read()
                metadata = file_doc.get("metadata") or {}
                content_type = (file_doc.get("contentType") or metadata.get("contentType")
                                or metadata.get("content_type") or metadata.get("_contentType"))
                if not content_type:
                    raise RuntimeError(f"GridFS photo {photo_id} has no stored content type; resolve before import")
                if args.apply:
                    photo_cursor = conn.execute(
                        """INSERT INTO animal_photos
                           (id, livestock_id, content_type, file_name, image_data, created_by_email, created_at)
                           VALUES (%s, %s, %s, %s, %s, %s, %s)
                           ON CONFLICT (id) DO NOTHING""",
                        (photo_id, animal_id, content_type, file_doc.get("filename") or "livestock-photo",
                         data, metadata.get("created_by_email"), normalize(file_doc.get("uploadDate"))),
                    )
                    if photo_cursor.rowcount == 1:
                        photo_imported += 1
                    else:
                        same_photo = conn.execute(
                            """SELECT 1 FROM animal_photos
                               WHERE id = %s AND livestock_id = %s AND content_type = %s
                                 AND file_name = %s AND image_data = %s
                                 AND created_by_email IS NOT DISTINCT FROM %s
                                 AND created_at IS NOT DISTINCT FROM %s""",
                            (photo_id, animal_id, content_type, file_doc.get("filename") or "livestock-photo",
                             data, metadata.get("created_by_email"), normalize(file_doc.get("uploadDate"))),
                        ).fetchone()
                        if same_photo:
                            photo_existing += 1
                        else:
                            photo_conflicts += 1
                else:
                    same_photo = conn.execute(
                        """SELECT 1 FROM animal_photos
                           WHERE id = %s AND livestock_id = %s AND content_type = %s
                             AND file_name = %s AND image_data = %s
                             AND created_by_email IS NOT DISTINCT FROM %s
                             AND created_at IS NOT DISTINCT FROM %s""",
                        (photo_id, animal_id, content_type, file_doc.get("filename") or "livestock-photo",
                         data, metadata.get("created_by_email"), normalize(file_doc.get("uploadDate"))),
                    ).fetchone()
                    if same_photo:
                        photo_existing += 1
                    else:
                        other = conn.execute("SELECT 1 FROM animal_photos WHERE id = %s", (photo_id,)).fetchone()
                        if other:
                            photo_conflicts += 1
                        else:
                            photo_imported += 1
            counts["gridfs_photos"] = {
                "source": photo_read, "inserted_or_missing": photo_imported,
                "already_present": photo_existing, "conflicting_existing_ids": photo_conflicts,
                "orphaned": photo_orphaned,
                "missing_referenced_files": missing_photo_refs,
                "ambiguous_multi_animal_references": len(ambiguous_photo_refs),
                "reconciled": photo_imported + photo_existing == photo_read and photo_conflicts == 0
                              and photo_orphaned == 0 and missing_photo_refs == 0
                              and len(ambiguous_photo_refs) == 0
            }
            if args.apply and any(
                value.get("orphaned", 0) or value.get("conflicting_existing_ids", 0)
                or value.get("missing_referenced_files", 0)
                or value.get("ambiguous_multi_animal_references", 0)
                for value in counts.values()
            ):
                raise ImportPreflightError({
                    "mode": "APPLY_ABORTED_ROLLED_BACK",
                    "note": "Counts below are attempted inserts; the PostgreSQL transaction was rolled back.",
                    "collections": counts,
                })
    mongo.close()
    print(json.dumps({"mode": "APPLY" if args.apply else "DRY_RUN", "collections": counts}, indent=2))
    if any(v.get("orphaned", 0) or v.get("conflicting_existing_ids", 0)
           or v.get("missing_referenced_files", 0)
           or v.get("ambiguous_multi_animal_references", 0)
           for v in counts.values()):
        return 2
    return 0

if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except ImportPreflightError as exc:
        print(json.dumps(exc.report, indent=2), file=sys.stderr)
        raise SystemExit(2)
    except Exception as exc:
        print(f"Migration failed: {exc}", file=sys.stderr)
        raise

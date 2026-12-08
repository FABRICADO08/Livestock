from datetime import datetime, timezone
from bson import ObjectId

from tools.migration.mongo_to_neon import (
    COLLECTIONS,
    map_document,
    normalize,
    normalize_tag,
    normalize_email,
    stable_created_at,
    photo_id_from_url,
    collect_photo_references,
    normalize_date_text,
)


def test_all_seven_mongo_collections_have_target_tables():
    assert set(COLLECTIONS) == {
        "users", "livestock", "health_records", "weight_records",
        "purchase_requests", "notifications", "breeding_records",
    }
    assert {target for target, _, _ in COLLECTIONS.values()} == {
        "users", "livestock", "health_records", "weight_records",
        "purchase_requests", "notifications", "breeding_records",
    }


def test_object_ids_are_preserved_as_string_ids():
    source_id = ObjectId("64b64c0f1a2b3c4d5e6f7890")
    row = map_document("users", {"_id": source_id, "email": "farmer@example.com"})
    assert row["id"] == "64b64c0f1a2b3c4d5e6f7890"


def test_livestock_normalized_tags_are_backfilled_when_missing():
    row = map_document("livestock", {
        "_id": "animal-1", "id_tag": "  ab-123 ", "rfid_tag": "00:ff:aa",
    })
    assert row["id_tag_normalized"] == "AB-123"
    assert row["rfid_tag_normalized"] == "00:FF:AA"
    assert row["ownership_history"] == []
    assert row["photo_urls"] == []


def test_normalized_tags_are_recomputed_from_canonical_source_tags():
    row = map_document("livestock", {
        "_id": "animal-1", "id_tag": "ab-123", "id_tag_normalized": "LEGACY-NORMALIZED",
    })
    assert row["id_tag_normalized"] == "AB-123"


def test_weight_and_breeding_json_defaults_are_arrays():
    weight = map_document("weight_records", {"_id": "w-1", "livestock_id": "a-1"})
    breeding = map_document("breeding_records", {"_id": "b-1", "livestock_id": "a-1"})
    assert weight["change_history"] == []
    assert weight["deleted"] is False
    assert breeding["offspring_ids"] == []


def test_notification_read_flag_defaults_to_false():
    row = map_document("notifications", {"_id": "n-1", "recipient_email": "farmer@example.com"})
    assert row["read_flag"] is False


def test_normalize_datetime_uses_utc_without_losing_instants():
    naive = datetime(2026, 12, 7, 10, 0, 0)
    aware = datetime(2026, 12, 7, 12, 0, 0, tzinfo=timezone.utc)
    assert normalize(naive).tzinfo == timezone.utc
    assert normalize(aware) == aware


def test_tag_normalization_handles_blank_values():
    assert normalize_tag(" ab 12 ") == "AB 12"
    assert normalize_tag("  ") is None
    assert normalize_tag(None) is None


def test_photo_id_is_extracted_only_from_nonempty_urls():
    assert photo_id_from_url("/api/livestock/photos/abc123") == "abc123"
    assert photo_id_from_url("https://example.test/p/abc123/") == "abc123"
    assert photo_id_from_url(None) is None
    assert photo_id_from_url("/") is None

def test_importer_applies_database_required_defaults_for_legacy_rows():
    user = map_document("users", {"_id": "user-1", "email": "u@example.com"})
    animal = map_document("livestock", {"_id": "animal-1"})
    purchase = map_document("purchase_requests", {"_id": "purchase-1"})
    weight = map_document("weight_records", {"_id": "weight-1", "livestock_id": "animal-1"})
    assert user["role"] == "USER"
    assert animal["status"] == "ACTIVE"
    assert animal["for_sale"] is True
    assert purchase["status"] == "PENDING"
    assert weight["unit"] == "kg"


def test_notification_timestamp_fallback_is_stable_for_object_ids():
    source_id = ObjectId("64b64c0f1a2b3c4d5e6f7890")
    first = stable_created_at(source_id)
    second = stable_created_at(str(source_id))
    assert first == second
    assert first == source_id.generation_time


def test_email_normalization_matches_case_insensitive_unique_index():
    assert normalize_email("  Farmer@Example.com ") == "farmer@example.com"
    assert normalize_email("   ") is None
    assert normalize_email(None) is None



def test_photo_references_detect_missing_gridfs_ids_and_multiple_animal_owners():
    owners, ambiguous = collect_photo_references([
        {"_id": "animal-1", "photo_urls": ["/api/photos/photo-1", "/api/photos/missing"]},
        {"_id": "animal-2", "photo_urls": ["/api/photos/photo-1"]},
        {"_id": "animal-3", "photo_urls": ["/api/photos/photo-3"]},
    ])
    assert owners == {"photo-1": "animal-1", "missing": "animal-1", "photo-3": "animal-3"}
    assert ambiguous == {"photo-1"}


def test_photo_reference_collection_ignores_empty_and_invalid_urls():
    owners, ambiguous = collect_photo_references([
        {"_id": "animal-1", "photo_urls": [None, "", "///"]},
    ])
    assert owners == {}
    assert ambiguous == set()



def test_date_only_fields_convert_bson_datetimes_to_iso_dates():
    value = datetime(2026, 12, 7, 23, 30, tzinfo=timezone.utc)
    assert normalize_date_text(value) == "2026-12-07"
    assert normalize_date_text("2026-12-07") == "2026-12-07"
    assert normalize_date_text(None) is None


def test_mapped_domain_date_fields_match_varchar_schema():
    value = datetime(2026, 12, 7, 12, 0, tzinfo=timezone.utc)
    animal = map_document("livestock", {
        "_id": "a-1", "date_of_birth": value, "acquisition_date": value,
    })
    health = map_document("health_records", {
        "_id": "h-1", "record_date": value, "next_due_date": value,
    })
    weight = map_document("weight_records", {
        "_id": "w-1", "measured_at": value,
    })
    breeding = map_document("breeding_records", {
        "_id": "b-1", "event_date": value, "expected_birth_date": value,
    })
    assert animal["date_of_birth"] == "2026-12-07"
    assert animal["acquisition_date"] == "2026-12-07"
    assert health["record_date"] == "2026-12-07"
    assert health["next_due_date"] == "2026-12-07"
    assert weight["measured_at"] == "2026-12-07"
    assert breeding["event_date"] == "2026-12-07"
    assert breeding["expected_birth_date"] == "2026-12-07"

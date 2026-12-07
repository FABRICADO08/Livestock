from datetime import datetime, timezone
from bson import ObjectId

from tools.migration.mongo_to_neon import (
    COLLECTIONS,
    map_document,
    normalize,
    normalize_tag,
    photo_id_from_url,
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


def test_existing_normalized_tag_is_not_overwritten():
    row = map_document("livestock", {
        "_id": "animal-1", "id_tag": "ab-123", "id_tag_normalized": "LEGACY-NORMALIZED",
    })
    assert row["id_tag_normalized"] == "LEGACY-NORMALIZED"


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

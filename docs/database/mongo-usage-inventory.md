# MongoDB removal inventory and PostgreSQL conversion map

Status: inventory verified against `platform/neon-postgresql-migration` on 2026-12-07. This document is an implementation checklist, not a claim that the application has been migrated.

## Runtime persistence inventory

| Mongo collection | Current model | PostgreSQL table | Special data / behavior |
|---|---|---|---|
| `users` | `User` | `users` | Case-insensitive email lookup; Google identity; role and login timestamps |
| `livestock` | `Livestock` | `livestock` | JSON ownership history and photo URL list; normalized unique ID/RFID tags; dam/sire links; lifecycle status |
| `health_records` | `HealthRecord` | `health_records` | Animal ownership relation; date strings are currently API-compatible YYYY-MM-DD values |
| `weight_records` | `WeightRecord` | `weight_records` | Soft deletion and JSON change history must be preserved |
| `purchase_requests` | `PurchaseRequest` | `purchase_requests` | Snapshot fields, buyer/seller authorization, pending-state transitions |
| `notifications` | `Notification` | `notifications` | Recipient/read/date queries and duplicate reminder suppression |
| `breeding_records` | `BreedingRecord` | `breeding_records` | Event history, expected-birth reminders and offspring ID list |
| GridFS | `PhotoController` | `animal_photos` | Binary bytes, MIME type, original API URL and animal ownership checks |

## Mongo-specific runtime references found

- `IndexInitializer`: MongoTemplate collection scans, normalized-tag backfill, and Mongo index creation. Replace with Flyway DDL and a one-time SQL normalization/backfill migration. Do not silently swallow unique-index conflicts; preflight and report duplicate normalized tags.
- `NotificationSupport`: MongoTemplate existence queries suppress duplicate unread vaccination and breeding reminders. Replace with indexed JPA repository existence methods or a database-enforced idempotency key. Keep notification creation best-effort as currently implemented.
- `WeightRecordController`: MongoTemplate queries must become repository methods/specifications while preserving soft-delete filtering, date sorting, and audit history.
- `PurchaseController`: MongoTemplate user lookups and purchase-related queries must use repositories; preserve case-insensitive email matching and seller/admin authorization.
- `LivestockController`: MongoTemplate query paths and GridFS photo dependencies must be replaced; preserve marketplace filtering, ownership filtering, and lifecycle behavior.
- `UserDisplayNameSupport`: replace regex lookup with `UserRepository.findByEmailIgnoreCase`.
- `PhotoController`: replace GridFsTemplate/GridFSFile/ObjectId with `animal_photos` repository/service; preserve upload validation (5 MB, JPEG/PNG/WebP/GIF), five-photo limit, authenticated download, buyer marketplace visibility, and delete authorization.
- Mongo-backed controller tests must be converted to PostgreSQL integration tests. Mockito tests should mock JPA repositories rather than MongoTemplate/GridFsTemplate.

## API compatibility rules

1. Keep string identifiers so legacy Mongo ObjectId text values can be retained exactly.
2. Keep existing snake_case JSON property names and response shapes. JPA column naming must not accidentally change Jackson serialization.
3. Preserve all existing role and ownership checks; database conversion must not weaken authorization.
4. Preserve weight soft-delete and change-history behavior.
5. Preserve animal photo URLs in the form `/api/livestock/photos/{id}`; existing GridFS IDs should map deterministically to photo row IDs where valid.
6. Preserve normalized ID/RFID uniqueness, but run duplicate detection before adding unique indexes to imported data.
7. Preserve notification reminder deduplication under concurrent requests; a simple read-then-insert is not sufficient without a uniqueness/idempotency strategy.

## Safe implementation sequence

- [x] Inspect current Maven dependencies and confirm Spring Data MongoDB is still active.
- [x] Inventory the seven persisted models, repositories, MongoTemplate call sites, GridFS, and current Mongo configuration.
- [x] Add a baseline PostgreSQL schema for the seven collections and photo bytes.
- [ ] Convert model annotations and mappings to JPA entities without changing API JSON contracts.
- [ ] Convert repository interfaces and custom queries to Spring Data JPA.
- [ ] Replace every MongoTemplate call and remove Mongo-specific startup index creation.
- [ ] Replace GridFS reads/writes/deletes with PostgreSQL photo storage.
- [ ] Add Flyway and PostgreSQL runtime configuration only after the application no longer requires Mongo beans.
- [ ] Add a repeatable, idempotent importer for all seven collections and GridFS, with dry-run and per-collection reconciliation.
- [ ] Run backend and container builds plus PostgreSQL-backed integration tests.
- [ ] Verify Neon connection, backup, restore, import counts, and photo access before any production cutover.

## Current configuration finding

`src/main/resources/application.yml` still configures `spring.data.mongodb.uri` from `MONGO_URI`. `pom.xml` still declares `spring-boot-starter-data-mongodb`. No Neon credentials are present in source. Do not add a production JDBC URL or switch the deployment until the JPA conversion and data reconciliation are complete.

## Cutover gate

Production cutover is blocked until (a) the source database backup is verified, (b) all collection and GridFS imports reconcile, (c) the application runs with MongoDB unavailable, (d) PostgreSQL integration tests pass, and (e) rollback steps have been exercised. An empty Neon database is not evidence that migration is complete.

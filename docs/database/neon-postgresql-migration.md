# Neon PostgreSQL migration plan

## Current persistence baseline

The application is currently MongoDB-backed. The repository uses Spring Data MongoDB repositories and `MongoTemplate` directly in controllers/support classes. Changing the database provider to Neon does not automatically change the application's persistence engine.

Mongo-backed aggregates identified in the application:

| Aggregate | Current model | Current repository | PostgreSQL target |
|---|---|---|---|
| Users | `User` | `UserRepository` | `users` |
| Livestock | `Livestock` | `LivestockRepository` | `livestock` |
| Health records | `HealthRecord` | `HealthRecordRepository` | `health_records` |
| Weight records | `WeightRecord` | `WeightRecordRepository` | `weight_records` |
| Purchase requests | `PurchaseRequest` | `PurchaseRequestRepository` | `purchase_requests` |
| Notifications | `Notification` | `NotificationRepository` | `notifications` |
| Breeding records | `BreedingRecord` | `BreedingRecordRepository` | `breeding_records` |

Mongo-specific access also exists outside repository interfaces:
- `IndexInitializer` scans and normalizes existing livestock records, then creates indexes with `MongoTemplate`.
- `NotificationSupport` uses `MongoTemplate.exists` for duplicate unread vaccination and breeding reminder checks.
- `WeightRecordController`, `PurchaseController`, `LivestockController`, and `UserDisplayNameSupport` use MongoTemplate queries or helper methods.
- Existing models use Mongo `@Document`, `@Field`, `@Indexed`, and `@Id` annotations.
- `PhotoController` and `LivestockController` also depend on Mongo GridFS for image binaries. The PostgreSQL schema introduces `animal_photos` (`bytea`) as the initial self-contained replacement; existing GridFS files need a separate verified import and their IDs/URLs must remain resolvable.

## Neon runtime configuration

The application must receive a PostgreSQL JDBC URL and credentials from the deployment environment. Keep secrets out of source control.

Expected environment variables:
- `NEON_DATABASE_URL`: JDBC URL in the form `jdbc:postgresql://<host>/<database>?sslmode=require`.
- `NEON_DATABASE_USERNAME`
- `NEON_DATABASE_PASSWORD`

The deployed Neon connection string may be supplied as a single `DATABASE_URL` if the hosting platform provides it, but the application configuration must normalize it to a JDBC URL and never log credentials. Prefer Neon's pooled connection endpoint for normal application traffic and its direct endpoint for schema administration/migration operations.

## Migration sequencing

1. Inventory every Mongo model, repository, `MongoTemplate` query, and Mongo index.
2. Define relational tables and stable primary keys. Preserve externally visible string IDs so mobile/web clients do not need to change.
3. Use JSONB only for genuinely variable nested structures such as livestock ownership history, photo URL lists, and weight change history; keep searchable/relational attributes as typed columns. Store photo binary content in `animal_photos` unless a separately approved object-storage target is introduced.
4. Create versioned Flyway migrations with explicit constraints and indexes. Do not rely on Hibernate schema generation in production.
5. Convert models/repositories and all MongoTemplate call sites together. Keep API JSON field names unchanged.
6. Add PostgreSQL integration tests for uniqueness, filtering, ownership scoping, notification deduplication, transactions, and all existing API behavior.
7. Build a separate Mongo-to-PostgreSQL import tool. It must be dry-run capable, idempotent, preserve IDs and timestamps, report per-table source/import/rejected counts, and stop on unexpected loss or key collisions.
8. Back up MongoDB, import into Neon, reconcile counts and critical relationships, run smoke tests, then switch deployment environment variables.
9. Retain the Mongo backup and documented rollback path until production verification is complete.

## Safety requirements

- Never commit Neon URLs containing credentials, usernames, passwords, or API keys.
- Never point production at an empty Neon database before the import is reconciled.
- Do not drop or mutate the Mongo source during import.
- Do not use `ddl-auto=create` or `create-drop` in production.
- A failed migration must leave the source database untouched and provide a clear report of records that were not imported.
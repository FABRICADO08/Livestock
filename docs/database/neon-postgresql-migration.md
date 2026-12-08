# Neon PostgreSQL fresh-database setup

## Deployment decision

Livestock uses Neon PostgreSQL as its only application persistence store. The new Neon database will start **empty**. The old MongoDB database and its GridFS photos are not being migrated. Do not run the legacy Mongo-to-Neon importer for this deployment.

## Runtime configuration

Configure these values in the Render service environment:

- `NEON_JDBC_URL`: `jdbc:postgresql://<host>/<database>?sslmode=require`
- `NEON_DATABASE_USERNAME`
- `NEON_DATABASE_PASSWORD`
- `NEON_DB_POOL_MAX_SIZE`, `NEON_DB_POOL_MIN_IDLE`, `NEON_DB_CONNECTION_TIMEOUT_MS` (optional Hikari settings)
- `NEON_FLYWAY_ENABLED` (defaults to true)

Use Neon's pooled endpoint for application traffic. Keep secrets in the Render secret environment settings and never commit or paste them into chat.

## Schema and persistence

The application uses Spring Data JPA and PostgreSQL. Flyway owns the schema and Hibernate validates the entity mappings at startup. The first application startup on the empty Neon database applies the checked-in versioned migrations.

| Aggregate | JPA model | Repository | PostgreSQL table |
|---|---|---|---|
| Users | `User` | `UserRepository` | `users` |
| Livestock | `Livestock` | `LivestockRepository` | `livestock` |
| Health records | `HealthRecord` | `HealthRecordRepository` | `health_records` |
| Health record audit | `HealthRecordAudit` | `HealthRecordAuditRepository` | `health_record_audit` |
| Medication stock | `MedicationStock` | `MedicationStockRepository` | `medication_stock` |
| Weight records | `WeightRecord` | `WeightRecordRepository` | `weight_records` |
| Purchase requests | `PurchaseRequest` | `PurchaseRequestRepository` | `purchase_requests` |
| Notifications | `Notification` | `NotificationRepository` | `notifications` |
| Breeding records | `BreedingRecord` | `BreedingRecordRepository` | `breeding_records` |
| Animal photos | `AnimalPhotoEntity` | `AnimalPhotoJpaRepository` | `animal_photos` |

Animal photos uploaded after cutover are stored in PostgreSQL `bytea`. JSONB is used for nested ownership and pedigree data. Date audit fields use a UTC converter to PostgreSQL `timestamptz`.

## Verification checklist

1. Confirm the Render environment contains `NEON_JDBC_URL`, `NEON_DATABASE_USERNAME`, and `NEON_DATABASE_PASSWORD`.
2. Confirm the JDBC URL requires TLS with `sslmode=require`.
3. Deploy `main`; Flyway should create the schema on first startup.
4. Confirm startup logs show Flyway completed and Hibernate validation passed.
5. Confirm `/actuator/health` returns HTTP 200.
6. Sign in and exercise animal, photo, health, breeding, and purchase workflows from web.
7. Repeat those workflows from Android and confirm both clients see the same records.
8. Confirm a web-created record is visible in Android and an Android-created record is visible in web.

## Legacy importer (not used for this deployment)

The Python importer under `tools/migration/` is retained for reference only. It is not required to deploy or initialize the new database. Do not configure MongoDB migration credentials or run the importer unless a separate, explicit data-migration decision is made in the future.

No MongoDB source or Neon database was contacted by the repository changes themselves, and no historical data was modified.

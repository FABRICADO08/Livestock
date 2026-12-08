# Neon PostgreSQL migration plan

## Current implementation status

The Neon migration branch now contains a JPA-only Spring Boot persistence runtime. The seven application domain models are JPA entities and the seven primary repositories extend Spring Data JPA. Flyway owns the schema; Hibernate validates it. The Java application no longer contains Spring Data MongoDB, MongoTemplate, MongoRepository, Mongo annotations, GridFS, BSON ObjectId, or Mongo-specific startup code.

The production/default branch has not been switched or deployed yet. This branch must not be merged into production until the actual Neon environment is verified and existing data has been imported/reconciled.

| Aggregate | JPA model | Repository | PostgreSQL table |
|---|---|---|---|
| Users | `User` | `UserRepository` | `users` |
| Livestock | `Livestock` | `LivestockRepository` | `livestock` |
| Health records | `HealthRecord` | `HealthRecordRepository` | `health_records` |
| Weight records | `WeightRecord` | `WeightRecordRepository` | `weight_records` |
| Purchase requests | `PurchaseRequest` | `PurchaseRequestRepository` | `purchase_requests` |
| Notifications | `Notification` | `NotificationRepository` | `notifications` |
| Breeding records | `BreedingRecord` | `BreedingRecordRepository` | `breeding_records` |
| Animal photos | `AnimalPhotoEntity` | `AnimalPhotoJpaRepository` | `animal_photos` |

The photo API uses PostgreSQL `bytea` storage. Domain IDs remain strings to preserve imported Mongo ObjectId text values. JSONB is limited to variable nested structures; date audit fields use a UTC converter to PostgreSQL `timestamptz`.

## Neon runtime configuration

The application requires a PostgreSQL JDBC URL and credentials from the deployment environment. Keep secrets out of source control.

Expected environment variables:
- `NEON_JDBC_URL`: JDBC URL in the form `jdbc:postgresql://<host>/<database>?sslmode=require`.
- `NEON_DATABASE_USERNAME`
- `NEON_DATABASE_PASSWORD`
- `NEON_DB_POOL_MAX_SIZE`, `NEON_DB_POOL_MIN_IDLE`, and `NEON_DB_CONNECTION_TIMEOUT_MS` (optional Hikari tuning)
- `NEON_FLYWAY_ENABLED` (defaults to true)

Use Neon's pooled endpoint for application traffic and the direct endpoint for migration/administration where appropriate. The application does not silently fall back to a local database. A real Neon connection and deployed health check still need verification using the user's secret store.

## Migration and verification completed in code

1. Inventory of all seven original Mongo collections, query sites, and GridFS photo behavior.
2. PostgreSQL schema and indexes defined in `src/main/resources/db/migration/V1__initial_postgresql_schema.sql`.
3. JPA entities/repositories, repository-backed controller queries, JSONB mappings, timestamp conversion, and PostgreSQL photo storage implemented.
4. Spring Data MongoDB runtime dependency, Mongo annotations, MongoTemplate/GridFS application classes, Mongo configuration, and Mongo startup index initializer removed.
5. Flyway enabled with Hibernate `ddl-auto: validate`.
6. PostgreSQL Testcontainers integration test verifies clean-schema Flyway migration, all seven aggregates, JSONB values, photo bytes, repository lookups, authenticated livestock HTTP access, and unauthenticated rejection.
7. Maven tests, PostgreSQL integration tests, production container build, migration-tool tests, and CodeQL passed on the latest verified code revision.

## Mongo-to-PostgreSQL data importer

A repeatable Python importer lives in `tools/migration/mongo_to_neon.py`. It is the only part of the repository that still uses PyMongo, BSON ObjectId and GridFS, because it reads the legacy source database. These dependencies are not part of the Spring Boot runtime.

The importer covers all seven collections and GridFS photo bytes. It preserves string IDs, converts BSON dates/IDs, recomputes normalized livestock tags, applies deterministic defaults for legacy rows, checks animal references and pedigree parents, preflights case-insensitive duplicate user emails and normalized livestock tags against source and target, and compares existing records and photo bytes/metadata without overwriting conflicts. It is dry-run by default.

Install the pinned dependencies:

```bash
python -m pip install -r tools/migration/requirements.txt
```

Set these variables in a secure shell or secret store (never commit them):

- `MONGO_MIGRATION_URI`: source MongoDB connection string
- `MONGO_MIGRATION_DATABASE`: source database name
- `NEON_DATABASE_URL`: PostgreSQL/libpq connection string for psycopg, for example `postgresql://user:password@host/db?sslmode=require` (not a JDBC URL)

The Flyway schema must exist before import. First run a dry-run:

```bash
python tools/migration/mongo_to_neon.py
```

Review source, inserted, already-present, conflicting-ID, reconciliation, orphan-photo and photo-conflict counts. Only after a verified MongoDB backup and dry-run review, run:

```bash
python tools/migration/mongo_to_neon.py --apply
```

The importer never deletes from MongoDB. It does not perform production cutover.

## Neon schema setup workflow

Before running the data importer, use the manually triggered `.github/workflows/neon-schema-migration.yml` workflow. It runs `NeonSchemaMigrationTest`, which applies the checked-in Flyway migrations to the configured Neon database and verifies the active connection is TLS-encrypted and the expected tables exist. This is an explicit schema operation; it does not deploy the application or import records. Review the target database/branch before triggering it.

The separate `.github/workflows/neon-connection-smoke.yml` workflow is read-only and checks TLS/schema after migration.

## Remaining production gates

- Confirm whether the Neon database is empty or whether data was migrated separately.
- Add Neon connection values to the GitHub Actions and Render secret stores; do not paste credentials into source or chat.
- Run the Neon Schema Migration workflow against the intended Neon database and confirm the Flyway migration succeeds.
- Take and verify a MongoDB backup.
- Run the importer dry-run, resolve duplicate tags/orphan photos/conflicting rows, apply the import, and reconcile every collection and photo.
- Deploy the JPA branch to a non-production slot with the Neon secrets and verify connection/health, photo URLs, authorization, and core workflows.
- Exercise rollback while the source backup is retained.
- Only then merge/deploy to production and retire the Mongo source.

No actual MongoDB or Neon instance has been contacted by this migration work. No source or target data has been modified.

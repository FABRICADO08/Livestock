# PostgreSQL JPA persistence mapping

Status: JPA runtime conversion is implemented on this branch and verified against PostgreSQL 17 with Flyway and Testcontainers. The production/default branch is not switched until the Neon deployment configuration and existing-data migration are verified.

## Entity-to-table mapping

| JPA entity | PostgreSQL table | JSONB fields |
|---|---|---|
| `User` | `users` | — |
| `Livestock` | `livestock` | `ownership_history`, `photo_urls` |
| `HealthRecord` | `health_records` | — |
| `WeightRecord` | `weight_records` | `change_history` |
| `PurchaseRequest` | `purchase_requests` | — |
| `Notification` | `notifications` | — |
| `BreedingRecord` | `breeding_records` | `offspring_ids` |
| `AnimalPhotoEntity` | `animal_photos` | binary `bytea` photo content |

The seven application domain models are now JPA entities. Their existing JSON property names and API model types are retained. IDs are strings so imported Mongo ObjectId text values remain valid; new IDs are generated as UUID strings in `@PrePersist`. Relationship identifiers remain scalar values to avoid changing existing response contracts or introducing eager relationship loading.

JSONB fields use Hibernate's JSON JDBC mapping. Existing Java `Date` audit fields use `UtcDateTimeConverter`, converting to/from UTC `OffsetDateTime` so PostgreSQL `timestamptz` preserves instants. Monetary values remain `Double` to preserve the existing API contract and use PostgreSQL `double precision`.

## Repository and query conversion

All seven primary repository interfaces now extend Spring Data JPA. Direct MongoTemplate controller queries have been removed. User lookup, notification reminder deduplication, weight ownership, purchase lookups, livestock filtering, marketplace reads, and photo access use JPA repositories.

Animal photo API operations use `AnimalPhotoStorage` backed only by `JpaAnimalPhotoStorage`; image bytes are stored in `animal_photos.image_data` (`bytea`). The Mongo GridFS adapter and Mongo index initializer have been removed from application runtime.

## Database startup and schema

- `spring-boot-starter-data-jpa` and PostgreSQL JDBC driver provide the persistence runtime.
- `spring-boot-starter-flyway` and `flyway-database-postgresql` apply `V1__initial_postgresql_schema.sql`.
- Hibernate uses `ddl-auto: validate`; schema changes are Flyway-owned.
- Neon JDBC URL, username, password and Hikari pool settings are supplied only through environment variables.
- SSL must be required in the Neon JDBC URL (`sslmode=require`).

## Verification

`NeonPostgresPersistenceIntegrationTests` starts a PostgreSQL 17 Testcontainers database, runs Flyway on an empty schema, starts the full Spring application, persists and reads all seven domain aggregates plus photo bytes, verifies JSONB fields and repository queries, and exercises the authenticated livestock HTTP endpoint plus unauthenticated rejection.

The latest fully verified CI run passed:
- Maven compile and test suite, including PostgreSQL integration tests
- Production container build
- Migration importer validation and unit tests
- CodeQL analysis

## Deployment verification workflows

- `.github/workflows/neon-connection-smoke.yml` is manually triggered and performs read-only checks for a TLS-encrypted Neon connection plus the Flyway, livestock, and animal photo tables.
- `.github/workflows/mongo-to-neon-import.yml` is manually triggered; dry-run is the default and apply requires explicit confirmation that a verified MongoDB backup exists.

## Remaining cutover work

- Add the actual Neon JDBC credentials to the deployment secret store; do not paste credentials into source or chat.
- Verify the Neon connection and health endpoint in a non-production deployment.
- Take and verify a MongoDB backup, run the importer dry-run, resolve duplicate tags/orphan photos/conflicting rows, then apply and reconcile counts.
- Verify photo URLs, authorization, and key workflows after import.
- Exercise rollback before production cutover.
- Merge/deploy only after these external checks are complete.

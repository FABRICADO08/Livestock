# Historical MongoDB persistence inventory and conversion status

This file records the original MongoDB persistence footprint and its PostgreSQL replacement. It is retained as migration evidence and is not a description of the current application runtime on the Neon migration branch.

## Original collection mapping

| Mongo collection | Former model | PostgreSQL table |
|---|---|---|
| `users` | `User` | `users` |
| `livestock` | `Livestock` | `livestock` |
| `health_records` | `HealthRecord` | `health_records` |
| `weight_records` | `WeightRecord` | `weight_records` |
| `purchase_requests` | `PurchaseRequest` | `purchase_requests` |
| `notifications` | `Notification` | `notifications` |
| `breeding_records` | `BreedingRecord` | `breeding_records` |
| GridFS | animal photos | `animal_photos` |

## Converted runtime components

- All seven domain models are JPA entities.
- All seven primary repository interfaces extend Spring Data JPA.
- Direct MongoTemplate query paths were replaced with repository methods.
- Notification reminder deduplication uses a JPA repository existence query.
- User display-name resolution uses case-insensitive JPA lookup.
- Livestock, purchase, weight, health, and breeding queries use JPA repositories.
- Photo API upload/download/delete uses `AnimalPhotoStorage` and PostgreSQL `bytea`.
- Mongo `IndexInitializer`, MongoGridFsAnimalPhotoStorage, Mongo annotations, Spring Data MongoDB dependency, and Mongo configuration were removed from application runtime.
- Flyway owns schema and index creation; Hibernate validates the schema.

## Mongo-only migration tooling

The isolated Python utility under `tools/migration/` still uses PyMongo, BSON ObjectId and GridFS because it must read the legacy source database. These are migration-tool dependencies only; they are not part of the Spring Boot application runtime.

## Safety status

The migration importer has not been run against the user's actual source and Neon databases. No source or target data has been modified. Production/default branch cutover remains blocked until a verified source backup, dry-run report, import, reconciliation, Neon smoke test, and rollback exercise are complete.

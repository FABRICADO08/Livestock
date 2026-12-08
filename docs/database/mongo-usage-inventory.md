# Historical MongoDB persistence inventory

This document records the original MongoDB persistence footprint and its PostgreSQL replacement. It is retained as historical architecture evidence only; MongoDB is not part of the current application runtime and no MongoDB-to-Neon data import is planned.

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
- Mongo-specific persistence adapters, annotations, Spring Data MongoDB dependency, and runtime configuration were removed.
- Flyway owns schema and index creation; Hibernate validates the schema.

## Current database decision

The application uses a new, empty Neon PostgreSQL database. Historical MongoDB records and GridFS photos will not be imported. The legacy importer and its workflow have been removed to avoid retaining unused MongoDB dependencies and credentials. No source or target database was contacted or modified by this repository cleanup.

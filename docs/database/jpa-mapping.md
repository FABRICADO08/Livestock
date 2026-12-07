# JPA persistence mapping baseline

Status: staged implementation on `platform/neon-jpa-entities`. The existing Mongo-backed application remains the active runtime until all query and photo paths are converted.

## Entity-to-table mapping

| JPA entity | PostgreSQL table | JSONB fields |
|---|---|---|
| `UserEntity` | `users` | — |
| `LivestockEntity` | `livestock` | `ownership_history`, `photo_urls` |
| `HealthRecordEntity` | `health_records` | — |
| `WeightRecordEntity` | `weight_records` | `change_history` |
| `PurchaseRequestEntity` | `purchase_requests` | — |
| `NotificationEntity` | `notifications` | — |
| `BreedingRecordEntity` | `breeding_records` | `offspring_ids` |
| `AnimalPhotoEntity` | `animal_photos` | binary `bytea` photo content |

All identifiers are strings, retaining the ability to import Mongo ObjectId text without remapping. New JPA entities generate UUID string identifiers in `@PrePersist` only when an ID has not already been assigned. Foreign identifiers such as `livestock_id`, `dam_id`, and `sire_id` remain scalar values during this first mapping pass to avoid changing existing API payloads or introducing eager relationship loading.

JSONB fields use Hibernate's JSON JDBC type mapping. Dates retain the current API/domain representation where fields are strings (for example, animal dates and measured-at dates); audit timestamps remain Java `Date` values mapped to PostgreSQL timestamps. Monetary values use `BigDecimal` to match PostgreSQL `numeric(14,2)`.

## Repository contracts

Dedicated Spring Data JPA repository interfaces now exist under `com.livestock.persistence.repository`. They define the core lookup methods required by existing controllers: case-insensitive user and buyer/seller lookup, animal-tag existence checks, per-animal health/weight/breeding history, purchase state queries, notification duplicate checks, and photo ownership lookup.

## Controlled coexistence

The Maven project now includes Spring Data JPA, the PostgreSQL driver, and Flyway. The current application still requires MongoDB while controller query and GridFS replacements are incomplete. To avoid an accidental startup attempt against an unconfigured Neon database, DataSource and Hibernate JPA auto-configuration and JPA repository activation are temporarily disabled in `application.yml`. This is an explicit migration guard, not the final runtime configuration.

The cutover change must remove that guard, enable Flyway, configure the Neon JDBC URL/credentials from environment variables, activate JPA repository scanning, remove Mongo dependencies/configuration, and replace every MongoTemplate/GridFS call in the same deployable release. Do not deploy this scaffold as a PostgreSQL-backed application yet.

## Repository-first controller conversion completed

The first set of controller paths has been moved away from direct MongoTemplate calls and onto repository contracts: unread vaccination/breeding reminder deduplication, user display-name lookup, weight-record ownership lookup, purchase buyer/user lookups, livestock listing filters, and marketplace reads. This is a transitional step: the current repository interfaces are still Mongo-backed until their base interfaces and domain models are switched to JPA. GridFS photo handling and the Mongo index initializer remain Mongo-specific.

## Remaining implementation

- Convert the API domain models and mapping/service layer to the JPA entities.
- Replace MongoTemplate queries in livestock, weight, purchase, notification and user display-name support.
- Convert the current Mongo-backed domain repositories to JPA and activate the `neon` profile so `JpaAnimalPhotoStorage` is selected.
- Remove the Mongo-backed repository and model annotations, then remove the MongoDB runtime dependency and configuration.
- Rely on Flyway migrations after duplicate normalized tags have been preflighted; the legacy `IndexInitializer` is already disabled in the `neon` profile.
- Replace Mongo-specific test doubles and add PostgreSQL integration tests.
- Remove MongoDB dependencies and configuration only after all runtime references have been removed.
- Verify data import/reconciliation and a rollback before production cutover.

# Render deployment configuration

## Required database settings

The current application runtime uses Neon PostgreSQL. Configure the following values in the Render web service's **Environment** settings:

- `NEON_JDBC_URL` – JDBC URL for the Neon database, including TLS, for example `jdbc:postgresql://<host>/<database>?sslmode=require`.
- `NEON_DATABASE_USERNAME` – database username.
- `NEON_DATABASE_PASSWORD` – database password.
- `NEON_DB_POOL_MAX_SIZE` – optional Hikari maximum pool size (default 5).
- `NEON_DB_POOL_MIN_IDLE` – optional Hikari minimum idle connections (default 1).
- `NEON_DB_CONNECTION_TIMEOUT_MS` – optional Hikari connection timeout (default 30000 ms).
- `NEON_FLYWAY_ENABLED` – optional Flyway migration toggle (default true; keep enabled for normal deployment).

Use Neon's pooled endpoint for application traffic. The JDBC URL must require TLS with `sslmode=require`. Keep credentials in Render's secret environment settings; never commit them, include them in issue comments, or paste them into deployment logs.

The application deliberately has no container-local PostgreSQL fallback. If the Neon JDBC URL or credentials are absent, startup must fail rather than serving requests without persistence. Flyway applies the versioned schema and Hibernate validates it at startup.

## Pre-deployment data migration gate

**Do not deploy this runtime against an empty Neon database when production records still exist in MongoDB.** Before switching the Render service:

1. Take a MongoDB backup and verify that it can be restored.
2. Configure the Neon connection secrets in the protected GitHub Actions secret store.
3. Run the `Neon Schema Migration` workflow to apply the repository's Flyway migrations to Neon and verify TLS/schema creation. This is a database schema operation, not an application deployment.
4. Configure the source migration secrets (`MONGO_MIGRATION_URI`, `MONGO_MIGRATION_DATABASE`, and `NEON_DATABASE_URL`) in the protected GitHub Actions secret store.
5. Run the `Mongo to Neon Data Import` workflow in dry-run mode and review all seven collection counts, duplicate normalized tags, conflicting IDs, missing animal references, and GridFS photo conflicts/orphans.
6. Resolve every reported conflict. Apply mode must only be run after a verified backup exists and the dry-run report is clean.
7. Apply the import and reconcile source and target counts, including photo bytes; verify photo URL access.
8. Run the `Neon Connection Smoke Test` workflow to verify TLS and the Flyway/livestock/photo tables.
9. Deploy to a non-production service or slot first and verify `/actuator/health`, authentication, animal listing, uploads/downloads, purchase workflows, health records, and breeding history.
10. Exercise the rollback procedure before production cutover. Keep MongoDB intact until the rollback window has passed.

The schema workflow is manually triggered and applies the versioned Flyway migration to the Neon database. The import workflow is dry-run by default and requires explicit confirmation of a verified backup before apply mode. Neither workflow is a substitute for checking the actual data reconciliation report.

## Other runtime settings

- `PORT`: supplied by Render; the application binds to it automatically.
- `GOOGLE_CLIENT_ID`: required for Google sign-in. The browser API configuration endpoint returns 503 when it is missing.
- `ADMIN_EMAILS`: comma-separated administrator email addresses.
- `CORS_ALLOWED_ORIGINS`: comma-separated trusted browser origins; set this to the production web origin(s).
- `SESSION_COOKIE_SECURE`: leave `true` for HTTPS production.
- `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`: optional SMTP configuration. Email is best-effort and is disabled when the configured SMTP server cannot be reached. SMTP availability is independent of database health and Google sign-in.

## Health and log interpretation

Set the Render **Health Check Path** to `/actuator/health`. The endpoint reports application health while keeping component details hidden. Verify a database-backed workflow as well as HTTP 200; a running HTTP process alone does not prove that Neon is reachable.

- PostgreSQL authentication, DNS, or TLS errors indicate the Neon URL, credentials, network access, or SSL settings need attention.
- Flyway migration errors indicate the database schema could not be upgraded; do not disable Hibernate validation to bypass them.
- SMTP connection timeouts mean notification email delivery is unavailable; they should not be mistaken for database or web-server startup failures.
- Google token validation timeouts mean the server could not reach Google's token validation endpoint for that request. Retry after checking outbound HTTPS connectivity; do not weaken token signature/audience/issuer validation to work around a network timeout.
- A missing `favicon.ico` is a static asset warning and does not explain database or authentication failures.

## Legacy MongoDB source

MongoDB is no longer an application runtime dependency. It is only required temporarily by the isolated migration utility under `tools/migration/` to read the legacy source collections and GridFS photos. Keep the source database and backup available until the Neon cutover and rollback period are complete.

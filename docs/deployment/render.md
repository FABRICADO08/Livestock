# Render deployment configuration

## Required database settings

The current application uses Neon PostgreSQL as its only persistence store. The deployment is intentionally configured for a **fresh, empty database**. Historical MongoDB records and GridFS photos will not be imported.

Configure these values in the Render web service's **Environment** settings:

- `NEON_JDBC_URL` – Neon JDBC URL including TLS, for example `jdbc:postgresql://<host>/<database>?sslmode=require`.
- `NEON_DATABASE_USERNAME` – database username.
- `NEON_DATABASE_PASSWORD` – database password.
- `NEON_DB_POOL_MAX_SIZE` – optional Hikari maximum pool size (default 5).
- `NEON_DB_POOL_MIN_IDLE` – optional Hikari minimum idle connections (default 1).
- `NEON_DB_CONNECTION_TIMEOUT_MS` – optional Hikari connection timeout (default 30000 ms).
- `NEON_FLYWAY_ENABLED` – optional Flyway migration toggle (default true; keep enabled).

Use Neon's pooled endpoint for application traffic. Keep credentials in Render's secret environment settings; never commit them or include them in issue comments or logs.

The application has no container-local PostgreSQL fallback. If the Neon URL or credentials are absent, startup must fail rather than serving requests without persistence. On first startup, Flyway creates the schema in the empty database and Hibernate validates the mappings.

## Fresh-database deployment sequence

1. Confirm the Render environment contains the three required Neon variables and the JDBC URL includes `sslmode=require`.
2. Confirm the target Neon database/branch is the intended new, empty database. Do not run the legacy Mongo-to-Neon importer.
3. Deploy the current `main` branch.
4. Review Render startup logs for a successful PostgreSQL connection and Flyway migration. Do not disable Hibernate validation to bypass migration errors.
5. Set the Render **Health Check Path** to `/actuator/health` and confirm it returns HTTP 200.
6. Sign in and verify a new user session, create/read/update/delete an animal, upload/read/delete a photo, create/edit/view health records, record breeding events, and exercise purchase workflows.
7. Repeat the critical workflows from Android against the same backend.
8. Confirm the records created from web are visible on Android and vice versa.

No MongoDB backup, source connection, historical record import, GridFS transfer, or source/target count reconciliation is required for this fresh start.

## Other runtime settings

- `PORT`: supplied by Render; the application binds to it automatically.
- `GOOGLE_CLIENT_ID`: required for Google sign-in. The browser API configuration endpoint returns 503 when it is missing.
- `ADMIN_EMAILS`: comma-separated administrator email addresses.
- `CORS_ALLOWED_ORIGINS`: comma-separated trusted browser origins; set this to the production web origin(s).
- `SESSION_COOKIE_SECURE`: leave `true` for HTTPS production.
- `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`: optional SMTP configuration. Email is best-effort and disabled when the SMTP server cannot be reached.

## Health and log interpretation

Set the Render **Health Check Path** to `/actuator/health`. Verify a database-backed workflow as well as HTTP 200; a running HTTP process alone does not prove Neon is reachable.

- PostgreSQL authentication, DNS, or TLS errors indicate the Neon URL, credentials, network access, or SSL settings need attention.
- Flyway migration errors indicate the database schema could not be upgraded; do not disable Hibernate validation.
- SMTP connection timeouts mean email delivery is unavailable; they are independent of database and sign-in health.
- Google token validation timeouts mean the server could not reach Google's token validation endpoint. Retry after checking outbound HTTPS connectivity; do not weaken token validation.
- A missing `favicon.ico` is a static asset warning and does not explain database or authentication failures.

## Legacy MongoDB tooling

MongoDB is not an application runtime dependency and is not part of the fresh-database deployment. The isolated importer under `tools/migration/` is retained only as optional archival tooling; do not run it for this deployment.

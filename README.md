# Livestock Management System (Java Edition)

A responsive web application for managing livestock records with Neon PostgreSQL persistence, Google OAuth sign-in, and role-based access control.

## Key Features

- Google OAuth 2.0 sign-in
- Session-based authentication for API calls
- Role-based permissions:
  - `ADMIN`: full access, user management, edit/delete any record
  - `USER`: create/view all, edit/delete own records only
  - `BUYER`: customer role - browses the marketplace of livestock listed for sale, cannot create/edit/delete records
- When an `ADMIN` adds an animal they must assign it to a seller (a `USER` account) - the seller becomes the record owner
- Animal lifecycle status: `ACTIVE` (default), `SOLD`, `DEAD`. Sold and dead animals are removed from the main Animals list and shown in their own Sold/Dead views; the marketplace only lists active animals
- Purchase requests: buyers request to buy an animal; the seller (record owner) or an admin approves or declines from the Purchase Requests view. While a request is pending the marketplace shows "Waiting for approval" to that buyer and "Purchase pending" to everyone else, and the Buy button is hidden. Approving marks the animal `SOLD` and declines competing requests; buyers track their requests (and cancel pending ones) under My Purchases
- Email notifications: the animal owner and buyer are emailed when a purchase request is created, approved, declined or cancelled (requires SMTP settings, see Environment Variables)
- In-app notifications: a bell icon with an unread badge in the navbar shows purchase requests, approvals/declines/cancellations and vaccination reminders even when email delivery is unavailable
- Animal photos: owners/admins can attach up to 5 photos per animal (JPEG/PNG/WebP/GIF, max 5 MB each); photos are stored in PostgreSQL and shown as photo cards in the marketplace and as a gallery in the detail view
- Health records: per-animal log of vaccinations, treatments and checkups (date, vet, notes, next due date); due/overdue vaccinations are surfaced on the dashboard and create in-app notifications for the owner
- Marketplace filters and photo cards: buyers browse a photo card grid and can filter by species, gender and max price, search by species/breed/ID tag/location, and sort by price, age or newest
- Reports: XLSX export of animals, sold/dead animals and pending purchase requests
- Rate limiting: sign-in and purchase-request endpoints reject bursts with HTTP 429
- Health check endpoint: `GET /actuator/health` for uptime monitoring (e.g. Render)
- New sign-ins default to `USER`; admins can change a user's role to `BUYER` in User Management
- Audit trail per record (`created_by`, `updated_by`, `created_at`, `updated_at`) - records store the owner's full name plus their email (`created_by_email`)
- ID tags (`id_tag`) are unique - enforced in code and by a unique PostgreSQL index; an animal cannot be saved with a tag already used by another record, and the tag cannot be changed once the record exists
- User collection with name, role and login tracking
- CRUD dashboard with search/filter/statistics
- Herd analytics dashboard with species/status/sex counts, recent activity, upcoming/overdue health tasks, confirmed pregnancies, expected births, and weight trends from recorded measurements; date-range and administrator farm-owner filters
- Farm finance workspace for dated income/expense transactions, categories, supplier/payment details, optional animal references, and decimal-safe totals grouped by currency
- Animal profitability with direct or partially allocated transaction costs/income, estimated valuation history, actual realized net results, and separate actual-versus-estimated financial reports

## Technology Stack

- Java 25
- Spring Boot 4.2 (embedded Tomcat)
- Spring Data JPA
- HTML5 + Bootstrap 5 + JavaScript
- Gson

## Prerequisites

- JDK 25+
- Maven
- Neon PostgreSQL database (or a local PostgreSQL instance for development)
- Google Cloud OAuth 2.0 Client ID (Web application)

## Database Setup

The database schema is managed by Flyway. On startup, the application applies versioned migrations and Hibernate validates the resulting schema. Provision a Neon PostgreSQL database and configure the required environment variables before starting the application.

## Environment Variables

Set these environment variables (Render.com or local shell):

```bash
NEON_JDBC_URL=jdbc:postgresql://<host>/<database>?sslmode=require
NEON_DATABASE_USERNAME=<database_user>
NEON_DATABASE_PASSWORD=<database_password>
NEON_DB_POOL_MAX_SIZE=5
GOOGLE_CLIENT_ID=<google_oauth_client_id>
ADMIN_EMAILS=admin1@gmail.com,admin2@gmail.com
```

On Render, configure `NEON_JDBC_URL`, `NEON_DATABASE_USERNAME`, and `NEON_DATABASE_PASSWORD` in the service Environment settings. Use Neon's pooled connection endpoint for application traffic and require TLS with `sslmode=require`. Never put database credentials in source control.

Do not commit local configuration files. The application reads secrets from environment variables only. Keep `local.properties`, `.env` files and credential exports out of Git; if a credential was ever committed, rotate it because removing the file does not remove it from Git history.

The PostgreSQL connection is configured in `src/main/resources/application.yml` and requires `NEON_JDBC_URL`, `NEON_DATABASE_USERNAME`, and `NEON_DATABASE_PASSWORD`. There is deliberately no localhost fallback in the hosted application. See [Render deployment configuration](docs/deployment/render.md).

## Google OAuth Setup

1. Open Google Cloud Console.
2. Create OAuth 2.0 credentials for a **Web application**.
3. Add authorized JavaScript origins (example: `http://localhost:8080`).
4. Use the generated Client ID as `GOOGLE_CLIENT_ID`.

## Run

```bash
mvn clean package
mvn spring-boot:run
```

Or run the packaged jar:

```bash
java -jar target/livestock.jar
```

Open `http://localhost:8080`, sign in with Google, then manage records.

## Frontend Development

Edit frontend files (HTML/JS/CSS) in `src/main/webapp/` only. During the build, Maven automatically copies them to `src/main/resources/static/`, which is what the packaged jar serves — so there is a single source of truth and no manual syncing. A container health check is available at `/actuator/health`.

## Deploy on Render

Render builds the Docker image from `DockerFile` (multi-stage Maven build, then runs the Spring Boot jar). Configure the service to deploy from the `main` branch, set its Health Check Path to `/actuator/health`, and disable Render's automatic deploys. Create a Render deploy hook and save its URL as the GitHub repository secret `RENDER_DEPLOY_HOOK`. The GitHub Actions workflow triggers that hook only when a pull request targeting `main` is merged; closing an unmerged pull request does not deploy.

Set these environment variables in the Render dashboard:

- `NEON_JDBC_URL` – Neon PostgreSQL JDBC URL with `sslmode=require`
- `NEON_DATABASE_USERNAME` – Neon database username
- `NEON_DATABASE_PASSWORD` – Neon database password
- `NEON_DB_POOL_MAX_SIZE` – optional Hikari maximum pool size (default 5)
- `NEON_DB_POOL_MIN_IDLE` – optional Hikari minimum idle connections (default 1)
- `NEON_DB_CONNECTION_TIMEOUT_MS` – optional Hikari connection timeout (default 30000 ms)
- `NEON_FLYWAY_ENABLED` – optional Flyway toggle (default true)
- `GOOGLE_CLIENT_ID` – Google OAuth client ID
- `ADMIN_EMAILS` – comma-separated admin emails
- `PORT` – injected automatically by Render
- `MAIL_HOST`, `MAIL_PORT` (default 587), `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` – optional SMTP settings for owner/buyer notification emails; email sending is skipped when `MAIL_HOST` is not set. Emails are sent in the background and the SMTP connection is tested at startup: if the server is unreachable (e.g. Render free web services block outbound SMTP ports 25/465/587, so Gmail SMTP will time out), email notifications are disabled automatically with a single log line instead of failing on every email. To send email from Render, use an HTTP-based provider (SendGrid, Mailgun, Resend) or a paid instance with SMTP allowed.

## API Endpoints

- `POST /api/auth/google` – authenticate with Google credential token
- `GET /api/auth/session` – current logged-in user (email, name, role, picture)
- `POST /api/auth/logout` – logout
- `GET /api/auth/users` – list users (ADMIN)
- `GET /api/auth/sellers` – list USER accounts that animals can be assigned to (ADMIN)
- `PUT /api/auth/users/{email}` – update role to ADMIN, USER or BUYER (ADMIN)
- `GET /api/livestock/` – list livestock (supports `q`, `filter`, `sort`, `status`, `page`, `limit`). By default only ACTIVE animals are returned; use `status=SOLD`, `status=DEAD` or `status=ALL` to include the separated lists
- `GET /api/livestock/{id}` – fetch a single record (any signed-in user)
- `GET /api/livestock/marketplace` – livestock listed for sale (any signed-in user); each entry includes `pending_request`, `pending_request_mine` and `pending_buyer` flags when a purchase is awaiting approval
- `POST /api/livestock/` – create a record (ADMIN/USER; `id_tag` must be unique)
- `PUT /api/livestock/{id}` – update a record (owner or ADMIN; `id_tag` is fixed at creation and cannot be changed on update)
- `DELETE /api/livestock/{id}` – delete a record (owner or ADMIN)
- `GET /api/livestock/stats` – dashboard statistics
- `GET /api/livestock/analytics?from=YYYY-MM-DD&to=YYYY-MM-DD&farm_owner=owner@example.com` – permission-scoped herd, health, breeding, recent-change and recorded-weight analytics; administrators can filter by farm owner account
- `POST /api/purchases` – submit a purchase request (`livestock_id`, optional `price`) (BUYER)
- `GET /api/purchases/mine` – the buyer's own purchase requests (BUYER)
- `GET /api/purchases/pending` – pending requests to review: own animals (USER) or all (ADMIN)
- `PUT /api/purchases/{id}/approve` – approve a request; marks the animal SOLD and declines competing requests (owner or ADMIN)
- `PUT /api/purchases/{id}/decline` – decline a request (owner or ADMIN)
- `PUT /api/purchases/{id}/cancel` – cancel your own pending request (BUYER)
- `GET /api/pricing/suggestions?species=` – suggested asking price based on existing listings
- `POST /api/livestock/{id}/photos` – upload an animal photo (`multipart/form-data`, field `file`; owner or ADMIN; max 5 photos, 5 MB each)
- `GET /api/livestock/photos/{photoId}` – download a photo (any signed-in user)
- `DELETE /api/livestock/{id}/photos/{photoId}` – remove a photo (owner or ADMIN)
- `GET /api/livestock/vaccinations-due` – vaccination records due within 30 days or overdue for the signed-in user's animals (all animals for ADMIN); also creates in-app reminder notifications
- `GET /api/livestock/{id}/health-records` – list private health records for an animal (owner or ADMIN)
- `POST /api/livestock/{id}/health-records` – add a health record: `type` (Vaccination/Deworming/Treatment/Diagnosis/Vet Visit/Checkup), `record_date`, optional `vet`, `notes`, `next_due_date`, `medication_id`, `quantity_used`, `meat_withdrawal_days`, and `milk_withdrawal_days` (owner or ADMIN)
- `PUT /api/livestock/{id}/health-records/{recordId}` – edit a health record and write before/after audit snapshots (owner or ADMIN)
- `GET /api/livestock/{id}/health-records/{recordId}/history` – read the immutable audit history (owner or ADMIN)
- `DELETE /api/livestock/{id}/health-records/{recordId}` – delete a health record and retain its audit history (owner or ADMIN)
- `GET /api/medications` – list medication batches owned by the signed-in farm user (admins can view all).
- `POST /api/medications` – add a batch with `product_name`, `batch_number`, `quantity`, `unit`, `expiry_date`, optional `supplier`, and `low_stock_threshold`.
- `PUT /api/medications/{id}` – update a medication batch and its low-stock threshold.
- `DELETE /api/medications/{id}` – delete an unused batch; batches referenced by treatment history cannot be deleted.
- Treatment and deworming records can consume a quantity from a selected batch. The API calculates meat/milk release dates from the treatment date and supplied withdrawal-day values. Active meat withdrawal blocks purchase requests and sale approval; animal health history displays meat/milk warnings.
- Expired products cannot be used for new treatment entries. Expiring-soon, expired, and low-stock states are exposed in the inventory API and web/mobile inventory screens.
- **Veterinary guidance:** treatment choices and withdrawal periods must follow the veterinarian's instructions and the exact product label. The app calculates and displays dates; it does not recommend medication or dosage.

- `GET /api/notifications/` – the signed-in user's in-app notifications (newest first, max 50)
- `GET /api/notifications/unread-count` – unread notification count for the navbar badge
- `PUT /api/notifications/{id}/read` – mark one of your notifications as read
- `PUT /api/notifications/read-all` – mark all your notifications as read
- `GET /actuator/health` – liveness/readiness probe (no authentication required)

Record IDs are strings; new records receive UUID string IDs. The configured Neon database is a fresh start, so legacy MongoDB records and GridFS photos are intentionally not imported.


## Android application

A native Android client is maintained under `android/` and uses the same Spring Boot API and PostgreSQL-backed data as the web application.

### Build the Android app

- Android Studio with Android SDK Platform 37.1, or Gradle 9.6.0+
- JDK 17 for the Android build
- Android Gradle Plugin 9.5.3 and Kotlin 2.5.0 (managed by the Gradle build)
- Configure the Gradle project property `GOOGLE_WEB_CLIENT_ID` with the same Google OAuth **Web application client ID** configured as the backend's `GOOGLE_CLIENT_ID`.
- Configure an Android OAuth client in Google Cloud for package `com.livestock.mobile` and the signing certificate SHA-1 used by your build.

From the repository root:

```bash
gradle -p android :app:assembleDebug
```

For local development, place the Google web client ID in your user-level Gradle properties or pass it as `-PGOOGLE_WEB_CLIENT_ID=...`; do not commit it. The Android CI workflow builds the APK on changes under `android/`.

The Android client authenticates with Google Credential Manager and uses the existing API session cookie. The session cookie is encrypted at rest with an Android Keystore AES-GCM key, restored and validated with the server when the app starts, and removed locally on sign-out or when the server rejects the session. The Android app does not store the Google ID token for session restoration. It supports herd overview with health-task reminders, livestock create/edit/delete, animal photos, health records, medication inventory, marketplace search by species/breed/tag/location, gender filters and price/age sorting, marketplace purchase requests, buyer purchase tracking, notifications, and (for administrators) account role management. It connects to `https://livestock-m7q4.onrender.com/` by default; override `API_BASE_URL` for another environment. XLSX reporting and some of the web dashboard's advanced filtering and analytics are not yet available in the Android client.

### Production security configuration

Configure these values in the deployment secret/environment settings:

- `NEON_JDBC_URL` – Neon PostgreSQL JDBC URL using TLS (`sslmode=require`)
- `NEON_DATABASE_USERNAME` and `NEON_DATABASE_PASSWORD` – deployment-managed database credentials
- Use Neon's pooled endpoint for application traffic and least-privilege database credentials
- `GOOGLE_CLIENT_ID` – Google OAuth web client ID
- `ADMIN_EMAILS` – comma-separated administrator allowlist
- `CORS_ALLOWED_ORIGINS` – exact comma-separated HTTPS origins permitted to make credentialed browser API requests
- `SESSION_COOKIE_SECURE=true` – keep secure cookies enabled behind HTTPS; set false only for local HTTP development

The app no longer reads secrets from a repository-root `local.properties` file.

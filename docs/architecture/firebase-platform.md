# Livestock Firebase Platform Architecture

**Firebase project:** `livestock-30e8d`  
**Environment:** Production  
**Decision:** Firebase is the sole production platform for web, Android, application persistence, media, backend operations, and notifications.

## 1. Target platform

| Concern | Firebase service | Responsibility |
|---|---|---|
| Web delivery | Firebase Hosting | HTTPS hosting, SPA routing, preview channels, cache and security headers |
| Identity | Firebase Authentication | Google/email sign-in, identity lifecycle, verified identity tokens |
| Application data | Cloud Firestore | Sole system of record for all Livestock business data |
| Media | Cloud Storage for Firebase | Animal photographs and user documents |
| Trusted operations | Cloud Functions for Firebase | Authorization-sensitive operations, business invariants, scheduled work, email orchestration and exports |
| Push | Firebase Cloud Messaging | Android and web push notifications |
| Abuse protection | Firebase App Check | Attest requests from legitimate web and Android clients |
| Authorization | Firestore and Storage Security Rules + Functions | Deny-by-default data access and server-enforced roles/ownership |
| Local integration | Firebase Emulator Suite | Repeatable Auth, Firestore, Storage and Functions tests |
| Android distribution | Firebase App Distribution / Google Play | Internal testing and production distribution |
| Observability | Crashlytics, Performance Monitoring, Analytics, Cloud Logging | Crash, latency, usage and backend diagnostics |

No production application path may depend on Render, Neon, PostgreSQL, MongoDB, or the former Spring Boot API after cutover.

## 2. Identity and authorization

Firebase Authentication UID is the canonical user identifier. The application retains the existing business roles:

- `ADMIN`: platform administration and user/role management.
- `USER`: livestock owner/operator; can create records and manage records they own, subject to existing farm access rules.
- `BUYER`: marketplace and purchase-request access; no livestock-management write access.

Role assignment is privileged. A client must never be able to grant itself `ADMIN` or change its own role. Role claims are assigned by trusted administrative code after a verified bootstrap process. Functions must verify Firebase ID tokens and enforce role, ownership, and farm membership on every sensitive operation. Firestore and Storage rules must independently deny unauthorized direct client access.

Do not trust email address, client-supplied owner IDs, hidden UI controls, or locally cached role values as authorization.

## 3. Firestore modelling principles

The detailed collection schema is a Phase 1 deliverable and must be reviewed against every existing entity, repository, controller, and Android model before implementation. Apply these principles:

- Use stable document IDs and retain the Firebase Auth UID on user-owned records.
- Include explicit `farmId`/tenant scope where farm membership applies; never infer access from a client filter.
- Keep high-cardinality event/history data in subcollections or dedicated collections rather than unbounded arrays.
- Store timestamps as Firestore Timestamp values and define timezone semantics for date-only veterinary and breeding dates.
- Use server timestamps for audit fields such as `createdAt` and `updatedAt`.
- Preserve creator/updater identity and soft-delete semantics where the existing product uses them.
- Define composite indexes from actual query requirements and commit `firestore.indexes.json`.
- Use transactions for invariants spanning documents, including purchase approval/sale state, medication stock consumption, financial allocations, and other aggregate updates.
- Design for Firestore transaction limits, document size limits, query pagination, and index cost.
- Avoid storing image bytes in Firestore. Store object paths and metadata; use Storage for bytes.
- Never expose private documents by relying on obscurity of document IDs.

Candidate top-level collections to validate during schema design include `users`, `farms`, `animals`, `healthRecords`, `medicationStock`, `breedingEvents`, `weightRecords`, `purchaseRequests`, `financeTransactions`, `financeAllocations`, and `notifications`. This list is an inventory starting point, not an approved final schema.

## 4. Trusted backend boundaries

Cloud Functions are required for operations where the client must not control business invariants or privileged fields. This includes:

- User provisioning, role claims, and administrative role changes.
- Animal ownership reassignment and privileged lifecycle transitions.
- Purchase request creation/approval/decline/cancellation and atomic competing-request handling.
- Medication stock adjustments and withdrawal-date calculations.
- Breeding event sequencing, parent/offspring relationship validation, and reminders.
- Finance allocation and aggregate calculations where atomicity is required.
- Notification fan-out, deduplication, scheduled reminders, and email delivery.
- XLSX/PDF report generation and other privileged exports.
- FCM token registration and cleanup.

Functions must validate payloads, enforce authentication and authorization, use idempotency where retries are possible, avoid logging sensitive data, and return stable error codes suitable for both clients.

## 5. Web and Android parity contract

Web and Android use the same Firebase project, identity model, Firestore schema, callable/HTTPS function contracts, role semantics, validation rules, and status vocabulary. A feature is not complete until both clients implement and test the same user-visible workflow where applicable.

Parity includes loading, empty, offline, permission-denied, validation, retry, and success states. Platform-specific presentation is acceptable; platform-specific business rules are not, unless documented and approved.

## 6. Security baseline

- Firestore and Storage rules are deny-by-default.
- Rules tests cover unauthenticated users, cross-user access, cross-farm access, each role, ownership changes, and deleted records.
- Functions verify ID tokens and enforce authorization independently of UI visibility.
- App Check is configured for web and Android; enforce after valid clients are registered and verified.
- API keys in Firebase client configuration are identifiers, not service-account credentials. Restrict the Google Cloud API key to required APIs and the correct web origins / Android package and signing certificate fingerprints.
- Service-account JSON, Admin SDK credentials, SMTP credentials, and other secrets must never be committed or bundled in client apps. Use managed secrets for Functions.
- Enable Firebase Authentication email verification and provider/domain controls appropriate to the product.
- Use least-privilege IAM, audit privileged changes, and review rules/index changes like application code.
- Define retention, deletion, export, backup, and incident-response procedures before production cutover.

## 7. Environments and configuration

The supplied project is the production Firebase project `livestock-30e8d`. Local development and CI must use Firebase emulators or a separate non-production Firebase project; tests must not write to production.

Web Firebase client configuration may be supplied at build time. Android uses the matching Firebase Android app configuration for package `com.livestock.mobile`. Never commit private service-account credentials. Keep environment-specific configuration explicit and validate required values at startup/build time.

## 8. Migration and cutover sequence

1. Inventory current Java backend, web API usage, Android Retrofit usage, Firebase Realtime Database usage, entities, workflows, scheduled tasks, permissions, and notifications.
2. Implement and test Firebase project scaffolding, emulator-backed security rules, and CI.
3. Approve Firestore schema, indexes, and function contracts.
4. Migrate trusted backend workflows and tests.
5. Migrate web to Firebase Auth, Firestore/Functions, Storage, and Hosting.
6. Migrate Android to Firebase Auth, Firestore/Functions, Storage, and FCM, preserving web parity.
7. Run the same end-to-end business scenarios on both clients against a clean non-production Firebase environment.
8. Configure production rules, App Check, monitoring, backups, and operational alerts.
9. Deploy web to Hosting and distribute Android build; complete production smoke tests.
10. Only after evidence-backed cutover, remove old Render/Neon/PostgreSQL/Spring deployment configuration and dependencies.

No historical MongoDB or Neon data import is part of this migration. The Firebase production environment starts fresh. Existing source code and old database migrations remain only as migration reference until replacement workflows are verified.

## 9. Definition of done

- Web is served by Firebase Hosting.
- Android authenticates and uses Firebase services without calling the old Render API.
- Firestore is the only application database.
- Storage holds animal photos and user documents.
- Trusted business operations run on Cloud Functions.
- FCM delivers supported notifications.
- App Check and restrictive Security Rules are enforced.
- Emulator tests cover rules and Functions; CI builds web, Functions, and Android and runs their tests/security checks.
- Registration, roles, livestock CRUD, photos, health/medication, breeding, marketplace/purchases, finance, notifications, and reports pass on both clients.
- No production dependency remains on Render, Neon, PostgreSQL, MongoDB, or the Spring API.

# Firebase backend deployment

The backend deployment is intentionally separate from Hosting and is manual-only. It deploys Cloud Functions (including scheduled reminders and callable operations) and Firestore security rules to the production Firebase project `livestock-30e8d`.

## Prerequisites

1. The Firebase project must be on the Blaze billing plan. Cloud Functions and Cloud Scheduler require billing.
2. Add the complete JSON for a dedicated service account belonging to `livestock-30e8d` as the GitHub Actions repository secret `FIREBASE_SERVICE_ACCOUNT`.
3. Grant the service account only the permissions required for Functions deployment, Firestore rules deployment, Cloud Build/Artifact Registry, Cloud Scheduler, and service-account act-as for the Functions runtime. Do not use a key from another Firebase project.
4. Confirm the current production Functions and Firestore rules have been reviewed before deploying.

The service-account JSON is written to a temporary runner file with restricted permissions and removed at the end of the job. It is never committed or included in browser configuration.

## Deploy

1. Open the repository Actions tab.
2. Select **Firebase backend deployment**.
3. Choose **Run workflow** on `main`.
4. Confirm the target is `livestock-30e8d` and review the deployment result.

The workflow deploys only `functions` and `firestore:rules`. It does not deploy Hosting, Storage rules, or Android binaries. Hosting remains on its separate guarded manual workflow.

## After deployment

Verify the following with a test account and test data:
- `provisionMyProfile` and Firebase Auth profile provisioning.
- Medication stock creation, receipt/adjustment/wastage, atomic treatment deduction and treatment reversal.
- Health record create/read/update/delete and append-only audit events.
- FCM token registration, notification mark-read, and scheduled health/stock reminders.
- Firestore rules deny unauthenticated and cross-owner access.

App Check enforcement is still staged. Do not enable enforcement until the web and Android providers are configured and verified. Keep Render/Neon active until all business domains have migrated, feature parity is verified, and production smoke tests pass.

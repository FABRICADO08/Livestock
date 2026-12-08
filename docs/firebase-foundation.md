# Firebase foundation

The production Firebase project is `livestock-30e8d`. This repository now contains the initial Firebase CLI configuration, Hosting target, Functions runtime scaffold, Firestore/Storage rule manifests, and emulator configuration.

## Safety state

- Firestore and Storage rules intentionally deny **all** client access.
- The initial callable Function is an authenticated connectivity probe only; it does not implement or replace business workflows.
- App Check enforcement is not enabled yet. Register and verify the web and Android App Check providers before enforcing it.
- No production deployment is performed by CI.
- The existing Spring/Neon implementation remains in place during the staged migration. Do not remove it until web and Android feature parity and production smoke tests are complete.
- The Firebase environment starts fresh. Do not import historical MongoDB or Neon data.

## Local development

Install the Firebase CLI and Functions dependencies, then run the emulators:

```bash
npm --prefix functions install
npm --prefix functions run build
npx firebase-tools emulators:start --project demo-livestock --only auth,functions,firestore,storage,hosting
```

The emulator suite uses non-production project IDs. Automated rules tests run through `firebase emulators:exec`.

## Production project setup

Before deploying any Firebase resource, confirm the Firebase Console has the required services enabled for `livestock-30e8d`:

1. Authentication providers and authorized domains.
2. Cloud Firestore database in the selected production region.
3. Cloud Storage bucket.
4. Cloud Functions billing/runtime prerequisites.
5. App Check registrations for the web app and Android package `com.livestock.mobile`.

Use a least-privilege service account in CI for deployment only after the relevant rules and workflows have been reviewed. Never store service-account JSON in source control or a client app.

## Hosting

Firebase Hosting serves the existing static web client from `src/main/webapp`. The current client still calls the legacy Spring API; Hosting configuration alone does not migrate authentication or data access. Firebase Hosting deployment must remain gated until the web client is migrated to Firebase Authentication, Firestore/Functions, and Cloud Storage.

## Next implementation gates

1. Approve the Firestore collection schema against all Java entities and Android models.
2. Replace default-deny rules with farm/role/ownership-aware rules and emulator tests.
3. Implement trusted Functions for each business workflow and shared validation.
4. Migrate web authentication and data access.
5. Migrate Android authentication and data access to the same contracts.
6. Run identical end-to-end scenarios on both clients before production cutover.

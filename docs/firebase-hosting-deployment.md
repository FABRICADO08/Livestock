# Firebase Hosting deployment

The Firebase Hosting deployment is intentionally manual during the migration. It does
not deploy automatically on every push to `main`; Render remains available until the
Firebase production smoke tests and feature parity gate are explicitly completed.

## GitHub Actions prerequisites

Configure these repository Actions secrets:

- `FIREBASE_API_KEY`: Firebase Web app API key for the Livestock project. This is
  public browser configuration, not an Admin SDK credential.
- `FIREBASE_SERVICE_ACCOUNT`: complete JSON for a dedicated service account in
  project `livestock-30e8d` with the minimum Firebase Hosting deployment permissions.

Do not use a service-account key from another Firebase project. Never commit the JSON
or expose it to client-side code.

## Deploy

1. Open the repository's Actions tab.
2. Select **Firebase Hosting deployment**.
3. Choose **Run workflow** on `main`.
4. Review the run and confirm the target project is `livestock-30e8d`.

The workflow generates the ignored `src/main/webapp/firebase-config.json` at runtime,
authenticates Firebase CLI using the service-account secret, and deploys only Hosting.
It removes the generated configuration and temporary credential file after deployment.

Pull requests run only the non-deploying configuration validation job. Production
deployment is not triggered by pull requests or normal pushes.

## Current migration boundary

This workflow deploys the existing web assets to Firebase Hosting; it does not imply
that the application has completed its Firebase cutover. Authentication and most
business workflows still use the legacy Spring API. Keep Render/Neon operational until
the Firestore/Functions web and Android workflows have reached parity, the Firebase
production services and rules have been verified, and smoke tests have passed.

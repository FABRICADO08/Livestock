# Firebase browser configuration

The Firebase Web API key is public client configuration. It is not an Admin SDK key,
service-account credential, or authorization token. Firestore and Storage Security
Rules, Authentication, and App Check enforce access. Do not put service-account JSON,
private keys, or Admin SDK credentials in the web app.

The browser loads `/firebase-config.json` at runtime. This file is generated during
deployment and is intentionally excluded from Git.

## Generate before Firebase Hosting deployment

Set `FIREBASE_API_KEY` in the deployment environment (for GitHub Actions, use a
repository/environment variable or secret), then run:

```sh
FIREBASE_API_KEY="$FIREBASE_API_KEY" node scripts/generate-firebase-config.mjs
npx firebase-tools deploy --only hosting --project livestock-30e8d
```

The generated file is ignored by Git and must exist in `src/main/webapp` before
deploying Hosting. Do not commit it. For local browser testing, run the same generator
with the project's Web API key in your local environment.

## Key restrictions

In Google Cloud Console, restrict this browser key to the required Firebase APIs and
HTTP referrers for the production and approved preview domains. Keep Firebase Auth
authorized domains narrow. The API key is visible to browser users by design; never
treat it as a secret or rely on it for authorization.

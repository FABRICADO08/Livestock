# Firebase App Check rollout

Project: livestock-30e8d

App Check is integrated in both clients but intentionally remains in staged, non-enforced mode until the Firebase Console registrations and production verification below are complete.

## Web

1. In Firebase Console, open App Check for project livestock-30e8d.
2. Register the web app with the reCAPTCHA v3 provider.
3. Add the exact production Hosting domain and any approved preview domain to the reCAPTCHA site-key configuration.
4. Save the reCAPTCHA v3 site key as the GitHub Actions repository secret FIREBASE_APP_CHECK_SITE_KEY. It is public client configuration, not a private server credential.
5. Run the Firebase Hosting deployment workflow. The generated browser config includes the site key; it is not committed to Git.

## Android

1. Register Android app com.livestock.mobile in App Check and select Play Integrity.
2. Ensure the production app signing SHA-256 certificate is registered in the Firebase project / Play Integrity setup.
3. Debug builds use the Firebase App Check debug provider. Copy the debug token from Logcat and register it only under the App Check debug-token settings in Firebase Console. Never commit or share debug tokens.
4. Release builds use Play Integrity automatically.

## Enforcement gates

- Keep App Check enforcement disabled while validating both clients.
- Deploy the web site key and Android provider registration first.
- Verify authenticated callable requests from web and Android, including cold start and token refresh.
- Review App Check metrics for valid traffic and investigate rejected/unknown clients.
- Only then enable enforcement for each supported Firebase product in the Console, one product at a time.
- Before enabling enforcement on callable Functions, update their enforceAppCheck options and run the full emulator and production smoke-test matrix.

## Deployment coverage

The backend deployment workflow deploys Functions, Firestore rules, Firestore indexes, and Storage rules together. Hosting is deployed separately. Both production deployment workflows remain manual-dispatch only until the production cutover is approved.

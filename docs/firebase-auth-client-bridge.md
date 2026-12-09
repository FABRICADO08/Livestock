# Firebase Authentication client bridge

This is an incremental authentication rollout for the web and Android clients.

## Current behavior

- Both clients continue to use Google Identity Services / Credential Manager to
  obtain a Google ID token.
- Each client also attempts Firebase Authentication using that same Google
  credential.
- After Firebase sign-in, each client calls the trusted
  `provisionMyProfile` callable Function. The UID and identity metadata are
  derived by the Function from verified Firebase Auth claims.
- Firebase sign-in/provisioning is currently best-effort. If Firebase Auth or
  Functions are not enabled/deployed in the Firebase project, the existing
  Spring session sign-in continues to work as a compatibility bridge.
- Sign-out clears both Firebase Auth and the legacy server session.

## Required Firebase Console configuration

Before Firebase identity provisioning can succeed in production:

1. Enable the Google provider in Firebase Authentication.
2. Add the production Hosting domain and any approved preview domains to
   Authentication authorized domains.
3. Deploy the Cloud Functions from this repository.
4. Restrict the Firebase web API key to the required Firebase APIs and the
   approved web referrers.
5. Verify the Android OAuth client and SHA fingerprints for the registered
   `com.livestock.mobile` app.

## Explicit migration boundary

This PR does not claim that Firebase is the sole authentication or data
backend yet. The Spring session is still required by existing application
endpoints, and all domain data still uses the legacy API. The compatibility
bridge must not be removed until all domain workflows, authorization rules,
and web/Android parity checks have moved to Firebase and passed production
smoke tests. No historical data is imported.

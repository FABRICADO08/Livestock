import { onCall, HttpsError } from "firebase-functions/v2/https";

/**
 * Authenticated connectivity probe used by both clients while Firebase
 * integration is introduced. It deliberately exposes no business data.
 */
export const firebaseHealth = onCall({ enforceAppCheck: false }, (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Sign-in is required.");
  }

  return {
    ok: true,
    uid: request.auth.uid,
    serverTime: Date.now()
  };
});

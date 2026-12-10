import { initializeApp } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-app.js";
import { getAuth, GoogleAuthProvider, signInWithCredential, signOut } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-auth.js";
import { getFunctions, httpsCallable } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-functions.js";
import { initializeAppCheck, ReCaptchaV3Provider } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-app-check.js";

// Firebase Web configuration is public client metadata, not a server credential.
// The deploy step generates firebase-config.json from the deployment environment.
const configResponse = await fetch("/firebase-config.json", {
    cache: "no-store",
    headers: { Accept: "application/json" },
});
if (!configResponse.ok) {
    throw new Error("Firebase client configuration is missing. Set FIREBASE_API_KEY and run the Firebase config generation step before deployment.");
}
const firebaseConfig = await configResponse.json();
for (const field of ["apiKey", "authDomain", "projectId", "storageBucket", "messagingSenderId", "appId"]) {
    if (typeof firebaseConfig[field] !== "string" || !firebaseConfig[field]) {
        throw new Error(`Firebase client configuration is missing required field: ${field}`);
    }
}

export const app = initializeApp(firebaseConfig);

// App Check is staged: register the production reCAPTCHA v3 site key in the
// Firebase console and provide it as FIREBASE_APP_CHECK_SITE_KEY before enabling
// enforcement. Do not enforce App Check on Functions until both clients are
// registered and production traffic has been observed successfully.
if (typeof firebaseConfig.appCheckSiteKey === "string" && firebaseConfig.appCheckSiteKey.trim()) {
    initializeAppCheck(app, {
        provider: new ReCaptchaV3Provider(firebaseConfig.appCheckSiteKey.trim()),
        isTokenAutoRefreshEnabled: true,
    });
} else {
    console.warn("Firebase App Check is not initialized: FIREBASE_APP_CHECK_SITE_KEY is not configured.");
}

export const auth = getAuth(app);
const functions = getFunctions(app);

export async function establishFirebaseIdentity(googleIdToken) {
    const credential = GoogleAuthProvider.credential(googleIdToken);
    const result = await signInWithCredential(auth, credential);
    const provision = httpsCallable(functions, "provisionMyProfile");
    const profile = await provision();
    return { user: result.user, profile: profile.data };
}

export async function clearFirebaseIdentity() {
    if (auth.currentUser) {
        try {
            const notifications = await import("./firebase-notification-repository.js");
            await notifications.unregisterMyWebFcmToken();
        } catch (error) {
            console.info("Could not unregister the Web Push token during sign-out:", error.message);
        }
        await signOut(auth);
    }
}

window.livestockFirebaseSignOut = clearFirebaseIdentity;

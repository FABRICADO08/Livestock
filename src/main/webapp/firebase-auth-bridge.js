// Firebase is optional during the staged migration. If the runtime config has
// not yet been generated for this hosting environment, keep the legacy session
// logout path operational instead of failing the entire dashboard module.
import("./firebase-auth.js")
    .then(({ clearFirebaseIdentity }) => {
        window.livestockFirebaseSignOut = clearFirebaseIdentity;
    })
    .catch((error) => {
        console.warn("Firebase sign-out bridge is unavailable; using legacy logout.", error);
    });

import { initializeApp } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-app.js";
import { getAuth, GoogleAuthProvider, signInWithCredential, signOut } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-auth.js";
import { getFunctions, httpsCallable } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-functions.js";

const firebaseConfig = {
    apiKey: "AIzaSyCYcuMgPdYmcUQZQYNpKzKXCjoV3EhGWG8",
    authDomain: "livestock-30e8d.firebaseapp.com",
    projectId: "livestock-30e8d",
    storageBucket: "livestock-30e8d.firebasestorage.app",
    messagingSenderId: "1083066632992",
    appId: "1:1083066632992:web:ddec1cea2fe8eb6b4c2545",
    measurementId: "G-5D8Y8R4Z2P"
};

const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const functions = getFunctions(app);

export async function establishFirebaseIdentity(googleIdToken) {
    const credential = GoogleAuthProvider.credential(googleIdToken);
    const result = await signInWithCredential(auth, credential);
    const provision = httpsCallable(functions, "provisionMyProfile");
    const profile = await provision();
    return { user: result.user, profile: profile.data };
}

export async function clearFirebaseIdentity() {
    if (auth.currentUser) await signOut(auth);
}

// The existing Spring session remains a compatibility bridge until all
// application workflows have moved to Firebase and parity tests pass.
window.livestockFirebaseSignOut = clearFirebaseIdentity;

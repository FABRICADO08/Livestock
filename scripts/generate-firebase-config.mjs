import { mkdir, writeFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";

const apiKey = process.env.FIREBASE_API_KEY?.trim();
if (!apiKey) {
    throw new Error("FIREBASE_API_KEY is required. Supply the Firebase Web API key through the deployment environment.");
}

const config = {
    apiKey,
    authDomain: "livestock-30e8d.firebaseapp.com",
    projectId: "livestock-30e8d",
    storageBucket: "livestock-30e8d.firebasestorage.app",
    messagingSenderId: "1083066632992",
    appId: "1:1083066632992:web:ddec1cea2fe8eb6b4c2545",
    vapidKey: process.env.FIREBASE_VAPID_KEY?.trim() || "",
    appCheckSiteKey: process.env.FIREBASE_APP_CHECK_SITE_KEY?.trim() || "",
};

const output = resolve("src/main/webapp/firebase-config.json");
await mkdir(dirname(output), { recursive: true });
await writeFile(output, `${JSON.stringify(config, null, 2)}\n`, { flag: "w", mode: 0o600 });
console.log("Generated Firebase browser configuration.");

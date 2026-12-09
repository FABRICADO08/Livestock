import { app, auth } from "./firebase-auth.js";
import { collection, getDocs, getFirestore, query, where } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js";
import { getFunctions, httpsCallable } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-functions.js";
import { deleteToken, getMessaging, getToken, isSupported, onMessage } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-messaging.js";

const db = getFirestore();
const functions = getFunctions(app);
const uid = () => {
    if (!auth.currentUser) throw new Error("Firebase sign-in is required.");
    return auth.currentUser.uid;
};

export async function listMyNotifications() {
    const userId = uid();
    const result = await getDocs(query(
        collection(db, "notifications"),
        where("ownerUid", "==", userId)
    ));
    return result.docs.map(snapshot => {
        const data = snapshot.data();
        return {
            id: snapshot.id,
            type: data.type || "NOTIFICATION",
            title: data.title || "Notification",
            message: data.body || "",
            read: data.isRead === true,
            created_at: data.createdAt?.toDate?.().toISOString?.() || "",
            target_path: data.targetPath || ""
        };
    }).sort((a, b) => b.created_at.localeCompare(a.created_at));
}

export async function markMyNotificationRead(notificationId) {
    uid();
    await httpsCallable(functions, "markMyNotificationRead")({ notificationId });
}

export async function markAllMyNotificationsRead(notifications) {
    const unread = notifications.filter(item => !item.read);
    for (const item of unread) await markMyNotificationRead(item.id);
}

export async function registerMyWebFcmToken() {
    const userId = uid();
    if (!("serviceWorker" in navigator) || !("Notification" in window)) {
        throw new Error("This browser does not support Web Push notifications.");
    }
    if (!(await isSupported())) throw new Error("Firebase Messaging is not supported by this browser.");
    const response = await fetch("/firebase-config.json", { cache: "no-store" });
    if (!response.ok) throw new Error("Firebase browser configuration is unavailable.");
    const config = await response.json();
    if (!config.vapidKey) throw new Error("Web Push is not configured yet. Add FIREBASE_VAPID_KEY from Firebase Cloud Messaging settings.");
    const permission = Notification.permission === "granted"
        ? "granted"
        : await Notification.requestPermission();
    if (permission !== "granted") throw new Error("Browser notification permission was not granted.");
    const registration = await navigator.serviceWorker.register("/firebase-messaging-sw.js");
    const messaging = getMessaging(app);
    const token = await getToken(messaging, {
        vapidKey: config.vapidKey,
        serviceWorkerRegistration: registration
    });
    if (!token) throw new Error("Firebase did not return a Web Push token.");
    await httpsCallable(functions, "registerMyFcmToken")({ token, platform: "web" });
    return token;
}

export async function unregisterMyWebFcmToken() {
    if (!auth.currentUser || !(await isSupported())) return;
    const messaging = getMessaging(app);
    const response = await fetch("/firebase-config.json", { cache: "no-store" });
    if (!response.ok) return;
    const config = await response.json();
    if (!config.vapidKey) return;
    const token = await getToken(messaging, { vapidKey: config.vapidKey }).catch(() => null);
    if (token) await httpsCallable(functions, "unregisterMyFcmToken")({ token });
    await deleteToken(messaging);
}

export async function subscribeToForegroundNotifications(callback) {
    if (!(await isSupported())) return () => {};
    return onMessage(getMessaging(app), callback);
}

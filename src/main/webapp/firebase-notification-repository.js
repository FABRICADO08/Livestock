import { app, auth } from "./firebase-auth.js";
import { collection, getDocs, getFirestore, query, where } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js";
import { getFunctions, httpsCallable } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-functions.js";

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

/* Firebase Cloud Messaging service worker. Firebase config is generated at deploy time. */
importScripts("https://www.gstatic.com/firebasejs/12.6.0/firebase-app-compat.js");
importScripts("https://www.gstatic.com/firebasejs/12.6.0/firebase-messaging-compat.js");

self.addEventListener("install", event => event.waitUntil(self.skipWaiting()));
self.addEventListener("activate", event => event.waitUntil(self.clients.claim()));

const firebaseConfigReady = fetch("/firebase-config.json", { cache: "no-store" })
    .then(response => {
        if (!response.ok) throw new Error("Firebase config is unavailable.");
        return response.json();
    })
    .then(config => {
        if (!firebase.apps.length) firebase.initializeApp(config);
        const messaging = firebase.messaging();
        messaging.onBackgroundMessage(payload => {
            const title = payload.notification?.title || "Livestock reminder";
            const options = {
                body: payload.notification?.body || "You have a new farm notification.",
                icon: "/favicon.ico",
                data: {
                    targetPath: payload.data?.targetPath || "/index.html",
                    notificationId: payload.data?.notificationId || ""
                }
            };
            self.registration.showNotification(title, options);
        });
    })
    .catch(error => {
        console.error("Livestock background notifications are unavailable:", error);
    });

self.addEventListener("notificationclick", event => {
    event.notification.close();
    const requestedTarget = event.notification.data?.targetPath || "/index.html";
    const target = requestedTarget.startsWith("/index.html") ? requestedTarget : "/index.html";
    event.waitUntil(firebaseConfigReady.then(async () => {
        const windows = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
        const existing = windows.find(client => "focus" in client);
        if (existing) {
            await existing.focus();
            if ("navigate" in existing) await existing.navigate(target);
        } else {
            await self.clients.openWindow(target);
        }
    }));
});

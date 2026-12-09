import { createHash } from "node:crypto";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";

function requireUid(request: { auth?: { uid: string } | null }): string {
  if (!request.auth?.uid) throw new HttpsError("unauthenticated", "Sign-in is required.");
  return request.auth.uid;
}

function requiredText(value: unknown, label: string, max = 4096): string {
  if (typeof value !== "string" || !value.trim() || value.trim().length > max) {
    throw new HttpsError("invalid-argument", `${label} is invalid.`);
  }
  return value.trim();
}

export function notificationDocumentId(dedupeKey: string): string {
  return createHash("sha256").update(dedupeKey).digest("hex");
}


export function isPregnancyActive(
  confirmationDate: string,
  events: Array<{ eventType?: unknown; eventDate?: unknown; outcome?: unknown }>
): boolean {
  return !events.some(event => {
    if (typeof event.eventDate !== "string" || !/^\\d{4}-\\d{2}-\\d{2}$/.test(event.eventDate)) return false;
    if (event.eventType === "MATING") return event.eventDate > confirmationDate;
    if (event.eventType === "BIRTH") return event.eventDate >= confirmationDate;
    return event.eventType === "PREGNANCY_OUTCOME"
      && String(event.outcome || "").toUpperCase() !== "PREGNANT"
      && event.eventDate >= confirmationDate;
  });
}

function johannesburgDate(): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Africa/Johannesburg",
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).format(new Date());
}

function addDays(date: string, days: number): string {
  const value = new Date(`${date}T00:00:00.000Z`);
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}

async function createNotification(
  ownerUid: string,
  dedupeKey: string,
  notification: { type: string; title: string; body: string; targetPath: string }
): Promise<{ id: string; created: boolean }> {
  const db = getFirestore();
  const id = notificationDocumentId(`${ownerUid}|${dedupeKey}`);
  const ref = db.collection("notifications").doc(id);
  try {
    await ref.create({
      ownerUid,
      dedupeKey,
      ...notification,
      isRead: false,
      readAt: null,
      createdAt: FieldValue.serverTimestamp()
    });
    return { id, created: true };
  } catch (error) {
    const code = (error as { code?: number | string })?.code;
    if (code === 6 || code === "already-exists" || code === "ALREADY_EXISTS") {
      return { id, created: false };
    }
    throw error;
  }
}

async function sendPush(ownerUid: string, notificationId: string, title: string, body: string, targetPath: string): Promise<void> {
  const db = getFirestore();
  const tokenSnapshot = await db.collection("users").doc(ownerUid).collection("fcmTokens").get();
  const tokenDocs = tokenSnapshot.docs.filter(snapshot => typeof snapshot.data().token === "string");
  if (!tokenDocs.length) return;
  const tokens = tokenDocs.map(snapshot => snapshot.data().token as string);
  const response = await getMessaging().sendEachForMulticast({
    tokens,
    notification: { title, body },
    data: { notificationId, targetPath }
  });
  const invalid = tokenDocs.filter((snapshot, index) => {
    const result = response.responses[index];
    return !result.success && [
      "messaging/invalid-registration-token",
      "messaging/registration-token-not-registered"
    ].includes(result.error?.code || "");
  });
  if (invalid.length) {
    const batch = db.batch();
    invalid.forEach(snapshot => batch.delete(snapshot.ref));
    await batch.commit();
  }
}

export const registerMyFcmToken = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const token = requiredText(request.data?.token, "FCM token", 4096);
  const platform = request.data?.platform === "web" ? "web" : "android";
  const tokenId = createHash("sha256").update(token).digest("hex");
  await getFirestore().collection("users").doc(uid).collection("fcmTokens").doc(tokenId).set({
    token, platform,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp()
  }, { merge: true });
  return { ok: true };
});

export const unregisterMyFcmToken = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const token = requiredText(request.data?.token, "FCM token", 4096);
  const tokenId = createHash("sha256").update(token).digest("hex");
  await getFirestore().collection("users").doc(uid).collection("fcmTokens").doc(tokenId).delete();
  return { ok: true };
});

export const markMyNotificationRead = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const notificationId = requiredText(request.data?.notificationId, "Notification ID", 128);
  const ref = getFirestore().collection("notifications").doc(notificationId);
  const snapshot = await ref.get();
  if (!snapshot.exists || snapshot.data()?.ownerUid !== uid) {
    throw new HttpsError("not-found", "Notification not found.");
  }
  await ref.update({ isRead: true, readAt: FieldValue.serverTimestamp() });
  return { ok: true };
});

/** Daily health follow-up and medication stock/expiry reminders. */
export const scheduledLivestockReminders = onSchedule({
  schedule: "every day 08:00",
  timeZone: "Africa/Johannesburg",
  region: "us-central1"
}, async () => {
  const db = getFirestore();
  const today = johannesburgDate();
  const dueRecords = await db.collectionGroup("healthRecords")
    .where("nextDueDate", "<=", today).get();

  for (const recordSnapshot of dueRecords.docs) {
    const record = recordSnapshot.data();
    const animalRef = recordSnapshot.ref.parent.parent;
    if (!animalRef || typeof record.nextDueDate !== "string") continue;
    const animalSnapshot = await animalRef.get();
    const animal = animalSnapshot.data();
    const ownerUid = animal?.ownerUid;
    if (typeof ownerUid !== "string" || !ownerUid) continue;
    const animalLabel = String(animal.idTag || animalRef.id);
    const type = String(record.type || "Health follow-up");
    const key = `health-due:${animalRef.id}:${recordSnapshot.id}:${record.nextDueDate}`;
    const notification = {
      type: "HEALTH_DUE",
      title: "Health follow-up due",
      body: `${type} is due for animal ${animalLabel}.`,
      targetPath: `/animal/${animalRef.id}/health`
    };
    const created = await createNotification(ownerUid, key, notification);
    if (created.created) await sendPush(ownerUid, created.id, notification.title, notification.body, notification.targetPath);
  }

  const stockSnapshot = await db.collection("medicationStocks").get();
  for (const stockDoc of stockSnapshot.docs) {
    const stock = stockDoc.data();
    const ownerUid = stock.ownerUid;
    if (typeof ownerUid !== "string" || !ownerUid) continue;
    const product = String(stock.productName || "Medication");
    const batch = String(stock.batchNumber || stockDoc.id);
    const quantity = Number(stock.quantity || 0);
    const threshold = Number(stock.lowStockThreshold || 0);
    const expiryDate = String(stock.expiryDate || "");
    const alerts: Array<{ key: string; type: string; title: string; body: string }> = [];
    if (quantity <= threshold) {
      alerts.push({
        key: `low-stock:${stockDoc.id}:${quantity}`,
        type: "LOW_STOCK",
        title: "Medication stock is low",
        body: `${product} (batch ${batch}) has ${quantity} ${String(stock.unit || "")} remaining.`
      });
    }
    if (expiryDate && expiryDate <= addDays(today, 30)) {
      alerts.push({
        key: `expiry:${stockDoc.id}:${expiryDate}`,
        type: "MEDICATION_EXPIRY",
        title: expiryDate < today ? "Medication batch expired" : "Medication batch expiring soon",
        body: `${product} (batch ${batch}) expires on ${expiryDate}.`
      });
    }
    for (const alert of alerts) {
      const notification = { ...alert, targetPath: "/medications" };
      const created = await createNotification(ownerUid, alert.key, notification);
      if (created.created) await sendPush(ownerUid, created.id, notification.title, notification.body, notification.targetPath);
    }
  }

  const expectedBirths = await db.collectionGroup("breedingRecords")
    .where("eventType", "==", "PREGNANCY_CONFIRMATION").get();
  for (const confirmationSnapshot of expectedBirths.docs) {
    const confirmation = confirmationSnapshot.data();
    const expectedDate = confirmation.expectedBirthDate;
    const confirmationDate = confirmation.eventDate;
    const animalRef = confirmationSnapshot.ref.parent.parent;
    if (!animalRef || typeof expectedDate !== "string" || typeof confirmationDate !== "string"
        || expectedDate > addDays(today, 60)) continue;
    const animalSnapshot = await animalRef.get();
    const animal = animalSnapshot.data();
    const ownerUid = animal?.ownerUid;
    if (typeof ownerUid !== "string" || !ownerUid) continue;
    const eventsSnapshot = await animalRef.collection("breedingRecords").get();
    const events = eventsSnapshot.docs.map(snapshot => snapshot.data());
    if (!isPregnancyActive(confirmationDate, events)) continue;
    const animalLabel = String(animal.idTag || animalRef.id);
    const days = Math.floor((Date.parse(`${expectedDate}T00:00:00.000Z`) - Date.parse(`${today}T00:00:00.000Z`)) / 86400000);
    const notification = {
      type: "EXPECTED_BIRTH",
      title: days < 0 ? "Expected birth is overdue" : "Expected birth approaching",
      body: days < 0
        ? `The expected birth for animal ${animalLabel} was ${Math.abs(days)} day(s) ago.`
        : `The expected birth for animal ${animalLabel} is in ${days} day(s).`,
      targetPath: `/animals/${animalRef.id}/breeding`
    };
    const key = `expected-birth:${animalRef.id}:${confirmationSnapshot.id}:${expectedDate}`;
    const created = await createNotification(ownerUid, key, notification);
    if (created.created) await sendPush(ownerUid, created.id, notification.title, notification.body, notification.targetPath);
  }
});

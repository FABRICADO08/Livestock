import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { initializeApp } from "firebase-admin/app";
import { onCall, HttpsError } from "firebase-functions/v2/https";

initializeApp();

interface UserProfile {
  uid: string;
  email?: unknown;
  displayName?: unknown;
  photoURL?: unknown;
  role?: unknown;
  [key: string]: unknown;
}

/** Authenticated connectivity probe used during the staged migration. */
export const firebaseHealth = onCall({ enforceAppCheck: false }, (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Sign-in is required.");
  return { ok: true, uid: request.auth.uid, serverTime: Date.now() };
});

/**
 * Creates the caller profile on first use. The role is always initialized
 * to USER and is never accepted from the client. Existing roles are kept
 * unchanged; role elevation requires a separately audited admin workflow.
 */
export const provisionMyProfile = onCall({ enforceAppCheck: false }, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Sign-in is required.");

  const uid = request.auth.uid;
  const token = request.auth.token;
  const email = typeof token.email === "string" ? token.email.trim().toLowerCase() : "";
  const displayName = typeof token.name === "string" ? token.name.trim().slice(0, 120) : "";
  const photoURL = typeof token.picture === "string" ? token.picture : "";
  const db = getFirestore();
  const profileRef = db.collection("users").doc(uid);

  const profile: UserProfile = await db.runTransaction(async (transaction): Promise<UserProfile> => {
    const snapshot = await transaction.get(profileRef);
    if (snapshot.exists) {
      const existing = snapshot.data() ?? {};
      const updates: Record<string, unknown> = { lastLoginAt: FieldValue.serverTimestamp() };
      if (email) updates.email = email;
      if (displayName) updates.displayName = displayName;
      if (photoURL) updates.photoURL = photoURL;
      transaction.set(profileRef, updates, { merge: true });
      return { ...existing, ...updates, uid };
    }

    const created = {
      uid, email, displayName, photoURL, role: "USER",
      createdAt: FieldValue.serverTimestamp(),
      lastLoginAt: FieldValue.serverTimestamp()
    };
    transaction.create(profileRef, created);
    return { ...created, uid };
  });

  return {
    uid,
    email: typeof profile.email === "string" ? profile.email : "",
    displayName: typeof profile.displayName === "string" ? profile.displayName : "",
    photoURL: typeof profile.photoURL === "string" ? profile.photoURL : "",
    role: typeof profile.role === "string" ? profile.role : "USER"
  };
});

export {
  auditHealthRecordCreated,
  auditHealthRecordUpdated,
  auditHealthRecordDeleted
} from "./healthAudit.js";

export {
  createMedicationStock,
  updateMedicationStock,
  adjustMedicationStock,
  recordAnimalTreatment,
  updateAnimalTreatment,
  deleteAnimalHealthRecord
} from "./medication.js";

export {
  registerMyFcmToken,
  unregisterMyFcmToken,
  markMyNotificationRead,
  scheduledLivestockReminders
} from "./notifications.js";

export {
  auditWeightRecordCreated,
  auditWeightRecordUpdated
} from "./weightAudit.js";


export { createBreedingRecord, deleteBreedingRecord } from "./breeding.js";


export {
  createFarmTransaction,
  updateFarmTransaction,
  deleteFarmTransaction,
  replaceFarmTransactionAllocations,
  createAnimalValuation,
  deleteAnimalValuation
} from "./finance.js";

export { createFarmInventoryItem, updateFarmInventoryItem, recordFarmInventoryMovement } from "./inventory.js";

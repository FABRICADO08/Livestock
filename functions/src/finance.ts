import { FieldValue, Firestore, Transaction, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

type Request = { auth?: { uid: string } | null; data?: Record<string, unknown> };

function uidOf(request: Request): string {
  if (!request.auth?.uid) throw new HttpsError("unauthenticated", "Sign-in is required.");
  return request.auth.uid;
}
function fail(message: string): never { throw new HttpsError("invalid-argument", message); }
function text(value: unknown, label: string, max: number): string {
  if (typeof value !== "string" || !value.trim() || value.trim().length > max) fail(`${label} is required and must be at most ${max} characters.`);
  return value.trim();
}
function optionalText(value: unknown, max: number): string | null {
  if (value == null || value === "") return null;
  if (typeof value !== "string" || value.trim().length > max) fail("A text field is invalid or too long.");
  return value.trim() || null;
}
function isoDate(value: unknown, label: string): string {
  const date = text(value, label, 10);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) fail(`${label} must use YYYY-MM-DD.`);
  const parsed = new Date(`${date}T00:00:00.000Z`);
  if (!Number.isFinite(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== date) fail(`${label} is not a real calendar date.`);
  return date;
}
export function amountMinor(value: unknown): number {
  const raw = typeof value === "number" ? String(value) : typeof value === "string" ? value.trim() : "";
  if (!/^(?:0|[1-9]\d{0,11})(?:\.\d{1,2})?$/.test(raw)) fail("Amount must be a positive value with at most two decimal places.");
  const [whole, fraction = ""] = raw.split(".");
  const minor = Number(whole) * 100 + Number((fraction + "00").slice(0, 2));
  if (!Number.isSafeInteger(minor) || minor <= 0) fail("Amount must be greater than zero and within the supported limit.");
  return minor;
}
function currencyCode(value: unknown): string {
  const code = (typeof value === "string" ? value.trim().toUpperCase() : "ZAR") || "ZAR";
  if (!/^[A-Z]{3}$/.test(code)) fail("Currency must be a three-letter ISO code.");
  return code;
}
function transactionFields(data: Record<string, unknown>) {
  const type = text(data.type, "Transaction type", 10).toUpperCase();
  if (!["INCOME", "EXPENSE"].includes(type)) fail("Transaction type must be INCOME or EXPENSE.");
  return {
    type,
    transactionDate: isoDate(data.transactionDate, "Transaction date"),
    amountMinor: amountMinor(data.amount),
    currency: currencyCode(data.currency),
    category: text(data.category, "Category", 80),
    description: optionalText(data.description, 2000),
    paymentMethod: optionalText(data.paymentMethod, 80),
    supplier: optionalText(data.supplier, 180),
    livestockId: optionalText(data.livestockId, 128)
  };
}
async function requireOwnedAnimal(db: Firestore, transaction: Transaction, animalId: string, uid: string) {
  const ref = db.collection("animals").doc(animalId);
  const snapshot = await transaction.get(ref);
  if (!snapshot.exists || snapshot.data()?.ownerUid !== uid) {
    throw new HttpsError("not-found", "Animal not found.");
  }
  return ref;
}

export const createFarmTransaction = onCall({ enforceAppCheck: false }, async request => {
  const uid = uidOf(request);
  const fields = transactionFields(request.data ?? {});
  const db = getFirestore();
  const ref = db.collection("financeTransactions").doc();
  await db.runTransaction(async transaction => {
    if (fields.livestockId) await requireOwnedAnimal(db, transaction, fields.livestockId, uid);
    transaction.create(ref, {
      ownerUid: uid, createdByUid: uid, ...fields,
      createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
    });
  });
  return { id: ref.id };
});

export const updateFarmTransaction = onCall({ enforceAppCheck: false }, async request => {
  const uid = uidOf(request);
  const transactionId = text(request.data?.transactionId, "Transaction ID", 128);
  const fields = transactionFields(request.data ?? {});
  const db = getFirestore();
  const ref = db.collection("financeTransactions").doc(transactionId);
  await db.runTransaction(async transaction => {
    const [snapshot, allocationSnapshot] = await Promise.all([
      transaction.get(ref),
      transaction.get(db.collection("financeAllocations").where("transactionId", "==", transactionId))
    ]);
    const existing = snapshot.data();
    if (!snapshot.exists || existing?.ownerUid !== uid) throw new HttpsError("not-found", "Transaction not found.");
    const allocations = allocationSnapshot.docs;
    const allocatedTotal = allocations.reduce((sum, item) => sum + Number(item.data().amountMinor || 0), 0);
    if (allocatedTotal > fields.amountMinor) fail("Transaction amount cannot be lower than its existing animal allocations.");
    if (allocations.length && fields.livestockId) {
      throw new HttpsError("failed-precondition", "Remove group allocations before assigning a transaction directly to one animal.");
    }
    if (fields.livestockId) await requireOwnedAnimal(db, transaction, fields.livestockId, uid);
    transaction.update(ref, { ...fields, updatedAt: FieldValue.serverTimestamp() });
  });
  return { ok: true };
});

export const deleteFarmTransaction = onCall({ enforceAppCheck: false }, async request => {
  const uid = uidOf(request);
  const transactionId = text(request.data?.transactionId, "Transaction ID", 128);
  const db = getFirestore();
  const ref = db.collection("financeTransactions").doc(transactionId);
  await db.runTransaction(async transaction => {
    const [snapshot, allocations] = await Promise.all([
      transaction.get(ref),
      transaction.get(db.collection("financeAllocations").where("transactionId", "==", transactionId))
    ]);
    if (!snapshot.exists || snapshot.data()?.ownerUid !== uid) throw new HttpsError("not-found", "Transaction not found.");
    if (!allocations.empty) throw new HttpsError("failed-precondition", "Remove animal allocations before deleting this transaction.");
    transaction.delete(ref);
  });
  return { ok: true };
});

export const replaceFarmTransactionAllocations = onCall({ enforceAppCheck: false }, async request => {
  const uid = uidOf(request);
  const transactionId = text(request.data?.transactionId, "Transaction ID", 128);
  const raw = request.data?.allocations;
  if (!Array.isArray(raw) || raw.length > 100) fail("Allocations must be an array with at most 100 entries.");
  const normalized = raw.map((item: unknown) => {
    if (!item || typeof item !== "object") fail("Each allocation must include an animal and amount.");
    const value = item as Record<string, unknown>;
    return { livestockId: text(value.livestockId, "Animal ID", 128), amountMinor: amountMinor(value.amount) };
  });
  const ids = normalized.map(item => item.livestockId);
  if (new Set(ids).size !== ids.length) fail("An animal can only be allocated once per transaction.");
  const total = normalized.reduce((sum, item) => sum + item.amountMinor, 0);
  if (!Number.isSafeInteger(total)) fail("Allocation total exceeds the supported limit.");
  const db = getFirestore();
  const transactionRef = db.collection("financeTransactions").doc(transactionId);
  let unallocatedMinor = 0;
  await db.runTransaction(async transaction => {
    const [transactionSnapshot, existingSnapshot] = await Promise.all([
      transaction.get(transactionRef),
      transaction.get(db.collection("financeAllocations").where("transactionId", "==", transactionId))
    ]);
    const existing = transactionSnapshot.data();
    if (!transactionSnapshot.exists || existing?.ownerUid !== uid) throw new HttpsError("not-found", "Transaction not found.");
    if (existing.livestockId) throw new HttpsError("failed-precondition", "This transaction is already linked directly to an animal.");
    if (total > Number(existing.amountMinor)) fail("Total animal allocations cannot exceed the transaction amount.");
    unallocatedMinor = Number(existing.amountMinor) - total;
    const animalRefs = normalized.map(item => db.collection("animals").doc(item.livestockId));
    const animalSnapshots = await Promise.all(animalRefs.map(ref => transaction.get(ref)));
    animalSnapshots.forEach((snapshot, index) => {
      if (!snapshot.exists || snapshot.data()?.ownerUid !== uid) {
        throw new HttpsError("permission-denied", "All allocated animals must belong to your herd.");
      }
    });
    existingSnapshot.docs.forEach(snapshot => transaction.delete(snapshot.ref));
    normalized.forEach(item => {
      const ref = db.collection("financeAllocations").doc();
      transaction.create(ref, {
        ownerUid: uid, transactionId, livestockId: item.livestockId,
        amountMinor: item.amountMinor, currency: existing.currency,
        createdAt: FieldValue.serverTimestamp()
      });
    });
    transaction.update(transactionRef, { updatedAt: FieldValue.serverTimestamp() });
  });
  return { allocatedTotalMinor: total, unallocatedMinor };
});

export const createAnimalValuation = onCall({ enforceAppCheck: false }, async request => {
  const uid = uidOf(request);
  const data = request.data ?? {};
  const livestockId = text(data.livestockId, "Animal ID", 128);
  const estimatedValueMinor = amountMinor(data.estimatedValue);
  const currency = currencyCode(data.currency);
  const valuationDate = isoDate(data.valuationDate, "Valuation date");
  const source = text(data.source, "Valuation source", 180);
  const db = getFirestore();
  const ref = db.collection("animalValuations").doc();
  await db.runTransaction(async transaction => {
    await requireOwnedAnimal(db, transaction, livestockId, uid);
    transaction.create(ref, {
      ownerUid: uid, createdByUid: uid, livestockId, estimatedValueMinor,
      currency, valuationDate, source,
      createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
    });
  });
  return { id: ref.id };
});

export const deleteAnimalValuation = onCall({ enforceAppCheck: false }, async request => {
  const uid = uidOf(request);
  const valuationId = text(request.data?.valuationId, "Valuation ID", 128);
  const db = getFirestore();
  const ref = db.collection("animalValuations").doc(valuationId);
  await db.runTransaction(async transaction => {
    const snapshot = await transaction.get(ref);
    if (!snapshot.exists || snapshot.data()?.ownerUid !== uid) throw new HttpsError("not-found", "Valuation not found.");
    transaction.delete(ref);
  });
  return { ok: true };
});

import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

const MOVEMENT_TYPES = ["RECEIPT", "USAGE", "ADJUSTMENT", "WASTAGE"] as const;
type MovementType = typeof MOVEMENT_TYPES[number];

function requireUid(request: { auth?: { uid: string } | null }): string {
  if (!request.auth?.uid) throw new HttpsError("unauthenticated", "Sign-in is required.");
  return request.auth.uid;
}
function text(value: unknown, label: string, max = 180): string {
  if (typeof value !== "string" || !value.trim() || value.trim().length > max) {
    throw new HttpsError("invalid-argument", `${label} is required and must be at most ${max} characters.`);
  }
  return value.trim();
}
function optionalText(value: unknown, label: string, max = 255): string | null {
  if (value == null || value === "") return null;
  if (typeof value !== "string" || value.trim().length > max) {
    throw new HttpsError("invalid-argument", `${label} is invalid or too long.`);
  }
  return value.trim() || null;
}
function quantity(value: unknown, label: string, min = 0): number {
  if (typeof value !== "number" || !Number.isFinite(value) || value < min || value > 100000000) {
    throw new HttpsError("invalid-argument", `${label} must be a finite number between ${min} and 100000000.`);
  }
  return value;
}
function optionalDate(value: unknown, label: string): string | null {
  if (value == null || value === "") return null;
  const candidate = text(value, label, 10);
  if (!/^\\d{4}-\\d{2}-\\d{2}$/.test(candidate)) throw new HttpsError("invalid-argument", `${label} must use YYYY-MM-DD.`);
  const date = new Date(`${candidate}T00:00:00.000Z`);
  if (!Number.isFinite(date.getTime()) || date.toISOString().slice(0, 10) !== candidate) {
    throw new HttpsError("invalid-argument", `${label} is not a real calendar date.`);
  }
  return candidate;
}
export function validateFarmInventoryMovement(type: string, delta: number): void {
  if (!MOVEMENT_TYPES.includes(type as MovementType)) throw new Error("Unsupported inventory movement type.");
  if (!Number.isFinite(delta) || delta === 0) throw new Error("A non-zero finite quantity change is required.");
  if (type === "RECEIPT" && delta < 0) throw new Error("Receipts must increase stock.");
  if ((type === "USAGE" || type === "WASTAGE") && delta > 0) throw new Error(`${type} must decrease stock.`);
}
export function calculateFarmInventoryBalance(opening: number, movements: number[]): number {
  if (!Number.isFinite(opening) || opening < 0 || movements.some(value => !Number.isFinite(value))) {
    throw new Error("Inventory quantities must be finite and opening stock cannot be negative.");
  }
  const balance = movements.reduce((total, value) => total + value, opening);
  if (balance < -1e-9) throw new Error("Inventory balance cannot be negative.");
  return Math.max(0, balance);
}

/** Creates an owner-scoped inventory item and records its opening balance atomically. */
export const createFarmInventoryItem = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const data = request.data ?? {};
  const name = text(data.name, "Item name");
  const category = text(data.category, "Category", 40).toUpperCase();
  if (!["FEED", "FARM_SUPPLY"].includes(category)) throw new HttpsError("invalid-argument", "Category must be FEED or FARM_SUPPLY; medicines are managed in Medication.");
  const unit = text(data.unit, "Unit", 32);
  const openingQuantity = quantity(data.openingQuantity ?? 0, "Opening quantity");
  const reorderLevel = quantity(data.reorderLevel ?? 0, "Reorder level");
  const supplier = optionalText(data.supplier, "Supplier");
  const expiryDate = optionalDate(data.expiryDate, "Expiry date");
  const db = getFirestore();
  const itemRef = db.collection("farmInventoryItems").doc();
  await db.runTransaction(async transaction => {
    transaction.create(itemRef, {
      ownerUid: uid, name, category, unit, quantity: openingQuantity, reorderLevel,
      supplier, expiryDate, active: true,
      createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
    });
    if (openingQuantity > 0) {
      const movementRef = itemRef.collection("movements").doc();
      transaction.create(movementRef, {
        ownerUid: uid, type: "OPENING_BALANCE", quantityDelta: openingQuantity,
        quantityAfter: openingQuantity, note: "Opening balance", actorUid: uid,
        campId: null, groupId: null, changedAt: FieldValue.serverTimestamp()
      });
    }
  });
  return { id: itemRef.id };
});

/** Updates item metadata only; quantity can only change through the movement ledger. */
export const updateFarmInventoryItem = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const data = request.data ?? {};
  const itemId = text(data.itemId, "Inventory item ID", 128);
  const name = text(data.name, "Item name");
  const category = text(data.category, "Category", 40).toUpperCase();
  if (!["FEED", "FARM_SUPPLY"].includes(category)) throw new HttpsError("invalid-argument", "Category must be FEED or FARM_SUPPLY.");
  const unit = text(data.unit, "Unit", 32);
  const reorderLevel = quantity(data.reorderLevel ?? 0, "Reorder level");
  const supplier = optionalText(data.supplier, "Supplier");
  const expiryDate = optionalDate(data.expiryDate, "Expiry date");
  const itemRef = getFirestore().collection("farmInventoryItems").doc(itemId);
  await getFirestore().runTransaction(async transaction => {
    const snapshot = await transaction.get(itemRef);
    if (!snapshot.exists || snapshot.data()?.ownerUid !== uid) throw new HttpsError("not-found", "Inventory item not found.");
    transaction.update(itemRef, { name, category, unit, reorderLevel, supplier, expiryDate, updatedAt: FieldValue.serverTimestamp() });
  });
  return { ok: true };
});

/** Appends a receipt, usage, adjustment or wastage and updates the materialized balance atomically. */
export const recordFarmInventoryMovement = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const data = request.data ?? {};
  const itemId = text(data.itemId, "Inventory item ID", 128);
  const type = text(data.type, "Movement type", 32).toUpperCase();
  const delta = quantity(data.quantityDelta, "Quantity change", -100000000);
  try { validateFarmInventoryMovement(type, delta); }
  catch (error) { throw new HttpsError("invalid-argument", error instanceof Error ? error.message : "Invalid movement."); }
  const note = optionalText(data.note, "Note", 500);
  const campId = type === "USAGE" ? optionalText(data.campId, "Camp ID", 128) : null;
  const groupId = type === "USAGE" ? optionalText(data.groupId, "Group ID", 128) : null;
  const db = getFirestore();
  const itemRef = db.collection("farmInventoryItems").doc(itemId);
  const movementRef = itemRef.collection("movements").doc();
  await db.runTransaction(async transaction => {
    const snapshot = await transaction.get(itemRef);
    const item = snapshot.data();
    if (!snapshot.exists || item?.ownerUid !== uid) throw new HttpsError("not-found", "Inventory item not found.");
    if (item.active === false) throw new HttpsError("failed-precondition", "This inventory item is archived.");
    if (type === "USAGE" && item.expiryDate && String(item.expiryDate) < new Date().toISOString().slice(0, 10)) {
      throw new HttpsError("failed-precondition", "Expired stock cannot be used.");
    }
    const current = quantity(item.quantity, "Current quantity");
    const next = current + delta;
    if (next < -1e-9) throw new HttpsError("failed-precondition", "The movement would make stock negative.");
    const balance = Math.max(0, next);
    transaction.update(itemRef, { quantity: balance, updatedAt: FieldValue.serverTimestamp() });
    transaction.create(movementRef, {
      ownerUid: uid, type, quantityDelta: delta, quantityAfter: balance,
      note, actorUid: uid, campId, groupId, changedAt: FieldValue.serverTimestamp()
    });
  });
  return { id: movementRef.id };
});

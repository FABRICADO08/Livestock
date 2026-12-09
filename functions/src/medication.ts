import { DocumentData, DocumentReference, FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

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

function optionalText(value: unknown, max = 5000): string | null {
  if (value == null || value === "") return null;
  if (typeof value !== "string" || value.trim().length > max) {
    throw new HttpsError("invalid-argument", "A text field is invalid or too long.");
  }
  return value.trim() || null;
}

function number(value: unknown, label: string, minimum = 0, maximum = 100000): number {
  if (typeof value !== "number" || !Number.isFinite(value) || value < minimum || value > maximum) {
    throw new HttpsError("invalid-argument", `${label} must be between ${minimum} and ${maximum}.`);
  }
  return value;
}

function isoDate(value: unknown, label: string): string {
  const candidate = text(value, label, 10);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(candidate)) {
    throw new HttpsError("invalid-argument", `${label} must use YYYY-MM-DD.`);
  }
  const date = new Date(`${candidate}T00:00:00.000Z`);
  if (!Number.isFinite(date.getTime()) || date.toISOString().slice(0, 10) !== candidate) {
    throw new HttpsError("invalid-argument", `${label} is not a real calendar date.`);
  }
  return candidate;
}

export function calculateWithdrawalReleaseDate(date: string, days: number): string | null {
  if (!Number.isInteger(days) || days < 0 || days > 3650) {
    throw new HttpsError("invalid-argument", "Withdrawal days must be a whole number between 0 and 3650.");
  }
  if (days === 0) return null;
  const value = new Date(`${date}T00:00:00.000Z`);
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}

function withdrawalDays(value: unknown, label: string): number {
  const days = value == null ? 0 : number(value, label, 0, 3650);
  if (!Number.isInteger(days)) throw new HttpsError("invalid-argument", `${label} must be a whole number.`);
  return days;
}

/** Creates a stock batch and records its opening balance in one transaction. */
export const createMedicationStock = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const data = request.data ?? {};
  const productName = text(data.productName, "Product name");
  const batchNumber = text(data.batchNumber, "Batch number", 100);
  const unit = text(data.unit, "Unit", 32);
  const expiryDate = isoDate(data.expiryDate, "Expiry date");
  const quantity = number(data.quantity, "Opening quantity", 0, 100000);
  const lowStockThreshold = data.lowStockThreshold == null ? 0 : number(data.lowStockThreshold, "Low-stock threshold");
  const supplier = optionalText(data.supplier, 255);
  const db = getFirestore();
  const stockRef = db.collection("medicationStocks").doc();
  const movementRef = stockRef.collection("movements").doc();

  await db.runTransaction(async transaction => {
    transaction.create(stockRef, {
      ownerUid: uid, productName, batchNumber, unit, expiryDate, quantity,
      lowStockThreshold, supplier,
      createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
    });
    transaction.create(movementRef, {
      ownerUid: uid, type: "OPENING_BALANCE", quantityDelta: quantity,
      quantityAfter: quantity, note: "Opening stock", actorUid: uid,
      changedAt: FieldValue.serverTimestamp()
    });
  });
  return { id: stockRef.id };
});

/** Updates batch metadata without allowing clients to overwrite the balance. */
export const updateMedicationStock = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const data = request.data ?? {};
  const stockId = text(data.stockId, "Stock ID", 128);
  const productName = text(data.productName, "Product name");
  const batchNumber = text(data.batchNumber, "Batch number", 100);
  const unit = text(data.unit, "Unit", 32);
  const expiryDate = isoDate(data.expiryDate, "Expiry date");
  const lowStockThreshold = data.lowStockThreshold == null ? 0 : number(data.lowStockThreshold, "Low-stock threshold");
  const supplier = optionalText(data.supplier, 255);
  const db = getFirestore();
  const stockRef = db.collection("medicationStocks").doc(stockId);
  await db.runTransaction(async transaction => {
    const snapshot = await transaction.get(stockRef);
    if (!snapshot.exists || snapshot.data()?.ownerUid !== uid) {
      throw new HttpsError("not-found", "Medication stock not found.");
    }
    transaction.update(stockRef, {
      productName, batchNumber, unit, expiryDate, lowStockThreshold, supplier,
      updatedAt: FieldValue.serverTimestamp()
    });
  });
  return { ok: true };
});

/** Applies a receipt, adjustment or wastage without allowing a negative balance. */
export const adjustMedicationStock = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const data = request.data ?? {};
  const stockId = text(data.stockId, "Stock ID", 128);
  const type = text(data.type, "Movement type", 32);
  if (!["RECEIPT", "ADJUSTMENT", "WASTAGE"].includes(type)) {
    throw new HttpsError("invalid-argument", "Movement type must be RECEIPT, ADJUSTMENT or WASTAGE.");
  }
  const delta = number(data.quantityDelta, "Quantity change", -100000, 100000);
  if (delta === 0 || (type === "RECEIPT" && delta < 0) || (type === "WASTAGE" && delta > 0)) {
    throw new HttpsError("invalid-argument", "Quantity change does not match the movement type.");
  }
  const note = optionalText(data.note, 500);
  const db = getFirestore();
  const stockRef = db.collection("medicationStocks").doc(stockId);
  const movementRef = stockRef.collection("movements").doc();

  await db.runTransaction(async transaction => {
    const snapshot = await transaction.get(stockRef);
    const stock = snapshot.data();
    if (!snapshot.exists || stock?.ownerUid !== uid) throw new HttpsError("not-found", "Medication stock not found.");
    const current = number(stock.quantity, "Current quantity");
    const next = current + delta;
    if (next < 0) throw new HttpsError("failed-precondition", "The adjustment would make stock negative.");
    transaction.update(stockRef, { quantity: next, updatedAt: FieldValue.serverTimestamp() });
    transaction.create(movementRef, {
      ownerUid: uid, type, quantityDelta: delta, quantityAfter: next,
      note, actorUid: uid, changedAt: FieldValue.serverTimestamp()
    });
  });
  return { ok: true };
});

/** Records treatment and medication consumption atomically, including withdrawal release dates. */
export const recordAnimalTreatment = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const data = request.data ?? {};
  const animalId = text(data.animalId, "Animal ID", 128);
  const type = text(data.type, "Health record type", 32);
  if (!["Treatment", "Deworming"].includes(type)) {
    throw new HttpsError("invalid-argument", "This operation is for Treatment or Deworming records.");
  }
  const recordDate = isoDate(data.recordDate, "Record date");
  const nextDueDate = data.nextDueDate ? isoDate(data.nextDueDate, "Next due date") : null;
  const meatDays = withdrawalDays(data.meatWithdrawalDays, "Meat withdrawal days");
  const milkDays = withdrawalDays(data.milkWithdrawalDays, "Milk withdrawal days");
  const medicationName = optionalText(data.medicationName, 180);
  const vet = optionalText(data.vet, 255);
  const notes = optionalText(data.notes, 5000);
  const stockId = data.stockId ? text(data.stockId, "Stock ID", 128) : null;
  const quantityUsed = stockId ? number(data.quantityUsed, "Quantity used", 0.000001, 100000) : null;
  if (!stockId && data.quantityUsed != null) {
    throw new HttpsError("invalid-argument", "Select a medication batch before entering a stock quantity.");
  }

  const db = getFirestore();
  const animalRef = db.collection("animals").doc(animalId);
  const recordRef = animalRef.collection("healthRecords").doc();
  const stockRef = stockId ? db.collection("medicationStocks").doc(stockId) : null;
  const movementRef = stockRef?.collection("movements").doc() ?? null;

  await db.runTransaction(async transaction => {
    const animalSnapshot = await transaction.get(animalRef);
    const animal = animalSnapshot.data();
    if (!animalSnapshot.exists || animal?.ownerUid !== uid) {
      throw new HttpsError("not-found", "Animal not found.");
    }

    let stock: DocumentData | undefined;
    if (stockRef) {
      const stockSnapshot = await transaction.get(stockRef);
      stock = stockSnapshot.data();
      if (!stockSnapshot.exists || stock?.ownerUid !== uid) {
        throw new HttpsError("not-found", "Medication batch not found.");
      }
      if (String(stock.expiryDate) < recordDate) {
        throw new HttpsError("failed-precondition", "The selected medication batch was expired on the treatment date.");
      }
      if (Number(stock.quantity) < Number(quantityUsed)) {
        throw new HttpsError("failed-precondition", "There is not enough medication stock for this treatment.");
      }
    }

    const medication = stockRef ? stock : undefined;
    const medicationBatch = medication?.batchNumber ?? null;
    const medicationUnit = medication?.unit ?? null;
    const medicationLabel = medicationName || medication?.productName || null;
    const releaseMeat = calculateWithdrawalReleaseDate(recordDate, meatDays);
    const releaseMilk = calculateWithdrawalReleaseDate(recordDate, milkDays);

    transaction.create(recordRef, {
      createdByUid: uid, type, recordDate, vet, notes, nextDueDate,
      medicationId: stockRef?.id ?? null,
      medicationName: medicationLabel,
      medicationBatch,
      quantityUsed,
      quantityUnit: medicationUnit,
      meatWithdrawalDays: meatDays,
      milkWithdrawalDays: milkDays,
      meatReleaseDate: releaseMeat,
      milkReleaseDate: releaseMilk,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });

    if (stockRef && movementRef && medication) {
      const nextQuantity = Number(medication.quantity) - Number(quantityUsed);
      transaction.update(stockRef, { quantity: nextQuantity, updatedAt: FieldValue.serverTimestamp() });
      transaction.create(movementRef, {
        ownerUid: uid, type: "TREATMENT_USAGE", quantityDelta: -Number(quantityUsed),
        quantityAfter: nextQuantity, animalId, healthRecordId: recordRef.id,
        note: `${type} · ${animalId}`, actorUid: uid,
        changedAt: FieldValue.serverTimestamp()
      });
    }
    transaction.update(animalRef, { updatedAt: FieldValue.serverTimestamp() });
  });
  return { id: recordRef.id };
});

/** Updates an unlinked treatment/deworming record and recalculates withdrawal release dates. */
export const updateAnimalTreatment = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const data = request.data ?? {};
  const animalId = text(data.animalId, "Animal ID", 128);
  const recordId = text(data.recordId, "Health record ID", 128);
  const type = text(data.type, "Health record type", 32);
  if (!["Treatment", "Deworming"].includes(type)) {
    throw new HttpsError("invalid-argument", "This operation is for Treatment or Deworming records.");
  }
  const recordDate = isoDate(data.recordDate, "Record date");
  const nextDueDate = data.nextDueDate ? isoDate(data.nextDueDate, "Next due date") : null;
  const meatDays = withdrawalDays(data.meatWithdrawalDays, "Meat withdrawal days");
  const milkDays = withdrawalDays(data.milkWithdrawalDays, "Milk withdrawal days");
  const medicationName = optionalText(data.medicationName, 180);
  const vet = optionalText(data.vet, 255);
  const notes = optionalText(data.notes, 5000);
  const db = getFirestore();
  const animalRef = db.collection("animals").doc(animalId);
  const recordRef = animalRef.collection("healthRecords").doc(recordId);

  await db.runTransaction(async transaction => {
    const animalSnapshot = await transaction.get(animalRef);
    if (!animalSnapshot.exists || animalSnapshot.data()?.ownerUid !== uid) {
      throw new HttpsError("not-found", "Animal not found.");
    }
    const recordSnapshot = await transaction.get(recordRef);
    const record = recordSnapshot.data();
    if (!recordSnapshot.exists || record?.createdByUid !== uid) {
      throw new HttpsError("not-found", "Health record not found.");
    }
    if (typeof record.medicationId === "string" && record.medicationId) {
      throw new HttpsError("failed-precondition", "Stock-linked treatment records cannot be edited. Delete and re-record to reverse stock safely.");
    }
    transaction.update(recordRef, {
      type, recordDate, nextDueDate, vet, notes, medicationName,
      medicationId: null, medicationBatch: null, quantityUsed: null, quantityUnit: null,
      meatWithdrawalDays: meatDays, milkWithdrawalDays: milkDays,
      meatReleaseDate: calculateWithdrawalReleaseDate(recordDate, meatDays),
      milkReleaseDate: calculateWithdrawalReleaseDate(recordDate, milkDays),
      updatedAt: FieldValue.serverTimestamp()
    });
    transaction.update(animalRef, { updatedAt: FieldValue.serverTimestamp() });
  });
  return { ok: true };
});

/** Deletes a treatment and restores any linked stock in the same transaction. */
export const deleteAnimalHealthRecord = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const animalId = text(request.data?.animalId, "Animal ID", 128);
  const recordId = text(request.data?.recordId, "Health record ID", 128);
  const reason = optionalText(request.data?.reason, 500);
  const db = getFirestore();
  const animalRef = db.collection("animals").doc(animalId);
  const recordRef = animalRef.collection("healthRecords").doc(recordId);

  await db.runTransaction(async transaction => {
    const animalSnapshot = await transaction.get(animalRef);
    const animal = animalSnapshot.data();
    if (!animalSnapshot.exists || animal?.ownerUid !== uid) throw new HttpsError("not-found", "Animal not found.");
    const recordSnapshot = await transaction.get(recordRef);
    const record = recordSnapshot.data();
    if (!recordSnapshot.exists || record?.createdByUid !== uid) throw new HttpsError("not-found", "Health record not found.");

    const stockId = typeof record.medicationId === "string" ? record.medicationId : null;
    let stockRef: DocumentReference | null = null;
    let movementRef: DocumentReference | null = null;
    let stock: DocumentData | undefined;
    if (stockId) {
      if (!reason) throw new HttpsError("failed-precondition", "A reason is required because deleting this record restores medication stock.");
      stockRef = db.collection("medicationStocks").doc(stockId);
      const stockSnapshot = await transaction.get(stockRef);
      stock = stockSnapshot.data();
      if (!stockSnapshot.exists || stock?.ownerUid !== uid) {
        throw new HttpsError("failed-precondition", "Linked medication stock is unavailable; the health record was not deleted.");
      }
      movementRef = stockRef.collection("movements").doc();
    }

    if (stockRef && movementRef && stock) {
      const restored = Number(stock.quantity) + Number(record.quantityUsed || 0);
      transaction.update(stockRef, { quantity: restored, updatedAt: FieldValue.serverTimestamp() });
      transaction.create(movementRef, {
        ownerUid: uid, type: "TREATMENT_REVERSAL", quantityDelta: Number(record.quantityUsed || 0),
        quantityAfter: restored, animalId, healthRecordId: recordId,
        note: `Treatment record deleted; stock restored. Reason: ${reason}`, actorUid: uid,
        changedAt: FieldValue.serverTimestamp()
      });
    }
    transaction.delete(recordRef);
    transaction.update(animalRef, { updatedAt: FieldValue.serverTimestamp() });
  });
  return { ok: true };
});

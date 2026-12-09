import { auth } from "./firebase-auth.js";
import {
    collection, doc, getDoc, getDocs, getFirestore, orderBy, query,
    serverTimestamp, setDoc, deleteDoc, runTransaction
} from "https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js";

const db = getFirestore();
const allowedTypes = new Set(["Vaccination", "Treatment", "Checkup", "Deworming", "Diagnosis", "Vet Visit"]);
const uid = () => {
    if (!auth.currentUser) throw new Error("Firebase sign-in is required.");
    return auth.currentUser.uid;
};
const nullable = value => value === "" || value === undefined ? null : value;

async function assertAnimalOwner(animalId) {
    const userId = uid();
    const snapshot = await getDoc(doc(db, "animals", animalId));
    if (!snapshot.exists() || snapshot.data().ownerUid !== userId) throw new Error("Animal not found.");
    return userId;
}

function toViewModel(snapshot) {
    const d = snapshot.data();
    return {
        id: snapshot.id, type: d.type, record_date: d.recordDate,
        vet: d.vet || "", notes: d.notes || "", next_due_date: d.nextDueDate || null,
        medication_id: null, medication_name: d.medicationName || null,
        medication_batch: null, quantity_used: null, quantity_unit: null,
        meat_withdrawal_days: d.meatWithdrawalDays || 0,
        milk_withdrawal_days: d.milkWithdrawalDays || 0,
        meat_release_date: null, milk_release_date: null,
        meat_withdrawal_active: false, milk_withdrawal_active: false
    };
}

export async function listMyHealthRecords(animalId) {
    await assertAnimalOwner(animalId);
    const records = await getDocs(query(
        collection(db, "animals", animalId, "healthRecords"),
        orderBy("recordDate", "desc")
    ));
    return records.docs.map(toViewModel);
}

export async function saveMyHealthRecord(animalId, recordId, input) {
    const userId = await assertAnimalOwner(animalId);
    const type = String(input.type || "").trim();
    const recordDate = String(input.record_date || "").trim();
    const nextDueDate = nullable(input.next_due_date);
    if (!allowedTypes.has(type)) throw new Error("Choose a supported health record type.");
    if (!/^\d{4}-\d{2}-\d{2}$/.test(recordDate)) throw new Error("Enter a valid record date.");
    if (nextDueDate && !/^\d{4}-\d{2}-\d{2}$/.test(nextDueDate)) throw new Error("Enter a valid next due date.");
    const meatDays = Number(input.meat_withdrawal_days ?? 0);
    const milkDays = Number(input.milk_withdrawal_days ?? 0);
    if (!Number.isInteger(meatDays) || meatDays < 0 || meatDays > 3650
        || !Number.isInteger(milkDays) || milkDays < 0 || milkDays > 3650) {
        throw new Error("Withdrawal days must be whole numbers between 0 and 3650.");
    }
    if (input.medication_id) throw new Error("Medication stock deductions are not available until trusted treatment transactions are deployed.");

    const ref = recordId
        ? doc(db, "animals", animalId, "healthRecords", recordId)
        : doc(collection(db, "animals", animalId, "healthRecords"));
    const parentRef = doc(db, "animals", animalId);
    await runTransaction(db, async transaction => {
        const parent = await transaction.get(parentRef);
        if (!parent.exists() || parent.data().ownerUid !== userId) throw new Error("Animal not found.");
        const existing = recordId ? await transaction.get(ref) : null;
        if (recordId && (!existing?.exists() || existing.data().createdByUid !== userId)) {
            throw new Error("Health record not found.");
        }
        const values = {
            createdByUid: userId, type, recordDate,
            vet: nullable(String(input.vet || "").trim()),
            notes: nullable(String(input.notes || "").trim()),
            nextDueDate, medicationId: null,
            medicationName: nullable(String(input.medication_name || "").trim()),
            medicationBatch: null, quantityUsed: null, quantityUnit: null,
            meatWithdrawalDays: meatDays, milkWithdrawalDays: milkDays,
            meatReleaseDate: null, milkReleaseDate: null,
            updatedAt: serverTimestamp()
        };
        if (recordId) transaction.set(ref, values, { merge: true });
        else transaction.set(ref, { ...values, createdAt: serverTimestamp() });
        if (type === "Vaccination") {
            transaction.update(parentRef, {
                vaccinationStatus: "Vaccinated",
                updatedAt: serverTimestamp()
            });
        }
    });
    return ref.id;
}

export async function deleteMyHealthRecord(animalId, recordId) {
    const userId = await assertAnimalOwner(animalId);
    const ref = doc(db, "animals", animalId, "healthRecords", recordId);
    const snapshot = await getDoc(ref);
    if (!snapshot.exists() || snapshot.data().createdByUid !== userId) throw new Error("Health record not found.");
    await deleteDoc(ref);
}

export async function listMyHealthRecordAudit(animalId, recordId) {
    await assertAnimalOwner(animalId);
    const entries = await getDocs(query(
        collection(db, "animals", animalId, "healthRecordAudit"),
        orderBy("changedAt", "desc")
    ));
    return entries.docs.map(snapshot => {
        const value = snapshot.data();
        return {
            id: snapshot.id,
            action: value.action,
            actor_uid: value.actorUid,
            changed_at: value.changedAt?.toDate?.().toISOString?.() || "",
            before: value.before || null,
            after: value.after || null
        };
    }).filter(entry => entry.id && entries.docs.some(snapshot =>
        snapshot.id === entry.id && snapshot.data().recordId === recordId
    ));
}

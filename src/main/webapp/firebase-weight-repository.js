import { auth } from "./firebase-auth.js";
import {
    collection, doc, getDoc, getDocs, getFirestore, query, orderBy,
    serverTimestamp, setDoc, updateDoc
} from "https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js";

const db = getFirestore();
const uid = () => {
    if (!auth.currentUser) throw new Error("Firebase sign-in is required.");
    return auth.currentUser.uid;
};

async function assertAnimalOwner(animalId) {
    const userId = uid();
    const snapshot = await getDoc(doc(db, "animals", animalId));
    if (!snapshot.exists() || snapshot.data().ownerUid !== userId) throw new Error("Animal not found.");
    return userId;
}

export async function listMyWeightRecords(animalId) {
    await assertAnimalOwner(animalId);
    const [records, audit] = await Promise.all([
        getDocs(collection(db, "animals", animalId, "weightRecords")),
        getDocs(query(
            collection(db, "animals", animalId, "weightRecordAudit"),
            orderBy("changedAt", "desc")
        ))
    ]);
    return records.docs
        .filter(snapshot => snapshot.data().deleted !== true)
        .map(snapshot => {
            const data = snapshot.data();
            const changeHistory = audit.docs
                .filter(entry => entry.data().recordId === snapshot.id)
                .map(entry => {
                    const value = entry.data();
                    return {
                        action: value.action,
                        changed_at: value.changedAt?.toDate?.().toISOString?.() || "",
                        before: value.before || null,
                        after: value.after || null
                    };
                });
            return {
                id: snapshot.id,
                livestock_id: animalId,
                weight: Number(data.weight),
                unit: data.unit || "kg",
                weight_kg: Number(data.weightKg),
                measured_at: data.measuredAt || "",
                notes: data.notes || null,
                source: data.source || null,
                created_at: data.createdAt?.toDate?.().toISOString?.() || "",
                updated_at: data.updatedAt?.toDate?.().toISOString?.() || "",
                change_history: changeHistory
            };
        });
}

export async function saveMyWeightRecord(animalId, recordId, input) {
    const userId = await assertAnimalOwner(animalId);
    const weight = Number(input.weight);
    const unit = String(input.unit || "kg").trim().toLowerCase();
    const measuredAt = String(input.measured_at || "").trim();
    if (!Number.isFinite(weight) || weight <= 0 || weight > 100000) throw new Error("Weight must be greater than zero.");
    if (!["kg", "lb"].includes(unit)) throw new Error("Weight unit must be kg or lb.");
    if (!/^\d{4}-\d{2}-\d{2}$/.test(measuredAt) || new Date(`${measuredAt}T00:00:00.000Z`).toISOString().slice(0, 10) !== measuredAt) {
        throw new Error("Measurement date must be a valid YYYY-MM-DD date.");
    }
    if (measuredAt > new Date().toISOString().slice(0, 10)) {
        throw new Error("Measurement date cannot be in the future.");
    }
    const weightKg = unit === "kg" ? weight : weight * 0.45359237;
    const ref = recordId
        ? doc(db, "animals", animalId, "weightRecords", recordId)
        : doc(collection(db, "animals", animalId, "weightRecords"));
    const payload = {
        createdByUid: userId,
        weight,
        unit,
        weightKg,
        measuredAt,
        notes: input.notes ? String(input.notes).trim().slice(0, 5000) : null,
        source: input.source ? String(input.source).trim().slice(0, 120) : null,
        updatedAt: serverTimestamp()
    };
    if (recordId) {
        const existing = await getDoc(ref);
        if (!existing.exists() || existing.data().createdByUid !== userId || existing.data().deleted === true) {
            throw new Error("Weight record not found.");
        }
        await setDoc(ref, payload, { merge: true });
    } else {
        await setDoc(ref, {
            ...payload,
            createdAt: serverTimestamp(),
            deleted: false,
            deletedAt: null,
            deletedByUid: null
        });
    }
    return ref.id;
}

export async function removeMyWeightRecord(animalId, recordId) {
    const userId = await assertAnimalOwner(animalId);
    const ref = doc(db, "animals", animalId, "weightRecords", recordId);
    const snapshot = await getDoc(ref);
    if (!snapshot.exists() || snapshot.data().createdByUid !== userId || snapshot.data().deleted === true) {
        throw new Error("Weight record not found.");
    }
    await updateDoc(ref, {
        deleted: true,
        deletedAt: serverTimestamp(),
        deletedByUid: userId,
        updatedAt: serverTimestamp()
    });
}

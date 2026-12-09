import { app, auth } from "./firebase-auth.js";
import { getFirestore, collection, doc, getDoc, getDocs, orderBy, query } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js";
import { getFunctions, httpsCallable } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-functions.js";

const db = getFirestore();
const functions = getFunctions(app);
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

export async function listMyBreedingRecords(animalId) {
    await assertAnimalOwner(animalId);
    const snapshot = await getDocs(query(
        collection(db, "animals", animalId, "breedingRecords"),
        orderBy("eventDate", "desc")
    ));
    return snapshot.docs.map(item => {
        const data = item.data();
        return {
            id: item.id,
            livestock_id: animalId,
            event_type: data.eventType || "",
            event_date: data.eventDate || "",
            expected_birth_date: data.expectedBirthDate || null,
            sire_id: data.sireId || null,
            outcome: data.outcome || null,
            offspring_ids: Array.isArray(data.offspringIds) ? data.offspringIds : [],
            notes: data.notes || null
        };
    });
}

export async function createMyBreedingRecord(animalId, input) {
    await assertAnimalOwner(animalId);
    const result = await httpsCallable(functions, "createBreedingRecord")({
        animalId,
        eventType: input.event_type,
        eventDate: input.event_date,
        expectedBirthDate: input.expected_birth_date || null,
        sireId: input.sire_id || null,
        outcome: input.outcome || null,
        offspringIds: input.offspring_ids || [],
        notes: input.notes || null
    });
    return result.data.id;
}

export async function deleteMyBreedingRecord(animalId, recordId) {
    await assertAnimalOwner(animalId);
    await httpsCallable(functions, "deleteBreedingRecord")({ animalId, recordId });
}

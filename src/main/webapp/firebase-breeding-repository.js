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

function localFarmDate() {
    return new Intl.DateTimeFormat("en-CA", {
        timeZone: "Africa/Johannesburg", year: "numeric", month: "2-digit", day: "2-digit"
    }).format(new Date());
}

function plusDays(date, days) {
    const value = new Date(`${date}T00:00:00.000Z`);
    value.setUTCDate(value.getUTCDate() + days);
    return value.toISOString().slice(0, 10);
}

export async function listMyExpectedBirths() {
    const userId = uid();
    const today = localFarmDate();
    const windowEnd = plusDays(today, 60);
    const animals = await getDocs(query(collection(db, "animals"), where("ownerUid", "==", userId)));
    const due = [];
    for (const animalSnapshot of animals.docs) {
        const animal = animalSnapshot.data();
        const eventsSnapshot = await getDocs(collection(db, "animals", animalSnapshot.id, "breedingRecords"));
        const events = eventsSnapshot.docs.map(snapshot => ({ id: snapshot.id, ...snapshot.data() }));
        for (const confirmation of events.filter(event =>
            event.eventType === "PREGNANCY_CONFIRMATION"
            && typeof event.expectedBirthDate === "string"
            && event.expectedBirthDate <= windowEnd
        )) {
            const ended = events.some(event => {
                if (typeof event.eventDate !== "string") return false;
                if (event.eventType === "MATING") return event.eventDate > confirmation.eventDate;
                if (event.eventType === "BIRTH") return event.eventDate >= confirmation.eventDate;
                return event.eventType === "PREGNANCY_OUTCOME"
                    && String(event.outcome || "").toUpperCase() !== "PREGNANT"
                    && event.eventDate >= confirmation.eventDate;
            });
            if (ended) continue;
            const expected = confirmation.expectedBirthDate;
            const days = Math.floor((Date.parse(`${expected}T00:00:00.000Z`) - Date.parse(`${today}T00:00:00.000Z`)) / 86400000);
            due.push({
                livestock_id: animalSnapshot.id,
                animal: `${animal.species || "Animal"} · ${animal.idTag || animalSnapshot.id}`,
                expected_birth_date: expected,
                days_until_due: days,
                sire_id: confirmation.sireId || null,
                link: `animals?livestockId=${animalSnapshot.id}&expected=${expected}`
            });
        }
    }
    return due.sort((a, b) => a.expected_birth_date.localeCompare(b.expected_birth_date));
}

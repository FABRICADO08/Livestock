import { DocumentData, DocumentReference, FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

type CallableRequest = { auth?: { uid: string } | null; data?: Record<string, unknown> };

function requireUid(request: CallableRequest): string {
  if (!request.auth?.uid) throw new HttpsError("unauthenticated", "Sign-in is required.");
  return request.auth.uid;
}

function requiredText(value: unknown, label: string, max = 128): string {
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

function parseDate(value: unknown, label: string): string {
  const date = requiredText(value, label, 10);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) {
    throw new HttpsError("invalid-argument", `${label} must use YYYY-MM-DD.`);
  }
  const parsed = new Date(`${date}T00:00:00.000Z`);
  if (!Number.isFinite(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== date) {
    throw new HttpsError("invalid-argument", `${label} is not a real calendar date.`);
  }
  return date;
}

function fail(message: string): never {
  throw new HttpsError("invalid-argument", message);
}

function johannesburgDate(): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Africa/Johannesburg",
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).format(new Date());
}


export function latestEventDate(events: DocumentData[], type: string, cutoff: string): string | null {
  return events
    .filter(event => event.eventType === type && typeof event.eventDate === "string" && event.eventDate <= cutoff)
    .map(event => String(event.eventDate))
    .sort()
    .at(-1) ?? null;
}

export function inferredSire(events: DocumentData[], cutoff: string): string | null {
  const candidate = events
    .filter(event =>
      ["MATING", "PREGNANCY_CONFIRMATION"].includes(String(event.eventType))
      && typeof event.eventDate === "string" && event.eventDate <= cutoff
      && typeof event.sireId === "string" && event.sireId
    )
    .sort((a, b) => String(a.eventDate).localeCompare(String(b.eventDate)))
    .at(-1)?.sireId;
  return typeof candidate === "string" ? candidate : null;
}

function parentBornBefore(parent: DocumentData, eventDate: string, relation: string): void {
  if (typeof parent.dateOfBirth !== "string" || !parent.dateOfBirth) return;
  const dob = parseDate(parent.dateOfBirth, `The selected ${relation} has an invalid date of birth`);
  if (dob >= eventDate) fail(`The selected ${relation} must be born before the recorded event.`);
}

function assertSameHerdSpecies(animal: DocumentData, uid: string, species: unknown, relation: string): void {
  if (animal.ownerUid !== uid) throw new HttpsError("permission-denied", `The selected ${relation} must belong to your herd.`);
  if (typeof species !== "string" || typeof animal.species !== "string"
      || animal.species.toLowerCase() !== species.toLowerCase()) {
    fail(`The ${relation} must be the same species.`);
  }
}

export const createBreedingRecord = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const data = request.data ?? {};
  const animalId = requiredText(data.animalId, "Animal ID");
  const eventType = requiredText(data.eventType, "Event type", 40).toUpperCase();
  const allowed = ["HEAT", "MATING", "PREGNANCY_CONFIRMATION", "PREGNANCY_OUTCOME", "BIRTH"];
  if (!allowed.includes(eventType)) fail("Event type is not supported.");
  const eventDate = parseDate(data.eventDate, "Event date");
  const today = johannesburgDate();
  if (eventDate > today) fail("Event date cannot be in the future.");
  const expectedBirthDate = data.expectedBirthDate == null || data.expectedBirthDate === ""
    ? null : parseDate(data.expectedBirthDate, "Expected birth date");
  const outcome = data.outcome == null || data.outcome === "" ? null : requiredText(data.outcome, "Outcome", 40).toUpperCase();
  const notes = optionalText(data.notes, 5000);
  const offspringIds = data.offspringIds == null ? [] : data.offspringIds;
  if (!Array.isArray(offspringIds) || offspringIds.some(id => typeof id !== "string" || !id.trim())
      || new Set(offspringIds).size !== offspringIds.length) {
    fail("Offspring list contains an invalid or duplicate animal.");
  }
  const normalizedOffspringIds = (offspringIds as string[]).map(id => id.trim());
  if (normalizedOffspringIds.length > 30) fail("A single birth event can link at most 30 offspring.");
  if (eventType === "BIRTH" && normalizedOffspringIds.length === 0) fail("Select at least one registered offspring for this birth.");
  if (eventType !== "BIRTH" && normalizedOffspringIds.length > 0) fail("Offspring can only be linked on a birth event.");
  if (eventType === "PREGNANCY_CONFIRMATION" && !expectedBirthDate) fail("Expected birth date is required for pregnancy confirmation.");
  if (eventType !== "PREGNANCY_CONFIRMATION" && expectedBirthDate) fail("Expected birth date can only be set on pregnancy confirmation.");
  if (expectedBirthDate && expectedBirthDate <= eventDate) fail("Expected birth date must be after confirmation date.");
  if (eventType === "PREGNANCY_OUTCOME") {
    if (!["PREGNANT", "ABORTED", "STILLBORN", "COMPLICATION", "OTHER"].includes(outcome || "")) {
      fail("Pregnancy outcome is not supported.");
    }
  } else if (outcome) fail("Outcome can only be set on a pregnancy outcome event.");

  const db = getFirestore();
  const animalRef = db.collection("animals").doc(animalId);
  const recordsCollection = animalRef.collection("breedingRecords");
  const recordRef = recordsCollection.doc();

  await db.runTransaction(async transaction => {
    const [damSnapshot, previousSnapshot] = await Promise.all([
      transaction.get(animalRef),
      transaction.get(recordsCollection)
    ]);
    const dam = damSnapshot.data();
    if (!damSnapshot.exists || dam?.ownerUid !== uid) throw new HttpsError("not-found", "Animal not found.");
    if (String(dam.gender || "").toUpperCase() !== "FEMALE") fail("Breeding records must be attached to a female animal (dam).");
    parentBornBefore(dam, eventDate, "dam");
    const previous = previousSnapshot.docs.map(snapshot => snapshot.data());
    const latestMating = latestEventDate(previous, "MATING", eventDate);
    const latestConfirmation = latestEventDate(previous, "PREGNANCY_CONFIRMATION", eventDate);
    if (eventType === "PREGNANCY_CONFIRMATION" && !latestMating) {
      fail("Record a mating event before confirming a pregnancy.");
    }
    if (["BIRTH", "PREGNANCY_OUTCOME"].includes(eventType) && (!latestMating || !latestConfirmation)) {
      fail("Record a mating event and pregnancy confirmation before its outcome or birth.");
    }
    if (["BIRTH", "PREGNANCY_OUTCOME"].includes(eventType) && latestMating! > latestConfirmation!) {
      fail("Record pregnancy confirmation after the latest mating event.");
    }

    let sireId = data.sireId == null || data.sireId === "" ? null : requiredText(data.sireId, "Sire ID");
    if (!sireId && eventType !== "HEAT") sireId = inferredSire(previous, eventDate);
    if (eventType === "MATING" && !sireId) fail("Select a sire animal when recording a mating event.");
    if (sireId === animalId) fail("Dam and sire must be different animals.");

    let sire: DocumentData | undefined;
    if (sireId) {
      const sireSnapshot = await transaction.get(db.collection("animals").doc(sireId));
      sire = sireSnapshot.data();
      if (!sireSnapshot.exists || !sire) throw new HttpsError("not-found", "Selected sire was not found.");
      assertSameHerdSpecies(sire, uid, dam.species, "sire");
      if (String(sire.gender || "").toUpperCase() !== "MALE") fail("The selected sire must be male.");
      parentBornBefore(sire, eventDate, "sire");
    }

    const offspringSnapshots = await Promise.all(normalizedOffspringIds.map(id =>
      transaction.get(db.collection("animals").doc(id))
    ));
    const offspring: Array<{ ref: DocumentReference; data: DocumentData }> = [];
    for (let index = 0; index < offspringSnapshots.length; index++) {
      const snapshot = offspringSnapshots[index];
      const child = snapshot.data();
      if (!snapshot.exists || !child) throw new HttpsError("not-found", "A selected offspring animal was not found.");
      assertSameHerdSpecies(child, uid, dam.species, "offspring");
      if (snapshot.id === animalId || snapshot.id === sireId) fail("A parent cannot be linked as its own offspring.");
      if (child.dateOfBirth !== eventDate) fail("Each offspring date of birth must match the recorded birth date.");
      if (child.damId && child.damId !== animalId) fail("Offspring is already linked to a different dam.");
      if (sireId && child.sireId && child.sireId !== sireId) fail("Offspring is already linked to a different sire.");
      offspring.push({ ref: snapshot.ref, data: child });
    }

    transaction.create(recordRef, {
      createdByUid: uid,
      eventType,
      eventDate,
      expectedBirthDate,
      sireId,
      outcome,
      notes,
      offspringIds: normalizedOffspringIds,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });
    for (const child of offspring) {
      transaction.update(child.ref, {
        damId: animalId,
        ...(sireId ? { sireId } : {}),
        updatedAt: FieldValue.serverTimestamp()
      });
    }
    transaction.update(animalRef, { updatedAt: FieldValue.serverTimestamp() });
  });
  return { id: recordRef.id };
});

export const deleteBreedingRecord = onCall({ enforceAppCheck: false }, async request => {
  const uid = requireUid(request);
  const animalId = requiredText(request.data?.animalId, "Animal ID");
  const recordId = requiredText(request.data?.recordId, "Breeding record ID");
  const db = getFirestore();
  const animalRef = db.collection("animals").doc(animalId);
  const recordRef = animalRef.collection("breedingRecords").doc(recordId);
  await db.runTransaction(async transaction => {
    const [animalSnapshot, recordSnapshot] = await Promise.all([
      transaction.get(animalRef),
      transaction.get(recordRef)
    ]);
    if (!animalSnapshot.exists || animalSnapshot.data()?.ownerUid !== uid) {
      throw new HttpsError("not-found", "Animal not found.");
    }
    if (!recordSnapshot.exists || recordSnapshot.data()?.createdByUid !== uid) {
      throw new HttpsError("not-found", "Breeding record not found.");
    }
    transaction.delete(recordRef);
    transaction.update(animalRef, { updatedAt: FieldValue.serverTimestamp() });
  });
  return { ok: true };
});

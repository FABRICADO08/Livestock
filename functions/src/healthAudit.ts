import { FieldValue, getFirestore } from "firebase-admin/firestore";
import {
  onDocumentCreated,
  onDocumentDeleted,
  onDocumentUpdated
} from "firebase-functions/v2/firestore";

const SAFE_FIELDS = [
  "type", "recordDate", "vet", "notes", "nextDueDate", "medicationName",
  "medicationBatch", "quantityUsed", "quantityUnit", "meatWithdrawalDays",
  "milkWithdrawalDays", "meatReleaseDate", "milkReleaseDate"
] as const;

export function sanitizeHealthRecord(data: Record<string, unknown> | undefined): Record<string, unknown> | null {
  if (!data) return null;
  const safe: Record<string, unknown> = {};
  for (const field of SAFE_FIELDS) {
    const value = data[field];
    if (typeof value === "string" || typeof value === "number" || typeof value === "boolean" || value === null) {
      safe[field] = value;
    }
  }
  return safe;
}

type AuditAction = "CREATED" | "UPDATED" | "DELETED";

async function appendHealthAudit(
  eventId: string,
  animalId: string,
  recordId: string,
  action: AuditAction,
  before: Record<string, unknown> | undefined,
  after: Record<string, unknown> | undefined
): Promise<void> {
  const actorUid = String(after?.createdByUid ?? before?.createdByUid ?? "");
  if (!actorUid) throw new Error("Health audit event has no verified creator UID.");
  const db = getFirestore();
  await db.collection("animals").doc(animalId)
    .collection("healthRecordAudit").doc(eventId).set({
      eventId,
      action,
      actorUid,
      recordId,
      before: sanitizeHealthRecord(before),
      after: sanitizeHealthRecord(after),
      changedAt: FieldValue.serverTimestamp()
    });
}

export const auditHealthRecordCreated = onDocumentCreated(
  "animals/{animalId}/healthRecords/{recordId}",
  async event => {
    const after = event.data?.data();
    if (!after) return;
    await appendHealthAudit(event.id, event.params.animalId, event.params.recordId, "CREATED", undefined, after);
  }
);

export const auditHealthRecordUpdated = onDocumentUpdated(
  "animals/{animalId}/healthRecords/{recordId}",
  async event => {
    await appendHealthAudit(
      event.id, event.params.animalId, event.params.recordId, "UPDATED",
      event.data?.before.data(), event.data?.after.data()
    );
  }
);

export const auditHealthRecordDeleted = onDocumentDeleted(
  "animals/{animalId}/healthRecords/{recordId}",
  async event => {
    const before = event.data?.data();
    if (!before) return;
    await appendHealthAudit(event.id, event.params.animalId, event.params.recordId, "DELETED", before, undefined);
  }
);

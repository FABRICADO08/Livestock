import { FieldValue } from "firebase-admin/firestore";
import { onDocumentCreated, onDocumentUpdated } from "firebase-functions/v2/firestore";

const SAFE_FIELDS = ["weight", "unit", "weightKg", "measuredAt", "notes", "source", "deleted"] as const;

function sanitizeWeightRecord(data: Record<string, unknown> | undefined): Record<string, unknown> | null {
  if (!data) return null;
  const result: Record<string, unknown> = {};
  for (const field of SAFE_FIELDS) {
    const value = data[field];
    if (typeof value === "string" || typeof value === "number" || typeof value === "boolean" || value === null) {
      result[field] = value;
    }
  }
  return result;
}

async function appendWeightAudit(
  eventId: string,
  animalId: string,
  recordId: string,
  action: "CREATED" | "UPDATED",
  before: Record<string, unknown> | undefined,
  after: Record<string, unknown> | undefined
): Promise<void> {
  const actorUid = String(after?.createdByUid ?? before?.createdByUid ?? "");
  if (!actorUid) throw new Error("Weight audit event has no verified creator UID.");
  const { getFirestore } = await import("firebase-admin/firestore");
  await getFirestore().collection("animals").doc(animalId)
    .collection("weightRecordAudit").doc(eventId).set({
      eventId,
      action,
      actorUid,
      recordId,
      before: sanitizeWeightRecord(before),
      after: sanitizeWeightRecord(after),
      changedAt: FieldValue.serverTimestamp()
    });
}

export const auditWeightRecordCreated = onDocumentCreated(
  "animals/{animalId}/weightRecords/{recordId}",
  async event => {
    const after = event.data?.data();
    if (!after) return;
    await appendWeightAudit(event.id, event.params.animalId, event.params.recordId, "CREATED", undefined, after);
  }
);

export const auditWeightRecordUpdated = onDocumentUpdated(
  "animals/{animalId}/weightRecords/{recordId}",
  async event => {
    await appendWeightAudit(
      event.id, event.params.animalId, event.params.recordId, "UPDATED",
      event.data?.before.data(), event.data?.after.data()
    );
  }
);

import { test } from "node:test";
import assert from "node:assert/strict";
import { sanitizeHealthRecord } from "../lib/healthAudit.js";

test("health audit snapshots include only approved animal-health fields", () => {
  const safe = sanitizeHealthRecord({
    type: "Treatment",
    recordDate: "2026-12-09",
    vet: "Dr Example",
    notes: "Routine check",
    nextDueDate: "2027-01-09",
    medicationName: "Dewormer",
    meatWithdrawalDays: 7,
    milkWithdrawalDays: 2,
    createdByUid: "private-uid",
    ownerUid: "private-owner",
    email: "person@example.test",
    password: "never-store",
    serviceAccount: { private_key: "never-store" }
  });
  assert.deepEqual(safe, {
    type: "Treatment",
    recordDate: "2026-12-09",
    vet: "Dr Example",
    notes: "Routine check",
    nextDueDate: "2027-01-09",
    medicationName: "Dewormer",
    meatWithdrawalDays: 7,
    milkWithdrawalDays: 2
  });
});

test("missing health record snapshots remain null", () => {
  assert.equal(sanitizeHealthRecord(undefined), null);
});

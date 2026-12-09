import { test } from "node:test";
import assert from "node:assert/strict";
import { isPregnancyActive, notificationDocumentId } from "../lib/notifications.js";

test("notification deduplication IDs are stable and distinct by event key", () => {
  const first = notificationDocumentId("owner-1|health-due:animal-1:record-1:2026-12-09");
  const same = notificationDocumentId("owner-1|health-due:animal-1:record-1:2026-12-09");
  const nextDue = notificationDocumentId("owner-1|health-due:animal-1:record-1:2027-01-09");
  assert.equal(first, same);
  assert.notEqual(first, nextDue);
  assert.match(first, /^[a-f0-9]{64}$/);
});


test("expected-birth reminders remain active until a later mating, birth or non-pregnant outcome", () => {
  const confirmation = "2026-06-01";
  assert.equal(isPregnancyActive(confirmation, [
    { eventType: "HEAT", eventDate: "2026-05-20" },
    { eventType: "MATING", eventDate: "2026-05-25" },
    { eventType: "PREGNANCY_CONFIRMATION", eventDate: confirmation, outcome: null }
  ]), true);
  assert.equal(isPregnancyActive(confirmation, [
    { eventType: "MATING", eventDate: "2026-06-02" }
  ]), false);
  assert.equal(isPregnancyActive(confirmation, [
    { eventType: "BIRTH", eventDate: "2026-09-01" }
  ]), false);
  assert.equal(isPregnancyActive(confirmation, [
    { eventType: "PREGNANCY_OUTCOME", eventDate: "2026-08-01", outcome: "ABORTED" }
  ]), false);
  assert.equal(isPregnancyActive(confirmation, [
    { eventType: "PREGNANCY_OUTCOME", eventDate: "2026-08-01", outcome: "PREGNANT" }
  ]), true);
});

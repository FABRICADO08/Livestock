import { test } from "node:test";
import assert from "node:assert/strict";
import { notificationDocumentId } from "../lib/notifications.js";

test("notification deduplication IDs are stable and distinct by event key", () => {
  const first = notificationDocumentId("owner-1|health-due:animal-1:record-1:2026-12-09");
  const same = notificationDocumentId("owner-1|health-due:animal-1:record-1:2026-12-09");
  const nextDue = notificationDocumentId("owner-1|health-due:animal-1:record-1:2027-01-09");
  assert.equal(first, same);
  assert.notEqual(first, nextDue);
  assert.match(first, /^[a-f0-9]{64}$/);
});

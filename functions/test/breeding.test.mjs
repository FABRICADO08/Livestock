import { test } from "node:test";
import assert from "node:assert/strict";
import { inferredSire, latestEventDate } from "../lib/breeding.js";

test("breeding sequence selects the latest matching event on or before the event date", () => {
  const events = [
    { eventType: "MATING", eventDate: "2026-02-01", sireId: "sire-old" },
    { eventType: "MATING", eventDate: "2026-03-01", sireId: "sire-current" },
    { eventType: "PREGNANCY_CONFIRMATION", eventDate: "2026-03-10", sireId: "sire-current" },
    { eventType: "MATING", eventDate: "2026-04-01", sireId: "future-sire" }
  ];
  assert.equal(latestEventDate(events, "MATING", "2026-03-20"), "2026-03-01");
  assert.equal(latestEventDate(events, "PREGNANCY_CONFIRMATION", "2026-03-20"), "2026-03-10");
  assert.equal(inferredSire(events, "2026-03-20"), "sire-current");
});

test("breeding sire inference ignores events without a sire or after the event date", () => {
  const events = [
    { eventType: "MATING", eventDate: "2026-01-01", sireId: "sire-1" },
    { eventType: "PREGNANCY_CONFIRMATION", eventDate: "2026-02-01", sireId: null },
    { eventType: "MATING", eventDate: "2026-04-01", sireId: "future-sire" }
  ];
  assert.equal(inferredSire(events, "2026-03-01"), "sire-1");
  assert.equal(inferredSire([], "2026-03-01"), null);
});

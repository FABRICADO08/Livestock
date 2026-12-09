import { test } from "node:test";
import assert from "node:assert/strict";
import { calculateWithdrawalReleaseDate } from "../lib/medication.js";

test("withdrawal release dates are calculated in UTC calendar days", () => {
  assert.equal(calculateWithdrawalReleaseDate("2026-12-09", 7), "2026-12-16");
  assert.equal(calculateWithdrawalReleaseDate("2024-02-25", 4), "2024-02-29");
  assert.equal(calculateWithdrawalReleaseDate("2026-12-31", 1), "2027-01-01");
});

test("zero withdrawal days produce no restriction date", () => {
  assert.equal(calculateWithdrawalReleaseDate("2026-12-09", 0), null);
});

test("withdrawal days must be a bounded whole number", () => {
  assert.throws(() => calculateWithdrawalReleaseDate("2026-12-09", -1));
  assert.throws(() => calculateWithdrawalReleaseDate("2026-12-09", 1.5));
  assert.throws(() => calculateWithdrawalReleaseDate("2026-12-09", 3651));
});

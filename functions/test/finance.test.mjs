import { test } from "node:test";
import assert from "node:assert/strict";
import { amountMinor } from "../lib/finance.js";

test("finance amounts are converted to integer minor units without floating point", () => {
  assert.equal(amountMinor("125.00"), 12500);
  assert.equal(amountMinor("0.01"), 1);
  assert.equal(amountMinor("10.5"), 1050);
  assert.equal(amountMinor(99.99), 9999);
});

test("finance amounts reject zero, negative, excess precision and unsafe formats", () => {
  for (const value of ["0", "0.00", "-1.00", "1.001", "1e3", "01.00", "1000000000000.00", null, {}]) {
    assert.throws(() => amountMinor(value));
  }
});

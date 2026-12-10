import { test } from "node:test";
import assert from "node:assert/strict";
import { calculateFarmInventoryBalance, validateFarmInventoryMovement } from "../lib/inventory.js";

test("inventory balance reconciles opening stock and the append-only movement deltas", () => {
  assert.equal(calculateFarmInventoryBalance(20, [15, -4, -2, -3]), 26);
  assert.equal(calculateFarmInventoryBalance(0, []), 0);
});
test("inventory balance rejects negative totals and invalid quantities", () => {
  assert.throws(() => calculateFarmInventoryBalance(2, [-3]));
  assert.throws(() => calculateFarmInventoryBalance(-1, []));
  assert.throws(() => calculateFarmInventoryBalance(1, [Number.NaN]));
});
test("movement type and direction are validated", () => {
  assert.doesNotThrow(() => validateFarmInventoryMovement("RECEIPT", 10));
  assert.doesNotThrow(() => validateFarmInventoryMovement("USAGE", -2));
  assert.doesNotThrow(() => validateFarmInventoryMovement("ADJUSTMENT", -1));
  assert.doesNotThrow(() => validateFarmInventoryMovement("WASTAGE", -1));
  assert.throws(() => validateFarmInventoryMovement("RECEIPT", -1));
  assert.throws(() => validateFarmInventoryMovement("USAGE", 1));
  assert.throws(() => validateFarmInventoryMovement("WASTAGE", 1));
  assert.throws(() => validateFarmInventoryMovement("UNKNOWN", 1));
  assert.throws(() => validateFarmInventoryMovement("USAGE", 0));
});

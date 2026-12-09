# Firebase farm finance foundation

## Collections

- `financeTransactions/{transactionId}`: owner-scoped INCOME/EXPENSE records.
- `financeAllocations/{allocationId}`: transaction-to-animal allocations. Each record stores owner UID, transaction ID, animal ID, currency and integer minor-unit amount.
- `animalValuations/{valuationId}`: estimated animal value, currency, valuation date and source.

Money is stored as integer minor units (for example, R125.00 is 12500) to avoid floating-point arithmetic. Currency is stored per record; totals must never combine different currencies.

## Trusted Functions

- `createFarmTransaction` and `updateFarmTransaction` validate type, date, amount, currency, category and optional animal ownership.
- `deleteFarmTransaction` refuses deletion while allocations remain.
- `replaceFarmTransactionAllocations` atomically replaces the allocation set, validates unique animal IDs and same-owner animals, and prevents allocated totals from exceeding the transaction amount.
- A transaction cannot be both directly assigned to one animal and group-allocated.
- `createAnimalValuation` validates animal ownership and stores an independent estimate; it does not change actual cash income/expenses.
- `deleteAnimalValuation` only deletes a valuation owned by the caller.

## Security and migration boundary

Firestore rules permit owners to read their own finance documents and deny all client writes. All writes must use the trusted Functions above. Admin access across farms is not enabled in this owner-only migration slice; farm membership and role-based finance access must be implemented before admin reporting is migrated.

This PR establishes the backend model, authorization rules, validation, and tests. Web and Android finance screens remain on the legacy Spring API until their repositories, allocation UI, animal financial summaries and currency-safe reporting are migrated and verified. No historical finance records are imported.

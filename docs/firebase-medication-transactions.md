# Firebase medication inventory and treatment transactions

## Firestore collections

- `medicationStocks/{stockId}` stores owner UID, product, batch, quantity, unit, expiry date, low-stock threshold, supplier and timestamps.
- `medicationStocks/{stockId}/movements/{movementId}` is an append-only ledger for opening balance, receipts, adjustments, wastage, treatment usage and treatment reversal.
- `animals/{animalId}/healthRecords/{recordId}` stores the treatment event and withdrawal/release dates.

Clients may read only stock and movement documents whose `ownerUid` matches their Firebase UID. Clients cannot create, change or delete stock balances or movement records directly.

## Trusted callable operations

- `createMedicationStock` creates a stock batch and opening-balance movement atomically.
- `updateMedicationStock` changes batch metadata without allowing a client to overwrite the quantity balance.
- `adjustMedicationStock` applies a receipt, adjustment or wastage movement and rejects a negative resulting balance.
- `recordAnimalTreatment` validates animal ownership, medication batch ownership, expiry and available quantity; creates the health event; decrements stock; and records the usage movement in one Firestore transaction.
- `deleteAnimalHealthRecord` deletes a health event and restores linked stock in the same transaction. A non-empty reversal reason is mandatory; it is stored in the stock movement ledger. The function refuses to delete the health event if the referenced stock batch is missing or no longer owned by the caller.

## Withdrawal dates

The treatment callable calculates meat and milk release dates from the treatment date plus the supplied withdrawal-day values. A zero-day withdrawal is stored with a null release date. The application does not prescribe treatment; users must follow veterinarian and product-label guidance.

## Authorization and limits

- Every callable requires Firebase Authentication and verifies that the animal and stock batch belong to the caller's UID.
- Medication stock and movement writes are Admin SDK-only. Firestore rules deny direct client writes.
- For stock-linked health records, clients cannot create the record, alter medication/quantity/withdrawal/release fields, or delete the record directly. They may edit safe descriptive fields; deletion must use the trusted callable so stock is restored.
- App Check enforcement remains staged and is not enabled by these callables yet. Deploy only after the project's App Check provider configuration and enforcement plan are ready.
- This design is owner-only. Farm membership and administrator seller assignment are not yet part of the authorization model.

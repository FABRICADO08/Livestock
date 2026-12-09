# Firebase weight records

Weight measurements are stored below the owning animal:

- `animals/{animalId}/weightRecords/{recordId}`
- `animals/{animalId}/weightRecordAudit/{eventId}`

Each measurement stores the creator UID, positive weight, unit (`kg` or `lb`), normalized `weightKg`, measurement date, optional source/notes, timestamps and soft-delete state.

## Access and validation

- Reads and writes require ownership of the parent animal.
- Weight, unit, date shape, source and notes are validated by Firestore rules and both clients.
- Creator UID and creation timestamp are immutable.
- Measurements are soft-deleted; clients cannot physically delete records or audit entries.
- Trusted Functions write sanitized append-only audit entries for creation, correction and soft deletion.
- Weight values in pounds are normalized to kilograms for charting and comparisons.

## Client integration

- Web and Android weight-history dialogs use Firestore for Firebase-owned animals.
- Legacy Spring endpoints remain the fallback for unmatched identities and accounts that have not completed Firebase sign-in.
- Historical Neon/MongoDB weight records are not imported into the fresh Firebase project.

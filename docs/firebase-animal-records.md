# Firebase animal records and photo foundation

- Firestore collection: `animals/{animalId}`.
- Every animal is owned by immutable Firebase UID fields `ownerUid` and `createdByUid`.
- Web and Android queries filter `ownerUid == auth.uid`; Firestore rules independently deny cross-user access.
- Status is ACTIVE, SOLD, DEAD or ARCHIVED. Fields are lower-camel-case.
- Storage path: `animals/{uid}/{animalId}/{photoId}`. Storage rules enforce the UID-scoped namespace. The web and Android repositories verify the animal's Firestore owner before upload or removal; photo reads are restricted to the signed-in user's UID namespace.
- Photos: JPEG, PNG, WebP or GIF, maximum 5 MiB. Client workflow limits each animal to five photos.
- The Storage rules do not independently prove that an `animalId` exists or belongs to the UID; they protect the UID namespace. A trusted upload Function is required if server-enforced animal-to-object association or the five-photo quota is required.
- This first slice is owner-only. Admin seller assignment, farm membership, marketplace publication, transactional duplicate tag checks and shared access remain denied until trusted membership/role authorization is implemented.
- Legacy Spring API remains in use by current screens until they are migrated and parity/smoke-tested. No historical Neon/MongoDB data is imported.

## Health-record foundation

- Health events are scoped below `animals/{animalId}/healthRecords/{recordId}`; access is inherited from the parent animal's immutable `ownerUid`.
- Allowed event types match the existing product vocabulary: Vaccination, Treatment, Checkup, Deworming, Diagnosis and Vet Visit.
- Record dates and optional next-due/release dates use `YYYY-MM-DD`; withdrawal-day values are bounded non-negative integers.
- Client writes cannot create or modify `healthRecordAudit`; trusted Firestore triggers append create/update/delete events. The animal owner can read only the audit entries under their own animal.
- Medication stock-linked treatment creation, stock deductions, treatment reversal and stock movement writes are reserved for trusted callable Functions. Direct client writes cannot create or mutate stock-linked treatment records.
- Audit snapshots are allowlisted and exclude identity credentials, account data and arbitrary extra fields. Trigger deployment is required before production audit entries begin appearing.
- Firebase health screens can read the append-only audit entries; audit writes remain Admin SDK-only.
- Medication stock deductions and release-date calculations are implemented in the trusted callable foundation described in `firebase-medication-transactions.md`; they are not production-enabled until Functions are deployed and verified. Scheduled reminders remain outstanding.

## Weight records

Weight measurements and their audit history are stored in owner-scoped subcollections under each animal. See `firebase-weight-records.md` for the schema, validation, soft-delete and web/Android integration details.

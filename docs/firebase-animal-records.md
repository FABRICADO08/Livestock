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

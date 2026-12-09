# Firebase animal records and photo foundation

- Firestore collection: `animals/{animalId}`.
- Every animal is owned by immutable Firebase UID fields `ownerUid` and `createdByUid`.
- Web and Android queries filter `ownerUid == auth.uid`; rules independently deny cross-user access.
- Status is ACTIVE, SOLD, DEAD or ARCHIVED. Fields are lower-camel-case.
- Storage path: `animals/{uid}/{animalId}/{photoId}`; rules verify UID ownership through the Firestore animal document.
- Photos: JPEG, PNG, WebP or GIF, maximum 5 MiB. Client workflow limits each animal to five photos.
- The client-side five-photo cap is not adversarially enforced; use a trusted upload Function before claiming that limit is a security guarantee.
- This first slice is owner-only. Admin seller assignment, farm membership, marketplace publication, transactional duplicate tag checks and shared access remain denied until trusted membership/role authorization is implemented.
- Legacy Spring API remains in use by current screens until they are migrated and parity/smoke-tested. No historical Neon/MongoDB data is imported.

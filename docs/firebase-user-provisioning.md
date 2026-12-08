# Firebase user profile provisioning

This is the first runtime slice of the Firebase migration. It provisions a minimal
Firestore profile after Firebase Authentication succeeds; it does not migrate
existing application data workflows.

## Callable contract

provisionMyProfile requires a verified Firebase Authentication context. It derives
the immutable document ID and identity metadata from verified token claims.

- First call creates users/{uid} with role USER and server timestamps.
- Later calls refresh identity metadata and lastLoginAt without changing role.
- The client cannot provide a UID, role, farm membership, or audit fields.
- Role elevation is reserved for a separately authorized and audited workflow.
- Client profile writes are denied by Firestore rules.
- A user can fetch only their own profile; listing profiles is denied.

## Deliberate limits

All livestock, marketplace, health, medication, breeding, finance, notification
and Storage access remains denied until each domain has explicit ownership and
farm-membership rules plus emulator tests. The legacy Spring API remains active
for existing workflows during this incremental migration. No historical Neon
or MongoDB data is imported.

## Verification

Firestore emulator tests verify unauthenticated denial, self-profile reads,
cross-user denial, profile write denial, list denial, and continued denial of
domain data. Firebase Foundation CI builds Functions and runs emulator tests.

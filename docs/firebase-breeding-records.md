# Firebase breeding and reproduction records

## Collections and ownership

- Events are stored at `animals/{animalId}/breedingRecords/{recordId}`.
- The parent animal's immutable `ownerUid` controls read access.
- Clients cannot create, edit or delete events directly. All writes use trusted Cloud Functions.
- Event types: `HEAT`, `MATING`, `PREGNANCY_CONFIRMATION`, `PREGNANCY_OUTCOME`, and `BIRTH`.

## Trusted operations

- `createBreedingRecord` validates the female dam, event date, same-owner/same-species male sire, parent birth dates, event sequence, expected birth date, outcome and offspring relationships.
- If a sire is omitted on a later event, the function carries forward the most recent valid mating/pregnancy-confirmation sire on or before the event date.
- Birth registration requires already-registered offspring whose date of birth matches the birth event. The function verifies that parent links are not conflicting and writes the dam/sire links to offspring in the same Firestore transaction as the birth event.
- `deleteBreedingRecord` verifies the owner and creator before deleting the event. It does not silently unlink parent relationships already applied to offspring.
- The daily scheduled reminder job checks active pregnancy confirmations with expected birth dates within 60 days or overdue. It suppresses reminders after a later mating, birth or non-pregnant outcome, and deduplicates each expected-birth event before in-app/FCM delivery.
- The Firestore rules allow the animal owner to read events but deny client writes. Trusted Admin SDK Functions bypass client rules after performing explicit ownership/relationship validation.

## Migration boundary

This PR establishes the trusted Firestore data and rules foundation. Web and Android breeding dialogs now use the Firestore repository and trusted callables for Firebase-owned animals. The expected-birth reminder scheduler is included but will not run in production until Cloud Functions are deployed and verified. No historical Neon/MongoDB breeding records are imported. Farm membership and admin seller assignment remain outside the owner-only Firebase model.

# Firebase data model and client contract

**Project:** `livestock-30e8d`  
**Database:** Cloud Firestore  
**Deployment model:** fresh start; no MongoDB or Neon records are imported.

This document is the contract for the Firebase rewrite. It is based on the current domain entities and Android/web feature set. It is not a claim that the collections or production rules have already been deployed.

## Design rules

1. Firebase Authentication UID is the immutable identity key. Email is a display/contact attribute, never the authorization key.
2. Every farm-owned record carries a `farmId`. Every write derives `createdByUid` and `updatedByUid` from the verified Firebase ID token in trusted code; clients cannot assign them.
3. Farm membership and role are read from trusted membership documents/custom claims, not from user-supplied request fields.
4. Roles retain the product's current `ADMIN`, `USER`, and `BUYER` vocabulary. Admin access is granted only by a trusted provisioning process; never by client-side email checks.
5. Server timestamps are authoritative. Monetary values use integer minor units (South African cents) plus ISO currency code, avoiding floating-point arithmetic.
6. All state transitions (sale completion, request approval/decline, medication consumption, weight-history edits) execute in trusted Functions using Firestore transactions.
7. Keep audit/history data append-only where the current product already retains history.
8. Firestore document IDs are opaque IDs; never assume a document ID is an email address.

## Collection map

| Collection | Document ownership / key | Domain fields and purpose |
|---|---|---|
| `users` | document ID = Firebase Auth UID | email, displayName, photoURL, phone, role summary, createdAt, lastLoginAt |
| `farms` | farm document ID | name, location, timezone, currency, createdAt, updatedAt |
| `farmMembers` | `{farmId}_{uid}` (or nested membership) | farmId, uid, role, status, invitedByUid, joinedAt |
| `animals` | farmId + opaque animal ID | species, breed, age, weight, healthStatus, gender, classification, dateOfBirth, acquisitionDate, productionType, vaccinationStatus, location, colorMarkings, damId, sireId, ownershipHistory, RFID/tag fields, notes, registrationDate, forSale, priceMinor, currency, status, photoPaths, createdAt, updatedAt, createdByUid, updatedByUid |
| `healthRecords` | farmId + animalId + record ID | livestockId, type, recordDate, vet, notes, nextDueDate, medication reference/snapshot, quantityUsed, unit, withdrawal periods and release dates, createdByUid, createdAt |
| `weightRecords` | farmId + animalId + record ID | livestockId, weight, unit, weightKg, measuredAt, notes, source, deleted, changeHistory, createdByUid, updatedByUid, timestamps |
| `breedingRecords` | farmId + animalId + record ID | livestockId, eventType, eventDate, expectedBirthDate, sireId, outcome, notes, offspringIds, createdByUid, timestamps |
| `medicationStock` | farmId + medication ID | productName, batchNumber, quantity, unit, expiryDate, supplier, lowStockThreshold, version, createdByUid, timestamps |
| `purchaseRequests` | request ID | livestockId, farmId, buyerUid, sellerUid, animal summary snapshot, priceMinor, currency, status, resolvedAt, resolvedByUid, createdAt |
| `notifications` | recipient UID + notification ID | recipientUid, type, title, message, safe in-app route, read, createdAt |
| `farmTransactions` | farmId + transaction ID | ownerUid, type, transactionDate, amountMinor, currency, category, description, paymentMethod, livestockId, supplier, version, timestamps |
| `farmTransactionAllocations` | transaction ID + allocation ID | farmId, transactionId, livestockId, ownerUid, allocatedAmountMinor, timestamps |
| `animalValuations` | farmId + animal ID + valuation ID | livestockId, ownerUid, estimatedValueMinor, currency, valuationDate, source, version, timestamps |
| `animalPhotos` | farmId + animal ID + photo ID | Storage object path, contentType, size, checksum, uploadedByUid, createdAt |
| `auditEvents` | generated ID | farmId, actorUid, action, resourceType, resourceId, before/after summary, occurredAt, requestId |

Use subcollections for high-cardinality child records where parent-scoped access and query patterns are clear (for example `farms/{farmId}/animals/{animalId}/healthRecords`). Do not duplicate the same record in both root and nested collections. Choose one canonical path and document it in the Function contract before implementation.

## Access-control matrix

| Operation | ADMIN | USER (farm member) | BUYER |
|---|---|---|---|
| Read farm profile | All authorized farms | Joined farms | None unless explicitly shared |
| Manage members and roles | Yes | No | No |
| Read animals | All farms | Own/authorized farm records | Public marketplace projection only |
| Create/update animals | Yes | Authorized farm records | No |
| Read health, breeding, weights, medication, finance | Yes | Authorized farm records | No |
| Manage health/medication/finance | Yes | Authorized farm records | No |
| Browse marketplace | Yes | Yes | Yes |
| Create purchase request | Yes | Yes | Yes |
| Resolve purchase request | Yes | Seller/farm owner | No |
| Read notifications | Own recipient UID | Own recipient UID | Own recipient UID |

The table is a target policy, not a replacement for explicit per-collection rules. Any ambiguous seller/farm ownership case must fail closed until the membership model is resolved.

## Storage object layout

`farms/{farmId}/animals/{animalId}/photos/{photoId}`

`farms/{farmId}/documents/{documentId}`

Validate authenticated membership, file size, allowed MIME types, and path ownership. Never trust a client-supplied download URL as authorization. Persist object paths and generate short-lived or authenticated access as appropriate.

## Trusted Function boundaries

- `provisionUser`: create/update user profile and assign only permitted claims.
- `createFarm`, `inviteFarmMember`, `updateFarmMemberRole`: validate membership and role transitions.
- `createAnimal`, `updateAnimal`, `changeAnimalStatus`, `deleteAnimal`: enforce farm membership, tag uniqueness, audit, and status rules.
- `recordHealthEvent`: validate animal/farm relationship, medication stock, quantities, and withdrawal dates atomically.
- `adjustMedicationStock`: enforce non-negative stock and optimistic version checks.
- `recordWeight`, `updateWeight`, `deleteWeight`: preserve change history.
- `recordBreedingEvent`: validate animal references and event transitions.
- `createPurchaseRequest`, `resolvePurchaseRequest`, `completeSale`: enforce buyer/seller authorization and atomic animal/request state changes.
- `createFarmTransaction`, `allocateFarmTransaction`: enforce currency and allocation totals.
- `createAnimalValuation`: validate owner and animal relationship.
- `markNotificationRead`, `markAllNotificationsRead`: recipient-only updates.
- Scheduled reminders: vaccination/breeding due events and notification deduplication.

Each callable Function must verify authentication, App Check once rollout is enabled, input schema, membership/role, and rate limits. Use idempotency keys for operations that can be retried.

## Required query/index inventory before enabling client reads

For every web and Android screen, list its filters, sort order, pagination, and access scope. Add composite indexes only for actual queries. In particular, review:
- animals by farm, status, species, gender, and created/updated time;
- marketplace visibility by sale status, species, gender, location, and price;
- health and breeding records by animal and due/event date;
- medication stock by farm, expiry date, and product;
- purchase requests by buyer/seller and status/date;
- notifications by recipient and createdAt/read;
- finance and valuations by farm, date, and animal.

Firestore's query limitations must not silently weaken access control. If a query cannot prove the caller's scope, move it behind a trusted Function.

## Platform parity gate

A workflow is complete only when both clients implement the same:
- role and farm-membership checks;
- field names, required fields, validation and status transitions;
- audit/history semantics;
- loading, empty, error and success states;
- sorting, filtering and pagination behavior;
- notification events and visibility.

Web and Android end-to-end tests must cover the same scenarios against Firebase emulators. A backend-only test does not satisfy this gate.

## Cutover sequence

1. Finalize schema, canonical collection paths, and query inventory.
2. Implement emulator-tested Firestore and Storage rules; remove temporary deny-all rules only after tests prove tenant isolation.
3. Implement trusted Functions and callable contract tests.
4. Migrate Firebase Authentication in web and Android with the same user provisioning and role behavior.
5. Port one vertical slice at a time (animals, health/medication, breeding/weights, marketplace/purchases, finance/reports, notifications), shipping both clients together.
6. Run security rules tests, Functions tests, web tests/build, Android tests/build, dependency scans, and cross-client end-to-end tests for every slice.
7. Deploy Firebase Hosting and Functions to a preview/staging environment, verify the fresh production project configuration, then perform a controlled production cutover.
8. Remove Render/Neon runtime dependencies only after production smoke tests pass on web and Android. Do not import old data.

## Explicitly unresolved decisions

- Whether the product's current user ownership model should remain email-based during transition or be normalized to UID + farm membership (target is UID + farm membership).
- Whether a user can belong to multiple farms and how a farm is selected in each client.
- Which fields are public in the marketplace projection.
- Whether photo access is public, authenticated, or time-limited.
- The authoritative admin provisioning process and initial admin UID.
- Production Firestore region and Cloud Functions region.

These decisions must be resolved before production rules or destructive cutover.

## Farm and feed inventory

Farm supplies and feed are stored in `farmInventoryItems/{itemId}`, scoped by `ownerUid`. Medicine batches remain in `medicationStocks` to preserve their treatment and withdrawal-period workflow.

Each inventory item has a trusted, append-only `movements` subcollection. Opening balances, receipts, usage, adjustments and wastage are recorded by callable Functions; clients cannot create or modify balances or movement records directly. The callable transaction updates the item balance and writes its movement together, rejects invalid movement directions and prevents negative stock. Usage movements may include optional `campId` and `groupId` references.

Clients may read only items and movement records owned by the signed-in UID. Reorder warnings are derived from the balance and reorder level; expiry warnings are derived from the optional expiry date. The web and Android clients use the same Firebase callable contract.

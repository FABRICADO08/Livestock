import { after, before, test } from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { collection, doc, getDoc, getDocs, setDoc } from "firebase/firestore";

let testEnv;
before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: process.env.GCLOUD_PROJECT || "demo-livestock",
    firestore: { rules: await readFile(new URL("../../firestore.rules", import.meta.url), "utf8") }
  });
});
after(async () => { await testEnv?.cleanup(); });

test("unauthenticated clients cannot read or write profiles or domain data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(db, "users", "user-1")));
  await assertFails(setDoc(doc(db, "users", "user-1"), { role: "ADMIN" }));
  await assertFails(getDoc(doc(db, "animals", "animal-1")));
  await assertFails(setDoc(doc(db, "animals", "animal-1"), { name: "Test" }));
});

test("a signed-in user can read only their own profile and cannot change roles", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, "users", "user-1"), { uid: "user-1", role: "USER" });
    await setDoc(doc(db, "users", "user-2"), { uid: "user-2", role: "ADMIN" });
  });
  const db = testEnv.authenticatedContext("user-1").firestore();
  await assertSucceeds(getDoc(doc(db, "users", "user-1")));
  await assertFails(getDoc(doc(db, "users", "user-2")));
  await assertFails(getDocs(collection(db, "users")));
  await assertFails(setDoc(doc(db, "users", "user-1"), { role: "ADMIN" }));
  await assertFails(setDoc(doc(db, "users", "user-2"), { role: "USER" }));
});

test("authenticated clients remain denied from domain collections", async () => {
  const db = testEnv.authenticatedContext("test-user", { role: "USER" }).firestore();
  await assertFails(getDoc(doc(db, "animals", "animal-1")));
  await assertFails(setDoc(doc(db, "animals", "animal-1"), { name: "Test" }));
});

test("farm inventory and its movement ledger are owner-readable and client-write denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, "farmInventoryItems", "feed-1"), {
      ownerUid: "owner-1", name: "Hay", category: "FEED", unit: "bales", quantity: 8
    });
    await setDoc(doc(db, "farmInventoryItems", "feed-1", "movements", "movement-1"), {
      ownerUid: "owner-1", type: "RECEIPT", quantityDelta: 8, quantityAfter: 8
    });
  });
  const owner = testEnv.authenticatedContext("owner-1").firestore();
  const other = testEnv.authenticatedContext("owner-2").firestore();
  await assertSucceeds(getDoc(doc(owner, "farmInventoryItems", "feed-1")));
  await assertSucceeds(getDoc(doc(owner, "farmInventoryItems", "feed-1", "movements", "movement-1")));
  await assertFails(getDoc(doc(other, "farmInventoryItems", "feed-1")));
  await assertFails(getDoc(doc(other, "farmInventoryItems", "feed-1", "movements", "movement-1")));
  await assertFails(setDoc(doc(owner, "farmInventoryItems", "new-item"), {
    ownerUid: "owner-1", name: "Grain", category: "FEED", unit: "kg", quantity: 5
  }));
  await assertFails(setDoc(doc(owner, "farmInventoryItems", "feed-1", "movements", "client-write"), {
    ownerUid: "owner-1", type: "RECEIPT", quantityDelta: 2, quantityAfter: 10
  }));
});

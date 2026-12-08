import { after, before, test } from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import {
  assertFails,
  initializeTestEnvironment
} from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc } from "firebase/firestore";

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: process.env.GCLOUD_PROJECT || "demo-livestock",
    firestore: {
      rules: await readFile(new URL("../../firestore.rules", import.meta.url), "utf8")
    }
  });
});

after(async () => {
  await testEnv?.cleanup();
});

test("unauthenticated clients cannot read or write Firestore documents", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(db, "animals", "animal-1")));
  await assertFails(setDoc(doc(db, "animals", "animal-1"), { name: "Test" }));
});

test("authenticated clients are also denied until ownership rules are implemented", async () => {
  const db = testEnv.authenticatedContext("test-user", { role: "USER" }).firestore();
  await assertFails(getDoc(doc(db, "animals", "animal-1")));
  await assertFails(setDoc(doc(db, "animals", "animal-1"), { name: "Test" }));
});

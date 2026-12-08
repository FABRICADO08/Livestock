import { after, before, test } from "node:test";
import { readFile } from "node:fs/promises";
import {
  assertFails,
  initializeTestEnvironment
} from "@firebase/rules-unit-testing";
import { ref, uploadBytes, getBytes } from "firebase/storage";

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: process.env.GCLOUD_PROJECT || "demo-livestock",
    storage: {
      rules: await readFile(new URL("../../storage.rules", import.meta.url), "utf8")
    }
  });
});

after(async () => {
  await testEnv?.cleanup();
});

test("unauthenticated and authenticated clients cannot access Storage during migration", async () => {
  const anonymousStorage = testEnv.unauthenticatedContext().storage();
  const anonymousFile = ref(anonymousStorage, "animals/animal-1/photo.jpg");
  await assertFails(uploadBytes(anonymousFile, new Uint8Array([1, 2, 3])));
  await assertFails(getBytes(anonymousFile));

  const userStorage = testEnv.authenticatedContext("test-user", { role: "USER" }).storage();
  const userFile = ref(userStorage, "animals/animal-1/photo.jpg");
  await assertFails(uploadBytes(userFile, new Uint8Array([1, 2, 3])));
  await assertFails(getBytes(userFile));
});

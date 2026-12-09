import {after,before,test} from "node:test";
import {readFile} from "node:fs/promises";
import {assertFails,assertSucceeds,initializeTestEnvironment} from "@firebase/rules-unit-testing";
import {doc,setDoc} from "firebase/firestore";
import {ref,uploadBytes,getBytes} from "firebase/storage";
let env;
before(async()=>{env=await initializeTestEnvironment({projectId:process.env.GCLOUD_PROJECT||"demo-livestock",firestore:{rules:await readFile(new URL("../../firestore.rules",import.meta.url),"utf8")},storage:{rules:await readFile(new URL("../../storage.rules",import.meta.url),"utf8")}});});
after(async()=>{await env?.cleanup();});
test("only the animal owner can upload/read supported photos",async()=>{await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"animals","a1"),{ownerUid:"owner1",createdByUid:"owner1",species:"Cattle",status:"ACTIVE",createdAt:new Date(),updatedAt:new Date()}));const s=env.authenticatedContext("owner1").storage(),f=ref(s,"animals/owner1/a1/p.jpg");await assertSucceeds(uploadBytes(f,new Uint8Array([255,216,255]),{contentType:"image/jpeg"}));await assertSucceeds(getBytes(f));await assertFails(getBytes(ref(env.authenticatedContext("owner2").storage(),"animals/owner1/a1/p.jpg")));await assertFails(uploadBytes(ref(s,"animals/owner1/a1/x.txt"),new Uint8Array([1]),{contentType:"text/plain"}));});

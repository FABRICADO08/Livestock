import {after,before,test} from "node:test";
import assert from "node:assert/strict";
import {readFile} from "node:fs/promises";
import {assertFails,assertSucceeds,initializeTestEnvironment} from "@firebase/rules-unit-testing";
import {collection,doc,getDoc,getDocs,query,setDoc,updateDoc,deleteDoc,where} from "firebase/firestore";
let env;
before(async()=>{env=await initializeTestEnvironment({projectId:process.env.GCLOUD_PROJECT||"demo-livestock",firestore:{rules:await readFile(new URL("../../firestore.rules",import.meta.url),"utf8")}});});
after(async()=>{await env?.cleanup();});
const animal=(uid,extra={})=>({ownerUid:uid,createdByUid:uid,species:"Cattle",status:"ACTIVE",createdAt:new Date(),updatedAt:new Date(),photoPaths:[],...extra});
test("owner can create, read, query, update and delete own animal",async()=>{const db=env.authenticatedContext("owner1").firestore(),r=doc(db,"animals","a1");await assertSucceeds(setDoc(r,animal("owner1")));await assertSucceeds(getDoc(r));await assertSucceeds(getDocs(query(collection(db,"animals"),where("ownerUid","==","owner1"))));await assertSucceeds(updateDoc(r,{weight:400,updatedAt:new Date()}));await assertSucceeds(deleteDoc(r));});
test("cross-owner access and forged ownership are denied",async()=>{const db=env.authenticatedContext("owner1").firestore();await assertFails(setDoc(doc(db,"animals","forged"),animal("owner2")));await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"animals","foreign"),animal("owner2")));await assertFails(getDoc(doc(db,"animals","foreign")));await assertFails(updateDoc(doc(db,"animals","foreign"),{ownerUid:"owner1"}));await assertFails(deleteDoc(doc(db,"animals","foreign")));});
test("invalid status, oversized notes and extra privilege fields are denied",async()=>{const db=env.authenticatedContext("owner1").firestore();await assertFails(setDoc(doc(db,"animals","bad"),animal("owner1",{status:"ROOT"})));await assertFails(setDoc(doc(db,"animals","notes"),animal("owner1",{notes:"x".repeat(5001)})));await assertFails(setDoc(doc(db,"animals","role"),animal("owner1",{role:"ADMIN"})));});


const healthRecord=(uid,extra={})=>({
 createdByUid:uid,type:"Vaccination",recordDate:"2026-12-09",
 createdAt:new Date(),updatedAt:new Date(),meatWithdrawalDays:0,milkWithdrawalDays:0,
 ...extra
});
test("animal owner can create, query, update and delete a valid health record",async()=>{
 const db=env.authenticatedContext("health-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"animals","health-animal"),animal("health-owner")));
 const r=doc(db,"animals","health-animal","healthRecords","vax1");
 await assertSucceeds(setDoc(r,healthRecord("health-owner")));
 await assertSucceeds(getDoc(r));
 await assertSucceeds(getDocs(collection(db,"animals","health-animal","healthRecords")));
 await assertSucceeds(updateDoc(r,{notes:"Annual vaccination",updatedAt:new Date()}));
 await assertSucceeds(deleteDoc(r));
});
test("health records cannot cross animal ownership boundaries",async()=>{
 const db=env.authenticatedContext("other-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"animals","private-health-animal"),animal("real-owner")));
 await assertFails(setDoc(doc(db,"animals","private-health-animal","healthRecords","forged"),healthRecord("other-owner")));
 await assertFails(getDocs(collection(db,"animals","private-health-animal","healthRecords")));
});
test("health record validation rejects unsupported types, invalid dates, linked stock and client audit writes",async()=>{
 const db=env.authenticatedContext("health-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"animals","health-validation-animal"),animal("health-owner")));
 const base=collection(db,"animals","health-validation-animal","healthRecords");
 await assertFails(setDoc(doc(base,"bad-type"),healthRecord("health-owner",{type:"Surgery"})));
 await assertFails(setDoc(doc(base,"bad-date"),healthRecord("health-owner",{recordDate:"09-12-2026"})));
 await assertFails(setDoc(doc(base,"linked-stock"),healthRecord("health-owner",{type:"Treatment",medicationId:"stock-1"})));
 await assertFails(setDoc(doc(db,"animals","health-validation-animal","healthRecordAudit","forged"),{action:"CREATED",changedByUid:"health-owner"}));
});

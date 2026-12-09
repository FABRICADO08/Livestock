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


test("animal owner can read immutable health audit while other users cannot",async()=>{
 const ownerDb=env.authenticatedContext("audit-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>{
  const db=c.firestore();
  await setDoc(doc(db,"animals","audit-animal"),animal("audit-owner"));
  await setDoc(doc(db,"animals","audit-animal","healthRecordAudit","event-1"),{
   eventId:"event-1",action:"CREATED",actorUid:"audit-owner",recordId:"record-1",
   before:null,after:{type:"Vaccination"},changedAt:new Date()
  });
 });
 await assertSucceeds(getDoc(doc(ownerDb,"animals","audit-animal","healthRecordAudit","event-1")));
 await assertSucceeds(getDocs(collection(ownerDb,"animals","audit-animal","healthRecordAudit")));
 await assertFails(setDoc(doc(ownerDb,"animals","audit-animal","healthRecordAudit","forged"),{action:"FORGED"}));
 const otherDb=env.authenticatedContext("not-audit-owner").firestore();
 await assertFails(getDoc(doc(otherDb,"animals","audit-animal","healthRecordAudit","event-1")));
 await assertFails(getDocs(collection(otherDb,"animals","audit-animal","healthRecordAudit")));
});


test("medication stock and movement documents are owner-readable and client-write denied",async()=>{
 const ownerDb=env.authenticatedContext("stock-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>{
  const db=c.firestore();
  await setDoc(doc(db,"medicationStocks","batch-1"),{
   ownerUid:"stock-owner",productName:"Dewormer",batchNumber:"B-1",quantity:10,unit:"ml",
   expiryDate:"2027-12-31",lowStockThreshold:2
  });
  await setDoc(doc(db,"medicationStocks","batch-1","movements","opening"),{
   ownerUid:"stock-owner",type:"OPENING_BALANCE",quantityDelta:10,quantityAfter:10
  });
 });
 const stock=doc(ownerDb,"medicationStocks","batch-1");
 await assertSucceeds(getDoc(stock));
 await assertSucceeds(getDocs(query(collection(ownerDb,"medicationStocks"),where("ownerUid","==","stock-owner"))));
 await assertSucceeds(getDoc(doc(ownerDb,"medicationStocks","batch-1","movements","opening")));
 await assertFails(setDoc(doc(ownerDb,"medicationStocks","forged"),{ownerUid:"stock-owner",quantity:100}));
 await assertFails(updateDoc(stock,{quantity:999}));
 await assertFails(deleteDoc(stock));
 await assertFails(setDoc(doc(ownerDb,"medicationStocks","batch-1","movements","forged"),{ownerUid:"stock-owner"}));
 const otherDb=env.authenticatedContext("stock-other").firestore();
 await assertFails(getDoc(doc(otherDb,"medicationStocks","batch-1")));
 await assertFails(getDocs(query(collection(otherDb,"medicationStocks"),where("ownerUid","==","stock-owner"))));
});

test("stock-linked treatment records cannot be forged, altered or deleted by clients",async()=>{
 const ownerDb=env.authenticatedContext("treatment-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>{
  const db=c.firestore();
  await setDoc(doc(db,"animals","treated-animal"),animal("treatment-owner"));
  await setDoc(doc(db,"animals","treated-animal","healthRecords","stock-treatment"),healthRecord("treatment-owner",{
   type:"Treatment",medicationId:"stock-1",medicationName:"Dewormer",medicationBatch:"B-1",
   quantityUsed:2,quantityUnit:"ml",meatWithdrawalDays:7,milkWithdrawalDays:0,
   meatReleaseDate:"2026-12-16",milkReleaseDate:null
  }));
 });
 const linked=doc(ownerDb,"animals","treated-animal","healthRecords","stock-treatment");
 await assertSucceeds(updateDoc(linked,{notes:"Vet note added",updatedAt:new Date()}));
 await assertFails(updateDoc(linked,{quantityUsed:1,updatedAt:new Date()}));
 await assertFails(updateDoc(linked,{medicationId:null,updatedAt:new Date()}));
 await assertFails(deleteDoc(linked));
 await assertFails(setDoc(doc(ownerDb,"animals","treated-animal","healthRecords","forged-stock"),healthRecord("treatment-owner",{
  type:"Treatment",medicationId:"stock-1",quantityUsed:1
 })));
});


test("notifications are owner-readable and clients cannot create or mark them read",async()=>{
 const ownerDb=env.authenticatedContext("notify-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>{
  await setDoc(doc(c.firestore(),"notifications","due-1"),{
   ownerUid:"notify-owner",type:"HEALTH_DUE",title:"Health follow-up due",
   body:"Vaccination due",targetPath:"/animals/a1",isRead:false,createdAt:new Date()
  });
 });
 await assertSucceeds(getDoc(doc(ownerDb,"notifications","due-1")));
 await assertSucceeds(getDocs(query(collection(ownerDb,"notifications"),where("ownerUid","==","notify-owner"))));
 await assertFails(setDoc(doc(ownerDb,"notifications","forged"),{ownerUid:"notify-owner",type:"FORGED"}));
 await assertFails(updateDoc(doc(ownerDb,"notifications","due-1"),{isRead:true}));
 const otherDb=env.authenticatedContext("notify-other").firestore();
 await assertFails(getDoc(doc(otherDb,"notifications","due-1")));
 await assertFails(getDocs(query(collection(otherDb,"notifications"),where("ownerUid","==","notify-owner"))));
});

test("FCM token documents cannot be read or written directly by clients",async()=>{
 const db=env.authenticatedContext("token-owner").firestore();
 const tokenRef=doc(db,"users","token-owner","fcmTokens","token-hash");
 await assertFails(getDoc(tokenRef));
 await assertFails(setDoc(tokenRef,{token:"secret-token"}));
});


const weightRecord=(uid,extra={})=>({
 createdByUid:uid,weight:450,unit:"kg",weightKg:450,measuredAt:"2026-12-09",
 notes:null,source:"Scale",createdAt:new Date(),updatedAt:new Date(),
 deleted:false,deletedAt:null,deletedByUid:null,...extra
});
test("animal owner can create, read, update and soft-delete weight records",async()=>{
 const db=env.authenticatedContext("weight-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"animals","weight-animal"),animal("weight-owner")));
 const ref=doc(db,"animals","weight-animal","weightRecords","w1");
 await assertSucceeds(setDoc(ref,weightRecord("weight-owner")));
 await assertSucceeds(getDoc(ref));
 await assertSucceeds(getDocs(collection(db,"animals","weight-animal","weightRecords")));
 await assertSucceeds(updateDoc(ref,{weight:455,weightKg:455,updatedAt:new Date()}));
 await assertSucceeds(updateDoc(ref,{deleted:true,deletedAt:new Date(),deletedByUid:"weight-owner",updatedAt:new Date()}));
 await assertFails(updateDoc(ref,{deleted:false,deletedAt:null,deletedByUid:null,updatedAt:new Date()}));
 await assertFails(deleteDoc(ref));
});
test("weight records are isolated by parent animal ownership",async()=>{
 const ownerDb=env.authenticatedContext("weight-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"animals","private-weight-animal"),animal("weight-owner")));
 const otherDb=env.authenticatedContext("weight-other").firestore();
 const ref=doc(otherDb,"animals","private-weight-animal","weightRecords","w1");
 await assertFails(setDoc(ref,weightRecord("weight-other")));
 await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"animals","private-weight-animal","weightRecords","owner-w"),weightRecord("weight-owner")));
 await assertFails(getDoc(doc(otherDb,"animals","private-weight-animal","weightRecords","owner-w")));
 await assertFails(getDocs(collection(otherDb,"animals","private-weight-animal","weightRecords")));
});
test("weight validation rejects invalid units, non-positive values and forged audit writes",async()=>{
 const db=env.authenticatedContext("weight-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),"animals","weight-validation-animal"),animal("weight-owner")));
 const records=collection(db,"animals","weight-validation-animal","weightRecords");
 await assertFails(setDoc(doc(records,"bad-unit"),weightRecord("weight-owner",{unit:"stone"})));
 await assertFails(setDoc(doc(records,"bad-weight"),weightRecord("weight-owner",{weight:0,weightKg:0})));
 await assertFails(setDoc(doc(records,"inconsistent-normalization"),weightRecord("weight-owner",{weight:450,unit:"lb",weightKg:450})));
 await assertFails(setDoc(doc(records,"forged"),weightRecord("other-user")));
 await assertFails(setDoc(doc(db,"animals","weight-validation-animal","weightRecordAudit","forged"),{action:"CREATED",actorUid:"weight-owner"}));
});


test("breeding records are readable only by the parent animal owner and clients cannot write",async()=>{
 const ownerDb=env.authenticatedContext("breeding-owner").firestore();
 await env.withSecurityRulesDisabled(async c=>{
  await setDoc(doc(c.firestore(),"animals","breeding-animal"),animal("breeding-owner"));
  await setDoc(doc(c.firestore(),"animals","breeding-animal","breedingRecords","event-1"),{
   createdByUid:"breeding-owner",eventType:"HEAT",eventDate:"2026-12-09",offspringIds:[],createdAt:new Date(),updatedAt:new Date()
  });
 });
 const records=collection(ownerDb,"animals","breeding-animal","breedingRecords");
 await assertSucceeds(getDocs(records));
 await assertSucceeds(getDoc(doc(records,"event-1")));
 await assertFails(setDoc(doc(records,"forged"),{createdByUid:"breeding-owner",eventType:"BIRTH"}));
 await assertFails(updateDoc(doc(records,"event-1"),{notes:"client edit"}));
 await assertFails(deleteDoc(doc(records,"event-1")));
 const otherDb=env.authenticatedContext("breeding-other").firestore();
 await assertFails(getDoc(doc(otherDb,"animals","breeding-animal","breedingRecords","event-1")));
 await assertFails(getDocs(collection(otherDb,"animals","breeding-animal","breedingRecords")));
});


test("finance transactions, allocations and valuations are owner-readable but client-write denied",async()=>{
 const ownerDb=env.authenticatedContext("finance-owner").firestore();
 const transactionRef=doc(ownerDb,"financeTransactions","tx-1");
 const allocationRef=doc(ownerDb,"financeAllocations","allocation-1");
 const valuationRef=doc(ownerDb,"animalValuations","valuation-1");
 await env.withSecurityRulesDisabled(async c=>{
  const db=c.firestore();
  await setDoc(doc(db,"financeTransactions","tx-1"),{ownerUid:"finance-owner",amountMinor:12500,currency:"ZAR"});
  await setDoc(doc(db,"financeAllocations","allocation-1"),{ownerUid:"finance-owner",transactionId:"tx-1",livestockId:"animal-1",amountMinor:5000,currency:"ZAR"});
  await setDoc(doc(db,"animalValuations","valuation-1"),{ownerUid:"finance-owner",livestockId:"animal-1",estimatedValueMinor:500000,currency:"ZAR"});
 });
 await assertSucceeds(getDoc(transactionRef));
 await assertSucceeds(getDoc(allocationRef));
 await assertSucceeds(getDoc(valuationRef));
 await assertFails(setDoc(doc(ownerDb,"financeTransactions","forged"),{ownerUid:"finance-owner",amountMinor:1,currency:"ZAR"}));
 await assertFails(updateDoc(transactionRef,{amountMinor:999999}));
 await assertFails(deleteDoc(transactionRef));
 await assertFails(setDoc(doc(ownerDb,"financeAllocations","forged"),{ownerUid:"finance-owner",transactionId:"tx-1"}));
 await assertFails(setDoc(doc(ownerDb,"animalValuations","forged"),{ownerUid:"finance-owner",estimatedValueMinor:1}));
 const otherDb=env.authenticatedContext("finance-other").firestore();
 await assertFails(getDoc(doc(otherDb,"financeTransactions","tx-1")));
 await assertFails(getDoc(doc(otherDb,"financeAllocations","allocation-1")));
 await assertFails(getDoc(doc(otherDb,"animalValuations","valuation-1")));
});

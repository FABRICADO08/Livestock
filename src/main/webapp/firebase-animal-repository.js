import { auth } from "./firebase-auth.js";
import { getFirestore,collection,doc,getDocs,getDoc,setDoc,query,where,serverTimestamp } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js";
import { getStorage,ref,uploadBytes,getDownloadURL,deleteObject } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-storage.js";
const db=getFirestore(), storage=getStorage(), MAX=5*1024*1024;
const uid=()=>{if(!auth.currentUser)throw new Error("Firebase sign-in is required.");return auth.currentUser.uid;};
const nullable=v=>v===""||v===undefined?null:v;
function payload(a,user,creating){
 const d={ownerUid:user,createdByUid:user,species:String(a.species||"").trim(),breed:nullable(a.breed),age:a.age==null?null:Number(a.age),weight:a.weight==null?null:Number(a.weight),healthStatus:nullable(a.health_status??a.healthStatus),gender:nullable(a.gender),classification:nullable(a.classification),dateOfBirth:nullable(a.date_of_birth??a.dateOfBirth),acquisitionDate:nullable(a.acquisition_date??a.acquisitionDate),productionType:nullable(a.production_type??a.productionType),vaccinationStatus:nullable(a.vaccination_status??a.vaccinationStatus),status:String(a.status||"ACTIVE").toUpperCase(),location:nullable(a.location),colorMarkings:nullable(a.color_markings??a.colorMarkings),damId:nullable(a.dam_id??a.damId),sireId:nullable(a.sire_id??a.sireId),offspringIds:a.offspring_ids||[],idTag:nullable(a.id_tag??a.idTag),rfidTag:nullable(a.rfid_tag??a.rfidTag),notes:nullable(a.notes),forSale:a.for_sale!==false&&a.forSale!==false,price:a.price==null?null:Number(a.price),photoPaths:[],updatedAt:serverTimestamp()};
 if(creating)d.createdAt=serverTimestamp(); return d;
}
export async function listMyAnimals(){const u=uid();const s=await getDocs(query(collection(db,"animals"),where("ownerUid","==",u)));return s.docs.map(x=>({id:x.id,...x.data()}));}
export async function getMyAnimal(id){const u=uid(),s=await getDoc(doc(db,"animals",id));if(!s.exists()||s.data().ownerUid!==u)throw new Error("Animal not found.");return{id:s.id,...s.data()};}
export async function saveMyAnimal(a,id=null){const u=uid(),r=id?doc(db,"animals",id):doc(collection(db,"animals"));if(id){const old=await getDoc(r);if(!old.exists()||old.data().ownerUid!==u)throw new Error("You can only edit your own animals.");const d=payload(a,u,false);d.photoPaths=old.data().photoPaths||[];delete d.ownerUid;delete d.createdByUid;await setDoc(r,d,{merge:true});}else await setDoc(r,payload(a,u,true));return r.id;}
export async function uploadAnimalPhoto(id,file){const u=uid();if(!file||!/^image\/(jpeg|png|webp|gif)$/.test(file.type)||file.size<1||file.size>MAX)throw new Error("Choose a JPEG, PNG, WebP or GIF image no larger than 5 MB.");const r=doc(db,"animals",id),s=await getDoc(r);if(!s.exists()||s.data().ownerUid!==u)throw new Error("Animal not found.");const paths=s.data().photoPaths||[];if(paths.length>=5)throw new Error("An animal can have at most five photos.");const path="animals/"+u+"/"+id+"/"+crypto.randomUUID(),o=ref(storage,path);await uploadBytes(o,file,{contentType:file.type});try{await setDoc(r,{photoPaths:[...paths,path],updatedAt:serverTimestamp()},{merge:true});}catch(e){await deleteObject(o).catch(()=>{});throw e;}return{path,url:await getDownloadURL(o)};}
export async function removeAnimalPhoto(id,path){const u=uid();if(!path.startsWith("animals/"+u+"/"+id+"/"))throw new Error("Invalid photo path.");const r=doc(db,"animals",id),s=await getDoc(r);if(!s.exists()||s.data().ownerUid!==u)throw new Error("Animal not found.");await setDoc(r,{photoPaths:(s.data().photoPaths||[]).filter(p=>p!==path),updatedAt:serverTimestamp()},{merge:true});await deleteObject(ref(storage,path));}
export async function getAnimalPhotoUrl(path){uid();return getDownloadURL(ref(storage,path));}

export async function updateMyAnimalStatus(id,status){
 const u=uid();
 if(!["ACTIVE","SOLD","DEAD","ARCHIVED"].includes(status))throw new Error("Invalid animal status.");
 const r=doc(db,"animals",id),s=await getDoc(r);
 if(!s.exists()||s.data().ownerUid!==u)throw new Error("Animal not found.");
 await setDoc(r,{status,updatedAt:serverTimestamp()},{merge:true});
}
export async function deleteMyAnimal(id){
 const u=uid(),r=doc(db,"animals",id),s=await getDoc(r);
 if(!s.exists()||s.data().ownerUid!==u)throw new Error("Animal not found.");
 const paths=s.data().photoPaths||[];
 await Promise.all(paths.map(path=>deleteObject(ref(storage,path)).catch(error=>{
  if(error.code!=="storage/object-not-found")throw error;
 })));
 const {deleteDoc}=await import("https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js");
 await deleteDoc(r);
}

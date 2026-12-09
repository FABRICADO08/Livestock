package com.livestock.mobile.data

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await
import java.util.UUID

/** UID-scoped Firestore/Storage repository; rules remain the authorization boundary. */
class FirebaseLivestockRepository(
 private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
 private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
 private val storage: FirebaseStorage = FirebaseStorage.getInstance()
) {
 private fun uid() = auth.currentUser?.uid ?: error("Firebase sign-in is required.")
 suspend fun listMyAnimals(): List<Map<String,Any?>> {
  val u=uid()
  return db.collection("animals").whereEqualTo("ownerUid",u).get().await().documents.map { it.data.orEmpty()+("id" to it.id) }
 }
 suspend fun getMyAnimal(id:String): Map<String,Any?> {
  val u=uid();val s=db.collection("animals").document(id).get().await();val d=s.data?:error("Animal not found.")
  require(d["ownerUid"]==u){"Animal not found."};return d+("id" to s.id)
 }
 suspend fun saveMyAnimal(id:String?,values:Map<String,Any?>):String {
  val u=uid();val ref=id?.let{db.collection("animals").document(it)}?:db.collection("animals").document()
  val d=values.filterKeys{it !in setOf("id","ownerUid","createdByUid","createdAt","updatedAt","photoPaths")}.toMutableMap()
  d["updatedAt"]=FieldValue.serverTimestamp()
  if(id==null){d["ownerUid"]=u;d["createdByUid"]=u;d["createdAt"]=FieldValue.serverTimestamp();d["status"]=d["status"]?:"ACTIVE";d["photoPaths"]=emptyList<String>();ref.set(d).await()}
  else {val old=ref.get().await().data?:error("Animal not found.");require(old["ownerUid"]==u){"You can only edit your own animals."};ref.set(d,com.google.firebase.firestore.SetOptions.merge()).await()}
  return ref.id
 }
 suspend fun uploadAnimalPhoto(id:String,uri:Uri,mime:String,size:Long):String {
  val u=uid();require(mime in setOf("image/jpeg","image/png","image/webp","image/gif")&&size in 1..(5L*1024*1024)){"Choose a supported image no larger than 5 MB."}
  val r=db.collection("animals").document(id);val d=r.get().await().data?:error("Animal not found.");require(d["ownerUid"]==u){"Animal not found."}
  val paths=(d["photoPaths"] as? List<*>)?.filterIsInstance<String>().orEmpty();require(paths.size<5){"An animal can have at most five photos."}
  val path="animals/$u/$id/${UUID.randomUUID()}";val obj=storage.reference.child(path)
  obj.putFile(uri,com.google.firebase.storage.StorageMetadata.Builder().setContentType(mime).build()).await()
  try{r.update("photoPaths",paths+path,"updatedAt",FieldValue.serverTimestamp()).await()}catch(e:Exception){obj.delete().await();throw e}
  return path
 }
 suspend fun removeAnimalPhoto(id:String,path:String){val u=uid();require(path.startsWith("animals/$u/$id/")){"Invalid photo path."};val r=db.collection("animals").document(id);val d=r.get().await().data?:error("Animal not found.");require(d["ownerUid"]==u){"Animal not found."};val paths=(d["photoPaths"] as? List<*>)?.filterIsInstance<String>().orEmpty();require(path in paths){"Photo not found."};r.update("photoPaths",paths-path,"updatedAt",FieldValue.serverTimestamp()).await();storage.reference.child(path).delete().await()}
}

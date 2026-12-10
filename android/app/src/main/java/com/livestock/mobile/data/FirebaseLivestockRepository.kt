package com.livestock.mobile.data

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await
import java.util.UUID
import com.google.firebase.Timestamp

/** UID-scoped Firestore/Storage repository; rules remain the authorization boundary. */
class FirebaseLivestockRepository(
 private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
 private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
 private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
 private val functions: FirebaseFunctions = FirebaseFunctions.getInstance()
) {
 private fun uid() = auth.currentUser?.uid ?: error("Firebase sign-in is required.")
 suspend fun listMyAnimals(): List<LivestockItem> {
  val u=uid()
  return db.collection("animals").whereEqualTo("ownerUid",u).get().await().documents.mapNotNull { snapshot ->
   val d=snapshot.data ?: return@mapNotNull null
   d.toLivestockItem(snapshot.id)
  }
 }
 suspend fun getMyAnimal(id:String): LivestockItem {
  val u=uid();val s=db.collection("animals").document(id).get().await();val d=s.data?:error("Animal not found.")
  require(d["ownerUid"]==u){"Animal not found."};return d.toLivestockItem(s.id)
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
 suspend fun updateMyAnimalStatus(id:String,status:String) {
  require(status in setOf("ACTIVE","SOLD","DEAD","ARCHIVED")){"Invalid animal status."}
  val u=uid();val ref=db.collection("animals").document(id);val snapshot=ref.get().await()
  val data=snapshot.data?:error("Animal not found.")
  require(data["ownerUid"]==u){"Animal not found."}
  ref.update("status",status,"updatedAt",FieldValue.serverTimestamp()).await()
 }
 suspend fun listMyAnimalPhotoPaths(id:String):List<String> {
  val u=uid();val snapshot=db.collection("animals").document(id).get().await()
  val data=snapshot.data?:error("Animal not found.")
  require(data["ownerUid"]==u){"Animal not found."}
  return (data["photoPaths"] as? List<*>)?.filterIsInstance<String>().orEmpty()
 }
 suspend fun getAnimalPhotoUrl(path:String):String {
  val u=uid();require(path.startsWith("animals/$u/")){"Invalid photo path."}
  return storage.reference.child(path).downloadUrl.await().toString()
 }

 suspend fun listMyHealthRecords(animalId:String):List<HealthRecordItem> {
  val u=uid()
  val parent=db.collection("animals").document(animalId).get().await().data?:error("Animal not found.")
  require(parent["ownerUid"]==u){"Animal not found."}
  return db.collection("animals").document(animalId).collection("healthRecords")
   .orderBy("recordDate",com.google.firebase.firestore.Query.Direction.DESCENDING).get().await()
   .documents.map { d ->
    val v=d.data.orEmpty()
    HealthRecordItem(
     id=d.id,type=v["type"] as? String,record_date=v["recordDate"] as? String,
     vet=v["vet"] as? String,notes=v["notes"] as? String,next_due_date=v["nextDueDate"] as? String,
     medication_id=v["medicationId"] as? String,medication_name=v["medicationName"] as? String,
     medication_batch=v["medicationBatch"] as? String,quantity_used=(v["quantityUsed"] as? Number)?.toDouble(),
     quantity_unit=v["quantityUnit"] as? String,
     meat_withdrawal_days=(v["meatWithdrawalDays"] as? Number)?.toInt(),
     milk_withdrawal_days=(v["milkWithdrawalDays"] as? Number)?.toInt(),
     meat_release_date=v["meatReleaseDate"] as? String,milk_release_date=v["milkReleaseDate"] as? String,
     meat_withdrawal_active=(v["meatReleaseDate"] as? String)?.let { it >= LocalDate.now().toString() } ?: false,
     milk_withdrawal_active=(v["milkReleaseDate"] as? String)?.let { it >= LocalDate.now().toString() } ?: false
    )
   }
 }
 suspend fun saveMyHealthRecord(animalId:String,recordId:String?,request:SaveHealthRecordRequest):String {
  val u=uid()
  val parent=db.collection("animals").document(animalId).get().await().data?:error("Animal not found.")
  require(parent["ownerUid"]==u){"Animal not found."}
  val type=request.type.trim()
  val stockId=request.medication_id?.trim()?.takeIf { it.isNotBlank() }
  if(type in setOf("Treatment","Deworming")) {
   if(recordId!=null) require(stockId==null){"Stock-linked treatments cannot be edited; delete and re-record to reverse stock safely."}
   val callableName=if(recordId==null) "recordAnimalTreatment" else "updateAnimalTreatment"
   val payload=hashMapOf<String,Any?>(
    "animalId" to animalId,"type" to type,"recordDate" to request.record_date.trim(),
    "nextDueDate" to request.next_due_date?.trim()?.ifBlank{null},
    "vet" to request.vet?.trim()?.ifBlank{null},"notes" to request.notes?.trim()?.ifBlank{null},
    "stockId" to stockId,"quantityUsed" to if(stockId!=null) request.quantity_used else null,
    "medicationName" to request.medication_name?.trim()?.ifBlank{null},
    "meatWithdrawalDays" to (request.meat_withdrawal_days?:0),
    "milkWithdrawalDays" to (request.milk_withdrawal_days?:0)
   )
   if(recordId!=null) payload["recordId"]=recordId
   val result=functions.getHttpsCallable(callableName).call(payload).await()
   if(recordId!=null) return recordId
   val data=result.data as? Map<*,*> ?: error("Treatment was saved but no record ID was returned.")
   return data["id"] as? String ?: error("Treatment was saved but no record ID was returned.")
  }
  require(stockId==null){"Medication stock can only be linked to treatment or deworming records."}
  val ref= db.collection("animals").document(animalId).collection("healthRecords").let { col -> recordId?.let{col.document(it)}?:col.document() }
  val existing=if(recordId==null)null else ref.get().await().data?:error("Health record not found.")
  if(existing!=null)require(existing["createdByUid"]==u){"Health record not found."}
  val values=hashMapOf<String,Any?>(
   "createdByUid" to u,"type" to request.type.trim(),"recordDate" to request.record_date.trim(),
   "vet" to request.vet?.trim()?.ifBlank{null},"notes" to request.notes?.trim()?.ifBlank{null},
   "nextDueDate" to request.next_due_date?.trim()?.ifBlank{null},
   "medicationId" to null,"medicationName" to request.medication_name?.trim()?.ifBlank{null},
   "quantityUsed" to null,"quantityUnit" to null,
   "meatWithdrawalDays" to (request.meat_withdrawal_days?:0),
   "milkWithdrawalDays" to (request.milk_withdrawal_days?:0),
   "meatReleaseDate" to null,"milkReleaseDate" to null,
   "updatedAt" to FieldValue.serverTimestamp()
  )
  if(existing==null) {
   values["createdAt"]=FieldValue.serverTimestamp()
   ref.set(values).await()
  } else {
   ref.set(values,com.google.firebase.firestore.SetOptions.merge()).await()
  }
  return ref.id
 }

 suspend fun listMyHealthRecordAudit(animalId:String,recordId:String):List<Map<String,Any?>> {
  val u=uid()
  val parent=db.collection("animals").document(animalId).get().await().data?:error("Animal not found.")
  require(parent["ownerUid"]==u){"Animal not found."}
  return db.collection("animals").document(animalId).collection("healthRecordAudit")
   .orderBy("changedAt",com.google.firebase.firestore.Query.Direction.DESCENDING).get().await().documents
   .filter { it.getString("recordId")==recordId }.map { snapshot ->
    val d=snapshot.data.orEmpty()
    val before=d["before"] as? Map<*,*>
    val after=d["after"] as? Map<*,*>
    mapOf(
     "action" to (d["action"] as? String).orEmpty(),
     "changed_at" to (d["changedAt"] as? Timestamp)?.toDate()?.toInstant()?.toString().orEmpty(),
     "changed_by_email" to (d["actorUid"] as? String).orEmpty(),
     "type" to (after?.get("type") as? String ?: before?.get("type") as? String).orEmpty(),
     "record_date" to (after?.get("recordDate") as? String ?: before?.get("recordDate") as? String).orEmpty(),
     "notes" to (after?.get("notes") as? String ?: before?.get("notes") as? String).orEmpty()
    )
   }
 }
 suspend fun deleteMyHealthRecord(animalId:String,recordId:String,reason:String?=null) {
  val u=uid()
  val parent=db.collection("animals").document(animalId).get().await().data?:error("Animal not found.")
  require(parent["ownerUid"]==u){"Animal not found."}
  val ref=db.collection("animals").document(animalId).collection("healthRecords").document(recordId)
  val data=ref.get().await().data?:error("Health record not found.")
  require(data["createdByUid"]==u){"Health record not found."}
  val stockId=data["medicationId"] as? String
  if(!stockId.isNullOrBlank()) {
   require(!reason.isNullOrBlank()){"A reason is required because this reverses medication stock."}
   functions.getHttpsCallable("deleteAnimalHealthRecord").call(mapOf("animalId" to animalId,"recordId" to recordId,"reason" to reason.trim())).await()
  } else ref.delete().await()
 }

 suspend fun listMyMedicationStocks():List<MedicationStockItem> {
  val u=uid()
  return db.collection("medicationStocks").whereEqualTo("ownerUid",u).get().await().documents.mapNotNull { snapshot ->
   val d=snapshot.data?:return@mapNotNull null
   val expiry=d["expiryDate"] as? String ?: ""
   val quantity=(d["quantity"] as? Number)?.toDouble()?:0.0
   val threshold=(d["lowStockThreshold"] as? Number)?.toDouble()?:0.0
   val expired=expiry.isNotBlank() && expiry<LocalDate.now().toString()
   val expiring=!expired && runCatching { ChronoUnit.DAYS.between(LocalDate.now(),LocalDate.parse(expiry)) in 0L..30L }.getOrDefault(false)
   val low=quantity<=threshold
   val status=when { expired->"EXPIRED";expiring->"EXPIRING_SOON";low->"LOW_STOCK";else->"OK" }
   MedicationStockItem(
    id=snapshot.id,product_name=d["productName"] as? String ?: "",
    batch_number=d["batchNumber"] as? String ?: "",quantity=quantity,
    unit=d["unit"] as? String ?: "",expiry_date=expiry,supplier=d["supplier"] as? String,
    low_stock_threshold=threshold,status=status,is_expired=expired,is_expiring_soon=expiring,is_low_stock=low
   )
  }.sortedBy { it.expiry_date }
 }
 suspend fun createMyMedicationStock(request:SaveMedicationStockRequest):String {
  uid()
  val result=functions.getHttpsCallable("createMedicationStock").call(mapOf(
   "productName" to request.product_name,"batchNumber" to request.batch_number,
   "quantity" to request.quantity,"unit" to request.unit,"expiryDate" to request.expiry_date,
   "supplier" to request.supplier,"lowStockThreshold" to request.low_stock_threshold
  )).await()
  val data=result.data as? Map<*,*> ?: error("Medication stock was saved but no ID was returned.")
  return data["id"] as? String ?: error("Medication stock was saved but no ID was returned.")
 }
 suspend fun updateMyMedicationStock(id:String,request:SaveMedicationStockRequest) {
  uid()
  functions.getHttpsCallable("updateMedicationStock").call(mapOf(
   "stockId" to id,"productName" to request.product_name,"batchNumber" to request.batch_number,
   "unit" to request.unit,"expiryDate" to request.expiry_date,"supplier" to request.supplier,
   "lowStockThreshold" to request.low_stock_threshold
  )).await()
 }
 suspend fun adjustMyMedicationStock(id:String,type:String,quantityDelta:Double,note:String?) {
  uid()
  functions.getHttpsCallable("adjustMedicationStock").call(mapOf(
   "stockId" to id,"type" to type,"quantityDelta" to quantityDelta,"note" to note
  )).await()
 }

 suspend fun listMyMedicationMovements(id:String):List<Map<String,Any?>> {
  val u=uid()
  return db.collection("medicationStocks").document(id).collection("movements")
   .whereEqualTo("ownerUid",u).get().await().documents.map { snapshot ->
    val d=snapshot.data.orEmpty()
    mapOf(
     "id" to snapshot.id,"type" to (d["type"] as? String).orEmpty(),
     "quantityDelta" to (d["quantityDelta"] as? Number)?.toDouble(),
     "quantityAfter" to (d["quantityAfter"] as? Number)?.toDouble(),
     "note" to (d["note"] as? String).orEmpty(),
     "changedAt" to (d["changedAt"] as? Timestamp)?.toDate()?.toString().orEmpty()
    )
   }.sortedByDescending { it["changedAt"] as? String ?: "" }
 }

 suspend fun listMyNotifications():List<Map<String,Any?>> {
  val u=uid()
  return db.collection("notifications").whereEqualTo("ownerUid",u).get().await().documents.map { snapshot ->
   val d=snapshot.data.orEmpty()
   mapOf(
    "id" to snapshot.id,
    "title" to (d["title"] as? String).orEmpty(),
    "message" to (d["body"] as? String).orEmpty(),
    "read" to (d["isRead"] as? Boolean ?: false),
    "createdAt" to (d["createdAt"] as? Timestamp)?.toDate()?.toInstant()?.toString().orEmpty(),
    "targetPath" to (d["targetPath"] as? String).orEmpty(),
    "type" to (d["type"] as? String).orEmpty()
   )
  }.sortedByDescending { it["createdAt"] as? String ?: "" }
 }
 suspend fun markMyNotificationRead(id:String) {
  uid()
  functions.getHttpsCallable("markMyNotificationRead").call(mapOf("notificationId" to id)).await()
 }
 suspend fun markAllMyNotificationsRead() {
  listMyNotifications().filter { it["read"] != true }.forEach { item ->
   val id=item["id"] as? String ?: return@forEach
   markMyNotificationRead(id)
  }
 }
 suspend fun registerMyFcmToken(token:String,platform:String="android") {
  uid()
  functions.getHttpsCallable("registerMyFcmToken").call(mapOf("token" to token,"platform" to platform)).await()
 }
 suspend fun unregisterMyFcmToken(token:String) {
  uid()
  functions.getHttpsCallable("unregisterMyFcmToken").call(mapOf("token" to token)).await()
 }

 suspend fun listMyBreedingRecords(animalId:String):List<BreedingRecordItem> {
  val u=uid()
  val animal=db.collection("animals").document(animalId).get().await().data?:error("Animal not found.")
  require(animal["ownerUid"]==u){"Animal not found."}
  return db.collection("animals").document(animalId).collection("breedingRecords")
   .orderBy("eventDate",com.google.firebase.firestore.Query.Direction.DESCENDING).get().await()
   .documents.map { snapshot ->
    val d=snapshot.data.orEmpty()
    BreedingRecordItem(
     id=snapshot.id,livestock_id=animalId,
     event_type=d["eventType"] as? String ?: "",
     event_date=d["eventDate"] as? String ?: "",
     expected_birth_date=d["expectedBirthDate"] as? String,
     sire_id=d["sireId"] as? String,
     outcome=d["outcome"] as? String,
     offspring_ids=(d["offspringIds"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
     notes=d["notes"] as? String
    )
   }
 }
 suspend fun createMyBreedingRecord(animalId:String,request:SaveBreedingRecordRequest):String {
  val u=uid()
  val animal=db.collection("animals").document(animalId).get().await().data?:error("Animal not found.")
  require(animal["ownerUid"]==u){"Animal not found."}
  val result=functions.getHttpsCallable("createBreedingRecord").call(mapOf(
   "animalId" to animalId,"eventType" to request.event_type,
   "eventDate" to request.event_date,"expectedBirthDate" to request.expected_birth_date,
   "sireId" to request.sire_id,"outcome" to request.outcome,
   "offspringIds" to request.offspring_ids,"notes" to request.notes
  )).await()
  val data=result.data as? Map<*,*> ?: error("Breeding event was saved but no ID was returned.")
  return data["id"] as? String ?: error("Breeding event was saved but no ID was returned.")
 }
 suspend fun deleteMyBreedingRecord(animalId:String,recordId:String) {
  val u=uid()
  val animal=db.collection("animals").document(animalId).get().await().data?:error("Animal not found.")
  require(animal["ownerUid"]==u){"Animal not found."}
  functions.getHttpsCallable("deleteBreedingRecord").call(mapOf("animalId" to animalId,"recordId" to recordId)).await()
 }


 suspend fun listMyFarmInventory():List<FarmInventoryItem> {
  val u=uid()
  return db.collection("farmInventoryItems").whereEqualTo("ownerUid",u).get().await().documents.mapNotNull { snapshot ->
   val d=snapshot.data ?: return@mapNotNull null
   val quantity=(d["quantity"] as? Number)?.toDouble() ?: 0.0
   val reorder=(d["reorderLevel"] as? Number)?.toDouble() ?: 0.0
   val expiry=d["expiryDate"] as? String
   val expired=!expiry.isNullOrBlank() && expiry<LocalDate.now().toString()
   FarmInventoryItem(snapshot.id,d["name"] as? String ?: "",d["category"] as? String ?: "FEED",
    quantity,d["unit"] as? String ?: "",reorder,d["supplier"] as? String,expiry,
    if(expired) "EXPIRED" else if(quantity<=reorder) "LOW_STOCK" else "IN_STOCK")
  }.sortedBy { it.name.lowercase() }
 }
 suspend fun createMyFarmInventoryItem(request:SaveFarmInventoryRequest):String {
  uid()
  val result=functions.getHttpsCallable("createFarmInventoryItem").call(mapOf(
   "name" to request.name,"category" to request.category,"unit" to request.unit,
   "openingQuantity" to request.opening_quantity,"reorderLevel" to request.reorder_level,
   "supplier" to request.supplier,"expiryDate" to request.expiry_date
  )).await()
  val data=result.data as? Map<*,*> ?: error("Inventory item was saved but no ID was returned.")
  return data["id"] as? String ?: error("Inventory item was saved but no ID was returned.")
 }
 suspend fun recordMyFarmInventoryMovement(id:String,type:String,delta:Double,note:String?,campId:String?,groupId:String?) {
  uid()
  functions.getHttpsCallable("recordFarmInventoryMovement").call(mapOf(
   "itemId" to id,"type" to type,"quantityDelta" to delta,"note" to note,
   "campId" to campId,"groupId" to groupId
  )).await()
 }

 private fun financePayload(input:Map<String,Any?>):Map<String,Any?> = mapOf(
  "type" to input["type"],"transactionDate" to input["transaction_date"],
  "amount" to input["amount"]?.toString(),"currency" to input["currency"],
  "category" to input["category"],"description" to input["description"],
  "paymentMethod" to input["payment_method"],"supplier" to input["supplier"],
  "livestockId" to input["livestock_id"]
 )
 private fun minorToMoney(value:Any?):String {
  val minor=(value as? Number)?.toLong()?:0L
  return java.math.BigDecimal.valueOf(minor,2).setScale(2).toPlainString()
 }
 suspend fun listMyFinanceTransactions(from:String?,to:String?,category:String?,type:String?):Map<String,Any?> {
  val u=uid()
  val docs=db.collection("financeTransactions").whereEqualTo("ownerUid",u).get().await().documents
  val transactions=docs.map { snapshot ->
   val d=snapshot.data.orEmpty()
   mapOf<String,Any?>(
    "id" to snapshot.id,"type" to d["type"],
    "transaction_date" to d["transactionDate"],
    "amount" to minorToMoney(d["amountMinor"]),
    "currency" to d["currency"],"category" to d["category"],
    "description" to d["description"],"payment_method" to d["paymentMethod"],
    "supplier" to d["supplier"],"livestock_id" to d["livestockId"],
    "owner_email" to auth.currentUser?.email
   )
  }.filter { row ->
   val date=row["transaction_date"]?.toString().orEmpty()
   (from.isNullOrBlank() || date>=from) && (to.isNullOrBlank() || date<=to)
    && (category.isNullOrBlank() || row["category"]?.toString().equals(category,true))
    && (type.isNullOrBlank() || row["type"]?.toString().equals(type,true))
  }.sortedByDescending { it["transaction_date"]?.toString().orEmpty() }
  val currencies=transactions.map { it["currency"]?.toString()?: "ZAR" }.distinct()
  val totals=currencies.associateWith { currency ->
   val rows=transactions.filter { (it["currency"]?.toString()?: "ZAR")==currency }
   val income=rows.filter { it["type"]=="INCOME" }.sumOf { ((it["amount"]?.toString()?.toBigDecimalOrNull()?:java.math.BigDecimal.ZERO)*java.math.BigDecimal(100)).toLong() }
   val expenses=rows.filter { it["type"]=="EXPENSE" }.sumOf { ((it["amount"]?.toString()?.toBigDecimalOrNull()?:java.math.BigDecimal.ZERO)*java.math.BigDecimal(100)).toLong() }
   mapOf("income" to minorToMoney(income),"expenses" to minorToMoney(expenses),"net" to minorToMoney(income-expenses))
  }
  return mapOf("transactions" to transactions,"totals_by_currency" to totals,"farm_options" to emptyList<Map<String,Any?>>())
 }
 suspend fun createMyFinanceTransaction(input:Map<String,Any?>):String {
  val data=functions.getHttpsCallable("createFarmTransaction").call(financePayload(input)).await().data as? Map<*,*> ?: error("Transaction saved without an ID.")
  return data["id"] as? String ?: error("Transaction saved without an ID.")
 }
 suspend fun updateMyFinanceTransaction(id:String,input:Map<String,Any?>) {
  val payload=financePayload(input).toMutableMap();payload["transactionId"]=id
  functions.getHttpsCallable("updateFarmTransaction").call(payload).await()
 }
 suspend fun deleteMyFinanceTransaction(id:String) {
  functions.getHttpsCallable("deleteFarmTransaction").call(mapOf("transactionId" to id)).await()
 }
 suspend fun listMyFinanceAllocations(transactionId:String):List<Map<String,Any?>> {
  val u=uid()
  return db.collection("financeAllocations").whereEqualTo("ownerUid",u).get().await().documents
   .filter { it.getString("transactionId")==transactionId }
   .map { snapshot ->
    val d=snapshot.data.orEmpty()
    mapOf("id" to snapshot.id,"livestock_id" to d["livestockId"],"amount" to minorToMoney(d["amountMinor"]))
   }
 }
 suspend fun replaceMyFinanceAllocations(transactionId:String,rows:List<Map<String,String>>) {
  val payload=mapOf("transactionId" to transactionId,"allocations" to rows.map { row ->
   mapOf("livestockId" to row["livestock_id"],"amount" to row["amount"])
  })
  functions.getHttpsCallable("replaceFarmTransactionAllocations").call(payload).await()
 }

 suspend fun listMyWeightRecords(animalId:String):List<WeightRecordItem> {
  val u=uid()
  val animal=db.collection("animals").document(animalId).get().await().data?:error("Animal not found.")
  require(animal["ownerUid"]==u){"Animal not found."}
  val records=db.collection("animals").document(animalId).collection("weightRecords").get().await().documents
  val audit=db.collection("animals").document(animalId).collection("weightRecordAudit")
   .orderBy("changedAt",com.google.firebase.firestore.Query.Direction.DESCENDING).get().await().documents
  return records.filter { it.getBoolean("deleted") != true }.map { snapshot ->
   val d=snapshot.data.orEmpty()
   val history=audit.filter { it.getString("recordId")==snapshot.id }.map { entry ->
    val value=entry.data.orEmpty()
    mapOf(
     "action" to (value["action"] as? String).orEmpty(),
     "changed_at" to (value["changedAt"] as? Timestamp)?.toDate()?.toInstant()?.toString().orEmpty(),
     "before" to value["before"],"after" to value["after"]
    )
   }
   WeightRecordItem(
    id=snapshot.id,livestock_id=animalId,
    weight=(d["weight"] as? Number)?.toDouble()?:0.0,
    unit=d["unit"] as? String ?: "kg",
    weight_kg=(d["weightKg"] as? Number)?.toDouble(),
    measured_at=d["measuredAt"] as? String ?: "",
    notes=d["notes"] as? String,source=d["source"] as? String,
    created_at=(d["createdAt"] as? Timestamp)?.toDate()?.toInstant()?.toString(),
    updated_at=(d["updatedAt"] as? Timestamp)?.toDate()?.toInstant()?.toString(),
    change_history=history
   )
  }.sortedBy { it.measured_at }
 }
 suspend fun saveMyWeightRecord(animalId:String,recordId:String?,request:SaveWeightRecordRequest) {
  val u=uid()
  require(request.weight.isFinite() && request.weight>0 && request.weight<=100000){"Weight must be greater than zero."}
  require(request.unit in setOf("kg","lb")){"Weight unit must be kg or lb."}
  val measured=runCatching { LocalDate.parse(request.measured_at) }.getOrNull()?:error("Measurement date must be YYYY-MM-DD.")
  require(!measured.isAfter(LocalDate.now())){"Measurement date cannot be in the future."}
  val animalRef=db.collection("animals").document(animalId)
  val animal=animalRef.get().await().data?:error("Animal not found.")
  require(animal["ownerUid"]==u){"Animal not found."}
  val collection=animalRef.collection("weightRecords")
  val ref=recordId?.let { collection.document(it) } ?: collection.document()
  if(recordId!=null) {
   val old=ref.get().await().data?:error("Weight record not found.")
   require(old["createdByUid"]==u && old["deleted"]!=true){"Weight record not found."}
  }
  val weightKg=if(request.unit=="kg") request.weight else request.weight*0.45359237
  val payload=mapOf(
   "createdByUid" to u,"weight" to request.weight,"unit" to request.unit,
   "weightKg" to weightKg,"measuredAt" to request.measured_at.trim(),
   "notes" to request.notes?.trim()?.takeIf { it.isNotBlank() }?.take(5000),
   "source" to request.source?.trim()?.takeIf { it.isNotBlank() }?.take(120),
   "updatedAt" to FieldValue.serverTimestamp()
  )
  if(recordId==null) ref.set(payload+mapOf(
   "createdAt" to FieldValue.serverTimestamp(),"deleted" to false,
   "deletedAt" to null,"deletedByUid" to null
  )).await() else ref.set(payload,com.google.firebase.firestore.SetOptions.merge()).await()
 }
 suspend fun removeMyWeightRecord(animalId:String,recordId:String) {
  val u=uid()
  val animal=db.collection("animals").document(animalId).get().await().data?:error("Animal not found.")
  require(animal["ownerUid"]==u){"Animal not found."}
  val ref=db.collection("animals").document(animalId).collection("weightRecords").document(recordId)
  val record=ref.get().await().data?:error("Weight record not found.")
  require(record["createdByUid"]==u && record["deleted"]!=true){"Weight record not found."}
  ref.update(
   "deleted",true,"deletedAt",FieldValue.serverTimestamp(),
   "deletedByUid",u,"updatedAt",FieldValue.serverTimestamp()
  ).await()
 }
 suspend fun deleteMyAnimal(id:String) {
  val u=uid()
  val ref=db.collection("animals").document(id)
  val snapshot=ref.get().await()
  val data=snapshot.data?:error("Animal not found.")
  require(data["ownerUid"]==u){"Animal not found."}
  val paths=(data["photoPaths"] as? List<*>)?.filterIsInstance<String>().orEmpty()
  paths.forEach { path -> storage.reference.child(path).delete().await() }
  ref.delete().await()
 }
 suspend fun removeAnimalPhoto(id:String,path:String){val u=uid();require(path.startsWith("animals/$u/$id/")){"Invalid photo path."};val r=db.collection("animals").document(id);val d=r.get().await().data?:error("Animal not found.");require(d["ownerUid"]==u){"Animal not found."};val paths=(d["photoPaths"] as? List<*>)?.filterIsInstance<String>().orEmpty();require(path in paths){"Photo not found."};r.update("photoPaths",paths-path,"updatedAt",FieldValue.serverTimestamp()).await();storage.reference.child(path).delete().await()}
}


private fun Map<String,Any?>.toLivestockItem(id:String): LivestockItem {
 fun text(key:String, fallback:String?=null)=this[key] as? String ?: fallback
 fun number(key:String)= (this[key] as? Number)?.toDouble()
 fun date(key:String):String? = when(val value=this[key]) {
  is String -> value
  is Timestamp -> value.toDate().toInstant().toString()
  else -> null
 }
 return LivestockItem(
  id=id,
  species=text("species"),
  breed=text("breed"),
  age=number("age")?.toInt(),
  weight=number("weight"),
  health_status=text("healthStatus"),
  gender=text("gender"),
  classification=text("classification"),
  date_of_birth=text("dateOfBirth"),
  acquisition_date=text("acquisitionDate"),
  production_type=text("productionType"),
  vaccination_status=text("vaccinationStatus"),
  location=text("location"),
  id_tag=text("idTag"),
  rfid_tag=text("rfidTag"),
  color_markings=text("colorMarkings"),
  dam_id=text("damId"),
  sire_id=text("sireId"),
  offspring_ids=(this["offspringIds"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
  created_at=date("createdAt"),
  updated_at=date("updatedAt"),
  notes=text("notes"),
  for_sale=this["forSale"] as? Boolean,
  status=text("status"),
  price=number("price"),
  photo_urls=emptyList()
 )
}

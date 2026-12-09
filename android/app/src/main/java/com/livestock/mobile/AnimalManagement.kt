package com.livestock.mobile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.livestock.mobile.data.ApiClient
import com.livestock.mobile.data.BreedingRecordItem
import com.livestock.mobile.data.SaveBreedingRecordRequest
import com.livestock.mobile.data.HealthRecordItem
import com.livestock.mobile.data.MedicationStockItem
import com.livestock.mobile.data.SaveMedicationStockRequest
import com.livestock.mobile.data.LivestockItem
import com.livestock.mobile.data.SaveHealthRecordRequest
import com.livestock.mobile.data.SaveLivestockRequest
import kotlinx.coroutines.launch

@Composable
fun AnimalEditorDialog(
    animal: LivestockItem?,
    isAdmin: Boolean = false,
    useFirebase: Boolean = false,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var species by remember(animal) { mutableStateOf(animal?.species.orEmpty()) }
    var breed by remember(animal) { mutableStateOf(animal?.breed.orEmpty()) }
    var tag by remember(animal) { mutableStateOf(animal?.id_tag.orEmpty()) }
    var rfidTag by remember(animal) { mutableStateOf(animal?.rfid_tag.orEmpty()) }
    var ownerEmail by remember(animal) { mutableStateOf(animal?.created_by_email.orEmpty()) }
    var gender by remember(animal) { mutableStateOf(animal?.gender.orEmpty()) }
    var dateOfBirth by remember(animal) { mutableStateOf(animal?.date_of_birth.orEmpty()) }
    var acquisitionDate by remember(animal) { mutableStateOf(animal?.acquisition_date.orEmpty()) }
    var classification by remember(animal) { mutableStateOf(animal?.classification.orEmpty()) }
    var productionType by remember(animal) { mutableStateOf(animal?.production_type.orEmpty()) }
    var vaccinationStatus by remember(animal) { mutableStateOf(animal?.vaccination_status.orEmpty()) }
    var status by remember(animal) { mutableStateOf(animal?.status ?: "ACTIVE") }
    var weight by remember(animal) { mutableStateOf(animal?.weight?.toString().orEmpty()) }
    var health by remember(animal) { mutableStateOf(animal?.health_status ?: "Healthy") }
    var location by remember(animal) { mutableStateOf(animal?.location.orEmpty()) }
    var colorMarkings by remember(animal) { mutableStateOf(animal?.color_markings.orEmpty()) }
    var damId by remember(animal) { mutableStateOf(animal?.dam_id.orEmpty()) }
    var sireId by remember(animal) { mutableStateOf(animal?.sire_id.orEmpty()) }
    var notes by remember(animal) { mutableStateOf(animal?.notes.orEmpty()) }
    var forSale by remember(animal) { mutableStateOf(animal?.for_sale ?: true) }
    var price by remember(animal) { mutableStateOf(animal?.price?.toString().orEmpty()) }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (animal == null) "Register animal" else "Edit animal") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(species, { species = it }, label = { Text("Species *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(breed, { breed = it }, label = { Text("Breed") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(tag, { tag = it }, label = { Text("ID tag *") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = animal == null)
                OutlinedTextField(rfidTag, { rfidTag = it }, label = { Text("RFID tag (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (isAdmin) {
                    OutlinedTextField(ownerEmail, { ownerEmail = it }, label = { Text("Assign to seller email *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                OutlinedTextField(gender, { gender = it }, label = { Text("Gender") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(dateOfBirth, { dateOfBirth = it }, label = { Text("Date of birth * (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(acquisitionDate, { acquisitionDate = it }, label = { Text("Acquisition date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(classification, { classification = it }, label = { Text("Classification") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(productionType, { productionType = it }, label = { Text("Production type") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(vaccinationStatus, { vaccinationStatus = it }, label = { Text("Vaccination status") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(status, { status = it.uppercase() }, label = { Text("Animal status: ACTIVE, SOLD, DEAD or ARCHIVED") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(weight, { weight = it }, label = { Text("Weight (kg)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(health, { health = it }, label = { Text("Health status") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(location, { location = it }, label = { Text("Location / camp") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(colorMarkings, { colorMarkings = it }, label = { Text("Colour / markings") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(damId, { damId = it }, label = { Text("Dam ID (female parent)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(sireId, { sireId = it }, label = { Text("Sire ID (male parent)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (animal != null) {
                    Text("Offspring: " + animal.offspring_ids.joinToString().ifBlank { "None linked" }, style = MaterialTheme.typography.bodySmall)
                    Text("Ownership history", style = MaterialTheme.typography.titleSmall)
                    if (animal.ownership_history.isEmpty()) {
                        Text("No ownership changes recorded.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        animal.ownership_history.asReversed().forEach { event ->
                            Text(
                                "${event["changed_at"] ?: "Date unavailable"} · ${event["from_owner"] ?: "Initial registration"} → ${event["to_owner"] ?: "Unknown owner"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = if (useFirebase) false else forSale, onCheckedChange = { forSale = it }, enabled = !useFirebase)
                    Text(if (useFirebase) "Marketplace listing is unavailable until trusted Firebase publishing is enabled." else "List this animal for sale")
                }
                OutlinedTextField(price, { price = it }, label = { Text("Asking price (ZAR)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Text("Required fields are marked with *.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = !saving && species.isNotBlank() && breed.isNotBlank() && tag.isNotBlank()
                    && gender.isNotBlank() && classification.isNotBlank()
                    && dateOfBirth.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))
                    && (!isAdmin || ownerEmail.isNotBlank()),
                onClick = {
                    val payload = SaveLivestockRequest(
                        species = species.trim(),
                        breed = breed.trim().ifBlank { null },
                        weight = weight.toDoubleOrNull(),
                        health_status = health.trim().ifBlank { "Healthy" },
                        gender = gender.trim().ifBlank { null },
                        date_of_birth = dateOfBirth.trim(),
                        acquisition_date = acquisitionDate.trim().ifBlank { null },
                        classification = classification.trim().ifBlank { null },
                        production_type = productionType.trim().ifBlank { null },
                        vaccination_status = vaccinationStatus.trim().ifBlank { null },
                        status = status.trim().ifBlank { "ACTIVE" },
                        location = location.trim().ifBlank { null },
                        id_tag = tag.trim().ifBlank { null },
                        rfid_tag = rfidTag.trim(),
                        color_markings = colorMarkings.trim().ifBlank { null },
                        dam_id = damId.trim().ifBlank { null },
                        sire_id = sireId.trim().ifBlank { null },
                        owner_email = ownerEmail.trim().ifBlank { null },
                        notes = notes.trim().ifBlank { null },
                        for_sale = forSale,
                        price = price.toDoubleOrNull()
                    )
                    scope.launch {
                        saving = true
                        runCatching {
                            if (useFirebase) {
                                require(!isAdmin) { "Admin seller assignment is not available in the owner-only Firebase workflow." }
                                val values = mapOf(
                                    "species" to payload.species,
                                    "breed" to payload.breed,
                                    "weight" to payload.weight,
                                    "healthStatus" to payload.health_status,
                                    "gender" to payload.gender,
                                    "classification" to payload.classification,
                                    "dateOfBirth" to payload.date_of_birth,
                                    "acquisitionDate" to payload.acquisition_date,
                                    "productionType" to payload.production_type,
                                    "vaccinationStatus" to payload.vaccination_status,
                                    "status" to payload.status,
                                    "location" to payload.location,
                                    "idTag" to payload.id_tag,
                                    "rfidTag" to payload.rfid_tag,
                                    "colorMarkings" to payload.color_markings,
                                    "damId" to payload.dam_id,
                                    "sireId" to payload.sire_id,
                                    "notes" to payload.notes,
                                    "forSale" to false,
                                    "price" to payload.price
                                )
                                com.livestock.mobile.data.FirebaseLivestockRepository()
                                    .saveMyAnimal(animal?.id, values)
                            } else if (animal == null) ApiClient.api.createLivestock(payload)
                            else ApiClient.api.updateLivestock(animal.id, payload)
                        }.onSuccess { onSaved() }
                            .onFailure { onError(it.message ?: "Could not save animal") }
                        saving = false
                    }
                }
            ) { Text(if (saving) "Saving…" else "Save animal") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } }
    )
}

@Composable
fun HealthRecordsDialog(
    animal: LivestockItem,
    useFirebase: Boolean = false,
    onDismiss: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var records by remember(animal.id) { mutableStateOf<List<HealthRecordItem>>(emptyList()) }
    var medicationStocks by remember { mutableStateOf<List<MedicationStockItem>>(emptyList()) }
    var medicationId by remember { mutableStateOf("") }
    var medicationName by remember { mutableStateOf("") }
    var quantityUsed by remember { mutableStateOf("") }
    var meatWithdrawalDays by remember { mutableStateOf("0") }
    var milkWithdrawalDays by remember { mutableStateOf("0") }
    var type by remember { mutableStateOf("Vaccination") }
    var editingRecordId by remember { mutableStateOf<String?>(null) }
    var recordDate by remember { mutableStateOf("") }
    var vet by remember { mutableStateOf("") }
    var nextDue by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var auditEntries by remember { mutableStateOf<List<Map<String, Any?>>?>(null) }
    var reversalRecord by remember { mutableStateOf<HealthRecordItem?>(null) }
    var reversalReason by remember { mutableStateOf("") }
    val firebaseRepository = remember { com.livestock.mobile.data.FirebaseLivestockRepository() }

    suspend fun refresh() {
        if (useFirebase) {
            records = firebaseRepository.listMyHealthRecords(animal.id)
            medicationStocks = firebaseRepository.listMyMedicationStocks()
        } else {
            records = ApiClient.api.healthRecords(animal.id)
            medicationStocks = ApiClient.api.medications()
        }
        loading = false
    }
    LaunchedEffect(animal.id) {
        runCatching { refresh() }.onFailure {
            loading = false
            onError(it.message ?: "Could not load health records")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Health records · ${animal.id_tag ?: animal.id}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loading) Text("Loading records…")
                if (records.isEmpty() && !loading) Text("No health records have been added yet.")
                records.forEach { record ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(record.type ?: "Health record", style = MaterialTheme.typography.titleSmall)
                        Text("Recorded: ${record.record_date ?: "—"}")
                        record.vet?.takeIf { it.isNotBlank() }?.let { Text("Veterinarian: $it") }
                        record.next_due_date?.takeIf { it.isNotBlank() }?.let { Text("Next due: $it") }
                        record.medication_name?.let { Text("Medication: $it · batch ${record.medication_batch.orEmpty()}") }
                        if (record.meat_withdrawal_active) Text("Meat withdrawal active until ${record.meat_release_date}", color = MaterialTheme.colorScheme.error)
                        if (record.milk_withdrawal_active) Text("Milk withdrawal active until ${record.milk_release_date}", color = MaterialTheme.colorScheme.error)
                        record.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                        Row {
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching {
                                        if (useFirebase) firebaseRepository.listMyHealthRecordAudit(animal.id, record.id)
                                        else ApiClient.api.healthRecordHistory(animal.id, record.id)
                                    }.onSuccess { auditEntries = it }
                                        .onFailure { onError(it.message ?: "Could not load audit history") }
                                }
                            }) { Text("History") }
                            if (!(useFirebase && !record.medication_id.isNullOrBlank())) TextButton(onClick = {
                                editingRecordId = record.id
                                type = record.type ?: "Checkup"
                                recordDate = record.record_date.orEmpty()
                                vet = record.vet.orEmpty()
                                nextDue = record.next_due_date.orEmpty()
                                notes = record.notes.orEmpty()
                                medicationId = record.medication_id.orEmpty()
                                medicationName = record.medication_name.orEmpty()
                                quantityUsed = record.quantity_used?.toString().orEmpty()
                                meatWithdrawalDays = record.meat_withdrawal_days?.toString() ?: "0"
                                milkWithdrawalDays = record.milk_withdrawal_days?.toString() ?: "0"
                            }) { Text("Edit") }
                            TextButton(onClick = {
                                if (useFirebase && !record.medication_id.isNullOrBlank()) {
                                    reversalRecord = record
                                    reversalReason = ""
                                } else {
                                    scope.launch {
                                        runCatching {
                                            if (useFirebase) firebaseRepository.deleteMyHealthRecord(animal.id, record.id)
                                            else ApiClient.api.deleteHealthRecord(animal.id, record.id)
                                        }
                                        .onSuccess { runCatching { refresh() }.onFailure { e -> onError(e.message ?: "Refresh failed") } }
                                        .onFailure { onError(it.message ?: "Could not delete record") }
                                    }
                                }
                            }) { Text(if (useFirebase && !record.medication_id.isNullOrBlank()) "Reverse treatment" else "Delete record") }
                        }
                    }
                }
                Text(if (editingRecordId == null) "Add a health record" else "Edit health record", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(type, {
                    type = it
                    if (!it.equals("Treatment", true) && !it.equals("Deworming", true)) {
                        medicationId = ""
                        quantityUsed = ""
                    }
                }, label = { Text("Type: Vaccination, Deworming, Treatment, Diagnosis, Vet Visit or Checkup") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(recordDate, { recordDate = it }, label = { Text("Record date * (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (type.equals("Treatment", true) || type.equals("Deworming", true)) {
                    Text(if (useFirebase) "Medication stock batch (optional; deduction is atomic)" else "Medication (optional)", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(medicationName, { medicationName = it }, label = { Text("Medication name") }, modifier = Modifier.fillMaxWidth())
                    if (editingRecordId == null) medicationStocks.filter { !it.is_expired && it.quantity > 0 }.forEach { item ->
                        TextButton(onClick = {
                            if (medicationId == item.id) { medicationId = ""; quantityUsed = "" }
                            else medicationId = item.id
                        }) {
                            Text("${if (medicationId == item.id) "✓ " else ""}${item.product_name} · ${item.batch_number} · ${item.quantity} ${item.unit}")
                        }
                    }
                    OutlinedTextField(quantityUsed, { quantityUsed = it }, label = { Text("Quantity used (required when a batch is selected)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !useFirebase || (medicationId.isNotBlank() && editingRecordId == null))
                    OutlinedTextField(meatWithdrawalDays, { meatWithdrawalDays = it }, label = { Text("Meat withdrawal days") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(milkWithdrawalDays, { milkWithdrawalDays = it }, label = { Text("Milk withdrawal days") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Text(if (useFirebase) "When a batch is selected, the backend deducts stock and calculates release dates in one transaction. Follow veterinary and product-label guidance." else "Follow the veterinarian and product label. Do not sell or consume products before the calculated release date.", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(vet, { vet = it }, label = { Text("Veterinarian") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(nextDue, { nextDue = it }, label = { Text("Next due date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            }
        },
        confirmButton = {
            Button(
                enabled = recordDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
                    type.lowercase() in listOf("vaccination", "deworming", "treatment", "diagnosis", "vet visit", "checkup") &&
                    (medicationId.isBlank() || (quantityUsed.toDoubleOrNull()?.let { it > 0 } == true)) &&
                    (meatWithdrawalDays.toIntOrNull() ?: -1) >= 0 && (milkWithdrawalDays.toIntOrNull() ?: -1) >= 0,
                onClick = {
                    scope.launch {
                        runCatching {
                            val request = SaveHealthRecordRequest(
                                    type = type.trim(),
                                    record_date = recordDate.trim(),
                                    vet = vet.trim().ifBlank { null },
                                    next_due_date = nextDue.trim().ifBlank { null },
                                    notes = notes.trim().ifBlank { null },
                                    medication_id = medicationId.ifBlank { null },
                                    medication_name = medicationName.trim().ifBlank { null },
                                    quantity_used = quantityUsed.toDoubleOrNull(),
                                    meat_withdrawal_days = meatWithdrawalDays.toIntOrNull() ?: 0,
                                    milk_withdrawal_days = milkWithdrawalDays.toIntOrNull() ?: 0
                                )
                            if (useFirebase) firebaseRepository.saveMyHealthRecord(animal.id, editingRecordId, request)
                            else if (editingRecordId == null) ApiClient.api.createHealthRecord(animal.id, request)
                            else ApiClient.api.updateHealthRecord(animal.id, editingRecordId!!, request)
                        }.onSuccess {
                            editingRecordId = null
                            type = "Vaccination"
                            recordDate = ""
                            vet = ""
                            nextDue = ""
                            notes = ""
                            medicationId = ""
                            medicationName = ""
                            quantityUsed = ""
                            meatWithdrawalDays = "0"
                            milkWithdrawalDays = "0"
                            runCatching { refresh() }.onFailure { onError(it.message ?: "Could not refresh records") }
                        }.onFailure { onError(it.message ?: "Could not save health record") }
                    }
                }
            ) { Text(if (editingRecordId == null) "Add record" else "Update record") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
    reversalRecord?.let { selectedRecord ->
        AlertDialog(
            onDismissRequest = { reversalRecord = null },
            title = { Text("Reverse treatment and restore stock?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This removes the treatment record and restores ${selectedRecord.quantity_used ?: 0.0} ${selectedRecord.quantity_unit.orEmpty()} to the linked medication batch. Enter a reason for the stock reversal.")
                    OutlinedTextField(
                        value = reversalReason,
                        onValueChange = { reversalReason = it },
                        label = { Text("Reversal reason *") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(enabled = reversalReason.isNotBlank(), onClick = {
                    scope.launch {
                        runCatching {
                            firebaseRepository.deleteMyHealthRecord(animal.id, selectedRecord.id, reversalReason.trim())
                        }.onSuccess {
                            reversalRecord = null
                            runCatching { refresh() }.onFailure { onError(it.message ?: "Refresh failed") }
                        }.onFailure { onError(it.message ?: "Could not reverse treatment") }
                    }
                }) { Text("Confirm reversal") }
            },
            dismissButton = { TextButton(onClick = { reversalRecord = null }) { Text("Cancel") } }
        )
    }
    if (!useFirebase) auditEntries?.let { entries ->
        AlertDialog(
            onDismissRequest = { auditEntries = null },
            title = { Text("Health record change history") },
            text = {
                Column(Modifier.height(360.dp).verticalScroll(rememberScrollState())) {
                    if (entries.isEmpty()) Text("No history available.")
                    entries.forEach { entry ->
                        Text("${entry["action"] ?: "CHANGE"} · ${entry["changed_at"] ?: ""}", style = MaterialTheme.typography.titleSmall)
                        Text("${entry["type"] ?: ""} · ${entry["record_date"] ?: ""}")
                        Text("By: ${entry["changed_by_email"] ?: "Unknown"}", style = MaterialTheme.typography.bodySmall)
                        (entry["notes"] as? String)?.takeIf { it.isNotBlank() }?.let { Text(it) }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { auditEntries = null }) { Text("Close") } }
        )
    }
}


@Composable
fun PhotoManagerDialog(
    animal: LivestockItem,
    useFirebase: Boolean = false,
    onDismiss: () -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photos by remember(animal.id) { mutableStateOf(animal.photo_urls) }
    var photoPaths by remember(animal.id) { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val firebaseRepository = remember { com.livestock.mobile.data.FirebaseLivestockRepository() }

    LaunchedEffect(animal.id, useFirebase) {
        if (useFirebase) {
            runCatching {
                photoPaths = firebaseRepository.listMyAnimalPhotoPaths(animal.id)
                photos = photoPaths.map { firebaseRepository.getAnimalPhotoUrl(it) }
            }.onFailure { onError(it.message ?: "Could not load Firebase photos") }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read selected image")
                    require(bytes.size <= 5 * 1024 * 1024) { "Images must be 5 MB or smaller." }
                    val body = bytes.toRequestBody("application/octet-stream".toMediaTypeOrNull())
                    if (useFirebase) {
                        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                        firebaseRepository.uploadAnimalPhoto(animal.id, uri, mime, bytes.size.toLong())
                        photoPaths = firebaseRepository.listMyAnimalPhotoPaths(animal.id)
                        photoPaths.map { firebaseRepository.getAnimalPhotoUrl(it) }
                    } else {
                        val part = MultipartBody.Part.createFormData("file", "animal-photo", body)
                        ApiClient.api.uploadPhoto(animal.id, part)
                        ApiClient.api.livestock().firstOrNull { it.id == animal.id }?.photo_urls.orEmpty()
                    }
                }.onSuccess { photos = it }
                    .onFailure { onError(it.message ?: "Photo upload failed") }
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Animal photos · ${animal.id_tag ?: animal.id}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${photos.size} of 5 photos")
                photos.forEachIndexed { index, url ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(url.substringAfterLast("/"), style = MaterialTheme.typography.bodySmall)
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                val photoId = url.substringAfterLast("/")
                                scope.launch {
                                    busy = true
                                    runCatching {
                                        if (useFirebase) {
                                            firebaseRepository.removeAnimalPhoto(animal.id, photoPaths[index])
                                            photoPaths = firebaseRepository.listMyAnimalPhotoPaths(animal.id)
                                            photoPaths.map { firebaseRepository.getAnimalPhotoUrl(it) }
                                        } else {
                                            ApiClient.api.deletePhoto(animal.id, photoId)
                                            ApiClient.api.livestock().firstOrNull { it.id == animal.id }?.photo_urls.orEmpty()
                                        }
                                    }.onSuccess { photos = it }
                                        .onFailure { onError(it.message ?: "Could not remove photo") }
                                    busy = false
                                }
                            }
                        ) { Text("Remove") }
                    }
                }
                Text("JPEG, PNG, WebP and GIF · maximum 5 MB each")
            }
        },
        confirmButton = {
            Button(enabled = !busy && photos.size < 5, onClick = { picker.launch("image/*") }) {
                Text(if (busy) "Working…" else "Choose photo")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}


@Composable
fun BreedingRecordsDialog(
    animal: LivestockItem,
    useFirebase: Boolean = false,
    onDismiss: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var records by remember(animal.id) { mutableStateOf<List<BreedingRecordItem>>(emptyList()) }
    var eventType by remember { mutableStateOf("HEAT") }
    var eventDate by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var sireId by remember { mutableStateOf("") }
    var expectedDate by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf("PREGNANT") }
    var offspringIds by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    val firebaseRepository = remember { com.livestock.mobile.data.FirebaseLivestockRepository() }
    suspend fun refresh() {
        records = if (useFirebase) firebaseRepository.listMyBreedingRecords(animal.id)
            else ApiClient.api.breedingRecords(animal.id)
        loading = false
    }
    LaunchedEffect(animal.id, useFirebase) {
        runCatching { refresh() }.onFailure {
            loading = false
            onError(it.message ?: "Could not load breeding history")
        }
    }
    val normalizedType = eventType.trim().uppercase()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Breeding history · ${animal.id_tag ?: animal.id}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loading) Text("Loading breeding events…")
                if (!loading && records.isEmpty()) Text("No breeding events recorded yet.")
                records.forEach { record ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text("${record.event_type.replace('_', ' ')} · ${record.event_date}", style = MaterialTheme.typography.titleSmall)
                        record.sire_id?.let { Text("Sire: $it", style = MaterialTheme.typography.bodySmall) }
                        record.expected_birth_date?.let { Text("Expected birth: $it", style = MaterialTheme.typography.bodySmall) }
                        record.outcome?.let { Text("Outcome: $it", style = MaterialTheme.typography.bodySmall) }
                        if (record.offspring_ids.isNotEmpty()) Text("Offspring: ${record.offspring_ids.joinToString()}", style = MaterialTheme.typography.bodySmall)
                        record.notes?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        TextButton(onClick = {
                            scope.launch {
                                runCatching {
                                    if (useFirebase) firebaseRepository.deleteMyBreedingRecord(animal.id, record.id)
                                    else ApiClient.api.deleteBreedingRecord(animal.id, record.id)
                                    refresh()
                                }
                                    .onFailure { onError(it.message ?: "Could not delete breeding event") }
                            }
                        }) { Text("Delete event") }
                    }
                }
                Text("Add breeding event", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(eventType, { eventType = it.uppercase() }, label = { Text("Type: HEAT, MATING, PREGNANCY_CONFIRMATION, PREGNANCY_OUTCOME, BIRTH") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(eventDate, { eventDate = it }, label = { Text("Event date * (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (normalizedType in listOf("MATING", "PREGNANCY_CONFIRMATION", "BIRTH")) {
                    OutlinedTextField(sireId, { sireId = it }, label = { Text("Sire animal ID *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                if (normalizedType == "PREGNANCY_CONFIRMATION") {
                    OutlinedTextField(expectedDate, { expectedDate = it }, label = { Text("Expected birth date * (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                if (normalizedType == "PREGNANCY_OUTCOME") {
                    OutlinedTextField(outcome, { outcome = it.uppercase() }, label = { Text("Outcome: PREGNANT, ABORTED, STILLBORN, COMPLICATION, OTHER") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                if (normalizedType == "BIRTH") {
                    OutlinedTextField(offspringIds, { offspringIds = it }, label = { Text("Registered offspring IDs (comma-separated) *") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Text("Register each offspring as an animal first. Its date of birth must match this birth date.", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            }
        },
        confirmButton = {
            Button(
                enabled = !saving && normalizedType in listOf("HEAT", "MATING", "PREGNANCY_CONFIRMATION", "PREGNANCY_OUTCOME", "BIRTH")
                    && eventDate.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
                    && (normalizedType != "PREGNANCY_CONFIRMATION" || expectedDate.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")))
                    && (normalizedType != "MATING" || sireId.isNotBlank())
                    && (normalizedType != "BIRTH" || offspringIds.split(',').any { it.isNotBlank() }),
                onClick = {
                    val payload = SaveBreedingRecordRequest(
                        event_type = normalizedType,
                        event_date = eventDate.trim(),
                        expected_birth_date = if (normalizedType == "PREGNANCY_CONFIRMATION") expectedDate.trim().ifBlank { null } else null,
                        sire_id = if (normalizedType in listOf("MATING", "PREGNANCY_CONFIRMATION", "BIRTH")) sireId.trim().ifBlank { null } else null,
                        outcome = if (normalizedType == "PREGNANCY_OUTCOME") outcome.trim().uppercase() else null,
                        offspring_ids = if (normalizedType == "BIRTH") offspringIds.split(',').map { it.trim() }.filter { it.isNotBlank() } else emptyList(),
                        notes = notes.trim().ifBlank { null }
                    )
                    scope.launch {
                        saving = true
                        runCatching {
                            if (useFirebase) firebaseRepository.createMyBreedingRecord(animal.id, payload)
                            else ApiClient.api.createBreedingRecord(animal.id, payload)
                            refresh()
                        }
                            .onSuccess {
                                eventType = "HEAT"; eventDate = java.time.LocalDate.now().toString(); sireId = ""
                                expectedDate = ""; offspringIds = ""; notes = ""
                            }
                            .onFailure { onError(it.message ?: "Could not save breeding event") }
                        saving = false
                    }
                }
            ) { Text(if (saving) "Saving…" else "Save event") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Close") } }
    )
}

@Composable
fun MedicationStockDialog(
    item: MedicationStockItem?,
    useFirebase: Boolean = false,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var productName by remember(item?.id) { mutableStateOf(item?.product_name.orEmpty()) }
    var batchNumber by remember(item?.id) { mutableStateOf(item?.batch_number.orEmpty()) }
    var quantity by remember(item?.id) { mutableStateOf(item?.quantity?.toString().orEmpty()) }
    var unit by remember(item?.id) { mutableStateOf(item?.unit.orEmpty()) }
    var expiryDate by remember(item?.id) { mutableStateOf(item?.expiry_date.orEmpty()) }
    var supplier by remember(item?.id) { mutableStateOf(item?.supplier.orEmpty()) }
    var threshold by remember(item?.id) { mutableStateOf(item?.low_stock_threshold?.toString() ?: "0") }
    var saving by remember { mutableStateOf(false) }
    var movementType by remember { mutableStateOf("RECEIPT") }
    var movementQuantity by remember { mutableStateOf("") }
    var movementNote by remember { mutableStateOf("") }
    var movements by remember(item?.id) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    val firebaseRepository = remember { com.livestock.mobile.data.FirebaseLivestockRepository() }
    LaunchedEffect(item?.id, useFirebase) {
        if (useFirebase && item != null) {
            runCatching { movements = firebaseRepository.listMyMedicationMovements(item.id) }
                .onFailure { onError(it.message ?: "Could not load stock movements") }
        }
    }
    val parsedMovement = movementQuantity.toDoubleOrNull()
    val parsedQuantity = quantity.toDoubleOrNull()
    val parsedThreshold = threshold.toDoubleOrNull()
    val valid = productName.isNotBlank() && batchNumber.isNotBlank() && unit.isNotBlank()
        && expiryDate.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
        && parsedQuantity != null && parsedQuantity.isFinite() && parsedQuantity >= 0
        && parsedThreshold != null && parsedThreshold.isFinite() && parsedThreshold >= 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item == null) "Add medication stock" else "Edit medication stock") },
        text = {
            Column(
                Modifier.fillMaxWidth().height(520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(productName, { productName = it }, label = { Text("Product name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(batchNumber, { batchNumber = it }, label = { Text("Batch number *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(quantity, { quantity = it }, label = { Text(if (useFirebase && item != null) "Current quantity (read-only)" else "Opening quantity *") }, modifier = Modifier.fillMaxWidth(), singleLine = true, readOnly = useFirebase && item != null)
                OutlinedTextField(unit, { unit = it }, label = { Text("Unit * (ml, tablets, g)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(expiryDate, { expiryDate = it }, label = { Text("Expiry date * (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(supplier, { supplier = it }, label = { Text("Supplier") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(threshold, { threshold = it }, label = { Text("Low-stock threshold") }, modifier = Modifier.fillMaxWidth())
                if (useFirebase && item != null) {
                    HorizontalDivider()
                    Text("Record a stock movement", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(movementType, { movementType = it.trim().uppercase() }, label = { Text("Type: RECEIPT, ADJUSTMENT or WASTAGE") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(movementQuantity, { movementQuantity = it }, label = { Text("Quantity change *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(movementNote, { movementNote = it }, label = { Text("Reason / reference") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Button(enabled = !saving && parsedMovement != null && parsedMovement > 0
                        && movementType in setOf("RECEIPT", "ADJUSTMENT", "WASTAGE"), onClick = {
                        scope.launch {
                            saving = true
                            runCatching {
                                val delta = if (movementType == "WASTAGE") -(parsedMovement ?: 0.0) else (parsedMovement ?: 0.0)
                                firebaseRepository.adjustMyMedicationStock(item.id, movementType, delta, movementNote.trim().ifBlank { null })
                                movements = firebaseRepository.listMyMedicationMovements(item.id)
                                quantity = firebaseRepository.listMyMedicationStocks().firstOrNull { it.id == item.id }?.quantity?.toString() ?: quantity
                                onSaved()
                                movementQuantity = ""
                                movementNote = ""
                            }.onFailure { onError(it.message ?: "Could not record stock movement") }
                            saving = false
                        }
                    }) { Text("Record movement") }
                    Text("Movement history", style = MaterialTheme.typography.titleSmall)
                    if (movements.isEmpty()) Text("No movements recorded yet.", style = MaterialTheme.typography.bodySmall)
                    movements.take(8).forEach { movement ->
                        Text("${movement["type"]} · ${movement["quantityDelta"]} · balance ${movement["quantityAfter"]}", style = MaterialTheme.typography.bodySmall)
                        (movement["note"] as? String)?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                Text("Use veterinary medicines only as directed by a veterinarian and the product label. Never use expired products.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(enabled = valid && !saving, onClick = {
                val request = SaveMedicationStockRequest(
                    product_name = productName.trim(),
                    batch_number = batchNumber.trim(),
                    quantity = parsedQuantity ?: 0.0,
                    unit = unit.trim(),
                    expiry_date = expiryDate.trim(),
                    supplier = supplier.trim().ifBlank { null },
                    low_stock_threshold = parsedThreshold ?: 0.0
                )
                scope.launch {
                    saving = true
                    runCatching {
                        if (useFirebase) {
                            if (item == null) firebaseRepository.createMyMedicationStock(request)
                            else firebaseRepository.updateMyMedicationStock(item.id, request)
                        } else if (item == null) ApiClient.api.createMedication(request)
                        else ApiClient.api.updateMedication(item.id, request)
                    }.onSuccess {
                        onSaved()
                        onDismiss()
                    }.onFailure { onError(it.message ?: "Could not save medication stock") }
                    saving = false
                }
            }) { Text(if (saving) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } }
    )
}

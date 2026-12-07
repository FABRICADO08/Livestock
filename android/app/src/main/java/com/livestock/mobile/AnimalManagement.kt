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
import com.livestock.mobile.data.HealthRecordItem
import com.livestock.mobile.data.LivestockItem
import com.livestock.mobile.data.SaveHealthRecordRequest
import com.livestock.mobile.data.SaveLivestockRequest
import kotlinx.coroutines.launch

@Composable
fun AnimalEditorDialog(
    animal: LivestockItem?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var species by remember(animal) { mutableStateOf(animal?.species.orEmpty()) }
    var breed by remember(animal) { mutableStateOf(animal?.breed.orEmpty()) }
    var classification by remember(animal) { mutableStateOf(animal?.classification.orEmpty()) }
    var acquisitionDate by remember(animal) { mutableStateOf(animal?.acquisition_date.orEmpty()) }
    var productionType by remember(animal) { mutableStateOf(animal?.production_type.orEmpty()) }
    var vaccinationStatus by remember(animal) { mutableStateOf(animal?.vaccination_status.orEmpty()) }
    var status by remember(animal) { mutableStateOf(animal?.status ?: "ACTIVE") }
    var forSale by remember(animal) { mutableStateOf(animal?.for_sale ?: true) }
    var tag by remember(animal) { mutableStateOf(animal?.id_tag.orEmpty()) }
    var rfidTag by remember(animal) { mutableStateOf(animal?.rfid_tag.orEmpty()) }
    var colour by remember(animal) { mutableStateOf(animal?.colour.orEmpty()) }
    var markings by remember(animal) { mutableStateOf(animal?.markings.orEmpty()) }
    var damId by remember(animal) { mutableStateOf(animal?.dam_id.orEmpty()) }
    var sireId by remember(animal) { mutableStateOf(animal?.sire_id.orEmpty()) }
    var gender by remember(animal) { mutableStateOf(animal?.gender.orEmpty()) }
    var dateOfBirth by remember(animal) { mutableStateOf(animal?.date_of_birth.orEmpty()) }
    var weight by remember(animal) { mutableStateOf(animal?.weight?.toString().orEmpty()) }
    var health by remember(animal) { mutableStateOf(animal?.health_status ?: "Healthy") }
    var location by remember(animal) { mutableStateOf(animal?.location.orEmpty()) }
    var notes by remember(animal) { mutableStateOf(animal?.notes.orEmpty()) }
    var price by remember(animal) { mutableStateOf(animal?.price?.toString().orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var offspringIds by remember(animal) { mutableStateOf(animal?.offspring_ids.orEmpty()) }

    LaunchedEffect(animal?.id) {
        if (animal != null) {
            runCatching { ApiClient.api.getLivestock(animal.id) }
                .onSuccess { offspringIds = it.offspring_ids }
                .onFailure { onError(it.message ?: "Could not load related animal records") }
        }
    }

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
                OutlinedTextField(classification, { classification = it }, label = { Text("Classification / type") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(acquisitionDate, { acquisitionDate = it }, label = { Text("Acquisition date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(productionType, { productionType = it }, label = { Text("Production type") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(vaccinationStatus, { vaccinationStatus = it }, label = { Text("Vaccination status") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(status, { status = it.uppercase() }, label = { Text("Lifecycle status (ACTIVE / SOLD / DEAD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = forSale, onCheckedChange = { forSale = it })
                    Text("List this animal for sale")
                }
                OutlinedTextField(tag, { tag = it }, label = { Text("ID tag *") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = animal == null)
                OutlinedTextField(rfidTag, { rfidTag = it }, label = { Text("RFID tag") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(colour, { colour = it }, label = { Text("Colour") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(markings, { markings = it }, label = { Text("Distinctive markings") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(damId, { damId = it }, label = { Text("Dam (mother) record ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(sireId, { sireId = it }, label = { Text("Sire (father) record ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("Parent links are optional. Use the Record ID shown on the animal card; the server validates sex and species.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(gender, { gender = it }, label = { Text("Gender") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(dateOfBirth, { dateOfBirth = it }, label = { Text("Date of birth * (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(weight, { weight = it }, label = { Text("Weight (kg)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(health, { health = it }, label = { Text("Health status") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(location, { location = it }, label = { Text("Location") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(price, { price = it }, label = { Text("Asking price (ZAR)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                if (offspringIds.isNotEmpty()) {
                    Text("Offspring record IDs", style = MaterialTheme.typography.titleMedium)
                    offspringIds.forEach { Text(it) }
                }
                if (animal?.archived == true) {
                    Text("Archived: " + (animal.archived_at?.take(10) ?: "Date not recorded"))
                }
                animal?.restored_at?.let { Text("Last restored: " + it.take(10)) }
                if (animal != null && animal.ownership_history.isNotEmpty()) {
                    Text("Ownership history", style = MaterialTheme.typography.titleMedium)
                    animal.ownership_history.forEach { event ->
                        val owner = event["owner_name"]?.toString()
                            ?: event["owner_email"]?.toString()
                            ?: "Recorded owner"
                        val started = event["started_at"]?.toString()?.take(10) ?: "Date not recorded"
                        Text(owner + " · " + started)
                    }
                }
                Text("Required fields are marked with *.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = !saving && species.isNotBlank() && tag.isNotBlank() && dateOfBirth.matches(Regex("\\d{4}-\\d{2}-\\d{2}")),
                onClick = {
                    val payload = SaveLivestockRequest(
                        species = species.trim(),
                        breed = breed.trim().ifBlank { null },
                        weight = weight.toDoubleOrNull(),
                        health_status = health.trim().ifBlank { "Healthy" },
                        gender = gender.trim().ifBlank { null },
                        date_of_birth = dateOfBirth.trim(),
                        acquisition_date = acquisitionDate.trim().ifBlank { null },
                        production_type = productionType.trim().ifBlank { null },
                        vaccination_status = vaccinationStatus.trim().ifBlank { null },
                        status = status.trim().ifBlank { "ACTIVE" },
                        classification = classification.trim().ifBlank { null },
                        location = location.trim().ifBlank { null },
                        id_tag = tag.trim().ifBlank { null },
                        rfid_tag = rfidTag.trim().ifBlank { null },
                        colour = colour.trim().ifBlank { null },
                        markings = markings.trim().ifBlank { null },
                        dam_id = damId.trim().ifBlank { null },
                        sire_id = sireId.trim().ifBlank { null },
                        notes = notes.trim().ifBlank { null },
                        for_sale = forSale,
                        price = price.toDoubleOrNull()
                    )
                    scope.launch {
                        saving = true
                        runCatching {
                            if (animal == null) ApiClient.api.createLivestock(payload)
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
    onDismiss: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var records by remember(animal.id) { mutableStateOf<List<HealthRecordItem>>(emptyList()) }
    var type by remember { mutableStateOf("Vaccination") }
    var recordDate by remember { mutableStateOf("") }
    var vet by remember { mutableStateOf("") }
    var nextDue by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    suspend fun refresh() {
        records = ApiClient.api.healthRecords(animal.id)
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
                        record.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { ApiClient.api.deleteHealthRecord(animal.id, record.id) }
                                    .onSuccess { runCatching { refresh() }.onFailure { e -> onError(e.message ?: "Refresh failed") } }
                                    .onFailure { onError(it.message ?: "Could not delete record") }
                            }
                        }) { Text("Delete record") }
                    }
                }
                Text("Add a health record", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(type, { type = it }, label = { Text("Type: Vaccination, Treatment or Checkup") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(recordDate, { recordDate = it }, label = { Text("Record date * (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(vet, { vet = it }, label = { Text("Veterinarian") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(nextDue, { nextDue = it }, label = { Text("Next due date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            }
        },
        confirmButton = {
            Button(
                enabled = recordDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
                    type.lowercase() in listOf("vaccination", "treatment", "checkup"),
                onClick = {
                    scope.launch {
                        runCatching {
                            ApiClient.api.createHealthRecord(
                                animal.id,
                                SaveHealthRecordRequest(
                                    type = type.trim(),
                                    record_date = recordDate.trim(),
                                    vet = vet.trim().ifBlank { null },
                                    next_due_date = nextDue.trim().ifBlank { null },
                                    notes = notes.trim().ifBlank { null }
                                )
                            )
                        }.onSuccess {
                            recordDate = ""
                            vet = ""
                            nextDue = ""
                            notes = ""
                            runCatching { refresh() }.onFailure { onError(it.message ?: "Could not refresh records") }
                        }.onFailure { onError(it.message ?: "Could not save health record") }
                    }
                }
            ) { Text("Add record") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}


@Composable
fun PhotoManagerDialog(
    animal: LivestockItem,
    onDismiss: () -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photos by remember(animal.id) { mutableStateOf(animal.photo_urls) }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read selected image")
                    require(bytes.size <= 5 * 1024 * 1024) { "Images must be 5 MB or smaller." }
                    val body = bytes.toRequestBody("application/octet-stream".toMediaTypeOrNull())
                    val part = MultipartBody.Part.createFormData("file", "animal-photo", body)
                    ApiClient.api.uploadPhoto(animal.id, part)
                    ApiClient.api.livestock().firstOrNull { it.id == animal.id }?.photo_urls.orEmpty()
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
                photos.forEach { url ->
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
                                        ApiClient.api.deletePhoto(animal.id, photoId)
                                        ApiClient.api.livestock().firstOrNull { it.id == animal.id }?.photo_urls.orEmpty()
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

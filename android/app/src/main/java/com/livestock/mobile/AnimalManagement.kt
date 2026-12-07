package com.livestock.mobile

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
    var tag by remember(animal) { mutableStateOf(animal?.id_tag.orEmpty()) }
    var gender by remember(animal) { mutableStateOf(animal?.gender.orEmpty()) }
    var dateOfBirth by remember(animal) { mutableStateOf(animal?.date_of_birth.orEmpty()) }
    var weight by remember(animal) { mutableStateOf(animal?.weight?.toString().orEmpty()) }
    var health by remember(animal) { mutableStateOf(animal?.health_status ?: "Healthy") }
    var location by remember(animal) { mutableStateOf(animal?.location.orEmpty()) }
    var notes by remember(animal) { mutableStateOf("") }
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
                OutlinedTextField(gender, { gender = it }, label = { Text("Gender") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(dateOfBirth, { dateOfBirth = it }, label = { Text("Date of birth * (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(weight, { weight = it }, label = { Text("Weight (kg)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(health, { health = it }, label = { Text("Health status") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(location, { location = it }, label = { Text("Location") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(price, { price = it }, label = { Text("Asking price (ZAR)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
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
                        location = location.trim().ifBlank { null },
                        id_tag = tag.trim().ifBlank { null },
                        notes = notes.trim().ifBlank { null },
                        for_sale = price.toDoubleOrNull() != null,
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

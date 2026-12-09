package com.livestock.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.livestock.mobile.data.ApiClient
import com.livestock.mobile.data.LivestockItem
import com.livestock.mobile.data.SaveWeightRecordRequest
import com.livestock.mobile.data.WeightRecordItem
import kotlinx.coroutines.launch

@Composable
fun WeightHistoryDialog(
    animal: LivestockItem,
    useFirebase: Boolean = false,
    onDismiss: () -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var records by remember(animal.id) { mutableStateOf<List<WeightRecordItem>>(emptyList()) }
    var loading by remember(animal.id) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var weightText by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("kg") }
    var measuredAt by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var notes by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<WeightRecordItem?>(null) }
    val firebaseRepository = remember { com.livestock.mobile.data.FirebaseLivestockRepository() }

    fun refresh() {
        scope.launch {
            loading = true
            runCatching {
                if (useFirebase) firebaseRepository.listMyWeightRecords(animal.id)
                else ApiClient.api.weightHistory(animal.id)
            }.onSuccess { records = it.sortedBy(WeightRecordItem::measured_at) }
                .onFailure { onError(it.message ?: "Could not load weight history.") }
            loading = false
        }
    }

    LaunchedEffect(animal.id) {
        runCatching {
            if (useFirebase) firebaseRepository.listMyWeightRecords(animal.id)
            else ApiClient.api.weightHistory(animal.id)
        }.onSuccess { records = it.sortedBy(WeightRecordItem::measured_at) }
            .onFailure { onError(it.message ?: "Could not load weight history.") }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weight history · ${animal.id_tag ?: animal.id}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val latest = records.lastOrNull()
                Text(
                    latest?.let { "Latest: ${"%.1f".format(it.weight)} ${it.unit} · ${it.measured_at}" }
                        ?: "No weight measurements recorded yet.",
                    style = MaterialTheme.typography.titleSmall
                )
                if (loading) Text("Loading measurements…")
                WeightTrendChart(records)
                Text("Add or correct a measurement", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    weightText, { weightText = it },
                    label = { Text("Weight *") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    unit, { unit = it.trim().lowercase() },
                    label = { Text("Unit (kg or lb) *") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    measuredAt, { measuredAt = it },
                    label = { Text("Measurement date * (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    source, { source = it },
                    label = { Text("Source (e.g. weigh scale)") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    notes, { notes = it },
                    label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !saving && weightText.toDoubleOrNull()?.let { it > 0 } == true
                            && unit in listOf("kg", "lb")
                            && measuredAt.matches(Regex("\\d{4}-\\d{2}-\\d{2}")),
                        onClick = {
                            val value = weightText.toDoubleOrNull() ?: return@Button
                            val payload = SaveWeightRecordRequest(
                                weight = value,
                                unit = unit,
                                measured_at = measuredAt.trim(),
                                notes = notes.trim().ifBlank { null },
                                source = source.trim().ifBlank { null }
                            )
                            scope.launch {
                                saving = true
                                runCatching {
                                    if (useFirebase) firebaseRepository.saveMyWeightRecord(animal.id, editingId, payload)
                                    else if (editingId == null) ApiClient.api.createWeightRecord(animal.id, payload)
                                    else ApiClient.api.updateWeightRecord(animal.id, editingId!!, payload)
                                }.onSuccess {
                                    editingId = null
                                    weightText = ""
                                    notes = ""
                                    source = ""
                                    refresh()
                                }.onFailure { onError(it.message ?: "Could not save measurement.") }
                                saving = false
                            }
                        }
                    ) { Text(if (saving) "Saving…" else if (editingId == null) "Save measurement" else "Save correction") }
                    if (editingId != null) {
                        TextButton(onClick = {
                            editingId = null
                            weightText = ""
                            notes = ""
                            source = ""
                        }) { Text("Cancel edit") }
                    }
                }
                Text("Measurement history", style = MaterialTheme.typography.titleSmall)
                if (records.isEmpty()) {
                    Text("Measurements will appear here in date order. Add the first weight above.")
                } else {
                    records.asReversed().forEach { record ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${record.measured_at} · ${"%.1f".format(record.weight)} ${record.unit}", style = MaterialTheme.typography.titleSmall)
                                record.source?.takeIf { it.isNotBlank() }?.let { Text("Source: $it") }
                                record.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        editingId = record.id
                                        weightText = record.weight.toString()
                                        unit = record.unit
                                        measuredAt = record.measured_at
                                        notes = record.notes.orEmpty()
                                        source = record.source.orEmpty()
                                    }) { Text("Edit") }
                                    TextButton(onClick = { deleteTarget = record }) { Text("Remove") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Remove measurement?") },
            text = { Text("This measurement will be hidden from the active history, but its audit record will be retained.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        runCatching {
                            if (useFirebase) firebaseRepository.removeMyWeightRecord(animal.id, target.id)
                            else ApiClient.api.deleteWeightRecord(animal.id, target.id)
                        }
                            .onSuccess { deleteTarget = null; refresh() }
                            .onFailure { onError(it.message ?: "Could not remove measurement.") }
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun WeightTrendChart(records: List<WeightRecordItem>) {
    val points = records.mapNotNull { record ->
        val kg = record.weight_kg ?: if (record.unit.equals("lb", true)) record.weight * 0.45359237 else record.weight
        kg.takeIf { it.isFinite() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Growth trend (kg)", style = MaterialTheme.typography.bodySmall)
        if (points.isEmpty()) {
            Text("A chart will appear after the first measurement.", style = MaterialTheme.typography.bodySmall)
        } else {
            val chartColor = MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                val min = points.minOrNull() ?: 0.0
                val max = points.maxOrNull() ?: 1.0
                val range = (max - min).takeIf { it > 0.0 } ?: 1.0
                val left = 12f
                val right = size.width - 12f
                val top = 12f
                val bottom = size.height - 12f
                val coords = points.mapIndexed { index, value ->
                    val x = if (points.size == 1) (left + right) / 2f
                    else left + (right - left) * index / (points.size - 1)
                    val y = bottom - ((value - min) / range).toFloat() * (bottom - top)
                    Offset(x, y)
                }
                if (coords.size > 1) {
                    val path = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        coords.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(path, color = chartColor, style = Stroke(width = 4f))
                }
                coords.forEach { drawCircle(chartColor, radius = 5f, center = it) }
            }
            Text(
                "Range: ${"%.1f".format(points.minOrNull())}–${"%.1f".format(points.maxOrNull())} kg",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

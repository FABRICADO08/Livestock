package com.livestock.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.livestock.mobile.data.FarmInventoryItem
import com.livestock.mobile.data.SaveFarmInventoryRequest

@Composable
fun FarmInventoryScreen(
    items: List<FarmInventoryItem>,
    loading: Boolean,
    errorMessage: String?,
    onCreate: (SaveFarmInventoryRequest) -> Unit,
    onMovement: (FarmInventoryItem, String, Double, String?, String?, String?) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var movementItem by remember { mutableStateOf<FarmInventoryItem?>(null) }
    var movementType by remember { mutableStateOf("RECEIPT") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Feed & farm inventory", style = MaterialTheme.typography.titleLarge)
        Text("Track feed and consumables. Medication batches remain in Medication Stock.")
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = { showCreate = true }) { Text("Add inventory item") }
        if (loading) Text("Loading inventory…")
        if (items.isEmpty() && !loading) Text("No feed or farm supplies recorded yet.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.id }) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text(item.category.replace('_', ' '))
                        Text("Available: ${item.quantity} ${item.unit} · Reorder at ${item.reorder_level}")
                        item.supplier?.takeIf { it.isNotBlank() }?.let { Text("Supplier: $it") }
                        item.expiry_date?.takeIf { it.isNotBlank() }?.let { Text("Expiry: $it") }
                        Text("Status: ${item.status.replace('_', ' ')}",
                            color = if (item.status == "IN_STOCK") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("RECEIPT", "USAGE", "ADJUSTMENT", "WASTAGE").forEach { type ->
                                OutlinedButton(onClick = { movementItem = item; movementType = type }) {
                                    Text(type.lowercase().replaceFirstChar { it.uppercase() })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("FEED") }
        var unit by remember { mutableStateOf("kg") }
        var opening by remember { mutableStateOf("0") }
        var reorder by remember { mutableStateOf("0") }
        var supplier by remember { mutableStateOf("") }
        var expiry by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Add farm inventory item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Item name") }, singleLine = true)
                    OutlinedTextField(category, { category = it.uppercase() }, label = { Text("Category: FEED or FARM_SUPPLY") }, singleLine = true)
                    OutlinedTextField(unit, { unit = it }, label = { Text("Unit") }, singleLine = true)
                    OutlinedTextField(opening, { opening = it }, label = { Text("Opening quantity") }, singleLine = true)
                    OutlinedTextField(reorder, { reorder = it }, label = { Text("Reorder level") }, singleLine = true)
                    OutlinedTextField(supplier, { supplier = it }, label = { Text("Supplier (optional)") }, singleLine = true)
                    OutlinedTextField(expiry, { expiry = it }, label = { Text("Expiry YYYY-MM-DD (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val openingValue = opening.toDoubleOrNull()
                    val reorderValue = reorder.toDoubleOrNull()
                    if (name.isNotBlank() && unit.isNotBlank() && category in setOf("FEED", "FARM_SUPPLY")
                        && openingValue != null && openingValue >= 0 && reorderValue != null && reorderValue >= 0) {
                        onCreate(SaveFarmInventoryRequest(name.trim(), category, unit.trim(), openingValue, reorderValue,
                            supplier.trim().ifBlank { null }, expiry.trim().ifBlank { null }))
                        showCreate = false
                    }
                }) { Text("Save item") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
    movementItem?.let { item ->
        var amount by remember(item.id, movementType) { mutableStateOf("") }
        var note by remember(item.id, movementType) { mutableStateOf("") }
        var camp by remember(item.id, movementType) { mutableStateOf("") }
        var group by remember(item.id, movementType) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { movementItem = null },
            title = { Text("${movementType.lowercase().replaceFirstChar { it.uppercase() }} · ${item.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(amount, { amount = it }, label = { Text(if (movementType == "ADJUSTMENT") "Signed change (${item.unit})" else "Quantity (${item.unit})") }, singleLine = true)
                    OutlinedTextField(note, { note = it }, label = { Text("Reason / reference") })
                    if (movementType == "USAGE") {
                        OutlinedTextField(camp, { camp = it }, label = { Text("Camp ID (optional)") }, singleLine = true)
                        OutlinedTextField(group, { group = it }, label = { Text("Group ID (optional)") }, singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val value = amount.toDoubleOrNull()
                    if (value != null && (if (movementType == "ADJUSTMENT") value != 0.0 else value > 0)) {
                        val delta = when (movementType) {
                            "RECEIPT" -> value
                            "ADJUSTMENT" -> value
                            else -> -value
                        }
                        onMovement(item, movementType, delta, note.trim().ifBlank { null },
                            camp.trim().ifBlank { null }, group.trim().ifBlank { null })
                        movementItem = null
                    }
                }) { Text("Record movement") }
            },
            dismissButton = { TextButton(onClick = { movementItem = null }) { Text("Cancel") } }
        )
    }
}

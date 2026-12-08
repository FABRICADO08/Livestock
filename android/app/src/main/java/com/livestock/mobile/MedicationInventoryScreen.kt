package com.livestock.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.livestock.mobile.data.LivestockItem
import com.livestock.mobile.data.MedicationProductItem
import com.livestock.mobile.data.MedicationTreatmentRequest
import com.livestock.mobile.data.SaveMedicationProductRequest
import kotlinx.coroutines.launch

@Composable
fun MedicationInventoryScreen(onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var products by remember { mutableStateOf<List<MedicationProductItem>>(emptyList()) }
    var warnings by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var animals by remember { mutableStateOf<List<LivestockItem>>(emptyList()) }
    var productMenuExpanded by remember { mutableStateOf(false) }
    var animalMenuExpanded by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var editingProductId by remember { mutableStateOf<String?>(null) }
    var productName by remember { mutableStateOf("") }
    var batch by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("ml") }
    var expiry by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var threshold by remember { mutableStateOf("0") }
    var productId by remember { mutableStateOf("") }
    var animalId by remember { mutableStateOf("") }
    var treatmentDate by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var quantityUsed by remember { mutableStateOf("") }
    var meatDays by remember { mutableStateOf("0") }
    var milkDays by remember { mutableStateOf("0") }
    var vet by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }

    suspend fun refresh() {
        products = ApiClient.api.medicationProducts()
        warnings = ApiClient.api.medicationWithdrawals()
        animals = ApiClient.api.livestock()
    }

    LaunchedEffect(Unit) {
        runCatching { refresh() }
            .onFailure { onError(it.message ?: "Could not load medication inventory") }
        loading = false
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Medication inventory", style = MaterialTheme.typography.headlineSmall)
        Text("Track veterinary products, batches, expiry dates and available stock.")
        if (loading) Text("Loading inventory…")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                scope.launch {
                    runCatching { refresh() }.onFailure { onError(it.message ?: "Refresh failed") }
                }
            }) { Text("Refresh") }
        }
        products.forEach { product ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(product.product_name, style = MaterialTheme.typography.titleMedium)
                    Text("Batch: ${product.batch_number ?: "—"}")
                    Text("Stock: ${product.quantity} ${product.unit}")
                    Text("Expiry: ${product.expiry_date ?: "Not set"}")
                    Text("Supplier: ${product.supplier ?: "Not set"}")
                    if (product.expired) Text("EXPIRED — do not use", color = MaterialTheme.colorScheme.error)
                    else if (product.expiring_soon) Text("Expiring within 30 days", color = MaterialTheme.colorScheme.error)
                    if (product.low_stock) Text("Low stock threshold reached", color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        editingProductId = product.id
                        productName = product.product_name
                        batch = product.batch_number.orEmpty()
                        quantity = product.quantity.toString()
                        unit = product.unit
                        expiry = product.expiry_date.orEmpty()
                        supplier = product.supplier.orEmpty()
                        threshold = product.low_stock_threshold.toString()
                    }) { Text("Edit") }
                    TextButton(onClick = {
                        scope.launch {
                            runCatching { ApiClient.api.deleteMedicationProduct(product.id); refresh() }
                                .onFailure { onError(it.message ?: "Could not delete product") }
                        }
                    }) { Text("Delete product") }
                    }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add medication product", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(productName, { productName = it }, label = { Text("Product name *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(batch, { batch = it }, label = { Text("Batch number") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(quantity, { quantity = it }, label = { Text("Quantity *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(unit, { unit = it }, label = { Text("Unit (ml, g, tablets…) *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(expiry, { expiry = it }, label = { Text("Expiry date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(supplier, { supplier = it }, label = { Text("Supplier") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(threshold, { threshold = it }, label = { Text("Low-stock threshold") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Button(
                    enabled = productName.isNotBlank() && unit.isNotBlank() && (quantity.toDoubleOrNull() ?: -1.0) >= 0,
                    onClick = {
                        scope.launch {
                            runCatching {
                                val payload = SaveMedicationProductRequest(
                                        product_name = productName.trim(),
                                        batch_number = batch.trim().ifBlank { null },
                                        quantity = quantity.toDouble(),
                                        unit = unit.trim(),
                                        expiry_date = expiry.trim().ifBlank { null },
                                        supplier = supplier.trim().ifBlank { null },
                                        low_stock_threshold = threshold.toDoubleOrNull() ?: 0.0
                                    )
                                if (editingProductId == null) ApiClient.api.createMedicationProduct(payload)
                                else ApiClient.api.updateMedicationProduct(editingProductId!!, payload)
                                editingProductId = null
                                productName = ""; batch = ""; quantity = ""; expiry = ""; supplier = ""; threshold = "0"
                                refresh()
                            }.onFailure { onError(it.message ?: "Could not save product") }
                        }
                    }
                ) { Text(if (editingProductId == null) "Save product" else "Update product") }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Record treatment", style = MaterialTheme.typography.titleMedium)
                Box {
                    Button(onClick = { productMenuExpanded = true }, enabled = products.isNotEmpty()) {
                        Text(products.firstOrNull { it.id == productId }?.let { "${it.product_name} · ${it.quantity} ${it.unit}" } ?: "Select medication *")
                    }
                    DropdownMenu(expanded = productMenuExpanded, onDismissRequest = { productMenuExpanded = false }) {
                        products.filterNot { it.expired }.forEach { product ->
                            DropdownMenuItem(
                                text = { Text("${product.product_name} · ${product.quantity} ${product.unit}") },
                                onClick = { productId = product.id; productMenuExpanded = false }
                            )
                        }
                    }
                }
                Box {
                    Button(onClick = { animalMenuExpanded = true }, enabled = animals.isNotEmpty()) {
                        Text(animals.firstOrNull { it.id == animalId }?.let { "${it.id_tag ?: it.id} · ${it.species ?: "Animal"}" } ?: "Select animal *")
                    }
                    DropdownMenu(expanded = animalMenuExpanded, onDismissRequest = { animalMenuExpanded = false }) {
                        animals.forEach { animal ->
                            DropdownMenuItem(
                                text = { Text("${animal.id_tag ?: animal.id} · ${animal.species ?: "Animal"} ${animal.breed.orEmpty()}") },
                                onClick = { animalId = animal.id; animalMenuExpanded = false }
                            )
                        }
                    }
                }
                OutlinedTextField(treatmentDate, { treatmentDate = it }, label = { Text("Treatment date (YYYY-MM-DD) *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(quantityUsed, { quantityUsed = it }, label = { Text("Quantity used *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(meatDays, { meatDays = it }, label = { Text("Meat withdrawal days *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(milkDays, { milkDays = it }, label = { Text("Milk withdrawal days *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(vet, { vet = it }, label = { Text("Veterinarian") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Button(
                    enabled = productId.isNotBlank() && animalId.isNotBlank() &&
                        treatmentDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
                        (quantityUsed.toDoubleOrNull() ?: 0.0) > 0 &&
                        (meatDays.toIntOrNull() ?: -1) >= 0 && (milkDays.toIntOrNull() ?: -1) >= 0,
                    onClick = {
                        scope.launch {
                            runCatching {
                                ApiClient.api.recordMedicationTreatment(
                                    productId.trim(),
                                    MedicationTreatmentRequest(
                                        livestock_id = animalId.trim(),
                                        record_date = treatmentDate.trim(),
                                        quantity_used = quantityUsed.toDouble(),
                                        vet = vet.trim().ifBlank { null },
                                        notes = notes.trim().ifBlank { null },
                                        meat_withdrawal_days = meatDays.toInt(),
                                        milk_withdrawal_days = milkDays.toInt()
                                    )
                                )
                            }.onSuccess { response ->
                                result = "Treatment recorded. Meat release: ${response["meat_release_date"]}; milk release: ${response["milk_release_date"]}. Remaining stock: ${response["remaining_quantity"]} ${response["unit"]}."
                                productId = ""; animalId = ""; quantityUsed = ""; notes = ""; vet = ""
                                refresh()
                            }.onFailure { onError(it.message ?: "Could not record treatment") }
                        }
                    }
                ) { Text("Record treatment and deduct stock") }
                if (result.isNotBlank()) Text(result, color = MaterialTheme.colorScheme.primary)
                Text(
                    "Withdrawal periods must be entered from veterinary instructions and the product label. The app calculates release dates but does not replace veterinary advice.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Active withdrawal warnings", style = MaterialTheme.typography.titleMedium)
                if (warnings.isEmpty()) Text("No animals currently have active meat or milk withdrawal periods.")
                warnings.forEach { warning ->
                    Text("Animal ${warning["livestock_id"] ?: "—"} · meat release ${warning["meat_release_date"] ?: "—"} · milk release ${warning["milk_release_date"] ?: "—"}")
                }
                Text("Animals under withdrawal cannot be submitted for sale or marked as sold.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

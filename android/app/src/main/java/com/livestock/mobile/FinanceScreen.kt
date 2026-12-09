package com.livestock.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

@Composable
fun FinanceScreen(isAdmin: Boolean, useFirebase: Boolean = false) {
    val scope = rememberCoroutineScope()
    val firebaseRepository = remember { com.livestock.mobile.data.FirebaseLivestockRepository() }
    var from by remember { mutableStateOf(LocalDate.now().minusMonths(6).toString()) }
    var to by remember { mutableStateOf(LocalDate.now().toString()) }
    var typeFilter by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("") }
    var farmFilter by remember { mutableStateOf("ALL") }
    var farmOwner by remember { mutableStateOf("") }
    var farmOptions by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var farmMenu by remember { mutableStateOf(false) }
    var formFarmMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }
    var transactions by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var totals by remember { mutableStateOf<Map<String, Any?>>(emptyMap()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    var allocationTransaction by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var allocationRows by remember { mutableStateOf(listOf(AllocationDraft())) }
    var allocationError by remember { mutableStateOf<String?>(null) }

    var formType by remember { mutableStateOf("EXPENSE") }
    var transactionDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var amount by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("ZAR") }
    var category by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var animalId by remember { mutableStateOf("") }

    suspend fun load() {
        loading = true
        error = null
        try {
            val response = if (useFirebase) {
                firebaseRepository.listMyFinanceTransactions(
                    from.ifBlank { null }, to.ifBlank { null },
                    categoryFilter.trim().ifBlank { null }, typeFilter.trim().ifBlank { null }
                )
            } else ApiClient.api.financeTransactions(
                from.ifBlank { null }, to.ifBlank { null },
                categoryFilter.trim().ifBlank { null }, typeFilter.trim().ifBlank { null },
                if (isAdmin) farmFilter else null
            )
            transactions = asFinanceList(response["transactions"])
            totals = asFinanceMap(response["totals_by_currency"])
            farmOptions = asFinanceList(response["farm_options"])
            if (isAdmin && farmOwner.isBlank() && farmOptions.isNotEmpty()) {
                farmOwner = farmOptions.first()["email"]?.toString().orEmpty()
            }
        } catch (e: Exception) {
            transactions = emptyList()
            totals = emptyMap()
            error = e.message ?: "Could not load farm finances"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    fun resetForm() {
        editingId = null
        formType = "EXPENSE"
        transactionDate = LocalDate.now().toString()
        amount = ""
        currency = "ZAR"
        category = ""
        description = ""
        paymentMethod = ""
        supplier = ""
        animalId = ""
        error = null
    }

    suspend fun save() {
        val decimal = amount.toBigDecimalOrNull()
        if (decimal == null || decimal.signum() <= 0) {
            error = "Enter an amount greater than zero"
            return
        }
        val safeAmount = try { decimal.setScale(2, RoundingMode.UNNECESSARY) }
        catch (_: ArithmeticException) {
            error = "Amounts support at most two decimal places"
            return
        }
        if (category.isBlank()) {
            error = "Category is required"
            return
        }
        val payload = mutableMapOf<String, Any?>(
            "type" to formType,
            "transaction_date" to transactionDate,
            "amount" to safeAmount,
            "currency" to currency.trim().uppercase().ifBlank { "ZAR" },
            "category" to category.trim(),
            "description" to description.trim().ifBlank { null },
            "payment_method" to paymentMethod.trim().ifBlank { null },
            "supplier" to supplier.trim().ifBlank { null },
            "livestock_id" to animalId.trim().ifBlank { null }
        )
        if (isAdmin && farmOwner.isNotBlank()) payload["farm_owner"] = farmOwner
        try {
            if (useFirebase) {
                if (editingId == null) firebaseRepository.createMyFinanceTransaction(payload)
                else firebaseRepository.updateMyFinanceTransaction(editingId!!, payload)
            } else if (editingId == null) ApiClient.api.createFinanceTransaction(payload)
            else ApiClient.api.updateFinanceTransaction(editingId!!, payload)
            resetForm()
            load()
        } catch (e: Exception) {
            error = e.message ?: "Could not save transaction"
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Farm finances", style = MaterialTheme.typography.headlineSmall)
        Text("Record income and expenses. Totals are grouped by currency; currencies are never added together.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Filters", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(from, { from = it }, label = { Text("From (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(to, { to = it }, label = { Text("To (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(typeFilter, { typeFilter = it.uppercase() }, label = { Text("Type filter (INCOME / EXPENSE)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(categoryFilter, { categoryFilter = it }, label = { Text("Category filter") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (isAdmin) {
                    Box {
                        OutlinedButton(onClick = { farmMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (farmFilter == "ALL") "All farms" else farmOptions.firstOrNull { it["email"] == farmFilter }?.get("name")?.toString() ?: farmFilter)
                        }
                        DropdownMenu(expanded = farmMenu, onDismissRequest = { farmMenu = false }) {
                            DropdownMenuItem(text = { Text("All farms") }, onClick = { farmFilter = "ALL"; farmMenu = false })
                            farmOptions.forEach { farm ->
                                val email = farm["email"]?.toString().orEmpty()
                                DropdownMenuItem(text = { Text(farm["name"]?.toString() ?: email) }, onClick = { farmFilter = email; farmMenu = false })
                            }
                        }
                    }
                }
                Button(onClick = { scope.launch { load() } }, enabled = !loading) { Text("Apply filters") }
            }
        }

        if (loading) Text("Loading transactions…")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Totals by currency", style = MaterialTheme.typography.titleMedium)
                if (totals.isEmpty()) Text("No transactions in the selected filters.")
                totals.toSortedMap().forEach { (currencyCode, value) ->
                    val values = asFinanceMap(value)
                    Text(currencyCode, style = MaterialTheme.typography.titleSmall)
                    Text("Income: ${currencyCode} ${financeMoney(values["income"])}")
                    Text("Expenses: ${currencyCode} ${financeMoney(values["expenses"])}")
                    Text("Net: ${currencyCode} ${financeMoney(values["net"])}", style = MaterialTheme.typography.titleSmall)
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (editingId == null) "Add transaction" else "Edit transaction", style = MaterialTheme.typography.titleMedium)
                Box {
                    OutlinedButton(onClick = { typeMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(formType) }
                    DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                        DropdownMenuItem(text = { Text("Expense") }, onClick = { formType = "EXPENSE"; typeMenu = false })
                        DropdownMenuItem(text = { Text("Income") }, onClick = { formType = "INCOME"; typeMenu = false })
                    }
                }
                OutlinedTextField(transactionDate, { transactionDate = it }, label = { Text("Transaction date (YYYY-MM-DD) *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(amount, { amount = it }, label = { Text("Amount *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(currency, { currency = it.uppercase() }, label = { Text("Currency (default ZAR)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(category, { category = it }, label = { Text("Category *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(description, { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                OutlinedTextField(paymentMethod, { paymentMethod = it }, label = { Text("Payment method") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(supplier, { supplier = it }, label = { Text("Supplier / customer") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(animalId, { animalId = it }, label = { Text("Related animal ID (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (isAdmin) {
                    Box {
                        OutlinedButton(onClick = { formFarmMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(farmOptions.firstOrNull { it["email"] == farmOwner }?.get("name")?.toString() ?: farmOwner.ifBlank { "Select farm" })
                        }
                        DropdownMenu(expanded = formFarmMenu, onDismissRequest = { formFarmMenu = false }) {
                            farmOptions.forEach { farm ->
                                val email = farm["email"]?.toString().orEmpty()
                                DropdownMenuItem(text = { Text(farm["name"]?.toString() ?: email) }, onClick = { farmOwner = email; formFarmMenu = false })
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { scope.launch { save() } }, enabled = !loading) { Text(if (editingId == null) "Save transaction" else "Update transaction") }
                    if (editingId != null) TextButton(onClick = { resetForm() }) { Text("Cancel") }
                }
            }
        }

        Text("Transactions (${transactions.size})", style = MaterialTheme.typography.titleMedium)
        if (transactions.isEmpty() && !loading) Text("No transactions found. Add an income or expense record above.")
        transactions.forEach { transaction ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${transaction["type"]} · ${transaction["category"]}", style = MaterialTheme.typography.titleMedium)
                    Text("${transaction["transaction_date"]} · ${transaction["currency"]} ${financeMoney(transaction["amount"])}")
                    Text(transaction["description"]?.toString().orEmpty())
                    Text("Supplier/customer: ${transaction["supplier"] ?: "—"} · Animal: ${transaction["livestock_id"] ?: "—"}", style = MaterialTheme.typography.bodySmall)
                    if (isAdmin) Text("Farm: ${transaction["owner_email"] ?: "—"}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (transaction["livestock_id"] == null) {
                            TextButton(onClick = {
                                scope.launch {
                                    val id = transaction["id"]?.toString() ?: return@launch
                                    runCatching {
                                        if (useFirebase) mapOf("allocations" to firebaseRepository.listMyFinanceAllocations(id))
                                        else ApiClient.api.getTransactionAllocations(id)
                                    }.onSuccess { response ->
                                            val existing = asFinanceList(response["allocations"])
                                            allocationRows = existing.map { row ->
                                                AllocationDraft(row["livestock_id"]?.toString().orEmpty(), row["amount"]?.toString().orEmpty())
                                            }.ifEmpty { listOf(AllocationDraft()) }
                                            allocationError = null
                                            allocationTransaction = transaction
                                        }
                                        .onFailure { error = it.message ?: "Could not load allocations" }
                                }
                            }) { Text("Allocate") }
                        }
                        TextButton(onClick = {
                            editingId = transaction["id"]?.toString()
                            formType = transaction["type"]?.toString() ?: "EXPENSE"
                            transactionDate = transaction["transaction_date"]?.toString() ?: LocalDate.now().toString()
                            amount = transaction["amount"]?.toString() ?: ""
                            currency = transaction["currency"]?.toString() ?: "ZAR"
                            category = transaction["category"]?.toString() ?: ""
                            description = transaction["description"]?.toString() ?: ""
                            paymentMethod = transaction["payment_method"]?.toString() ?: ""
                            supplier = transaction["supplier"]?.toString() ?: ""
                            animalId = transaction["livestock_id"]?.toString() ?: ""
                            if (isAdmin) farmOwner = transaction["owner_email"]?.toString() ?: ""
                        }) { Text("Edit") }
                        TextButton(onClick = { deleteId = transaction["id"]?.toString() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (allocationTransaction != null) {
        val tx = allocationTransaction!!
        val txAmount = tx["amount"]?.toString()?.toBigDecimalOrNull() ?: BigDecimal.ZERO
        val allocatedTotal = allocationRows.mapNotNull { it.amount.toBigDecimalOrNull() }
            .fold(BigDecimal.ZERO) { total, value -> total.add(value) }
        AlertDialog(
            onDismissRequest = { allocationTransaction = null },
            title = { Text("Allocate transaction to animals") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Transaction: ${tx["currency"]} ${financeMoney(tx["amount"])}")
                    allocationRows.forEachIndexed { index, row ->
                        Text("Animal allocation ${index + 1}", style = MaterialTheme.typography.labelLarge)
                        OutlinedTextField(
                            row.animalId,
                            { value -> allocationRows = allocationRows.toMutableList().also { it[index] = row.copy(animalId = value) } },
                            label = { Text("Animal ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                        )
                        OutlinedTextField(
                            row.amount,
                            { value -> allocationRows = allocationRows.toMutableList().also { it[index] = row.copy(amount = value) } },
                            label = { Text("Allocated amount") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                        )
                        TextButton(onClick = { allocationRows = allocationRows.filterIndexed { rowIndex, _ -> rowIndex != index } }) {
                            Text("Remove allocation")
                        }
                    }
                    TextButton(onClick = { allocationRows = allocationRows + AllocationDraft() }) { Text("Add another animal") }
                    Text("Allocated: ${tx["currency"]} ${financeMoney(allocatedTotal)}")
                    Text("Unallocated: ${tx["currency"]} ${financeMoney(txAmount.subtract(allocatedTotal))}")
                    allocationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = tx["id"]?.toString()
                    val entries = allocationRows.filter { it.animalId.isNotBlank() && it.amount.isNotBlank() }
                    val values = entries.mapNotNull { it.amount.toBigDecimalOrNull() }
                    val duplicate = entries.map { it.animalId.trim() }.distinct().size != entries.size
                    when {
                        id == null -> allocationError = "Transaction ID is missing"
                        entries.size != values.size -> allocationError = "Enter a valid amount for each animal"
                        entries.any { it.animalId.isBlank() } -> allocationError = "Each allocation needs an animal ID"
                        duplicate -> allocationError = "An animal can only be allocated once"
                        values.any { it.signum() <= 0 } -> allocationError = "Allocations must be greater than zero"
                        values.any { runCatching { it.setScale(2, RoundingMode.UNNECESSARY) }.isFailure } ->
                            allocationError = "Allocations support at most two decimal places"
                        values.fold(BigDecimal.ZERO) { total, value -> total.add(value) } > txAmount ->
                            allocationError = "Allocated total cannot exceed the transaction amount"
                        else -> scope.launch {
                            val payload = mapOf("allocations" to entries.map { row ->
                                mapOf("livestock_id" to row.animalId.trim(), "amount" to row.amount.toBigDecimal())
                            })
                            runCatching {
                                if (useFirebase) firebaseRepository.replaceMyFinanceAllocations(id, entries.map {
                                    mapOf("livestock_id" to it.animalId.trim(), "amount" to it.amount)
                                }) else ApiClient.api.replaceTransactionAllocations(id, payload)
                            }.onSuccess { allocationTransaction = null; load() }
                                .onFailure { allocationError = it.message ?: "Could not save allocations" }
                        }
                    }
                }) { Text("Save allocations") }
            },
            dismissButton = { TextButton(onClick = { allocationTransaction = null }) { Text("Cancel") } }
        )
    }

    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("Delete transaction?") },
            text = { Text("This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = deleteId
                    deleteId = null
                    if (id != null) scope.launch {
                        runCatching {
                            if (useFirebase) firebaseRepository.deleteMyFinanceTransaction(id)
                            else ApiClient.api.deleteFinanceTransaction(id)
                            load()
                        }
                            .onFailure { error = it.message ?: "Could not delete transaction" }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Cancel") } }
        )
    }
}

@Suppress("UNCHECKED_CAST")
private fun asFinanceMap(value: Any?): Map<String, Any?> = value as? Map<String, Any?> ?: emptyMap()

@Suppress("UNCHECKED_CAST")
private fun asFinanceList(value: Any?): List<Map<String, Any?>> =
    (value as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

private fun financeMoney(value: Any?): String =
    runCatching { java.math.BigDecimal(value?.toString() ?: "0").setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() }
        .getOrDefault("0.00")

private data class AllocationDraft(val animalId: String = "", val amount: String = "")

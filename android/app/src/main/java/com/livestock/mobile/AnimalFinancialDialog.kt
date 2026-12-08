package com.livestock.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.dp
import com.livestock.mobile.data.ApiClient
import com.livestock.mobile.data.LivestockItem
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

@Composable
fun AnimalFinancialDialog(animal: LivestockItem, onDismiss: () -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<Map<String, Any?>>(emptyMap()) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var estimatedValue by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("ZAR") }
    var valuationDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var source by remember { mutableStateOf("") }

    suspend fun load() {
        loading = true
        error = null
        try {
            summary = ApiClient.api.animalFinancialSummary(animal.id)
        } catch (e: Exception) {
            error = e.message ?: "Could not load animal financials"
        } finally {
            loading = false
        }
    }

    fun editValuation(item: Map<String, Any?>? = null) {
        editingId = item?.get("id")?.toString()
        estimatedValue = item?.get("estimated_value")?.toString().orEmpty()
        currency = item?.get("currency")?.toString() ?: "ZAR"
        valuationDate = item?.get("valuation_date")?.toString() ?: LocalDate.now().toString()
        source = item?.get("source")?.toString().orEmpty()
        showForm = true
    }

    suspend fun saveValuation() {
        val amount = estimatedValue.toBigDecimalOrNull()
        if (amount == null || amount.signum() <= 0) {
            error = "Estimated value must be greater than zero"
            return
        }
        val safeAmount = try { amount.setScale(2, RoundingMode.UNNECESSARY) }
        catch (_: ArithmeticException) {
            error = "Valuations support at most two decimal places"
            return
        }
        if (source.isBlank()) {
            error = "Valuation source is required"
            return
        }
        val payload = mapOf(
            "estimated_value" to safeAmount,
            "currency" to currency.trim().uppercase().ifBlank { "ZAR" },
            "valuation_date" to valuationDate,
            "source" to source.trim()
        )
        saving = true
        try {
            if (editingId == null) ApiClient.api.createAnimalValuation(animal.id, payload)
            else ApiClient.api.updateAnimalValuation(animal.id, editingId!!, payload)
            showForm = false
            editingId = null
            load()
        } catch (e: Exception) {
            error = e.message ?: "Could not save valuation"
        } finally {
            saving = false
        }
    }

    LaunchedEffect(animal.id) { load() }

    val actualTotals = financeDialogMap(summary["actual_totals_by_currency"])
    val actualTransactions = financeDialogList(summary["actual_transactions"])
    val estimates = financeDialogList(summary["estimated_valuations"])
    val profitability = financeDialogMap(summary["profitability_by_currency"])

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Animal financials · ${(animal.id_tag ?: animal.id)}") },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (loading) Text("Loading financial summary…")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("Actual transactions", style = MaterialTheme.typography.titleMedium)
                Text("Cash income and costs recorded against this animal or allocated from a shared farm transaction.")
                if (actualTotals.isEmpty()) Text("No actual transactions recorded.")
                actualTotals.toSortedMap().forEach { (code, value) ->
                    val totals = financeDialogMap(value)
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(code, style = MaterialTheme.typography.titleSmall)
                            Text("Income: $code ${financeDialogMoney(totals["income"])}")
                            Text("Costs: $code ${financeDialogMoney(totals["expenses"])}")
                            Text("Realized net: $code ${financeDialogMoney(totals["realized_net"])}",
                                style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                actualTransactions.forEach { item ->
                    Text("${item["transaction_date"]} · ${item["type"]} · ${item["category"]} · ${item["source"]} · ${item["currency"]} ${financeDialogMoney(item["amount"])}",
                        style = MaterialTheme.typography.bodySmall)
                }
                Text("Estimated valuations (not actual income)", style = MaterialTheme.typography.titleMedium)
                if (estimates.isEmpty()) Text("No valuation recorded yet.")
                estimates.forEach { item ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${item["currency"]} ${financeDialogMoney(item["estimated_value"])}",
                                    style = MaterialTheme.typography.titleSmall)
                                Text("${item["valuation_date"]} · ${item["source"]}", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { editValuation(item) }) { Text("Edit") }
                        }
                    }
                }
                profitability.toSortedMap().forEach { (code, value) ->
                    val result = financeDialogMap(value)
                    if (result["estimated_value"] != null) {
                        Text("Estimated value less actual costs ($code): ${financeDialogMoney(result["estimated_value_less_costs"])}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Estimated market values are kept separate from actual income and realized net profit.", style = MaterialTheme.typography.bodySmall)
                if (showForm) {
                    Text(if (editingId == null) "Record valuation" else "Update valuation", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(estimatedValue, { estimatedValue = it }, label = { Text("Estimated value *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(currency, { currency = it.uppercase() }, label = { Text("Currency") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(valuationDate, { valuationDate = it }, label = { Text("Valuation date (YYYY-MM-DD) *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(source, { source = it }, label = { Text("Source / basis *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(onClick = { scope.launch { saveValuation() } }, enabled = !saving) {
                        Text(if (saving) "Saving…" else "Save valuation")
                    }
                    TextButton(onClick = { showForm = false; editingId = null }) { Text("Cancel") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = { editValuation() }) { Text("Record valuation") }
        }
    )
}

@Suppress("UNCHECKED_CAST")
private fun financeDialogMap(value: Any?): Map<String, Any?> = value as? Map<String, Any?> ?: emptyMap()

@Suppress("UNCHECKED_CAST")
private fun financeDialogList(value: Any?): List<Map<String, Any?>> =
    (value as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

private fun financeDialogMoney(value: Any?): String =
    runCatching { BigDecimal(value?.toString() ?: "0").setScale(2, RoundingMode.HALF_UP).toPlainString() }
        .getOrDefault("0.00")

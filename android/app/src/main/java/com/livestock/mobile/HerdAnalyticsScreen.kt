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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import java.time.LocalDate

@Composable
fun HerdAnalyticsScreen(isAdmin: Boolean) {
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf(LocalDate.now().minusMonths(6).toString()) }
    var to by remember { mutableStateOf(LocalDate.now().toString()) }
    var farmOwner by remember { mutableStateOf("ALL") }
    var farmOptions by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var farmMenu by remember { mutableStateOf(false) }
    var data by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        loading = true
        error = null
        data = null
        try {
            data = ApiClient.api.herdAnalytics(from.trim(), to.trim(), if (isAdmin) farmOwner else null)
            farmOptions = asMapList(data?.get("farm_options"))
        } catch (e: Exception) {
            error = e.message ?: "Could not load herd analytics"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Herd analytics", style = MaterialTheme.typography.titleLarge)
        Text("Filter the same health, breeding, growth and activity reporting period.")
        OutlinedTextField(from, { from = it }, label = { Text("From (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(to, { to = it }, label = { Text("To (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (isAdmin) {
            Box {
                OutlinedButton(onClick = { farmMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (farmOwner == "ALL") "All farms" else farmOptions.firstOrNull { it["email"] == farmOwner }?.get("name")?.toString() ?: farmOwner)
                }
                DropdownMenu(expanded = farmMenu, onDismissRequest = { farmMenu = false }) {
                    DropdownMenuItem(text = { Text("All farms") }, onClick = { farmOwner = "ALL"; farmMenu = false })
                    farmOptions.forEach { farm ->
                        val email = farm["email"]?.toString().orEmpty()
                        DropdownMenuItem(
                            text = { Text(farm["name"]?.toString() ?: email) },
                            onClick = { farmOwner = email; farmMenu = false }
                        )
                    }
                }
            }
        }
        Button(onClick = { scope.launch { load() } }, enabled = !loading) { Text("Apply filters") }
        if (loading) CircularProgressIndicator()
        error?.let {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Analytics unavailable", color = MaterialTheme.colorScheme.error)
                    Text(it)
                    OutlinedButton(onClick = { scope.launch { load() } }) { Text("Retry") }
                }
            }
        }
        data?.let { analytics ->
            val herd = asMap(analytics["herd"])
            val health = asMap(analytics["health"])
            val breeding = asMap(analytics["breeding"])
            val growth = asMap(analytics["growth"])
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Current herd", style = MaterialTheme.typography.titleMedium)
                    Text(herd["total"]?.toString() ?: "0", style = MaterialTheme.typography.headlineMedium)
                    Text("Animals in the selected farm scope. Current status snapshot; date range applies to activity and dated records.", style = MaterialTheme.typography.bodySmall)
                    AnalyticsCounts("By species", asCountMap(herd["by_species"]))
                    AnalyticsCounts("By status", asCountMap(herd["by_status"]))
                    AnalyticsCounts("By sex", asCountMap(herd["by_sex"]))
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recent herd changes", style = MaterialTheme.typography.titleMedium)
                    val changes = asMapList(herd["recent_changes"])
                    if (changes.isEmpty()) Text("No registrations or updates in this date range.")
                    changes.forEach { item ->
                        Text("${item["change_type"] ?: "UPDATED"} · ${item["species"] ?: "Animal"} · ${item["id_tag"] ?: item["livestock_id"]} · ${item["changed_at"] ?: ""}")
                    }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Health tasks", style = MaterialTheme.typography.titleMedium)
                    Text("Upcoming: ${health["upcoming_count"] ?: 0} · Overdue: ${health["overdue_count"] ?: 0}")
                    val tasks = asMapList(health["tasks"])
                    if (tasks.isEmpty()) Text("No vaccination or treatment tasks due in this date range.")
                    tasks.forEach { item ->
                        val status = if (item["overdue"] == true) "OVERDUE" else "UPCOMING"
                        Text("$status · ${item["record_type"] ?: "Health task"} · ${item["livestock_id"]} · due ${item["next_due_date"]}")
                    }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Breeding", style = MaterialTheme.typography.titleMedium)
                    Text("Confirmed pregnancies: ${breeding["confirmed_pregnancies"] ?: 0}")
                    val births = asMapList(breeding["expected_births"])
                    if (births.isEmpty()) Text("No expected births in this date range.")
                    births.forEach { item ->
                        Text("Animal ${item["livestock_id"]} · expected ${item["expected_birth_date"]} · ${item["days_until_due"]} day(s)")
                    }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recorded weight trends", style = MaterialTheme.typography.titleMedium)
                    Text("${growth["measurement_count"] ?: 0} recorded measurements")
                    val trend = asMapList(growth["trend"])
                    if (trend.isEmpty()) Text("No weight measurements in this date range. Current animal weight is not used as a substitute.")
                    trend.forEach { point ->
                        Text("${point["month"]}: avg ${point["average_weight_kg"]} kg · min ${point["min_weight_kg"]} kg · max ${point["max_weight_kg"]} kg · ${point["measurements"]} measurement(s)")
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AnalyticsCounts(title: String, values: Map<String, Int>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        if (values.isEmpty()) Text("No data", style = MaterialTheme.typography.bodySmall)
        values.toSortedMap().forEach { (label, count) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label)
                Text(count.toString())
            }
        }
    }
}

@Suppress("UNCHECKED_CAST")
private fun asMap(value: Any?): Map<String, Any?> = value as? Map<String, Any?> ?: emptyMap()

@Suppress("UNCHECKED_CAST")
private fun asMapList(value: Any?): List<Map<String, Any?>> =
    (value as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

private fun asCountMap(value: Any?): Map<String, Int> =
    asMap(value).mapValues { (_, count) -> (count as? Number)?.toInt() ?: 0 }

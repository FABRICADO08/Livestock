package com.livestock.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.livestock.mobile.data.ApiClient
import com.livestock.mobile.data.CreatePurchaseRequest
import com.livestock.mobile.data.GoogleSignInRequest
import com.livestock.mobile.data.LivestockItem
import com.livestock.mobile.data.UserSession
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ApiClient.initialize(applicationContext)
        setContent { LivestockApp() }
    }
}

@Composable
private fun LivestockApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf<UserSession?>(null) }
    var animals by remember { mutableStateOf<List<LivestockItem>>(emptyList()) }
    var stats by remember { mutableStateOf<Map<String, Any?>>(emptyMap()) }
    var purchases by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var notifications by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var vaccinationsDue by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var tab by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAnimalEditor by remember { mutableStateOf(false) }
    var editingAnimal by remember { mutableStateOf<LivestockItem?>(null) }
    var healthAnimal by remember { mutableStateOf<LivestockItem?>(null) }
    var photoAnimal by remember { mutableStateOf<LivestockItem?>(null) }
    var archivedMode by remember { mutableStateOf(false) }
    var herdQuery by remember { mutableStateOf("") }
    var herdGender by remember { mutableStateOf("All") }
    var herdSpecies by remember { mutableStateOf("All") }
    var marketplaceQuery by remember { mutableStateOf("") }
    var marketplaceGender by remember { mutableStateOf("All") }
    var marketplaceSort by remember { mutableStateOf("Newest") }

    suspend fun loadTab() {
        when (tab) {
            0 -> {
                stats = ApiClient.api.stats()
                vaccinationsDue = if (user?.role == "BUYER") emptyList() else ApiClient.api.vaccinationsDue()
            }
            2 -> animals = ApiClient.api.marketplace()
            4 -> purchases = if (user?.role == "BUYER") ApiClient.api.myPurchases() else ApiClient.api.pendingPurchases()
            5 -> notifications = ApiClient.api.notifications()
            else -> animals = ApiClient.api.livestock(if (archivedMode) "ARCHIVED" else null)
        }
    }

    LaunchedEffect(Unit) {
        // Restore the server session from the encrypted, device-local cookie store.
        runCatching { ApiClient.api.session() }
            .onSuccess { user = it }
            .onFailure { ApiClient.clearSession() }
        loading = false
    }

    LaunchedEffect(user, tab) {
        if (user != null) {
            loading = true
            runCatching { loadTab() }.onFailure { error = it.message ?: "Could not load data" }
            loading = false
        }
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            if (user == null) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Livestock", style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("Manage your herd and marketplace from anywhere.")
                    Spacer(Modifier.height(24.dp))
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(
                        enabled = !loading && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank(),
                        onClick = {
                            scope.launch {
                                loading = true
                                error = null
                                try {
                                    // Credential Manager sign-in is initiated by the host Activity.
                                    val manager = CredentialManager.create(context)
                                    val option = GetGoogleIdOption.Builder()
                                        .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                                        .setFilterByAuthorizedAccounts(false)
                                        .setAutoSelectEnabled(false)
                                        .build()
                                    val request = GetCredentialRequest.Builder()
                                        .addCredentialOption(option)
                                        .build()
                                    val result = manager.getCredential(context, request)
                                    val credential = GoogleIdTokenCredential.createFrom(result.credential.data)
                                    user = ApiClient.api.signIn(GoogleSignInRequest(credential.idToken))
                                } catch (e: Exception) {
                                    error = e.message ?: "Sign-in failed. Check your connection and Google configuration."
                                } finally {
                                    loading = false
                                }
                            }
                        }
                    ) {
                        if (loading) CircularProgressIndicator() else Text("Continue with Google")
                    }
                    if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
                        Text("Configure GOOGLE_WEB_CLIENT_ID in your local Gradle properties or CI secrets.")
                    }
                }
            } else {
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            listOf("Overview", "Livestock", "Marketplace", "Account").forEachIndexed { index, label ->
                                NavigationBarItem(
                                    selected = tab == index,
                                    onClick = {
                                        tab = index
                                    },
                                    icon = {},
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).padding(20.dp)) {
                        Text("Livestock", style = MaterialTheme.typography.headlineMedium)
                        Text(user?.name ?: user?.email.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(16.dp))
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        when (tab) {
                            0 -> {
                                Text("Herd overview", style = MaterialTheme.typography.titleLarge)
                                if (loading) CircularProgressIndicator()
                                listOf("total" to "Total animals", "healthy" to "Healthy", "sick" to "Needs attention", "species_count" to "Species").forEach { (key, label) ->
                                    Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                        Column(Modifier.padding(16.dp)) {
                                            Text(label, style = MaterialTheme.typography.labelLarge)
                                            Text(stats[key]?.toString() ?: "—", style = MaterialTheme.typography.headlineMedium)
                                        }
                                    }
                                }
                                if (user?.role != "BUYER") {
                                    Spacer(Modifier.height(12.dp))
                                    Text("Vaccinations due", style = MaterialTheme.typography.titleLarge)
                                    if (vaccinationsDue.isEmpty()) {
                                        Text("No vaccinations are due in the next 30 days.")
                                    } else {
                                        LazyColumn(Modifier.height(170.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(vaccinationsDue) { reminder ->
                                                Card(Modifier.fillMaxWidth()) {
                                                    Column(Modifier.padding(12.dp)) {
                                                        val animalName = listOfNotNull(reminder["species"]?.toString(), reminder["breed"]?.toString()).joinToString(" ")
                                                        Text(animalName.ifBlank { "Animal" }, style = MaterialTheme.typography.titleMedium)
                                                        Text("Tag: ${reminder["id_tag"]?.toString() ?: reminder["livestock_id"]?.toString().orEmpty()}")
                                                        Text("Due: ${reminder["next_due_date"]?.toString().orEmpty()}")
                                                        if (reminder["overdue"] == true) {
                                                            Text("Overdue", color = MaterialTheme.colorScheme.error)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { tab = 4 }) { Text("Purchases") }
                                    Button(onClick = { tab = 5 }) { Text("Notifications") }
                                }
                            }
                            1, 2 -> {
                                Text(if (tab == 1) "My livestock" else "Marketplace", style = MaterialTheme.typography.titleLarge)
                                if (loading) CircularProgressIndicator()
                                if (tab == 1 && user?.role != "BUYER") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { editingAnimal = null; showAnimalEditor = true }) { Text("Register animal") }
                                        OutlinedButton(onClick = {
                                            archivedMode = !archivedMode
                                            scope.launch { runCatching { animals = ApiClient.api.livestock(if (archivedMode) "ARCHIVED" else null) }.onFailure { error = it.message } }
                                        }) { Text(if (archivedMode) "Show active herd" else "Archived records") }
                                    }
                                }
                                val visibleAnimals = if (tab == 2) {
                                    animals.filter { animal ->
                                        val query = marketplaceQuery.trim()
                                        val matchesQuery = query.isBlank() || listOfNotNull(animal.species, animal.breed, animal.id_tag, animal.location)
                                            .any { it.contains(query, ignoreCase = true) }
                                        val matchesGender = marketplaceGender == "All" || animal.gender.equals(marketplaceGender, ignoreCase = true)
                                        matchesQuery && matchesGender
                                    }.let { filtered ->
                                        when (marketplaceSort) {
                                            "Price: low to high" -> filtered.sortedBy { it.price ?: Double.MAX_VALUE }
                                            "Price: high to low" -> filtered.sortedByDescending { it.price ?: 0.0 }
                                            "Oldest" -> filtered.sortedBy { it.date_of_birth.orEmpty() }
                                            else -> filtered
                                        }
                                    }
                                } else animals.filter { animal ->
                                    val query = herdQuery.trim()
                                    val matchesQuery = query.isBlank() || listOfNotNull(animal.species, animal.breed, animal.id_tag, animal.rfid_tag, animal.location, animal.color_markings)
                                        .any { it.contains(query, ignoreCase = true) }
                                    val matchesGender = herdGender == "All" || animal.gender.equals(herdGender, ignoreCase = true)
                                    val matchesSpecies = herdSpecies == "All" || animal.species.equals(herdSpecies, ignoreCase = true)
                                    matchesQuery && matchesGender && matchesSpecies
                                }
                                if (tab == 1 && user?.role != "BUYER") {
                                    TextField(value = herdQuery, onValueChange = { herdQuery = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Search species, breed, ear/RFID tag or markings") }, singleLine = true)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("All", "Cattle", "Sheep", "Goat", "Pig", "Poultry").forEach { species ->
                                            OutlinedButton(onClick = { herdSpecies = species }) { Text(if (herdSpecies == species) "✓ $species" else species) }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("All", "Male", "Female").forEach { gender ->
                                            OutlinedButton(onClick = { herdGender = gender }) { Text(if (herdGender == gender) "✓ $gender" else gender) }
                                        }
                                    }
                                    Text("${visibleAnimals.size} matching animals", style = MaterialTheme.typography.bodySmall)
                                }
                                if (tab == 2) {
                                    TextField(
                                        value = marketplaceQuery,
                                        onValueChange = { marketplaceQuery = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("Search species, breed, tag or location") },
                                        singleLine = true
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("All", "Male", "Female").forEach { gender ->
                                            OutlinedButton(onClick = { marketplaceGender = gender }) {
                                                Text(if (marketplaceGender == gender) "✓ $gender" else gender)
                                            }
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf(
                                            listOf("Newest", "Oldest"),
                                            listOf("Price: low to high", "Price: high to low")
                                        ).forEach { sortRow ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                sortRow.forEach { sort ->
                                                    OutlinedButton(onClick = { marketplaceSort = sort }) {
                                                        Text(if (marketplaceSort == sort) "• $sort" else sort)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Text("${visibleAnimals.size} matching animals", style = MaterialTheme.typography.bodySmall)
                                }
                                if (visibleAnimals.isEmpty()) {
                                    Text(if (tab == 2) "No animals match these filters." else "No livestock records yet.")
                                }
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(visibleAnimals) { animal ->
                                        Card(Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(16.dp)) {
                                                Text(listOfNotNull(animal.species, animal.breed).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
                                                Text("Tag: ${animal.id_tag ?: animal.id}")
                                                if (tab == 1) animal.rfid_tag?.takeIf { it.isNotBlank() }?.let { Text("RFID: $it") }
                                                Text("Status: ${animal.status ?: "ACTIVE"}")
                                                animal.price?.let { Text("R ${"%.2f".format(it)}") }
                                                animal.location?.let { Text("Location: $it") }
                                                animal.color_markings?.takeIf { it.isNotBlank() }?.let { Text("Colour / markings: $it") }
                                                animal.dam_id?.takeIf { it.isNotBlank() }?.let { Text("Dam ID: $it") }
                                                animal.sire_id?.takeIf { it.isNotBlank() }?.let { Text("Sire ID: $it") }
                                                if (animal.ownership_history.isNotEmpty()) Text("Ownership history: ${animal.ownership_history.joinToString(" → ")}")
                                                if (tab == 1 && user?.role != "BUYER") {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(onClick = { editingAnimal = animal; showAnimalEditor = true }) { Text("Edit") }
                                                        Button(onClick = { healthAnimal = animal }) { Text("Health records") }
                                                        Button(onClick = { photoAnimal = animal }) { Text("Photos") }
                                                        if ((animal.status ?: "ACTIVE").equals(if (archivedMode) "ARCHIVED" else "ACTIVE", ignoreCase = true)) {
                                                            Button(onClick = {
                                                                scope.launch {
                                                                    runCatching { ApiClient.api.updateLivestockStatus(animal.id, mapOf("status" to if (archivedMode) "ACTIVE" else "ARCHIVED")) }
                                                                        .onSuccess { animals = ApiClient.api.livestock(if (archivedMode) "ARCHIVED" else null); error = if (archivedMode) "Animal restored to the active herd." else "Animal archived. Its record has been retained." }
                                                                        .onFailure { error = it.message ?: "Could not archive animal." }
                                                                }
                                                            }) { Text(if (archivedMode) "Restore" else "Archive") }
                                                        }
                                                        Button(onClick = {
                                                            scope.launch {
                                                                runCatching { ApiClient.api.deleteLivestock(animal.id) }
                                                                    .onSuccess { animals = ApiClient.api.livestock(); error = "Animal deleted." }
                                                                    .onFailure { error = it.message ?: "Could not delete animal." }
                                                            }
                                                        }) { Text("Delete") }
                                                    }
                                                }
                                                if (tab == 2 && user?.role == "BUYER") {
                                                    Spacer(Modifier.height(8.dp))
                                                    Button(onClick = {
                                                        scope.launch {
                                                            runCatching { ApiClient.api.requestPurchase(CreatePurchaseRequest(animal.id, animal.price)) }
                                                                .onSuccess { error = "Purchase request submitted for approval." }
                                                                .onFailure { error = it.message ?: "Could not submit purchase request." }
                                                        }
                                                    }) { Text("Request to buy") }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            4 -> {
                                Text(if (user?.role == "BUYER") "My purchases" else "Purchase requests", style = MaterialTheme.typography.titleLarge)
                                if (loading) CircularProgressIndicator()
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(purchases) { item ->
                                        val purchaseId = item["id"]?.toString().orEmpty()
                                        val status = item["status"]?.toString().orEmpty()
                                        Card(Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(16.dp)) {
                                                Text(item["animal_summary"]?.toString() ?: "Animal purchase", style = MaterialTheme.typography.titleMedium)
                                                Text("Status: $status")
                                                item["price"]?.let { Text("Offer: R $it") }
                                                if (status.equals("PENDING", true)) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        if (user?.role == "BUYER") {
                                                            Button(onClick = {
                                                                scope.launch {
                                                                    runCatching { ApiClient.api.cancelPurchase(purchaseId) }
                                                                        .onSuccess { purchases = ApiClient.api.myPurchases() }
                                                                        .onFailure { error = it.message }
                                                                }
                                                            }) { Text("Cancel") }
                                                        } else {
                                                            Button(onClick = {
                                                                scope.launch {
                                                                    runCatching { ApiClient.api.approvePurchase(purchaseId) }
                                                                        .onSuccess { purchases = ApiClient.api.pendingPurchases(); error = "Purchase approved." }
                                                                        .onFailure { error = it.message }
                                                                }
                                                            }) { Text("Approve") }
                                                            Button(onClick = {
                                                                scope.launch {
                                                                    runCatching { ApiClient.api.declinePurchase(purchaseId) }
                                                                        .onSuccess { purchases = ApiClient.api.pendingPurchases() }
                                                                        .onFailure { error = it.message }
                                                                }
                                                            }) { Text("Decline") }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            5 -> {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Notifications", style = MaterialTheme.typography.titleLarge)
                                    Button(onClick = {
                                        scope.launch {
                                            runCatching { ApiClient.api.markAllNotificationsRead() }
                                                .onSuccess { notifications = ApiClient.api.notifications() }
                                                .onFailure { error = it.message }
                                        }
                                    }) { Text("Mark all read") }
                                }
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(notifications) { item ->
                                        val notificationId = item["id"]?.toString().orEmpty()
                                        Card(Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(16.dp)) {
                                                Text(item["title"]?.toString() ?: "Notification", style = MaterialTheme.typography.titleMedium)
                                                Text(item["message"]?.toString().orEmpty())
                                                Text(if (item["read"] == true) "Read" else "Unread")
                                                if (item["read"] != true) {
                                                    Button(onClick = {
                                                        scope.launch {
                                                            runCatching { ApiClient.api.markNotificationRead(notificationId) }
                                                                .onSuccess { notifications = ApiClient.api.notifications() }
                                                                .onFailure { error = it.message }
                                                        }
                                                    }) { Text("Mark read") }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {
                                Text("Account", style = MaterialTheme.typography.titleLarge)
                                Text(user?.email.orEmpty())
                                Text("Role: ${user?.role.orEmpty()}")
                                Spacer(Modifier.height(16.dp))
                                if (user?.role == "ADMIN") {
                                    AdminUsersPanel(onError = { error = it })
                                    Spacer(Modifier.height(12.dp))
                                }
                                Button(onClick = {
                                    scope.launch {
                                        runCatching { ApiClient.api.logout() }
                                        ApiClient.clearSession()
                                        user = null
                                        animals = emptyList()
                                        stats = emptyMap()
                                        purchases = emptyList()
                                        notifications = emptyList()
                                        tab = 0
                                    }
                                }) { Text("Sign out") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAnimalEditor) {
        AnimalEditorDialog(
            animal = editingAnimal,
            onDismiss = { showAnimalEditor = false; editingAnimal = null },
            onSaved = {
                showAnimalEditor = false
                editingAnimal = null
                scope.launch {
                    runCatching { animals = ApiClient.api.livestock(if (archivedMode) "ARCHIVED" else null); stats = ApiClient.api.stats() }
                        .onFailure { error = it.message ?: "Saved, but refresh failed." }
                }
                error = "Animal saved successfully."
            },
            onError = { error = it }
        )
    }
    healthAnimal?.let { selected ->
        HealthRecordsDialog(
            animal = selected,
            onDismiss = { healthAnimal = null },
            onError = { error = it }
        )
    }
    photoAnimal?.let { selected ->
        PhotoManagerDialog(
            animal = selected,
            onDismiss = { photoAnimal = null },
            onError = { error = it }
        )
    }
}

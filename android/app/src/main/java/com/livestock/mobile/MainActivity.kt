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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await
import com.livestock.mobile.data.ApiClient
import com.livestock.mobile.data.CreatePurchaseRequest
import com.livestock.mobile.data.GoogleSignInRequest
import com.livestock.mobile.data.LivestockItem
import com.livestock.mobile.data.MedicationStockItem
import com.livestock.mobile.data.FarmInventoryItem
import com.livestock.mobile.data.UserSession
import com.livestock.mobile.data.FirebaseLivestockRepository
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
    var allAnimals by remember { mutableStateOf<List<LivestockItem>>(emptyList()) }
    var livestockQuery by remember { mutableStateOf("") }
    var livestockGender by remember { mutableStateOf("All") }
    var livestockSpecies by remember { mutableStateOf("All") }
    var livestockStatus by remember { mutableStateOf("ACTIVE") }
    var archivedAnimals by remember { mutableStateOf<List<LivestockItem>>(emptyList()) }
    var purchases by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var notifications by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var medicationStocks by remember { mutableStateOf<List<MedicationStockItem>>(emptyList()) }
    var farmInventoryItems by remember { mutableStateOf<List<FarmInventoryItem>>(emptyList()) }
    var showMedicationEditor by remember { mutableStateOf(false) }
    var editingMedication by remember { mutableStateOf<MedicationStockItem?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAnimalEditor by remember { mutableStateOf(false) }
    var editingAnimal by remember { mutableStateOf<LivestockItem?>(null) }
    var healthAnimal by remember { mutableStateOf<LivestockItem?>(null) }
    var weightAnimal by remember { mutableStateOf<LivestockItem?>(null) }
    var breedingAnimal by remember { mutableStateOf<LivestockItem?>(null) }
    var financialAnimal by remember { mutableStateOf<LivestockItem?>(null) }
    var photoAnimal by remember { mutableStateOf<LivestockItem?>(null) }
    var marketplaceQuery by remember { mutableStateOf("") }
    var marketplaceGender by remember { mutableStateOf("All") }
    var marketplaceSort by remember { mutableStateOf("Newest") }
    val firebaseAnimalsEnabled = user?.role !in setOf("ADMIN", "BUYER")
        && FirebaseAuth.getInstance().currentUser?.email?.equals(user?.email, ignoreCase = true) == true
    val firebaseAnimalRepository = remember { FirebaseLivestockRepository() }

    suspend fun refreshOwnedAnimals() {
        if (firebaseAnimalsEnabled) {
            val owned = firebaseAnimalRepository.listMyAnimals()
            allAnimals = owned
            animals = owned.filterNot { it.status.equals("ARCHIVED", ignoreCase = true) }
            archivedAnimals = owned.filter { it.status.equals("ARCHIVED", ignoreCase = true) }
        } else {
            animals = ApiClient.api.livestock()
            allAnimals = ApiClient.api.livestockByStatus("ALL")
            archivedAnimals = ApiClient.api.livestockByStatus("ARCHIVED")
        }
    }

    suspend fun loadTab() {
        when (tab) {
            0 -> Unit
            2 -> animals = ApiClient.api.marketplace()
            4 -> purchases = if (user?.role == "BUYER") ApiClient.api.myPurchases() else ApiClient.api.pendingPurchases()
            5 -> notifications = if (firebaseAnimalsEnabled) firebaseAnimalRepository.listMyNotifications() else ApiClient.api.notifications()
            6 -> {
                if (firebaseAnimalsEnabled) refreshOwnedAnimals()
                else archivedAnimals = ApiClient.api.livestockByStatus("ARCHIVED")
            }
            7 -> medicationStocks = if (firebaseAnimalsEnabled) firebaseAnimalRepository.listMyMedicationStocks() else ApiClient.api.medications()
            9 -> farmInventoryItems = if (firebaseAnimalsEnabled) firebaseAnimalRepository.listMyFarmInventory() else emptyList()
            8 -> Unit
            else -> {
                if (tab == 1 && firebaseAnimalsEnabled) refreshOwnedAnimals()
                else animals = ApiClient.api.livestock()
            }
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

    LaunchedEffect(user?.email, firebaseAnimalsEnabled) {
        if (firebaseAnimalsEnabled) {
            runCatching {
                val token = FirebaseMessaging.getInstance().token.await()
                firebaseAnimalRepository.registerMyFcmToken(token, "android")
            }.onFailure { error = it.message ?: "Could not register push notifications" }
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
                                    val firebaseCredential = GoogleAuthProvider.getCredential(credential.idToken, null)
                                    // Firebase identity/profile provisioning is best-effort during
                                    // staged rollout; the legacy API session remains the fallback.
                                    runCatching {
                                        FirebaseAuth.getInstance().signInWithCredential(firebaseCredential).await()
                                        FirebaseFunctions.getInstance()
                                            .getHttpsCallable("provisionMyProfile")
                                            .call()
                                            .await()
                                    }.onFailure {
                                        android.util.Log.w("LivestockAuth", "Firebase identity bridge is not ready; using legacy session bridge.", it)
                                    }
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
                            val destinations = listOf(0 to "Overview", 1 to "Livestock", 2 to "Marketplace", 3 to "Account", 6 to "Archived") +
                                if (user?.role == "BUYER") emptyList() else listOf(7 to "Medication", 8 to "Finance", 9 to "Inventory")
                            destinations.forEach { (destination, label) ->
                                    NavigationBarItem(
                                        selected = tab == destination,
                                        onClick = {
                                            tab = destination
                                            if (destination == 1) {
                                                scope.launch {
                                                    runCatching {
                                                        if (firebaseAnimalsEnabled) refreshOwnedAnimals()
                                                        else allAnimals = ApiClient.api.livestockByStatus("ALL")
                                                    }
                                                        .onSuccess { }
                                                        .onFailure { error = it.message ?: "Could not load livestock." }
                                                }
                                            }
                                            if (destination == 6) {
                                                scope.launch {
                                                    runCatching {
                                                        if (firebaseAnimalsEnabled) refreshOwnedAnimals()
                                                        else archivedAnimals = ApiClient.api.livestockByStatus("ARCHIVED")
                                                    }
                                                        .onSuccess { }
                                                        .onFailure { error = it.message ?: "Could not load archived animals." }
                                                }
                                            }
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
                                if (user?.role == "BUYER") {
                                    Text("Marketplace overview", style = MaterialTheme.typography.titleLarge)
                                    Text("Browse available livestock and submit purchase requests.")
                                    Button(onClick = { tab = 2 }) { Text("Browse marketplace") }
                                } else {
                                    HerdAnalyticsScreen(isAdmin = user?.role == "ADMIN")
                                }
                            }
                            1, 2 -> {
                                Text(if (tab == 1) "My livestock" else "Marketplace", style = MaterialTheme.typography.titleLarge)
                                if (loading) CircularProgressIndicator()
                                if (tab == 1 && user?.role != "BUYER") {
                                    Button(onClick = { editingAnimal = null; showAnimalEditor = true }) { Text("Register animal") }
                                }
                                val visibleAnimals = if (tab == 1) {
                                    allAnimals.filter { animal ->
                                        val query = livestockQuery.trim()
                                        val matchesQuery = query.isBlank() || listOfNotNull(animal.species, animal.breed, animal.id_tag, animal.rfid_tag, animal.color_markings)
                                            .any { it.contains(query, ignoreCase = true) }
                                        val matchesGender = livestockGender == "All" || animal.gender.equals(livestockGender, ignoreCase = true)
                                        val matchesSpecies = livestockSpecies == "All" || animal.species.equals(livestockSpecies, ignoreCase = true)
                                        val matchesStatus = livestockStatus == "ALL" || (animal.status ?: "ACTIVE").equals(livestockStatus, ignoreCase = true)
                                        matchesQuery && matchesGender && matchesSpecies && matchesStatus
                                    }
                                } else if (tab == 2) {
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
                                } else animals
                                if (tab == 1) {
                                    TextField(
                                        value = livestockQuery,
                                        onValueChange = { livestockQuery = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("Search species, breed, ear/RFID tag or colour") },
                                        singleLine = true
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("All", "Cattle", "Sheep", "Goat", "Pig", "Poultry").forEach { species ->
                                            OutlinedButton(onClick = { livestockSpecies = species }) {
                                                Text(if (livestockSpecies == species) "✓ $species" else species)
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("All", "Male", "Female").forEach { gender ->
                                            OutlinedButton(onClick = { livestockGender = gender }) {
                                                Text(if (livestockGender == gender) "✓ $gender" else gender)
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf("ACTIVE", "SOLD", "DEAD", "ARCHIVED", "ALL").forEach { status ->
                                            OutlinedButton(onClick = { livestockStatus = status }) {
                                                Text(if (livestockStatus == status) "✓ $status" else status)
                                            }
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
                                                animal.rfid_tag?.takeIf { it.isNotBlank() }?.let { Text("RFID: $it") }
                                                Text("Status: ${animal.status ?: "ACTIVE"}")
                                                animal.color_markings?.takeIf { it.isNotBlank() }?.let { Text("Colour / markings: $it") }
                                                animal.dam_id?.let { Text("Dam: $it") }
                                                animal.sire_id?.let { Text("Sire: $it") }
                                                if (animal.offspring_ids.isNotEmpty()) Text("Offspring: ${animal.offspring_ids.joinToString()}")
                                                if (tab == 1) {
                                                    Text("Ownership history", style = MaterialTheme.typography.titleSmall)
                                                    if (animal.ownership_history.isEmpty()) {
                                                        Text("No ownership history available.", style = MaterialTheme.typography.bodySmall)
                                                    } else {
                                                        animal.ownership_history.forEach { event ->
                                                            val fromOwner = event["from_owner"]?.toString() ?: "Initial registration"
                                                            val toOwner = event["to_owner"]?.toString() ?: "Unknown owner"
                                                            val changedAt = event["changed_at"]?.toString() ?: "Date unavailable"
                                                            Text("$changedAt · $fromOwner → $toOwner", style = MaterialTheme.typography.bodySmall)
                                                        }
                                                    }
                                                }
                                                if (tab == 1) {
                                                    animal.created_by?.takeIf { it.isNotBlank() }?.let { Text("Created by: $it", style = MaterialTheme.typography.bodySmall) }
                                                    animal.created_at?.takeIf { it.isNotBlank() }?.let { Text("Created: $it", style = MaterialTheme.typography.bodySmall) }
                                                    animal.updated_by?.takeIf { it.isNotBlank() }?.let { Text("Updated by: $it", style = MaterialTheme.typography.bodySmall) }
                                                    animal.updated_at?.takeIf { it.isNotBlank() }?.let { Text("Updated: $it", style = MaterialTheme.typography.bodySmall) }
                                                }
                                                animal.price?.let { Text("R ${"%.2f".format(it)}") }
                                                animal.location?.let { Text(it) }
                                                if (tab == 1 && user?.role != "BUYER") {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(onClick = { editingAnimal = animal; showAnimalEditor = true }) { Text("Edit") }
                                                        Button(onClick = {
                                                            scope.launch {
                                                                runCatching {
                                                                    if (firebaseAnimalsEnabled) firebaseAnimalRepository.updateMyAnimalStatus(animal.id, "ARCHIVED")
                                                                    else ApiClient.api.updateLivestockStatus(animal.id, mapOf("status" to "ARCHIVED"))
                                                                    refreshOwnedAnimals()
                                                                }.onSuccess { error = "Animal archived." }
                                                                    .onFailure { error = it.message ?: "Could not archive animal." }
                                                            }
                                                        }) { Text("Archive") }
                                                        Button(onClick = { healthAnimal = animal }) { Text("Health records") }
                                                        Button(onClick = { weightAnimal = animal }) { Text("Weight history") }
                                                        if (animal.gender.equals("Female", ignoreCase = true)) {
                                                            Button(onClick = { breedingAnimal = animal }) { Text("Breeding history") }
                                                        }
                                                        Button(onClick = { photoAnimal = animal }) { Text("Photos") }
                                                        if (user?.role != "BUYER") {
                                                            Button(enabled = !firebaseAnimalsEnabled, onClick = { financialAnimal = animal }) { Text("Financials") }
                                                        }
                                                        if (firebaseAnimalsEnabled) Text("Health, weight, breeding and finance records are still on the legacy service and are disabled for Firebase-only animals.", style = MaterialTheme.typography.bodySmall)
                                                        Button(onClick = {
                                                            scope.launch {
                                                                runCatching {
                                                                    if (firebaseAnimalsEnabled) firebaseAnimalRepository.deleteMyAnimal(animal.id)
                                                                    else ApiClient.api.deleteLivestock(animal.id)
                                                                    refreshOwnedAnimals()
                                                                }
                                                                    .onSuccess { error = "Animal deleted." }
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
                                            runCatching {
                                                if (firebaseAnimalsEnabled) firebaseAnimalRepository.markAllMyNotificationsRead()
                                                else ApiClient.api.markAllNotificationsRead()
                                            }
                                                .onSuccess { notifications = if (firebaseAnimalsEnabled) firebaseAnimalRepository.listMyNotifications() else ApiClient.api.notifications() }
                                                .onFailure { error = it.message }
                                        }
                                    }) { Text("Mark all read") }
                                }
                                if (notifications.isEmpty()) Text("No notifications yet.", style = MaterialTheme.typography.bodySmall)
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
                                                            runCatching {
                                                                if (firebaseAnimalsEnabled) firebaseAnimalRepository.markMyNotificationRead(notificationId)
                                                                else ApiClient.api.markNotificationRead(notificationId)
                                                            }
                                                                .onSuccess { notifications = if (firebaseAnimalsEnabled) firebaseAnimalRepository.listMyNotifications() else ApiClient.api.notifications() }
                                                                .onFailure { error = it.message }
                                                        }
                                                    }) { Text("Mark read") }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            6 -> {
                                Text("Archived animals", style = MaterialTheme.typography.titleLarge)
                                Text("Records are retained for reference and can be restored by changing their status.")
                                if (archivedAnimals.isEmpty()) {
                                    Text("No archived animals.")
                                }
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(archivedAnimals) { animal ->
                                        Card(Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(16.dp)) {
                                                Text(listOfNotNull(animal.species, animal.breed).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
                                                Text("Tag: ${animal.id_tag ?: animal.id}")
                                                animal.rfid_tag?.let { Text("RFID: $it") }
                                                Text("Status: ${animal.status ?: "ARCHIVED"}")
                                                animal.color_markings?.let { Text("Colour / markings: $it") }
                                                Button(onClick = {
                                                    scope.launch {
                                                        runCatching {
                                                            if (firebaseAnimalsEnabled) firebaseAnimalRepository.updateMyAnimalStatus(animal.id, "ACTIVE")
                                                            else ApiClient.api.updateLivestockStatus(animal.id, mapOf("status" to "ACTIVE"))
                                                            refreshOwnedAnimals()
                                                        }.onSuccess { error = "Animal restored to the active herd." }
                                                            .onFailure { error = it.message ?: "Could not restore animal." }
                                                    }
                                                }) { Text("Restore") }
                                                Button(onClick = { editingAnimal = animal; showAnimalEditor = true }) { Text("Edit") }
                                            }
                                        }
                                    }
                                }
                            }
                            7 -> {
                                Text("Medication inventory", style = MaterialTheme.typography.titleLarge)
                                Text("Follow veterinary and product-label guidance for all treatment decisions and withdrawal periods.", style = MaterialTheme.typography.bodySmall)
                                Button(onClick = { editingMedication = null; showMedicationEditor = true }) { Text("Add medication") }
                                if (medicationStocks.isEmpty()) Text("No medication stock recorded.")
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(medicationStocks) { item ->
                                        Card(Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(14.dp)) {
                                                Text(item.product_name, style = MaterialTheme.typography.titleMedium)
                                                Text("Batch: ${item.batch_number}")
                                                Text("Available: ${item.quantity} ${item.unit}")
                                                Text("Expiry: ${item.expiry_date}")
                                                item.supplier?.let { Text("Supplier: $it") }
                                                Text("Status: ${item.status.replace('_', ' ')}")
                                                Row {
                                                    Button(onClick = { editingMedication = item; showMedicationEditor = true }) { Text("Edit / movements") }
                                                    if (!firebaseAnimalsEnabled) TextButton(onClick = {
                                                        scope.launch {
                                                            runCatching { ApiClient.api.deleteMedication(item.id) }
                                                                .onSuccess { medicationStocks = ApiClient.api.medications(); error = "Medication stock deleted." }
                                                                .onFailure { error = it.message ?: "Could not delete medication stock." }
                                                        }
                                                    }) { Text("Delete") }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            9 -> {
                                if (!firebaseAnimalsEnabled) {
                                    Text("Sign in with your Firebase-linked account to manage feed and farm inventory.")
                                } else {
                                    FarmInventoryScreen(
                                        items = farmInventoryItems,
                                        loading = loading,
                                        errorMessage = error,
                                        onCreate = { request ->
                                            scope.launch {
                                                runCatching {
                                                    firebaseAnimalRepository.createMyFarmInventoryItem(request)
                                                    farmInventoryItems = firebaseAnimalRepository.listMyFarmInventory()
                                                }.onSuccess { error = "Inventory item created." }
                                                    .onFailure { error = it.message ?: "Could not create inventory item." }
                                            }
                                        },
                                        onMovement = { item, type, delta, note, campId, groupId ->
                                            scope.launch {
                                                runCatching {
                                                    firebaseAnimalRepository.recordMyFarmInventoryMovement(item.id, type, delta, note, campId, groupId)
                                                    farmInventoryItems = firebaseAnimalRepository.listMyFarmInventory()
                                                }.onSuccess { error = "Inventory movement recorded." }
                                                    .onFailure { error = it.message ?: "Could not record inventory movement." }
                                            }
                                        }
                                    )
                                }
                            }
                            8 -> FinanceScreen(isAdmin = user?.role == "ADMIN", useFirebase = firebaseAnimalsEnabled)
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
                                        if (firebaseAnimalsEnabled) runCatching {
                                            val token = FirebaseMessaging.getInstance().token.await()
                                            firebaseAnimalRepository.unregisterMyFcmToken(token)
                                        }
                                        FirebaseAuth.getInstance().signOut()
                                        ApiClient.clearSession()
                                        user = null
                                        animals = emptyList()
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
            isAdmin = user?.role == "ADMIN",
            useFirebase = firebaseAnimalsEnabled,
            onDismiss = { showAnimalEditor = false; editingAnimal = null },
            onSaved = {
                showAnimalEditor = false
                editingAnimal = null
                scope.launch {
                    runCatching { refreshOwnedAnimals() }
                        .onFailure { error = it.message ?: "Saved, but refresh failed." }
                }
                error = "Animal saved successfully."
            },
            onError = { error = it }
        )
    }
    if (showMedicationEditor) {
        MedicationStockDialog(
            item = editingMedication,
            useFirebase = firebaseAnimalsEnabled,
            onDismiss = { showMedicationEditor = false; editingMedication = null },
            onSaved = {
                scope.launch {
                    runCatching {
                        medicationStocks = if (firebaseAnimalsEnabled) firebaseAnimalRepository.listMyMedicationStocks()
                        else ApiClient.api.medications()
                    }
                        .onFailure { error = it.message ?: "Saved, but medication stock refresh failed." }
                }
                error = "Medication stock saved."
            },
            onError = { error = it }
        )
    }
    healthAnimal?.let { selected ->
        HealthRecordsDialog(
            animal = selected,
            useFirebase = firebaseAnimalsEnabled,
            onDismiss = { healthAnimal = null },
            onError = { error = it }
        )
    }
    photoAnimal?.let { selected ->
        PhotoManagerDialog(
            animal = selected,
            useFirebase = firebaseAnimalsEnabled,
            onDismiss = { photoAnimal = null },
            onError = { error = it }
        )
    }
    weightAnimal?.let { selected ->
        WeightHistoryDialog(
            animal = selected,
            useFirebase = firebaseAnimalsEnabled,
            onDismiss = {
                weightAnimal = null
                scope.launch {
                    runCatching {
                        animals = ApiClient.api.livestock()
                        allAnimals = ApiClient.api.livestockByStatus("ALL")
                    }.onFailure { error = it.message ?: "Could not refresh livestock weights." }
                }
            },
            onError = { error = it }
        )
    }
    breedingAnimal?.let { selected ->
        BreedingRecordsDialog(
            animal = selected,
            useFirebase = firebaseAnimalsEnabled,
            onDismiss = {
                breedingAnimal = null
                scope.launch {
                    runCatching { refreshOwnedAnimals() }
                        .onFailure { error = it.message ?: "Could not refresh livestock after breeding update." }
                }
            },
            onError = { error = it }
        )
    }
    financialAnimal?.let { selected ->
        AnimalFinancialDialog(
            animal = selected,
            onDismiss = { financialAnimal = null },
            onError = { error = it }
        )
    }
}

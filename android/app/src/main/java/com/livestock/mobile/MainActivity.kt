package com.livestock.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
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
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.livestock.mobile.data.ApiClient
import com.livestock.mobile.data.GoogleSignInRequest
import com.livestock.mobile.data.LivestockItem
import com.livestock.mobile.data.UserSession
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LivestockApp() }
    }
}

@Composable
private fun LivestockApp() {
    val activity = LocalActivity.current ?: return
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf<UserSession?>(null) }
    var animals by remember { mutableStateOf<List<LivestockItem>>(emptyList()) }
    var tab by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun loadAnimals() {
        animals = if (tab == 1) ApiClient.api.marketplace() else ApiClient.api.livestock()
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
                                    val manager = CredentialManager.create(activity)
                                    val option = GetGoogleIdOption.Builder()
                                        .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                                        .setFilterByAuthorizedAccounts(false)
                                        .setAutoSelectEnabled(false)
                                        .build()
                                    val request = GetCredentialRequest.Builder()
                                        .addCredentialOption(option)
                                        .build()
                                    val result = manager.getCredential(activity, request)
                                    val credential = GoogleIdTokenCredential.createFrom(result.credential.data)
                                    user = ApiClient.api.signIn(GoogleSignInRequest(credential.idToken))
                                    animals = ApiClient.api.livestock()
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
                            listOf("Overview", "Marketplace", "Account").forEachIndexed { index, label ->
                                NavigationBarItem(
                                    selected = tab == index,
                                    onClick = {
                                        tab = index
                                        if (index < 2) scope.launch {
                                            loading = true
                                            runCatching { loadAnimals() }.onFailure { error = it.message }
                                            loading = false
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
                            0, 1 -> {
                                Text(if (tab == 0) "My livestock" else "Marketplace", style = MaterialTheme.typography.titleLarge)
                                if (loading) CircularProgressIndicator()
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(animals) { animal ->
                                        Card(Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(16.dp)) {
                                                Text(listOfNotNull(animal.species, animal.breed).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
                                                Text("Tag: ${animal.id_tag ?: animal.id}")
                                                Text("Status: ${animal.status ?: "ACTIVE"}")
                                                animal.price?.let { Text("R ${"%.2f".format(it)}") }
                                                animal.location?.let { Text(it) }
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {
                                Text("Account", style = MaterialTheme.typography.titleLarge)
                                Text(user?.email.orEmpty())
                                Text("Role: ${user?.role.orEmpty()}")
                            }
                        }
                    }
                }
            }
        }
    }
}

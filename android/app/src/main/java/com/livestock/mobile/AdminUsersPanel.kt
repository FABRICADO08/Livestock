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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

@Composable
fun AdminUsersPanel(onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var users by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var updatingEmail by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        loading = true
        try {
            users = ApiClient.api.users()
        } catch (e: Exception) {
            onError(e.message ?: "Unable to load user accounts.")
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("User management", style = MaterialTheme.typography.titleLarge)
                Text("Manage account access and marketplace roles.", style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(enabled = !loading, onClick = { scope.launch { refresh() } }) {
                Text("Refresh")
            }
        }
        if (loading) {
            CircularProgressIndicator()
        } else if (users.isEmpty()) {
            Text("No user accounts found.")
        } else {
            LazyColumn(Modifier.height(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(users, key = { it["email"]?.toString().orEmpty() }) { user ->
                    val email = user["email"]?.toString().orEmpty()
                    val name = user["name"]?.toString().takeUnless { it.isNullOrBlank() } ?: email
                    val role = user["role"]?.toString()?.uppercase() ?: "USER"
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            Text(email, style = MaterialTheme.typography.bodySmall)
                            Text("Current role: $role", style = MaterialTheme.typography.labelLarge)
                            Text("Change role", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("USER", "BUYER", "ADMIN").forEach { nextRole ->
                                    OutlinedButton(
                                        enabled = updatingEmail != email && role != nextRole,
                                        onClick = {
                                            scope.launch {
                                                updatingEmail = email
                                                try {
                                                    ApiClient.api.updateUserRole(email, mapOf("role" to nextRole))
                                                    users = ApiClient.api.users()
                                                } catch (e: Exception) {
                                                    onError(e.message ?: "Could not update $email.")
                                                } finally {
                                                    updatingEmail = null
                                                }
                                            }
                                        }
                                    ) { Text(nextRole) }
                                }
                            }
                            if (updatingEmail == email) {
                                Text("Saving role…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

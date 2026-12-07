package com.livestock.mobile.data

data class UserSession(
    val email: String,
    val name: String? = null,
    val role: String,
    val picture: String? = null
)

data class GoogleSignInRequest(val credential: String)
data class CreatePurchaseRequest(val livestockId: String, val price: Double? = null)

data class LivestockItem(
    val id: String,
    val species: String? = null,
    val breed: String? = null,
    val gender: String? = null,
    val status: String? = null,
    val price: Double? = null,
    val location: String? = null,
    val id_tag: String? = null
)

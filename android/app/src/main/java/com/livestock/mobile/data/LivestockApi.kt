package com.livestock.mobile.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

interface LivestockApi {
    @POST("api/auth/google")
    suspend fun signIn(@Body body: GoogleSignInRequest): UserSession

    @GET("api/auth/session")
    suspend fun session(): UserSession

    @POST("api/auth/logout")
    suspend fun logout(): Map<String, String>

    @GET("api/livestock/stats")
    suspend fun stats(): Map<String, Any?>

    @GET("api/livestock/")
    suspend fun livestock(): List<LivestockItem>

    @GET("api/livestock/marketplace")
    suspend fun marketplace(): List<LivestockItem>

    @POST("api/purchases")
    suspend fun requestPurchase(@Body body: CreatePurchaseRequest): Map<String, Any?>

    @GET("api/purchases/mine")
    suspend fun myPurchases(): List<Map<String, Any?>>

    @GET("api/purchases/pending")
    suspend fun pendingPurchases(): List<Map<String, Any?>>

    @PUT("api/purchases/{id}/approve")
    suspend fun approvePurchase(@retrofit2.http.Path("id") id: String): Map<String, Any?>

    @PUT("api/purchases/{id}/decline")
    suspend fun declinePurchase(@retrofit2.http.Path("id") id: String): Map<String, Any?>

    @PUT("api/purchases/{id}/cancel")
    suspend fun cancelPurchase(@retrofit2.http.Path("id") id: String): Map<String, Any?>

    @PUT("api/notifications/{id}/read")
    suspend fun markNotificationRead(@retrofit2.http.Path("id") id: String): Map<String, Any?>

    @PUT("api/notifications/read-all")
    suspend fun markAllNotificationsRead(): Map<String, Any?>

    @GET("api/notifications/")
    suspend fun notifications(): List<Map<String, Any?>>
}

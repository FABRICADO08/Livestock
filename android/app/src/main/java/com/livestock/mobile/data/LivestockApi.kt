package com.livestock.mobile.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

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

    @GET("api/notifications/")
    suspend fun notifications(): List<Map<String, Any?>>
}

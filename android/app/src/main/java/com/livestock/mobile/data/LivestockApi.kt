package com.livestock.mobile.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.DELETE
import retrofit2.http.PUT
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.Query

interface LivestockApi {
    @POST("api/auth/google")
    suspend fun signIn(@Body body: GoogleSignInRequest): UserSession

    @GET("api/auth/session")
    suspend fun session(): UserSession

    @GET("api/auth/users")
    suspend fun users(): List<Map<String, Any?>>

    @PUT("api/auth/users/{email}")
    suspend fun updateUserRole(@Path("email") email: String, @Body body: Map<String, String>): Map<String, String>

    @POST("api/auth/logout")
    suspend fun logout(): Map<String, String>

    @GET("api/livestock/stats")
    suspend fun stats(): Map<String, Any?>

    @GET("api/livestock/vaccinations-due")
    suspend fun vaccinationsDue(): List<Map<String, Any?>>

    @GET("api/livestock/")
    suspend fun livestock(): List<LivestockItem>

    @GET("api/livestock/")
    suspend fun livestockByStatus(@Query("status") status: String): List<LivestockItem>

    @GET("api/livestock/")
    suspend fun searchLivestock(
        @Query("q") query: String? = null,
        @Query("species") species: String? = null,
        @Query("gender") gender: String? = null,
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("limit") limit: Int = 1000
    ): List<LivestockItem>

    @GET("api/livestock/?status=ALL&include_archived=true&page=0&limit=1000")
    suspend fun allLivestockIncludingArchived(): List<LivestockItem>

    @PUT("api/livestock/{id}/archive")
    suspend fun archiveLivestock(@Path("id") id: String): Map<String, Any?>

    @PUT("api/livestock/{id}/restore")
    suspend fun restoreLivestock(@Path("id") id: String): Map<String, Any?>

    @GET("api/livestock/{id}")
    suspend fun getLivestock(@Path("id") id: String): LivestockItem

    @GET("api/livestock/marketplace")
    suspend fun marketplace(): List<LivestockItem>

    @POST("api/livestock/")
    suspend fun createLivestock(@Body body: SaveLivestockRequest): Map<String, Any?>

    @PUT("api/livestock/{id}")
    suspend fun updateLivestock(@Path("id") id: String, @Body body: SaveLivestockRequest): Map<String, Any?>

    @DELETE("api/livestock/{id}")
    suspend fun deleteLivestock(@Path("id") id: String): Map<String, Any?>

    @Multipart
    @POST("api/livestock/{id}/photos")
    suspend fun uploadPhoto(@Path("id") id: String, @Part file: okhttp3.MultipartBody.Part): Map<String, Any?>

    @retrofit2.http.DELETE("api/livestock/{id}/photos/{photoId}")
    suspend fun deletePhoto(@Path("id") id: String, @Path("photoId") photoId: String): Map<String, Any?>

    @GET("api/livestock/{id}/health-records/")
    suspend fun healthRecords(@Path("id") id: String): List<HealthRecordItem>

    @POST("api/livestock/{id}/health-records/")
    suspend fun createHealthRecord(@Path("id") id: String, @Body body: SaveHealthRecordRequest): Map<String, Any?>

    @DELETE("api/livestock/{id}/health-records/{recordId}")
    suspend fun deleteHealthRecord(@Path("id") id: String, @Path("recordId") recordId: String): Map<String, Any?>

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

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

    @GET("api/finance/transactions/{transactionId}/allocations")
    suspend fun getTransactionAllocations(@Path("transactionId") transactionId: String): Map<String, Any?>

    @PUT("api/finance/transactions/{transactionId}/allocations")
    suspend fun replaceTransactionAllocations(
        @Path("transactionId") transactionId: String,
        @Body body: Map<String, Any?>
    ): Map<String, Any?>

    @GET("api/livestock/{id}/financial-summary")
    suspend fun animalFinancialSummary(
        @Path("id") id: String,
        @Query("from") from: String? = null,
        @Query("to") to: String? = null
    ): Map<String, Any?>

    @GET("api/livestock/{id}/valuations")
    suspend fun animalValuations(@Path("id") id: String): Map<String, Any?>

    @POST("api/livestock/{id}/valuations")
    suspend fun createAnimalValuation(@Path("id") id: String, @Body body: Map<String, Any?>): Map<String, Any?>

    @PUT("api/livestock/{id}/valuations/{valuationId}")
    suspend fun updateAnimalValuation(
        @Path("id") id: String,
        @Path("valuationId") valuationId: String,
        @Body body: Map<String, Any?>
    ): Map<String, Any?>

    @GET("api/finance/transactions")
    suspend fun financeTransactions(
        @Query("from") from: String?,
        @Query("to") to: String?,
        @Query("category") category: String?,
        @Query("type") type: String?,
        @Query("farm_owner") farmOwner: String?
    ): Map<String, Any?>

    @POST("api/finance/transactions")
    suspend fun createFinanceTransaction(@Body body: Map<String, Any?>): Map<String, Any?>

    @PUT("api/finance/transactions/{id}")
    suspend fun updateFinanceTransaction(@Path("id") id: String, @Body body: Map<String, Any?>): Map<String, Any?>

    @DELETE("api/finance/transactions/{id}")
    suspend fun deleteFinanceTransaction(@Path("id") id: String): Map<String, Any?>

    @GET("api/livestock/analytics")
    suspend fun herdAnalytics(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("farm_owner") farmOwner: String? = null
    ): Map<String, Any?>

    @GET("api/livestock/vaccinations-due")
    suspend fun vaccinationsDue(): List<Map<String, Any?>>

    @GET("api/livestock/")
    suspend fun livestock(): List<LivestockItem>

    @GET("api/livestock/")
    suspend fun livestockByStatus(@Query("status") status: String): List<LivestockItem>

    @GET("api/livestock/marketplace")
    suspend fun marketplace(): List<LivestockItem>

    @POST("api/livestock/")
    suspend fun createLivestock(@Body body: SaveLivestockRequest): Map<String, Any?>

    @PUT("api/livestock/{id}")
    suspend fun updateLivestock(@Path("id") id: String, @Body body: SaveLivestockRequest): Map<String, Any?>

    @PUT("api/livestock/{id}/status")
    suspend fun updateLivestockStatus(
        @Path("id") id: String,
        @Body body: Map<String, String>
    ): Map<String, Any?>

    @DELETE("api/livestock/{id}")
    suspend fun deleteLivestock(@Path("id") id: String): Map<String, Any?>

    @Multipart
    @POST("api/livestock/{id}/photos")
    suspend fun uploadPhoto(@Path("id") id: String, @Part file: okhttp3.MultipartBody.Part): Map<String, Any?>

    @retrofit2.http.DELETE("api/livestock/{id}/photos/{photoId}")
    suspend fun deletePhoto(@Path("id") id: String, @Path("photoId") photoId: String): Map<String, Any?>

    @GET("api/medications")
    suspend fun medications(): List<MedicationStockItem>

    @POST("api/medications")
    suspend fun createMedication(@Body body: SaveMedicationStockRequest): Map<String, Any?>

    @PUT("api/medications/{id}")
    suspend fun updateMedication(@Path("id") id: String, @Body body: SaveMedicationStockRequest): Map<String, Any?>

    @DELETE("api/medications/{id}")
    suspend fun deleteMedication(@Path("id") id: String): Map<String, Any?>

    @GET("api/livestock/{id}/health-records/")
    suspend fun healthRecords(@Path("id") id: String): List<HealthRecordItem>

    @POST("api/livestock/{id}/health-records/")
    suspend fun createHealthRecord(@Path("id") id: String, @Body body: SaveHealthRecordRequest): Map<String, Any?>

    @PUT("api/livestock/{id}/health-records/{recordId}")
    suspend fun updateHealthRecord(@Path("id") id: String, @Path("recordId") recordId: String, @Body body: SaveHealthRecordRequest): Map<String, Any?>

    @GET("api/livestock/{id}/health-records/{recordId}/history")
    suspend fun healthRecordHistory(@Path("id") id: String, @Path("recordId") recordId: String): List<Map<String, Any?>>

    @DELETE("api/livestock/{id}/health-records/{recordId}")
    suspend fun deleteHealthRecord(@Path("id") id: String, @Path("recordId") recordId: String): Map<String, Any?>

    @GET("api/livestock/{id}/breeding-records")
    suspend fun breedingRecords(@Path("id") id: String): List<BreedingRecordItem>

    @POST("api/livestock/{id}/breeding-records")
    suspend fun createBreedingRecord(@Path("id") id: String, @Body body: SaveBreedingRecordRequest): Map<String, Any?>

    @DELETE("api/livestock/{id}/breeding-records/{recordId}")
    suspend fun deleteBreedingRecord(@Path("id") id: String, @Path("recordId") recordId: String): Map<String, Any?>

    @GET("api/livestock/breeding-due")
    suspend fun breedingDue(): List<Map<String, Any?>>
    @GET("api/livestock/{id}/weights")
    suspend fun weightHistory(@Path("id") id: String): List<WeightRecordItem>

    @POST("api/livestock/{id}/weights")
    suspend fun createWeightRecord(@Path("id") id: String, @Body body: SaveWeightRecordRequest): Map<String, Any?>

    @PUT("api/livestock/{id}/weights/{recordId}")
    suspend fun updateWeightRecord(
        @Path("id") id: String,
        @Path("recordId") recordId: String,
        @Body body: SaveWeightRecordRequest
    ): Map<String, Any?>

    @DELETE("api/livestock/{id}/weights/{recordId}")
    suspend fun deleteWeightRecord(
        @Path("id") id: String,
        @Path("recordId") recordId: String
    ): Map<String, Any?>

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

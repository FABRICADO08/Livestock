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
    val age: Int? = null,
    val weight: Double? = null,
    val health_status: String? = null,
    val gender: String? = null,
    val classification: String? = null,
    val date_of_birth: String? = null,
    val acquisition_date: String? = null,
    val production_type: String? = null,
    val vaccination_status: String? = null,
    val location: String? = null,
    val id_tag: String? = null,
    val rfid_tag: String? = null,
    val color_markings: String? = null,
    val dam_id: String? = null,
    val sire_id: String? = null,
    val offspring_ids: List<String> = emptyList(),
    val ownership_history: List<Map<String, Any?>> = emptyList(),
    val created_at: String? = null,
    val updated_at: String? = null,
    val created_by: String? = null,
    val updated_by: String? = null,
    val created_by_email: String? = null,
    val notes: String? = null,
    val for_sale: Boolean? = null,
    val status: String? = null,
    val price: Double? = null,
    val photo_urls: List<String> = emptyList()
)

data class SaveLivestockRequest(
    val species: String,
    val breed: String? = null,
    val weight: Double? = null,
    val health_status: String? = "Healthy",
    val gender: String? = null,
    val classification: String? = null,
    val date_of_birth: String,
    val acquisition_date: String? = null,
    val production_type: String? = null,
    val vaccination_status: String? = null,
    val status: String? = null,
    val location: String? = null,
    val id_tag: String? = null,
    val rfid_tag: String? = null,
    val color_markings: String? = null,
    val dam_id: String? = null,
    val sire_id: String? = null,
    val owner_email: String? = null,
    val notes: String? = null,
    val for_sale: Boolean = false,
    val price: Double? = null
)

data class HealthRecordItem(
    val id: String,
    val type: String? = null,
    val record_date: String? = null,
    val vet: String? = null,
    val notes: String? = null,
    val next_due_date: String? = null
)

data class SaveHealthRecordRequest(
    val type: String,
    val record_date: String,
    val vet: String? = null,
    val notes: String? = null,
    val next_due_date: String? = null
)


data class WeightRecordItem(
    val id: String,
    val livestock_id: String? = null,
    val weight: Double,
    val unit: String = "kg",
    val weight_kg: Double? = null,
    val measured_at: String,
    val notes: String? = null,
    val source: String? = null,
    val created_at: String? = null,
    val updated_at: String? = null
)

data class SaveWeightRecordRequest(
    val weight: Double,
    val unit: String = "kg",
    val measured_at: String,
    val notes: String? = null,
    val source: String? = null
)


data class BreedingRecordItem(
    val id: String,
    val livestock_id: String? = null,
    val event_type: String,
    val event_date: String,
    val expected_birth_date: String? = null,
    val sire_id: String? = null,
    val outcome: String? = null,
    val offspring_ids: List<String> = emptyList(),
    val notes: String? = null
)

data class SaveBreedingRecordRequest(
    val event_type: String,
    val event_date: String,
    val expected_birth_date: String? = null,
    val sire_id: String? = null,
    val outcome: String? = null,
    val offspring_ids: List<String> = emptyList(),
    val notes: String? = null
)

data class MedicationProductItem(
    val id: String,
    val product_name: String,
    val batch_number: String? = null,
    val quantity: Double = 0.0,
    val unit: String,
    val expiry_date: String? = null,
    val supplier: String? = null,
    val low_stock_threshold: Double = 0.0,
    val low_stock: Boolean = false,
    val expired: Boolean = false,
    val expiring_soon: Boolean = false
)

data class SaveMedicationProductRequest(
    val product_name: String,
    val batch_number: String? = null,
    val quantity: Double,
    val unit: String,
    val expiry_date: String? = null,
    val supplier: String? = null,
    val low_stock_threshold: Double = 0.0
)

data class MedicationTreatmentRequest(
    val livestock_id: String,
    val record_date: String,
    val quantity_used: Double,
    val vet: String? = null,
    val notes: String? = null,
    val meat_withdrawal_days: Int,
    val milk_withdrawal_days: Int
)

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
    val next_due_date: String? = null,
    val medication_id: String? = null,
    val medication_name: String? = null,
    val medication_batch: String? = null,
    val quantity_used: Double? = null,
    val quantity_unit: String? = null,
    val meat_withdrawal_days: Int? = null,
    val milk_withdrawal_days: Int? = null,
    val meat_release_date: String? = null,
    val milk_release_date: String? = null,
    val meat_withdrawal_active: Boolean = false,
    val milk_withdrawal_active: Boolean = false
)

data class SaveHealthRecordRequest(
    val type: String,
    val record_date: String,
    val vet: String? = null,
    val notes: String? = null,
    val next_due_date: String? = null,
    val medication_id: String? = null,
    val medication_name: String? = null,
    val quantity_used: Double? = null,
    val meat_withdrawal_days: Int? = null,
    val milk_withdrawal_days: Int? = null
)


data class MedicationStockItem(
    val id: String,
    val product_name: String,
    val batch_number: String,
    val quantity: Double,
    val unit: String,
    val expiry_date: String,
    val supplier: String? = null,
    val low_stock_threshold: Double = 0.0,
    val status: String = "OK",
    val is_expired: Boolean = false,
    val is_expiring_soon: Boolean = false,
    val is_low_stock: Boolean = false
)

data class SaveMedicationStockRequest(
    val product_name: String,
    val batch_number: String,
    val quantity: Double,
    val unit: String,
    val expiry_date: String,
    val supplier: String? = null,
    val low_stock_threshold: Double = 0.0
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
    val updated_at: String? = null,
    val change_history: List<Map<String, Any?>> = emptyList()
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

data class FarmInventoryItem(
    val id: String,
    val name: String,
    val category: String,
    val quantity: Double,
    val unit: String,
    val reorder_level: Double = 0.0,
    val supplier: String? = null,
    val expiry_date: String? = null,
    val status: String = "IN_STOCK"
)

data class SaveFarmInventoryRequest(
    val name: String,
    val category: String,
    val unit: String,
    val opening_quantity: Double = 0.0,
    val reorder_level: Double = 0.0,
    val supplier: String? = null,
    val expiry_date: String? = null
)

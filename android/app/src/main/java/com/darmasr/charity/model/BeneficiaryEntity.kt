package com.darmasr.charity.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Beneficiary entity representing a registered meal recipient.
 *
 * SPRINT 15-17 FIX: Changed primary key from numeric id to fullCode
 * This prevents collisions when two branches have the same numeric ID.
 *
 * Examples:
 *   - DMQ261170 and SECC261170 are now SEPARATE records
 */
@Entity(
    tableName = "beneficiary_entity",
    indices = [
        Index(value = ["odooId"]),
        Index(value = ["nationalId"]),
        Index(value = ["phoneNumber"]),
        Index(value = ["branchId"]),
        Index(value = ["groupId"])
    ]
)
data class BeneficiaryEntity(
    // ==================== PRIMARY KEY - NOW fullCode ====================
    @PrimaryKey
    var fullCode: String = "",              // e.g., "DMQ261170", "SECC261170"

    var odooId: Int = 0,                    // Numeric part (for backward compatibility)

    // ==================== BASIC INFO ====================
    var name: String? = null,
    var count: Int = 0,                     // Meal count
    var image: String? = null,              // Profile image URL
    var nationalId: String? = null,
    var phoneNumber: String? = null,
    var job: String? = null,
    var idCardImage: String? = null,

    // ==================== GROUP INFO ====================
    var groupId: Int? = null,
    var groupName: String? = null,

    // ==================== TRACKING ====================
    var addedBy: String? = null,
    var addedByName: String? = null,
    var addedAt: String? = null,
    var branchId: String? = null,
    var branchName: String? = null,
    var updatedBy: String? = null,
    var updatedByName: String? = null,
    var updatedAt: String? = null
) {
    // ==================== BACKWARD COMPATIBILITY ====================

    /**
     * Alias for backward compatibility - returns odooId
     * Many existing code uses entity.id
     */
    val id: Int get() = odooId

    // ==================== CODE HELPERS ====================

    fun getDisplayCode(): String = fullCode.ifBlank { odooId.toString() }

    fun hasPrefixCode(): Boolean = fullCode.isNotBlank() && fullCode.any { it.isLetter() }

    fun isLegacyRecord(): Boolean = fullCode.isBlank() || fullCode.all { it.isDigit() }

    fun getPrefix(): String? {
        if (fullCode.isBlank()) return null
        val numericStart = fullCode.indexOfFirst { it.isDigit() }
        return if (numericStart > 0) fullCode.substring(0, numericStart).uppercase() else null
    }

    fun getNumericPart(): Int {
        if (fullCode.isBlank()) return odooId
        val numericStart = fullCode.indexOfFirst { it.isDigit() }
        return if (numericStart >= 0) {
            fullCode.substring(numericStart).toIntOrNull() ?: odooId
        } else odooId
    }

    fun belongsToBranch(branchPrefix: String): Boolean {
        val prefix = getPrefix() ?: return false
        return prefix.equals(branchPrefix, ignoreCase = true)
    }

    fun matchesSearch(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.lowercase().trim()
        return name?.lowercase()?.contains(q) == true ||
                fullCode.lowercase().contains(q) ||
                odooId.toString().contains(q) ||
                phoneNumber?.contains(q) == true ||
                nationalId?.contains(q) == true
    }

    companion object {
        /**
         * Create from fullCode - extracts numeric part automatically
         */
        fun create(
            fullCode: String,
            name: String,
            mealCount: Int,
            branchId: String? = null,
            branchName: String? = null,
            nationalId: String? = null,
            phoneNumber: String? = null,
            job: String? = null,
            groupId: Int? = null,
            groupName: String? = null,
            image: String? = null,
            idCardImage: String? = null,
            addedBy: String? = null,
            addedByName: String? = null,
            addedAt: String? = null
        ): BeneficiaryEntity {
            val numericMatch = fullCode.filter { it.isDigit() }
            val odooId = numericMatch.toIntOrNull() ?: 0

            return BeneficiaryEntity(
                fullCode = fullCode.uppercase(),
                odooId = odooId,
                name = name,
                count = mealCount,
                branchId = branchId,
                branchName = branchName,
                nationalId = nationalId,
                phoneNumber = phoneNumber,
                job = job,
                groupId = groupId,
                groupName = groupName,
                image = image,
                idCardImage = idCardImage,
                addedBy = addedBy,
                addedByName = addedByName,
                addedAt = addedAt
            )
        }
    }
}
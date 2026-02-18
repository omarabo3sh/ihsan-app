package com.darmasr.charity.model

/**
 * Branch model for Firebase data representation
 * This is used for fetching branch data from Firebase Realtime Database
 *
 * FIX: Handle nullable createdAt when converting to/from BranchEntity
 * FIX: Include prefix and nextCode in toEntity()
 */
data class BranchModel(
    val branchId: String = "",
    val name: String = "",
    val nameAr: String? = null,
    val prefix: String = "",
    val nextCode: Int = 1,
    val codeRangeStart: Int = 1,
    val codeRangeEnd: Int = 10000,
    val address: String? = null,
    val addressAr: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val createdBy: String? = null,
    val sortOrder: Int = 0
) {
    /**
     * Get localized name
     */
    fun getLocalizedName(isArabic: Boolean): String {
        return if (isArabic && !nameAr.isNullOrBlank()) {
            nameAr
        } else {
            name
        }
    }

    /**
     * Get localized address
     */
    fun getLocalizedAddress(isArabic: Boolean): String? {
        return if (isArabic && !addressAr.isNullOrBlank()) {
            addressAr
        } else {
            address
        }
    }

    /**
     * Check if a code belongs to this branch
     */
    fun containsCode(code: Int): Boolean {
        return code in codeRangeStart..codeRangeEnd
    }

    /**
     * Get code range display string
     */
    fun getCodeRangeDisplay(): String {
        return "$codeRangeStart - $codeRangeEnd"
    }

    /**
     * Convert to BranchEntity for Room database
     * FIX: Added missing prefix and nextCode fields
     */
    fun toEntity(): BranchEntity {
        return BranchEntity(
            branchId = branchId,
            name = name,
            nameAr = nameAr,
            prefix = prefix,                    // FIX: Added
            nextCode = nextCode,                // FIX: Added
            codeRangeStart = codeRangeStart,
            codeRangeEnd = codeRangeEnd,
            address = address,
            addressAr = addressAr,
            isActive = isActive,
            sortOrder = sortOrder,
            createdAt = if (createdAt > 0) createdAt else null,  // FIX: Convert 0 to null
            createdBy = createdBy
        )
    }

    companion object {
        /**
         * Create from Firebase snapshot data
         */
        fun fromMap(branchId: String, data: Map<String, Any?>): BranchModel {
            return BranchModel(
                branchId = branchId,
                name = data["name"] as? String ?: "",
                nameAr = data["nameAr"] as? String,
                prefix = data["prefix"] as? String ?: "",
                nextCode = (data["nextCode"] as? Long)?.toInt()
                    ?: (data["nextCode"] as? Int)
                    ?: 1,
                codeRangeStart = (data["codeRangeStart"] as? Long)?.toInt()
                    ?: (data["codeRangeStart"] as? Int)
                    ?: 1,
                codeRangeEnd = (data["codeRangeEnd"] as? Long)?.toInt()
                    ?: (data["codeRangeEnd"] as? Int)
                    ?: 10000,
                address = data["address"] as? String,
                addressAr = data["addressAr"] as? String,
                isActive = data["isActive"] as? Boolean
                    ?: data["active"] as? Boolean  // Handle both field names
                    ?: true,
                createdAt = (data["createdAt"] as? Long) ?: 0L,
                createdBy = data["createdBy"] as? String,
                sortOrder = (data["sortOrder"] as? Long)?.toInt()
                    ?: (data["sortOrder"] as? Int)
                    ?: 0
            )
        }

        /**
         * Create from BranchEntity
         * FIX: Handle nullable createdAt with elvis operator
         */
        fun fromEntity(entity: BranchEntity): BranchModel {
            return BranchModel(
                branchId = entity.branchId,
                name = entity.name,
                nameAr = entity.nameAr,
                prefix = entity.prefix,
                nextCode = entity.nextCode,
                codeRangeStart = entity.codeRangeStart,
                codeRangeEnd = entity.codeRangeEnd,
                address = entity.address,
                addressAr = entity.addressAr,
                isActive = entity.isActive,
                sortOrder = entity.sortOrder,
                createdAt = entity.createdAt ?: 0L,  // FIX: Handle nullable with ?: 0L
                createdBy = entity.createdBy
            )
        }
    }
}
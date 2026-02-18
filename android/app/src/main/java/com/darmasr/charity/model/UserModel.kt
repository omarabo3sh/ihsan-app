package com.darmasr.charity.model

import com.google.gson.annotations.SerializedName

/**
 * UserModel for API communication with Google Sheets
 *
 * SPRINT 13 UPDATE:
 * - Added fullCode field
 * - Added @SerializedName for image fields to match API response
 */
data class UserModel(
    val id: Int = 0,
    val name: String = "",
    val count: Int = 1,
    val nationalId: String = "",
    val phoneNumber: String? = null,
    val job: String? = null,

    // API returns "image", map to photoURL for backward compatibility
    @SerializedName("image")
    val photoURL: String = "",

    // API returns "idCardImage", map to idCardPhotoURL for backward compatibility
    @SerializedName("idCardImage")
    val idCardPhotoURL: String? = null,

    val groupId: Int? = null,
    val groupName: String? = null,

    // ==================== SPRINT 13 - PREFIX CODE ====================
    /**
     * Full code with branch prefix (e.g., "DMQ260001")
     * This is the primary identifier going forward
     */
    val fullCode: String? = null,

    // ==================== Tracking Fields ====================
    val addedBy: String? = null,
    val addedByName: String? = null,
    val addedAt: String? = null,
    val updatedBy: String? = null,
    val updatedByName: String? = null,
    val updatedAt: String? = null,
    val branchId: String? = null,
    val branchName: String? = null
) {
    /**
     * Get display code - fullCode if available, otherwise ID
     */
    fun getDisplayCode(): String {
        return fullCode ?: id.toString()
    }

    /**
     * Check if this is a legacy record (no fullCode)
     */
    fun isLegacyRecord(): Boolean {
        return fullCode.isNullOrEmpty() || fullCode.all { it.isDigit() }
    }
}

enum class ImageType { PROFILE, ID_CARD }
package com.darmasr.charity.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "staff")
data class StaffEntity(
    @PrimaryKey
    val odidUserId: String = "",
    val username: String = "",
    val displayName: String = "",
    val displayNameAr: String? = null,
    val role: String = "USER",

    // Sprint 14: Branch fields
    val branchId: String? = null,
    val branchName: String? = null,
    val branchNameAr: String? = null,  // ADD THIS FIELD

    val isActive: Boolean = true,
    val createdBy: String? = null,
    val createdByName: String? = null,
    val createdAt: Long? = null,
    val updatedAt: Long? = null,
    val passwordResetPending: Boolean = false,
    val passwordResetAt: Long? = null
) {
    fun getUserRole(): UserRole? {
        return try {
            UserRole.valueOf(role.uppercase())
        } catch (e: Exception) {
            UserRole.USER
        }
    }

    fun isOwner(): Boolean = getUserRole() == UserRole.OWNER
    fun isAdmin(): Boolean = getUserRole() == UserRole.ADMIN
    fun canManageStaff(): Boolean = isOwner() || isAdmin()
    fun canViewAllBranches(): Boolean = isOwner() || branchId == null

    // ==================== SPRINT 14 METHODS ====================

    /**
     * Check if staff account is active
     * Called by HomeScreen for deactivation detection
     */
    fun isStaffActive(): Boolean = isActive

    /**
     * Check if this staff can switch branches
     * Only OWNER can switch branches
     */
    fun canSwitchBranch(): Boolean = isOwner()

    /**
     * Get localized branch name
     */
    fun getLocalizedBranchName(isArabic: Boolean): String? {
        return if (isArabic && !branchNameAr.isNullOrBlank()) {
            branchNameAr
        } else {
            branchName
        }
    }

    // ============================================================

    fun getLocalizedName(isArabic: Boolean): String {
        return if (isArabic && !displayNameAr.isNullOrBlank()) {
            displayNameAr
        } else {
            displayName
        }
    }

    fun getRoleDisplayName(isArabic: Boolean): String {
        return when (getUserRole()) {
            UserRole.OWNER -> if (isArabic) "مالك" else "Owner"
            UserRole.ADMIN -> if (isArabic) "مدير" else "Admin"
            UserRole.USER -> if (isArabic) "مستخدم" else "User"
            null -> if (isArabic) "مستخدم" else "User"
        }
    }

    fun getEmail(): String = "${username.lowercase()}@charity.local"

    fun toFirebaseMap(): Map<String, Any?> {
        return mapOf(
            "odidUserId" to odidUserId,
            "username" to username,
            "displayName" to displayName,
            "displayNameAr" to displayNameAr,
            "role" to role,
            "userRole" to role,
            "branchId" to branchId,
            "branchName" to branchName,
            "branchNameAr" to branchNameAr,
            "isActive" to isActive,
            "active" to isActive,
            "createdBy" to createdBy,
            "createdByName" to createdByName,
            "createdAt" to createdAt,
            "updatedAt" to System.currentTimeMillis()
        )
    }

    companion object {
        fun fromFirebaseMap(key: String, map: Map<String, Any?>): StaffEntity {
            return StaffEntity(
                odidUserId = key,
                username = map["username"] as? String ?: "",
                displayName = map["displayName"] as? String ?: "",
                displayNameAr = map["displayNameAr"] as? String,
                role = map["role"] as? String
                    ?: map["userRole"] as? String
                    ?: "USER",
                branchId = map["branchId"] as? String,
                branchName = map["branchName"] as? String,
                branchNameAr = map["branchNameAr"] as? String,
                isActive = map["isActive"] as? Boolean
                    ?: map["active"] as? Boolean
                    ?: true,
                createdBy = map["createdBy"] as? String,
                createdByName = map["createdByName"] as? String,
                createdAt = (map["createdAt"] as? Number)?.toLong(),
                updatedAt = (map["updatedAt"] as? Number)?.toLong()
            )
        }
    }
}
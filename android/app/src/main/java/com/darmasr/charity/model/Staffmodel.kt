package com.darmasr.charity.model

/**
 * Staff model for Firebase data representation
 * This is used for fetching staff data from Firebase Realtime Database
 */
data class StaffModel(
    val odooUserId: String = "",
    val displayName: String? = null,
    val displayNameAr: String? = null,
    val role: StaffRole = StaffRole.STAFF,
    val assignedBranchId: String? = null,
    val assignedBranchName: String? = null,
    val canChangeBranch: Boolean = false,
    val createdBy: String? = null,
    val createdAt: Long = 0L,
    val isActive: Boolean = true
) {
    /**
     * Get display name for UI
     */
    fun getLocalizedName(isArabic: Boolean): String {
        return if (isArabic && !displayNameAr.isNullOrBlank()) {
            displayNameAr
        } else {
            displayName ?: odooUserId
        }
    }

    /**
     * Check if this staff can access a specific branch
     */
    fun canAccessBranch(branchId: String): Boolean {
        return role == StaffRole.OWNER || assignedBranchId == branchId
    }

    /**
     * Convert to StaffEntity for Room database
     */
    fun toEntity(): StaffEntity {
        return StaffEntity(
            odidUserId = odooUserId,
            username = odooUserId,
            displayName = displayName ?: odooUserId,
            displayNameAr = displayNameAr,
            role = role.name,
            branchId = assignedBranchId,
            branchName = assignedBranchName,
            createdBy = createdBy,
            createdAt = createdAt,
            isActive = isActive
        )
    }

    companion object {
        /**
         * Create from Firebase snapshot data
         */
        fun fromMap(odooUserId: String, data: Map<String, Any?>): StaffModel {
            return StaffModel(
                odooUserId = odooUserId,
                displayName = data["displayName"] as? String,
                displayNameAr = data["displayNameAr"] as? String,
                role = try {
                    StaffRole.valueOf(data["role"] as? String ?: "STAFF")
                } catch (e: Exception) {
                    StaffRole.STAFF
                },
                assignedBranchId = data["assignedBranchId"] as? String,
                assignedBranchName = data["assignedBranchName"] as? String,
                canChangeBranch = data["canChangeBranch"] as? Boolean ?: false,
                createdBy = data["createdBy"] as? String,
                createdAt = (data["createdAt"] as? Long) ?: 0L,
                isActive = data["isActive"] as? Boolean ?: true
            )
        }

        /**
         * Create from StaffEntity
         */
        fun fromEntity(entity: StaffEntity): StaffModel {
            return StaffModel(
                odooUserId = entity.odidUserId,
                displayName = entity.displayName,
                displayNameAr = entity.displayNameAr,
                role = entity.getUserRole()?.toStaffRole() ?: StaffRole.STAFF,
                assignedBranchId = entity.branchId,
                assignedBranchName = entity.branchName,
                createdBy = entity.createdBy,
                createdAt = entity.createdAt ?: 0L,
                isActive = entity.isActive
            )
        }
    }
}

/**
 * Extension to convert UserRole to StaffRole
 */
fun UserRole.toStaffRole(): StaffRole {
    return when (this) {
        UserRole.OWNER -> StaffRole.OWNER
        UserRole.ADMIN -> StaffRole.ADMIN
        UserRole.USER -> StaffRole.STAFF
    }
}
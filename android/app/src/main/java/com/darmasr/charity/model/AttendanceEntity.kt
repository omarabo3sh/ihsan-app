package com.darmasr.charity.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * AttendanceEntity for Room database
 *
 * SPRINT 15-17 CRITICAL FIX: Changed primary key from numeric id to fullCode
 * This prevents cross-branch collisions where DMQ261181 and SECC261181
 * are different users with the same numeric ID.
 *
 * SPRINT B FIX: Added isHomeForConsumption to track separately from isHomeBranch
 * - isHomeBranch = Was user at their home branch when they LOGGED IN?
 * - isHomeForConsumption = Was user at their home branch when they CONSUMED?
 *
 * BREAKING CHANGE: Requires database migration!
 */
@Entity(
    tableName = "attendance_log",
    indices = [
        Index(value = ["odooId"]),
        Index(value = ["loggedAtBranchId"]),
        Index(value = ["consumedAtBranchId"]),
        Index(value = ["loginTime"]),
        Index(value = ["consumptionTime"]),
        Index(value = ["isHomeBranch"]),
        Index(value = ["isHomeForConsumption"])
    ]
)
data class AttendanceEntity(
    /**
     * SPRINT 15-17: Primary key is now fullCode (e.g., "DMQ261181", "SECC261181")
     * This ensures users from different branches with same numeric ID don't collide
     */
    @PrimaryKey
    val fullCode: String,

    /**
     * Numeric user ID - kept for backward compatibility and API calls
     * Note: This is NO LONGER the primary key!
     */
    val odooId: Int = 0,

    /**
     * User's name
     */
    val userName: String? = null,

    /**
     * Number of meals
     */
    val count: Int = 1,

    /**
     * Login timestamp
     */
    val loginTime: String? = null,

    /**
     * Consumption timestamp
     */
    val consumptionTime: String? = null,

    // ==================== LOGIN TRACKING ====================
    val loggedByStaffId: String? = null,
    val loggedByStaffName: String? = null,
    val loggedAtBranchId: String? = null,
    val loggedAtBranchName: String? = null,

    // ==================== CONSUMPTION TRACKING ====================
    val consumedByStaffId: String? = null,
    val consumedByStaffName: String? = null,
    val consumedAtBranchId: String? = null,
    val consumedAtBranchName: String? = null,

    // ==================== CROSS-BRANCH TRACKING ====================
    /**
     * User's home branch ID (from BeneficiaryEntity.branchId)
     * This is where the user is REGISTERED, not where they're being served
     */
    val userHomeBranchId: String? = null,

    /**
     * Was user at their HOME BRANCH when they LOGGED IN?
     * true = Logged in at home branch
     * false = Logged in at a different branch (cross-branch login)
     *
     * Calculated at LOGIN time: loggedAtBranchId == userHomeBranchId
     */
    val isHomeBranch: Boolean = true,

    /**
     * SPRINT B FIX: Was user at their HOME BRANCH when they CONSUMED?
     * true = Consumed at home branch
     * false = Consumed at a different branch (cross-branch consumption)
     *
     * Calculated at CONSUMPTION time: consumedAtBranchId == userHomeBranchId
     * This is SEPARATE from isHomeBranch to allow tracking scenarios like:
     * - User logs in at home branch, consumed at different branch
     * - User logs in at different branch, consumed at home branch
     */
    val isHomeForConsumption: Boolean? = null
) {
    // ==================== BACKWARD COMPATIBILITY ====================

    /**
     * Alias for backward compatibility - returns odooId
     * @deprecated Use odooId instead
     */
    @Deprecated("Use odooId instead", ReplaceWith("odooId"))
    val id: Int get() = odooId

    /**
     * Alias for backward compatibility if some code uses 'name'
     */
    val name: String? get() = userName

    // ==================== HELPERS ====================

    /**
     * Get display code - fullCode (which is already the primary key)
     */
    fun getDisplayCode(): String {
        return fullCode.ifBlank { odooId.toString() }
    }

    /**
     * Check if user has logged in
     */
    fun hasLoggedIn(): Boolean {
        return !loginTime.isNullOrBlank()
    }

    /**
     * Check if user has consumed
     */
    fun hasConsumed(): Boolean {
        return !consumptionTime.isNullOrBlank()
    }

    /**
     * Get prefix from fullCode (e.g., "DMQ" from "DMQ261181")
     */
    fun getPrefix(): String? {
        if (fullCode.isBlank()) return null
        val numericStart = fullCode.indexOfFirst { it.isDigit() }
        return if (numericStart > 0) fullCode.substring(0, numericStart).uppercase() else null
    }

    /**
     * Check if this attendance is for a specific branch prefix
     */
    fun belongsToBranch(branchPrefix: String): Boolean {
        val prefix = getPrefix() ?: return false
        return prefix.equals(branchPrefix, ignoreCase = true)
    }

    /**
     * Check if this is a cross-branch login (logged in at different branch)
     */
    fun isCrossBranchLogin(): Boolean = !isHomeBranch

    /**
     * Check if this is a cross-branch consumption (consumed at different branch)
     */
    fun isCrossBranchConsumption(): Boolean = isHomeForConsumption == false

    /**
     * Get cross-branch status summary
     */
    fun getCrossBranchStatus(): CrossBranchStatus {
        return CrossBranchStatus(
            homeBranchId = userHomeBranchId,
            loggedAtBranchId = loggedAtBranchId,
            consumedAtBranchId = consumedAtBranchId,
            isHomeBranchLogin = isHomeBranch,
            isHomeBranchConsumption = isHomeForConsumption ?: true
        )
    }

    companion object {
        /**
         * Create AttendanceEntity from BeneficiaryEntity
         * Ensures fullCode is set correctly and isHomeBranch is calculated
         */
        fun fromBeneficiary(
            beneficiary: BeneficiaryEntity,
            loginTime: String,
            trackingInfo: StaffTrackingInfo?
        ): AttendanceEntity {
            val fullCode = beneficiary.fullCode.ifBlank {
                // Fallback: generate fullCode from odooId (should not happen in production)
                "DMQ26${beneficiary.odooId}"
            }

            // Calculate isHomeBranch based on login branch vs user's home branch
            val userHomeBranchId = beneficiary.branchId
            val loggedAtBranchId = trackingInfo?.branchId
            val isHomeBranch = userHomeBranchId.isNullOrBlank() ||
                    loggedAtBranchId == userHomeBranchId

            return AttendanceEntity(
                fullCode = fullCode.uppercase(),
                odooId = beneficiary.odooId,
                userName = beneficiary.name,
                count = beneficiary.count,
                loginTime = loginTime,
                consumptionTime = null,
                loggedByStaffId = trackingInfo?.staffId,
                loggedByStaffName = trackingInfo?.staffName,
                loggedAtBranchId = loggedAtBranchId,
                loggedAtBranchName = trackingInfo?.branchName,
                userHomeBranchId = userHomeBranchId,
                isHomeBranch = isHomeBranch,
                isHomeForConsumption = null // Not consumed yet
            )
        }

        /**
         * Calculate isHomeBranch value
         */
        fun calculateIsHomeBranch(userHomeBranchId: String?, currentBranchId: String?): Boolean {
            // If user has no home branch assigned, treat as home branch
            if (userHomeBranchId.isNullOrBlank()) return true
            return userHomeBranchId == currentBranchId
        }
    }
}

/**
 * Data class for cross-branch status
 */
data class CrossBranchStatus(
    val homeBranchId: String?,
    val loggedAtBranchId: String?,
    val consumedAtBranchId: String?,
    val isHomeBranchLogin: Boolean,
    val isHomeBranchConsumption: Boolean
)
package com.darmasr.charity.model

/**
 * AttendanceRecordModel for API communication
 *
 * SPRINT 13 UPDATE: Added fullCode field
 */
data class AttendanceRecordModel(
    val id: Int,
    val name: String,
    val count: Int,
    val loginTime: String? = null,
    val consumptionTime: String? = null,

    // ==================== SPRINT 13 - PREFIX CODE ====================
    /**
     * Full code with prefix (e.g., "DMQ260001")
     */
    val fullCode: String? = null,

    // ==================== TRACKING FIELDS ====================
    val loggedByStaffId: String? = null,
    val loggedByStaffName: String? = null,
    val loggedAtBranchId: String? = null,
    val loggedAtBranchName: String? = null,
    val consumedByStaffId: String? = null,
    val consumedByStaffName: String? = null,
    val consumedAtBranchId: String? = null,
    val consumedAtBranchName: String? = null,
    val userHomeBranchId: String? = null,
    val isHomeBranch: Boolean = true
) {
    /**
     * Get display code - fullCode if available, otherwise ID
     */
    fun getDisplayCode(): String {
        return fullCode ?: id.toString()
    }
}
package com.darmasr.charity.data.repository

import com.darmasr.charity.model.AttendanceRecordModel
import com.darmasr.charity.model.ConsumeUserResponse
import com.darmasr.charity.model.GetTodayStatsResponse
import com.darmasr.charity.model.GroupConsumptionResponse
import com.darmasr.charity.model.LoginUserResponse
import com.darmasr.charity.model.StaffTrackingInfo

/**
 * Interface for real-time attendance sync with Google Sheets
 * Now includes staff and branch tracking
 *
 * SPRINT 13B: Added fullCode parameter to all login/consume methods
 */
interface AttendanceSyncRepository {

    // ==================== Login Methods (SPRINT 13B: Added fullCode) ====================

    /**
     * Login user to Google Sheets with tracking info
     * Creates a new row with loginTime only (consumptionTime empty)
     *
     * SPRINT 13B: Added fullCode parameter
     */
    suspend fun loginUserToSheets(
        userId: Int,
        userName: String,
        mealCount: Int,
        staffId: String? = null,
        staffName: String? = null,
        branchId: String? = null,
        branchName: String? = null,
        fullCode: String? = null  // SPRINT 13B
    ): LoginUserResponse

    /**
     * Async version - fire and forget
     * SPRINT 13B: Added fullCode parameter
     */
    fun loginUserToSheetsAsync(
        userId: Int,
        userName: String,
        mealCount: Int,
        staffId: String? = null,
        staffName: String? = null,
        branchId: String? = null,
        branchName: String? = null,
        fullCode: String? = null  // SPRINT 13B
    )

    // ==================== Consume Methods (SPRINT 13B: Added fullCode) ====================

    /**
     * Consume user in Google Sheets with tracking info
     * Updates existing login row with consumptionTime
     * If no login row exists, creates new row with both times (auto-login)
     *
     * SPRINT 13B: Added fullCode parameter
     */
    suspend fun consumeUserToSheets(
        userId: Int,
        userName: String,
        mealCount: Int,
        collectedById: Int? = null,
        collectedByName: String? = null,
        staffId: String? = null,
        staffName: String? = null,
        branchId: String? = null,
        branchName: String? = null,
        fullCode: String? = null  // SPRINT 13B
    ): ConsumeUserResponse

    /**
     * Async version - fire and forget
     * SPRINT 13B: Added fullCode parameter
     */
    fun consumeUserToSheetsAsync(
        userId: Int,
        userName: String,
        mealCount: Int,
        collectedById: Int? = null,
        collectedByName: String? = null,
        staffId: String? = null,
        staffName: String? = null,
        branchId: String? = null,
        branchName: String? = null,
        fullCode: String? = null  // SPRINT 13B
    )

    // ==================== Group Consumption (SPRINT 13B: Added collectorFullCode) ====================

    /**
     * Record group consumption - multiple members at once
     * Each member gets their own row with collector info
     *
     * SPRINT 13B: Added collectorFullCode parameter
     * Note: Member fullCode is in GroupMemberForConsumption
     */
    suspend fun syncGroupConsumption(
        collectorId: Int,
        collectorName: String,
        groupId: Int?,
        groupName: String?,
        members: List<GroupMemberForConsumption>,
        staffId: String? = null,
        staffName: String? = null,
        branchId: String? = null,
        branchName: String? = null,
        collectorFullCode: String? = null  // SPRINT 13B
    ): GroupConsumptionResponse

    /**
     * Async version
     * SPRINT 13B: Added collectorFullCode parameter
     */
    fun syncGroupConsumptionAsync(
        collectorId: Int,
        collectorName: String,
        groupId: Int?,
        groupName: String?,
        members: List<GroupMemberForConsumption>,
        staffId: String? = null,
        staffName: String? = null,
        branchId: String? = null,
        branchName: String? = null,
        collectorFullCode: String? = null  // SPRINT 13B
    )

    // ==================== Status Check Methods ====================

    /**
     * Check user's attendance status from Google Sheets
     * This is the SOURCE OF TRUTH for preventing duplicate login/consume
     */
    suspend fun checkUserStatusFromSheets(userId: Int): UserAttendanceStatus

    /**
     * Check multiple users' status at once
     * Used for group member status checks
     */
    suspend fun checkMultipleUsersStatusFromSheets(userIds: List<Int>): Map<Int, UserAttendanceStatus>

    // ==================== Stats Methods ====================

    /**
     * Get today's statistics from Google Sheets
     * Returns live data for dashboard
     */
    suspend fun fetchTodayStatsFromSheets(): GetTodayStatsResponse

    /**
     * Get statistics for a specific branch
     */
    suspend fun fetchBranchStatsFromSheets(branchId: String): GetTodayStatsResponse

    // ==================== Sync Methods ====================

    /**
     * Fetch today's attendance records from Google Sheets
     */
    suspend fun fetchTodayAttendanceFromSheets(): List<AttendanceRecordModel>

    /**
     * Fetch attendance records for a specific branch
     */
    suspend fun fetchBranchAttendanceFromSheets(branchId: String): List<AttendanceRecordModel>

    /**
     * Sync today's attendance from sheets to local database
     * Called on app startup to restore any missing records
     */
    suspend fun syncTodayAttendanceFromSheets()

    // ==================== Legacy Methods (for compatibility) ====================

    suspend fun syncAttendanceRecord(
        userId: Int,
        mealsConsumed: Int,
        consumptionTime: String,
        collectedById: Int? = null
    ): Boolean

    suspend fun syncMultipleAttendanceRecords(records: List<AttendanceSyncRecord>): Boolean

    fun syncAttendanceAsync(
        userId: Int,
        mealsConsumed: Int,
        consumptionTime: String,
        collectedById: Int? = null
    )

    fun syncMultipleAttendanceAsync(records: List<AttendanceSyncRecord>)

    /**
     * SPRINT 15-17 FIX: Check user's attendance status using fullCode
     * This is the PREFERRED method to prevent cross-branch ID collisions
     *
     * @param fullCode Full user code with prefix (e.g., "SECC261181", "DMQ261181")
     */
    suspend fun checkUserStatusByFullCode(fullCode: String): UserAttendanceStatus
}

/**
 * Data class for syncing attendance records (legacy)
 */
data class AttendanceSyncRecord(
    val userId: Int,
    val userName: String,
    val mealsConsumed: Int,
    val consumptionTime: String,
    val collectedById: Int? = null,
    val collectedByName: String? = null,
    // Tracking fields
    val staffId: String? = null,
    val staffName: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    // SPRINT 13B
    val fullCode: String? = null
)

/**
 * User's attendance status from Google Sheets
 */
data class UserAttendanceStatus(
    val hasLoggedIn: Boolean,
    val hasConsumed: Boolean,
    val loginTime: String? = null,
    val consumptionTime: String? = null,
    val mealsConsumed: Int = 0,
    val collectedById: Int? = null,
    val collectedByName: String? = null,
    val record: AttendanceRecordModel? = null,
    val error: String? = null,
    // Tracking fields
    val loggedByStaffId: String? = null,
    val loggedByStaffName: String? = null,
    val loggedAtBranchId: String? = null,
    val loggedAtBranchName: String? = null,
    val consumedByStaffId: String? = null,
    val consumedByStaffName: String? = null,
    val consumedAtBranchId: String? = null,
    val consumedAtBranchName: String? = null,
    // SPRINT 13B
    val fullCode: String? = null
)

/**
 * Member data for group consumption
 *
 * SPRINT 13B: Added fullCode field
 */
data class GroupMemberForConsumption(
    val userId: Int,
    val userName: String,
    val mealCount: Int,
    val userHomeBranchId: String? = null,
    val fullCode: String? = null  // SPRINT 13B
)

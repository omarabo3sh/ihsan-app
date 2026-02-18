package com.darmasr.charity.data.repository

import com.darmasr.charity.data.firebase.models.FirestoreAttendance
import com.darmasr.charity.model.StaffTrackingInfo
import kotlinx.coroutines.flow.Flow

/**
 * Attendance Repository Interface
 *
 * Handles attendance/login operations for registered beneficiaries
 * Uses model.StaffTrackingInfo from existing codebase
 *
 * SPRINT 15-17 UPDATE: Added fullCode parameter to all methods that identify users
 * to prevent cross-branch collisions (e.g., DMQ261181 vs SECC261181)
 */
interface AttendanceRepository {

    // ==================== CREATE ====================

    /**
     * Record attendance login using fullCode
     * SPRINT 15-17: fullCode is now required to prevent cross-branch collision
     *
     * @param odooId Numeric ID (kept for backward compatibility)
     * @param odooName User's name
     * @param mealCount Number of meals
     * @param trackingInfo Staff and branch tracking info
     * @param fullCode REQUIRED - Full code with prefix (e.g., "SECC261181")
     */
    suspend fun recordAttendance(
        odooId: Int,
        odooName: String,
        mealCount: Int = 1,
        trackingInfo: StaffTrackingInfo? = null,
        fullCode: String  // SPRINT 15-17: Required parameter
    ): Result<Unit>

    // ==================== READ ====================

    /**
     * Check if user has logged in today by fullCode
     * SPRINT 15-17: Uses fullCode instead of odooId
     *
     * @param fullCode Full code with prefix (e.g., "SECC261181")
     */
    suspend fun hasLoggedInToday(fullCode: String): Boolean

    /**
     * @deprecated Use hasLoggedInToday(fullCode) instead
     */
    @Deprecated("Use hasLoggedInToday(fullCode: String) to prevent cross-branch collision")
    suspend fun hasLoggedInTodayByOdooId(odooId: Int): Boolean {
        // Default implementation throws - must be overridden if needed
        throw UnsupportedOperationException("Use hasLoggedInToday(fullCode) instead")
    }

    /**
     * Get today's attendance for a specific user by fullCode
     * SPRINT 15-17: Uses fullCode instead of odooId
     *
     * @param fullCode Full code with prefix (e.g., "SECC261181")
     */
    suspend fun getTodayAttendance(fullCode: String): FirestoreAttendance?

    /**
     * Get all today's attendances
     */
    suspend fun getTodayAttendances(): List<FirestoreAttendance>

    /**
     * Get today's attendances for a specific branch
     */
    suspend fun getTodayAttendancesByBranch(branchId: String): List<FirestoreAttendance>

    /**
     * Get today's attendances as Flow for real-time updates
     */
    fun getTodayAttendancesFlow(): Flow<List<FirestoreAttendance>>

    /**
     * Get today's attendances for a specific branch as Flow
     */
    fun getTodayAttendancesByBranchFlow(branchId: String): Flow<List<FirestoreAttendance>>

    /**
     * Get today's attendances by status
     */
    suspend fun getTodayAttendancesByStatus(status: String): List<FirestoreAttendance>

    /**
     * Get attendance history for a user by fullCode
     * SPRINT 15-17: Uses fullCode instead of odooId
     *
     * @param fullCode Full code with prefix (e.g., "SECC261181")
     */
    suspend fun getAttendanceHistory(fullCode: String): List<FirestoreAttendance>

    /**
     * Get attendances within a date range
     */
    suspend fun getAttendancesByDateRange(
        startDate: String,
        endDate: String,
        branchId: String? = null
    ): List<FirestoreAttendance>

    // ==================== UPDATE ====================

    /**
     * Update attendance status by fullCode
     * SPRINT 15-17: Uses fullCode instead of odooId
     *
     * @param fullCode Full code with prefix (e.g., "SECC261181")
     * @param date Date string
     * @param status New status
     * @param servedAt When served (optional)
     * @param servedByStaffId Staff ID who served (optional)
     * @param servedByStaffName Staff name who served (optional)
     */
    suspend fun updateAttendanceStatus(
        fullCode: String,
        date: String,
        status: String,
        servedAt: String? = null,
        servedByStaffId: String? = null,
        servedByStaffName: String? = null
    ): Result<Unit>

    /**
     * Mark attendance as served by fullCode
     * SPRINT 15-17: Uses fullCode instead of odooId
     *
     * @param fullCode Full code with prefix (e.g., "SECC261181")
     */
    suspend fun markAsServed(
        fullCode: String,
        date: String,
        servedByStaffId: String? = null,
        servedByStaffName: String? = null
    ): Result<Unit>

    /**
     * Mark attendance as absent by fullCode
     * SPRINT 15-17: Uses fullCode instead of odooId
     *
     * @param fullCode Full code with prefix (e.g., "SECC261181")
     */
    suspend fun markAsAbsent(fullCode: String, date: String): Result<Unit>

    /**
     * Return attendance to waiting status by fullCode
     * SPRINT 15-17: Uses fullCode instead of odooId
     *
     * @param fullCode Full code with prefix (e.g., "SECC261181")
     */
    suspend fun returnToWaiting(fullCode: String, date: String): Result<Unit>

    // ==================== STATS ====================

    /**
     * Get today's attendance statistics
     */
    suspend fun getTodayAttendanceStats(): AttendanceStats

    /**
     * Get today's attendance statistics for a specific branch
     */
    suspend fun getTodayAttendanceStatsByBranch(branchId: String): AttendanceStats

    /**
     * Get attendance statistics for a date range
     */
    suspend fun getAttendanceStatsByDateRange(
        startDate: String,
        endDate: String,
        branchId: String? = null
    ): AttendanceStats

    // ==================== SYNC ====================

    /**
     * Sync unsynced records to Google Sheets
     */
    suspend fun syncToSheets(): Result<Int>
}

/**
 * Attendance statistics
 */
data class AttendanceStats(
    val totalLogins: Int = 0,
    val totalMeals: Int = 0,
    val waitingCount: Int = 0,
    val servedCount: Int = 0,
    val absentCount: Int = 0
)
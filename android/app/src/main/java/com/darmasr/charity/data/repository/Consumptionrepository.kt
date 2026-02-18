package com.darmasr.charity.data.repository

import com.darmasr.charity.data.firebase.models.FirestoreConsumption
import com.darmasr.charity.model.StaffTrackingInfo
import kotlinx.coroutines.flow.Flow

/**
 * Consumption Repository Interface
 *
 * Handles consumption/meal serving operations
 * Uses model.StaffTrackingInfo from existing codebase
 *
 * SPRINT 15-17 UPDATE: Added fullCode parameter to all methods that identify users
 * to prevent cross-branch collisions (e.g., DMQ261181 vs SECC261181)
 */
interface ConsumptionRepository {

    // ==================== CREATE ====================

    /**
     * Record a consumption (meal served) using fullCode
     * SPRINT 15-17: fullCode is now required to prevent cross-branch collision
     *
     * @param odooId Numeric ID (kept for backward compatibility)
     * @param odooName User's name
     * @param mealCount Number of meals
     * @param collectedById ID of person who collected
     * @param collectedByName Name of person who collected
     * @param trackingInfo Staff and branch tracking info
     * @param groupId Group ID if group consumption (optional)
     * @param groupName Group name if group consumption (optional)
     * @param isGroupConsumption Whether this is a group consumption
     * @param fullCode REQUIRED - Full code with prefix (e.g., "SECC261181")
     */
    suspend fun recordConsumption(
        odooId: Int,
        odooName: String,
        mealCount: Int = 1,
        collectedById: Int,
        collectedByName: String,
        trackingInfo: StaffTrackingInfo? = null,
        groupId: String? = null,
        groupName: String? = null,
        isGroupConsumption: Boolean = false,
        fullCode: String  // SPRINT 15-17: Required parameter
    ): Result<Unit>

    /**
     * Record consumption for multiple group members
     * SPRINT 15-17: MemberConsumption now includes fullCode
     */
    suspend fun recordGroupConsumption(
        groupId: String,
        memberConsumptions: List<MemberConsumption>,
        collectedById: Int,
        collectedByName: String,
        trackingInfo: StaffTrackingInfo? = null
    ): Result<Unit>

    // ==================== READ ====================

    /**
     * Check if user has already consumed today by fullCode
     * SPRINT 15-17: Uses fullCode instead of odooId
     *
     * @param fullCode Full code with prefix (e.g., "SECC261181")
     */
    suspend fun hasConsumedToday(fullCode: String): Boolean

    /**
     * @deprecated Use hasConsumedToday(fullCode) instead
     */
    @Deprecated("Use hasConsumedToday(fullCode: String) to prevent cross-branch collision")
    suspend fun hasConsumedTodayByOdooId(odooId: Int): Boolean {
        // Default implementation throws - must be overridden if needed
        throw UnsupportedOperationException("Use hasConsumedToday(fullCode) instead")
    }

    /**
     * Get all today's consumptions
     */
    suspend fun getTodayConsumptions(): List<FirestoreConsumption>

    /**
     * Get today's consumptions for a specific branch
     */
    suspend fun getTodayConsumptionsByBranch(branchId: String): List<FirestoreConsumption>

    /**
     * Get today's consumptions as Flow for real-time updates
     */
    fun getTodayConsumptionsFlow(): Flow<List<FirestoreConsumption>>

    /**
     * Get today's consumptions for a specific branch as Flow
     */
    fun getTodayConsumptionsByBranchFlow(branchId: String): Flow<List<FirestoreConsumption>>

    /**
     * Get consumption history for a user by fullCode
     * SPRINT 15-17: Uses fullCode instead of odooId
     *
     * @param fullCode Full code with prefix (e.g., "SECC261181")
     */
    suspend fun getConsumptionHistory(fullCode: String): List<FirestoreConsumption>

    /**
     * Get consumptions within a date range
     */
    suspend fun getConsumptionsByDateRange(
        startDate: String,
        endDate: String,
        branchId: String? = null
    ): List<FirestoreConsumption>

    // ==================== STATS ====================

    /**
     * Get today's consumption statistics
     */
    suspend fun getTodayConsumptionStats(): ConsumptionStats

    /**
     * Get today's consumption statistics for a specific branch
     */
    suspend fun getTodayConsumptionStatsByBranch(branchId: String): ConsumptionStats

    /**
     * Get consumption statistics for a date range
     */
    suspend fun getConsumptionStatsByDateRange(
        startDate: String,
        endDate: String,
        branchId: String? = null
    ): ConsumptionStats

    // ==================== SYNC ====================

    /**
     * Sync unsynced records to Google Sheets
     */
    suspend fun syncToSheets(): Result<Int>
}

/**
 * Member consumption data for group operations
 * SPRINT 15-17: Added fullCode field
 */
data class MemberConsumption(
    val odooId: Int,
    val odooName: String,
    val mealCount: Int,
    val fullCode: String = ""  // SPRINT 15-17: Required for proper identification
)

/**
 * Consumption statistics
 */
data class ConsumptionStats(
    val totalConsumptions: Int = 0,
    val totalMeals: Int = 0,
    val uniqueBeneficiaries: Int = 0,
    val groupConsumptions: Int = 0
)
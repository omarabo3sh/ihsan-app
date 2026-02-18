package com.darmasr.charity.data.repository

import com.darmasr.charity.model.BranchStats
import com.darmasr.charity.model.DailyStats
import com.darmasr.charity.model.StaffStats
import kotlinx.coroutines.flow.Flow

/**
 * Sprint 16: Statistics Repository
 *
 * All data comes from Google Sheets (historical data)
 * Supports 7 filters: date, branchId, staffName, mealCount, type, crossBranch, fullCode
 */
interface StatisticsRepository {

    /**
     * Get stats for a specific date from Google Sheets
     *
     * @param date Date in format "ddMMMyyyy" (e.g., "04Feb2026")
     * @param branchId null for all branches, specific ID for one branch
     * @param staffName null for all staff, specific name to filter
     * @param mealCount null for all, specific count to filter (4 means 4+)
     * @param type null for all, "login" for login only, "consumed" for consumed only
     * @param crossBranch null for all, "home" for home branch only, "cross" for cross-branch only
     * @param fullCode null for all, specific fullCode to find user's records
     */
    suspend fun getStatsForDate(
        date: String,
        branchId: String? = null,
        staffName: String? = null,
        mealCount: Int? = null,
        type: String? = null,
        crossBranch: String? = null,
        fullCode: String? = null
    ): DailyStats

    /**
     * Get stats for a date range from Google Sheets
     */
    suspend fun getStatsForDateRange(
        dateFrom: String,
        dateTo: String,
        branchId: String? = null
    ): DailyStats

    /**
     * Get stats for all branches for comparison (Owner only)
     */
    suspend fun getAllBranchStats(date: String): List<BranchStats>

    /**
     * Get staff performance stats from Sheets
     * Returns list of staff with their action counts
     * @param branchId null for all branches
     * @param date specific date or null for today
     */
    suspend fun getStaffStats(branchId: String?, date: String?): List<StaffStats>

    /**
     * Get list of unique staff names for filter dropdown
     */
    suspend fun getAvailableStaffNames(branchId: String?, date: String?): List<String>

    /**
     * Get queue stats (this still comes from Firebase for real-time)
     */
    suspend fun getQueueStats(branchId: String, date: String): DailyStats

    /**
     * Observe queue stats in real-time (Firebase)
     */
    fun observeQueueStats(branchId: String): Flow<DailyStats>

    /**
     * Get guest stats for a date
     */
    suspend fun getGuestStats(branchId: String?, date: String): Pair<Int, Int> // count, meals
}
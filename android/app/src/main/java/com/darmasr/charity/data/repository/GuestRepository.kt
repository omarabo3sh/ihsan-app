package com.darmasr.charity.data.repository

import com.darmasr.charity.model.GuestEntity
import com.darmasr.charity.model.StaffTrackingInfo
import kotlinx.coroutines.flow.Flow

/**
 * Guest Repository Interface
 *
 * Matches the existing GuestRepositoryImpl exactly
 */
interface GuestRepository {

    // ==================== CREATE ====================

    /**
     * Quick serve a guest - add and immediately mark as served
     */
    suspend fun quickServeGuest(
        name: String?,
        mealCount: Int = 1,
        phoneNumber: String? = null,
        trackingInfo: StaffTrackingInfo? = null
    ): Result<GuestEntity>

    // ==================== READ ====================

    /**
     * Get today's guests (one-time fetch)
     */
    suspend fun getTodayGuests(): List<GuestEntity>

    /**
     * Get today's guests for a specific branch
     */
    suspend fun getTodayGuestsByBranch(branchId: String): List<GuestEntity>

    /**
     * Get today's guests as Flow for real-time updates
     */
    fun getTodayGuestsFlow(): Flow<List<GuestEntity>>

    /**
     * Get today's guests for a specific branch as Flow
     */
    fun getTodayGuestsByBranchFlow(branchId: String): Flow<List<GuestEntity>>

    /**
     * Get today's guests by staff
     */
    suspend fun getTodayGuestsByStaff(staffId: String): List<GuestEntity>

    /**
     * Get guest history by phone number
     */
    suspend fun getGuestHistoryByPhone(phoneNumber: String): List<GuestEntity>

    /**
     * Check if phone number is a repeat guest
     */
    suspend fun checkRepeatGuest(phoneNumber: String): RepeatGuestInfo?

    // ==================== STATS ====================

    /**
     * Get today's guest statistics
     */
    suspend fun getTodayGuestStats(): GuestStats

    /**
     * Get today's guest statistics for a specific branch
     */
    suspend fun getTodayGuestStatsByBranch(branchId: String): GuestStats

    // ==================== SYNC ====================

    /**
     * Sync unsynced guests to Google Sheets
     */
    suspend fun syncToSheets(): Result<Int>

    // ==================== DELETE ====================

    /**
     * Delete a guest
     */
    suspend fun deleteGuest(guestId: Int): Result<Unit>
}

/**
 * Information about a repeat guest
 */
data class RepeatGuestInfo(
    val phoneNumber: String,
    val lastVisitName: String,
    val totalVisits: Int,
    val lastVisitDate: String,
    val totalMeals: Int = 0
)

/**
 * Statistics for guest beneficiaries
 */
data class GuestStats(
    val totalGuests: Int = 0,
    val totalMeals: Int = 0,
    val uniquePhones: Int = 0,
    val repeatGuests: Int = 0
)
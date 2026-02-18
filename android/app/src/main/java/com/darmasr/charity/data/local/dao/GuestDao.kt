package com.darmasr.charity.data.local.dao

import androidx.room.*
import com.darmasr.charity.model.GuestEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GuestDao {

    // ==================== INSERT ====================

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(guest: GuestEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(guests: List<GuestEntity>)

    // ==================== QUERIES ====================

    @Query("SELECT * FROM guests WHERE date = :date ORDER BY servedAt DESC")
    fun getGuestsForDateFlow(date: String): Flow<List<GuestEntity>>

    @Query("SELECT * FROM guests WHERE date = :date ORDER BY servedAt DESC")
    suspend fun getGuestsForDate(date: String): List<GuestEntity>

    @Query("SELECT * FROM guests WHERE date = :date AND branchId = :branchId ORDER BY servedAt DESC")
    fun getGuestsForDateAndBranchFlow(date: String, branchId: String): Flow<List<GuestEntity>>

    @Query("SELECT * FROM guests WHERE date = :date AND branchId = :branchId ORDER BY servedAt DESC")
    suspend fun getGuestsForDateAndBranch(date: String, branchId: String): List<GuestEntity>

    @Query("SELECT * FROM guests WHERE date = :date AND staffId = :staffId ORDER BY servedAt DESC")
    suspend fun getGuestsForDateAndStaff(date: String, staffId: String): List<GuestEntity>

    @Query("SELECT * FROM guests WHERE guestId = :guestId")
    suspend fun findByGuestId(guestId: Int): GuestEntity?

    @Query("SELECT * FROM guests WHERE id = :id")
    suspend fun findById(id: Long): GuestEntity?

    @Query("SELECT * FROM guests WHERE phoneNumber = :phone LIMIT 1")
    suspend fun findByPhone(phone: String): GuestEntity?

    @Query("SELECT * FROM guests WHERE phoneNumber = :phone ORDER BY servedAt DESC")
    suspend fun findAllByPhone(phone: String): List<GuestEntity>

    // ==================== UPDATES ====================

    @Query("UPDATE guests SET isSyncedToSheets = 1 WHERE guestId = :guestId")
    suspend fun markAsSynced(guestId: Int)

    @Update
    suspend fun update(guest: GuestEntity)

    // ==================== DELETE ====================

    @Query("DELETE FROM guests WHERE guestId = :guestId")
    suspend fun deleteByGuestId(guestId: Int)

    @Query("DELETE FROM guests WHERE date = :date")
    suspend fun clearDate(date: String)

    @Query("DELETE FROM guests")
    suspend fun clearAll()

    // ==================== STATS ====================

    @Query("SELECT COUNT(*) FROM guests WHERE date = :date")
    suspend fun getTotalGuestsForDate(date: String): Int

    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM guests WHERE date = :date")
    suspend fun getTotalMealsForDate(date: String): Int

    @Query("SELECT COUNT(*) FROM guests WHERE date = :date AND branchId = :branchId")
    suspend fun getTotalGuestsForDateAndBranch(date: String, branchId: String): Int

    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM guests WHERE date = :date AND branchId = :branchId")
    suspend fun getTotalMealsForDateAndBranch(date: String, branchId: String): Int

    @Query("SELECT MIN(guestId) FROM guests WHERE date = :date")
    suspend fun getMinGuestIdForDate(date: String): Int?

    @Query("SELECT * FROM guests WHERE isSyncedToSheets = 0")
    suspend fun getUnsyncedGuests(): List<GuestEntity>

    // Count visits by phone number (for repeat guest detection)
    @Query("SELECT COUNT(*) FROM guests WHERE phoneNumber = :phone")
    suspend fun getVisitCountByPhone(phone: String): Int

    // ==================== SPRINT 11D - Statistics Queries ====================

    /**
     * Get all guests (for statistics)
     */
    @Query("SELECT * FROM guests ORDER BY servedAt DESC")
    suspend fun getAllGuests(): List<GuestEntity>

    /**
     * Get guests by branch (for statistics)
     */
    @Query("SELECT * FROM guests WHERE branchId = :branchId ORDER BY servedAt DESC")
    suspend fun getGuestsByBranch(branchId: String): List<GuestEntity>

    /**
     * Get guests by staff (for statistics)
     */
    @Query("SELECT * FROM guests WHERE staffId = :staffId ORDER BY servedAt DESC")
    suspend fun getGuestsByStaff(staffId: String): List<GuestEntity>

    // ==================== Statistics Aggregations ====================

    /**
     * Count total guests
     */
    @Query("SELECT COUNT(*) FROM guests")
    suspend fun countTotalGuests(): Int

    /**
     * Sum total guest meals
     */
    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM guests")
    suspend fun sumTotalGuestMeals(): Int

    /**
     * Count guests by branch
     */
    @Query("SELECT COUNT(*) FROM guests WHERE branchId = :branchId")
    suspend fun countGuestsForBranch(branchId: String): Int

    /**
     * Sum guest meals by branch
     */
    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM guests WHERE branchId = :branchId")
    suspend fun sumGuestMealsForBranch(branchId: String): Int

    /**
     * Get staff guest counts
     */
    @Query("""
        SELECT staffId, staffName, COUNT(*) as guestCount, COALESCE(SUM(mealCount), 0) as totalMeals
        FROM guests 
        WHERE staffId IS NOT NULL
        GROUP BY staffId
    """)
    suspend fun getStaffGuestCounts(): List<StaffGuestCountResult>
}

/**
 * Result class for staff guest count queries
 */
data class StaffGuestCountResult(
    val staffId: String?,
    val staffName: String?,
    val guestCount: Int,
    val totalMeals: Int
)
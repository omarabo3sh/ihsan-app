package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.GuestDao
import com.darmasr.charity.data.repository.AttendanceSyncRepository
import com.darmasr.charity.data.repository.GuestRepository
import com.darmasr.charity.data.repository.GuestStats
import com.darmasr.charity.data.repository.RepeatGuestInfo
import com.darmasr.charity.model.GuestEntity
import com.darmasr.charity.model.StaffTrackingInfo
import com.darmasr.charity.util.time
import com.darmasr.charity.util.todayDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GuestRepositoryImpl @Inject constructor(
    private val guestDao: GuestDao,
    private val attendanceSyncRepository: AttendanceSyncRepository,
    private val sharedPreferencesHandler: SharedPreferencesHandler
) : GuestRepository {

    companion object {
        private const val TAG = "GuestRepository"
        private const val GUEST_ID_START = -1
        private const val GUEST_NAME_PREFIX = "[ضيف]"
    }

    private val syncScope = CoroutineScope(Dispatchers.IO)

    // ==================== Quick Serve ====================

    override suspend fun quickServeGuest(
        name: String?,
        mealCount: Int,
        phoneNumber: String?,
        trackingInfo: StaffTrackingInfo?
    ): Result<GuestEntity> {
        return try {
            val date = todayDate()
            val currentTime = time()

            // Check for duplicate phone if provided
            if (!phoneNumber.isNullOrBlank()) {
                val existingToday = guestDao.getGuestsForDate(date)
                    .find { it.phoneNumber == phoneNumber }
                if (existingToday != null) {
                    return Result.failure(Exception("هذا الرقم تم تسجيله اليوم بالفعل - Phone already registered today"))
                }
            }

            // Generate guest ID
            val guestId = generateNextGuestId(date)

            // Generate name if empty
            val guestName = if (name.isNullOrBlank()) {
                "$GUEST_NAME_PREFIX ضيف#${(-guestId)}"
            } else {
                "$GUEST_NAME_PREFIX $name"
            }

            Log.d(TAG, "Quick serving guest: $guestName with ID $guestId, meals: $mealCount")

            val guest = GuestEntity(
                guestId = guestId,
                name = guestName,
                mealCount = mealCount,
                phoneNumber = phoneNumber?.takeIf { it.isNotBlank() },
                date = date,
                servedAt = currentTime,
                staffId = trackingInfo?.staffId,
                staffName = trackingInfo?.staffName,
                branchId = trackingInfo?.branchId,
                branchName = trackingInfo?.branchName,
                isSyncedToSheets = false
            )

            val id = guestDao.insert(guest)

            // Update consumption count
            sharedPreferencesHandler.updateConsumptionBeneficiariesCounts(mealCount)

            // Sync to Google Sheets asynchronously
            syncGuestToSheetsAsync(guest)

            Log.d(TAG, "Guest quick-served with ID $guestId, DB id: $id")

            Result.success(guest.copy(id = id))

        } catch (e: Exception) {
            Log.e(TAG, "Error quick-serving guest", e)
            Result.failure(e)
        }
    }

    // ==================== Repeat Guest Check ====================

    override suspend fun checkRepeatGuest(phoneNumber: String): RepeatGuestInfo? {
        return try {
            if (phoneNumber.isBlank()) return null

            val visits = guestDao.findAllByPhone(phoneNumber)
            if (visits.isEmpty()) return null

            val lastVisit = visits.first()

            RepeatGuestInfo(
                phoneNumber = phoneNumber,
                lastVisitName = lastVisit.name.removePrefix("$GUEST_NAME_PREFIX "),
                totalVisits = visits.size,
                lastVisitDate = lastVisit.date
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error checking repeat guest", e)
            null
        }
    }

    // ==================== Queries ====================

    override fun getTodayGuestsFlow(): Flow<List<GuestEntity>> {
        return guestDao.getGuestsForDateFlow(todayDate())
    }

    override suspend fun getTodayGuests(): List<GuestEntity> {
        return guestDao.getGuestsForDate(todayDate())
    }

    override suspend fun getTodayGuestsByBranch(branchId: String): List<GuestEntity> {
        return guestDao.getGuestsForDateAndBranch(todayDate(), branchId)
    }

    override fun getTodayGuestsByBranchFlow(branchId: String): Flow<List<GuestEntity>> {
        return guestDao.getGuestsForDateAndBranchFlow(todayDate(), branchId)
    }

    override suspend fun getTodayGuestsByStaff(staffId: String): List<GuestEntity> {
        return guestDao.getGuestsForDateAndStaff(todayDate(), staffId)
    }

    override suspend fun getGuestHistoryByPhone(phoneNumber: String): List<GuestEntity> {
        return guestDao.findAllByPhone(phoneNumber)
    }

    // ==================== Stats ====================

    override suspend fun getTodayGuestStats(): GuestStats {
        val date = todayDate()
        val total = guestDao.getTotalGuestsForDate(date)
        val meals = guestDao.getTotalMealsForDate(date)

        return GuestStats(
            totalGuests = total,
            totalMeals = meals
        )
    }

    override suspend fun getTodayGuestStatsByBranch(branchId: String): GuestStats {
        val date = todayDate()
        val total = guestDao.getTotalGuestsForDateAndBranch(date, branchId)
        val meals = guestDao.getTotalMealsForDateAndBranch(date, branchId)

        return GuestStats(
            totalGuests = total,
            totalMeals = meals
        )
    }

    // ==================== Sync ====================

    override suspend fun syncToSheets(): Result<Int> {
        return try {
            val unsyncedGuests = guestDao.getUnsyncedGuests()
            var syncedCount = 0

            for (guest in unsyncedGuests) {
                try {
                    syncGuestToSheets(guest)
                    guestDao.markAsSynced(guest.guestId)
                    syncedCount++
                } catch (e: Exception) {
                    Log.e(TAG, "Error syncing guest ${guest.guestId}", e)
                }
            }

            Log.d(TAG, "Synced $syncedCount guests to sheets")
            Result.success(syncedCount)

        } catch (e: Exception) {
            Log.e(TAG, "Error syncing guests to sheets", e)
            Result.failure(e)
        }
    }

    // ==================== Delete ====================

    override suspend fun deleteGuest(guestId: Int): Result<Unit> {
        return try {
            val guest = guestDao.findByGuestId(guestId)
            if (guest == null) {
                return Result.failure(Exception("Guest not found"))
            }

            if (guest.isSyncedToSheets) {
                return Result.failure(Exception("Cannot delete synced guest"))
            }

            guestDao.deleteByGuestId(guestId)
            Log.d(TAG, "Deleted guest $guestId")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "Error deleting guest $guestId", e)
            Result.failure(e)
        }
    }

    // ==================== Private Helpers ====================

    private suspend fun generateNextGuestId(date: String): Int {
        val minId = guestDao.getMinGuestIdForDate(date) ?: 0
        return if (minId >= 0) GUEST_ID_START else minId - 1
    }

    private fun syncGuestToSheetsAsync(guest: GuestEntity) {
        syncScope.launch {
            try {
                syncGuestToSheets(guest)
                guestDao.markAsSynced(guest.guestId)
            } catch (e: Exception) {
                Log.e(TAG, "Async sync failed for guest ${guest.guestId}", e)
            }
        }
    }

    private suspend fun syncGuestToSheets(guest: GuestEntity) {
        try {
            Log.d(TAG, "Syncing guest ${guest.guestId} to sheets...")

            val response = attendanceSyncRepository.consumeUserToSheets(
                userId = guest.guestId,
                userName = guest.name,
                mealCount = guest.mealCount,
                collectedById = guest.guestId,
                collectedByName = "Self (Guest)",
                staffId = guest.staffId,
                staffName = guest.staffName,
                branchId = guest.branchId,
                branchName = guest.branchName
            )

            if (response.success) {
                Log.d(TAG, "Guest ${guest.guestId} synced to sheets successfully")
            } else {
                Log.e(TAG, "Guest sync failed: ${response.error}")
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error syncing guest ${guest.guestId} to sheets", e)
            throw e
        }
    }
}
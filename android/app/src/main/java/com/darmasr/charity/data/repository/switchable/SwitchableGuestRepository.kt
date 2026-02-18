package com.darmasr.charity.data.repository.switchable

import android.util.Log
import com.darmasr.charity.data.local.dao.GuestDao
import com.darmasr.charity.data.repository.GuestRepository
import com.darmasr.charity.data.repository.GuestStats
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.data.repository.RepeatGuestInfo
import com.darmasr.charity.model.GuestEntity
import com.darmasr.charity.model.StaffTrackingInfo
import com.darmasr.charity.model.GetGuestPhonesResponse
import com.darmasr.charity.model.PromoteGuestResponse
import com.darmasr.charity.util.time
import com.darmasr.charity.util.todayDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Guest Repository — Room (instant) + Sheets (cross-device)
 *
 * FIXED: promoteGuest() now accepts pre-generated fullCode from Android
 * instead of letting Apps Script generate a random code.
 */
@Singleton
class SwitchableGuestRepository @Inject constructor(
    private val guestDao: GuestDao,
    private val remoteDataSource: RemoteDataSource
) : GuestRepository {

    companion object {
        private const val TAG = "GuestRepo"
        private const val GUEST_ID_START = -1
        private const val GUEST_NAME_PREFIX = "[ضيف]"
    }

    // ==================== CREATE ====================

    override suspend fun quickServeGuest(
        name: String?,
        mealCount: Int,
        phoneNumber: String?,
        trackingInfo: StaffTrackingInfo?
    ): Result<GuestEntity> {
        return withContext(Dispatchers.IO) {
            try {
                val date = todayDate()
                val currentTime = time()

                // Check for duplicate phone TODAY (Room — instant)
                if (!phoneNumber.isNullOrBlank()) {
                    val existingToday = guestDao.getGuestsForDate(date)
                        .find { it.phoneNumber == phoneNumber }
                    if (existingToday != null) {
                        return@withContext Result.failure(
                            Exception("هذا الرقم تم تسجيله اليوم بالفعل - Phone already registered today")
                        )
                    }
                }

                // Generate negative guest ID
                val guestId = generateNextGuestId(date)

                // Generate name
                val guestName = if (name.isNullOrBlank()) {
                    "$GUEST_NAME_PREFIX ضيف#${(-guestId)}"
                } else {
                    "$GUEST_NAME_PREFIX $name"
                }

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

                // 1. Save to Room (INSTANT — UI updates immediately via Flow)
                guestDao.insert(guest)
                Log.d(TAG, "✅ Guest saved to Room: #$guestId $guestName ($mealCount meals)")

                // 2. Write to Sheets (BACKGROUND — shared across all devices)
                try {
                    val sheetsResult = remoteDataSource.addGuest(
                        name = guestName,
                        mealCount = mealCount,
                        phone = phoneNumber,
                        staffId = trackingInfo?.staffId,
                        staffName = trackingInfo?.staffName,
                        branchId = trackingInfo?.branchId,
                        branchName = trackingInfo?.branchName,
                        servedTime = currentTime
                    )
                    if (sheetsResult.success) {
                        guestDao.markAsSynced(guestId)
                        Log.d(TAG, "✅ Guest synced to Sheets: #$guestId")
                    } else {
                        Log.w(TAG, "⚠️ Sheets write failed: ${sheetsResult.error}")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "⚠️ Sheets write error (Room has it, will retry): ${e.message}")
                }

                Result.success(guest)
            } catch (e: Exception) {
                Log.e(TAG, "Error serving guest", e)
                Result.failure(e)
            }
        }
    }

    private suspend fun generateNextGuestId(date: String): Int {
        return try {
            val todayGuests = guestDao.getGuestsForDate(date)
            if (todayGuests.isEmpty()) {
                GUEST_ID_START
            } else {
                val minId = todayGuests.minOfOrNull { it.guestId } ?: 0
                if (minId >= 0) GUEST_ID_START else minId - 1
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error generating guest ID", e)
            -(System.currentTimeMillis() % 1000000).toInt()
        }
    }

    // ==================== READ ====================

    override suspend fun getTodayGuests(): List<GuestEntity> {
        return guestDao.getGuestsForDate(todayDate())
    }

    override suspend fun getTodayGuestsByBranch(branchId: String): List<GuestEntity> {
        return guestDao.getGuestsForDateAndBranch(todayDate(), branchId)
    }

    override fun getTodayGuestsFlow(): Flow<List<GuestEntity>> {
        return guestDao.getGuestsForDateFlow(todayDate())
    }

    override fun getTodayGuestsByBranchFlow(branchId: String): Flow<List<GuestEntity>> {
        return guestDao.getGuestsForDateAndBranchFlow(todayDate(), branchId)
    }

    override suspend fun getTodayGuestsByStaff(staffId: String): List<GuestEntity> {
        return guestDao.getGuestsForDateAndStaff(todayDate(), staffId)
    }

    override suspend fun getGuestHistoryByPhone(phoneNumber: String): List<GuestEntity> {
        if (phoneNumber.isBlank()) return emptyList()
        return guestDao.findAllByPhone(phoneNumber)
    }

    /**
     * Check repeat guest — Sheets first (cross-device), Room fallback
     */
    override suspend fun checkRepeatGuest(phoneNumber: String): RepeatGuestInfo? {
        if (phoneNumber.isBlank()) return null

        return withContext(Dispatchers.IO) {
            // 1. Check Sheets (cross-device history)
            try {
                val result = remoteDataSource.checkGuestPhone(phoneNumber)
                if (result.success && result.found) {
                    Log.d(TAG, "📱 Repeat guest found in Sheets: ${result.name}, visits=${result.totalVisits}")
                    return@withContext RepeatGuestInfo(
                        phoneNumber = phoneNumber,
                        lastVisitName = result.name ?: "",
                        totalVisits = result.totalVisits ?: 0,
                        lastVisitDate = result.lastDate ?: "",
                        totalMeals = result.totalMeals ?: 0
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Sheets phone check failed, falling back to Room: ${e.message}")
            }

            // 2. Fallback: Room (local only)
            try {
                val history = guestDao.findAllByPhone(phoneNumber)
                if (history.isEmpty()) return@withContext null

                val lastVisit = history.maxByOrNull { it.servedAt }
                RepeatGuestInfo(
                    phoneNumber = phoneNumber,
                    lastVisitName = lastVisit?.name ?: "",
                    totalVisits = history.size,
                    lastVisitDate = lastVisit?.date ?: "",
                    totalMeals = history.sumOf { it.mealCount }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error checking repeat guest from Room", e)
                null
            }
        }
    }

    // ==================== STATS ====================

    override suspend fun getTodayGuestStats(): GuestStats {
        return withContext(Dispatchers.IO) {
            try {
                val date = todayDate()
                GuestStats(
                    totalGuests = guestDao.getTotalGuestsForDate(date),
                    totalMeals = guestDao.getTotalMealsForDate(date)
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error getting guest stats", e)
                GuestStats()
            }
        }
    }

    override suspend fun getTodayGuestStatsByBranch(branchId: String): GuestStats {
        return withContext(Dispatchers.IO) {
            try {
                val date = todayDate()
                GuestStats(
                    totalGuests = guestDao.getTotalGuestsForDateAndBranch(date, branchId),
                    totalMeals = guestDao.getTotalMealsForDateAndBranch(date, branchId)
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error getting branch guest stats", e)
                GuestStats()
            }
        }
    }

    /**
     * Get guest stats from Sheets (cross-device, all branches)
     */
    suspend fun getTodayGuestStatsFromSheets(branchId: String? = null): GuestStats {
        return withContext(Dispatchers.IO) {
            try {
                val result = remoteDataSource.getTodayGuests(branchId = branchId)
                if (result.success) {
                    GuestStats(
                        totalGuests = result.count ?: 0,
                        totalMeals = result.totalMeals ?: 0
                    )
                } else {
                    getTodayGuestStats()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Sheets guest stats error, fallback to Room: ${e.message}")
                getTodayGuestStats()
            }
        }
    }

    // ==================== SYNC ====================

    override suspend fun syncToSheets(): Result<Int> {
        return withContext(Dispatchers.IO) {
            try {
                val unsynced = guestDao.getUnsyncedGuests()
                if (unsynced.isEmpty()) return@withContext Result.success(0)

                var syncedCount = 0
                for (guest in unsynced) {
                    try {
                        val result = remoteDataSource.addGuest(
                            name = guest.name,
                            mealCount = guest.mealCount,
                            phone = guest.phoneNumber,
                            staffId = guest.staffId,
                            staffName = guest.staffName,
                            branchId = guest.branchId,
                            branchName = guest.branchName,
                            servedTime = guest.servedAt
                        )
                        if (result.success) {
                            guestDao.markAsSynced(guest.guestId)
                            syncedCount++
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to sync guest ${guest.guestId}: ${e.message}")
                    }
                }

                Log.d(TAG, "✅ Synced $syncedCount/${unsynced.size} guests to Sheets")
                Result.success(syncedCount)
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing guests", e)
                Result.failure(e)
            }
        }
    }

    // ==================== DELETE ====================

    override suspend fun deleteGuest(guestId: Int): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                guestDao.deleteByGuestId(guestId)
                Log.d(TAG, "✅ Guest deleted: $guestId")
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "Error deleting guest", e)
                Result.failure(e)
            }
        }
    }

    // ==================== GUEST PHONES (Sheets) ====================

    suspend fun getGuestPhoneRecords(branchId: String? = null): GetGuestPhonesResponse {
        return withContext(Dispatchers.IO) {
            try {
                remoteDataSource.getGuestPhones(branchId = branchId)
            } catch (e: Exception) {
                Log.e(TAG, "Error getting guest phones", e)
                GetGuestPhonesResponse(success = false, error = e.message)
            }
        }
    }

    /**
     * FIXED: Now accepts pre-generated fullCode from Android
     */
    suspend fun promoteGuest(
        phone: String,
        name: String?,
        mealCount: Int = 1,
        fullCode: String,
        branchPrefix: String,
        branchId: String,
        branchName: String,
        staffId: String?,
        staffName: String?
    ): PromoteGuestResponse {
        return withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "🎉 Promoting guest $phone to beneficiary (fullCode=$fullCode)")
                remoteDataSource.promoteGuest(
                    phone = phone,
                    name = name,
                    mealCount = mealCount,
                    fullCode = fullCode,
                    branchPrefix = branchPrefix,
                    branchId = branchId,
                    branchName = branchName,
                    staffId = staffId,
                    staffName = staffName
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error promoting guest", e)
                PromoteGuestResponse(success = false, error = e.message)
            }
        }
    }

    // ==================== LEGACY (no-ops) ====================

    @Deprecated("Firestore removed. Returns 0.")
    suspend fun syncTodayGuestsToRoom(): Int = 0

    @Deprecated("Firestore removed. Returns 0.")
    suspend fun syncAllGuestsToRoom(): Int = 0

    @Deprecated("Firestore removed. Returns 0.")
    suspend fun syncGuestsForDatesToRoom(dates: List<String>): Int = 0
}
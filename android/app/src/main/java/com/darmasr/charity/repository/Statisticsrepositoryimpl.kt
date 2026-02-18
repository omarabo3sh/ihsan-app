package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.dao.GuestDao
import com.darmasr.charity.data.remote.RemoteConnectionAPI
import com.darmasr.charity.data.repository.StatisticsRepository
import com.darmasr.charity.model.BranchStats
import com.darmasr.charity.model.DailyStats
import com.darmasr.charity.model.StaffStats
import com.darmasr.charity.util.todayDate
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sprint 16: Statistics Repository Implementation
 *
 * All historical data comes from Google Sheets (via RemoteConnectionAPI)
 * Queue data comes from Firebase (real-time)
 * Supports 7 filters: date, branchId, staffName, mealCount, type, crossBranch, fullCode
 */
@Singleton
class StatisticsRepositoryImpl @Inject constructor(
    private val remoteConnectionAPI: RemoteConnectionAPI,
    private val firebaseDatabase: FirebaseDatabase,
    private val guestDao: GuestDao
) : StatisticsRepository {

    companion object {
        private const val TAG = "StatisticsRepo"
    }

    // ==================== STATS FROM GOOGLE SHEETS ====================

    override suspend fun getStatsForDate(
        date: String,
        branchId: String?,
        staffName: String?,
        mealCount: Int?,
        type: String?,
        crossBranch: String?,
        fullCode: String?
    ): DailyStats {
        Log.d(TAG, "Getting stats from Sheets: date=$date, branch=${branchId ?: "ALL"}, staff=${staffName ?: "ALL"}, meals=${mealCount ?: "ALL"}, type=${type ?: "ALL"}, crossBranch=${crossBranch ?: "ALL"}, fullCode=${fullCode ?: "NONE"}")

        return try {
            val response = remoteConnectionAPI.getStatisticsForDate(
                date = date,
                branchId = branchId,
                staffName = staffName,
                mealCount = mealCount,
                type = type,
                crossBranch = crossBranch,
                fullCode = fullCode
            )

            if (response.isSuccessful && response.body() != null) {
                val data = response.body()!!
                if (data.success) {
                    // Guest stats from Sheets may be 0 because guests are in Firestore, not Sheets
                    // Supplement with Room DB guest data (synced from Firestore)
                    val roomGuestCount: Int
                    val roomGuestMeals: Int
                    if (branchId != null) {
                        roomGuestCount = guestDao.getTotalGuestsForDateAndBranch(date, branchId)
                        roomGuestMeals = guestDao.getTotalMealsForDateAndBranch(date, branchId)
                    } else {
                        roomGuestCount = guestDao.getTotalGuestsForDate(date)
                        roomGuestMeals = guestDao.getTotalMealsForDate(date)
                    }
                    // Use whichever is higher (Room or Sheets) to handle partial sync
                    val finalGuestCount = maxOf(data.guestCount ?: 0, roomGuestCount)
                    val finalGuestMeals = maxOf(data.guestMeals ?: 0, roomGuestMeals)
                    Log.d(TAG, "📊 Guest stats: sheets=${data.guestCount}/${data.guestMeals}, room=$roomGuestCount/$roomGuestMeals, final=$finalGuestCount/$finalGuestMeals")

                    DailyStats(
                        date = date,
                        branchId = branchId,
                        branchName = data.branchName,
                        loggedInMembers = data.loginCount ?: 0,
                        loggedInMeals = data.loginMeals ?: 0,
                        consumedMembers = data.consumedCount ?: 0,
                        consumedMeals = data.consumedMeals ?: 0,
                        guestCount = finalGuestCount,
                        guestMeals = finalGuestMeals,
                        groupsServed = data.groupCount ?: 0,
                        groupMeals = data.groupMeals ?: 0,
                        homeBranchCount = data.homeBranchCount ?: 0,
                        crossBranchCount = data.crossBranchCount ?: 0,
                        matchedRecords = data.matchedRecords
                    )
                } else {
                    Log.e(TAG, "API returned success=false: ${data.error}")
                    DailyStats(date = date, branchId = branchId)
                }
            } else {
                Log.e(TAG, "Failed to get stats: ${response.errorBody()?.string()}")
                DailyStats(date = date, branchId = branchId)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting stats from Sheets", e)
            DailyStats(date = date, branchId = branchId)
        }
    }

    override suspend fun getStatsForDateRange(
        dateFrom: String,
        dateTo: String,
        branchId: String?
    ): DailyStats {
        Log.d(TAG, "Getting stats for range: $dateFrom to $dateTo")

        return try {
            val response = remoteConnectionAPI.getStatisticsForDateRange(
                dateFrom = dateFrom,
                dateTo = dateTo,
                branchId = branchId
            )

            if (response.isSuccessful && response.body() != null) {
                val data = response.body()!!
                // For date ranges, Room guest data may not cover all dates
                // Still supplement to avoid showing 0 when data exists
                val roomGuestCount: Int
                val roomGuestMeals: Int
                if (branchId != null) {
                    roomGuestCount = guestDao.countGuestsForBranch(branchId)
                    roomGuestMeals = guestDao.sumGuestMealsForBranch(branchId)
                } else {
                    roomGuestCount = guestDao.countTotalGuests()
                    roomGuestMeals = guestDao.sumTotalGuestMeals()
                }
                val finalGuestCount = maxOf(data.guestCount ?: 0, roomGuestCount)
                val finalGuestMeals = maxOf(data.guestMeals ?: 0, roomGuestMeals)

                DailyStats(
                    date = "$dateFrom-$dateTo",
                    branchId = branchId,
                    loggedInMembers = data.loginCount ?: 0,
                    loggedInMeals = data.loginMeals ?: 0,
                    consumedMembers = data.consumedCount ?: 0,
                    consumedMeals = data.consumedMeals ?: 0,
                    guestCount = finalGuestCount,
                    guestMeals = finalGuestMeals
                )
            } else {
                DailyStats(date = dateFrom, branchId = branchId)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting date range stats", e)
            DailyStats(date = dateFrom, branchId = branchId)
        }
    }

    // ==================== BRANCH COMPARISON ====================

    override suspend fun getAllBranchStats(date: String): List<BranchStats> {
        Log.d(TAG, "Getting all branch stats for: $date")

        return try {
            val response = remoteConnectionAPI.getBranchComparison(date)

            if (response.isSuccessful && response.body() != null) {
                val data = response.body()!!
                if (data.success && data.branches != null) {
                    data.branches.map { branch ->
                        BranchStats(
                            branchId = branch.branchId ?: "",
                            branchName = branch.branchName ?: "",
                            branchNameAr = branch.branchNameAr ?: "",
                            stats = DailyStats(
                                date = date,
                                branchId = branch.branchId,
                                branchName = branch.branchName,
                                loggedInMembers = branch.loginCount ?: 0,
                                loggedInMeals = branch.loginMeals ?: 0,
                                consumedMembers = branch.consumedCount ?: 0,
                                consumedMeals = branch.consumedMeals ?: 0,
                                guestCount = branch.guestCount ?: 0,
                                guestMeals = branch.guestMeals ?: 0
                            )
                        )
                    }
                } else {
                    Log.e(TAG, "Branch comparison failed: ${data.error}")
                    emptyList()
                }
            } else {
                Log.e(TAG, "Failed to get branch comparison: ${response.errorBody()?.string()}")
                emptyList()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting branch comparison", e)
            emptyList()
        }
    }

    // ==================== STAFF STATS (BY NAME) ====================

    override suspend fun getStaffStats(branchId: String?, date: String?): List<StaffStats> {
        val targetDate = date ?: todayDate()
        Log.d(TAG, "Getting staff stats: branch=${branchId ?: "ALL"}, date=$targetDate")

        return try {
            val response = remoteConnectionAPI.getStaffPerformance(
                date = targetDate,
                branchId = branchId
            )

            if (response.isSuccessful && response.body() != null) {
                val data = response.body()!!
                if (data.success && data.staff != null) {
                    data.staff.map { staff ->
                        StaffStats(
                            staffId = staff.staffId ?: "",
                            staffName = staff.staffName ?: "Unknown",
                            branchId = staff.branchId ?: "",
                            branchName = staff.branchName ?: "",
                            loginCount = staff.loginCount ?: 0,
                            consumeCount = staff.consumeCount ?: 0,
                            guestCount = staff.guestCount ?: 0,
                            date = targetDate
                        )
                    }.sortedByDescending { it.totalActions }
                } else {
                    emptyList()
                }
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting staff stats", e)
            emptyList()
        }
    }

    override suspend fun getAvailableStaffNames(branchId: String?, date: String?): List<String> {
        val targetDate = date ?: todayDate()
        Log.d(TAG, "Getting available staff names for filter")

        return try {
            val response = remoteConnectionAPI.getStaffPerformance(
                date = targetDate,
                branchId = branchId
            )

            if (response.isSuccessful && response.body() != null) {
                val data = response.body()!!
                if (data.success && data.staff != null) {
                    data.staff
                        .mapNotNull { it.staffName }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()
                } else {
                    emptyList()
                }
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting staff names", e)
            emptyList()
        }
    }

    // ==================== QUEUE STATS (Firebase - Real-time) ====================

    override suspend fun getQueueStats(branchId: String, date: String): DailyStats {
        Log.d(TAG, "Getting queue stats from Firebase: branch=$branchId, date=$date")

        return try {
            val snapshot = firebaseDatabase.reference
                .child("queues")
                .child(branchId)
                .child(date)
                .child("items")
                .get()
                .await()

            var waiting = 0
            var served = 0
            var absent = 0

            for (child in snapshot.children) {
                when (child.child("status").getValue(String::class.java)?.uppercase()) {
                    "WAITING" -> waiting++
                    "SERVED" -> served++
                    "ABSENT" -> absent++
                }
            }

            DailyStats(
                date = date,
                branchId = branchId,
                queueWaiting = waiting,
                queueServed = served,
                queueAbsent = absent
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error getting queue stats", e)
            DailyStats(date = date, branchId = branchId)
        }
    }

    override fun observeQueueStats(branchId: String): Flow<DailyStats> = callbackFlow {
        val today = todayDate()
        val queueRef = firebaseDatabase.reference
            .child("queues")
            .child(branchId)
            .child(today)
            .child("items")

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                var waiting = 0
                var served = 0
                var absent = 0

                for (child in snapshot.children) {
                    when (child.child("status").getValue(String::class.java)?.uppercase()) {
                        "WAITING" -> waiting++
                        "SERVED" -> served++
                        "ABSENT" -> absent++
                    }
                }

                trySend(DailyStats(
                    date = today,
                    branchId = branchId,
                    queueWaiting = waiting,
                    queueServed = served,
                    queueAbsent = absent
                ))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Queue observer cancelled: ${error.message}")
            }
        }

        queueRef.addValueEventListener(listener)

        awaitClose {
            queueRef.removeEventListener(listener)
        }
    }

    // ==================== GUEST STATS ====================

    override suspend fun getGuestStats(branchId: String?, date: String): Pair<Int, Int> {
        Log.d(TAG, "Getting guest stats: branch=${branchId ?: "ALL"}, date=$date")

        return try {
            // Primary: Read from Room DB (synced from Firestore)
            val roomCount: Int
            val roomMeals: Int
            if (branchId != null) {
                roomCount = guestDao.getTotalGuestsForDateAndBranch(date, branchId)
                roomMeals = guestDao.getTotalMealsForDateAndBranch(date, branchId)
            } else {
                roomCount = guestDao.getTotalGuestsForDate(date)
                roomMeals = guestDao.getTotalMealsForDate(date)
            }

            if (roomCount > 0) {
                Log.d(TAG, "📊 Guest stats from Room: count=$roomCount, meals=$roomMeals")
                return Pair(roomCount, roomMeals)
            }

            // Fallback: Try Sheets API
            val response = remoteConnectionAPI.getGuestStats(
                date = date,
                branchId = branchId
            )

            if (response.isSuccessful && response.body() != null) {
                val data = response.body()!!
                Pair(data.guestCount ?: 0, data.guestMeals ?: 0)
            } else {
                Pair(0, 0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting guest stats", e)
            Pair(0, 0)
        }
    }
}
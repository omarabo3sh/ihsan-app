package com.darmasr.charity.data.firebase.repository

import android.util.Log
import com.darmasr.charity.data.firebase.FirestoreConstants
import com.darmasr.charity.data.firebase.models.FirestoreAttendance
import com.darmasr.charity.data.repository.AttendanceRepository
import com.darmasr.charity.data.repository.AttendanceStats
import com.darmasr.charity.model.StaffTrackingInfo
import com.darmasr.charity.util.todayDate
import com.darmasr.charity.util.time
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firebase Firestore implementation of AttendanceRepository
 *
 * SPRINT 15-17 FIX: All document IDs now use fullCode instead of odooId
 * to prevent cross-branch collisions (e.g., DMQ261181 vs SECC261181)
 */
@Singleton
class FirebaseAttendanceRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) : AttendanceRepository {

    companion object {
        private const val TAG = "FirebaseAttendanceRepo"
    }

    private val attendanceCollection = firestore.collection(FirestoreConstants.Collections.ATTENDANCE)

    // ==================== CREATE ====================

    /**
     * Record attendance using fullCode
     * SPRINT 15-17 FIX: Uses fullCode for document ID
     */
    override suspend fun recordAttendance(
        odooId: Int,
        odooName: String,
        mealCount: Int,
        trackingInfo: StaffTrackingInfo?,
        fullCode: String  // SPRINT 15-17: Added fullCode parameter
    ): Result<Unit> {
        return try {
            // Validate fullCode
            if (fullCode.isBlank()) {
                return Result.failure(Exception("fullCode is required for attendance"))
            }

            val date = todayDate()
            val currentTime = time()
            val docId = FirestoreConstants.attendanceDocId(date, fullCode)

            // Check if already logged in
            val existing = attendanceCollection.document(docId).get().await()
            if (existing.exists()) {
                return Result.failure(Exception("تم تسجيل الحضور مسبقاً - Already logged in today"))
            }

            val attendance = FirestoreAttendance(
                documentId = docId,
                odooId = odooId,
                odooName = odooName,
                fullCode = fullCode,  // SPRINT 15-17: Store fullCode
                date = date,
                loginTime = currentTime,
                mealCount = mealCount,
                staffId = trackingInfo?.staffId,
                staffName = trackingInfo?.staffName,
                branchId = trackingInfo?.branchId,
                branchName = trackingInfo?.branchName,
                status = FirestoreConstants.AttendanceStatus.WAITING,
                isSyncedToSheets = false
            )

            attendanceCollection.document(docId).set(attendance).await()

            Log.d(TAG, "Attendance recorded: $docId (fullCode=$fullCode)")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "Error recording attendance", e)
            Result.failure(e)
        }
    }

    // ==================== READ ====================

    /**
     * Check if user has logged in today by fullCode
     * SPRINT 15-17 FIX: Uses fullCode for lookup
     */
    override suspend fun hasLoggedInToday(fullCode: String): Boolean {
        return try {
            if (fullCode.isBlank()) {
                Log.w(TAG, "hasLoggedInToday called with empty fullCode")
                return false
            }

            val date = todayDate()
            val docId = FirestoreConstants.attendanceDocId(date, fullCode)
            val doc = attendanceCollection.document(docId).get().await()
            doc.exists()
        } catch (e: Exception) {
            Log.e(TAG, "Error checking login for $fullCode", e)
            false
        }
    }

    /**
     * @deprecated Use hasLoggedInToday(fullCode) instead
     */
    @Deprecated("Use hasLoggedInToday(fullCode) instead")
    override suspend fun hasLoggedInTodayByOdooId(odooId: Int): Boolean {
        Log.w(TAG, "hasLoggedInTodayByOdooId is deprecated - may cause cross-branch collision")
        return try {
            val date = todayDate()
            @Suppress("DEPRECATION")
            val docId = FirestoreConstants.attendanceDocIdLegacy(date, odooId)
            val doc = attendanceCollection.document(docId).get().await()
            doc.exists()
        } catch (e: Exception) {
            Log.e(TAG, "Error checking login", e)
            false
        }
    }

    /**
     * Get today's attendance by fullCode
     * SPRINT 15-17 FIX: Uses fullCode for lookup
     */
    override suspend fun getTodayAttendance(fullCode: String): FirestoreAttendance? {
        return try {
            if (fullCode.isBlank()) {
                Log.w(TAG, "getTodayAttendance called with empty fullCode")
                return null
            }

            val date = todayDate()
            val docId = FirestoreConstants.attendanceDocId(date, fullCode)
            val doc = attendanceCollection.document(docId).get().await()

            if (doc.exists()) {
                doc.toObject(FirestoreAttendance::class.java)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting attendance for $fullCode", e)
            null
        }
    }

    override suspend fun getTodayAttendances(): List<FirestoreAttendance> {
        return try {
            val date = todayDate()
            val snapshot = attendanceCollection
                .whereEqualTo(FirestoreConstants.AttendanceFields.DATE, date)
                .orderBy(FirestoreConstants.AttendanceFields.LOGIN_TIME, Query.Direction.DESCENDING)
                .get()
                .await()

            snapshot.toObjects(FirestoreAttendance::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting today's attendances", e)
            emptyList()
        }
    }

    override suspend fun getTodayAttendancesByBranch(branchId: String): List<FirestoreAttendance> {
        return try {
            val date = todayDate()
            val snapshot = attendanceCollection
                .whereEqualTo(FirestoreConstants.AttendanceFields.DATE, date)
                .whereEqualTo(FirestoreConstants.AttendanceFields.BRANCH_ID, branchId)
                .orderBy(FirestoreConstants.AttendanceFields.LOGIN_TIME, Query.Direction.DESCENDING)
                .get()
                .await()

            snapshot.toObjects(FirestoreAttendance::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting attendances by branch", e)
            emptyList()
        }
    }

    override fun getTodayAttendancesFlow(): Flow<List<FirestoreAttendance>> = callbackFlow {
        val date = todayDate()
        val listener = attendanceCollection
            .whereEqualTo(FirestoreConstants.AttendanceFields.DATE, date)
            .orderBy(FirestoreConstants.AttendanceFields.LOGIN_TIME, Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error listening to attendances", error)
                    return@addSnapshotListener
                }

                val attendances = snapshot?.toObjects(FirestoreAttendance::class.java)
                    ?: emptyList()

                trySend(attendances)
            }

        awaitClose { listener.remove() }
    }

    override fun getTodayAttendancesByBranchFlow(branchId: String): Flow<List<FirestoreAttendance>> = callbackFlow {
        val date = todayDate()
        val listener = attendanceCollection
            .whereEqualTo(FirestoreConstants.AttendanceFields.DATE, date)
            .whereEqualTo(FirestoreConstants.AttendanceFields.BRANCH_ID, branchId)
            .orderBy(FirestoreConstants.AttendanceFields.LOGIN_TIME, Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error listening to attendances by branch", error)
                    return@addSnapshotListener
                }

                val attendances = snapshot?.toObjects(FirestoreAttendance::class.java)
                    ?: emptyList()

                trySend(attendances)
            }

        awaitClose { listener.remove() }
    }

    override suspend fun getTodayAttendancesByStatus(status: String): List<FirestoreAttendance> {
        return try {
            val date = todayDate()
            val snapshot = attendanceCollection
                .whereEqualTo(FirestoreConstants.AttendanceFields.DATE, date)
                .whereEqualTo(FirestoreConstants.AttendanceFields.STATUS, status)
                .orderBy(FirestoreConstants.AttendanceFields.LOGIN_TIME, Query.Direction.ASCENDING)
                .get()
                .await()

            snapshot.toObjects(FirestoreAttendance::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting attendances by status", e)
            emptyList()
        }
    }

    /**
     * Get attendance history by fullCode
     * SPRINT 15-17 FIX: Uses fullCode for lookup
     */
    override suspend fun getAttendanceHistory(fullCode: String): List<FirestoreAttendance> {
        return try {
            val snapshot = attendanceCollection
                .whereEqualTo(FirestoreConstants.AttendanceFields.FULL_CODE, fullCode.uppercase())
                .orderBy(FirestoreConstants.AttendanceFields.DATE, Query.Direction.DESCENDING)
                .get()
                .await()

            snapshot.toObjects(FirestoreAttendance::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting attendance history for $fullCode", e)
            emptyList()
        }
    }

    override suspend fun getAttendancesByDateRange(
        startDate: String,
        endDate: String,
        branchId: String?
    ): List<FirestoreAttendance> {
        return try {
            var query = attendanceCollection
                .whereGreaterThanOrEqualTo(FirestoreConstants.AttendanceFields.DATE, startDate)
                .whereLessThanOrEqualTo(FirestoreConstants.AttendanceFields.DATE, endDate)

            if (branchId != null) {
                query = query.whereEqualTo(FirestoreConstants.AttendanceFields.BRANCH_ID, branchId)
            }

            val snapshot = query
                .orderBy(FirestoreConstants.AttendanceFields.DATE, Query.Direction.DESCENDING)
                .get()
                .await()

            snapshot.toObjects(FirestoreAttendance::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting attendances by date range", e)
            emptyList()
        }
    }

    // ==================== UPDATE ====================

    /**
     * Update attendance status by fullCode
     * SPRINT 15-17 FIX: Uses fullCode for document lookup
     */
    override suspend fun updateAttendanceStatus(
        fullCode: String,
        date: String,
        status: String,
        servedAt: String?,
        servedByStaffId: String?,
        servedByStaffName: String?
    ): Result<Unit> {
        return try {
            if (fullCode.isBlank()) {
                return Result.failure(Exception("fullCode is required"))
            }

            val docId = FirestoreConstants.attendanceDocId(date, fullCode)

            val updates = mutableMapOf<String, Any?>(
                FirestoreConstants.AttendanceFields.STATUS to status
            )

            if (servedAt != null) {
                updates[FirestoreConstants.AttendanceFields.SERVED_AT] = servedAt
            }
            if (servedByStaffId != null) {
                updates[FirestoreConstants.AttendanceFields.SERVED_BY_STAFF_ID] = servedByStaffId
            }
            if (servedByStaffName != null) {
                updates[FirestoreConstants.AttendanceFields.SERVED_BY_STAFF_NAME] = servedByStaffName
            }

            attendanceCollection.document(docId).update(updates).await()

            Log.d(TAG, "Attendance status updated: $docId -> $status")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "Error updating attendance status for $fullCode", e)
            Result.failure(e)
        }
    }

    /**
     * Mark as served by fullCode
     * SPRINT 15-17 FIX: Uses fullCode
     */
    override suspend fun markAsServed(
        fullCode: String,
        date: String,
        servedByStaffId: String?,
        servedByStaffName: String?
    ): Result<Unit> {
        return updateAttendanceStatus(
            fullCode = fullCode,
            date = date,
            status = FirestoreConstants.AttendanceStatus.SERVED,
            servedAt = time(),
            servedByStaffId = servedByStaffId,
            servedByStaffName = servedByStaffName
        )
    }

    /**
     * Mark as absent by fullCode
     * SPRINT 15-17 FIX: Uses fullCode
     */
    override suspend fun markAsAbsent(fullCode: String, date: String): Result<Unit> {
        return updateAttendanceStatus(
            fullCode = fullCode,
            date = date,
            status = FirestoreConstants.AttendanceStatus.ABSENT,
            servedAt = null,
            servedByStaffId = null,
            servedByStaffName = null
        )
    }

    /**
     * Return to waiting by fullCode
     * SPRINT 15-17 FIX: Uses fullCode
     */
    override suspend fun returnToWaiting(fullCode: String, date: String): Result<Unit> {
        return try {
            if (fullCode.isBlank()) {
                return Result.failure(Exception("fullCode is required"))
            }

            val docId = FirestoreConstants.attendanceDocId(date, fullCode)

            val updates = mapOf(
                FirestoreConstants.AttendanceFields.STATUS to FirestoreConstants.AttendanceStatus.WAITING,
                FirestoreConstants.AttendanceFields.SERVED_AT to null,
                FirestoreConstants.AttendanceFields.SERVED_BY_STAFF_ID to null,
                FirestoreConstants.AttendanceFields.SERVED_BY_STAFF_NAME to null
            )

            attendanceCollection.document(docId).update(updates).await()

            Log.d(TAG, "Attendance returned to waiting: $docId")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "Error returning to waiting for $fullCode", e)
            Result.failure(e)
        }
    }

    // ==================== STATS ====================

    override suspend fun getTodayAttendanceStats(): AttendanceStats {
        return try {
            val attendances = getTodayAttendances()
            calculateStats(attendances)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting attendance stats", e)
            AttendanceStats()
        }
    }

    override suspend fun getTodayAttendanceStatsByBranch(branchId: String): AttendanceStats {
        return try {
            val attendances = getTodayAttendancesByBranch(branchId)
            calculateStats(attendances)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting attendance stats by branch", e)
            AttendanceStats()
        }
    }

    override suspend fun getAttendanceStatsByDateRange(
        startDate: String,
        endDate: String,
        branchId: String?
    ): AttendanceStats {
        return try {
            val attendances = getAttendancesByDateRange(startDate, endDate, branchId)
            calculateStats(attendances)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting attendance stats by date range", e)
            AttendanceStats()
        }
    }

    private fun calculateStats(attendances: List<FirestoreAttendance>): AttendanceStats {
        return AttendanceStats(
            totalLogins = attendances.size,
            totalMeals = attendances.sumOf { it.mealCount },
            waitingCount = attendances.count { it.status == FirestoreConstants.AttendanceStatus.WAITING },
            servedCount = attendances.count { it.status == FirestoreConstants.AttendanceStatus.SERVED },
            absentCount = attendances.count { it.status == FirestoreConstants.AttendanceStatus.ABSENT }
        )
    }

    // ==================== SYNC ====================

    override suspend fun syncToSheets(): Result<Int> {
        // Will be implemented with Sheets sync
        return Result.success(0)
    }
}
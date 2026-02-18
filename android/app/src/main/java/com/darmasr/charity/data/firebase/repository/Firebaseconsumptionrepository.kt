package com.darmasr.charity.data.firebase.repository

import android.util.Log
import com.darmasr.charity.data.firebase.FirestoreConstants
import com.darmasr.charity.data.firebase.models.FirestoreConsumption
import com.darmasr.charity.data.repository.ConsumptionRepository
import com.darmasr.charity.data.repository.ConsumptionStats
import com.darmasr.charity.data.repository.MemberConsumption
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
 * Firebase Firestore implementation of ConsumptionRepository
 *
 * SPRINT 15-17 FIX: All document IDs now use fullCode instead of odooId
 * to prevent cross-branch collisions (e.g., DMQ261181 vs SECC261181)
 */
@Singleton
class FirebaseConsumptionRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) : ConsumptionRepository {

    companion object {
        private const val TAG = "FirebaseConsumptionRepo"
    }

    private val consumptionCollection = firestore.collection(FirestoreConstants.Collections.CONSUMPTION)

    // ==================== CREATE ====================

    /**
     * Record consumption using fullCode
     * SPRINT 15-17 FIX: Uses fullCode for document ID
     */
    override suspend fun recordConsumption(
        odooId: Int,
        odooName: String,
        mealCount: Int,
        collectedById: Int,
        collectedByName: String,
        trackingInfo: StaffTrackingInfo?,
        groupId: String?,
        groupName: String?,
        isGroupConsumption: Boolean,
        fullCode: String  // SPRINT 15-17: Added fullCode parameter
    ): Result<Unit> {
        return try {
            // Validate fullCode
            if (fullCode.isBlank()) {
                return Result.failure(Exception("fullCode is required for consumption"))
            }

            val date = todayDate()
            val currentTime = time()
            val docId = FirestoreConstants.consumptionDocId(date, fullCode)

            // Check if already consumed today
            val existing = consumptionCollection.document(docId).get().await()
            if (existing.exists()) {
                return Result.failure(Exception("تم استلام الوجبة مسبقاً اليوم - Already consumed today"))
            }

            val consumption = FirestoreConsumption(
                documentId = docId,
                odooId = odooId,
                odooName = odooName,
                fullCode = fullCode,  // SPRINT 15-17: Store fullCode
                date = date,
                consumedAt = currentTime,
                mealCount = mealCount,
                collectedById = collectedById,
                collectedByName = collectedByName,
                staffId = trackingInfo?.staffId,
                staffName = trackingInfo?.staffName,
                branchId = trackingInfo?.branchId,
                branchName = trackingInfo?.branchName,
                groupId = groupId,
                groupName = groupName,
                isGroupConsumption = isGroupConsumption,
                isSyncedToSheets = false
            )

            consumptionCollection.document(docId).set(consumption).await()

            Log.d(TAG, "Consumption recorded: $docId (fullCode=$fullCode)")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "Error recording consumption", e)
            Result.failure(e)
        }
    }

    /**
     * Record group consumption using fullCode for each member
     * SPRINT 15-17 FIX: Uses fullCode for document IDs
     */
    override suspend fun recordGroupConsumption(
        groupId: String,
        memberConsumptions: List<MemberConsumption>,
        collectedById: Int,
        collectedByName: String,
        trackingInfo: StaffTrackingInfo?
    ): Result<Unit> {
        return try {
            val date = todayDate()
            val currentTime = time()
            val batch = firestore.batch()

            // Get group info for name
            val groupDoc = firestore
                .collection(FirestoreConstants.Collections.GROUPS)
                .document(groupId)
                .get()
                .await()

            val groupName = groupDoc.getString(FirestoreConstants.GroupFields.GROUP_NAME) ?: ""

            memberConsumptions.forEach { member ->
                // SPRINT 15-17 FIX: Validate fullCode
                if (member.fullCode.isBlank()) {
                    Log.w(TAG, "Member ${member.odooId} has no fullCode - skipping")
                    return@forEach
                }

                val docId = FirestoreConstants.consumptionDocId(date, member.fullCode)
                val docRef = consumptionCollection.document(docId)

                val consumption = FirestoreConsumption(
                    documentId = docId,
                    odooId = member.odooId,
                    odooName = member.odooName,
                    fullCode = member.fullCode,  // SPRINT 15-17: Store fullCode
                    date = date,
                    consumedAt = currentTime,
                    mealCount = member.mealCount,
                    collectedById = collectedById,
                    collectedByName = collectedByName,
                    staffId = trackingInfo?.staffId,
                    staffName = trackingInfo?.staffName,
                    branchId = trackingInfo?.branchId,
                    branchName = trackingInfo?.branchName,
                    groupId = groupId,
                    groupName = groupName,
                    isGroupConsumption = true,
                    isSyncedToSheets = false
                )

                batch.set(docRef, consumption)
            }

            batch.commit().await()

            Log.d(TAG, "Group consumption recorded: ${memberConsumptions.size} members")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "Error recording group consumption", e)
            Result.failure(e)
        }
    }

    // ==================== READ ====================

    /**
     * Check if user has consumed today by fullCode
     * SPRINT 15-17 FIX: Uses fullCode for lookup
     */
    override suspend fun hasConsumedToday(fullCode: String): Boolean {
        return try {
            if (fullCode.isBlank()) {
                Log.w(TAG, "hasConsumedToday called with empty fullCode")
                return false
            }

            val date = todayDate()
            val docId = FirestoreConstants.consumptionDocId(date, fullCode)
            val doc = consumptionCollection.document(docId).get().await()
            doc.exists()
        } catch (e: Exception) {
            Log.e(TAG, "Error checking consumption for $fullCode", e)
            false
        }
    }

    /**
     * @deprecated Use hasConsumedToday(fullCode) instead
     */
    @Deprecated("Use hasConsumedToday(fullCode) instead")
    override suspend fun hasConsumedTodayByOdooId(odooId: Int): Boolean {
        Log.w(TAG, "hasConsumedTodayByOdooId is deprecated - may cause cross-branch collision")
        return try {
            val date = todayDate()
            @Suppress("DEPRECATION")
            val docId = FirestoreConstants.consumptionDocIdLegacy(date, odooId)
            val doc = consumptionCollection.document(docId).get().await()
            doc.exists()
        } catch (e: Exception) {
            Log.e(TAG, "Error checking consumption", e)
            false
        }
    }

    override suspend fun getTodayConsumptions(): List<FirestoreConsumption> {
        return try {
            val date = todayDate()
            val snapshot = consumptionCollection
                .whereEqualTo(FirestoreConstants.ConsumptionFields.DATE, date)
                .orderBy(FirestoreConstants.ConsumptionFields.CONSUMED_AT, Query.Direction.DESCENDING)
                .get()
                .await()

            snapshot.toObjects(FirestoreConsumption::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting today's consumptions", e)
            emptyList()
        }
    }

    override suspend fun getTodayConsumptionsByBranch(branchId: String): List<FirestoreConsumption> {
        return try {
            val date = todayDate()
            val snapshot = consumptionCollection
                .whereEqualTo(FirestoreConstants.ConsumptionFields.DATE, date)
                .whereEqualTo(FirestoreConstants.ConsumptionFields.BRANCH_ID, branchId)
                .orderBy(FirestoreConstants.ConsumptionFields.CONSUMED_AT, Query.Direction.DESCENDING)
                .get()
                .await()

            snapshot.toObjects(FirestoreConsumption::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting consumptions by branch", e)
            emptyList()
        }
    }

    override fun getTodayConsumptionsFlow(): Flow<List<FirestoreConsumption>> = callbackFlow {
        val date = todayDate()
        val listener = consumptionCollection
            .whereEqualTo(FirestoreConstants.ConsumptionFields.DATE, date)
            .orderBy(FirestoreConstants.ConsumptionFields.CONSUMED_AT, Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error listening to consumptions", error)
                    return@addSnapshotListener
                }

                val consumptions = snapshot?.toObjects(FirestoreConsumption::class.java)
                    ?: emptyList()

                trySend(consumptions)
            }

        awaitClose { listener.remove() }
    }

    override fun getTodayConsumptionsByBranchFlow(branchId: String): Flow<List<FirestoreConsumption>> = callbackFlow {
        val date = todayDate()
        val listener = consumptionCollection
            .whereEqualTo(FirestoreConstants.ConsumptionFields.DATE, date)
            .whereEqualTo(FirestoreConstants.ConsumptionFields.BRANCH_ID, branchId)
            .orderBy(FirestoreConstants.ConsumptionFields.CONSUMED_AT, Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error listening to consumptions by branch", error)
                    return@addSnapshotListener
                }

                val consumptions = snapshot?.toObjects(FirestoreConsumption::class.java)
                    ?: emptyList()

                trySend(consumptions)
            }

        awaitClose { listener.remove() }
    }

    /**
     * Get consumption history by fullCode
     * SPRINT 15-17 FIX: Uses fullCode for lookup
     */
    override suspend fun getConsumptionHistory(fullCode: String): List<FirestoreConsumption> {
        return try {
            val snapshot = consumptionCollection
                .whereEqualTo(FirestoreConstants.ConsumptionFields.FULL_CODE, fullCode.uppercase())
                .orderBy(FirestoreConstants.ConsumptionFields.DATE, Query.Direction.DESCENDING)
                .get()
                .await()

            snapshot.toObjects(FirestoreConsumption::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting consumption history for $fullCode", e)
            emptyList()
        }
    }

    override suspend fun getConsumptionsByDateRange(
        startDate: String,
        endDate: String,
        branchId: String?
    ): List<FirestoreConsumption> {
        return try {
            var query = consumptionCollection
                .whereGreaterThanOrEqualTo(FirestoreConstants.ConsumptionFields.DATE, startDate)
                .whereLessThanOrEqualTo(FirestoreConstants.ConsumptionFields.DATE, endDate)

            if (branchId != null) {
                query = query.whereEqualTo(FirestoreConstants.ConsumptionFields.BRANCH_ID, branchId)
            }

            val snapshot = query
                .orderBy(FirestoreConstants.ConsumptionFields.DATE, Query.Direction.DESCENDING)
                .get()
                .await()

            snapshot.toObjects(FirestoreConsumption::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting consumptions by date range", e)
            emptyList()
        }
    }

    // ==================== STATS ====================

    override suspend fun getTodayConsumptionStats(): ConsumptionStats {
        return try {
            val consumptions = getTodayConsumptions()
            calculateStats(consumptions)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting consumption stats", e)
            ConsumptionStats()
        }
    }

    override suspend fun getTodayConsumptionStatsByBranch(branchId: String): ConsumptionStats {
        return try {
            val consumptions = getTodayConsumptionsByBranch(branchId)
            calculateStats(consumptions)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting consumption stats by branch", e)
            ConsumptionStats()
        }
    }

    override suspend fun getConsumptionStatsByDateRange(
        startDate: String,
        endDate: String,
        branchId: String?
    ): ConsumptionStats {
        return try {
            val consumptions = getConsumptionsByDateRange(startDate, endDate, branchId)
            calculateStats(consumptions)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting consumption stats by date range", e)
            ConsumptionStats()
        }
    }

    private fun calculateStats(consumptions: List<FirestoreConsumption>): ConsumptionStats {
        return ConsumptionStats(
            totalConsumptions = consumptions.size,
            totalMeals = consumptions.sumOf { it.mealCount },
            uniqueBeneficiaries = consumptions.map { it.fullCode.ifBlank { it.odooId.toString() } }.distinct().size,
            groupConsumptions = consumptions.count { it.isGroupConsumption }
        )
    }

    // ==================== SYNC ====================

    override suspend fun syncToSheets(): Result<Int> {
        // Will be implemented with Sheets sync
        return Result.success(0)
    }
}
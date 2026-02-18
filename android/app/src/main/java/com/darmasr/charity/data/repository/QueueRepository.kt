package com.darmasr.charity.data.repository

import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.QueueStats
import com.darmasr.charity.model.StaffTrackingInfo
import kotlinx.coroutines.flow.Flow

/**
 * Real-time stats from RTDB /stats node — includes meal counts and prefix breakdowns
 */
data class RealtimeQueueStats(
    val totalWaiting: Int = 0,
    val totalServed: Int = 0,
    val totalAbsent: Int = 0,
    val totalLoginMembers: Int = 0,
    val totalLoginMeals: Int = 0,
    val totalServedMembers: Int = 0,
    val totalServedMeals: Int = 0,
    val lastUpdated: Long = 0,
    /** Prefix → (loginCount, loginMeals, servedCount, servedMeals) */
    val byPrefix: Map<String, PrefixStats> = emptyMap()
)

data class PrefixStats(
    val loginCount: Int = 0,
    val loginMeals: Int = 0,
    val servedCount: Int = 0,
    val servedMeals: Int = 0
)

/**
 * Repository interface for queue operations
 *
 * ARCHITECTURE UPDATE:
 * - Queue is now the single source of truth (attendance merged in)
 * - ChildEventListener for bandwidth efficiency
 * - Status checks use in-memory cache (zero Firebase reads)
 *
 * Firebase path: /queues/{branchId}/{date}/items/{fullCode}
 */
interface QueueRepository {

    // ==================== QUEUE LISTENER ====================

    fun startQueueListener(branchId: String, date: String)
    fun stopQueueListener()

    /** Bulk-load all queue items from Firebase into cache + Room. Suspends until complete. */
    suspend fun bulkLoadFromFirebase(branchId: String, date: String): Int

    // ==================== ADD TO QUEUE (LOGIN) ====================

    suspend fun addToQueue(
        beneficiary: BeneficiaryEntity,
        trackingInfo: StaffTrackingInfo? = null
    ): Result<QueueEntity>

    // ==================== MARK AS SERVED (CONSUME) ====================

    suspend fun markAsServed(
        fullCode: String,
        trackingInfo: StaffTrackingInfo? = null
    ): Result<Unit>

    suspend fun markAsServedByOdooId(
        odooId: Int,
        trackingInfo: StaffTrackingInfo? = null
    ): Result<Unit>

    // ==================== SOFT LOCK (CLAIM) ====================

    // ==================== MARK AS ABSENT ====================

    suspend fun markAsAbsent(
        fullCode: String,
        trackingInfo: StaffTrackingInfo? = null
    ): Result<Unit>

    suspend fun markAsAbsentByOdooId(
        odooId: Int,
        trackingInfo: StaffTrackingInfo? = null
    ): Result<Unit>

    // ==================== RETURN TO QUEUE ====================

    suspend fun returnToQueue(fullCode: String): Result<Unit>
    suspend fun returnToQueueByOdooId(odooId: Int): Result<Unit>

    // ==================== STATUS CHECKS (from cache, zero Firebase reads) ====================

    /** Check if user has logged in today (exists in queue) */
    fun hasUserLoggedInToday(fullCode: String): Boolean

    suspend fun markAsSyncedToSheets(fullCode: String): Result<Unit>

    /** Check if user has consumed today (status == SERVED) */
    fun hasUserConsumedToday(fullCode: String): Boolean

    /** Get all queue items from RTDB cache (for export — includes all devices' data) */
    fun getAllQueueItemsFromCache(): List<QueueEntity>

    // ==================== CHECK IN QUEUE ====================

    suspend fun isInQueue(fullCode: String, branchId: String): Boolean
    suspend fun isInQueueByOdooId(odooId: Int, branchId: String): Boolean

    // ==================== GET QUEUE STATUS ====================

    suspend fun getUserQueueStatus(fullCode: String): QueueEntity?
    suspend fun getUserQueueStatusByOdooId(odooId: Int): QueueEntity?

    // ==================== FLOW QUERIES ====================

    fun getWaitingQueueFlow(branchId: String): Flow<List<QueueEntity>>
    fun getServedListFlow(branchId: String): Flow<List<QueueEntity>>
    fun getAbsentListFlow(branchId: String): Flow<List<QueueEntity>>
    fun getQueueStatsFlow(branchId: String): Flow<QueueStats>
    fun getNextInQueueFlow(branchId: String): Flow<QueueEntity?>

    // ==================== ONE-TIME QUERIES ====================

    suspend fun getWaitingQueue(branchId: String): List<QueueEntity>
    suspend fun getServedList(branchId: String): List<QueueEntity>
    suspend fun getAbsentList(branchId: String): List<QueueEntity>
    suspend fun getQueueStats(branchId: String): QueueStats
    suspend fun getNextInQueue(branchId: String): QueueEntity?

    // ==================== REAL-TIME STATS (from /stats node) ====================

    /** Observe real-time stats from RTDB /stats node — lightweight ValueEventListener */
    fun observeRealtimeStats(branchId: String, date: String): Flow<RealtimeQueueStats>
}
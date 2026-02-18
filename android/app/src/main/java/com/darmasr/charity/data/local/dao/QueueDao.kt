package com.darmasr.charity.data.local.dao

import androidx.room.*
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.QueueStatus
import kotlinx.coroutines.flow.Flow

/**
 * DAO for Queue operations
 *
 * SPRINT 15-17: Updated to match QueueEntity structure
 * - Table name: queue_entity
 * - Field: odooId (not userId)
 * - Added fullCode queries
 */
@Dao
interface QueueDao {

    // ==================== INSERT/UPDATE/DELETE ====================

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(queueEntity: QueueEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<QueueEntity>)

    @Update
    suspend fun update(queueEntity: QueueEntity)

    @Delete
    suspend fun delete(queueEntity: QueueEntity)

    @Query("DELETE FROM queue_entity WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM queue_entity WHERE todayDate = :date")
    suspend fun deleteByDate(date: String)

    @Query("DELETE FROM queue_entity WHERE UPPER(fullCode) = UPPER(:fullCode) AND todayDate = :date")
    suspend fun deleteByFullCodeAndDate(fullCode: String, date: String)

    @Query("DELETE FROM queue_entity")
    suspend fun clearAll()

    // ==================== QUERIES - Single ====================

    @Query("SELECT * FROM queue_entity WHERE id = :id")
    suspend fun findById(id: Long): QueueEntity?

    @Query("SELECT * FROM queue_entity WHERE odooId = :odooId AND todayDate = :date LIMIT 1")
    suspend fun findByUserIdAndDate(odooId: Int, date: String): QueueEntity?

    @Query("SELECT * FROM queue_entity WHERE odooId = :odooId ORDER BY addedAt DESC LIMIT 1")
    suspend fun findByUserId(odooId: Int): QueueEntity?

    // SPRINT 15-17: fullCode queries
    @Query("SELECT * FROM queue_entity WHERE UPPER(fullCode) = UPPER(:fullCode) LIMIT 1")
    suspend fun findByFullCode(fullCode: String): QueueEntity?

    @Query("SELECT * FROM queue_entity WHERE UPPER(fullCode) = UPPER(:fullCode) AND todayDate = :date LIMIT 1")
    suspend fun findByFullCodeAndDate(fullCode: String, date: String): QueueEntity?

    /** Non-suspend version for synchronous status checks (cache fallback) */
    @Query("SELECT * FROM queue_entity WHERE UPPER(fullCode) = UPPER(:fullCode) AND todayDate = :date LIMIT 1")
    fun findByFullCodeAndDateSync(fullCode: String, date: String): QueueEntity?

    // ==================== QUERIES - Lists ====================

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date ORDER BY queueNumber ASC")
    suspend fun getQueueByDate(date: String): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date ORDER BY queueNumber ASC")
    fun getQueueByDateFlow(date: String): Flow<List<QueueEntity>>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = :status ORDER BY queueNumber ASC")
    suspend fun getQueueByStatus(date: String, status: QueueStatus): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = :status ORDER BY queueNumber ASC")
    fun getQueueByStatusFlow(date: String, status: QueueStatus): Flow<List<QueueEntity>>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status IN (:statuses) ORDER BY queueNumber ASC")
    suspend fun getQueueByStatuses(date: String, statuses: List<QueueStatus>): List<QueueEntity>

    // ==================== QUERIES - By Branch ====================

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId ORDER BY queueNumber ASC")
    suspend fun getQueueByBranch(date: String, branchId: String): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId ORDER BY queueNumber ASC")
    fun getQueueByBranchFlow(date: String, branchId: String): Flow<List<QueueEntity>>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = :status ORDER BY queueNumber ASC")
    suspend fun getQueueByBranchAndStatus(date: String, branchId: String, status: QueueStatus): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = :status ORDER BY queueNumber ASC")
    fun getQueueByBranchAndStatusFlow(date: String, branchId: String, status: QueueStatus): Flow<List<QueueEntity>>

    // ==================== QUERIES - Waiting Queue ====================

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = 'WAITING' ORDER BY queueNumber ASC")
    suspend fun getWaitingQueue(date: String): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = 'WAITING' ORDER BY queueNumber ASC")
    fun getWaitingQueueFlow(date: String): Flow<List<QueueEntity>>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'WAITING' ORDER BY queueNumber ASC")
    suspend fun getWaitingQueueByBranch(date: String, branchId: String): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'WAITING' ORDER BY queueNumber ASC")
    fun getWaitingQueueByBranchFlow(date: String, branchId: String): Flow<List<QueueEntity>>

    // ==================== QUERIES - Absent ====================

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = 'ABSENT' ORDER BY markedAbsentAt DESC")
    suspend fun getAbsentQueue(date: String): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = 'ABSENT' ORDER BY markedAbsentAt DESC")
    fun getAbsentQueueFlow(date: String): Flow<List<QueueEntity>>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'ABSENT' ORDER BY markedAbsentAt DESC")
    suspend fun getAbsentQueueByBranch(date: String, branchId: String): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'ABSENT' ORDER BY markedAbsentAt DESC")
    fun getAbsentQueueByBranchFlow(date: String, branchId: String): Flow<List<QueueEntity>>

    // ==================== QUERIES - Served ====================

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = 'SERVED' ORDER BY servedAt DESC")
    suspend fun getServedQueue(date: String): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = 'SERVED' ORDER BY servedAt DESC")
    fun getServedQueueFlow(date: String): Flow<List<QueueEntity>>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'SERVED' ORDER BY servedAt DESC")
    suspend fun getServedQueueByBranch(date: String, branchId: String): List<QueueEntity>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'SERVED' ORDER BY servedAt DESC")
    fun getServedQueueByBranchFlow(date: String, branchId: String): Flow<List<QueueEntity>>

    // ==================== COUNTS ====================

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date")
    suspend fun getTotalCount(date: String): Int

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND status = :status")
    suspend fun getCountByStatus(date: String, status: QueueStatus): Int

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND status = 'WAITING'")
    suspend fun getWaitingCount(date: String): Int

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND status = 'WAITING'")
    fun getWaitingCountFlow(date: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND status = 'SERVED'")
    suspend fun getServedCount(date: String): Int

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND status = 'ABSENT'")
    suspend fun getAbsentCount(date: String): Int

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND branchId = :branchId")
    suspend fun getTotalCountByBranch(date: String, branchId: String): Int

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'WAITING'")
    suspend fun getWaitingCountByBranch(date: String, branchId: String): Int

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'WAITING'")
    fun getWaitingCountByBranchFlow(date: String, branchId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'SERVED'")
    suspend fun getServedCountByBranch(date: String, branchId: String): Int

    // ==================== QUEUE NUMBER ====================

    @Query("SELECT COALESCE(MAX(queueNumber), 0) FROM queue_entity WHERE todayDate = :date")
    suspend fun getMaxQueueNumberByDate(date: String): Int

    @Query("SELECT COALESCE(MAX(queueNumber), 0) FROM queue_entity")
    suspend fun getMaxQueueNumber(): Int

    // ==================== NEXT IN QUEUE ====================

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = 'WAITING' ORDER BY queueNumber ASC LIMIT 1")
    suspend fun getNextInQueue(date: String): QueueEntity?

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND status = 'WAITING' ORDER BY queueNumber ASC LIMIT 1")
    fun getNextInQueueFlow(date: String): Flow<QueueEntity?>

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'WAITING' ORDER BY queueNumber ASC LIMIT 1")
    suspend fun getNextInQueueByBranch(date: String, branchId: String): QueueEntity?

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'WAITING' ORDER BY queueNumber ASC LIMIT 1")
    fun getNextInQueueByBranchFlow(date: String, branchId: String): Flow<QueueEntity?>

    // ==================== MEALS STATS ====================

    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM queue_entity WHERE todayDate = :date AND status = 'WAITING'")
    suspend fun getWaitingMealsCount(date: String): Int

    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM queue_entity WHERE todayDate = :date AND status = 'SERVED'")
    suspend fun getServedMealsCount(date: String): Int

    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'WAITING'")
    suspend fun getWaitingMealsCountByBranch(date: String, branchId: String): Int

    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND status = 'SERVED'")
    suspend fun getServedMealsCountByBranch(date: String, branchId: String): Int

    // ==================== SPRINT 15-17: Cross-Branch Queries ====================

    @Query("SELECT * FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND isHomeBranch = 0 ORDER BY addedAt DESC")
    suspend fun getCrossBranchVisitors(date: String, branchId: String): List<QueueEntity>

    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND branchId = :branchId AND isHomeBranch = 0")
    suspend fun countCrossBranchVisitors(date: String, branchId: String): Int

    // ==================== SPRINT 16: PREFIX-based Stats (for Home Screen) ====================

    /** Count all logins (queue entries) by fullCode prefix */
    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND UPPER(fullCode) LIKE UPPER(:prefix) || '%'")
    suspend fun countLoginsByPrefix(date: String, prefix: String): Int

    /** Sum login meals by fullCode prefix */
    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM queue_entity WHERE todayDate = :date AND UPPER(fullCode) LIKE UPPER(:prefix) || '%'")
    suspend fun sumLoginMealsByPrefix(date: String, prefix: String): Int

    /** Count served (consumed) by fullCode prefix */
    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND UPPER(fullCode) LIKE UPPER(:prefix) || '%' AND status = 'SERVED'")
    suspend fun countServedByPrefix(date: String, prefix: String): Int

    /** Sum served meals by fullCode prefix */
    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM queue_entity WHERE todayDate = :date AND UPPER(fullCode) LIKE UPPER(:prefix) || '%' AND status = 'SERVED'")
    suspend fun sumServedMealsByPrefix(date: String, prefix: String): Int

    /** Count waiting by fullCode prefix */
    @Query("SELECT COUNT(*) FROM queue_entity WHERE todayDate = :date AND UPPER(fullCode) LIKE UPPER(:prefix) || '%' AND status = 'WAITING'")
    suspend fun countWaitingByPrefix(date: String, prefix: String): Int

    /** Sum waiting meals by fullCode prefix */
    @Query("SELECT COALESCE(SUM(mealCount), 0) FROM queue_entity WHERE todayDate = :date AND UPPER(fullCode) LIKE UPPER(:prefix) || '%' AND status = 'WAITING'")
    suspend fun sumWaitingMealsByPrefix(date: String, prefix: String): Int

    // ==================== SPRINT 15-17: Status Updates by fullCode ====================

    @Query("UPDATE queue_entity SET status = :status WHERE UPPER(fullCode) = UPPER(:fullCode)")
    suspend fun updateStatusByFullCode(fullCode: String, status: QueueStatus)

    @Query("UPDATE queue_entity SET status = 'SERVED', servedAt = :servedAt, servedByStaffId = :staffId, servedByStaffName = :staffName WHERE UPPER(fullCode) = UPPER(:fullCode)")
    suspend fun markAsServedByFullCode(fullCode: String, servedAt: Long, staffId: String?, staffName: String?)

    @Query("UPDATE queue_entity SET status = 'ABSENT', markedAbsentAt = :markedAt, markedAbsentByStaffId = :staffId, markedAbsentByStaffName = :staffName WHERE UPPER(fullCode) = UPPER(:fullCode)")
    suspend fun markAsAbsentByFullCode(fullCode: String, markedAt: Long, staffId: String?, staffName: String?)

    @Query("UPDATE queue_entity SET status = 'WAITING', markedAbsentAt = NULL, markedAbsentByStaffId = NULL, markedAbsentByStaffName = NULL WHERE UPPER(fullCode) = UPPER(:fullCode)")
    suspend fun returnToQueueByFullCode(fullCode: String)

    // ==================== Status Updates by odooId (Backward Compat) ====================

    @Query("UPDATE queue_entity SET status = :status WHERE odooId = :odooId")
    suspend fun updateStatusByOdooId(odooId: Int, status: QueueStatus)

    @Query("UPDATE queue_entity SET status = 'SERVED', servedAt = :servedAt, servedByStaffId = :staffId, servedByStaffName = :staffName WHERE odooId = :odooId")
    suspend fun markAsServedByOdooId(odooId: Int, servedAt: Long, staffId: String?, staffName: String?)

    @Query("UPDATE queue_entity SET status = 'ABSENT', markedAbsentAt = :markedAt, markedAbsentByStaffId = :staffId, markedAbsentByStaffName = :staffName WHERE odooId = :odooId")
    suspend fun markAsAbsentByOdooId(odooId: Int, markedAt: Long, staffId: String?, staffName: String?)

    @Query("UPDATE queue_entity SET status = 'WAITING', markedAbsentAt = NULL, markedAbsentByStaffId = NULL, markedAbsentByStaffName = NULL WHERE odooId = :odooId")
    suspend fun returnToQueueByOdooId(odooId: Int)

    // ==================== Check if in queue ====================

    @Query("SELECT EXISTS(SELECT 1 FROM queue_entity WHERE UPPER(fullCode) = UPPER(:fullCode) AND todayDate = :date AND status != 'SERVED')")
    suspend fun isInQueueByFullCode(fullCode: String, date: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM queue_entity WHERE odooId = :odooId AND todayDate = :date AND status != 'SERVED')")
    suspend fun isInQueueByOdooId(odooId: Int, date: String): Boolean

    // ==================== Sheets Sync Tracking ====================

    @Query("UPDATE queue_entity SET syncedToSheets = 1 WHERE UPPER(fullCode) = UPPER(:fullCode) AND todayDate = :date")
    suspend fun markAsSyncedToSheets(fullCode: String, date: String)
}
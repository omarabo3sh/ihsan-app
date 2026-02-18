package com.darmasr.charity.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.darmasr.charity.model.AttendanceEntity

/**
 * DAO for Attendance Log database operations.
 *
 * SPRINT 15-17 CRITICAL FIX: Primary key is now fullCode (String), not id (Int)
 * All queries updated to use fullCode to prevent cross-branch collisions.
 *
 * SPRINT B FIX: Added isHomeForConsumption tracking
 * - isHomeBranch = login at home branch (set at login, never modified)
 * - isHomeForConsumption = consumption at home branch (set at consumption)
 *
 * Example: DMQ261181 and SECC261181 are DIFFERENT users, even though
 * they have the same numeric ID (261181).
 */
@Dao
interface AttendanceLogDao {

    // ==================== BASIC QUERIES ====================

    @Query("SELECT * FROM attendance_log")
    suspend fun loadAll(): List<AttendanceEntity>?

    @Query("SELECT * FROM attendance_log WHERE consumptionTime IS NOT NULL AND consumptionTime != ''")
    suspend fun loadAllConsumed(): List<AttendanceEntity>?

    // ==================== PRIMARY KEY QUERIES (by fullCode) ====================

    /**
     * Find attendance by fullCode - PRIMARY LOOKUP METHOD
     * This is the ONLY safe way to find a specific user's attendance
     */
    @Query("SELECT * FROM attendance_log WHERE fullCode = :fullCode")
    suspend fun findByFullCode(fullCode: String): AttendanceEntity?

    /**
     * Find attendance by fullCode (case-insensitive)
     */
    @Query("SELECT * FROM attendance_log WHERE UPPER(fullCode) = UPPER(:fullCode)")
    suspend fun findByFullCodeIgnoreCase(fullCode: String): AttendanceEntity?

    /**
     * Check if record exists by fullCode
     */
    @Query("SELECT EXISTS(SELECT 1 FROM attendance_log WHERE UPPER(fullCode) = UPPER(:fullCode))")
    suspend fun existsByFullCode(fullCode: String): Boolean

    // ==================== BACKWARD COMPATIBILITY (by odooId) ====================

    /**
     * Find by numeric odooId - USE WITH CAUTION!
     * WARNING: May return wrong user if multiple branches have same numeric ID
     * @deprecated Use findByFullCode() instead
     */
    @Deprecated("Use findByFullCode() to prevent cross-branch collisions")
    @Query("SELECT * FROM attendance_log WHERE odooId = :odooId LIMIT 1")
    suspend fun findById(odooId: Int): AttendanceEntity?

    /**
     * Find by numeric odooId
     * @deprecated Use findByFullCode() instead
     */
    @Deprecated("Use findByFullCode() to prevent cross-branch collisions")
    @Query("SELECT * FROM attendance_log WHERE odooId = :odooId LIMIT 1")
    suspend fun findByOdooId(odooId: Int): AttendanceEntity?

    /**
     * Find ALL records with same numeric odooId (could be multiple branches)
     */
    @Query("SELECT * FROM attendance_log WHERE odooId = :odooId")
    suspend fun findAllByOdooId(odooId: Int): List<AttendanceEntity>

    // ==================== INSERT/UPDATE/DELETE ====================

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(attendanceEntity: AttendanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(attendanceEntities: List<AttendanceEntity>)

    @Update
    suspend fun update(attendanceEntity: AttendanceEntity)

    @Delete
    suspend fun delete(attendanceEntity: AttendanceEntity)

    /**
     * Delete by fullCode (primary key)
     */
    @Query("DELETE FROM attendance_log WHERE fullCode = :fullCode")
    suspend fun deleteByFullCode(fullCode: String)

    /**
     * Delete by fullCode (case-insensitive)
     */
    @Query("DELETE FROM attendance_log WHERE UPPER(fullCode) = UPPER(:fullCode)")
    suspend fun deleteByFullCodeIgnoreCase(fullCode: String)

    @Query("DELETE FROM attendance_log")
    suspend fun dropTable()

    // ==================== UPDATE CONSUMPTION BY FULLCODE (SPRINT B FIX) ====================

    /**
     * SPRINT B FIX: Update consumption time by fullCode - PREFERRED METHOD
     * Does NOT modify isHomeBranch (login tracking)
     */
    @Query("UPDATE attendance_log SET consumptionTime = :consumptionTime WHERE fullCode = :fullCode")
    suspend fun updateConsumptionTimeByFullCode(fullCode: String, consumptionTime: String)

    /**
     * SPRINT B FIX: Update consumption record with full tracking info
     *
     * IMPORTANT: This does NOT modify isHomeBranch!
     * isHomeBranch is set at LOGIN time and should never be changed.
     * isHomeForConsumption is set at CONSUMPTION time.
     */
    @Query("""
        UPDATE attendance_log SET 
            consumptionTime = :consumptionTime,
            consumedByStaffId = :consumedByStaffId,
            consumedByStaffName = :consumedByStaffName,
            consumedAtBranchId = :consumedAtBranchId,
            consumedAtBranchName = :consumedAtBranchName,
            isHomeForConsumption = :isHomeForConsumption
        WHERE fullCode = :fullCode
    """)
    suspend fun updateConsumptionByFullCode(
        fullCode: String,
        consumptionTime: String,
        consumedByStaffId: String?,
        consumedByStaffName: String?,
        consumedAtBranchId: String?,
        consumedAtBranchName: String?,
        isHomeForConsumption: Boolean
    )

    /**
     * Legacy update method - DEPRECATED
     * This method incorrectly updates isHomeBranch during consumption
     * Use updateConsumptionByFullCode() instead
     *
     * @deprecated Use updateConsumptionByFullCode() which uses isHomeForConsumption
     */
    @Deprecated("Use updateConsumptionByFullCode() which correctly uses isHomeForConsumption")
    @Query("""
        UPDATE attendance_log SET 
            consumptionTime = :consumptionTime,
            consumedByStaffId = :consumedByStaffId,
            consumedByStaffName = :consumedByStaffName,
            consumedAtBranchId = :consumedAtBranchId,
            consumedAtBranchName = :consumedAtBranchName,
            isHomeBranch = :isHomeBranch
        WHERE fullCode = :fullCode
    """)
    suspend fun updateRecordByFullCode(
        fullCode: String,
        consumptionTime: String,
        consumedByStaffId: String?,
        consumedByStaffName: String?,
        consumedAtBranchId: String?,
        consumedAtBranchName: String?,
        isHomeBranch: Boolean
    )

    // ==================== LEGACY UPDATE BY ODOO ID ====================

    /**
     * @deprecated Use updateConsumptionTimeByFullCode() instead
     */
    @Deprecated("Use updateConsumptionTimeByFullCode() to prevent cross-branch collisions")
    @Query("UPDATE attendance_log SET consumptionTime = :consumptionTime WHERE odooId = :odooId")
    suspend fun updateRecord(odooId: Int, consumptionTime: String)

    /**
     * @deprecated Use updateConsumptionByFullCode() instead
     */
    @Deprecated("Use updateConsumptionByFullCode() to prevent cross-branch collisions")
    @Query("""
        UPDATE attendance_log SET 
            consumptionTime = :consumptionTime,
            consumedByStaffId = :consumedByStaffId,
            consumedByStaffName = :consumedByStaffName,
            consumedAtBranchId = :consumedAtBranchId,
            consumedAtBranchName = :consumedAtBranchName,
            isHomeBranch = :isHomeBranch
        WHERE odooId = :odooId
    """)
    suspend fun updateRecordWithTracking(
        odooId: Int,
        consumptionTime: String,
        consumedByStaffId: String?,
        consumedByStaffName: String?,
        consumedAtBranchId: String?,
        consumedAtBranchName: String?,
        isHomeBranch: Boolean
    )

    // ==================== STATUS CHECKS BY FULLCODE ====================

    /**
     * Check if user has logged in by fullCode
     */
    @Query("""
        SELECT EXISTS(SELECT 1 FROM attendance_log 
        WHERE UPPER(fullCode) = UPPER(:fullCode) 
        AND loginTime IS NOT NULL AND loginTime != '')
    """)
    suspend fun hasLoggedInByFullCode(fullCode: String): Boolean

    /**
     * Check if user has consumed by fullCode
     */
    @Query("""
        SELECT EXISTS(SELECT 1 FROM attendance_log 
        WHERE UPPER(fullCode) = UPPER(:fullCode) 
        AND consumptionTime IS NOT NULL AND consumptionTime != '')
    """)
    suspend fun hasConsumedByFullCode(fullCode: String): Boolean

    /**
     * Get login time by fullCode
     */
    @Query("SELECT loginTime FROM attendance_log WHERE UPPER(fullCode) = UPPER(:fullCode)")
    suspend fun getLoginTimeByFullCode(fullCode: String): String?

    /**
     * Get consumption time by fullCode
     */
    @Query("SELECT consumptionTime FROM attendance_log WHERE UPPER(fullCode) = UPPER(:fullCode)")
    suspend fun getConsumptionTimeByFullCode(fullCode: String): String?

    // ==================== BRANCH FILTERING (by fullCode prefix) ====================

    /**
     * Get attendance records by fullCode prefix (branch filtering)
     * Example: "DMQ%" for all Dar Masr branch records
     */
    @Query("""
        SELECT * FROM attendance_log 
        WHERE UPPER(fullCode) LIKE UPPER(:prefix) || '%'
    """)
    suspend fun getAttendanceByPrefix(prefix: String): List<AttendanceEntity>

    /**
     * Count logins by fullCode prefix (case-insensitive)
     */
    @Query("""
        SELECT COUNT(*) FROM attendance_log 
        WHERE UPPER(fullCode) LIKE UPPER(:prefix) || '%'
    """)
    suspend fun countLoginsByPrefix(prefix: String): Int

    /**
     * Sum login meals by fullCode prefix (case-insensitive)
     */
    @Query("""
        SELECT COALESCE(SUM(count), 0) FROM attendance_log 
        WHERE UPPER(fullCode) LIKE UPPER(:prefix) || '%'
    """)
    suspend fun sumLoginMealsByPrefix(prefix: String): Int

    /**
     * Count consumed by fullCode prefix (case-insensitive)
     */
    @Query("""
        SELECT COUNT(*) FROM attendance_log 
        WHERE UPPER(fullCode) LIKE UPPER(:prefix) || '%'
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
    """)
    suspend fun countConsumedByPrefix(prefix: String): Int

    /**
     * Sum consumed meals by fullCode prefix (case-insensitive)
     */
    @Query("""
        SELECT COALESCE(SUM(count), 0) FROM attendance_log 
        WHERE UPPER(fullCode) LIKE UPPER(:prefix) || '%'
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
    """)
    suspend fun sumConsumedMealsByPrefix(prefix: String): Int

    /**
     * Get consumed records by fullCode prefix (case-insensitive)
     */
    @Query("""
        SELECT * FROM attendance_log 
        WHERE UPPER(fullCode) LIKE UPPER(:prefix) || '%'
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
    """)
    suspend fun getConsumedByPrefix(prefix: String): List<AttendanceEntity>

    // ==================== BRANCH FILTERING (by branchId) ====================

    @Query("SELECT * FROM attendance_log WHERE loggedAtBranchId = :branchId")
    suspend fun getByBranch(branchId: String): List<AttendanceEntity>

    @Query("SELECT * FROM attendance_log WHERE loggedAtBranchId = :branchId")
    suspend fun getAttendanceByBranch(branchId: String): List<AttendanceEntity>

    // ==================== SPRINT B: HOME BRANCH FILTERING ====================

    /**
     * Get all cross-branch LOGIN records (logged in at different branch)
     */
    @Query("SELECT * FROM attendance_log WHERE isHomeBranch = 0")
    suspend fun getCrossBranchLoginAttendance(): List<AttendanceEntity>

    /**
     * Get all cross-branch CONSUMPTION records (consumed at different branch)
     */
    @Query("SELECT * FROM attendance_log WHERE isHomeForConsumption = 0")
    suspend fun getCrossBranchConsumptionAttendance(): List<AttendanceEntity>

    /**
     * Get all home branch LOGIN records
     */
    @Query("SELECT * FROM attendance_log WHERE isHomeBranch = 1")
    suspend fun getHomeBranchLoginAttendance(): List<AttendanceEntity>

    /**
     * Get all home branch CONSUMPTION records
     */
    @Query("SELECT * FROM attendance_log WHERE isHomeForConsumption = 1")
    suspend fun getHomeBranchConsumptionAttendance(): List<AttendanceEntity>

    /**
     * Count home branch logins
     */
    @Query("SELECT COUNT(*) FROM attendance_log WHERE isHomeBranch = 1")
    suspend fun countHomeBranchLogins(): Int

    /**
     * Count cross-branch logins
     */
    @Query("SELECT COUNT(*) FROM attendance_log WHERE isHomeBranch = 0")
    suspend fun countCrossBranchLogins(): Int

    /**
     * Count home branch consumptions
     */
    @Query("SELECT COUNT(*) FROM attendance_log WHERE isHomeForConsumption = 1 AND consumptionTime IS NOT NULL AND consumptionTime != ''")
    suspend fun countHomeBranchConsumptions(): Int

    /**
     * Count cross-branch consumptions
     */
    @Query("SELECT COUNT(*) FROM attendance_log WHERE isHomeForConsumption = 0 AND consumptionTime IS NOT NULL AND consumptionTime != ''")
    suspend fun countCrossBranchConsumptions(): Int

    /**
     * Count home branch logins for specific branch
     */
    @Query("SELECT COUNT(*) FROM attendance_log WHERE loggedAtBranchId = :branchId AND isHomeBranch = 1")
    suspend fun countHomeBranchLoginsForBranch(branchId: String): Int

    /**
     * Count cross-branch logins for specific branch
     */
    @Query("SELECT COUNT(*) FROM attendance_log WHERE loggedAtBranchId = :branchId AND isHomeBranch = 0")
    suspend fun countCrossBranchLoginsForBranch(branchId: String): Int

    // Legacy alias for backward compatibility
    @Deprecated("Use getCrossBranchLoginAttendance() for clarity")
    @Query("SELECT * FROM attendance_log WHERE isHomeBranch = 0")
    suspend fun getCrossBranchAttendance(): List<AttendanceEntity>

    // ==================== CODE RANGE FILTERING (legacy) ====================

    /**
     * Get attendance records within a numeric code range
     * WARNING: This uses odooId and may include records from multiple branches!
     */
    @Query("""
        SELECT * FROM attendance_log 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
    """)
    suspend fun getAttendanceInCodeRange(codeStart: Int, codeEnd: Int): List<AttendanceEntity>

    @Query("""
        SELECT COUNT(*) FROM attendance_log 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
    """)
    suspend fun countLoginsInCodeRange(codeStart: Int, codeEnd: Int): Int

    @Query("""
        SELECT COALESCE(SUM(count), 0) FROM attendance_log 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
    """)
    suspend fun sumLoginMealsInCodeRange(codeStart: Int, codeEnd: Int): Int

    @Query("""
        SELECT COUNT(*) FROM attendance_log 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
    """)
    suspend fun countConsumedInCodeRange(codeStart: Int, codeEnd: Int): Int

    @Query("""
        SELECT COALESCE(SUM(count), 0) FROM attendance_log 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
    """)
    suspend fun sumConsumedMealsInCodeRange(codeStart: Int, codeEnd: Int): Int

    @Query("""
        SELECT * FROM attendance_log 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
    """)
    suspend fun getConsumedInCodeRange(codeStart: Int, codeEnd: Int): List<AttendanceEntity>

    // ==================== STATISTICS ====================

    @Query("SELECT * FROM attendance_log")
    suspend fun getAllAttendance(): List<AttendanceEntity>

    @Query("SELECT COUNT(*) FROM attendance_log")
    suspend fun countTotalLogins(): Int

    @Query("SELECT COALESCE(SUM(count), 0) FROM attendance_log")
    suspend fun sumTotalMeals(): Int

    @Query("SELECT COUNT(*) FROM attendance_log WHERE consumptionTime IS NOT NULL AND consumptionTime != ''")
    suspend fun countTotalConsumed(): Int

    @Query("SELECT COALESCE(SUM(count), 0) FROM attendance_log WHERE consumptionTime IS NOT NULL AND consumptionTime != ''")
    suspend fun sumConsumedMeals(): Int

    // ==================== STAFF STATISTICS ====================

    @Query("SELECT COUNT(*) FROM attendance_log WHERE loggedByStaffId = :staffId")
    suspend fun countLoginsByStaff(staffId: String): Int

    @Query("SELECT COUNT(*) FROM attendance_log WHERE consumedByStaffId = :staffId")
    suspend fun countConsumptionsByStaff(staffId: String): Int

    @Query("SELECT * FROM attendance_log WHERE loggedByStaffId = :staffId")
    suspend fun getAttendanceByStaff(staffId: String): List<AttendanceEntity>

    @Query("SELECT COUNT(*) FROM attendance_log WHERE loggedAtBranchId = :branchId")
    suspend fun countLoginsForBranch(branchId: String): Int

    @Query("SELECT COALESCE(SUM(count), 0) FROM attendance_log WHERE loggedAtBranchId = :branchId")
    suspend fun sumMealsForBranch(branchId: String): Int

    @Query("""
        SELECT COUNT(*) FROM attendance_log 
        WHERE loggedAtBranchId = :branchId
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
    """)
    suspend fun countConsumedForBranch(branchId: String): Int

    @Query("""
        SELECT COALESCE(SUM(count), 0) FROM attendance_log 
        WHERE loggedAtBranchId = :branchId
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
    """)
    suspend fun sumConsumedMealsForBranch(branchId: String): Int

    // ==================== STAFF STATISTICS AGGREGATIONS ====================

    @Query("""
        SELECT loggedByStaffId, loggedByStaffName, COUNT(*) as loginCount
        FROM attendance_log 
        WHERE loggedByStaffId IS NOT NULL
        GROUP BY loggedByStaffId
    """)
    suspend fun getStaffLoginCounts(): List<StaffLoginCountResult>

    @Query("""
        SELECT consumedByStaffId, consumedByStaffName, COUNT(*) as servedCount
        FROM attendance_log 
        WHERE consumedByStaffId IS NOT NULL
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
        GROUP BY consumedByStaffId
    """)
    suspend fun getStaffServedCounts(): List<StaffServedCountResult>

    @Query("""
        SELECT loggedByStaffId, loggedByStaffName, COUNT(*) as loginCount
        FROM attendance_log 
        WHERE loggedByStaffId IS NOT NULL
        AND odooId >= :codeStart AND odooId <= :codeEnd
        GROUP BY loggedByStaffId
    """)
    suspend fun getStaffLoginCountsInCodeRange(codeStart: Int, codeEnd: Int): List<StaffLoginCountResult>

    @Query("""
        SELECT consumedByStaffId, consumedByStaffName, COUNT(*) as servedCount
        FROM attendance_log 
        WHERE consumedByStaffId IS NOT NULL
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
        AND odooId >= :codeStart AND odooId <= :codeEnd
        GROUP BY consumedByStaffId
    """)
    suspend fun getStaffServedCountsInCodeRange(codeStart: Int, codeEnd: Int): List<StaffServedCountResult>

    @Query("""
        SELECT loggedByStaffId, loggedByStaffName, COUNT(*) as loginCount
        FROM attendance_log 
        WHERE loggedByStaffId IS NOT NULL
        AND UPPER(fullCode) LIKE UPPER(:prefix) || '%'
        GROUP BY loggedByStaffId
    """)
    suspend fun getStaffLoginCountsByPrefix(prefix: String): List<StaffLoginCountResult>

    @Query("""
        SELECT consumedByStaffId, consumedByStaffName, COUNT(*) as servedCount
        FROM attendance_log 
        WHERE consumedByStaffId IS NOT NULL
        AND consumptionTime IS NOT NULL AND consumptionTime != ''
        AND UPPER(fullCode) LIKE UPPER(:prefix) || '%'
        GROUP BY consumedByStaffId
    """)
    suspend fun getStaffServedCountsByPrefix(prefix: String): List<StaffServedCountResult>

    // ==================== BATCH OPERATIONS ====================

    /**
     * Get attendance records matching a list of fullCodes
     */
    @Query("SELECT * FROM attendance_log WHERE fullCode IN (:fullCodes)")
    suspend fun findByFullCodes(fullCodes: List<String>): List<AttendanceEntity>

    /**
     * Delete attendance records matching a list of fullCodes
     */
    @Query("DELETE FROM attendance_log WHERE fullCode IN (:fullCodes)")
    suspend fun deleteByFullCodes(fullCodes: List<String>)


}

/**
 * Result class for staff login count queries
 */
data class StaffLoginCountResult(
    val loggedByStaffId: String?,
    val loggedByStaffName: String?,
    val loginCount: Int
)

/**
 * Result class for staff served count queries
 */
data class StaffServedCountResult(
    val consumedByStaffId: String?,
    val consumedByStaffName: String?,
    val servedCount: Int
)
package com.darmasr.charity.data.local.dao

import androidx.room.*
import com.darmasr.charity.model.BeneficiaryEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for Beneficiary database operations.
 *
 * SPRINT 15-17: Primary key changed from id (Int) to fullCode (String)
 * - odooId stores the numeric part for backward compatibility
 * - All queries updated to work with new schema
 *
 * PERFORMANCE OPTIMIZATION: Added getGroupTotalsRaw() for batch group total calculation
 */
@Dao
interface BeneficiariesListDao {

    // ==================== BASIC QUERIES ====================

    @Query("SELECT * FROM beneficiary_entity ORDER BY name ASC")
    suspend fun getAll(): List<BeneficiaryEntity>

    @Query("SELECT * FROM beneficiary_entity ORDER BY name ASC")
    fun getAllFlow(): Flow<List<BeneficiaryEntity>>

    // ==================== FIND BY PRIMARY KEY (fullCode) ====================

    @Query("SELECT * FROM beneficiary_entity WHERE fullCode = :fullCode LIMIT 1")
    suspend fun findByFullCode(fullCode: String): BeneficiaryEntity?

    @Query("SELECT * FROM beneficiary_entity WHERE UPPER(fullCode) = UPPER(:fullCode) LIMIT 1")
    suspend fun findByFullCodeIgnoreCase(fullCode: String): BeneficiaryEntity?

    // ==================== FIND BY NUMERIC ID (backward compatibility) ====================

    /**
     * Find by numeric odooId - for backward compatibility
     * WARNING: If multiple branches have same numeric ID, returns any one
     */
    @Query("SELECT * FROM beneficiary_entity WHERE odooId = :id LIMIT 1")
    suspend fun findById(id: Int): BeneficiaryEntity?

    @Query("SELECT * FROM beneficiary_entity WHERE odooId = :odooId LIMIT 1")
    suspend fun findByOdooId(odooId: Int): BeneficiaryEntity?

    /**
     * Find ALL beneficiaries with same numeric ID (could be in different branches)
     */
    @Query("SELECT * FROM beneficiary_entity WHERE odooId = :odooId")
    suspend fun findAllByOdooId(odooId: Int): List<BeneficiaryEntity>

    // ==================== FIND BY OTHER FIELDS ====================

    @Query("SELECT * FROM beneficiary_entity WHERE nationalId = :nationalId LIMIT 1")
    suspend fun findByNationalId(nationalId: String): BeneficiaryEntity?

    @Query("SELECT * FROM beneficiary_entity WHERE phoneNumber = :phoneNumber LIMIT 1")
    suspend fun findByPhoneNumber(phoneNumber: String): BeneficiaryEntity?

    /**
     * Find beneficiary by full code OR numeric id (backward compatible).
     */
    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE UPPER(fullCode) = UPPER(:code) 
           OR CAST(odooId AS TEXT) = :code
        LIMIT 1
    """)
    suspend fun findByCodeOrId(code: String): BeneficiaryEntity?

    // ==================== BRANCH QUERIES ====================

    @Query("SELECT * FROM beneficiary_entity WHERE branchId = :branchId ORDER BY name ASC")
    suspend fun getBeneficiariesByBranch(branchId: String): List<BeneficiaryEntity>

    @Query("SELECT * FROM beneficiary_entity WHERE branchId = :branchId ORDER BY name ASC")
    fun getBeneficiariesByBranchFlow(branchId: String): Flow<List<BeneficiaryEntity>>

    @Query("SELECT * FROM beneficiary_entity WHERE fullCode LIKE :prefix || '%' ORDER BY name ASC")
    suspend fun getBeneficiariesByPrefix(prefix: String): List<BeneficiaryEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM beneficiary_entity WHERE UPPER(fullCode) = UPPER(:fullCode))")
    suspend fun fullCodeExists(fullCode: String): Boolean

    @Query("SELECT COUNT(*) FROM beneficiary_entity WHERE branchId = :branchId")
    suspend fun countByBranch(branchId: String): Int

    @Query("""
        SELECT MAX(CAST(SUBSTR(fullCode, LENGTH(:prefix) + 1) AS INTEGER)) 
        FROM beneficiary_entity 
        WHERE fullCode LIKE :prefix || '%'
    """)
    suspend fun getMaxCodeNumberForPrefix(prefix: String): Int?

    // ==================== CODE RANGE FILTERING ====================

    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
        ORDER BY name ASC
    """)
    suspend fun getBeneficiariesInCodeRange(codeStart: Int, codeEnd: Int): List<BeneficiaryEntity>

    // SPRINT 16: Get beneficiaries by branchId
    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE branchId = :branchId
        ORDER BY name ASC
    """)
    suspend fun getAllByBranchId(branchId: String): List<BeneficiaryEntity>

    // SPRINT 16: Get beneficiaries by fullCode prefix (more reliable)
    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE UPPER(fullCode) LIKE UPPER(:prefix) || '%'
        ORDER BY name ASC
    """)
    suspend fun getAllByPrefix(prefix: String): List<BeneficiaryEntity>

    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
        ORDER BY name ASC
    """)
    fun getBeneficiariesInCodeRangeFlow(codeStart: Int, codeEnd: Int): Flow<List<BeneficiaryEntity>>

    @Query("""
        SELECT COUNT(*) FROM beneficiary_entity 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
    """)
    suspend fun countInCodeRange(codeStart: Int, codeEnd: Int): Int

    // SPRINT 16: Filter by branchId
    @Query("""
        SELECT COUNT(*) FROM beneficiary_entity 
        WHERE branchId = :branchId
    """)
    suspend fun countByBranchId(branchId: String): Int

    // SPRINT 16: Filter by fullCode prefix (for when branchId is NULL)
    @Query("""
        SELECT COUNT(*) FROM beneficiary_entity 
        WHERE UPPER(fullCode) LIKE UPPER(:prefix) || '%'
    """)
    suspend fun countByPrefix(prefix: String): Int

    @Query("""
        SELECT COALESCE(SUM(count), 0) FROM beneficiary_entity 
        WHERE odooId >= :codeStart AND odooId <= :codeEnd
    """)
    suspend fun sumMealsInCodeRange(codeStart: Int, codeEnd: Int): Int

    // SPRINT 16: Filter by branchId
    @Query("""
        SELECT COALESCE(SUM(count), 0) FROM beneficiary_entity 
        WHERE branchId = :branchId
    """)
    suspend fun sumMealsByBranchId(branchId: String): Int

    // SPRINT 16: Filter by fullCode prefix (for when branchId is NULL)
    @Query("""
        SELECT COALESCE(SUM(count), 0) FROM beneficiary_entity 
        WHERE UPPER(fullCode) LIKE UPPER(:prefix) || '%'
    """)
    suspend fun sumMealsByPrefix(prefix: String): Int

    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE (odooId >= :codeStart AND odooId <= :codeEnd)
        AND (name LIKE '%' || :query || '%' 
           OR fullCode LIKE '%' || :query || '%'
           OR CAST(odooId AS TEXT) LIKE '%' || :query || '%'
           OR nationalId LIKE '%' || :query || '%'
           OR phoneNumber LIKE '%' || :query || '%')
        ORDER BY name ASC
        LIMIT :limit
    """)
    suspend fun searchBeneficiariesInCodeRange(
        query: String,
        codeStart: Int,
        codeEnd: Int,
        limit: Int = 50
    ): List<BeneficiaryEntity>

    // ==================== SEARCH ====================

    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE name LIKE '%' || :query || '%' 
           OR fullCode LIKE '%' || :query || '%'
           OR CAST(odooId AS TEXT) LIKE '%' || :query || '%'
           OR nationalId LIKE '%' || :query || '%'
           OR phoneNumber LIKE '%' || :query || '%'
        ORDER BY name ASC
        LIMIT :limit
    """)
    suspend fun searchBeneficiaries(query: String, limit: Int = 50): List<BeneficiaryEntity>

    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE name LIKE '%' || :query || '%' 
           OR fullCode LIKE '%' || :query || '%'
           OR CAST(odooId AS TEXT) LIKE '%' || :query || '%'
        ORDER BY name ASC
    """)
    fun searchBeneficiariesFlow(query: String): Flow<List<BeneficiaryEntity>>

    // ==================== LEGACY CODE QUERIES ====================

    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE fullCode IS NULL 
           OR fullCode = '' 
           OR fullCode GLOB '[0-9]*'
        ORDER BY odooId ASC
    """)
    suspend fun getLegacyBeneficiaries(): List<BeneficiaryEntity>

    @Query("""
        SELECT COUNT(*) FROM beneficiary_entity 
        WHERE fullCode IS NULL 
           OR fullCode = '' 
           OR fullCode GLOB '[0-9]*'
    """)
    suspend fun countLegacyBeneficiaries(): Int

    // ==================== INSERTS ====================

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(beneficiary: BeneficiaryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(beneficiaries: List<BeneficiaryEntity>)

    // ==================== UPDATES ====================

    @Update
    suspend fun update(beneficiary: BeneficiaryEntity)

    /**
     * Update fullCode - finds by old fullCode
     */
    @Query("UPDATE beneficiary_entity SET fullCode = :newFullCode WHERE fullCode = :oldFullCode")
    suspend fun updateFullCode(oldFullCode: String, newFullCode: String)

    /**
     * Update fullCode by odooId (backward compatibility)
     */
    @Query("UPDATE beneficiary_entity SET fullCode = :fullCode WHERE odooId = :odooId")
    suspend fun updateFullCodeByOdooId(odooId: Int, fullCode: String)

    /**
     * Update branch assignment - finds by fullCode
     */
    @Query("""
        UPDATE beneficiary_entity 
        SET branchId = :branchId, 
            branchName = :branchName,
            fullCode = :newFullCode
        WHERE fullCode = :oldFullCode
    """)
    suspend fun updateBranchAssignment(oldFullCode: String, branchId: String, branchName: String, newFullCode: String)

    /**
     * Update branch assignment by odooId (backward compatibility)
     */
    @Query("""
        UPDATE beneficiary_entity 
        SET branchId = :branchId, 
            branchName = :branchName,
            fullCode = :newFullCode
        WHERE odooId = :odooId
    """)
    suspend fun updateBranchAssignmentByOdooId(odooId: Int, branchId: String, branchName: String, newFullCode: String)

    /**
     * Update tracking info - finds by fullCode
     */
    @Query("""
        UPDATE beneficiary_entity 
        SET updatedBy = :updatedBy, 
            updatedByName = :updatedByName,
            updatedAt = :updatedAt
        WHERE fullCode = :fullCode
    """)
    suspend fun updateTrackingInfo(fullCode: String, updatedBy: String?, updatedByName: String?, updatedAt: String?)

    /**
     * Update tracking info by odooId (backward compatibility)
     */
    @Query("""
        UPDATE beneficiary_entity 
        SET updatedBy = :updatedBy, 
            updatedByName = :updatedByName,
            updatedAt = :updatedAt
        WHERE odooId = :odooId
    """)
    suspend fun updateTrackingInfoByOdooId(odooId: Int, updatedBy: String?, updatedByName: String?, updatedAt: String?)

    // ==================== DELETES ====================

    @Delete
    suspend fun delete(beneficiary: BeneficiaryEntity)

    @Query("DELETE FROM beneficiary_entity WHERE fullCode = :fullCode")
    suspend fun deleteByFullCode(fullCode: String)

    @Query("DELETE FROM beneficiary_entity WHERE odooId = :odooId")
    suspend fun deleteByOdooId(odooId: Int)

    /**
     * Backward compatible - deletes by odooId
     */
    @Query("DELETE FROM beneficiary_entity WHERE odooId = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM beneficiary_entity")
    suspend fun deleteAll()

    // ==================== EXISTS CHECKS ====================

    @Query("SELECT EXISTS(SELECT 1 FROM beneficiary_entity WHERE odooId = :id)")
    suspend fun exists(id: Int): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM beneficiary_entity WHERE nationalId = :nationalId)")
    suspend fun nationalIdExists(nationalId: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM beneficiary_entity WHERE phoneNumber = :phoneNumber)")
    suspend fun phoneExists(phoneNumber: String): Boolean

    // ==================== COUNT ====================

    @Query("SELECT COUNT(*) FROM beneficiary_entity")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM beneficiary_entity WHERE branchId = :branchId")
    suspend fun countInBranch(branchId: String): Int

    // ==================== GROUP QUERIES ====================

    @Query("SELECT * FROM beneficiary_entity WHERE groupId = :groupId ORDER BY name ASC")
    suspend fun getByGroupId(groupId: Int): List<BeneficiaryEntity>

    @Query("SELECT COUNT(*) FROM beneficiary_entity WHERE groupId = :groupId")
    suspend fun countInGroup(groupId: Int): Int

    @Query("SELECT SUM(count) FROM beneficiary_entity WHERE groupId = :groupId")
    suspend fun getTotalMealsInGroup(groupId: Int): Int?

    @Query("""
        SELECT * FROM beneficiary_entity 
        WHERE groupId = :groupId 
        AND odooId >= :codeStart AND odooId <= :codeEnd
        ORDER BY name ASC
    """)
    suspend fun getGroupMembersInCodeRange(groupId: Int, codeStart: Int, codeEnd: Int): List<BeneficiaryEntity>

    /**
     * Update group assignment by fullCode
     */
    @Query("UPDATE beneficiary_entity SET groupId = :groupId, groupName = :groupName WHERE fullCode = :fullCode")
    suspend fun updateGroup(fullCode: String, groupId: Int?, groupName: String?)

    /**
     * Update group assignment by odooId (backward compatibility)
     */
    @Query("UPDATE beneficiary_entity SET groupId = :groupId, groupName = :groupName WHERE odooId = :odooId")
    suspend fun updateGroupByOdooId(odooId: Int, groupId: Int?, groupName: String?)

    // Alias for updateGroupByOdooId - used by some ViewModels
    @Query("UPDATE beneficiary_entity SET groupId = :groupId, groupName = :groupName WHERE odooId = :userId")
    suspend fun updateUserGroup(userId: Int, groupId: Int?, groupName: String?)

    // ==================== BATCH GROUP TOTALS (PERFORMANCE OPTIMIZATION) ====================

    /**
     * Get all group meal totals in a single query.
     * Returns list of (groupId, totalMeals) pairs.
     *
     * PERFORMANCE: Replaces N separate queries with 1 query
     * Before: for each group { getTotalMealsInGroup(groupId) } = N queries
     * After:  getGroupTotalsRaw() = 1 query
     *
     * For 50 groups: 50 queries → 1 query = ~50x faster
     */
    @Query("""
        SELECT groupId, COALESCE(SUM(count), 0) as totalMeals 
        FROM beneficiary_entity 
        WHERE groupId IS NOT NULL 
        GROUP BY groupId
    """)
    suspend fun getGroupTotalsRaw(): List<GroupTotalResult>

    // ==================== UTILITY ====================

    @Query("SELECT fullCode FROM beneficiary_entity")
    suspend fun getAllFullCodes(): List<String>

    /**
     * Find users by name containing search term (partial match)
     * Uses LIKE query for flexible search
     */
    @Query("SELECT * FROM beneficiary_entity WHERE name LIKE :searchTerm ORDER BY name ASC LIMIT 50")
    suspend fun findByNameContaining(searchTerm: String): List<BeneficiaryEntity>

    /**
     * Find user by exact name match (case insensitive)
     */
    @Query("SELECT * FROM beneficiary_entity WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByNameExact(name: String): BeneficiaryEntity?

    /**
     * Find users by name starting with search term
     */
    @Query("SELECT * FROM beneficiary_entity WHERE name LIKE :prefix || '%' ORDER BY name ASC LIMIT 20")
    suspend fun findByNameStartingWith(prefix: String): List<BeneficiaryEntity>

}

/**
 * Data class for batch group totals query result.
 * Used by getGroupTotalsRaw() for performance optimization.
 */
data class GroupTotalResult(
    @ColumnInfo(name = "groupId") val groupId: Int,
    @ColumnInfo(name = "totalMeals") val totalMeals: Int
)

/**
 * Extension function to convert raw results to Map for easy lookup.
 *
 * Usage in ViewModel:
 * val groupTotals = beneficiariesDao.getGroupTotals()
 * val totalForGroup5 = groupTotals[5] ?: 0
 */
suspend fun BeneficiariesListDao.getGroupTotals(): Map<Int, Int> {
    return getGroupTotalsRaw().associate { it.groupId to it.totalMeals }
}
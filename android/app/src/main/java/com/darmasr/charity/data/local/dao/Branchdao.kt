package com.darmasr.charity.data.local.dao

import androidx.room.*
import com.darmasr.charity.model.BranchEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for Branch database operations.
 */
@Dao
interface BranchDao {

    // ==================== QUERIES ====================

    @Query("SELECT * FROM branches WHERE isActive = 1 ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllActiveBranches(): List<BranchEntity>

    @Query("SELECT * FROM branches WHERE isActive = 1 ORDER BY sortOrder ASC, name ASC")
    fun getAllActiveBranchesFlow(): Flow<List<BranchEntity>>

    @Query("SELECT * FROM branches ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllBranches(): List<BranchEntity>

    @Query("SELECT * FROM branches WHERE branchId = :branchId LIMIT 1")
    suspend fun getBranchById(branchId: String): BranchEntity?

    @Query("SELECT * FROM branches WHERE UPPER(prefix) = UPPER(:prefix) AND isActive = 1 LIMIT 1")
    suspend fun getBranchByPrefix(prefix: String): BranchEntity?

    @Query("SELECT * FROM branches WHERE UPPER(name) = UPPER(:name) OR UPPER(nameAr) = UPPER(:name) LIMIT 1")
    suspend fun getBranchByName(name: String): BranchEntity?

    @Query("SELECT nextCode FROM branches WHERE branchId = :branchId")
    suspend fun getNextCode(branchId: String): Int?

    @Query("SELECT prefix FROM branches WHERE branchId = :branchId")
    suspend fun getPrefix(branchId: String): String?

    // ==================== INSERTS ====================

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBranch(branch: BranchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllBranches(branches: List<BranchEntity>)

    // ==================== UPDATES ====================

    @Update
    suspend fun updateBranch(branch: BranchEntity)

    @Query("UPDATE branches SET nextCode = :nextCode WHERE branchId = :branchId")
    suspend fun updateNextCode(branchId: String, nextCode: Int)

    @Query("UPDATE branches SET prefix = :prefix WHERE branchId = :branchId")
    suspend fun updatePrefix(branchId: String, prefix: String)

    @Query("UPDATE branches SET isActive = :isActive WHERE branchId = :branchId")
    suspend fun setActive(branchId: String, isActive: Boolean)

    // ==================== DELETES ====================

    @Delete
    suspend fun deleteBranch(branch: BranchEntity)

    @Query("DELETE FROM branches WHERE branchId = :branchId")
    suspend fun deleteBranchById(branchId: String)

    @Query("DELETE FROM branches")
    suspend fun deleteAllBranches()

    // ==================== CODE OPERATIONS ====================

    /**
     * Increment nextCode and return the new value.
     * Note: This is a convenience method, but for thread safety,
     * use the repository's generateNextCode which handles synchronization.
     */
    @Query("UPDATE branches SET nextCode = nextCode + 1 WHERE branchId = :branchId")
    suspend fun incrementNextCode(branchId: String)

    /**
     * Get branch that owns a specific code range (legacy).
     */
    @Query("SELECT * FROM branches WHERE :code BETWEEN codeRangeStart AND codeRangeEnd AND isActive = 1 LIMIT 1")
    suspend fun getBranchByLegacyCode(code: Int): BranchEntity?

    // ==================== EXISTS CHECKS ====================

    @Query("SELECT EXISTS(SELECT 1 FROM branches WHERE branchId = :branchId)")
    suspend fun exists(branchId: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM branches WHERE UPPER(prefix) = UPPER(:prefix))")
    suspend fun prefixExists(prefix: String): Boolean

    @Query("SELECT COUNT(*) FROM branches WHERE isActive = 1")
    suspend fun countActiveBranches(): Int

    // Add to BranchDao.kt

    @Query("SELECT COUNT(*) FROM branches WHERE isActive = 1")
    suspend fun getActiveBranchCount(): Int

    @Query("UPDATE branches SET isActive = :isActive WHERE branchId = :branchId")
    suspend fun setBranchActive(branchId: String, isActive: Boolean)

    @Query("""
    SELECT COUNT(*) FROM branches 
    WHERE isActive = 1 
    AND ((:rangeStart BETWEEN codeRangeStart AND codeRangeEnd) 
         OR (:rangeEnd BETWEEN codeRangeStart AND codeRangeEnd)
         OR (codeRangeStart BETWEEN :rangeStart AND :rangeEnd))
""")
    suspend fun countOverlappingCodeRanges(rangeStart: Int, rangeEnd: Int): Int
}
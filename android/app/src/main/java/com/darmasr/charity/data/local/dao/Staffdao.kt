package com.darmasr.charity.data.local.dao

import androidx.room.*
import com.darmasr.charity.model.StaffEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO for Staff table
 * Sprint 14: Branch & Role Enforcement
 *
 * MERGED: Contains all methods from both versions
 * - Original methods for branch management
 * - New deleteStaffById for permanent deletion
 */
@Dao
interface StaffDao {

    // ==================== INSERT ====================

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStaff(staff: StaffEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllStaff(staffList: List<StaffEntity>)

    // ==================== UPDATE ====================

    @Update
    suspend fun updateStaff(staff: StaffEntity)

    @Query("UPDATE staff SET isActive = :isActive WHERE odidUserId = :odidUserId")
    suspend fun setStaffActive(odidUserId: String, isActive: Boolean)

    @Query("UPDATE staff SET role = :role WHERE odidUserId = :odidUserId")
    suspend fun updateRole(odidUserId: String, role: String)

    @Query("UPDATE staff SET branchId = :branchId, branchName = :branchName WHERE odidUserId = :odidUserId")
    suspend fun updateBranch(odidUserId: String, branchId: String?, branchName: String?)

    @Query("UPDATE staff SET branchId = :branchId, branchName = :branchName WHERE odidUserId = :staffId")
    suspend fun updateStaffBranch(staffId: String, branchId: String?, branchName: String?)

    @Query("UPDATE staff SET role = :role WHERE odidUserId = :staffId")
    suspend fun updateStaffRole(staffId: String, role: String)

    // ==================== QUERY - SINGLE ====================

    @Query("SELECT * FROM staff WHERE odidUserId = :odidUserId")
    suspend fun getStaffById(odidUserId: String): StaffEntity?

    @Query("SELECT * FROM staff WHERE username = :username LIMIT 1")
    suspend fun getStaffByUsername(username: String): StaffEntity?

    // ==================== QUERY - LIST ====================

    @Query("SELECT * FROM staff WHERE isActive = 1 ORDER BY displayName ASC")
    suspend fun getAllActiveStaff(): List<StaffEntity>

    @Query("SELECT * FROM staff ORDER BY displayName ASC")
    suspend fun getAllStaff(): List<StaffEntity>

    @Query("SELECT * FROM staff WHERE branchId = :branchId ORDER BY displayName ASC")
    suspend fun getStaffByBranch(branchId: String): List<StaffEntity>

    @Query("SELECT * FROM staff WHERE branchId = :branchId AND isActive = 1 ORDER BY displayName ASC")
    suspend fun getActiveStaffByBranch(branchId: String): List<StaffEntity>

    @Query("SELECT * FROM staff WHERE role = :role AND isActive = 1 ORDER BY displayName ASC")
    suspend fun getStaffByRole(role: String): List<StaffEntity>

    @Query("SELECT * FROM staff WHERE role = 'OWNER' ORDER BY displayName ASC")
    suspend fun getAllOwners(): List<StaffEntity>

    @Query("SELECT * FROM staff WHERE role = 'ADMIN' ORDER BY displayName ASC")
    suspend fun getAllAdmins(): List<StaffEntity>

    // ==================== FLOW (Real-time updates) ====================

    @Query("SELECT * FROM staff WHERE isActive = 1 ORDER BY displayName ASC")
    fun observeAllActiveStaff(): Flow<List<StaffEntity>>

    @Query("SELECT * FROM staff ORDER BY displayName ASC")
    fun observeAllStaff(): Flow<List<StaffEntity>>

    @Query("SELECT * FROM staff WHERE odidUserId = :odidUserId")
    fun observeStaffById(odidUserId: String): Flow<StaffEntity?>

    @Query("SELECT * FROM staff WHERE branchId = :branchId ORDER BY displayName ASC")
    fun observeStaffByBranch(branchId: String): Flow<List<StaffEntity>>

    @Query("SELECT * FROM staff WHERE branchId = :branchId AND isActive = 1 ORDER BY displayName ASC")
    fun observeActiveStaffByBranch(branchId: String): Flow<List<StaffEntity>>

    // ==================== DELETE ====================

    /**
     * Permanently delete a staff member from local database
     * Used after deleting from Firebase
     */
    @Query("DELETE FROM staff WHERE odidUserId = :staffId")
    suspend fun deleteStaffById(staffId: String)

    @Query("DELETE FROM staff WHERE odidUserId = :odidUserId")
    suspend fun deleteStaff(odidUserId: String)

    @Query("DELETE FROM staff")
    suspend fun deleteAllStaff()

    // ==================== COUNT ====================

    @Query("SELECT COUNT(*) FROM staff")
    suspend fun getStaffCount(): Int

    @Query("SELECT COUNT(*) FROM staff WHERE isActive = 1")
    suspend fun getActiveStaffCount(): Int

    /**
     * Count all staff by branch (including inactive)
     * Used by BranchManagementViewModel
     */
    @Query("SELECT COUNT(*) FROM staff WHERE branchId = :branchId")
    suspend fun countStaffByBranch(branchId: String): Int

    @Query("SELECT COUNT(*) FROM staff WHERE branchId = :branchId")
    suspend fun getStaffCountByBranch(branchId: String): Int

    @Query("SELECT COUNT(*) FROM staff WHERE role = :role AND isActive = 1")
    suspend fun getStaffCountByRole(role: String): Int

    // ==================== SEARCH ====================

    @Query("""
        SELECT * FROM staff 
        WHERE displayName LIKE '%' || :query || '%' 
           OR displayNameAr LIKE '%' || :query || '%'
           OR username LIKE '%' || :query || '%'
        ORDER BY displayName ASC
    """)
    suspend fun searchStaff(query: String): List<StaffEntity>

    @Query("""
        SELECT * FROM staff 
        WHERE isActive = 1 
          AND (displayName LIKE '%' || :query || '%' 
           OR displayNameAr LIKE '%' || :query || '%'
           OR username LIKE '%' || :query || '%')
        ORDER BY displayName ASC
    """)
    suspend fun searchActiveStaff(query: String): List<StaffEntity>

    // ==================== EXISTS ====================

    @Query("SELECT EXISTS(SELECT 1 FROM staff WHERE odidUserId = :staffId)")
    suspend fun staffExists(staffId: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM staff WHERE username = :username)")
    suspend fun usernameExists(username: String): Boolean
}
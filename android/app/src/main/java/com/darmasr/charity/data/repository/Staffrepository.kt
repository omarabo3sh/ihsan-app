package com.darmasr.charity.data.repository

import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.StaffRole
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for staff management
 * Sprint 14: Branch & Role Enforcement
 *
 * UPDATED: Added deleteStaff with master owner protection
 * Master Owner ID: SExag70PxweYTMLMCSsIq3Ma8Me2
 *
 * NOTE: Password management uses resetStaffPassword to match AuthRepository
 */
interface StaffRepository {

    companion object {
        /**
         * Master Owner ID - ONLY this user can delete other Owners
         * This is the original owner_darmasr account
         */
        const val MASTER_OWNER_ID = "SExag70PxweYTMLMCSsIq3Ma8Me2"
    }

    // ==================== REAL-TIME LISTENERS ====================

    /**
     * Observe all staff members in real-time
     */
    fun observeAllStaff(): Flow<List<StaffEntity>>

    /**
     * Observe current logged-in staff member in real-time
     */
    fun observeCurrentStaff(): Flow<StaffEntity?>

    /**
     * Start listening to current staff changes in Firebase
     */
    fun startCurrentStaffListener()

    /**
     * Stop listening to current staff changes
     */
    fun stopCurrentStaffListener()

    // ==================== CRUD OPERATIONS ====================

    suspend fun getStaff(odooUserId: String): StaffEntity?
    suspend fun getAllStaff(): List<StaffEntity>
    suspend fun getStaffByBranch(branchId: String): List<StaffEntity>
    suspend fun createStaff(staff: StaffEntity, password: String): Result<StaffEntity>
    suspend fun updateStaff(staff: StaffEntity): Result<Unit>
    suspend fun updateStaffRole(odooUserId: String, role: StaffRole): Result<Unit>
    suspend fun updateStaffBranch(odooUserId: String, branchId: String, branchName: String): Result<Unit>
    suspend fun deactivateStaff(odooUserId: String): Result<Unit>
    suspend fun reactivateStaff(odooUserId: String): Result<Unit>

    // ==================== DELETE OPERATIONS ====================

    /**
     * Permanently delete a staff member
     *
     * RESTRICTIONS:
     * - Cannot delete yourself
     * - Cannot delete master owner (SExag70PxweYTMLMCSsIq3Ma8Me2)
     * - Only master owner can delete other Owners
     * - Any Owner can delete Admin/User
     *
     * This will:
     * 1. Delete from Firebase Realtime Database (/staff/{id})
     * 2. Delete from Firebase Auth (if possible)
     * 3. Delete from local Room database
     *
     * @param staffId The staff's Firebase UID to delete
     * @return Result with Unit on success, or failure with error message
     */
    suspend fun deleteStaff(staffId: String): Result<Unit>

    /**
     * Check if current user can delete the specified staff
     *
     * Rules:
     * - Cannot delete yourself
     * - Cannot delete master owner
     * - Only master owner can delete other Owners
     * - Any Owner can delete Admin/User
     */
    suspend fun canDeleteStaff(staff: StaffEntity): Boolean

    /**
     * Check if current user is the master owner
     */
    fun isMasterOwner(): Boolean

    // ==================== PASSWORD MANAGEMENT ====================

    /**
     * Reset/change staff member's password
     *
     * NOTE: Firebase Auth limitations:
     * - Can directly change password for CURRENT user only
     * - For other users, requires Firebase Admin SDK (server-side)
     *
     * @param odooUserId The staff's Firebase UID
     * @param newPassword The new password (min 6 chars)
     * @param isCurrentUser True if changing own password
     */
    suspend fun resetStaffPassword(
        odooUserId: String,
        newPassword: String,
        isCurrentUser: Boolean = false
    ): Result<Unit>

    // ==================== PERMISSIONS ====================

    suspend fun canManageStaff(): Boolean
    suspend fun canEditStaff(staff: StaffEntity): Boolean
    suspend fun canDeactivateStaff(staff: StaffEntity): Boolean

    // ==================== HELPER ====================

    fun getCurrentUserId(): String?
}
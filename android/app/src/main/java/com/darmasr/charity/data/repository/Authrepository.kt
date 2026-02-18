package com.darmasr.charity.data.repository

import com.darmasr.charity.model.AuthState
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.CreateBranchRequest
import com.darmasr.charity.model.SelectedBranch
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.UserRole
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for authentication and staff/branch management
 *
 * UPDATED: Added password change and real-time staff listener methods
 *
 * IMPORTANT:
 * - CreateBranchRequest is defined in model/BranchEntity.kt
 * - SelectedBranch is defined in model/BranchEntity.kt
 * - AuthState is defined in model/AuthState.kt
 * Do NOT duplicate them here to avoid conflicts.
 */
interface AuthRepository {

    // ==================== AUTHENTICATION ====================

    /**
     * Login with username and password
     * @param username The username (will be converted to email: username@charity.local)
     * @param password The password
     * @return LoginResult indicating success or failure
     */
    suspend fun login(username: String, password: String): LoginResult

    /**
     * Logout the current user
     */
    suspend fun logout()

    /**
     * Check if user is currently logged in
     */
    fun isLoggedIn(): Boolean

    /**
     * Check and restore auth state on app launch
     */
    suspend fun checkAuthState()

    /**
     * Get the currently logged in staff member
     */
    suspend fun getCurrentStaff(): StaffEntity?

    /**
     * Flow of current staff member
     */
    fun getCurrentStaffFlow(): Flow<StaffEntity?>

    /**
     * Flow of authentication state
     */
    fun getAuthStateFlow(): Flow<AuthState>

    // ==================== REAL-TIME STAFF LISTENER ====================

    /**
     * Start listening to current staff changes in Firebase
     * This ensures role/branch changes are reflected immediately without logout
     * Call this on app start/login
     */
    fun startCurrentStaffListener()

    /**
     * Stop listening to current staff changes
     * Call this on logout/app destroy
     */
    fun stopCurrentStaffListener()

    // ==================== BRANCH SELECTION ====================

    /**
     * Set the selected branch for the current session
     * NOTE: SelectedBranch is defined in model/BranchEntity.kt
     */
    suspend fun setSelectedBranch(branch: SelectedBranch)

    /**
     * Get the selected branch flow
     */
    fun getSelectedBranchFlow(): Flow<SelectedBranch?>

    /**
     * Get the currently selected branch
     */
    suspend fun getSelectedBranch(): SelectedBranch?

    // ==================== STAFF MANAGEMENT ====================

    /**
     * Create a new staff member (Owner only)
     */
    suspend fun createStaff(request: CreateStaffRequest): Result<StaffEntity>

    /**
     * Update staff member details (Owner only)
     */
    suspend fun updateStaff(staff: StaffEntity): Result<Unit>

    /**
     * Deactivate a staff member (Owner only)
     */
    suspend fun deactivateStaff(odidUserId: String): Result<Unit>

    /**
     * Reactivate a staff member (Owner only)
     */
    suspend fun reactivateStaff(odidUserId: String): Result<Unit>

    /**
     * Reset/change staff member's password
     *
     * NOTE: Firebase Auth limitation - can only directly change YOUR OWN password.
     * For other users, this will fail unless you have a backend with Admin SDK.
     *
     * @param odidUserId The staff's Firebase UID
     * @param newPassword The new password (min 6 chars)
     * @param isCurrentUser True if changing own password (can be done directly)
     * @return Result.success if password changed, Result.failure with error message
     */
    suspend fun resetStaffPassword(
        odidUserId: String,
        newPassword: String,
        isCurrentUser: Boolean = false
    ): Result<Unit>

    /**
     * Get all staff members
     */
    suspend fun getAllStaff(): List<StaffEntity>

    /**
     * Get staff members for a specific branch
     */
    suspend fun getStaffByBranch(branchId: String): List<StaffEntity>

    // ==================== BRANCH MANAGEMENT ====================

    /**
     * Get all branches
     */
    suspend fun getAllBranches(): List<BranchEntity>

    /**
     * Flow of all branches (real-time updates)
     */
    fun getBranchesFlow(): Flow<List<BranchEntity>>

    /**
     * Get branch by ID
     */
    suspend fun getBranchById(branchId: String): BranchEntity?

    /**
     * Get branch by beneficiary code
     */
    suspend fun getBranchByCode(code: Int): BranchEntity?

    /**
     * Create a new branch (Owner only)
     * NOTE: CreateBranchRequest is defined in model/BranchEntity.kt
     */
    suspend fun createBranch(request: CreateBranchRequest): Result<BranchEntity>

    /**
     * Update branch details (Owner only)
     */
    suspend fun updateBranch(branch: BranchEntity): Result<Unit>

    /**
     * Deactivate a branch (Owner only)
     */
    suspend fun deactivateBranch(branchId: String): Result<Unit>
}

/**
 * Result of login attempt
 */
sealed class LoginResult {
    data class Success(val staff: StaffEntity) : LoginResult()
    data class Error(val message: String, val messageAr: String? = null) : LoginResult()
}

/**
 * Request to create a new staff member
 */
data class CreateStaffRequest(
    val username: String,
    val password: String,
    val displayName: String,
    val displayNameAr: String? = null,
    val role: UserRole,
    val branchId: String? = null,
    val branchName: String? = null
)

// ============================================================
// NOTE: These classes are defined in model/BranchEntity.kt:
// - CreateBranchRequest
// - SelectedBranch
//
// And AuthState is defined in model/AuthState.kt
// ============================================================
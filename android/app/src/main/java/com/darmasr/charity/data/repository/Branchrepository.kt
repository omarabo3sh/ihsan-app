package com.darmasr.charity.data.repository

import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.BranchSummary
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for branch operations including code generation.
 *
 * UPDATED: Added hardDeleteBranch for permanent deletion
 */
interface BranchRepository {

    // ==================== BRANCH QUERIES ====================

    /**
     * Get all active branches.
     */
    suspend fun getAllBranches(): List<BranchEntity>

    /**
     * Get all active branches as Flow.
     */
    fun getAllBranchesFlow(): Flow<List<BranchEntity>>

    /**
     * Get branch by ID.
     */
    suspend fun getBranchById(branchId: String): BranchEntity?

    /**
     * Get branch by prefix.
     */
    suspend fun getBranchByPrefix(prefix: String): BranchEntity?

    /**
     * Get all branches as summaries (for dropdowns).
     */
    suspend fun getBranchSummaries(): List<BranchSummary>

    // ==================== CODE GENERATION ====================

    /**
     * Generate the next available full code for a branch.
     * Increments the branch's nextCode value.
     *
     * @param branchId Branch ID
     * @return Generated full code (e.g., "DMQ260001") or null if branch not found
     */
    suspend fun generateNextCode(branchId: String): String?

    /**
     * Preview the next code without incrementing.
     *
     * @param branchId Branch ID
     * @return Preview of next code or null if branch not found
     */
    suspend fun previewNextCode(branchId: String): String?

    /**
     * Get the current nextCode value for a branch.
     */
    suspend fun getNextCodeNumber(branchId: String): Int?

    /**
     * Manually set the nextCode for a branch (admin use).
     */
    suspend fun setNextCode(branchId: String, nextCode: Int)

    // ==================== CODE VALIDATION ====================

    /**
     * Check if a full code already exists.
     */
    suspend fun isCodeTaken(fullCode: String): Boolean

    /**
     * Find which branch owns a code (by prefix).
     */
    suspend fun findBranchByCode(fullCode: String): BranchEntity?

    /**
     * Validate that a code belongs to a specific branch.
     */
    suspend fun validateCodeBelongsToBranch(fullCode: String, branchId: String): Boolean

    // ==================== BRANCH CRUD ====================

    /**
     * Create a new branch.
     */
    suspend fun createBranch(branch: BranchEntity)

    /**
     * Update an existing branch.
     */
    suspend fun updateBranch(branch: BranchEntity)

    /**
     * Soft delete a branch (set isActive = false).
     * Branch data is preserved for historical records.
     */
    suspend fun deleteBranch(branchId: String)

    /**
     * Hard delete a branch permanently.
     * Removes from both Room and Firebase.
     *
     * WARNING: This is irreversible!
     * Only use when branch has no staff or beneficiaries.
     *
     * @param branchId Branch ID to delete
     * @return Result with success or failure
     */
    suspend fun hardDeleteBranch(branchId: String): Result<Unit>

    // ==================== SYNC ====================

    /**
     * Sync branches from Firebase.
     */
    suspend fun syncBranchesFromFirebase()

    /**
     * Sync local branch changes to Firebase.
     */
    suspend fun syncBranchToFirebase(branch: BranchEntity)
}
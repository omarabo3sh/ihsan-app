package com.darmasr.charity.data.repository

import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.StaffTrackingInfo

/**
 * Repository interface for login and consumption operations
 * Now includes staff/branch tracking, queue management, and fullCode support
 *
 * SPRINT 13 UPDATE: Added loginByFullCode and consumeByFullCode methods
 * SPRINT 15-17 UPDATE: Queue operations now use fullCode as Firebase key
 *
 * KEY CHANGE: All queue operations internally use fullCode to prevent
 * cross-branch collision (e.g., DMQ261170 vs SEEC261170)
 */
interface LoginRepository {

    // ==================== LOGIN BY NUMERIC ID (LEGACY) ====================

    /**
     * Login a user with staff tracking
     * Also adds user to queue automatically
     *
     * @param code User ID code (numeric)
     * @param trackingInfo Staff and branch info for tracking
     * @return BeneficiaryEntity if successful
     */
    suspend fun login(
        code: Int,
        trackingInfo: StaffTrackingInfo? = null
    ): BeneficiaryEntity

    // ==================== SPRINT 13 - LOGIN BY FULL CODE ====================

    /**
     * Login by full code (with prefix, e.g., "DMQ260001")
     * Also supports legacy numeric codes and national ID / phone
     *
     * @param fullCode Full code with prefix, or legacy code, or national ID, or phone
     * @param trackingInfo Staff and branch info for tracking
     * @return BeneficiaryEntity if successful
     */
    suspend fun loginByFullCode(
        fullCode: String,
        trackingInfo: StaffTrackingInfo? = null
    ): BeneficiaryEntity

    // ==================== CONSUME BY NUMERIC ID (LEGACY) ====================

    /**
     * Consume with staff tracking
     * Also marks user as served in queue
     *
     * @param code User ID code (numeric)
     * @param trackingInfo Staff and branch info for tracking
     * @return BeneficiaryEntity if successful
     */
    suspend fun consume(
        code: Int,
        trackingInfo: StaffTrackingInfo? = null
    ): BeneficiaryEntity

    // ==================== SPRINT 13 - CONSUME BY FULL CODE ====================

    /**
     * Consume by full code (with prefix, e.g., "DMQ260001")
     * Also supports legacy numeric codes and national ID / phone
     *
     * @param fullCode Full code with prefix, or legacy code, or national ID, or phone
     * @param trackingInfo Staff and branch info for tracking
     * @return BeneficiaryEntity if successful
     */
    suspend fun consumeByFullCode(
        fullCode: String,
        trackingInfo: StaffTrackingInfo? = null
    ): BeneficiaryEntity

    // ==================== STATUS CHECKS ====================

    /**
     * Check if a user has already consumed today
     */
    suspend fun hasUserConsumedToday(code: Int): Boolean

    /**
     * Check if a user has already logged in today
     */
    suspend fun hasUserLoggedInToday(code: Int): Boolean

    // ==================== QUEUE OPERATIONS ====================

    /**
     * Mark a user as served from the queue
     * Called when serving from queue screen
     *
     * SPRINT 15-17: Internally uses fullCode for Firebase key
     */
    suspend fun serveFromQueue(
        code: Int,
        trackingInfo: StaffTrackingInfo? = null
    ): BeneficiaryEntity

    /**
     * Mark a user as absent in the queue
     *
     * SPRINT 15-17: Internally uses fullCode for Firebase key
     */
    suspend fun markAsAbsent(
        code: Int,
        trackingInfo: StaffTrackingInfo? = null
    )

    /**
     * Return an absent user back to the waiting queue
     *
     * SPRINT 15-17: Internally uses fullCode for Firebase key
     */
    suspend fun returnToQueue(code: Int)

    /**
     * Get user's current queue status
     *
     * SPRINT 15-17: Looks up by fullCode
     */
    suspend fun getQueueStatus(code: Int): QueueEntity?

    // ==================== SPRINT 13 - SEARCH BY CODE ====================

    /**
     * Find user by any code type (prefix code, numeric, national ID, phone)
     *
     * SPRINT 15-17 NOTE: When prefix code is provided, requires EXACT match
     * (no longer falls back to numeric part to prevent cross-branch collision)
     *
     * @param code Code to search (any format)
     * @return User if found, null otherwise
     */
    suspend fun findUserByCode(code: String): BeneficiaryEntity?
}
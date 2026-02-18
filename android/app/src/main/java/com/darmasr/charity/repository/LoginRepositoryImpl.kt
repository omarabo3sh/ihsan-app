package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.repository.AttendanceSyncRepository
import com.darmasr.charity.data.repository.LoginRepository
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.model.AttendanceEntity
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.StaffTrackingInfo
import com.darmasr.charity.util.CodeParser
import com.darmasr.charity.util.QRScannerHelper
import com.darmasr.charity.util.time
import javax.inject.Inject

/**
 * LoginRepositoryImpl with Google Sheets as source of truth
 * Includes staff/branch tracking, queue management, and Sprint 13 fullCode support
 *
 * SPRINT 13 UPDATE: Added loginByFullCode, consumeByFullCode, findUserByCode methods
 * SPRINT 15-17 UPDATE: Queue operations now use fullCode instead of numeric ID
 * SPRINT 15-17 FIX: All DAO queries now use fullCode to prevent cross-branch collisions
 * SPRINT 15-17 FIX: AttendanceEntity constructor updated - fullCode is PK, odooId replaces id
 *
 * CRITICAL FIX: All queue operations and local DB queries now use fullCode to prevent
 * cross-branch collision where DMQ261170 and SEEC261170 both have numeric ID 261170.
 */
class LoginRepositoryImpl @Inject constructor(
    private val beneficiariesListDao: BeneficiariesListDao,
    private val attendanceLogDao: AttendanceLogDao,
    private val sharedPreferencesHandler: SharedPreferencesHandler,
    private val attendanceSyncRepository: AttendanceSyncRepository,
    private val queueRepository: QueueRepository
) : LoginRepository {

    companion object {
        private const val TAG = "LoginRepositoryImpl"
    }

    // ==================== LOGIN BY NUMERIC ID (LEGACY) ====================

    override suspend fun login(
        code: Int,
        trackingInfo: StaffTrackingInfo?
    ): BeneficiaryEntity {
        val user = beneficiariesListDao.findByOdooId(code)
            ?: throw NullPointerException("User not found")

        return performLogin(user, trackingInfo)
    }

    // ==================== SPRINT 13 - LOGIN BY FULL CODE ====================

    override suspend fun loginByFullCode(
        fullCode: String,
        trackingInfo: StaffTrackingInfo?
    ): BeneficiaryEntity {
        Log.d(TAG, "Login attempt with full code: $fullCode")

        val user = findUserByCode(fullCode)
            ?: throw NullPointerException("User not found: $fullCode")

        return performLogin(user, trackingInfo)
    }

    // ==================== CONSUME BY NUMERIC ID (LEGACY) ====================

    override suspend fun consume(
        code: Int,
        trackingInfo: StaffTrackingInfo?
    ): BeneficiaryEntity {
        val user = beneficiariesListDao.findByOdooId(code)
            ?: throw NullPointerException("User not found")

        return performConsume(user, trackingInfo)
    }

    // ==================== SPRINT 13 - CONSUME BY FULL CODE ====================

    override suspend fun consumeByFullCode(
        fullCode: String,
        trackingInfo: StaffTrackingInfo?
    ): BeneficiaryEntity {
        Log.d(TAG, "Consume attempt with full code: $fullCode")

        val user = findUserByCode(fullCode)
            ?: throw NullPointerException("User not found: $fullCode")

        return performConsume(user, trackingInfo)
    }

    // ==================== INTERNAL - PERFORM LOGIN ====================

    private suspend fun performLogin(
        user: BeneficiaryEntity,
        trackingInfo: StaffTrackingInfo?
    ): BeneficiaryEntity {
        // Validate user has fullCode
        val userFullCode = user.fullCode
        if (userFullCode.isNullOrBlank()) {
            Log.e(TAG, "User ${user.odooId} has no fullCode - cannot login")
            throw IllegalStateException("User has no fullCode assigned")
        }

        // Check Google Sheets - source of truth
        Log.d(TAG, "Checking Google Sheets for user ${user.odooId} login status...")
        val sheetsStatus = attendanceSyncRepository.checkUserStatusByFullCode(userFullCode)

        if (sheetsStatus.error != null) {
            Log.w(TAG, "Could not check sheets: ${sheetsStatus.error}, falling back to local check")
            // SPRINT 15-17 FIX: Use findByFullCode instead of findById
            val localRecord = attendanceLogDao.findByFullCode(userFullCode)
            if (localRecord != null && !localRecord.loginTime.isNullOrBlank()) {
                throw Exception("User already logged in today")
            }
        } else if (sheetsStatus.hasLoggedIn) {
            Log.d(TAG, "User ${user.odooId} already logged in today (from sheets)")
            throw Exception("User already logged in today - تم تسجيل الحضور بالفعل")
        }

        // Login to Google Sheets with tracking info
        Log.d(TAG, "Logging user ${user.odooId} ($userFullCode) to Google Sheets...")
        val loginResponse = attendanceSyncRepository.loginUserToSheets(
            userId = user.odooId,
            userName = user.name ?: "Unknown",
            mealCount = user.count,
            staffId = trackingInfo?.staffId,
            staffName = trackingInfo?.staffName,
            branchId = trackingInfo?.branchId,
            branchName = trackingInfo?.branchName,
            fullCode = userFullCode
        )

        if (!loginResponse.success) {
            if (loginResponse.hasLoggedIn) {
                throw Exception("User already logged in today - تم تسجيل الحضور بالفعل")
            }
            Log.e(TAG, "Failed to login to sheets: ${loginResponse.error}")
        }

        // Save to local DB with tracking info AND fullCode
        val loginTime = loginResponse.loginTime ?: time()
        val isHomeBranch = user.branchId == null || user.branchId == trackingInfo?.branchId

        // SPRINT 15-17 FIX: Updated AttendanceEntity constructor
        // - fullCode is now the primary key (first parameter)
        // - odooId replaces the old 'id' parameter
        val attendanceEntity = AttendanceEntity(
            fullCode = userFullCode.uppercase(),  // ✅ PRIMARY KEY - REQUIRED
            odooId = user.odooId,                 // ✅ Changed from 'id' to 'odooId'
            userName = user.name ?: "Unknown",
            count = user.count,
            loginTime = loginTime,
            consumptionTime = null,
            loggedByStaffId = trackingInfo?.staffId,
            loggedByStaffName = trackingInfo?.staffName,
            loggedAtBranchId = trackingInfo?.branchId,
            loggedAtBranchName = trackingInfo?.branchName,
            userHomeBranchId = user.branchId,
            isHomeBranch = isHomeBranch
        )

        // SPRINT 15-17 FIX: Use findByFullCode instead of findById
        val existingRecord = attendanceLogDao.findByFullCode(userFullCode)
        if (existingRecord == null) {
            attendanceLogDao.insert(attendanceEntity)
        }

        // Update counters
        sharedPreferencesHandler.updateLoginBeneficiariesCounts(user.count)

        // Add to Queue - SPRINT 15-17: Pass user with fullCode, repository uses fullCode as key
        try {
            Log.d(TAG, "Adding user $userFullCode to queue...")
            val queueResult = queueRepository.addToQueue(user, trackingInfo)
            if (queueResult.isSuccess) {
                Log.d(TAG, "User $userFullCode added to queue successfully")
            } else {
                Log.w(TAG, "Failed to add user $userFullCode to queue: ${queueResult.exceptionOrNull()?.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error adding user to queue (non-fatal)", e)
        }

        Log.d(TAG, "User ${user.odooId} ($userFullCode) logged in successfully")
        return user
    }

    // ==================== INTERNAL - PERFORM CONSUME ====================

    private suspend fun performConsume(
        user: BeneficiaryEntity,
        trackingInfo: StaffTrackingInfo?
    ): BeneficiaryEntity {
        // Validate user has fullCode
        val userFullCode = user.fullCode
        if (userFullCode.isNullOrBlank()) {
            Log.e(TAG, "User ${user.odooId} has no fullCode - cannot consume")
            throw IllegalStateException("User has no fullCode assigned")
        }

        // Check Google Sheets - SOURCE OF TRUTH
        Log.d(TAG, "Checking Google Sheets for user ${user.odooId} consumption status...")
        val sheetsStatus = attendanceSyncRepository.checkUserStatusByFullCode(userFullCode)

        if (sheetsStatus.error != null) {
            Log.w(TAG, "Could not check sheets: ${sheetsStatus.error}, falling back to local check")
            // SPRINT 15-17 FIX: Use findByFullCode instead of findById
            val localRecord = attendanceLogDao.findByFullCode(userFullCode)
            if (localRecord != null && !localRecord.consumptionTime.isNullOrBlank()) {
                throw Exception("User already consumed today")
            }
        } else if (sheetsStatus.hasConsumed) {
            Log.d(TAG, "User ${user.odooId} already consumed today (from sheets)")
            throw Exception("User already consumed today - تم استلام الوجبة بالفعل")
        }

        // Consume in Google Sheets with tracking info
        Log.d(TAG, "Consuming user ${user.odooId} ($userFullCode) in Google Sheets...")
        val consumeResponse = attendanceSyncRepository.consumeUserToSheets(
            userId = user.odooId,
            userName = user.name ?: "Unknown",
            mealCount = user.count,
            collectedById = user.odooId,
            collectedByName = "Self",
            staffId = trackingInfo?.staffId,
            staffName = trackingInfo?.staffName,
            branchId = trackingInfo?.branchId,
            branchName = trackingInfo?.branchName,
            fullCode = userFullCode
        )

        if (!consumeResponse.success) {
            if (consumeResponse.hasConsumed) {
                throw Exception("User already consumed today - تم استلام الوجبة بالفعل")
            }
            Log.e(TAG, "Failed to consume in sheets: ${consumeResponse.error}")
        }

        // Save to local DB with tracking info AND fullCode
        val consumptionTime = consumeResponse.consumptionTime ?: time()
        // SPRINT 15-17 FIX: Use findByFullCode instead of findById
        val existingRecord = attendanceLogDao.findByFullCode(userFullCode)
        val isHomeBranch = user.branchId == null || user.branchId == trackingInfo?.branchId

        if (existingRecord == null) {
            // No local record - create new one (auto-login case)
            // SPRINT 15-17 FIX: Updated AttendanceEntity constructor
            val attendanceEntity = AttendanceEntity(
                fullCode = userFullCode.uppercase(),  // ✅ PRIMARY KEY - REQUIRED
                odooId = user.odooId,                 // ✅ Changed from 'id' to 'odooId'
                userName = user.name ?: "Unknown",
                count = user.count,
                loginTime = consumeResponse.loginTime ?: consumptionTime,
                consumptionTime = consumptionTime,
                loggedByStaffId = trackingInfo?.staffId,
                loggedByStaffName = trackingInfo?.staffName,
                loggedAtBranchId = trackingInfo?.branchId,
                loggedAtBranchName = trackingInfo?.branchName,
                consumedByStaffId = trackingInfo?.staffId,
                consumedByStaffName = trackingInfo?.staffName,
                consumedAtBranchId = trackingInfo?.branchId,
                consumedAtBranchName = trackingInfo?.branchName,
                userHomeBranchId = user.branchId,
                isHomeBranch = isHomeBranch
            )
            attendanceLogDao.insert(attendanceEntity)

            // If auto-login happened, update login counter too
            if (consumeResponse.autoLogin) {
                sharedPreferencesHandler.updateLoginBeneficiariesCounts(user.count)

                // Also add to queue if auto-login
                try {
                    queueRepository.addToQueue(user, trackingInfo)
                } catch (e: Exception) {
                    Log.e(TAG, "Error adding auto-login user to queue", e)
                }
            }
        } else {
            // SPRINT 15-17 FIX: Use updateRecordByFullCode instead of updateRecordWithTracking
            attendanceLogDao.updateRecordByFullCode(
                fullCode = userFullCode,
                consumptionTime = consumptionTime,
                consumedByStaffId = trackingInfo?.staffId,
                consumedByStaffName = trackingInfo?.staffName,
                consumedAtBranchId = trackingInfo?.branchId,
                consumedAtBranchName = trackingInfo?.branchName,
                isHomeBranch = isHomeBranch
            )
        }

        // Update consumption counter
        sharedPreferencesHandler.updateConsumptionBeneficiariesCounts(user.count)

        // Mark as Served in Queue - SPRINT 15-17: Use fullCode instead of numeric ID
        try {
            Log.d(TAG, "Marking user $userFullCode as served in queue...")
            val serveResult = queueRepository.markAsServed(userFullCode, trackingInfo)
            if (serveResult.isSuccess) {
                Log.d(TAG, "User $userFullCode marked as served in queue")
            } else {
                Log.w(TAG, "Failed to mark user $userFullCode as served: ${serveResult.exceptionOrNull()?.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error marking as served in queue (non-fatal)", e)
        }

        Log.d(TAG, "User ${user.odooId} ($userFullCode) consumed successfully")
        return user
    }

    // ==================== QUEUE OPERATIONS (SPRINT 15-17: Now use fullCode) ====================

    override suspend fun serveFromQueue(
        code: Int,
        trackingInfo: StaffTrackingInfo?
    ): BeneficiaryEntity {
        return consume(code, trackingInfo)
    }

    /**
     * SPRINT 15-17: Serve from queue using fullCode
     */
    suspend fun serveFromQueueByFullCode(
        fullCode: String,
        trackingInfo: StaffTrackingInfo?
    ): BeneficiaryEntity {
        return consumeByFullCode(fullCode, trackingInfo)
    }

    /**
     * Mark user as absent in queue
     * SPRINT 15-17: Updated to use fullCode
     */
    override suspend fun markAsAbsent(
        code: Int,
        trackingInfo: StaffTrackingInfo?
    ) {
        // Get fullCode from beneficiary
        val user = beneficiariesListDao.findByOdooId(code)
        val fullCode = user?.fullCode
            ?: throw IllegalStateException("User $code not found or has no fullCode")

        Log.d(TAG, "Marking user $fullCode as absent...")
        val result = queueRepository.markAsAbsent(fullCode, trackingInfo)
        if (result.isFailure) {
            throw result.exceptionOrNull() ?: Exception("Failed to mark as absent")
        }
        Log.d(TAG, "User $fullCode marked as absent successfully")
    }

    /**
     * SPRINT 15-17: Mark as absent using fullCode directly
     */
    suspend fun markAsAbsentByFullCode(
        fullCode: String,
        trackingInfo: StaffTrackingInfo?
    ) {
        Log.d(TAG, "Marking user $fullCode as absent...")
        val result = queueRepository.markAsAbsent(fullCode, trackingInfo)
        if (result.isFailure) {
            throw result.exceptionOrNull() ?: Exception("Failed to mark as absent")
        }
        Log.d(TAG, "User $fullCode marked as absent successfully")
    }

    /**
     * Return user to queue
     * SPRINT 15-17: Updated to use fullCode
     */
    override suspend fun returnToQueue(code: Int) {
        // Get fullCode from beneficiary
        val user = beneficiariesListDao.findByOdooId(code)
        val fullCode = user?.fullCode
            ?: throw IllegalStateException("User $code not found or has no fullCode")

        Log.d(TAG, "Returning user $fullCode to queue...")
        val result = queueRepository.returnToQueue(fullCode)
        if (result.isFailure) {
            throw result.exceptionOrNull() ?: Exception("Failed to return to queue")
        }
        Log.d(TAG, "User $fullCode returned to queue successfully")
    }

    /**
     * SPRINT 15-17: Return to queue using fullCode directly
     */
    suspend fun returnToQueueByFullCode(fullCode: String) {
        Log.d(TAG, "Returning user $fullCode to queue...")
        val result = queueRepository.returnToQueue(fullCode)
        if (result.isFailure) {
            throw result.exceptionOrNull() ?: Exception("Failed to return to queue")
        }
        Log.d(TAG, "User $fullCode returned to queue successfully")
    }

    /**
     * Get queue status for user
     * SPRINT 15-17: Updated to use fullCode
     */
    override suspend fun getQueueStatus(code: Int): QueueEntity? {
        // Get fullCode from beneficiary
        val user = beneficiariesListDao.findByOdooId(code)
        val fullCode = user?.fullCode ?: return null
        return queueRepository.getUserQueueStatus(fullCode)
    }

    /**
     * SPRINT 15-17: Get queue status using fullCode directly
     */
    suspend fun getQueueStatusByFullCode(fullCode: String): QueueEntity? {
        return queueRepository.getUserQueueStatus(fullCode)
    }

    // ==================== STATUS CHECKS ====================

    override suspend fun hasUserConsumedToday(code: Int): Boolean {
        return try {
            // SPRINT 15-17 FIX: Look up user first to get fullCode
            val user = beneficiariesListDao.findByOdooId(code)
            val fullCode = user?.fullCode

            if (fullCode.isNullOrBlank()) {
                Log.w(TAG, "User $code has no fullCode, falling back to legacy check")
                val status = attendanceSyncRepository.checkUserStatusFromSheets(code)
                return status.hasConsumed
            }

            val status = attendanceSyncRepository.checkUserStatusByFullCode(fullCode)
            status.hasConsumed
        } catch (e: Exception) {
            Log.e(TAG, "Error checking consumption status from sheets", e)
            // SPRINT 15-17 FIX: Fallback using fullCode
            val user = beneficiariesListDao.findByOdooId(code)
            val fullCode = user?.fullCode
            if (!fullCode.isNullOrBlank()) {
                val localRecord = attendanceLogDao.findByFullCode(fullCode)
                !localRecord?.consumptionTime.isNullOrBlank()
            } else {
                // No fullCode available - cannot safely check without cross-branch collision risk
                Log.w(TAG, "User $code has no fullCode - cannot check consumption status safely")
                false
            }
        }
    }

    /**
     * SPRINT 15-17 FIX: Check consumed status using fullCode directly
     */
    suspend fun hasUserConsumedTodayByFullCode(fullCode: String): Boolean {
        return try {
            val status = attendanceSyncRepository.checkUserStatusByFullCode(fullCode)
            status.hasConsumed
        } catch (e: Exception) {
            Log.e(TAG, "Error checking consumption status from sheets for $fullCode", e)
            // SPRINT 15-17 FIX: Use findByFullCode for local fallback
            val localRecord = attendanceLogDao.findByFullCode(fullCode)
            !localRecord?.consumptionTime.isNullOrBlank()
        }
    }

    /**
     * SPRINT 15-17 FIX: Check login status using fullCode directly
     */
    suspend fun hasUserLoggedInTodayByFullCode(fullCode: String): Boolean {
        return try {
            val status = attendanceSyncRepository.checkUserStatusByFullCode(fullCode)
            status.hasLoggedIn
        } catch (e: Exception) {
            Log.e(TAG, "Error checking login status from sheets for $fullCode", e)
            // SPRINT 15-17 FIX: Use findByFullCode for local fallback
            val localRecord = attendanceLogDao.findByFullCode(fullCode)
            !localRecord?.loginTime.isNullOrBlank()
        }
    }

    override suspend fun hasUserLoggedInToday(code: Int): Boolean {
        return try {
            // SPRINT 15-17 FIX: Look up user first to get fullCode
            val user = beneficiariesListDao.findByOdooId(code)
            val fullCode = user?.fullCode

            if (fullCode.isNullOrBlank()) {
                Log.w(TAG, "User $code has no fullCode, falling back to legacy check")
                val status = attendanceSyncRepository.checkUserStatusFromSheets(code)
                return status.hasLoggedIn
            }

            val status = attendanceSyncRepository.checkUserStatusByFullCode(fullCode)
            status.hasLoggedIn
        } catch (e: Exception) {
            Log.e(TAG, "Error checking login status from sheets", e)
            // SPRINT 15-17 FIX: Fallback using fullCode
            val user = beneficiariesListDao.findByOdooId(code)
            val fullCode = user?.fullCode
            if (!fullCode.isNullOrBlank()) {
                val localRecord = attendanceLogDao.findByFullCode(fullCode)
                !localRecord?.loginTime.isNullOrBlank()
            } else {
                // No fullCode available - cannot safely check without cross-branch collision risk
                Log.w(TAG, "User $code has no fullCode - cannot check login status safely")
                false
            }
        }
    }

    // ==================== SPRINT 13 - FIND USER BY CODE ====================

    /**
     * Find user by any code type:
     * - Prefix code (e.g., "DMQ260001")
     * - Legacy numeric code (e.g., "260001")
     * - National ID (14 digits)
     * - Phone number (11 digits)
     *
     * SPRINT 15-17: Prioritizes exact fullCode match
     */
    override suspend fun findUserByCode(code: String): BeneficiaryEntity? {
        val trimmedCode = code.trim()

        // Try parsing as prefix code first (e.g., DMQ260001)
        val codeParts = CodeParser.parse(trimmedCode)
        if (codeParts != null) {
            // Search by fullCode (STRICT MATCH)
            val userByFullCode = beneficiariesListDao.findByFullCode(codeParts.fullCode)
            if (userByFullCode != null) {
                return userByFullCode
            }

            // SPRINT 15-17: Do NOT fallback to numeric part here
            // This prevents DMQ261170 from matching SEEC261170
            // If exact fullCode not found, return null
            Log.d(TAG, "Exact fullCode ${codeParts.fullCode} not found")
            return null
        }

        // Try as numeric ID (legacy support)
        val numericId = trimmedCode.toIntOrNull()
        if (numericId != null) {
            val userById = beneficiariesListDao.findByOdooId(numericId)
            if (userById != null) {
                return userById
            }
        }

        // Try as national ID (14 digits)
        if (trimmedCode.length == 14 && trimmedCode.all { it.isDigit() }) {
            val userByNationalId = beneficiariesListDao.findByNationalId(trimmedCode)
            if (userByNationalId != null) {
                return userByNationalId
            }
        }

        // Try as phone number (11 digits)
        if (trimmedCode.length == 11 && trimmedCode.all { it.isDigit() }) {
            val userByPhone = beneficiariesListDao.findByPhoneNumber(trimmedCode)
            if (userByPhone != null) {
                return userByPhone
            }
        }

        // Try generic fullCode search
        val userByFullCode = beneficiariesListDao.findByFullCode(trimmedCode.uppercase())
        if (userByFullCode != null) {
            return userByFullCode
        }

        return null
    }

    /**
     * SPRINT 15-17: Find user by EXACT fullCode only
     * No fallback to numeric ID - prevents cross-branch collision
     *
     * @param fullCode The exact fullCode (e.g., "DMQ261170")
     * @return BeneficiaryEntity if exact match found, null otherwise
     */
    suspend fun findUserByExactFullCode(fullCode: String): BeneficiaryEntity? {
        val trimmedCode = fullCode.trim().uppercase()
        return beneficiariesListDao.findByFullCode(trimmedCode)
    }
}
package com.darmasr.charity.data.repository

import com.darmasr.charity.data.remote.CheckMultipleUsersStatusResponse
import com.darmasr.charity.data.remote.UpdateUserIdInAttendanceResponse
import com.darmasr.charity.model.*
import com.darmasr.charity.model.AddGuestResponse
import com.darmasr.charity.model.CheckGuestPhoneResponse
import com.darmasr.charity.model.GetGuestPhonesResponse
import com.darmasr.charity.model.GetTodayGuestsResponse
import com.darmasr.charity.model.PromoteGuestResponse

/**
 * Remote Data Source Interface
 *
 * Defines all methods for communicating with Google Sheets API.
 *
 * SPRINT 13B: Added fullCode parameter to login, consume, and group operations
 * SPRINT 15-17: Added fullCode parameter to updateUserPhotos
 */
interface RemoteDataSource {

    // ==================== User Operations ====================

    suspend fun getUsers(): GetUsersResponse

    suspend fun addUser(request: Any, date: String): Any

    suspend fun updateUser(request: Any, date: String): Any

    /**
     * Update user photos in Google Sheets
     *
     * SPRINT 15-17 FIX: Added fullCode parameter
     * Since Column A now contains fullCode (DMQ251176), we need to pass it
     * for proper row lookup in the sheet.
     */
    suspend fun updateUserPhotos(
        userId: Int,
        profilePhotoUrl: String? = null,
        idCardPhotoUrl: String? = null,
        fullCode: String? = null  // SPRINT 15-17 FIX
    ): Any

    suspend fun deleteUser(userId: Int): DeleteUserResponse

    // ==================== Attendance - Status Checks ====================

    /**
     * Check if user has logged in and/or consumed today
     */
    suspend fun checkUserStatusToday(userId: Int): CheckUserStatusResponse

    /**
     * Check multiple users status at once
     */
    suspend fun checkMultipleUsersStatusToday(userIds: String): CheckMultipleUsersStatusResponse

    /**
     * Get today's statistics from sheet
     */
    suspend fun getTodayStatsFromSheet(): GetTodayStatsResponse

    // ==================== Attendance - Login (with Tracking + fullCode) ====================

    /**
     * Login user - creates row with loginTime only
     * Includes staff and branch tracking
     *
     * SPRINT 13B: Added fullCode parameter
     * SPRINT 16 FIX: Added userHomeBranchId for isHomeBranch calculation
     */
    suspend fun loginUser(
        userId: Int,
        userName: String,
        mealCount: Int,
        loginTime: String,
        staffId: String? = null,
        staffName: String? = null,
        branchId: String? = null,
        branchName: String? = null,
        fullCode: String? = null,  // SPRINT 13B
        userHomeBranchId: String? = null,  // SPRINT 16 FIX
        targetDate: String? = null  // EOD FIX: write to specific daily sheet
    ): LoginUserResponse

    // ==================== Attendance - Consume (with Tracking + fullCode) ====================

    /**
     * Consume user - updates existing row with consumptionTime
     * Includes staff and branch tracking
     *
     * SPRINT 13B: Added fullCode parameter
     * SPRINT 16 FIX: Added userHomeBranchId for isHomeForConsumption calculation
     */
    suspend fun consumeUser(
        userId: Int,
        userName: String,
        mealCount: Int,
        consumptionTime: String,
        collectedById: Int? = null,
        collectedByName: String? = null,
        staffId: String? = null,
        staffName: String? = null,
        branchId: String? = null,
        branchName: String? = null,
        fullCode: String? = null,  // SPRINT 13B
        userHomeBranchId: String? = null,  // SPRINT 16 FIX
        targetDate: String? = null  // EOD FIX: write to specific daily sheet
    ): ConsumeUserResponse

    // ==================== Attendance - Legacy Operations ====================

    suspend fun uploadAttendance(date: String, request: Any): Any

    suspend fun getTodayAttendance(date: String): GetAttendanceResponse

    suspend fun getTodayStats(date: String): GetTodayStatsResponse

    suspend fun checkUserConsumed(date: String, userId: Int): CheckUserConsumedResponse

    // ==================== Group Operations ====================

    suspend fun getGroups(): GetGroupsResponse

    suspend fun getGroup(groupId: Int): GroupModel

    suspend fun getGroupMembers(groupId: Int): GetGroupMembersResponse

    suspend fun addGroup(request: Any): GroupOperationResponse

    suspend fun updateGroup(request: Any): GroupOperationResponse

    suspend fun deleteGroup(request: Any): GroupOperationResponse

    suspend fun syncGroups(request: Any): GroupOperationResponse

    suspend fun addMemberToGroup(request: Any): GroupOperationResponse

    suspend fun removeMemberFromGroup(request: Any): GroupOperationResponse

    suspend fun syncGroupMembers(request: Any): GroupOperationResponse

    suspend fun groupConsumption(request: Any): GroupConsumptionResponse

    // ==================== Utility Operations ====================

    /**
     * Update user ID in attendance records when user code changes
     */
    suspend fun updateUserIdInAttendance(
        oldUserId: Int,
        newUserId: Int,
        newUserName: String? = null
    ): UpdateUserIdInAttendanceResponse

    /**
     * SPRINT 15-17 FIX: Check user status by fullCode
     * Prevents cross-branch collisions (DMQ261181 vs SECC261181)
     */
    suspend fun checkUserStatusByFullCode(fullCode: String): CheckUserStatusResponse

    suspend fun checkMultipleUsersStatusByFullCode(fullCodes: String): CheckMultipleUsersStatusResponse

    // ==================== Sprint G1: Guest System ====================

    /**
     * Add guest to daily sheet + GuestPhones sheet
     */
    suspend fun addGuest(
        name: String? = null,
        mealCount: Int = 1,
        phone: String? = null,
        staffId: String? = null,
        staffName: String? = null,
        branchId: String? = null,
        branchName: String? = null,
        servedTime: String? = null
    ): AddGuestResponse

    /**
     * Check if phone exists in GuestPhones sheet
     */
    suspend fun checkGuestPhone(phone: String): CheckGuestPhoneResponse

    /**
     * Get all guest phone records
     */
    suspend fun getGuestPhones(branchId: String? = null): GetGuestPhonesResponse

    /**
     * Promote guest → beneficiary (GuestPhones → MembersList)
     */
    suspend fun promoteGuest(
        phone: String,
        name: String? = null,
        mealCount: Int = 1,
        fullCode: String,
        branchPrefix: String,
        branchId: String,
        branchName: String,
        staffId: String? = null,
        staffName: String? = null
    ): PromoteGuestResponse

    /**
     * Get today's guests from daily sheet (cross-device)
     */
    suspend fun getTodayGuests(
        branchId: String? = null,
        date: String? = null
    ): GetTodayGuestsResponse
}
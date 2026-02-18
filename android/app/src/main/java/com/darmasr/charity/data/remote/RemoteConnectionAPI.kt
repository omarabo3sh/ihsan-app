package com.darmasr.charity.data.remote

// ============================================================
// SPRINT 13 UPDATE: Fixed URL construction
// SPRINT 16 UPDATE: Added Statistics API endpoints
// baseUrl ends with / (no exec), annotations include exec
// Final URL: .../exec?action=GetUsers (correct)
// ============================================================

import com.darmasr.charity.model.CheckUserConsumedResponse
import com.darmasr.charity.model.CheckUserStatusResponse
import com.darmasr.charity.model.DeleteUserResponse
import com.darmasr.charity.model.GetAttendanceResponse
import com.darmasr.charity.model.GetGroupMembersResponse
import com.darmasr.charity.model.GetGroupsResponse
import com.darmasr.charity.model.GetTodayStatsResponse
import com.darmasr.charity.model.GetUsersResponse
import com.darmasr.charity.model.GroupConsumptionResponse
import com.darmasr.charity.model.GroupModel
import com.darmasr.charity.model.GroupOperationResponse
import com.darmasr.charity.model.LoginUserResponse
import com.darmasr.charity.model.ConsumeUserResponse
import com.darmasr.charity.model.requests.AddAttendacneRequest
import com.darmasr.charity.model.requests.AddGroupRequest
import com.darmasr.charity.model.requests.AddMemberToGroupRequest
import com.darmasr.charity.model.requests.AddUserRequest
import com.darmasr.charity.model.requests.DeleteGroupRequest
import com.darmasr.charity.model.requests.GroupConsumptionRequest
import com.darmasr.charity.model.requests.RemoveMemberFromGroupRequest
import com.darmasr.charity.model.requests.SyncGroupMembersRequest
import com.darmasr.charity.model.requests.SyncGroupsRequest
import com.darmasr.charity.model.requests.UpdateGroupRequest
import com.darmasr.charity.model.AddGuestResponse
import com.darmasr.charity.model.response.BranchComparisonResponse
import com.darmasr.charity.model.CheckGuestPhoneResponse
import com.darmasr.charity.model.GetGuestPhonesResponse
import com.darmasr.charity.model.GetTodayGuestsResponse
import com.darmasr.charity.model.response.GuestStatsResponse
import com.darmasr.charity.model.PromoteGuestResponse
import com.darmasr.charity.model.response.StaffPerformanceResponse
import com.darmasr.charity.model.response.StatisticsResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface RemoteConnectionAPI {

    // ==================== User Operations ====================

    @GET("exec?action=GetUsers")
    suspend fun getUsers(): GetUsersResponse

    @POST("exec?action=AddUsers")
    suspend fun addUsers(
        @Body addUserRequest: AddUserRequest,
        @Query("date") date: String
    ): Any

    @POST("exec?action=UpdateUsers")
    suspend fun updateUsers(
        @Body addUserRequest: AddUserRequest,
        @Query("date") date: String
    ): Any

    @GET("exec?action=UpdateUserPhotos")
    suspend fun updateUserPhotos(
        @Query("userId") userId: Int,
        @Query("profilePhotoUrl") profilePhotoUrl: String? = null,
        @Query("idCardPhotoUrl") idCardPhotoUrl: String? = null,
        @Query("fullCode") fullCode: String? = null  // NEW - SPRINT 15-17
    ): Any

    @GET("exec?action=DeleteUser")
    suspend fun deleteUser(
        @Query("userId") userId: Int
    ): DeleteUserResponse

    // ==================== Attendance - Status Checks ====================

    @GET("exec?action=CheckUserStatusToday")
    suspend fun checkUserStatusToday(
        @Query("userId") userId: Int
    ): CheckUserStatusResponse

    @GET("exec?action=CheckMultipleUsersStatusToday")
    suspend fun checkMultipleUsersStatusToday(
        @Query("userIds") userIds: String
    ): CheckMultipleUsersStatusResponse

    @GET("exec?action=GetTodayStatsFromSheet")
    suspend fun getTodayStatsFromSheet(): GetTodayStatsResponse

    // ==================== Attendance - Login (Updated with Tracking + fullCode) ====================

    /**
     * Login user - creates row with loginTime only
     * Now includes staff/branch tracking AND fullCode
     *
     * SPRINT 13: Added fullCode parameter
     * SPRINT 16 FIX: Added userHomeBranchId for isHomeBranch calculation
     */
    @GET("exec?action=LoginUser")
    suspend fun loginUser(
        @Query("userId") userId: Int,
        @Query("userName") userName: String,
        @Query("mealCount") mealCount: Int,
        @Query("loginTime") loginTime: String,
        // Tracking parameters
        @Query("staffId") staffId: String? = null,
        @Query("staffName") staffName: String? = null,
        @Query("branchId") branchId: String? = null,
        @Query("branchName") branchName: String? = null,
        // SPRINT 13: Full code with prefix
        @Query("fullCode") fullCode: String? = null,
        // SPRINT 16 FIX: User's home branch for isHomeBranch calculation
        @Query("userHomeBranchId") userHomeBranchId: String? = null,
        // EOD FIX: Target date for writing to correct daily sheet (null = today)
        @Query("targetDate") targetDate: String? = null
    ): LoginUserResponse

    // ==================== Attendance - Consume (Updated with Tracking + fullCode) ====================

    /**
     * Consume user - updates existing row with consumptionTime
     * Now includes staff/branch tracking AND fullCode
     *
     * SPRINT 13: Added fullCode parameter
     * SPRINT 16 FIX: Added userHomeBranchId for isHomeForConsumption calculation
     */
    @GET("exec?action=ConsumeUser")
    suspend fun consumeUser(
        @Query("userId") userId: Int,
        @Query("userName") userName: String,
        @Query("mealCount") mealCount: Int,
        @Query("consumptionTime") consumptionTime: String,
        @Query("collectedById") collectedById: Int? = null,
        @Query("collectedByName") collectedByName: String? = null,
        // Tracking parameters
        @Query("staffId") staffId: String? = null,
        @Query("staffName") staffName: String? = null,
        @Query("branchId") branchId: String? = null,
        @Query("branchName") branchName: String? = null,
        // SPRINT 13: Full code with prefix
        @Query("fullCode") fullCode: String? = null,
        // SPRINT 16 FIX: User's home branch for isHomeForConsumption calculation
        @Query("userHomeBranchId") userHomeBranchId: String? = null,
        // EOD FIX: Target date for writing to correct daily sheet (null = today)
        @Query("targetDate") targetDate: String? = null
    ): ConsumeUserResponse

    // ==================== Attendance - Group Consumption ====================

    @POST("exec?action=GroupConsumption")
    suspend fun groupConsumption(
        @Body request: GroupConsumptionRequest
    ): GroupConsumptionResponse

    // ==================== Legacy Attendance Operations ====================

    @POST("exec?action=AddAttendanceLog")
    suspend fun uploadAttendance(
        @Query("date") date: String,
        @Body attendanceRequest: AddAttendacneRequest
    ): Any

    @GET("exec?action=GetTodayAttendance")
    suspend fun getTodayAttendance(
        @Query("date") date: String
    ): GetAttendanceResponse

    @GET("exec?action=GetTodayStats")
    suspend fun getTodayStats(
        @Query("date") date: String
    ): GetTodayStatsResponse

    @GET("exec?action=CheckUserConsumed")
    suspend fun checkUserConsumed(
        @Query("date") date: String,
        @Query("userId") userId: Int
    ): CheckUserConsumedResponse

    // ==================== Group Operations ====================

    @GET("exec?action=GetGroups")
    suspend fun getGroups(): GetGroupsResponse

    @GET("exec?action=GetGroup")
    suspend fun getGroup(
        @Query("groupId") groupId: Int
    ): GroupModel

    @GET("exec?action=GetGroupMembers")
    suspend fun getGroupMembers(
        @Query("groupId") groupId: Int
    ): GetGroupMembersResponse

    @POST("exec?action=AddGroup")
    suspend fun addGroup(
        @Body request: AddGroupRequest
    ): GroupOperationResponse

    @POST("exec?action=UpdateGroup")
    suspend fun updateGroup(
        @Body request: UpdateGroupRequest
    ): GroupOperationResponse

    @POST("exec?action=DeleteGroup")
    suspend fun deleteGroup(
        @Body request: DeleteGroupRequest
    ): GroupOperationResponse

    @POST("exec?action=SyncGroups")
    suspend fun syncGroups(
        @Body request: SyncGroupsRequest
    ): GroupOperationResponse

    @POST("exec?action=AddMemberToGroup")
    suspend fun addMemberToGroup(
        @Body request: AddMemberToGroupRequest
    ): GroupOperationResponse

    @POST("exec?action=RemoveMemberFromGroup")
    suspend fun removeMemberFromGroup(
        @Body request: RemoveMemberFromGroupRequest
    ): GroupOperationResponse

    @POST("exec?action=SyncGroupMembers")
    suspend fun syncGroupMembers(
        @Body request: SyncGroupMembersRequest
    ): GroupOperationResponse

    @GET("exec?action=UpdateUserIdInAttendance")
    suspend fun updateUserIdInAttendance(
        @Query("oldUserId") oldUserId: Int,
        @Query("newUserId") newUserId: Int,
        @Query("newUserName") newUserName: String? = null
    ): UpdateUserIdInAttendanceResponse


    /**
     * Delete user by fullCode (searches Column A)
     *
     * Use this when user's code changes - finds row by the OLD fullCode
     * SPRINT 13 FIX: Properly deletes rows with fullCode format (DMQ26XXXX)
     */
    @GET("exec?action=DeleteUserByCode")
    suspend fun deleteUserByFullCode(
        @Query("fullCode") fullCode: String
    ): DeleteUserByCodeResponse

    /**
     * Update user in-place by finding row with old fullCode
     *
     * This is the CORRECT way to handle code changes:
     * - Finds row using oldFullCode
     * - Updates all fields including new fullCode
     * - Avoids delete+add which causes duplicates
     *
     * SPRINT 13 FIX: Single atomic update operation
     */
    @GET("exec?action=UpdateUserByOldCode")
    suspend fun updateUserByOldCode(
        @Query("oldFullCode") oldFullCode: String,
        @Query("newFullCode") newFullCode: String,
        @Query("userName") userName: String,
        @Query("mealCount") mealCount: Int,
        @Query("nationalId") nationalId: String? = null,
        @Query("phoneNumber") phoneNumber: String? = null,
        @Query("job") job: String? = null,
        @Query("groupId") groupId: Int? = null,
        @Query("groupName") groupName: String? = null,
        @Query("branchId") branchId: String? = null,
        @Query("branchName") branchName: String? = null,
        @Query("profilePhotoUrl") profilePhotoUrl: String? = null,
        @Query("idCardPhotoUrl") idCardPhotoUrl: String? = null,
        @Query("updatedBy") updatedBy: String? = null,
        @Query("updatedByName") updatedByName: String? = null
    ): UpdateUserByOldCodeResponse

    /**
     * Get list of all attendance sheet names (daily sheets)
     * Returns sheets like: ["31Jan2026", "30Jan2026", "29Jan2026", ...]
     */
    @GET("exec?action=getAttendanceSheets")
    suspend fun getAttendanceSheetNames(): AttendanceSheetListResponse

    /**
     * Migrate fullCode across ALL attendance sheets + MembersList
     * Server-side batch operation
     */
    @GET("exec?action=migrateAllAttendance")
    suspend fun migrateAllAttendanceSheets(
        @Query("oldPrefix") oldPrefix: String,
        @Query("newPrefix") newPrefix: String
    ): MigrateAllResponse

    /**
     * Migrate fullCode in a specific attendance sheet
     */
    @GET("exec?action=migrateAttendanceSheet")
    suspend fun migrateAttendanceSheet(
        @Query("sheetName") sheetName: String,
        @Query("oldPrefix") oldPrefix: String,
        @Query("newPrefix") newPrefix: String
    ): MigrateSheetResponse

    // ==================== SPRINT 15-17 FIX: fullCode-based status check ====================

    /**
     * Check user status using fullCode (e.g., "SECC261181")
     * This correctly identifies the user across branches
     *
     * SPRINT 15-17 FIX: Use fullCode instead of userId to prevent cross-branch collisions
     */
    @GET("exec?action=CheckUserStatusByFullCode")
    suspend fun checkUserStatusByFullCode(
        @Query("fullCode") fullCode: String
    ): CheckUserStatusResponse

    @GET("exec?action=CheckMultipleUsersStatusByFullCode")
    suspend fun checkMultipleUsersStatusByFullCode(
        @Query("fullCodes") fullCodes: String
    ): CheckMultipleUsersStatusResponse

    // ==================== SPRINT 16: Statistics API ====================

    /**
     * Get statistics for a specific date from Google Sheets
     * Supports 7 filters for comprehensive data analysis
     *
     * @param date Date in format "ddMMMyyyy" (e.g., "04Feb2026")
     * @param branchId null for all branches, specific ID for one branch
     * @param staffName null for all staff, specific name to filter (by NAME, not ID)
     * @param mealCount null for all, 1/2/3 for specific, 4 for 4+
     * @param type null for all, "login" for login only, "consumed" for consumed only
     * @param crossBranch null for all, "home" for home branch only, "cross" for cross-branch only
     * @param fullCode null for all, specific fullCode to find user's records (e.g., "SECC261181")
     */
    @GET("exec?action=getStatistics")
    suspend fun getStatisticsForDate(
        @Query("date") date: String,
        @Query("branchId") branchId: String? = null,
        @Query("staffName") staffName: String? = null,
        @Query("mealCount") mealCount: Int? = null,
        @Query("type") type: String? = null,
        @Query("crossBranch") crossBranch: String? = null,
        @Query("fullCode") fullCode: String? = null
    ): Response<StatisticsResponse>

    /**
     * Get statistics for a date range from Google Sheets
     */
    @GET("exec?action=getStatisticsRange")
    suspend fun getStatisticsForDateRange(
        @Query("dateFrom") dateFrom: String,
        @Query("dateTo") dateTo: String,
        @Query("branchId") branchId: String? = null
    ): Response<StatisticsResponse>

    /**
     * Get branch comparison stats - all branches for a specific date
     */
    @GET("exec?action=getBranchComparison")
    suspend fun getBranchComparison(
        @Query("date") date: String
    ): Response<BranchComparisonResponse>

    /**
     * Get staff performance stats from attendance sheet
     * Returns list of staff with login/consume/guest counts
     *
     * @param date Date in format "ddMMMyyyy"
     * @param branchId null for all branches
     */
    @GET("exec?action=getStaffPerformance")
    suspend fun getStaffPerformance(
        @Query("date") date: String,
        @Query("branchId") branchId: String? = null
    ): Response<StaffPerformanceResponse>

    /**
     * Get guest stats for a date
     */
    @GET("exec?action=getGuestStats")
    suspend fun getGuestStats(
        @Query("date") date: String,
        @Query("branchId") branchId: String? = null
    ): Response<GuestStatsResponse>
// ==================== Sprint G1: Guest System Endpoints ====================

    /**
     * Add a guest to daily attendance sheet + GuestPhones sheet
     * Single-step serve (no login/consume split)
     */
    @GET("exec?action=AddGuest")
    suspend fun addGuest(
        @Query("name") name: String? = null,
        @Query("mealCount") mealCount: Int = 1,
        @Query("phone") phone: String? = null,
        @Query("staffId") staffId: String? = null,
        @Query("staffName") staffName: String? = null,
        @Query("branchId") branchId: String? = null,
        @Query("branchName") branchName: String? = null,
        @Query("servedTime") servedTime: String? = null
    ): AddGuestResponse

    /**
     * Check if phone number exists in GuestPhones sheet
     * Returns visit history if found
     */
    @GET("exec?action=CheckGuestPhone")
    suspend fun checkGuestPhone(
        @Query("phone") phone: String
    ): CheckGuestPhoneResponse

    /**
     * Get all guest phone records (optionally filtered by branch)
     */
    @GET("exec?action=GetGuestPhones")
    suspend fun getGuestPhones(
        @Query("branchId") branchId: String? = null
    ): GetGuestPhonesResponse

    /**
     * Promote a guest to beneficiary — moves from GuestPhones to MembersList
     */
    @GET("exec?action=PromoteGuest")
    suspend fun promoteGuest(
        @Query("phone") phone: String,
        @Query("name") name: String? = null,
        @Query("mealCount") mealCount: Int = 1,
        @Query("fullCode") fullCode: String,
        @Query("branchPrefix") branchPrefix: String,
        @Query("branchId") branchId: String,
        @Query("branchName") branchName: String,
        @Query("staffId") staffId: String? = null,
        @Query("staffName") staffName: String? = null
    ): PromoteGuestResponse

    /**
     * Get today's guests from daily attendance sheet (Type="guest" rows)
     */
    @GET("exec?action=GetTodayGuests")
    suspend fun getTodayGuests(
        @Query("branchId") branchId: String? = null,
        @Query("date") date: String? = null
    ): GetTodayGuestsResponse
}

// ==================== Response Models ====================

data class CheckMultipleUsersStatusResponse(
    val results: Map<String, UserStatusResult> = emptyMap(),
    val error: String? = null
)

data class UserStatusResult(
    val hasLoggedIn: Boolean = false,
    val hasConsumed: Boolean = false,
    val loginTime: String? = null,
    val consumptionTime: String? = null,
    val mealsConsumed: Int = 0,
    val collectedById: Int? = null,
    val collectedByName: String? = null,
    // Tracking fields
    val loggedByStaffId: String? = null,
    val loggedByStaffName: String? = null,
    val loggedAtBranchId: String? = null,
    val loggedAtBranchName: String? = null,
    val consumedByStaffId: String? = null,
    val consumedByStaffName: String? = null,
    val consumedAtBranchId: String? = null,
    val consumedAtBranchName: String? = null,
    // SPRINT 13: Full code
    val fullCode: String? = null
)

data class UpdateUserIdInAttendanceResponse(
    val success: Boolean = false,
    val oldUserId: Int? = null,
    val newUserId: Int? = null,
    val updatedRows: Int = 0,
    val message: String? = null,
    val error: String? = null
)

/**
 * Response for DeleteUserByCode action
 */
data class DeleteUserByCodeResponse(
    val success: Boolean = false,
    val fullCode: String? = null,
    val deletedRow: Int? = null,
    val message: String? = null,
    val error: String? = null
)

/**
 * Response for UpdateUserByOldCode action
 */
data class UpdateUserByOldCodeResponse(
    val success: Boolean = false,
    val oldFullCode: String? = null,
    val newFullCode: String? = null,
    val updatedRow: Int? = null,
    val message: String? = null,
    val error: String? = null
)

data class AttendanceSheetListResponse(
    val success: Boolean = false,
    val sheets: List<String> = emptyList(),
    val error: String? = null
)

data class MigrateSheetResponse(
    val success: Boolean = false,
    val sheetName: String = "",
    val updatedRows: Int = 0,
    val error: String? = null
)

data class MigrateAllResponse(
    val success: Boolean = false,
    val sheetsProcessed: Int = 0,
    val totalRowsUpdated: Int = 0,
    val errors: List<String> = emptyList(),
    val details: List<MigrateSheetDetail> = emptyList()
)

data class MigrateSheetDetail(
    val sheetName: String = "",
    val updatedRows: Int = 0,
    val success: Boolean = false,
    val error: String? = null
)
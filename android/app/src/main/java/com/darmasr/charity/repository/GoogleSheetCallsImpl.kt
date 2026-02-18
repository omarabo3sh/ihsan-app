package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.remote.CheckMultipleUsersStatusResponse
import com.darmasr.charity.data.remote.RemoteConnectionAPI
import com.darmasr.charity.data.remote.UpdateUserIdInAttendanceResponse
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.model.CheckUserConsumedResponse
import com.darmasr.charity.model.CheckUserStatusResponse
import com.darmasr.charity.model.ConsumeUserResponse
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
import com.darmasr.charity.model.CheckGuestPhoneResponse
import com.darmasr.charity.model.GetGuestPhonesResponse
import com.darmasr.charity.model.GetTodayGuestsResponse
import com.darmasr.charity.model.PromoteGuestResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * Google Sheets API Implementation
 *
 * SPRINT 13B: Added fullCode parameter to loginUser and consumeUser
 * SPRINT 15-17: Added fullCode parameter to updateUserPhotos
 * SPRINT G1: Added 5 guest system endpoints
 */
class GoogleSheetCallsImpl @Inject constructor(
    private val remoteConnectionAPI: RemoteConnectionAPI
) : RemoteDataSource {

    companion object {
        private const val TAG = "GoogleSheetCallsImpl"
    }

    private val client = OkHttpClient()

    // ==================== User Operations ====================

    override suspend fun getUsers(): GetUsersResponse {
        return remoteConnectionAPI.getUsers()
    }

    override suspend fun addUser(request: Any, date: String): Any {
        return remoteConnectionAPI.addUsers(request as AddUserRequest, date)
    }

    override suspend fun updateUser(request: Any, date: String): Any {
        return remoteConnectionAPI.updateUsers(request as AddUserRequest, date)
    }

    /**
     * SPRINT 15-17 FIX: Added fullCode parameter
     * Since Column A now contains fullCode (DMQ251176), we need to pass it
     * for proper row lookup in the sheet.
     */
    override suspend fun updateUserPhotos(
        userId: Int,
        profilePhotoUrl: String?,
        idCardPhotoUrl: String?,
        fullCode: String?
    ): Any {
        return withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "📸 Updating photos for user $userId (fullCode: $fullCode)")
                Log.d(TAG, "   profilePhotoUrl: ${profilePhotoUrl?.take(50) ?: "null"}")
                Log.d(TAG, "   idCardPhotoUrl: ${idCardPhotoUrl?.take(50) ?: "null"}")

                val result = remoteConnectionAPI.updateUserPhotos(
                    userId = userId,
                    profilePhotoUrl = profilePhotoUrl,
                    idCardPhotoUrl = idCardPhotoUrl,
                    fullCode = fullCode
                )

                Log.d(TAG, "📸 Successfully updated photos for user $userId")
                result
            } catch (e: Exception) {
                Log.e(TAG, "📸 Failed to update user photos", e)
                mapOf("success" to false, "error" to e.message)
            }
        }
    }

    override suspend fun deleteUser(userId: Int): DeleteUserResponse {
        return try {
            Log.d(TAG, "Deleting user $userId from sheets")
            remoteConnectionAPI.deleteUser(userId)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete user $userId from sheets", e)
            DeleteUserResponse(success = false, error = e.message)
        }
    }

    // ==================== Attendance Operations ====================

    override suspend fun uploadAttendance(date: String, request: Any): Any {
        return remoteConnectionAPI.uploadAttendance(date, request as AddAttendacneRequest)
    }

    override suspend fun getTodayAttendance(date: String): GetAttendanceResponse {
        return remoteConnectionAPI.getTodayAttendance(date)
    }

    override suspend fun getTodayStats(date: String): GetTodayStatsResponse {
        return remoteConnectionAPI.getTodayStats(date)
    }

    override suspend fun checkUserConsumed(date: String, userId: Int): CheckUserConsumedResponse {
        return remoteConnectionAPI.checkUserConsumed(date, userId)
    }

    override suspend fun checkUserStatusToday(userId: Int): CheckUserStatusResponse {
        return try {
            Log.d(TAG, "Checking user status for userId: $userId")
            val response = remoteConnectionAPI.checkUserStatusToday(userId)
            Log.d(TAG, "User $userId status: hasLoggedIn=${response.hasLoggedIn}, hasConsumed=${response.hasConsumed}")
            response
        } catch (e: Exception) {
            Log.e(TAG, "Error checking user status today", e)
            CheckUserStatusResponse(error = e.message)
        }
    }

    override suspend fun getTodayStatsFromSheet(): GetTodayStatsResponse {
        return try {
            Log.d(TAG, "Getting today stats from sheet")
            remoteConnectionAPI.getTodayStatsFromSheet()
        } catch (e: Exception) {
            Log.e(TAG, "Error getting today stats from sheet", e)
            GetTodayStatsResponse(error = e.message)
        }
    }

    // ==================== SPRINT 15-17 FIX: fullCode-based status check ====================

    override suspend fun checkUserStatusByFullCode(fullCode: String): CheckUserStatusResponse {
        return try {
            Log.d(TAG, "Checking user status by fullCode: $fullCode")
            val response = remoteConnectionAPI.checkUserStatusByFullCode(fullCode)
            Log.d(TAG, "User $fullCode status: hasLoggedIn=${response.hasLoggedIn}, hasConsumed=${response.hasConsumed}")
            response
        } catch (e: Exception) {
            Log.e(TAG, "Error checking user status by fullCode: $fullCode", e)
            CheckUserStatusResponse(error = e.message)
        }
    }

    // ==================== Login/Consume Operations ====================

    override suspend fun loginUser(
        userId: Int,
        userName: String,
        mealCount: Int,
        loginTime: String,
        staffId: String?,
        staffName: String?,
        branchId: String?,
        branchName: String?,
        fullCode: String?,
        userHomeBranchId: String?,
        targetDate: String?
    ): LoginUserResponse {
        return try {
            Log.d(TAG, "Logging in user $userId (fullCode: $fullCode), Staff: $staffName, Branch: $branchName, HomeBranch: $userHomeBranchId, targetDate: $targetDate")
            remoteConnectionAPI.loginUser(
                userId = userId,
                userName = userName,
                mealCount = mealCount,
                loginTime = loginTime,
                staffId = staffId,
                staffName = staffName,
                branchId = branchId,
                branchName = branchName,
                fullCode = fullCode,
                userHomeBranchId = userHomeBranchId,
                targetDate = targetDate
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error logging in user", e)
            LoginUserResponse(success = false, error = e.message)
        }
    }

    override suspend fun consumeUser(
        userId: Int,
        userName: String,
        mealCount: Int,
        consumptionTime: String,
        collectedById: Int?,
        collectedByName: String?,
        staffId: String?,
        staffName: String?,
        branchId: String?,
        branchName: String?,
        fullCode: String?,
        userHomeBranchId: String?,
        targetDate: String?
    ): ConsumeUserResponse {
        return try {
            Log.d(TAG, "Consuming user $userId (fullCode: $fullCode), Staff: $staffName, Branch: $branchName, HomeBranch: $userHomeBranchId, targetDate: $targetDate")
            remoteConnectionAPI.consumeUser(
                userId = userId,
                userName = userName,
                mealCount = mealCount,
                consumptionTime = consumptionTime,
                collectedById = collectedById,
                collectedByName = collectedByName,
                staffId = staffId,
                staffName = staffName,
                branchId = branchId,
                branchName = branchName,
                fullCode = fullCode,
                userHomeBranchId = userHomeBranchId,
                targetDate = targetDate
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error consuming user", e)
            ConsumeUserResponse(success = false, error = e.message)
        }
    }

    override suspend fun groupConsumption(request: Any): GroupConsumptionResponse {
        return try {
            val req = request as GroupConsumptionRequest
            Log.d(TAG, "Group consumption for ${req.members.size} members, collector fullCode: ${req.collectorFullCode}, Staff: ${req.staffName}, Branch: ${req.branchName}")
            remoteConnectionAPI.groupConsumption(req)
        } catch (e: Exception) {
            Log.e(TAG, "Error group consumption", e)
            GroupConsumptionResponse(success = false, error = e.message)
        }
    }

    override suspend fun checkMultipleUsersStatusToday(userIds: String): CheckMultipleUsersStatusResponse {
        return try {
            Log.d(TAG, "Checking multiple users status: $userIds")
            remoteConnectionAPI.checkMultipleUsersStatusToday(userIds)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking multiple users status", e)
            CheckMultipleUsersStatusResponse(error = e.message)
        }
    }

    // ==================== Group Operations ====================

    override suspend fun getGroups(): GetGroupsResponse {
        return remoteConnectionAPI.getGroups()
    }

    override suspend fun getGroup(groupId: Int): GroupModel {
        return remoteConnectionAPI.getGroup(groupId)
    }

    override suspend fun getGroupMembers(groupId: Int): GetGroupMembersResponse {
        return remoteConnectionAPI.getGroupMembers(groupId)
    }

    override suspend fun addGroup(request: Any): GroupOperationResponse {
        return remoteConnectionAPI.addGroup(request as AddGroupRequest)
    }

    override suspend fun updateGroup(request: Any): GroupOperationResponse {
        return remoteConnectionAPI.updateGroup(request as UpdateGroupRequest)
    }

    override suspend fun deleteGroup(request: Any): GroupOperationResponse {
        return remoteConnectionAPI.deleteGroup(request as DeleteGroupRequest)
    }

    override suspend fun syncGroups(request: Any): GroupOperationResponse {
        return remoteConnectionAPI.syncGroups(request as SyncGroupsRequest)
    }

    override suspend fun addMemberToGroup(request: Any): GroupOperationResponse {
        return remoteConnectionAPI.addMemberToGroup(request as AddMemberToGroupRequest)
    }

    override suspend fun removeMemberFromGroup(request: Any): GroupOperationResponse {
        return remoteConnectionAPI.removeMemberFromGroup(request as RemoveMemberFromGroupRequest)
    }

    override suspend fun syncGroupMembers(request: Any): GroupOperationResponse {
        return remoteConnectionAPI.syncGroupMembers(request as SyncGroupMembersRequest)
    }

    // ==================== Update User ID in Attendance ====================

    override suspend fun updateUserIdInAttendance(
        oldUserId: Int,
        newUserId: Int,
        newUserName: String?
    ): UpdateUserIdInAttendanceResponse {
        return try {
            Log.d(TAG, "Updating user ID in attendance: $oldUserId -> $newUserId")
            remoteConnectionAPI.updateUserIdInAttendance(oldUserId, newUserId, newUserName)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating user ID in attendance", e)
            UpdateUserIdInAttendanceResponse(success = false, error = e.message)
        }
    }

    override suspend fun checkMultipleUsersStatusByFullCode(fullCodes: String): CheckMultipleUsersStatusResponse {
        return try {
            Log.d(TAG, "✅ Checking multiple users status by fullCodes: $fullCodes")
            remoteConnectionAPI.checkMultipleUsersStatusByFullCode(fullCodes)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking multiple users status by fullCode", e)
            CheckMultipleUsersStatusResponse(error = e.message)
        }
    }

    // ==================== Sprint G1: Guest System ====================

    override suspend fun addGuest(
        name: String?,
        mealCount: Int,
        phone: String?,
        staffId: String?,
        staffName: String?,
        branchId: String?,
        branchName: String?,
        servedTime: String?
    ): AddGuestResponse {
        return try {
            Log.d(TAG, "🍽️ AddGuest: name=$name, meals=$mealCount, phone=$phone, staff=$staffName, branch=$branchName")
            remoteConnectionAPI.addGuest(
                name = name,
                mealCount = mealCount,
                phone = phone,
                staffId = staffId,
                staffName = staffName,
                branchId = branchId,
                branchName = branchName,
                servedTime = servedTime
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error adding guest", e)
            AddGuestResponse(success = false, error = e.message)
        }
    }

    override suspend fun checkGuestPhone(phone: String): CheckGuestPhoneResponse {
        return try {
            Log.d(TAG, "📱 CheckGuestPhone: $phone")
            remoteConnectionAPI.checkGuestPhone(phone = phone)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking guest phone", e)
            CheckGuestPhoneResponse(success = false, error = e.message)
        }
    }

    override suspend fun getGuestPhones(branchId: String?): GetGuestPhonesResponse {
        return try {
            Log.d(TAG, "📱 GetGuestPhones: branch=$branchId")
            remoteConnectionAPI.getGuestPhones(branchId = branchId)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting guest phones", e)
            GetGuestPhonesResponse(success = false, error = e.message)
        }
    }

    override suspend fun promoteGuest(
        phone: String,
        name: String?,
        mealCount: Int,
        fullCode: String,
        branchPrefix: String,
        branchId: String,
        branchName: String,
        staffId: String?,
        staffName: String?
    ): PromoteGuestResponse {
        return try {
            Log.d(TAG, "PromoteGuest: phone=$phone, fullCode=$fullCode, prefix=$branchPrefix")
            remoteConnectionAPI.promoteGuest(
                phone = phone,
                name = name,
                mealCount = mealCount,
                fullCode = fullCode,
                branchPrefix = branchPrefix,
                branchId = branchId,
                branchName = branchName,
                staffId = staffId,
                staffName = staffName
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error promoting guest", e)
            PromoteGuestResponse(success = false, error = e.message)
        }
    }


    override suspend fun getTodayGuests(branchId: String?, date: String?): GetTodayGuestsResponse {
        return try {
            Log.d(TAG, "👤 GetTodayGuests: branch=$branchId, date=$date")
            remoteConnectionAPI.getTodayGuests(branchId = branchId, date = date)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting today guests", e)
            GetTodayGuestsResponse(success = false, error = e.message)
        }
    }
}
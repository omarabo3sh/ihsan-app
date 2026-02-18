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
import javax.inject.Inject

/**
 * Implementation of RemoteDataSource
 *
 * SPRINT 13B: Added fullCode parameter to login, consume operations
 */
class RemoteDataSourceImpl @Inject constructor(
    private val api: RemoteConnectionAPI
) : RemoteDataSource {

    companion object {
        private const val TAG = "RemoteDataSourceImpl"
    }

    // ==================== User Operations ====================

    override suspend fun getUsers(): GetUsersResponse {
        return api.getUsers()
    }

    override suspend fun addUser(request: Any, date: String): Any {
        return api.addUsers(request as AddUserRequest, date)
    }

    override suspend fun updateUser(request: Any, date: String): Any {
        return api.updateUsers(request as AddUserRequest, date)
    }

    override suspend fun updateUserPhotos(
        userId: Int,
        profilePhotoUrl: String?,
        idCardPhotoUrl: String?,
        fullCode: String?  // NEW - SPRINT 15-17
    ): Any {
        return try {
            Log.d(TAG, "📸 Updating photos for user $userId (fullCode: $fullCode)")
            Log.d(TAG, "   profilePhotoUrl: ${profilePhotoUrl?.take(50) ?: "null"}")
            Log.d(TAG, "   idCardPhotoUrl: ${idCardPhotoUrl?.take(50) ?: "null"}")

            val result = api.updateUserPhotos(
                userId = userId,
                profilePhotoUrl = profilePhotoUrl,
                idCardPhotoUrl = idCardPhotoUrl,
                fullCode = fullCode  // NEW - SPRINT 15-17
            )

            Log.d(TAG, "📸 Successfully updated photos for user $userId")
            result
        } catch (e: Exception) {
            Log.e(TAG, "📸 Failed to update photos for user $userId", e)
            mapOf("success" to false, "error" to e.message)
        }
    }

    override suspend fun deleteUser(userId: Int): DeleteUserResponse {
        return try {
            Log.d(TAG, "Deleting user $userId from sheets")
            val response = api.deleteUser(userId)
            Log.d(TAG, "Delete user response: $response")
            response
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete user $userId from sheets", e)
            DeleteUserResponse(success = false, error = e.message)
        }
    }

    // ==================== Attendance Operations ====================

    override suspend fun uploadAttendance(date: String, request: Any): Any {
        return api.uploadAttendance(date, request as AddAttendacneRequest)
    }

    override suspend fun getTodayAttendance(date: String): GetAttendanceResponse {
        return try {
            api.getTodayAttendance(date)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting today attendance", e)
            GetAttendanceResponse(records = emptyList(), error = e.message)
        }
    }

    override suspend fun getTodayStats(date: String): GetTodayStatsResponse {
        return try {
            api.getTodayStats(date)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting today stats", e)
            GetTodayStatsResponse(error = e.message)
        }
    }

    override suspend fun checkUserConsumed(date: String, userId: Int): CheckUserConsumedResponse {
        return try {
            api.checkUserConsumed(date, userId)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking user consumed", e)
            CheckUserConsumedResponse(error = e.message)
        }
    }

    override suspend fun checkUserStatusToday(userId: Int): CheckUserStatusResponse {
        return try {
            Log.d(TAG, "Checking user status for userId: $userId")
            val response = api.checkUserStatusToday(userId)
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
            api.getTodayStatsFromSheet()
        } catch (e: Exception) {
            Log.e(TAG, "Error getting today stats from sheet", e)
            GetTodayStatsResponse(error = e.message)
        }
    }

    // ==================== Group Operations ====================

    override suspend fun getGroups(): GetGroupsResponse {
        return api.getGroups()
    }

    override suspend fun getGroup(groupId: Int): GroupModel {
        return api.getGroup(groupId)
    }

    override suspend fun getGroupMembers(groupId: Int): GetGroupMembersResponse {
        return api.getGroupMembers(groupId)
    }

    override suspend fun addGroup(request: Any): GroupOperationResponse {
        return api.addGroup(request as AddGroupRequest)
    }

    override suspend fun updateGroup(request: Any): GroupOperationResponse {
        return api.updateGroup(request as UpdateGroupRequest)
    }

    override suspend fun deleteGroup(request: Any): GroupOperationResponse {
        return api.deleteGroup(request as DeleteGroupRequest)
    }

    override suspend fun syncGroups(request: Any): GroupOperationResponse {
        return api.syncGroups(request as SyncGroupsRequest)
    }

    override suspend fun addMemberToGroup(request: Any): GroupOperationResponse {
        return api.addMemberToGroup(request as AddMemberToGroupRequest)
    }

    override suspend fun removeMemberFromGroup(request: Any): GroupOperationResponse {
        return api.removeMemberFromGroup(request as RemoveMemberFromGroupRequest)
    }

    override suspend fun syncGroupMembers(request: Any): GroupOperationResponse {
        return api.syncGroupMembers(request as SyncGroupMembersRequest)
    }

    // ==================== Login/Consume Operations (SPRINT 13B: Added fullCode) ====================

    /**
     * SPRINT 13B: Login user with fullCode
     */
    override suspend fun loginUser(
        userId: Int,
        userName: String,
        mealCount: Int,
        loginTime: String,
        staffId: String?,
        staffName: String?,
        branchId: String?,
        branchName: String?,
        fullCode: String?,  // SPRINT 13B
        userHomeBranchId: String?,  // SPRINT 16 FIX
        targetDate: String?  // EOD FIX
    ): LoginUserResponse {
        return try {
            Log.d(TAG, "Login user $userId (fullCode: $fullCode), Staff: $staffName, Branch: $branchName, HomeBranch: $userHomeBranchId, targetDate: $targetDate")
            api.loginUser(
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

    /**
     * SPRINT 13B: Consume user with fullCode
     * SPRINT 16 FIX: Added userHomeBranchId for isHomeForConsumption calculation
     */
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
        fullCode: String?,  // SPRINT 13B
        userHomeBranchId: String?,  // SPRINT 16 FIX
        targetDate: String?  // EOD FIX
    ): ConsumeUserResponse {
        return try {
            Log.d(TAG, "Consume user $userId (fullCode: $fullCode), Staff: $staffName, Branch: $branchName, HomeBranch: $userHomeBranchId, targetDate: $targetDate")
            api.consumeUser(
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
            Log.d(TAG, "Group consumption, collector fullCode: ${req.collectorFullCode}, Staff: ${req.staffName}, Branch: ${req.branchName}")
            api.groupConsumption(req)
        } catch (e: Exception) {
            Log.e(TAG, "Error group consumption", e)
            GroupConsumptionResponse(success = false, error = e.message)
        }
    }

    // ==================== Multiple Users Status Check ====================

    override suspend fun checkMultipleUsersStatusToday(userIds: String): CheckMultipleUsersStatusResponse {
        return try {
            api.checkMultipleUsersStatusToday(userIds)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking multiple users status", e)
            CheckMultipleUsersStatusResponse(error = e.message)
        }
    }

    // ==================== Utility Operations ====================

    override suspend fun updateUserIdInAttendance(
        oldUserId: Int,
        newUserId: Int,
        newUserName: String?
    ): UpdateUserIdInAttendanceResponse {
        return try {
            Log.d(TAG, "Updating user ID in attendance: $oldUserId -> $newUserId")
            api.updateUserIdInAttendance(oldUserId, newUserId, newUserName)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating user ID in attendance", e)
            UpdateUserIdInAttendanceResponse(success = false, error = e.message)
        }
    }
    override suspend fun checkUserStatusByFullCode(fullCode: String): CheckUserStatusResponse {
        return try {
            Log.d(TAG, "✅ Checking user status by fullCode: $fullCode")
            val response = api.checkUserStatusByFullCode(fullCode)
            Log.d(TAG, "✅ User $fullCode status: hasLoggedIn=${response.hasLoggedIn}, hasConsumed=${response.hasConsumed}")
            response
        } catch (e: Exception) {
            Log.e(TAG, "Error checking user status by fullCode: $fullCode", e)
            CheckUserStatusResponse(error = e.message)
        }
    }

    override suspend fun checkMultipleUsersStatusByFullCode(fullCodes: String): CheckMultipleUsersStatusResponse {
        return try {
            Log.d(TAG, "✅ Checking multiple users status by fullCodes: $fullCodes")
            api.checkMultipleUsersStatusByFullCode(fullCodes)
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
            Log.d(TAG, "AddGuest: name=$name, meals=$mealCount, phone=$phone, staff=$staffName")
            api.addGuest(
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
            Log.d(TAG, "CheckGuestPhone: $phone")
            api.checkGuestPhone(phone = phone)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking guest phone", e)
            CheckGuestPhoneResponse(success = false, error = e.message)
        }
    }

    override suspend fun getGuestPhones(branchId: String?): GetGuestPhonesResponse {
        return try {
            Log.d(TAG, "GetGuestPhones: branch=$branchId")
            api.getGuestPhones(branchId = branchId)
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
            api.promoteGuest(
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
            Log.d(TAG, "GetTodayGuests: branch=$branchId, date=$date")
            api.getTodayGuests(branchId = branchId, date = date)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting today guests", e)
            GetTodayGuestsResponse(success = false, error = e.message)
        }
    }
}
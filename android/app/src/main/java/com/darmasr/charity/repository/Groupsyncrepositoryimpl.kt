package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.GroupDao
import com.darmasr.charity.data.repository.FullSyncResult
import com.darmasr.charity.data.repository.GroupSyncRepository
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.data.repository.SyncResult
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.GroupMemberEntity
import com.darmasr.charity.model.GroupModel
import com.darmasr.charity.model.UserModel
import com.darmasr.charity.model.requests.AddMemberToGroupRequest
import com.darmasr.charity.model.requests.DeleteGroupRequest
import com.darmasr.charity.model.requests.RemoveMemberFromGroupRequest
import com.darmasr.charity.model.requests.SyncGroupMembersRequest
import com.darmasr.charity.model.requests.SyncGroupsRequest
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.util.time
import javax.inject.Inject

/**
 * Updated GroupSyncRepositoryImpl
 *
 * SPRINT 15-17 UPDATE: Works with new BeneficiaryEntity schema
 * - Primary key is now fullCode (String)
 * - odooId stores numeric part for backward compatibility
 */
class GroupSyncRepositoryImpl @Inject constructor(
    private val remoteDataSource: RemoteDataSource,
    private val groupDao: GroupDao,
    private val beneficiariesDao: BeneficiariesListDao,
    private val sharedPreferencesHandler: SharedPreferencesHandler
) : GroupSyncRepository {

    companion object {
        private const val TAG = "GroupSyncRepository"
    }

    // ==================== Group Sync Operations ====================

    override suspend fun syncAllGroupsToSheets(): SyncResult {
        return try {
            val localGroups = groupDao.loadAllGroups() ?: emptyList()

            if (localGroups.isEmpty()) {
                return SyncResult(
                    success = true,
                    message = "No groups to sync"
                )
            }

            val groupModels = localGroups.map { it.toGroupModel() }
            val response = remoteDataSource.syncGroups(SyncGroupsRequest(groupModels))

            if (response.status == "SUCCESS") {
                SyncResult(
                    success = true,
                    message = "Groups synced successfully",
                    addedCount = response.addedCount ?: 0,
                    updatedCount = response.updatedCount ?: 0
                )
            } else {
                SyncResult(
                    success = false,
                    message = response.error ?: "Unknown error"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing groups to sheets", e)
            SyncResult(
                success = false,
                message = e.message ?: "Sync failed"
            )
        }
    }

    override suspend fun syncGroupToSheets(groupId: Int): SyncResult {
        return try {
            val group = groupDao.findGroupById(groupId)
                ?: return SyncResult(false, "Group not found")

            val groupModels = listOf(group.toGroupModel())
            val response = remoteDataSource.syncGroups(SyncGroupsRequest(groupModels))

            if (response.status == "SUCCESS") {
                SyncResult(
                    success = true,
                    message = "Group synced successfully",
                    updatedCount = 1
                )
            } else {
                SyncResult(
                    success = false,
                    message = response.error ?: "Unknown error"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing group $groupId to sheets", e)
            SyncResult(
                success = false,
                message = e.message ?: "Sync failed"
            )
        }
    }

    override suspend fun fetchGroupsFromSheets(): List<GroupEntity> {
        return try {
            Log.d(TAG, "Fetching groups from sheets...")
            val response = remoteDataSource.getGroups()

            if (response.error != null) {
                Log.e(TAG, "Error fetching groups: ${response.error}")
                return groupDao.loadAllGroups() ?: emptyList()
            }

            val remoteGroups = response.groups ?: emptyList()
            Log.d(TAG, "Fetched ${remoteGroups.size} groups from sheets")

            val groupEntities = remoteGroups.map { it.toGroupEntity() }
            val deletedGroupIds = sharedPreferencesHandler.getDeletedGroupIds()

            for (group in groupEntities) {
                if (group.groupId in deletedGroupIds) {
                    Log.d(TAG, "🚫 Skipping deleted group: ${group.name} (id=${group.groupId})")
                    continue
                }
                val existing = groupDao.findGroupById(group.groupId)
                if (existing != null) {
                    groupDao.updateGroup(group)
                    Log.d(TAG, "Updated group: ${group.name}")
                } else {
                    groupDao.insertGroup(group)
                    Log.d(TAG, "Inserted new group: ${group.name}")
                }
            }

            groupDao.loadAllGroups() ?: emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching groups from sheets", e)
            groupDao.loadAllGroups() ?: emptyList()
        }
    }

    override suspend fun syncGroupDeletionToSheets(groupId: Int): SyncResult {
        return try {
            Log.d(TAG, "Syncing group deletion to sheets: $groupId")
            val response = remoteDataSource.deleteGroup(DeleteGroupRequest(groupId = groupId))

            if (response.status == "SUCCESS") {
                Log.d(TAG, "Group $groupId deleted from sheets successfully")
                SyncResult(
                    success = true,
                    message = "Group deleted from sheets",
                    updatedCount = 1
                )
            } else {
                Log.e(TAG, "Error deleting group from sheets: ${response.error}")
                SyncResult(
                    success = false,
                    message = response.error ?: "Unknown error"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing group deletion to sheets", e)
            SyncResult(
                success = false,
                message = e.message ?: "Delete sync failed"
            )
        }
    }

    // ==================== Member Sync Operations ====================

    override suspend fun syncMemberGroupToSheets(
        userId: Int,
        groupId: Int?,
        groupName: String?
    ): SyncResult {
        return try {
            val response = if (groupId != null) {
                remoteDataSource.addMemberToGroup(
                    AddMemberToGroupRequest(
                        userId = userId,
                        groupId = groupId,
                        groupName = groupName
                    )
                )
            } else {
                remoteDataSource.removeMemberFromGroup(
                    RemoveMemberFromGroupRequest(userId = userId)
                )
            }

            if (response.status == "SUCCESS") {
                SyncResult(
                    success = true,
                    message = if (groupId != null) "Member added to group" else "Member removed from group",
                    updatedCount = 1
                )
            } else {
                SyncResult(
                    success = false,
                    message = response.error ?: "Unknown error"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing member $userId group to sheets", e)
            SyncResult(
                success = false,
                message = e.message ?: "Sync failed"
            )
        }
    }

    override suspend fun syncGroupMembersToSheets(groupId: Int): SyncResult {
        return try {
            val group = groupDao.findGroupById(groupId)
                ?: return SyncResult(false, "Group not found")

            val memberEntities = groupDao.getActiveGroupMembers(groupId) ?: emptyList()
            val members = mutableListOf<UserModel>()

            for (memberEntity in memberEntities) {
                // findById now searches by odooId (backward compatible)
                val user = beneficiariesDao.findByOdooId(memberEntity.userId)
                if (user != null) {
                    members.add(user.toUserModelWithGroup(groupId, group.name))
                }
            }

            if (members.isEmpty()) {
                return SyncResult(
                    success = true,
                    message = "No members to sync"
                )
            }

            val response = remoteDataSource.syncGroupMembers(SyncGroupMembersRequest(members))

            if (response.status == "SUCCESS") {
                SyncResult(
                    success = true,
                    message = "Group members synced successfully",
                    updatedCount = response.updatedCount ?: 0
                )
            } else {
                SyncResult(
                    success = false,
                    message = response.error ?: "Unknown error"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing group $groupId members to sheets", e)
            SyncResult(
                success = false,
                message = e.message ?: "Sync failed"
            )
        }
    }

    override suspend fun syncAllMembersGroupInfoToSheets(): SyncResult {
        return try {
            val allUsers = beneficiariesDao.getAll()
            val usersWithGroups = allUsers.filter { it.groupId != null }

            if (usersWithGroups.isEmpty()) {
                return SyncResult(
                    success = true,
                    message = "No members with groups to sync"
                )
            }

            val userModels = usersWithGroups.map { user ->
                val group = user.groupId?.let { groupDao.findGroupById(it) }
                user.toUserModelWithGroup(user.groupId, group?.name)
            }

            val response = remoteDataSource.syncGroupMembers(SyncGroupMembersRequest(userModels))

            if (response.status == "SUCCESS") {
                SyncResult(
                    success = true,
                    message = "All members synced successfully",
                    updatedCount = response.updatedCount ?: 0
                )
            } else {
                SyncResult(
                    success = false,
                    message = response.error ?: "Unknown error"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing all members group info to sheets", e)
            SyncResult(
                success = false,
                message = e.message ?: "Sync failed"
            )
        }
    }

    /**
     * Fetch members from Google Sheets and restore group assignments locally
     *
     * SPRINT 15-17 UPDATE: Creates BeneficiaryEntity with fullCode as primary key
     */
    override suspend fun fetchMembersGroupInfoFromSheets(): List<BeneficiaryEntity> {
        return try {
            Log.d(TAG, "Fetching members group info from sheets...")
            val response = remoteDataSource.getUsers()

            if (response.error != null) {
                Log.e(TAG, "Error fetching users: ${response.error}")
                return beneficiariesDao.getAll()
            }

            val remoteUsers = response.items ?: response.data ?: emptyList()
            Log.d(TAG, "Fetched ${remoteUsers.size} users from sheets")

            val deletedGroupIds = sharedPreferencesHandler.getDeletedGroupIds()
            var updatedCount = 0
            var membershipCreatedCount = 0

            for (userModel in remoteUsers) {
                // ==================== SPRINT 15-17 FIX ====================
                // Determine fullCode - primary key
                val fullCode = when {
                    !userModel.fullCode.isNullOrBlank() -> userModel.fullCode.uppercase().trim()
                    userModel.id > 0 -> userModel.id.toString()
                    else -> continue // Skip invalid entries
                }

                // Extract numeric part for odooId
                val numericPart = fullCode.filter { it.isDigit() }
                val odooId = numericPart.toIntOrNull() ?: userModel.id

                // Try to find by fullCode first, then by odooId
                var localUser = beneficiariesDao.findByFullCodeIgnoreCase(fullCode)
                    ?: beneficiariesDao.findByOdooId(odooId)

                if (localUser == null) {
                    // User doesn't exist locally, create them with NEW SCHEMA
                    Log.d(TAG, "User $fullCode not found locally, creating...")
                    val safeGroupId = if (userModel.groupId != null && userModel.groupId in deletedGroupIds) null else userModel.groupId
                    val safeGroupName = if (safeGroupId == null) null else userModel.groupName
                    val newUser = BeneficiaryEntity(
                        fullCode = fullCode,
                        odooId = odooId,
                        name = userModel.name,
                        count = userModel.count ?: 1,
                        nationalId = userModel.nationalId,
                        image = userModel.photoURL,
                        groupId = safeGroupId,
                        groupName = safeGroupName,
                        branchId = userModel.branchId,
                        branchName = userModel.branchName
                    )
                    beneficiariesDao.insert(newUser)
                    localUser = newUser
                    updatedCount++
                } else {
                    // Update user's groupId if different (skip deleted groups)
                    val remoteGroupId = userModel.groupId
                    val isDeletedGroup = remoteGroupId != null && remoteGroupId in deletedGroupIds
                    if (!isDeletedGroup && localUser.groupId != remoteGroupId) {
                        val updatedUser = localUser.copy(groupId = remoteGroupId)
                        beneficiariesDao.insert(updatedUser)
                        localUser = updatedUser
                        updatedCount++
                        Log.d(TAG, "Updated user $fullCode groupId to $remoteGroupId")
                    }
                }

                // If user has a group, ensure GroupMemberEntity exists (skip deleted groups)
                if (userModel.groupId != null && userModel.groupId > 0 && userModel.groupId !in deletedGroupIds) {
                    // GroupMemberEntity still uses numeric userId
                    val existingMembership = groupDao.getGroupMember(userModel.groupId, odooId)
                    if (existingMembership == null || existingMembership.leftAt != null) {
                        val memberEntity = GroupMemberEntity(
                            groupId = userModel.groupId,
                            userId = odooId,  // GroupMemberEntity uses numeric ID
                            joinedAt = time(),
                            canPickupForGroup = true,
                            canPickupForMembers = "[]",
                            leftAt = null
                        )
                        groupDao.addMemberToGroup(memberEntity)
                        membershipCreatedCount++
                        Log.d(TAG, "Created GroupMemberEntity for user $fullCode (odooId=$odooId) in group ${userModel.groupId}")
                    }
                }
                // ==================== END FIX ====================
            }

            Log.d(TAG, "Updated $updatedCount users, created $membershipCreatedCount group memberships")
            beneficiariesDao.getAll()
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching members group info from sheets", e)
            beneficiariesDao.getAll()
        }
    }

    // ==================== Full Sync Operations ====================

    override suspend fun performFullSync(): FullSyncResult {
        val errors = mutableListOf<String>()
        var groupsUploaded = 0
        var groupsDownloaded = 0
        var membersUpdated = 0

        try {
            Log.d(TAG, "Starting full sync...")

            val fetchedGroups = fetchGroupsFromSheets()
            groupsDownloaded = fetchedGroups.size
            Log.d(TAG, "Downloaded $groupsDownloaded groups")

            val fetchedMembers = fetchMembersGroupInfoFromSheets()
            membersUpdated = fetchedMembers.count { it.groupId != null }
            Log.d(TAG, "Restored $membersUpdated member group assignments")

            val groupSyncResult = syncAllGroupsToSheets()
            if (groupSyncResult.success) {
                groupsUploaded = groupSyncResult.addedCount + groupSyncResult.updatedCount
            } else {
                errors.add("Group upload failed: ${groupSyncResult.message}")
            }

            val memberSyncResult = syncAllMembersGroupInfoToSheets()
            if (!memberSyncResult.success) {
                errors.add("Member sync failed: ${memberSyncResult.message}")
            }

            Log.d(TAG, "Full sync completed. Groups: $groupsDownloaded downloaded, $groupsUploaded uploaded. Members: $membersUpdated")

            return FullSyncResult(
                success = errors.isEmpty(),
                message = if (errors.isEmpty()) "Full sync completed successfully" else "Sync completed with errors",
                groupsUploaded = groupsUploaded,
                groupsDownloaded = groupsDownloaded,
                membersUpdated = membersUpdated,
                errors = errors
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error performing full sync", e)
            return FullSyncResult(
                success = false,
                message = e.message ?: "Full sync failed",
                errors = listOf(e.message ?: "Unknown error")
            )
        }
    }

    // ==================== Extension Functions ====================

    private fun GroupEntity.toGroupModel(): GroupModel {
        return GroupModel(
            groupId = this.groupId,
            name = this.name,
            totalMeals = this.totalMeals,
            createdAt = this.createdAt
        )
    }

    private fun GroupModel.toGroupEntity(): GroupEntity {
        return GroupEntity(
            groupId = this.groupId,
            name = this.name,
            totalMeals = this.totalMeals,
            createdAt = this.createdAt ?: time()
        )
    }

    /**
     * SPRINT 15-17 UPDATE: Uses odooId for numeric ID, fullCode for display
     */
    private fun BeneficiaryEntity.toUserModelWithGroup(
        targetGroupId: Int?,
        targetGroupName: String?
    ): UserModel {
        return UserModel(
            id = this.odooId,       // Numeric ID for API compatibility
            name = this.name ?: "",
            count = this.count,
            nationalId = this.nationalId ?: "",
            photoURL = this.image ?: "",
            groupId = targetGroupId,
            groupName = targetGroupName,
            fullCode = this.fullCode,
            branchId = this.branchId,
            branchName = this.branchName
        )
    }
}
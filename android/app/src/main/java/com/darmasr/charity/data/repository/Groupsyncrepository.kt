package com.darmasr.charity.data.repository

import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.GroupEntity

/**
 * Repository interface for syncing group data with Google Sheets
 * Updated with delete sync capability
 */
interface GroupSyncRepository {

    // ==================== Group Sync Operations ====================

    /**
     * Sync all local groups to Google Sheets
     * Creates new groups in sheets and updates existing ones
     */
    suspend fun syncAllGroupsToSheets(): SyncResult

    /**
     * Sync a single group to Google Sheets
     */
    suspend fun syncGroupToSheets(groupId: Int): SyncResult

    /**
     * Fetch all groups from Google Sheets and update local database
     * CRITICAL for app reinstall - restores all group data
     */
    suspend fun fetchGroupsFromSheets(): List<GroupEntity>

    /**
     * Sync group deletion to Google Sheets
     * NEW: Ensures deleted groups are removed from sheets too
     */
    suspend fun syncGroupDeletionToSheets(groupId: Int): SyncResult

    // ==================== Member Sync Operations ====================

    /**
     * Sync member's group assignment to Google Sheets
     * Called when a member is added to or removed from a group
     */
    suspend fun syncMemberGroupToSheets(userId: Int, groupId: Int?, groupName: String?): SyncResult

    /**
     * Sync all members of a group to Google Sheets
     */
    suspend fun syncGroupMembersToSheets(groupId: Int): SyncResult

    /**
     * Sync all members with their group info to Google Sheets
     */
    suspend fun syncAllMembersGroupInfoToSheets(): SyncResult

    /**
     * Fetch members from Google Sheets and update local group assignments
     * CRITICAL for app reinstall - restores member-group relationships
     */
    suspend fun fetchMembersGroupInfoFromSheets(): List<BeneficiaryEntity>

    // ==================== Full Sync Operations ====================

    /**
     * Full bidirectional sync: upload local changes and fetch remote changes
     * Call this on app startup to ensure data consistency
     */
    suspend fun performFullSync(): FullSyncResult
}

/**
 * Result of a sync operation
 */
data class SyncResult(
    val success: Boolean,
    val message: String,
    val addedCount: Int = 0,
    val updatedCount: Int = 0,
    val errorCount: Int = 0
)

/**
 * Result of a full sync operation
 */
data class FullSyncResult(
    val success: Boolean,
    val message: String,
    val groupsUploaded: Int = 0,
    val groupsDownloaded: Int = 0,
    val membersUpdated: Int = 0,
    val errors: List<String> = emptyList()
)
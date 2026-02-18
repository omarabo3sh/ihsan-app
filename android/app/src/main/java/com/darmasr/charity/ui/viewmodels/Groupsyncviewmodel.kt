package com.darmasr.charity.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.repository.GroupSyncRepository
import com.darmasr.charity.data.repository.SyncResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * ViewModel for manual group sync operations
 */
@HiltViewModel
class GroupSyncViewModel @Inject constructor(
    private val groupSyncRepository: GroupSyncRepository
) : ViewModel() {

    private val _syncState = MutableStateFlow<GroupSyncState>(GroupSyncState.Idle)
    val syncState: StateFlow<GroupSyncState> = _syncState.asStateFlow()

    /**
     * Perform a full bidirectional sync
     */
    fun performFullSync() {
        viewModelScope.launch {
            _syncState.emit(GroupSyncState.Syncing("Performing full sync..."))

            val result = withContext(Dispatchers.IO) {
                groupSyncRepository.performFullSync()
            }

            if (result.success) {
                _syncState.emit(
                    GroupSyncState.Success(
                        message = result.message,
                        details = "Groups uploaded: ${result.groupsUploaded}, " +
                                "Groups downloaded: ${result.groupsDownloaded}, " +
                                "Members updated: ${result.membersUpdated}"
                    )
                )
            } else {
                _syncState.emit(
                    GroupSyncState.Error(
                        message = result.message,
                        errors = result.errors
                    )
                )
            }
        }
    }

    /**
     * Sync all groups to Google Sheets
     */
    fun syncGroupsToSheets() {
        viewModelScope.launch {
            _syncState.emit(GroupSyncState.Syncing("Syncing groups to sheets..."))

            val result = withContext(Dispatchers.IO) {
                groupSyncRepository.syncAllGroupsToSheets()
            }

            handleSyncResult(result)
        }
    }

    /**
     * Sync all member group info to Google Sheets
     */
    fun syncMembersToSheets() {
        viewModelScope.launch {
            _syncState.emit(GroupSyncState.Syncing("Syncing members to sheets..."))

            val result = withContext(Dispatchers.IO) {
                groupSyncRepository.syncAllMembersGroupInfoToSheets()
            }

            handleSyncResult(result)
        }
    }

    /**
     * Fetch groups from Google Sheets
     */
    fun fetchGroupsFromSheets() {
        viewModelScope.launch {
            _syncState.emit(GroupSyncState.Syncing("Fetching groups from sheets..."))

            try {
                val groups = withContext(Dispatchers.IO) {
                    groupSyncRepository.fetchGroupsFromSheets()
                }

                _syncState.emit(
                    GroupSyncState.Success(
                        message = "Groups fetched successfully",
                        details = "Fetched ${groups.size} groups"
                    )
                )
            } catch (e: Exception) {
                _syncState.emit(
                    GroupSyncState.Error(
                        message = e.message ?: "Fetch failed",
                        errors = listOf(e.message ?: "Unknown error")
                    )
                )
            }
        }
    }

    /**
     * Fetch member group info from Google Sheets
     */
    fun fetchMembersFromSheets() {
        viewModelScope.launch {
            _syncState.emit(GroupSyncState.Syncing("Fetching members from sheets..."))

            try {
                val members = withContext(Dispatchers.IO) {
                    groupSyncRepository.fetchMembersGroupInfoFromSheets()
                }

                _syncState.emit(
                    GroupSyncState.Success(
                        message = "Members fetched successfully",
                        details = "Updated ${members.count { it.groupId != null }} members with group info"
                    )
                )
            } catch (e: Exception) {
                _syncState.emit(
                    GroupSyncState.Error(
                        message = e.message ?: "Fetch failed",
                        errors = listOf(e.message ?: "Unknown error")
                    )
                )
            }
        }
    }

    /**
     * Reset sync state
     */
    fun resetState() {
        viewModelScope.launch {
            _syncState.emit(GroupSyncState.Idle)
        }
    }

    private suspend fun handleSyncResult(result: SyncResult) {
        if (result.success) {
            _syncState.emit(
                GroupSyncState.Success(
                    message = result.message,
                    details = "Added: ${result.addedCount}, Updated: ${result.updatedCount}"
                )
            )
        } else {
            _syncState.emit(
                GroupSyncState.Error(
                    message = result.message,
                    errors = listOf(result.message)
                )
            )
        }
    }
}

/**
 * State for group sync operations
 */
sealed class GroupSyncState {
    object Idle : GroupSyncState()
    data class Syncing(val message: String) : GroupSyncState()
    data class Success(val message: String, val details: String = "") : GroupSyncState()
    data class Error(val message: String, val errors: List<String> = emptyList()) : GroupSyncState()
}
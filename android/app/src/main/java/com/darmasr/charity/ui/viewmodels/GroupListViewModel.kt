package com.darmasr.charity.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.local.dao.GroupDao
import com.darmasr.charity.data.local.dao.getGroupTotals
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.GroupRepository
import com.darmasr.charity.data.repository.GroupSyncRepository
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.util.BranchFilterManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * GroupListViewModel v3
 *
 * Adds search, branch filtering, and role-based access:
 * - Owner: sees all groups, can filter by branch, can search
 * - Admin: forced to their branch, can search within it
 *
 * Keeps all v2 performance optimizations (batch totals, local-first, skip unchanged).
 */
@HiltViewModel
class GroupListViewModel @Inject constructor(
    private val groupRepository: GroupRepository,
    private val groupSyncRepository: GroupSyncRepository,
    private val groupDao: GroupDao,
    private val beneficiariesDao: BeneficiariesListDao,
    private val branchFilterManager: BranchFilterManager,
    private val branchDao: BranchDao,
    private val authRepository: AuthRepository
) : ViewModel() {

    companion object {
        private const val TAG = "GroupListVM"
    }

    // ==================== SEARCH & FILTER STATE ====================

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedBranchFilter = MutableStateFlow<String?>(null)
    val selectedBranchFilter: StateFlow<String?> = _selectedBranchFilter.asStateFlow()

    // When true, Owner explicitly chose "All" — override effectiveBranch with null
    private val _showAllBranches = MutableStateFlow(true)

    private val _branches = MutableStateFlow<List<BranchEntity>>(emptyList())
    val branches: StateFlow<List<BranchEntity>> = _branches.asStateFlow()

    private val _isOwner = MutableStateFlow(false)
    val isOwner: StateFlow<Boolean> = _isOwner.asStateFlow()

    private val _canSwitchBranch = MutableStateFlow(false)
    val canSwitchBranch: StateFlow<Boolean> = _canSwitchBranch.asStateFlow()

    // ==================== FLOW-BASED GROUPS (REACTIVE + SEARCH + BRANCH FILTER) ====================

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val groups: StateFlow<List<GroupEntity>> = combine(
        _searchQuery.debounce(300),
        _selectedBranchFilter,
        _showAllBranches,
        branchFilterManager.getEffectiveBranchIdFlow()
    ) { query, selectedBranch, showAll, effectiveBranch ->
        // For Admin: effectiveBranch is always their assigned branch (forced by BranchFilterManager)
        // For Owner: if "All" chip selected (showAll=true) → null (no filter)
        //           if specific branch chip selected → use that branchId
        //           otherwise → fall back to effectiveBranch
        val branchId = if (showAll && _isOwner.value) null else (selectedBranch ?: effectiveBranch)
        Triple(query.trim(), branchId, Unit)
    }.flatMapLatest { (query, branchId, _) ->
        val baseFlow = when {
            query.isNotBlank() && branchId != null ->
                groupDao.searchGroupsByNameAndBranchFlow(query, branchId)
            query.isNotBlank() ->
                groupDao.searchGroupsByNameFlow(query)
            branchId != null ->
                groupDao.getGroupsByBranchFlow(branchId)
            else ->
                groupDao.getAllGroupsFlow()
        }
        baseFlow.map { groups -> enrichGroupsWithTotalsBatch(groups) }
    }.catch { e ->
        Log.e(TAG, "Error observing groups", e)
        emit(emptyList())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // ==================== LOADING & ERROR STATES ====================

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _syncStatus = MutableStateFlow<String?>(null)
    val syncStatus: StateFlow<String?> = _syncStatus.asStateFlow()

    private var initialSyncDone = false
    private var syncJob: Job? = null

    // ==================== INITIALIZATION ====================

    init {
        viewModelScope.launch {
            recalculateTotalsBatch()
        }
        viewModelScope.launch {
            try {
                val staff = authRepository.getCurrentStaff()
                _isOwner.value = staff?.getUserRole() == UserRole.OWNER
                _canSwitchBranch.value = branchFilterManager.canSwitchBranch()

                if (_isOwner.value) {
                    _branches.value = branchDao.getAllActiveBranches()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading user role/branches", e)
            }
        }
    }

    // ==================== SEARCH & FILTER METHODS ====================

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setBranchFilter(branchId: String?) {
        _selectedBranchFilter.value = branchId
        _showAllBranches.value = (branchId == null) // null = "All" chip selected
    }

    fun clearFilters() {
        _searchQuery.value = ""
        _selectedBranchFilter.value = null
        _showAllBranches.value = true
    }

    // ==================== SYNC METHODS ====================

    /**
     * Called when screen becomes visible.
     * Shows local data instantly, syncs from Sheets in background.
     */
    fun onScreenVisible() {
        if (!initialSyncDone) {
            performInitialSync()
        }
    }

    private fun performInitialSync() {
        if (syncJob?.isActive == true) return

        syncJob = viewModelScope.launch {
            try {
                val hasLocalGroups = (groupDao.loadAllGroups()?.isNotEmpty()) == true
                if (!hasLocalGroups) {
                    _isLoading.value = true
                }

                Log.d(TAG, "Performing initial sync from Sheets...")

                withContext(Dispatchers.IO) {
                    groupSyncRepository.fetchGroupsFromSheets()
                    groupSyncRepository.fetchMembersGroupInfoFromSheets()
                    recalculateTotalsBatch()
                }

                initialSyncDone = true
                Log.d(TAG, "Initial sync completed")
            } catch (e: Exception) {
                Log.e(TAG, "Initial sync failed", e)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun refreshGroups() {
        if (syncJob?.isActive == true) {
            Log.d(TAG, "Sync already in progress, skipping")
            return
        }

        syncJob = viewModelScope.launch {
            try {
                _isSyncing.value = true
                _error.value = null
                _syncStatus.value = "Syncing with Google Sheets..."

                withContext(Dispatchers.IO) {
                    groupSyncRepository.fetchGroupsFromSheets()
                    recalculateTotalsBatch()
                }

                _syncStatus.value = "Synced successfully"
                Log.d(TAG, "Refresh completed")
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing groups", e)
                _error.value = e.message ?: "Failed to refresh groups"
                _syncStatus.value = "Sync failed"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun performFullSync() {
        if (syncJob?.isActive == true) {
            _syncStatus.value = "Sync already in progress..."
            return
        }

        syncJob = viewModelScope.launch {
            try {
                _isLoading.value = true
                _error.value = null
                _syncStatus.value = "Performing full sync..."

                val result = withContext(Dispatchers.IO) {
                    groupSyncRepository.performFullSync()
                }

                withContext(Dispatchers.IO) {
                    recalculateTotalsBatch()
                }

                if (result.success) {
                    _syncStatus.value = "Sync complete: ${result.groupsDownloaded} groups, ${result.membersUpdated} members"
                } else {
                    _syncStatus.value = "Sync completed with errors"
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error performing full sync", e)
                _error.value = e.message ?: "Full sync failed"
                _syncStatus.value = "Sync failed"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun deleteGroup(groupId: Int) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                _error.value = null

                withContext(Dispatchers.IO) {
                    groupRepository.deleteGroup(groupId)

                    try {
                        groupSyncRepository.syncGroupDeletionToSheets(groupId)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error syncing deletion to Sheets", e)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error deleting group", e)
                _error.value = e.message ?: "Failed to delete group"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // ==================== BATCH TOTAL CALCULATION ====================

    private suspend fun recalculateTotalsBatch() {
        try {
            withContext(Dispatchers.IO) {
                val currentGroups = groupDao.loadAllGroups() ?: return@withContext

                val groupTotals = beneficiariesDao.getGroupTotals()

                val updates = mutableListOf<GroupEntity>()
                for (group in currentGroups) {
                    val calculatedTotal = groupTotals[group.groupId] ?: 0
                    if (group.totalMeals != calculatedTotal) {
                        Log.d(TAG, "Fixing group ${group.groupId}: ${group.totalMeals} -> $calculatedTotal")
                        updates.add(group.copy(totalMeals = calculatedTotal))
                    }
                }

                if (updates.isNotEmpty()) {
                    for (group in updates) {
                        groupDao.updateGroup(group)
                    }
                    Log.d(TAG, "Updated ${updates.size} group totals")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error recalculating group totals", e)
        }
    }

    private suspend fun enrichGroupsWithTotalsBatch(groups: List<GroupEntity>): List<GroupEntity> {
        if (groups.isEmpty()) return groups

        return withContext(Dispatchers.IO) {
            try {
                val groupTotals = beneficiariesDao.getGroupTotals()

                var hasChanges = false
                for (group in groups) {
                    val calculatedTotal = groupTotals[group.groupId] ?: 0
                    if (group.totalMeals != calculatedTotal) {
                        hasChanges = true
                        break
                    }
                }

                if (!hasChanges) return@withContext groups

                groups.map { group ->
                    val calculatedTotal = groupTotals[group.groupId] ?: group.totalMeals
                    if (group.totalMeals != calculatedTotal) {
                        group.copy(totalMeals = calculatedTotal)
                    } else {
                        group
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error enriching groups", e)
                groups
            }
        }
    }

    // ==================== ERROR HANDLING ====================

    fun clearError() { _error.value = null }
    fun clearSyncStatus() { _syncStatus.value = null }

    override fun onCleared() {
        super.onCleared()
        syncJob?.cancel()
    }
}

package com.darmasr.charity.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.repository.BranchRepository
import com.darmasr.charity.data.repository.StaffRepository
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for Staff Management
 * Sprint 14: Branch & Role Enforcement
 *
 * UPDATED:
 * - Added delete functionality with master owner protection
 * - Added canDeleteStaff() check
 * - Added isMasterOwner for UI display
 * - resetState() for success dialog
 *
 * Features:
 * - Real-time staff list from Firebase
 * - Search, filter by branch, active status
 * - CRUD operations for staff
 * - Delete with master owner protection
 */
@HiltViewModel
class StaffManagementViewModel @Inject constructor(
    private val staffRepository: StaffRepository,
    private val branchRepository: BranchRepository
) : ViewModel() {

    companion object {
        private const val TAG = "StaffMgmtVM"

        /**
         * Master Owner ID - exposed for UI to show special indicators
         */
        const val MASTER_OWNER_ID = "SExag70PxweYTMLMCSsIq3Ma8Me2"
    }

    // ==================== UI STATE ====================

    data class UiState(
        val isLoading: Boolean = false,
        val error: String? = null,
        val successMessage: String? = null,
        val isSuccess: Boolean = false,
        val canManageStaff: Boolean = false,
        val isMasterOwner: Boolean = false,
        val selectedStaff: StaffEntity? = null,
        val showCreateDialog: Boolean = false,
        val showEditDialog: Boolean = false,
        val showDeleteDialog: Boolean = false,
        val staffToDelete: StaffEntity? = null
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    // ==================== DATA FLOWS ====================

    private val _staffList = MutableStateFlow<List<StaffEntity>>(emptyList())
    val staffList: StateFlow<List<StaffEntity>> = _staffList.asStateFlow()

    private val _filteredStaffList = MutableStateFlow<List<StaffEntity>>(emptyList())
    val filteredStaffList: StateFlow<List<StaffEntity>> = _filteredStaffList.asStateFlow()

    private val _branches = MutableStateFlow<List<BranchEntity>>(emptyList())
    val branches: StateFlow<List<BranchEntity>> = _branches.asStateFlow()

    private val _currentStaff = MutableStateFlow<StaffEntity?>(null)
    val currentStaff: StateFlow<StaffEntity?> = _currentStaff.asStateFlow()

    // ==================== FILTER STATE ====================

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _showActiveOnly = MutableStateFlow(true)
    val showActiveOnly: StateFlow<Boolean> = _showActiveOnly.asStateFlow()

    private val _selectedBranchFilter = MutableStateFlow<String?>(null)
    val selectedBranchFilter: StateFlow<String?> = _selectedBranchFilter.asStateFlow()

    // ==================== INITIALIZATION ====================

    init {
        Log.d(TAG, "ViewModel initialized")
        startObserving()
        loadAllStaff()
        observeBranches()  // Changed: Now observes Flow for real-time updates
        checkPermissions()
    }

    private fun startObserving() {
        // Observe current staff
        viewModelScope.launch {
            staffRepository.observeCurrentStaff().collect { staff ->
                _currentStaff.value = staff
                checkPermissions()
                Log.d(TAG, "Current staff updated: ${staff?.displayName}, role: ${staff?.role}")
            }
        }

        // Observe all staff
        viewModelScope.launch {
            staffRepository.observeAllStaff().collect { list ->
                _staffList.value = list
                applyFilters()
                Log.d(TAG, "Staff list updated: ${list.size} members")
            }
        }

        // Combine filters
        viewModelScope.launch {
            combine(
                _staffList,
                _searchQuery,
                _showActiveOnly,
                _selectedBranchFilter
            ) { staff, query, activeOnly, branchId ->
                filterStaff(staff, query, activeOnly, branchId)
            }.collect { filtered ->
                _filteredStaffList.value = filtered
            }
        }

        staffRepository.startCurrentStaffListener()
    }

    private fun checkPermissions() {
        viewModelScope.launch {
            val currentStaff = _currentStaff.value
            val currentRole = currentStaff?.getUserRole()
            // Admin and Owner can manage staff (with different levels of access)
            val canManage = currentRole != null && currentRole.level >= UserRole.ADMIN.level
            val isMaster = staffRepository.isMasterOwner()
            _uiState.update { it.copy(
                canManageStaff = canManage,
                isMasterOwner = isMaster
            ) }
            Log.d(TAG, "Permissions: canManage=$canManage, isMaster=$isMaster, role=${currentRole?.name}")
        }
    }

    // ==================== LOAD DATA ====================

    fun loadAllStaff() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val list = staffRepository.getAllStaff()
                _staffList.value = list
                applyFilters()
                Log.d(TAG, "Loaded ${list.size} staff members")
            } catch (e: Exception) {
                Log.e(TAG, "Error loading staff", e)
                _uiState.update { it.copy(error = e.message) }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    /**
     * Observe branches in real-time from Room (which syncs with Firebase)
     * UI will automatically update when branches are added/updated/deleted
     */
    private fun observeBranches() {
        viewModelScope.launch {
            branchRepository.getAllBranchesFlow().collect { list ->
                _branches.value = list
                Log.d(TAG, "Branches updated: ${list.size} branches")
            }
        }
    }

    /**
     * Load branches - kept for compatibility with screens that call this
     * Since we now observe branches, this just triggers a sync
     */
    fun loadBranches() {
        viewModelScope.launch {
            try {
                // Trigger sync from Firebase to ensure we have latest data
                branchRepository.syncBranchesFromFirebase()
                Log.d(TAG, "Triggered branch sync from Firebase")
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing branches", e)
            }
        }
    }

    /**
     * Force refresh branches
     */
    fun refreshBranches() {
        loadBranches()
    }

    fun loadStaffById(staffId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val staff = staffRepository.getStaff(staffId)
                _uiState.update { it.copy(selectedStaff = staff, isLoading = false) }
                Log.d(TAG, "Loaded staff: ${staff?.displayName}")
            } catch (e: Exception) {
                Log.e(TAG, "Error loading staff by ID", e)
                _uiState.update { it.copy(error = e.message, isLoading = false) }
            }
        }
    }

    // ==================== FILTERS ====================

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setShowActiveOnly(show: Boolean) {
        _showActiveOnly.value = show
    }

    fun setBranchFilter(branchId: String?) {
        _selectedBranchFilter.value = branchId
    }

    private fun applyFilters() {
        _filteredStaffList.value = filterStaff(
            _staffList.value,
            _searchQuery.value,
            _showActiveOnly.value,
            _selectedBranchFilter.value
        )
    }

    private fun filterStaff(
        staff: List<StaffEntity>,
        query: String,
        activeOnly: Boolean,
        branchId: String?
    ): List<StaffEntity> {
        return staff.filter { s ->
            val matchesQuery = query.isBlank() ||
                    s.displayName.contains(query, ignoreCase = true) ||
                    s.displayNameAr?.contains(query, ignoreCase = true) == true ||
                    s.username.contains(query, ignoreCase = true)

            val matchesActive = !activeOnly || s.isActive
            val matchesBranch = branchId == null || s.branchId == branchId

            matchesQuery && matchesActive && matchesBranch
        }
    }

    // ==================== CREATE STAFF ====================

    fun openCreateDialog() {
        _uiState.update { it.copy(showCreateDialog = true) }
    }

    fun closeCreateDialog() {
        _uiState.update { it.copy(showCreateDialog = false) }
    }

    fun createStaff(
        username: String,
        password: String,
        displayName: String,
        displayNameAr: String?,
        role: UserRole,
        branchId: String?,
        branchName: String?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val newStaff = StaffEntity(
                odidUserId = "",
                username = username.lowercase().trim(),
                displayName = displayName.trim(),
                displayNameAr = displayNameAr?.trim(),
                role = role.name,
                branchId = branchId,
                branchName = branchName,
                isActive = true
            )

            val result = staffRepository.createStaff(newStaff, password)

            result.onSuccess {
                Log.d(TAG, "✅ Staff created: ${it.username}")
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isSuccess = true,
                        successMessage = "Staff ${it.displayName} created successfully",
                        showCreateDialog = false
                    )
                }
                loadAllStaff()
            }.onFailure { e ->
                Log.e(TAG, "❌ Error creating staff", e)
                _uiState.update { it.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to create staff"
                ) }
            }
        }
    }

    // ==================== EDIT STAFF ====================

    fun openEditDialog(staff: StaffEntity) {
        _uiState.update { it.copy(showEditDialog = true, selectedStaff = staff) }
    }

    fun closeEditDialog() {
        _uiState.update { it.copy(showEditDialog = false, selectedStaff = null) }
    }

    fun updateStaff(staff: StaffEntity, newPassword: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val result = staffRepository.updateStaff(staff)

            result.onSuccess {
                // Handle password change if provided
                if (!newPassword.isNullOrBlank()) {
                    val currentUserId = staffRepository.getCurrentUserId()
                    val isCurrentUser = staff.odidUserId == currentUserId

                    if (isCurrentUser) {
                        val pwResult = staffRepository.resetStaffPassword(
                            staff.odidUserId,
                            newPassword,
                            isCurrentUser = true
                        )
                        pwResult.onFailure { e ->
                            Log.e(TAG, "Password change failed", e)
                            _uiState.update { it.copy(error = "Staff updated but password change failed: ${e.message}") }
                        }
                    }
                }

                Log.d(TAG, "✅ Staff updated: ${staff.displayName}")
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isSuccess = true,
                        successMessage = "Staff ${staff.displayName} updated successfully",
                        showEditDialog = false,
                        selectedStaff = null
                    )
                }
                loadAllStaff()
            }.onFailure { e ->
                Log.e(TAG, "❌ Error updating staff", e)
                _uiState.update { it.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to update staff"
                ) }
            }
        }
    }

    // ==================== DELETE STAFF ====================

    /**
     * Check if current user can delete the specified staff
     *
     * Permission Matrix:
     * - Main Owner: Can delete anyone (except self)
     * - Owner: Can delete admins and users, CANNOT delete other owners
     * - Admin: Cannot delete anyone
     * - User: Cannot delete anyone
     */
    fun canDeleteStaff(staff: StaffEntity): Boolean {
        val current = _currentStaff.value
        val currentAuthUid = staffRepository.getCurrentUserId()
        val isMaster = currentAuthUid == MASTER_OWNER_ID

        Log.d(TAG, "canDeleteStaff: target=${staff.displayName}(${staff.odidUserId}), role=${staff.role}")
        Log.d(TAG, "canDeleteStaff: current=${current?.displayName}(${current?.odidUserId}), authUid=$currentAuthUid, isMaster=$isMaster")

        // Cannot delete master owner
        if (staff.odidUserId == MASTER_OWNER_ID) {
            Log.d(TAG, "canDeleteStaff: target is master → false")
            return false
        }

        // Cannot delete yourself
        if (staff.odidUserId == currentAuthUid || staff.odidUserId == current?.odidUserId) {
            Log.d(TAG, "canDeleteStaff: is self → false")
            return false
        }

        // Main owner can delete anyone else
        if (isMaster) {
            Log.d(TAG, "canDeleteStaff: current IS master → true")
            return true
        }

        // Need current staff for role-based checks
        if (current == null) {
            Log.d(TAG, "canDeleteStaff: current is NULL and not master → false")
            return false
        }

        val currentRole = current.getUserRole() ?: return false
        val targetRole = staff.getUserRole() ?: UserRole.USER

        // Only owners can delete
        if (currentRole != UserRole.OWNER) {
            Log.d(TAG, "canDeleteStaff: not owner → false")
            return false
        }

        // Owners can delete Admin and User, but NOT other owners
        val result = targetRole != UserRole.OWNER
        Log.d(TAG, "canDeleteStaff: owner deleting ${targetRole.name} → $result")
        return result
    }

    /**
     * Open delete confirmation dialog
     */
    fun openDeleteDialog(staff: StaffEntity) {
        _uiState.update { it.copy(
            showDeleteDialog = true,
            staffToDelete = staff
        ) }
    }

    /**
     * Close delete dialog
     */
    fun closeDeleteDialog() {
        _uiState.update { it.copy(
            showDeleteDialog = false,
            staffToDelete = null
        ) }
    }

    /**
     * Delete staff member
     */
    fun deleteStaff(staff: StaffEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val result = staffRepository.deleteStaff(staff.odidUserId)

            result.onSuccess {
                Log.d(TAG, "✅ Staff deleted: ${staff.displayName}")
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isSuccess = true,
                        successMessage = "Staff ${staff.displayName} deleted successfully",
                        showDeleteDialog = false,
                        staffToDelete = null
                    )
                }
                loadAllStaff()
            }.onFailure { e ->
                Log.e(TAG, "❌ Error deleting staff", e)
                _uiState.update { it.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to delete staff",
                    showDeleteDialog = false,
                    staffToDelete = null
                ) }
            }
        }
    }

    /**
     * Check if staff is the master owner (for UI indicator)
     */
    fun isStaffMasterOwner(staff: StaffEntity): Boolean {
        return staff.odidUserId == MASTER_OWNER_ID
    }

    // ==================== DEACTIVATE/REACTIVATE ====================

    fun deactivateStaff(staff: StaffEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val result = staffRepository.deactivateStaff(staff.odidUserId)

            result.onSuccess {
                Log.d(TAG, "✅ Staff deactivated: ${staff.displayName}")
                _uiState.update { it.copy(
                    isLoading = false,
                    successMessage = "Staff ${staff.displayName} deactivated"
                ) }
                loadAllStaff()
            }.onFailure { e ->
                Log.e(TAG, "❌ Error deactivating staff", e)
                _uiState.update { it.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to deactivate staff"
                ) }
            }
        }
    }

    fun reactivateStaff(staff: StaffEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val result = staffRepository.reactivateStaff(staff.odidUserId)

            result.onSuccess {
                Log.d(TAG, "✅ Staff reactivated: ${staff.displayName}")
                _uiState.update { it.copy(
                    isLoading = false,
                    successMessage = "Staff ${staff.displayName} reactivated"
                ) }
                loadAllStaff()
            }.onFailure { e ->
                Log.e(TAG, "❌ Error reactivating staff", e)
                _uiState.update { it.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to reactivate staff"
                ) }
            }
        }
    }

    fun toggleStaffActive(staff: StaffEntity) {
        if (staff.isActive) {
            deactivateStaff(staff)
        } else {
            reactivateStaff(staff)
        }
    }

    // ==================== PERMISSION CHECKS ====================

    /**
     * Check if current user can edit the target staff
     *
     * Permission Matrix:
     * - Main Owner: Can edit anyone (owners, admins, users)
     * - Owner: Can edit admins and users, can create owners, CANNOT edit other owners
     * - Admin: Can edit users only
     * - User: Cannot edit anyone
     */
    fun canEditStaff(staff: StaffEntity): Boolean {
        val current = _currentStaff.value
        val currentAuthUid = staffRepository.getCurrentUserId()
        val isMaster = currentAuthUid == MASTER_OWNER_ID

        // Can always edit yourself
        if (staff.odidUserId == currentAuthUid || staff.odidUserId == current?.odidUserId) return true

        // Main owner can edit anyone
        if (isMaster) return true

        // Need current staff for role-based checks
        if (current == null) return false
        val currentRole = current.getUserRole() ?: return false
        val targetRole = staff.getUserRole() ?: UserRole.USER

        return when (currentRole) {
            UserRole.OWNER -> targetRole != UserRole.OWNER // Owner can edit Admin + User, not other Owners
            UserRole.ADMIN -> targetRole == UserRole.USER || targetRole == UserRole.ADMIN // Admin can edit Admin + User
            UserRole.USER -> false
        }
    }

    fun canDeactivateStaff(staff: StaffEntity): Boolean {
        val current = _currentStaff.value
        val currentAuthUid = staffRepository.getCurrentUserId()
        val isMaster = currentAuthUid == MASTER_OWNER_ID

        // Cannot deactivate yourself
        if (staff.odidUserId == currentAuthUid || staff.odidUserId == current?.odidUserId) return false

        // Cannot deactivate master owner
        if (staff.odidUserId == MASTER_OWNER_ID) return false

        // Main owner can deactivate anyone
        if (isMaster) return true

        // Need current staff for role-based checks
        if (current == null) return false
        val currentRole = current.getUserRole() ?: return false
        val targetRole = staff.getUserRole() ?: UserRole.USER

        return when (currentRole) {
            UserRole.OWNER -> targetRole != UserRole.OWNER
            UserRole.ADMIN -> targetRole == UserRole.USER || targetRole == UserRole.ADMIN
            UserRole.USER -> false
        }
    }

    /**
     * Get list of roles the current user can assign
     * - Main Owner: OWNER, ADMIN, USER
     * - Owner: OWNER, ADMIN, USER (can create owners but not edit them)
     * - Admin: USER only
     * - User: none
     */
    fun getAssignableRoles(): List<UserRole> {
        val isMaster = staffRepository.getCurrentUserId() == MASTER_OWNER_ID
        if (isMaster) return listOf(UserRole.OWNER, UserRole.ADMIN, UserRole.USER)

        val current = _currentStaff.value ?: return emptyList()
        val currentRole = current.getUserRole() ?: return emptyList()

        return when (currentRole) {
            UserRole.OWNER -> listOf(UserRole.OWNER, UserRole.ADMIN, UserRole.USER)
            UserRole.ADMIN -> listOf(UserRole.USER)
            UserRole.USER -> emptyList()
        }
    }

    /**
     * Get roles assignable when editing a specific staff member
     * Admin editing a User can only set USER role
     * Owner editing Admin/User can set OWNER, ADMIN, USER
     * Main owner can set anything
     */
    fun getAssignableRolesForEdit(staff: StaffEntity): List<UserRole> {
        val isMaster = staffRepository.getCurrentUserId() == MASTER_OWNER_ID
        if (isMaster) return listOf(UserRole.OWNER, UserRole.ADMIN, UserRole.USER)

        val current = _currentStaff.value ?: return emptyList()
        val currentRole = current.getUserRole() ?: return emptyList()

        return when (currentRole) {
            UserRole.OWNER -> listOf(UserRole.OWNER, UserRole.ADMIN, UserRole.USER)
            UserRole.ADMIN -> listOf(UserRole.USER)  // Admin can only keep as USER
            UserRole.USER -> emptyList()
        }
    }

    // ==================== STATE MANAGEMENT ====================

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun clearSuccessMessage() {
        _uiState.update { it.copy(successMessage = null) }
    }

    /**
     * Reset state after success dialog
     */
    fun resetState() {
        _uiState.update { it.copy(
            isSuccess = false,
            successMessage = null,
            error = null
        ) }
    }

    override fun onCleared() {
        super.onCleared()
        staffRepository.stopCurrentStaffListener()
        Log.d(TAG, "ViewModel cleared")
    }
}
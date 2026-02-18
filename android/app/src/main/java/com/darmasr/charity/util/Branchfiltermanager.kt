package com.darmasr.charity.util

import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.model.SelectedBranch
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Branch Filter Manager
 * Sprint 14: Branch & Role Enforcement
 *
 * Centralizes branch filtering logic for consistent behavior across all screens.
 * Handles role-based access control for branch data.
 */
@Singleton
class BranchFilterManager @Inject constructor(
    private val authRepository: AuthRepository
) {

    /**
     * Get the effective branch ID for data filtering.
     *
     * - Owner: Can see all branches or selected branch
     * - Admin/User: Always filtered to assigned branch
     *
     * @param forceAll If true and user is Owner, returns null (all branches)
     * @return Branch ID to filter by, or null for all branches
     */
    suspend fun getEffectiveBranchId(forceAll: Boolean = false): String? {
        val currentStaff = authRepository.getCurrentStaff() ?: return null
        val selectedBranch = authRepository.getSelectedBranch()

        return when (currentStaff.getUserRole()) {
            UserRole.OWNER -> {
                if (forceAll) null else selectedBranch?.branchId
            }
            UserRole.ADMIN, UserRole.USER -> {
                // Non-owners are always restricted to their assigned branch
                currentStaff.branchId
            }
            null -> currentStaff.branchId  // Default: restrict to assigned branch
        }
    }

    /**
     * Flow of effective branch ID for reactive filtering.
     */
    fun getEffectiveBranchIdFlow(): Flow<String?> {
        return combine(
            authRepository.getCurrentStaffFlow(),
            authRepository.getSelectedBranchFlow()
        ) { staff, selectedBranch ->
            when (staff?.getUserRole()) {
                UserRole.OWNER -> selectedBranch?.branchId
                UserRole.ADMIN, UserRole.USER -> staff.branchId
                null -> null
            }
        }
    }

    /**
     * Check if current user can view data from the given branch.
     */
    suspend fun canAccessBranch(branchId: String): Boolean {
        val currentStaff = authRepository.getCurrentStaff() ?: return false

        return when (currentStaff.getUserRole()) {
            UserRole.OWNER -> true // Owner can access all branches
            UserRole.ADMIN, UserRole.USER -> currentStaff.branchId == branchId
            null -> currentStaff.branchId == branchId  // Default: check branch match
        }
    }

    /**
     * Check if current user can switch between branches.
     */
    suspend fun canSwitchBranch(): Boolean {
        val currentStaff = authRepository.getCurrentStaff() ?: return false
        return currentStaff.getUserRole() == UserRole.OWNER
    }

    /**
     * Flow indicating if user can switch branches.
     */
    fun canSwitchBranchFlow(): Flow<Boolean> {
        return authRepository.getCurrentStaffFlow().map { staff ->
            staff?.getUserRole() == UserRole.OWNER
        }
    }

    /**
     * Get the display name for current branch filter.
     */
    suspend fun getCurrentBranchDisplayName(): String? {
        val currentStaff = authRepository.getCurrentStaff() ?: return null
        val selectedBranch = authRepository.getSelectedBranch()

        return when (currentStaff.getUserRole()) {
            UserRole.OWNER -> selectedBranch?.name ?: "جميع الفروع"
            UserRole.ADMIN, UserRole.USER -> currentStaff.branchName
            null -> currentStaff.branchName  // Default: show assigned branch
        }
    }

    /**
     * Flow of current branch display name.
     */
    fun getCurrentBranchDisplayNameFlow(): Flow<String?> {
        return combine(
            authRepository.getCurrentStaffFlow(),
            authRepository.getSelectedBranchFlow()
        ) { staff, selectedBranch ->
            when (staff?.getUserRole()) {
                UserRole.OWNER -> selectedBranch?.name ?: "جميع الفروع"
                UserRole.ADMIN, UserRole.USER -> staff.branchName
                null -> null
            }
        }
    }

    /**
     * Filter a list of items by branch.
     *
     * @param items List of items to filter
     * @param getBranchId Function to extract branch ID from item
     * @return Filtered list based on user's branch access
     */
    suspend fun <T> filterByBranch(
        items: List<T>,
        getBranchId: (T) -> String?
    ): List<T> {
        val effectiveBranchId = getEffectiveBranchId()

        return if (effectiveBranchId == null) {
            items // No filter, return all
        } else {
            items.filter { getBranchId(it) == effectiveBranchId }
        }
    }

    /**
     * Create a Flow that filters items by branch.
     */
    fun <T> filterByBranchFlow(
        itemsFlow: Flow<List<T>>,
        getBranchId: (T) -> String?
    ): Flow<List<T>> {
        return combine(itemsFlow, getEffectiveBranchIdFlow()) { items, branchId ->
            if (branchId == null) {
                items
            } else {
                items.filter { getBranchId(it) == branchId }
            }
        }
    }
}

/**
 * Extension function to check if staff can access a specific branch.
 */
fun StaffEntity.canAccessBranch(branchId: String): Boolean {
    return when (getUserRole()) {
        UserRole.OWNER -> true
        UserRole.ADMIN, UserRole.USER -> this.branchId == branchId
        null -> this.branchId == branchId  // Default: check branch match
    }
}

/**
 * Extension function to check if staff is restricted to their branch.
 */
fun StaffEntity.isBranchRestricted(): Boolean {
    return getUserRole() != UserRole.OWNER
}

/**
 * Extension function to get effective branch filter for staff.
 */
fun StaffEntity.getEffectiveBranchFilter(selectedBranch: SelectedBranch?): String? {
    return when (getUserRole()) {
        UserRole.OWNER -> selectedBranch?.branchId
        UserRole.ADMIN, UserRole.USER -> branchId
        null -> branchId  // Default: restrict to assigned branch
    }
}
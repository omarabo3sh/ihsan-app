package com.darmasr.charity.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.repository.AttendanceSyncRepository
import com.darmasr.charity.data.repository.GroupRepository
import com.darmasr.charity.data.repository.UserAttendanceStatus
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.GroupIntent
import com.darmasr.charity.model.GroupState
import com.darmasr.charity.repository.GroupRepositoryImpl
import com.darmasr.charity.ui.screens.InputType
import com.darmasr.charity.util.todayDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class GroupViewModel @Inject constructor(
    private val groupRepository: GroupRepository,
    private val attendanceSyncRepository: AttendanceSyncRepository
) : ViewModel() {

    companion object {
        private const val TAG = "GroupViewModel"
    }

    private val _state = MutableStateFlow<GroupState>(GroupState.Idle)
    val state: StateFlow<GroupState> = _state.asStateFlow()

    // ==================== Event Handler ====================

    fun handleEvent(intent: GroupIntent) {
        when (intent) {
            // Loading
            is GroupIntent.LoadGroupStatus -> loadGroupStatus(intent.groupId)
            is GroupIntent.LoadUserGroup -> loadUserGroup(intent.userId)

            // Group Creation
            is GroupIntent.CreateGroupWithAdmin -> createGroupWithAdmin(intent.name, intent.adminNationalIdOrQr)
            is GroupIntent.CreateGroup -> createGroup(intent.name, intent.adminUserId)

            // Member Management
            is GroupIntent.AddMemberBySearchType -> addMemberBySearchType(intent.groupId, intent.value, intent.inputType)
            is GroupIntent.AddMemberByNationalId -> addMemberByNationalId(intent.groupId, intent.nationalId)
            is GroupIntent.AddMemberById -> addMemberById(intent.groupId, intent.userId)
            is GroupIntent.AddMemberByQr -> addMemberByQr(intent.groupId, intent.qrCode)
            is GroupIntent.AddMembers -> addMembers(intent.groupId, intent.userIds)
            is GroupIntent.RemoveMember -> removeMember(intent.groupId, intent.userId)
            is GroupIntent.LeaveGroup -> leaveGroup(intent.userId)

            // Permissions
            is GroupIntent.SetPickupPermission -> setPickupPermission(
                intent.groupId, intent.userId, intent.canPickupForGroup, intent.canPickupForMembers
            )

            // Old-style meal operations
            is GroupIntent.PickupGroupMeal -> pickupGroupMeal(intent.userId, intent.quantity)
            is GroupIntent.PickupForMember -> pickupForMember(intent.pickerId, intent.forUserId)
            is GroupIntent.AllocateGroupMeals -> allocateGroupMeals(intent.groupId, intent.date, intent.quantity)

            // New-style consumption
            is GroupIntent.ConsumeOwnMeals -> consumeOwnMeals(intent.groupId, intent.userId)
            is GroupIntent.ConsumeAllGroupMeals -> consumeAllGroupMeals(intent.groupId, intent.collectorId)
            is GroupIntent.ConsumeCustomAmount -> consumeCustomAmount(intent.groupId, intent.collectorId, intent.quantity)
            is GroupIntent.ConsumeSelectedMembers -> consumeSelectedMembers(intent.groupId, intent.collectorId, intent.selectedMemberIds)

            // Reset
            is GroupIntent.ResetState -> _state.value = GroupState.Idle
        }
    }

    // ==================== Public Helper Methods ====================

    suspend fun findUserByNationalIdOrQr(value: String): BeneficiaryEntity? {
        return withContext(Dispatchers.IO) {
            try {
                groupRepository.findUserByNationalIdOrQr(value)
            } catch (e: Exception) {
                Log.e(TAG, "Error finding user", e)
                null
            }
        }
    }

    suspend fun getUserGroup(userId: Int): GroupEntity? {
        return withContext(Dispatchers.IO) {
            try {
                groupRepository.getUserGroup(userId)
            } catch (e: Exception) {
                Log.e(TAG, "Error getting user group", e)
                null
            }
        }
    }

    suspend fun canUserPickupForGroup(userId: Int): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                groupRepository.canUserPickupForGroup(userId)
            } catch (e: Exception) {
                Log.e(TAG, "Error checking pickup permission", e)
                false
            }
        }
    }

    suspend fun getGroupMembers(groupId: Int): List<BeneficiaryEntity> {
        return withContext(Dispatchers.IO) {
            try {
                groupRepository.getGroupMembers(groupId)
            } catch (e: Exception) {
                Log.e(TAG, "Error getting group members", e)
                emptyList()
            }
        }
    }

    suspend fun getMemberPickupPermissions(groupId: Int, userId: Int): List<Int> {
        return withContext(Dispatchers.IO) {
            try {
                groupRepository.getMemberPickupPermissions(groupId, userId)
            } catch (e: Exception) {
                Log.e(TAG, "Error getting pickup permissions", e)
                emptyList()
            }
        }
    }

    /**
     * Check user status from Google Sheets - SOURCE OF TRUTH
     */
    suspend fun checkUserStatusFromSheets(userId: Int): UserAttendanceStatus {
        return withContext(Dispatchers.IO) {
            try {
                attendanceSyncRepository.checkUserStatusFromSheets(userId)
            } catch (e: Exception) {
                Log.e(TAG, "Error checking user status from sheets", e)
                UserAttendanceStatus(hasLoggedIn = false, hasConsumed = false, error = e.message)
            }
        }
    }

    /**
     * Check multiple users status from Google Sheets
     */
    suspend fun checkMultipleUsersStatusFromSheets(userIds: List<Int>): Map<Int, UserAttendanceStatus> {
        return withContext(Dispatchers.IO) {
            try {
                attendanceSyncRepository.checkMultipleUsersStatusFromSheets(userIds)
            } catch (e: Exception) {
                Log.e(TAG, "Error checking multiple users status", e)
                emptyMap()
            }
        }
    }

    // ==================== Private Methods - Group Loading ====================

    private fun loadGroupStatus(groupId: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val group = withContext(Dispatchers.IO) {
                    groupRepository.getGroup(groupId)
                } ?: throw Exception("Group not found")

                val members = withContext(Dispatchers.IO) {
                    groupRepository.getGroupMembers(groupId)
                }

                val mealStatus = withContext(Dispatchers.IO) {
                    groupRepository.getGroupMealStatus(groupId, todayDate())
                }

                val memberStatuses = withContext(Dispatchers.IO) {
                    groupRepository.getMemberMealStatuses(groupId)
                }

                _state.value = GroupState.GroupStatus(
                    group = group,
                    members = members,
                    mealStatus = mealStatus,
                    memberStatuses = memberStatuses
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error loading group status", e)
                _state.value = GroupState.Error(e.message ?: "Failed to load group")
            }
        }
    }

    private fun loadUserGroup(userId: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val group = withContext(Dispatchers.IO) {
                    groupRepository.getUserGroup(userId)
                }

                if (group != null) {
                    val members = withContext(Dispatchers.IO) {
                        groupRepository.getGroupMembers(group.groupId)
                    }
                    _state.value = GroupState.GroupLoaded(group, members)
                } else {
                    _state.value = GroupState.Error("User is not in any group")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading user group", e)
                _state.value = GroupState.Error(e.message ?: "Failed to load group")
            }
        }
    }

    // ==================== Private Methods - Group Creation ====================

    private fun createGroupWithAdmin(name: String, adminNationalIdOrQr: String) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val group = withContext(Dispatchers.IO) {
                    groupRepository.createGroupWithAdmin(name, adminNationalIdOrQr)
                }
                _state.value = GroupState.GroupCreated(group)
            } catch (e: Exception) {
                Log.e(TAG, "Error creating group", e)
                _state.value = GroupState.Error(e.message ?: "Failed to create group")
            }
        }
    }

    private fun createGroup(name: String, adminUserId: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val group = withContext(Dispatchers.IO) {
                    val newGroup = groupRepository.createGroup(name)
                    groupRepository.addMemberToGroup(newGroup.groupId, adminUserId)
                    newGroup
                }
                _state.value = GroupState.GroupCreated(group)
            } catch (e: Exception) {
                Log.e(TAG, "Error creating group", e)
                _state.value = GroupState.Error(e.message ?: "Failed to create group")
            }
        }
    }

    // ==================== Private Methods - Member Management ====================

    /**
     * Add member by specific search type (Code or National ID)
     * NOTE: Phone search removed - phone numbers are not unique
     */
    private fun addMemberBySearchType(groupId: Int, value: String, inputType: InputType) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val user = withContext(Dispatchers.IO) {
                    when (inputType) {
                        InputType.USER_ID -> {
                            // Use smart detection that handles fullCode (DMQ260227) and numeric ID
                            groupRepository.findUserByNationalIdOrQr(value.trim())
                        }
                        InputType.NATIONAL_ID -> groupRepository.findUserByNationalId(value)
                    }
                }

                if (user == null) {
                    _state.value = GroupState.Error("User not found")
                    return@launch
                }

                if (user.groupId != null && user.groupId != groupId) {
                    _state.value = GroupState.Error("User is already in another group")
                    return@launch
                }

                withContext(Dispatchers.IO) {
                    groupRepository.addMemberToGroup(groupId, user.odooId)
                }

                _state.value = GroupState.MemberAdded(user)
            } catch (e: Exception) {
                Log.e(TAG, "Error adding member by search type", e)
                _state.value = GroupState.Error(e.message ?: "Failed to add member")
            }
        }
    }

    /**
     * Add member by National ID or QR code with smart detection
     * Auto-detects if value is: User ID, National ID (14 digits), or Phone (11 digits)
     */
    private fun addMemberByNationalId(groupId: Int, nationalId: String) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val user = withContext(Dispatchers.IO) {
                    val value = nationalId.trim()

                    // Try as user ID first (short numbers, typically 1-6 digits)
                    val userId = value.toIntOrNull()
                    if (userId != null && value.length <= 6) {
                        val userById = groupRepository.findUserById(userId)
                        if (userById != null) return@withContext userById
                    }

                    // If 14 digits, try national ID
                    if (value.length == 14 && value.all { it.isDigit() }) {
                        val userByNationalId = groupRepository.findUserByNationalId(value)
                        if (userByNationalId != null) return@withContext userByNationalId
                    }

                    // NOTE: Phone search removed - phone numbers are not unique

                    // Fallback: use existing method that adds directly
                    groupRepository.addMemberByNationalIdOrQr(groupId, value)
                }

                if (user.groupId != null && user.groupId != groupId) {
                    _state.value = GroupState.Error("User is already in another group")
                    return@launch
                }

                // If user was found but not yet added (from find methods), add them
                if (user.groupId != groupId) {
                    withContext(Dispatchers.IO) {
                        groupRepository.addMemberToGroup(groupId, user.odooId)
                    }
                }

                _state.value = GroupState.MemberAdded(user)
            } catch (e: Exception) {
                Log.e(TAG, "Error adding member by national ID", e)
                _state.value = GroupState.Error(e.message ?: "Failed to add member")
            }
        }
    }

    private fun addMemberById(groupId: Int, userId: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val user = withContext(Dispatchers.IO) {
                    groupRepository.addMemberToGroup(groupId, userId)
                }
                _state.value = GroupState.MemberAdded(user)
            } catch (e: Exception) {
                Log.e(TAG, "Error adding member by ID", e)
                _state.value = GroupState.Error(e.message ?: "Failed to add member")
            }
        }
    }

    private fun addMemberByQr(groupId: Int, qrCode: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val user = withContext(Dispatchers.IO) {
                    groupRepository.addMemberToGroup(groupId, qrCode)
                }
                _state.value = GroupState.MemberAdded(user)
            } catch (e: Exception) {
                Log.e(TAG, "Error adding member by QR", e)
                _state.value = GroupState.Error(e.message ?: "Failed to add member")
            }
        }
    }

    private fun addMembers(groupId: Int, userIds: List<Int>) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                withContext(Dispatchers.IO) {
                    groupRepository.addMembersToGroup(groupId, userIds)
                }
                val members = withContext(Dispatchers.IO) {
                    groupRepository.getGroupMembers(groupId)
                }
                _state.value = GroupState.MembersUpdated(members)
            } catch (e: Exception) {
                Log.e(TAG, "Error adding members", e)
                _state.value = GroupState.Error(e.message ?: "Failed to add members")
            }
        }
    }

    private fun removeMember(groupId: Int, userId: Int) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    groupRepository.removeMemberFromGroup(groupId, userId)
                }
                val members = withContext(Dispatchers.IO) {
                    groupRepository.getGroupMembers(groupId)
                }
                _state.value = GroupState.MembersUpdated(members)
            } catch (e: Exception) {
                Log.e(TAG, "Error removing member", e)
                _state.value = GroupState.Error(e.message ?: "Failed to remove member")
            }
        }
    }

    private fun leaveGroup(userId: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                withContext(Dispatchers.IO) {
                    groupRepository.leaveGroup(userId)
                }
                _state.value = GroupState.LeftGroup
            } catch (e: Exception) {
                Log.e(TAG, "Error leaving group", e)
                _state.value = GroupState.Error(e.message ?: "Failed to leave group")
            }
        }
    }

    // ==================== Private Methods - Permissions ====================

    private fun setPickupPermission(
        groupId: Int,
        userId: Int,
        canPickupForGroup: Boolean,
        canPickupForMembers: List<Int>
    ) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    groupRepository.setMemberGroupPickupPermission(groupId, userId, canPickupForGroup)
                    groupRepository.setMemberDelegatePermissions(groupId, userId, canPickupForMembers)
                }
                val members = withContext(Dispatchers.IO) {
                    groupRepository.getGroupMembers(groupId)
                }
                _state.value = GroupState.MembersUpdated(members)
            } catch (e: Exception) {
                Log.e(TAG, "Error setting permissions", e)
                _state.value = GroupState.Error(e.message ?: "Failed to set permissions")
            }
        }
    }

    // ==================== Private Methods - Old Meal Operations ====================

    private fun pickupGroupMeal(userId: Int, quantity: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val pickup = withContext(Dispatchers.IO) {
                    groupRepository.pickupGroupMeal(userId, quantity)
                }
                _state.value = GroupState.PickupSuccess(pickup, "Successfully picked up $quantity meal(s)")
            } catch (e: Exception) {
                Log.e(TAG, "Error picking up group meal", e)
                _state.value = GroupState.Error(e.message ?: "Pickup failed")
            }
        }
    }

    private fun pickupForMember(pickerId: Int, forUserId: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val pickup = withContext(Dispatchers.IO) {
                    groupRepository.pickupMemberMeal(pickerId, forUserId)
                }
                _state.value = GroupState.PickupSuccess(pickup, "Successfully picked up meal for member")
            } catch (e: Exception) {
                Log.e(TAG, "Error picking up for member", e)
                _state.value = GroupState.Error(e.message ?: "Pickup failed")
            }
        }
    }

    private fun allocateGroupMeals(groupId: Int, date: String, quantity: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                withContext(Dispatchers.IO) {
                    groupRepository.allocateGroupMeals(groupId, date, quantity)
                }
                _state.value = GroupState.MealsAllocated
            } catch (e: Exception) {
                Log.e(TAG, "Error allocating meals", e)
                _state.value = GroupState.Error(e.message ?: "Failed to allocate meals")
            }
        }
    }

    // ==================== Private Methods - New Consumption ====================

    private fun consumeOwnMeals(groupId: Int, userId: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val result = withContext(Dispatchers.IO) {
                    groupRepository.consumeOwnMeals(groupId, userId)
                }
                if (result.success) {
                    _state.value = GroupState.ConsumptionSuccess(
                        collectorName = result.collectorName,
                        quantity = result.quantity,
                        consumptionType = result.consumptionType,
                        message = result.message
                    )
                } else {
                    _state.value = GroupState.Error(result.message)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error consuming own meals", e)
                _state.value = GroupState.Error(e.message ?: "Failed to consume meals")
            }
        }
    }

    private fun consumeAllGroupMeals(groupId: Int, collectorId: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                val result = withContext(Dispatchers.IO) {
                    groupRepository.consumeAllGroupMeals(groupId, collectorId)
                }
                if (result.success) {
                    _state.value = GroupState.ConsumptionSuccess(
                        collectorName = result.collectorName,
                        quantity = result.quantity,
                        consumptionType = result.consumptionType,
                        message = result.message
                    )
                } else {
                    _state.value = GroupState.Error(result.message)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error consuming all group meals", e)
                _state.value = GroupState.Error(e.message ?: "Failed to consume group meals")
            }
        }
    }

    private fun consumeCustomAmount(groupId: Int, collectorId: Int, quantity: Int) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                Log.d(TAG, "Consuming custom amount: groupId=$groupId, collectorId=$collectorId, quantity=$quantity")
                val result = withContext(Dispatchers.IO) {
                    groupRepository.consumeCustomAmount(groupId, collectorId, quantity)
                }
                if (result.success) {
                    _state.value = GroupState.ConsumptionSuccess(
                        collectorName = result.collectorName,
                        quantity = result.quantity,
                        consumptionType = result.consumptionType,
                        message = result.message
                    )
                } else {
                    _state.value = GroupState.Error(result.message)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error consuming custom amount", e)
                _state.value = GroupState.Error(e.message ?: "Failed to consume custom amount")
            }
        }
    }

    /**
     * Consume for selected members only
     */
    private fun consumeSelectedMembers(groupId: Int, collectorId: Int, selectedMemberIds: List<Int>) {
        viewModelScope.launch {
            _state.value = GroupState.Loading
            try {
                Log.d(TAG, "Consuming for selected members: groupId=$groupId, collectorId=$collectorId, members=${selectedMemberIds.size}")

                val impl = groupRepository as? GroupRepositoryImpl
                val result = withContext(Dispatchers.IO) {
                    impl?.consumeForSelectedMembers(groupId, collectorId, selectedMemberIds)
                        ?: throw Exception("Method not available")
                }

                if (result.success) {
                    _state.value = GroupState.ConsumptionSuccess(
                        collectorName = result.collectorName,
                        quantity = result.quantity,
                        consumptionType = result.consumptionType,
                        message = result.message
                    )
                } else {
                    _state.value = GroupState.Error(result.message)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error consuming for selected members", e)
                _state.value = GroupState.Error(e.message ?: "Failed to consume for selected members")
            }
        }
    }
    // SPRINT 15-17 FIX: Check by fullCode
    suspend fun checkUserStatusByFullCode(fullCode: String): UserAttendanceStatus {
        return withContext(Dispatchers.IO) {
            attendanceSyncRepository.checkUserStatusByFullCode(fullCode)
        }
    }
}
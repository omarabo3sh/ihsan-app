package com.darmasr.charity.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.GroupMealStatus
import com.darmasr.charity.data.repository.GroupRepository
import com.darmasr.charity.data.repository.LoginRepository
import com.darmasr.charity.data.repository.MemberMealStatus
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.data.repository.switchable.UserAlreadyConsumedException
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.QueueStats
import com.darmasr.charity.model.QueueStatus
import com.darmasr.charity.model.StaffTrackingInfo
import com.darmasr.charity.util.todayDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * ViewModel for queue management
 *
 * SPRINT 15-17 FIX:
 * - viewQueueItemInfo() now looks up user by fullCode FIRST to prevent cross-branch collision
 * - confirmServe() catches UserAlreadyConsumedException and displays proper error
 * - All operations use fullCode for lookup
 */
@HiltViewModel
class QueueViewModel @Inject constructor(
    private val queueRepository: QueueRepository,
    private val loginRepository: LoginRepository,
    private val authRepository: AuthRepository,
    private val beneficiariesDao: BeneficiariesListDao,
    private val groupRepository: GroupRepository
) : ViewModel() {

    companion object {
        private const val TAG = "QueueViewModel"
    }

    // ==================== UI STATE ====================

    private val _uiState = MutableStateFlow<QueueUiState>(QueueUiState.Idle)
    val uiState: StateFlow<QueueUiState> = _uiState.asStateFlow()

    private val _selectedTab = MutableStateFlow(QueueTab.WAITING)
    val selectedTab: StateFlow<QueueTab> = _selectedTab.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // ==================== QUEUE DATA ====================

    private val _currentBranchId = MutableStateFlow<String?>(null)
    val currentBranchId: StateFlow<String?> = _currentBranchId.asStateFlow()

    val waitingQueue: StateFlow<List<QueueEntity>> = _currentBranchId
        .filterNotNull()
        .flatMapLatest { branchId ->
            queueRepository.getWaitingQueueFlow(branchId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val servedList: StateFlow<List<QueueEntity>> = _currentBranchId
        .filterNotNull()
        .flatMapLatest { branchId ->
            queueRepository.getServedListFlow(branchId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val absentList: StateFlow<List<QueueEntity>> = _currentBranchId
        .filterNotNull()
        .flatMapLatest { branchId ->
            queueRepository.getAbsentListFlow(branchId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val queueStats: StateFlow<QueueStats> = _currentBranchId
        .filterNotNull()
        .flatMapLatest { branchId ->
            queueRepository.getQueueStatsFlow(branchId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), QueueStats())

    val nextInQueue: StateFlow<QueueEntity?> = _currentBranchId
        .filterNotNull()
        .flatMapLatest { branchId ->
            queueRepository.getNextInQueueFlow(branchId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // ==================== DIALOG STATES ====================

    private val _showUnifiedDialog = MutableStateFlow<UnifiedDialogState?>(null)
    val showUnifiedDialog: StateFlow<UnifiedDialogState?> = _showUnifiedDialog.asStateFlow()

    private val _showAbsentConfirmation = MutableStateFlow<QueueEntity?>(null)
    val showAbsentConfirmation: StateFlow<QueueEntity?> = _showAbsentConfirmation.asStateFlow()

    private val _showManualEntryDialog = MutableStateFlow(false)
    val showManualEntryDialog: StateFlow<Boolean> = _showManualEntryDialog.asStateFlow()

    // ==================== INITIALIZATION ====================

    init {
        loadCurrentBranch()
    }

    private fun loadCurrentBranch() {
        viewModelScope.launch {
            try {
                val branch = authRepository.getSelectedBranch()
                if (branch != null) {
                    _currentBranchId.value = branch.branchId
                    Log.d(TAG, "Loaded branch: ${branch.branchId} - ${branch.name}")

                    queueRepository.startQueueListener(branch.branchId, todayDate())
                } else {
                    Log.w(TAG, "No branch selected")
                    _uiState.value = QueueUiState.Error("No branch selected - لم يتم تحديد الفرع")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading branch", e)
                _uiState.value = QueueUiState.Error(e.message ?: "Error loading branch")
            }
        }
    }

    // ==================== TAB SELECTION ====================

    fun selectTab(tab: QueueTab) {
        _selectedTab.value = tab
    }

    // ==================== MANUAL ENTRY ====================

    fun showManualEntry() {
        _showManualEntryDialog.value = true
    }

    fun hideManualEntry() {
        _showManualEntryDialog.value = false
    }

    // ==================== SERVE BY QR OR MANUAL ====================

    fun processServeInput(input: String, searchType: SearchType = SearchType.CODE) {
        viewModelScope.launch {
            _isLoading.value = true
            _showManualEntryDialog.value = false

            try {
                // Find user (NOTE: Phone search removed - not unique)
                val user = when (searchType) {
                    SearchType.CODE -> beneficiariesDao.findByCodeOrId(input.trim())
                    SearchType.NATIONAL_ID -> beneficiariesDao.findByNationalId(input)
                }
                if (user == null) {
                    _isLoading.value = false
                    _uiState.value = QueueUiState.Error("User not found - لم يتم العثور على المستخدم")
                    return@launch
                }

                val branchId = _currentBranchId.value ?: run {
                    _isLoading.value = false
                    _uiState.value = QueueUiState.Error("No branch selected")
                    return@launch
                }

                // SPRINT 15-17: Use fullCode for queue lookup
                val userFullCode = user.fullCode
                val queueItem = if (!userFullCode.isNullOrEmpty()) {
                    queueRepository.getUserQueueStatus(userFullCode)
                } else {
                    queueRepository.getUserQueueStatusByOdooId(user.odooId)
                }

                if (queueItem == null || queueItem.status != QueueStatus.WAITING) {
                    _isLoading.value = false
                    _uiState.value = QueueUiState.Error("User not in waiting queue - المستخدم ليس في قائمة الانتظار")
                    return@launch
                }

                // Check if already consumed
                val hasConsumed = loginRepository.hasUserConsumedToday(user.odooId)
                if (hasConsumed) {
                    _isLoading.value = false
                    _uiState.value = QueueUiState.Error("User already consumed today - تم استلام الوجبة بالفعل")
                    return@launch
                }

                // Load group data if user has group
                if (user.groupId != null) {
                    try {
                        val groupId = user.groupId!!
                        val date = todayDate()
                        val groupStatus = groupRepository.getGroupMealStatus(groupId, date)
                        val memberStatuses = groupRepository.getMemberMealStatuses(groupId)
                        val currentMemberStatus = memberStatuses.find { it.user.odooId == user.odooId }

                        _isLoading.value = false

                        if (currentMemberStatus != null) {
                            _showUnifiedDialog.value = UnifiedDialogState(
                                user = user,
                                queueEntity = queueItem,
                                groupData = com.darmasr.charity.ui.custom_compose.GroupActionData(
                                    currentMemberStatus, groupStatus, memberStatuses
                                )
                            )
                        } else {
                            _uiState.value = QueueUiState.Error("Failed to load group data")
                        }
                    } catch (e: Exception) {
                        _isLoading.value = false
                        Log.e(TAG, "Error loading group data", e)
                        _uiState.value = QueueUiState.Error(e.message ?: "Error loading group")
                    }
                } else {
                    _isLoading.value = false
                    _showUnifiedDialog.value = UnifiedDialogState(
                        user = user,
                        queueEntity = queueItem,
                        groupData = null
                    )
                }

            } catch (e: Exception) {
                _isLoading.value = false
                Log.e(TAG, "Error processing serve input", e)
                _uiState.value = QueueUiState.Error(e.message ?: "Error processing input")
            }
        }
    }

    /**
     * SPRINT 15-17 FIX: Look up user by fullCode FIRST to prevent cross-branch collision
     *
     * Bug: When two users have the same odooId (e.g., DMQ251176 and NC251176),
     * looking up by odooId returns the wrong user.
     *
     * Fix: Look up by fullCode from the queueEntity first.
     */
    fun viewQueueItemInfo(queueEntity: QueueEntity) {
        viewModelScope.launch {
            _isLoading.value = true

            try {
                // ✅ SPRINT 15-17 FIX: Look up by fullCode FIRST to get the correct user
                val user = if (!queueEntity.fullCode.isNullOrEmpty()) {
                    Log.d(TAG, "Looking up user by fullCode: ${queueEntity.fullCode}")
                    beneficiariesDao.findByFullCode(queueEntity.fullCode!!)
                } else {
                    Log.w(TAG, "Queue item has no fullCode, falling back to odooId: ${queueEntity.odooId}")
                    beneficiariesDao.findByOdooId(queueEntity.odooId)
                }

                if (user == null) {
                    _isLoading.value = false
                    Log.e(TAG, "User not found for ${queueEntity.fullCode ?: queueEntity.odooId}")
                    _uiState.value = QueueUiState.Error("User not found in database - المستخدم غير موجود في قاعدة البيانات")
                    return@launch
                }

                Log.d(TAG, "Found user: ${user.fullCode} - ${user.name}")

                // ✅ Pre-check: is this user already SERVED? (catches multi-device race)
                val userFullCode = user.fullCode ?: ""
                if (userFullCode.isNotEmpty() && queueRepository.hasUserConsumedToday(userFullCode)) {
                    _isLoading.value = false
                    Log.w(TAG, "⚠️ User $userFullCode already SERVED in queue")
                    _uiState.value = QueueUiState.Error("تم استلام الوجبة بالفعل - User already consumed")
                    return@launch
                }

                // Load group data if user has group
                if (user.groupId != null) {
                    try {
                        val groupId = user.groupId!!
                        val date = todayDate()
                        val groupStatus = groupRepository.getGroupMealStatus(groupId, date)
                        val memberStatuses = groupRepository.getMemberMealStatuses(groupId)
                        val currentMemberStatus = memberStatuses.find { it.user.odooId == user.odooId }

                        _isLoading.value = false

                        if (currentMemberStatus != null) {
                            _showUnifiedDialog.value = UnifiedDialogState(
                                user = user,
                                queueEntity = queueEntity,
                                groupData = com.darmasr.charity.ui.custom_compose.GroupActionData(
                                    currentMemberStatus, groupStatus, memberStatuses
                                )
                            )
                        } else {
                            _uiState.value = QueueUiState.Error("Failed to load group data")
                        }
                    } catch (e: Exception) {
                        _isLoading.value = false
                        Log.e(TAG, "Error loading group data", e)
                        _uiState.value = QueueUiState.Error(e.message ?: "Error loading group")
                    }
                } else {
                    _isLoading.value = false
                    _showUnifiedDialog.value = UnifiedDialogState(
                        user = user,
                        queueEntity = queueEntity,
                        groupData = null
                    )
                }

            } catch (e: Exception) {
                _isLoading.value = false
                Log.e(TAG, "Error loading user info", e)
                _uiState.value = QueueUiState.Error(e.message ?: "Error loading user info")
            }
        }
    }

    // ==================== CONFIRM SERVE (Individual) ====================

    /**
     * SPRINT 15-17 FIX:
     * - Uses fullCode-based consume to prevent cross-branch collision
     * - Catches UserAlreadyConsumedException and displays proper error
     */
    fun confirmServe() {
        val state = _showUnifiedDialog.value ?: return
        _showUnifiedDialog.value = null // Clear synchronously to prevent double-tap

        viewModelScope.launch {
            _isLoading.value = true

            try {
                val trackingInfo = getTrackingInfo()
                val userFullCode = state.user.fullCode

                withContext(Dispatchers.IO) {
                    // ✅ Pre-check: is this user already SERVED? (catches multi-device race)
                    if (!userFullCode.isNullOrEmpty() && queueRepository.hasUserConsumedToday(userFullCode)) {
                        throw UserAlreadyConsumedException("User $userFullCode already served by another device")
                    }

                    // ✅ SPRINT 15-17 FIX: Use fullCode to consume the CORRECT user
                    if (!userFullCode.isNullOrEmpty()) {
                        Log.d(TAG, "Serving user by fullCode: $userFullCode")
                        loginRepository.consumeByFullCode(userFullCode, trackingInfo)
                        queueRepository.markAsServed(userFullCode, trackingInfo)
                    } else {
                        // Fallback for legacy users without fullCode
                        Log.w(TAG, "User has no fullCode, using odooId: ${state.user.odooId}")
                        loginRepository.serveFromQueue(state.user.odooId, trackingInfo)
                    }
                }

                _isLoading.value = false
                _uiState.value = QueueUiState.ServeSuccess(state.user.name ?: "User", state.user.count)
                Log.d(TAG, "✅ User ${userFullCode ?: state.user.odooId} served successfully")

                // Claim is automatically cleared since status changed to SERVED

            } catch (e: UserAlreadyConsumedException) {
                // ✅ FIX: Handle already-consumed exception properly
                _isLoading.value = false
                val displayCode = state.user.fullCode ?: "ID:${state.user.odooId}"
                Log.w(TAG, "❌ User $displayCode already consumed today")
                _uiState.value = QueueUiState.Error("User already consumed today - تم استلام الوجبة بالفعل اليوم")

            } catch (e: Exception) {
                _isLoading.value = false
                val displayCode = state.user.fullCode ?: "ID:${state.user.odooId}"
                Log.e(TAG, "❌ Error serving user $displayCode", e)
                _uiState.value = QueueUiState.Error(e.message ?: "Error serving user")
            }
        }
    }

    fun cancelUnifiedDialog() {
        _showUnifiedDialog.value = null
    }

    // ==================== GROUP CONSUMPTION ====================

    fun confirmGroupConsumption(
        memberId: Int,
        quantity: Int,
        consumptionType: GroupConsumptionType,
        selectedMemberIds: List<Int> = emptyList()
    ) {
        val state = _showUnifiedDialog.value ?: return
        val groupId = state.user.groupId ?: return
        _showUnifiedDialog.value = null // Clear synchronously to prevent double-tap

        viewModelScope.launch {
            _isLoading.value = true

            try {
                val trackingInfo = getTrackingInfo()
                var resultQuantity = quantity
                val memberFullCode = state.user.fullCode

                withContext(Dispatchers.IO) {
                    // ✅ Pre-check: is the current member already SERVED? (catches multi-device race)
                    if (!memberFullCode.isNullOrEmpty() && queueRepository.hasUserConsumedToday(memberFullCode)) {
                        throw UserAlreadyConsumedException("User $memberFullCode already served by another device")
                    }

                    when (consumptionType) {
                        GroupConsumptionType.OWN_MEALS -> {
                            // ✅ SPRINT 15-17 FIX: Use fullCode to consume the CORRECT user
                            if (!memberFullCode.isNullOrEmpty()) {
                                Log.d(TAG, "Group OWN_MEALS: Serving by fullCode: $memberFullCode")
                                loginRepository.consumeByFullCode(memberFullCode, trackingInfo)
                                queueRepository.markAsServed(memberFullCode, trackingInfo)
                            } else {
                                Log.w(TAG, "Group OWN_MEALS: No fullCode, using odooId: $memberId")
                                loginRepository.serveFromQueue(memberId, trackingInfo)
                            }
                            resultQuantity = state.user.count
                        }
                        GroupConsumptionType.ALL_GROUP -> {
                            val result = groupRepository.consumeAllGroupMeals(groupId, memberId)
                            resultQuantity = result.quantity
                            try {
                                if (!memberFullCode.isNullOrEmpty()) {
                                    queueRepository.markAsServed(memberFullCode, trackingInfo)
                                } else {
                                    queueRepository.markAsServedByOdooId(memberId, trackingInfo)
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Could not mark as served in queue", e)
                            }
                        }
                        GroupConsumptionType.CUSTOM_AMOUNT -> {
                            val result = groupRepository.consumeCustomAmount(groupId, memberId, quantity)
                            resultQuantity = result.quantity
                            try {
                                if (!memberFullCode.isNullOrEmpty()) {
                                    queueRepository.markAsServed(memberFullCode, trackingInfo)
                                } else {
                                    queueRepository.markAsServedByOdooId(memberId, trackingInfo)
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Could not mark as served in queue", e)
                            }
                        }
                        GroupConsumptionType.SELECT_MEMBERS -> {
                            var totalConsumed = 0
                            for (selectedId in selectedMemberIds) {
                                try {
                                    val result = groupRepository.consumeOwnMeals(groupId, selectedId)
                                    totalConsumed += result.quantity
                                } catch (e: Exception) {
                                    Log.w(TAG, "Failed to consume for member $selectedId", e)
                                }
                            }
                            resultQuantity = totalConsumed

                            // ✅ FIX: Only mark opener as served if they were in the selection
                            // consumeOwnMeals() already calls markUserAsServedInQueue for each selected member
                            // This is a safety net in case the loop didn't cover the opener
                            if (memberId in selectedMemberIds) {
                                try {
                                    if (!memberFullCode.isNullOrEmpty()) {
                                        queueRepository.markAsServed(memberFullCode, trackingInfo)
                                    } else {
                                        queueRepository.markAsServedByOdooId(memberId, trackingInfo)
                                    }
                                } catch (e: Exception) {
                                    Log.w(TAG, "Could not mark as served in queue", e)
                                }
                            }
                        }
                    }
                }

                _isLoading.value = false
                _uiState.value = QueueUiState.ServeSuccess(state.user.name ?: "User", resultQuantity)
                Log.d(TAG, "✅ Group consumption successful for ${state.user.fullCode ?: state.user.odooId}")

            } catch (e: UserAlreadyConsumedException) {
                // ✅ FIX: Handle already-consumed exception properly
                _isLoading.value = false
                val userFullCode = state.user.fullCode ?: "ID:${state.user.odooId}"
                Log.w(TAG, "❌ User $userFullCode already consumed today")
                _uiState.value = QueueUiState.Error("User already consumed today - تم استلام الوجبة بالفعل اليوم")

            } catch (e: Exception) {
                _isLoading.value = false
                Log.e(TAG, "❌ Error in group consumption", e)
                _uiState.value = QueueUiState.Error(e.message ?: "Error in group consumption")
            }
        }
    }

    // ==================== ABSENT ACTIONS ====================

    fun requestMarkAbsent(queueEntity: QueueEntity) {
        _showAbsentConfirmation.value = queueEntity
    }

    fun cancelAbsentConfirmation() {
        _showAbsentConfirmation.value = null
    }

    fun confirmMarkAbsent() {
        val queueEntity = _showAbsentConfirmation.value ?: return

        viewModelScope.launch {
            _showAbsentConfirmation.value = null
            _isLoading.value = true

            try {
                val trackingInfo = getTrackingInfo()

                withContext(Dispatchers.IO) {
                    val fullCode = queueEntity.fullCode
                    if (!fullCode.isNullOrEmpty()) {
                        queueRepository.markAsAbsent(fullCode, trackingInfo)
                    } else {
                        queueRepository.markAsAbsentByOdooId(queueEntity.odooId, trackingInfo)
                    }
                }

                _isLoading.value = false
                _uiState.value = QueueUiState.AbsentSuccess(queueEntity.userName)
                Log.d(TAG, "✅ User ${queueEntity.fullCode ?: queueEntity.odooId} marked as absent")

            } catch (e: Exception) {
                _isLoading.value = false
                Log.e(TAG, "❌ Error marking absent", e)
                _uiState.value = QueueUiState.Error(e.message ?: "Error marking absent")
            }
        }
    }

    // ==================== RETURN TO QUEUE ====================

    fun returnToQueue(queueEntity: QueueEntity) {
        viewModelScope.launch {
            _isLoading.value = true

            try {
                withContext(Dispatchers.IO) {
                    val fullCode = queueEntity.fullCode
                    if (!fullCode.isNullOrEmpty()) {
                        queueRepository.returnToQueue(fullCode)
                    } else {
                        queueRepository.returnToQueueByOdooId(queueEntity.odooId)
                    }
                }

                _isLoading.value = false
                _uiState.value = QueueUiState.ReturnSuccess(queueEntity.userName)
                Log.d(TAG, "✅ User ${queueEntity.fullCode ?: queueEntity.odooId} returned to queue")

            } catch (e: Exception) {
                _isLoading.value = false
                Log.e(TAG, "❌ Error returning to queue", e)
                _uiState.value = QueueUiState.Error(e.message ?: "Error returning to queue")
            }
        }
    }

    // ==================== HELPERS ====================

    private suspend fun getTrackingInfo(): StaffTrackingInfo? {
        return try {
            val staff = authRepository.getCurrentStaff()
            val branch = authRepository.getSelectedBranch()

            if (staff != null && branch != null) {
                StaffTrackingInfo(
                    staffId = staff.odidUserId,
                    staffName = staff.displayName,
                    branchId = branch.branchId,
                    branchName = branch.name
                )
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting tracking info", e)
            null
        }
    }

    fun resetState() {
        _uiState.value = QueueUiState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        queueRepository.stopQueueListener()
    }
}

// ==================== UI STATE ====================

sealed class QueueUiState {
    object Idle : QueueUiState()
    data class ServeSuccess(val userName: String, val mealCount: Int) : QueueUiState()
    data class AbsentSuccess(val userName: String) : QueueUiState()
    data class ReturnSuccess(val userName: String) : QueueUiState()
    data class Error(val message: String) : QueueUiState()
}

enum class QueueTab {
    WAITING, SERVED, ABSENT, GUESTS
}

enum class SearchType {
    CODE, NATIONAL_ID
}

enum class GroupConsumptionType {
    OWN_MEALS, ALL_GROUP, CUSTOM_AMOUNT, SELECT_MEMBERS
}

data class UnifiedDialogState(
    val user: BeneficiaryEntity,
    val queueEntity: QueueEntity?,
    val groupData: com.darmasr.charity.ui.custom_compose.GroupActionData?
)
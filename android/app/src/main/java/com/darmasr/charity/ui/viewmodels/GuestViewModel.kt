package com.darmasr.charity.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.GuestRepository
import com.darmasr.charity.data.repository.GuestStats
import com.darmasr.charity.data.repository.RepeatGuestInfo
import com.darmasr.charity.data.repository.switchable.SwitchableGuestRepository
import com.darmasr.charity.model.GuestEntity
import com.darmasr.charity.model.GuestPhoneRecord
import com.darmasr.charity.model.StaffTrackingInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * FIXED GuestViewModel v3:
 *
 * Bug 1 FIX: promoteGuest() emits GuestPromoted → HomeScreen navigates to AddUser
 *   AddUser handles: code generation (sequential), photo, national ID, saving
 *   After AddUser saves, AddUserViewModel.markGuestPromoted() marks GuestPhones sheet
 *
 * Bug 2 FIX: Guest stats use Room Flow → auto-update on insert (no manual reload)
 */
@HiltViewModel
class GuestViewModel @Inject constructor(
    private val guestRepository: GuestRepository,
    private val switchableGuestRepository: SwitchableGuestRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    companion object {
        private const val TAG = "GuestViewModel"
    }

    // ==================== UI State ====================
    private val _uiState = MutableStateFlow<GuestUiState>(GuestUiState.Idle)
    val uiState: StateFlow<GuestUiState> = _uiState.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // ==================== Data (FIX Bug 2: Flow-based) ====================
    private val _todayGuests = MutableStateFlow<List<GuestEntity>>(emptyList())
    val todayGuests: StateFlow<List<GuestEntity>> = _todayGuests.asStateFlow()

    private val _guestStats = MutableStateFlow(GuestStats())
    val guestStats: StateFlow<GuestStats> = _guestStats.asStateFlow()

    // ==================== Repeat Guest ====================
    private val _repeatGuestInfo = MutableStateFlow<RepeatGuestInfo?>(null)
    val repeatGuestInfo: StateFlow<RepeatGuestInfo?> = _repeatGuestInfo.asStateFlow()

    // ==================== Dialog ====================
    private val _showGuestDialog = MutableStateFlow(false)
    val showGuestDialog: StateFlow<Boolean> = _showGuestDialog.asStateFlow()

    // ==================== Phone History ====================
    private val _phoneHistory = MutableStateFlow<List<GuestEntity>>(emptyList())
    val phoneHistory: StateFlow<List<GuestEntity>> = _phoneHistory.asStateFlow()

    private val _showPhoneHistoryDialog = MutableStateFlow(false)
    val showPhoneHistoryDialog: StateFlow<Boolean> = _showPhoneHistoryDialog.asStateFlow()

    private val _currentPhoneNumber = MutableStateFlow<String?>(null)
    val currentPhoneNumber: StateFlow<String?> = _currentPhoneNumber.asStateFlow()

    // ==================== Guest Phone Records ====================
    private val _guestPhoneRecords = MutableStateFlow<List<GuestPhoneRecord>>(emptyList())
    val guestPhoneRecords: StateFlow<List<GuestPhoneRecord>> = _guestPhoneRecords.asStateFlow()

    private var guestFlowJob: Job? = null

    // ==================== Init ====================
    init {
        observeGuestStats()
        observeBranchChanges()
    }

    /**
     * FIX Bug 2: Room Flow → stats auto-update when guest is inserted
     */
    private fun observeGuestStats() {
        guestFlowJob?.cancel()
        guestFlowJob = viewModelScope.launch {
            try {
                val branch = authRepository.getSelectedBranch()
                val guestsFlow = if (branch != null) {
                    guestRepository.getTodayGuestsByBranchFlow(branch.branchId)
                } else {
                    guestRepository.getTodayGuestsFlow()
                }
                guestsFlow.collect { guests ->
                    _todayGuests.value = guests
                    _guestStats.value = GuestStats(
                        totalGuests = guests.size,
                        totalMeals = guests.sumOf { it.mealCount }
                    )
                    Log.d(TAG, "📊 Guest stats (Flow): ${guests.size} guests, ${guests.sumOf { it.mealCount }} meals")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error observing guest stats", e)
            }
        }
    }

    private fun observeBranchChanges() {
        viewModelScope.launch {
            authRepository.getSelectedBranchFlow()
                .distinctUntilChanged { old, new -> old?.branchId == new?.branchId }
                .collect {
                    Log.d(TAG, "🔄 Branch changed - restarting guest observation")
                    observeGuestStats()
                }
        }
    }

    fun refreshData() { observeGuestStats() }

    // ==================== Dialog Actions ====================

    fun showGuestDialog() {
        _repeatGuestInfo.value = null
        _showGuestDialog.value = true
    }

    fun hideGuestDialog() {
        _showGuestDialog.value = false
        _repeatGuestInfo.value = null
    }

    fun checkRepeatGuest(phoneNumber: String) {
        viewModelScope.launch {
            try {
                _repeatGuestInfo.value = guestRepository.checkRepeatGuest(phoneNumber)
            } catch (e: Exception) {
                Log.e(TAG, "Error checking repeat guest", e)
                _repeatGuestInfo.value = null
            }
        }
    }

    // ==================== Quick Serve ====================

    fun quickServeGuest(name: String?, mealCount: Int, phoneNumber: String?) {
        viewModelScope.launch {
            _isLoading.value = true
            _showGuestDialog.value = false
            try {
                val trackingInfo = getTrackingInfo()
                val result = guestRepository.quickServeGuest(
                    name = name, mealCount = mealCount,
                    phoneNumber = phoneNumber, trackingInfo = trackingInfo
                )
                result.onSuccess { guest ->
                    _uiState.value = GuestUiState.GuestServed(
                        name = guest.name, mealCount = guest.mealCount, guestId = guest.guestId
                    )
                }.onFailure { e ->
                    _uiState.value = GuestUiState.Error(e.message ?: "Error")
                }
            } catch (e: Exception) {
                _uiState.value = GuestUiState.Error(e.message ?: "Error")
            } finally {
                _isLoading.value = false
                _repeatGuestInfo.value = null
            }
        }
    }

    // ==================== FIX Bug 1: Promote → Navigate to AddUser ====================

    /**
     * Promote = emit GuestPromoted state → HomeScreen navigates to AddUser
     * AddUser screen:
     *   - Pre-fills name, phone, mealCount
     *   - Generates sequential fullCode via generateAndReserveCode()
     *   - User adds photo, national ID, etc.
     *   - On save, AddUserViewModel calls markGuestPromoted() on GuestPhones sheet
     */
    fun promoteGuest(phoneNumber: String, name: String?, mealCount: Int) {
        val cleanName = name
            ?.replace("[ضيف] ", "")
            ?.replace("[ضيف]", "")
            ?.trim() ?: ""

        _showGuestDialog.value = false

        _uiState.value = GuestUiState.GuestPromoted(
            fullCode = "",
            name = cleanName,
            phone = phoneNumber
        )
        Log.d(TAG, "🎉 Promote → navigate to AddUser: name=$cleanName, phone=$phoneNumber")
    }

    // ==================== Sync / Records ====================

    fun loadGuestPhoneRecords() {
        viewModelScope.launch {
            try {
                val branch = authRepository.getSelectedBranch()
                val result = switchableGuestRepository.getGuestPhoneRecords(branch?.branchId)
                if (result.success) {
                    _guestPhoneRecords.value = result.guests ?: emptyList()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading guest phone records", e)
            }
        }
    }

    fun syncGuestsToSheets() {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                val result = guestRepository.syncToSheets()
                result.onSuccess { count ->
                    if (count > 0) _uiState.value = GuestUiState.SyncComplete(count)
                }.onFailure { e ->
                    _uiState.value = GuestUiState.Error("Sync failed: ${e.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing", e)
            } finally {
                _isLoading.value = false
            }
        }
    }

    // ==================== Phone History ====================

    fun viewPhoneHistory(phoneNumber: String) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                val history = guestRepository.getGuestHistoryByPhone(phoneNumber)
                _phoneHistory.value = history
                _currentPhoneNumber.value = phoneNumber
                _showPhoneHistoryDialog.value = true
            } catch (e: Exception) {
                _uiState.value = GuestUiState.Error(e.message ?: "Error")
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun hidePhoneHistoryDialog() {
        _showPhoneHistoryDialog.value = false
        _phoneHistory.value = emptyList()
        _currentPhoneNumber.value = null
    }

    fun resetState() { _uiState.value = GuestUiState.Idle }

    // ==================== Helpers ====================

    private suspend fun getTrackingInfo(): StaffTrackingInfo? {
        return try {
            val staff = authRepository.getCurrentStaff()
            val branch = authRepository.getSelectedBranch()
            if (staff != null && branch != null) {
                StaffTrackingInfo(
                    staffId = staff.odidUserId, staffName = staff.displayName,
                    branchId = branch.branchId, branchName = branch.name
                )
            } else null
        } catch (e: Exception) { null }
    }
}

// ==================== UI State ====================
sealed class GuestUiState {
    object Idle : GuestUiState()
    data class GuestServed(val name: String, val mealCount: Int, val guestId: Int) : GuestUiState()
    data class GuestPromoted(val fullCode: String, val name: String, val phone: String) : GuestUiState()
    data class SyncComplete(val count: Int) : GuestUiState()
    data class Error(val message: String) : GuestUiState()
}
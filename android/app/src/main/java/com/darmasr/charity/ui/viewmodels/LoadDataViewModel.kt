package com.darmasr.charity.ui.viewmodels

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.QueueDao
import com.darmasr.charity.data.repository.AttendanceSyncRepository
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.BranchRepository
import com.darmasr.charity.data.repository.GroupMealStatus
import com.darmasr.charity.data.repository.GroupSyncRepository
import com.darmasr.charity.data.repository.SettingsRepository
import com.darmasr.charity.data.repository.LoginRepository
import com.darmasr.charity.data.repository.MemberMealStatus
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.data.repository.RealtimeQueueStats
import com.darmasr.charity.data.repository.RemoteDataSource

import com.darmasr.charity.data.repository.UpdateDataSourceRepository
import com.darmasr.charity.data.sync.BeneficiariesSyncManager
import com.darmasr.charity.data.sync.EndOfDaySyncManager
import com.darmasr.charity.data.repository.switchable.SwitchableGuestRepository
import com.darmasr.charity.model.AppIntent
import com.darmasr.charity.model.AppState
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.HomeScreenModel
import com.darmasr.charity.model.SelectedBranch
import com.darmasr.charity.model.StaffTrackingInfo
import com.darmasr.charity.ui.usecases.UploadImageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * LoadDataViewModel - Main ViewModel for Home Screen
 *
 * SPRINT 14 UPDATE:
 * - Added branch filtering for stats based on selected branch code range
 * - Stats now only show beneficiaries/attendance within the branch's code range
 * - Owner sees all data when no specific branch filter is applied
 * - FIX: Added distinctUntilChanged to prevent duplicate refreshes
 *
 * SPRINT 15-17 FIX:
 * - All status checks now use fullCode to prevent cross-branch collisions
 * - Local fallback queries use findByFullCode instead of findById
 *
 * SPRINT 15 UPDATE:
 * - Auto-imports beneficiaries, groups, branches on startup
 * - Triggers instant refresh when data source changes
 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
@HiltViewModel
class LoadDataViewModel @Inject constructor(
    private val loginRepository: LoginRepository,
    private val updateDataSourceRepository: UpdateDataSourceRepository,
    private val sharedPreferencesHandler: SharedPreferencesHandler,
    private val beneficiariesListDao: BeneficiariesListDao,
    private val attendanceLogDao: AttendanceLogDao,
    private val attendanceSyncRepository: AttendanceSyncRepository,
    private val uploadImageUseCase: UploadImageUseCase,
    private val remoteDataSource: RemoteDataSource,
    private val groupSyncRepository: GroupSyncRepository,
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    // Sprint C1: Sync managers for all users
    private val beneficiariesSyncManager: BeneficiariesSyncManager,
    private val endOfDaySyncManager: EndOfDaySyncManager,
    // Sprint 16: Queue for today's stats (fast, real-time)
    private val queueDao: QueueDao,
    // FIX: Queue repository to start Firebase listener on app start
    private val queueRepository: QueueRepository,
    // Guest dual storage: sync Firestore guests → Room for Statistics
    private val switchableGuestRepository: SwitchableGuestRepository,
    // Branch repository for syncing branch data (including logoUrl)
    private val branchRepository: BranchRepository
) : ViewModel() {

    companion object {
        private const val TAG = "LoadDataViewModel"
        private const val AUTO_REFRESH_INTERVAL =
            60_000L  // Reduced to 60s backup — RTDB /stats listener handles real-time updates
        private const val BENEFICIARY_SYNC_INTERVAL =
            3 * 60 * 1000L  // 3 minutes — 4,000 calls/day with 20 devices (20% of quota)
    }

    // ==================== STATE ====================

    private val _state = MutableStateFlow<AppState>(AppState.Ideal)
    val state: StateFlow<AppState> = _state.asStateFlow()

    private val _isAutoRefreshEnabled = MutableStateFlow(true)
    val isAutoRefreshEnabled: StateFlow<Boolean> = _isAutoRefreshEnabled.asStateFlow()

    // Language state
    val isArabic: StateFlow<Boolean> = sharedPreferencesHandler.isArabic
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    // ==================== SPRINT 14: BRANCH-FILTERED HOME DATA ====================

    // Store raw counts from SharedPreferences
    private val _rawTotalBeneficiaries = MutableStateFlow(0)
    private val _rawTotalMeals = MutableStateFlow(0)
    private val _rawLoginMembers = MutableStateFlow(0)
    private val _rawLoginMeals = MutableStateFlow(0)
    private val _rawConsumedMembers = MutableStateFlow(0)
    private val _rawConsumedMeals = MutableStateFlow(0)

    // Branch-filtered home data
    val homeData: StateFlow<HomeScreenModel> = combine(
        _rawTotalBeneficiaries,
        _rawTotalMeals,
        _rawLoginMembers,
        _rawLoginMeals,
        _rawConsumedMembers,
        _rawConsumedMeals
    ) { values ->
        HomeScreenModel(
            totalCountOfBeneficiaries = values[0],
            totalCountOfMeal = values[1],
            totalLoginMember = values[2],
            totalLoginMeal = values[3],
            totalConsumptionMeal = values[4],
            totalConsumedMeal = values[5]
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        HomeScreenModel()
    )

    // ==================== INITIALIZATION ====================

    // Job to cancel previous refresh when branch changes rapidly
    private var statsRefreshJob: Job? = null
    // Job for RTDB stats listener (cancelled/restarted on branch change)
    private var realtimeStatsJob: Job? = null

    init {
        // Check for day change on startup
        checkAndHandleDayChange()

        // ARCHITECTURE UPDATE: Start Firebase ChildEventListeners for beneficiaries & groups
        startFirebaseListeners()

        syncGuestsOnStartup()
        startAutoRefresh()
        startPeriodicBeneficiarySync()

        // FIX: Start queue listener immediately so Home stats don't require Queue screen
        startQueueListenerOnStartup()

        // Observe branch changes and refresh stats
        observeBranchChanges()

        // FIX: Observe queue table changes → instant stats refresh on all devices
        observeQueueChanges()

        // REAL-TIME: Observe RTDB /stats node for instant cross-device updates
        startRealtimeStatsListener()

        // Auto-import beneficiaries from Sheets on startup (background, non-blocking, SILENT)
        // Uses silentSync() which does NOT touch _syncState — manual import still works
        viewModelScope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "📥 Auto-importing beneficiaries from Sheets on startup...")
                beneficiariesSyncManager.silentSync()
                Log.d(TAG, "✅ Beneficiaries auto-import complete")
            } catch (e: Exception) {
                Log.e(TAG, "Beneficiaries auto-import failed (will use cached data)", e)
            }
        }

        // Auto-import groups from Sheets on startup (background, non-blocking)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "📥 Auto-importing groups from Sheets on startup...")
                groupSyncRepository.fetchGroupsFromSheets()
                groupSyncRepository.fetchMembersGroupInfoFromSheets()
                Log.d(TAG, "✅ Groups auto-import complete")
            } catch (e: Exception) {
                Log.e(TAG, "Groups auto-import failed (will use cached data)", e)
            }
        }

        // Sync branches from Firebase on startup (includes logoUrl)
        // FIX: Without this, branch logo changes aren't picked up until app reinstall
        viewModelScope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "📥 Syncing branches from Firebase on startup...")
                branchRepository.syncBranchesFromFirebase()
                Log.d(TAG, "✅ Branches synced (including logo URLs)")

                // Refresh selectedBranch from Room to pick up updated logoUrl
                val currentBranch = authRepository.getSelectedBranch()
                if (currentBranch != null) {
                    val freshBranch = branchRepository.getBranchById(currentBranch.branchId)
                    if (freshBranch != null) {
                        authRepository.setSelectedBranch(
                            SelectedBranch.fromEntity(freshBranch)
                        )
                        Log.d(TAG, "✅ Selected branch refreshed: ${freshBranch.name}, logo: ${freshBranch.logoUrl?.take(30) ?: "none"}")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Branch sync failed (will use cached data)", e)
            }
        }
    }


    /**
     * FIX: Observe queue table changes → instant stats refresh on all devices.
     *
     * Problem: Home stats only refreshed every 10 seconds (auto-refresh polling).
     * When Device B gets a queue change via ChildEventListener → Room insert,
     * the stats wouldn't update until the next 10-second cycle.
     *
     * Fix: Room Flow emits every time the queue table changes (insert/update/delete).
     * This triggers an immediate stats recalculation, so all devices show
     * the same numbers within ~1 second.
     *
     * Uses debounce to avoid recalculating on every single onChildAdded during initial load.
     */
    private fun observeQueueChanges() {
        viewModelScope.launch {
            val todayDate = getTodayDateString()
            queueDao.getQueueByDateFlow(todayDate)
                .debounce(500) // Wait 500ms after last change (batches initial load)
                .collect { queueItems ->
                    Log.d(TAG, "📊 Queue table changed: ${queueItems.size} items → refreshing stats")
                    val branch = authRepository.getSelectedBranch()
                    refreshBranchFilteredStats(branch)
                }
        }

        // Also observe beneficiary table → instant count update after add/edit/delete/import
        viewModelScope.launch {
            beneficiariesListDao.getAllFlow()
                .debounce(1000) // Wait 1s (import inserts many rows rapidly)
                .collect { beneficiaries ->
                    Log.d(TAG, "📊 Beneficiaries table changed: ${beneficiaries.size} → refreshing stats")
                    val branch = authRepository.getSelectedBranch()
                    refreshBranchFilteredStats(branch)
                }
        }
    }

    /**
     * REAL-TIME STATS: Listen to RTDB /stats node for instant cross-device updates.
     *
     * This is a lightweight ValueEventListener on a ~500 byte node that provides:
     * - Total login/served/absent counts + meal totals
     * - Prefix-based breakdowns for branch filtering
     *
     * Updates _rawLoginMembers/_rawLoginMeals/_rawConsumedMembers/_rawConsumedMeals
     * directly from RTDB without going through Room DB.
     */
    private fun startRealtimeStatsListener() {
        viewModelScope.launch {
            try {
                val branch = authRepository.getSelectedBranch()
                val branchId = branch?.branchId ?: "darmasr"
                val date = getTodayDateString()
                val prefix = branch?.prefix ?: ""
                startRealtimeStatsCollection(branchId, date, prefix)
            } catch (e: Exception) {
                Log.e(TAG, "Error starting realtime stats listener", e)
            }
        }
    }

    private fun startRealtimeStatsCollection(branchId: String, date: String, prefix: String) {
        realtimeStatsJob?.cancel()
        realtimeStatsJob = viewModelScope.launch {
            queueRepository.observeRealtimeStats(branchId, date)
                .collect { stats ->
                    if (prefix.isNotBlank() && stats.byPrefix.isNotEmpty()) {
                        // Use prefix-filtered stats
                        val prefixStats = stats.byPrefix[prefix]
                        if (prefixStats != null) {
                            _rawLoginMembers.value = prefixStats.loginCount
                            _rawLoginMeals.value = prefixStats.loginMeals
                            _rawConsumedMembers.value = prefixStats.servedCount
                            _rawConsumedMeals.value = prefixStats.servedMeals
                        } else {
                            // Prefix not in stats — means 0 activity for this prefix
                            _rawLoginMembers.value = 0
                            _rawLoginMeals.value = 0
                            _rawConsumedMembers.value = 0
                            _rawConsumedMeals.value = 0
                        }
                    } else {
                        // No prefix filter — use totals
                        _rawLoginMembers.value = stats.totalLoginMembers
                        _rawLoginMeals.value = stats.totalLoginMeals
                        _rawConsumedMembers.value = stats.totalServedMembers
                        _rawConsumedMeals.value = stats.totalServedMeals
                    }
                    Log.d(TAG, "📊 RTDB stats update: login=${_rawLoginMembers.value}/${_rawLoginMeals.value}, served=${_rawConsumedMembers.value}/${_rawConsumedMeals.value}")
                }
        }
    }

    /**
     * FIX: Start queue Firebase listener on app startup.
     * Previously, queue data only synced to Room when QueueScreen was opened,
     * causing Home stats (login/consumed counts) to be empty until user visited Queue screen.
     * Now the listener starts immediately, so Home stats are populated from the start.
     *
     * Also re-starts when branch changes (via observeBranchChanges).
     */
    private fun startQueueListenerOnStartup() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val branch = authRepository.getSelectedBranch()
                val branchId = branch?.branchId ?: "darmasr"
                val date = getTodayDateString()
                Log.d(TAG, "🚀 Starting queue listener on startup: branch=$branchId, date=$date")
                queueRepository.startQueueListener(branchId, date)

                // FIX: Bulk-load ALL items from Firebase in one shot (awaited).
                // This ensures Room + cache have ALL data BEFORE stats are calculated.
                // Without this, Home screen shows 0 until ChildEventListener trickles items in.
                val loaded = queueRepository.bulkLoadFromFirebase(branchId, date)
                Log.d(TAG, "📦 Bulk-loaded $loaded queue items → refreshing stats")

                // Now that Room has data, refresh stats immediately
                refreshBranchFilteredStats(branch)
            } catch (e: Exception) {
                Log.e(TAG, "Error starting queue listener on startup", e)
            }
        }
    }

    /**
     * Start Firebase ChildEventListeners.
     * Only queue listener is needed — beneficiaries/groups sync from Sheets → Room directly.
     * Queue listener provides real-time login/consume/serve sync across all devices.
     */
    private fun startFirebaseListeners() {
        // Queue listener is started separately in init via queueRepository
        // Beneficiaries and groups do NOT need Firebase listeners — they sync from Sheets → Room
        Log.d(TAG, "🚀 Firebase listeners: queue only (beneficiaries/groups use Sheets → Room)")
    }

    /**
     * Observe selected branch changes and refresh stats accordingly
     *
     * FIX: Uses distinctUntilChanged to prevent duplicate refreshes
     * when the same branch is emitted multiple times
     */
    private fun observeBranchChanges() {
        viewModelScope.launch {
            authRepository.getSelectedBranchFlow()
                .distinctUntilChanged { old, new ->
                    // Only trigger if branchId actually changed
                    old?.branchId == new?.branchId
                }
                .collect { branch ->
                    Log.d(
                        TAG,
                        "🔄 Branch changed: ${branch?.name} (${branch?.codeRangeStart}-${branch?.codeRangeEnd})"
                    )

                    // FIX: Restart queue listener for new branch
                    val branchId = branch?.branchId ?: "darmasr"
                    val date = getTodayDateString()
                    queueRepository.startQueueListener(branchId, date)

                    // Restart RTDB stats listener for new branch
                    val prefix = branch?.prefix ?: ""
                    startRealtimeStatsCollection(branchId, date, prefix)

                    // Cancel any previous refresh job to prevent duplicates
                    statsRefreshJob?.cancel()

                    // Start new refresh (for beneficiary counts which are not in RTDB)
                    statsRefreshJob = launch {
                        refreshBranchFilteredStats(branch)
                    }
                }
        }
    }

    /**
     * Refresh stats filtered by branch
     * SPRINT 16: Uses prefix-based filtering for accurate counts
     * Priority: 1. Filter by prefix (most reliable), 2. Filter by branchId, 3. Show all
     *
     * TODAY'S STATS (login/consumed): Uses QUEUE data (real-time from Firebase = FAST)
     * BENEFICIARIES: Uses BeneficiariesListDao (from Sheets sync)
     */
    private suspend fun refreshBranchFilteredStats(branch: SelectedBranch?) {
        withContext(Dispatchers.IO) {
            try {
                val todayDate = getTodayDateString()

                if (branch != null) {
                    val prefix = branch.prefix
                    val branchId = branch.branchId

                    Log.d(
                        TAG,
                        "📊 Refreshing stats for branch: ${branch.name} (prefix=$prefix, branchId=$branchId)"
                    )

                    // ==================== BENEFICIARIES (from Sheets sync) ====================
                    val totalBeneficiaries: Int
                    val totalMeals: Int

                    if (prefix.isNotBlank()) {
                        totalBeneficiaries = beneficiariesListDao.countByPrefix(prefix)
                        totalMeals = beneficiariesListDao.sumMealsByPrefix(prefix)
                        Log.d(TAG, "📊 Beneficiaries by PREFIX '$prefix': $totalBeneficiaries")
                    } else if (branchId.isNotBlank()) {
                        totalBeneficiaries = beneficiariesListDao.countByBranchId(branchId)
                        totalMeals = beneficiariesListDao.sumMealsByBranchId(branchId)
                        Log.d(TAG, "📊 Beneficiaries by BRANCH_ID '$branchId': $totalBeneficiaries")
                    } else {
                        totalBeneficiaries = beneficiariesListDao.count()
                        totalMeals = beneficiariesListDao.getAll().sumOf { it.count }
                        Log.d(TAG, "📊 All beneficiaries: $totalBeneficiaries")
                    }

                    // ==================== TODAY'S STATS (from Queue - FAST!) ====================
                    // Queue is real-time synced with Firebase, no slow Sheets API calls
                    val loginMembers: Int
                    val loginMeals: Int
                    val consumedMembers: Int
                    val consumedMeals: Int

                    if (prefix.isNotBlank()) {
                        // Filter by fullCode prefix (e.g., "DMQ" → matches "DMQ260001")
                        loginMembers = queueDao.countLoginsByPrefix(todayDate, prefix)
                        loginMeals = queueDao.sumLoginMealsByPrefix(todayDate, prefix)
                        consumedMembers = queueDao.countServedByPrefix(todayDate, prefix)
                        consumedMeals = queueDao.sumServedMealsByPrefix(todayDate, prefix)
                        Log.d(TAG, "📊 Queue by PREFIX '$prefix': login=$loginMembers, consumed=$consumedMembers")
                    } else if (branchId.isNotBlank()) {
                        // Filter by branchId
                        loginMembers = queueDao.getTotalCountByBranch(todayDate, branchId)
                        loginMeals = queueDao.getWaitingMealsCountByBranch(todayDate, branchId) +
                                queueDao.getServedMealsCountByBranch(todayDate, branchId)
                        consumedMembers = queueDao.getServedCountByBranch(todayDate, branchId)
                        consumedMeals = queueDao.getServedMealsCountByBranch(todayDate, branchId)
                        Log.d(TAG, "📊 Queue by BRANCH '$branchId': login=$loginMembers, consumed=$consumedMembers")
                    } else {
                        // Show all
                        loginMembers = queueDao.getTotalCount(todayDate)
                        loginMeals = queueDao.getWaitingMealsCount(todayDate) + queueDao.getServedMealsCount(todayDate)
                        consumedMembers = queueDao.getServedCount(todayDate)
                        consumedMeals = queueDao.getServedMealsCount(todayDate)
                        Log.d(TAG, "📊 Queue all: login=$loginMembers, consumed=$consumedMembers")
                    }

                    // Update filtered values
                    _rawTotalBeneficiaries.value = totalBeneficiaries
                    _rawTotalMeals.value = totalMeals
                    _rawLoginMembers.value = loginMembers
                    _rawLoginMeals.value = loginMeals
                    _rawConsumedMembers.value = consumedMembers
                    _rawConsumedMeals.value = consumedMeals

                    Log.d(
                        TAG,
                        "✅ Branch stats: beneficiaries=$totalBeneficiaries, meals=$totalMeals, " +
                                "login=$loginMembers/$loginMeals, consumed=$consumedMembers/$consumedMeals"
                    )
                } else {
                    // No branch filter - show all data
                    Log.d(TAG, "📊 No branch selected - showing all data")

                    val totalBeneficiaries = beneficiariesListDao.count()
                    val totalMeals = beneficiariesListDao.getAll().sumOf { it.count }

                    // Use Queue for today's stats
                    val loginMembers = queueDao.getTotalCount(todayDate)
                    val loginMeals = queueDao.getWaitingMealsCount(todayDate) + queueDao.getServedMealsCount(todayDate)
                    val consumedMembers = queueDao.getServedCount(todayDate)
                    val consumedMeals = queueDao.getServedMealsCount(todayDate)

                    _rawTotalBeneficiaries.value = totalBeneficiaries
                    _rawTotalMeals.value = totalMeals
                    _rawLoginMembers.value = loginMembers
                    _rawLoginMeals.value = loginMeals
                    _rawConsumedMembers.value = consumedMembers
                    _rawConsumedMeals.value = consumedMeals

                    Log.d(TAG, "✅ All stats: beneficiaries=$totalBeneficiaries, meals=$totalMeals, " +
                            "login=$loginMembers/$loginMeals, consumed=$consumedMembers/$consumedMeals")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing branch-filtered stats", e)
            }
        }
    }

    // ==================== Staff Tracking ====================

    /**
     * Get current staff tracking info for login/consume operations
     */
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
                Log.w(TAG, "Staff or branch not available for tracking")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting tracking info", e)
            null
        }
    }

    // ==================== Day Change Handling ====================

    /**
     * Check if the day has changed since last use
     * If day changed: clear old local data and sync fresh from sheets
     */
    private fun checkAndHandleDayChange() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val todayDate = getTodayDateString()
                val lastDate = sharedPreferencesHandler.getLastAttendanceDate()

                Log.d(TAG, "Checking day change - Today: $todayDate, Last: $lastDate")

                if (lastDate.isNotEmpty() && lastDate != todayDate) {
                    Log.w(
                        TAG,
                        "Day has changed from $lastDate to $todayDate! Clearing old attendance data..."
                    )

                    // Clear old local attendance data
                    attendanceLogDao.dropTable()
                    sharedPreferencesHandler.clearAttendanceCounts()

                    Log.d(TAG, "Old data cleared. Syncing fresh data from sheets for today...")
                }

                // Update the last date to today
                sharedPreferencesHandler.setLastAttendanceDate(todayDate)

                // Sync today's attendance from sheets
                syncAttendanceFromSheets()

            } catch (e: Exception) {
                Log.e(TAG, "Error checking day change", e)
            }
        }
    }

    private fun getTodayDateString(): String {
        val dateFormat = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH)
        return dateFormat.format(Date())
    }

    // ==================== Language Methods ====================

    suspend fun toggleLanguage(): String {
        return sharedPreferencesHandler.toggleLanguage()
    }

    // ==================== Sheets Check Methods ====================

    /**
     * Check if user has consumed today - SPRINT 15-17 FIXED version
     * Looks up user by userId to get their fullCode, then checks status by fullCode
     */
    suspend fun checkUserConsumedFromSheets(userId: Int): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val user = beneficiariesListDao.findByOdooId(userId)
                val fullCode = user?.fullCode ?: ""
                if (fullCode.isBlank()) return@withContext false
                queueRepository.hasUserConsumedToday(fullCode)
            } catch (e: Exception) {
                Log.e(TAG, "Error checking consumption for userId=$userId", e)
                val user = beneficiariesListDao.findByOdooId(userId)
                val fullCode = user?.fullCode
                if (!fullCode.isNullOrBlank()) {
                    val localRecord = attendanceLogDao.findByFullCode(fullCode)
                    !localRecord?.consumptionTime.isNullOrBlank()
                } else false
            }
        }
    }

    /**
     * Check if user has logged in today - SPRINT 15-17 FIXED version
     * Looks up user by userId to get their fullCode, then checks status by fullCode
     */
    suspend fun checkUserLoggedInFromSheets(userId: Int): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val user = beneficiariesListDao.findByOdooId(userId)
                val fullCode = user?.fullCode ?: ""
                if (fullCode.isBlank()) return@withContext false
                queueRepository.hasUserLoggedInToday(fullCode)
            } catch (e: Exception) {
                Log.e(TAG, "Error checking login for userId=$userId", e)
                val user = beneficiariesListDao.findByOdooId(userId)
                val fullCode = user?.fullCode
                if (!fullCode.isNullOrBlank()) {
                    val localRecord = attendanceLogDao.findByFullCode(fullCode)
                    !localRecord?.loginTime.isNullOrBlank()
                } else false
            }
        }
    }

    // ==================== SPRINT 15-17 FIX: FULLCODE VERSIONS ====================

    /**
     * Check if user has consumed today by fullCode directly
     * Use this when you already have the fullCode - PREFERRED METHOD
     */
    suspend fun checkUserConsumedByFullCode(fullCode: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                if (fullCode.isBlank()) return@withContext false
                // Use queue cache (instant, no network)
                queueRepository.hasUserConsumedToday(fullCode)
            } catch (e: Exception) {
                Log.e(TAG, "Error checking consumption for $fullCode", e)
                val localRecord = attendanceLogDao.findByFullCode(fullCode)
                !localRecord?.consumptionTime.isNullOrBlank()
            }
        }
    }

    /**
     * Check if user has logged in today by fullCode directly
     * Use this when you already have the fullCode - PREFERRED METHOD
     */
    suspend fun checkUserLoggedInByFullCode(fullCode: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                if (fullCode.isBlank()) return@withContext false
                queueRepository.hasUserLoggedInToday(fullCode)
            } catch (e: Exception) {
                Log.e(TAG, "Error checking login for $fullCode", e)
                val localRecord = attendanceLogDao.findByFullCode(fullCode)
                !localRecord?.loginTime.isNullOrBlank()
            }
        }
    }

    private fun syncAttendanceFromSheets() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "Syncing attendance from Google Sheets...")
                attendanceSyncRepository.syncTodayAttendanceFromSheets()

                // After syncing, refresh branch-filtered stats
                val branch = authRepository.getSelectedBranch()
                refreshBranchFilteredStats(branch)

            } catch (e: Exception) {
                Log.e(TAG, "Error syncing attendance from sheets", e)
            }
        }
    }

    private fun syncGroupsOnStartup() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "Startup: performing full groups sync...")

                val result = groupSyncRepository.performFullSync()

                if (result.success) {
                    Log.d(
                        TAG, "Startup groups sync OK. downloaded=${result.groupsDownloaded}, " +
                                "uploaded=${result.groupsUploaded}, membersUpdated=${result.membersUpdated}"
                    )
                } else {
                    Log.e(
                        TAG,
                        "Startup groups sync finished with errors: ${result.errors.joinToString()}"
                    )
                }

            } catch (e: Exception) {
                Log.e(TAG, "Error syncing groups on startup", e)
            }
        }
    }

    /**
     * Sync guests from Firestore → Room on startup
     * This ensures Statistics screen has guest data available
     *
     * Syncs ALL historical guests so Statistics works for any date range
     */
    private fun syncGuestsOnStartup() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "Startup: syncing ALL guests from Firestore → Room...")

                val totalSynced = switchableGuestRepository.syncAllGuestsToRoom()
                Log.d(TAG, "Startup guest sync: $totalSynced total guests synced to Room")

            } catch (e: Exception) {
                Log.e(TAG, "Error syncing guests on startup", e)
            }
        }
    }

    // ==================== Event Handler ====================

    fun handleEvent(intent: AppIntent) {
        when (intent) {
            is AppIntent.LoadDataBase -> loadDatabase()
            is AppIntent.RefreshDataBase -> refreshDatabase()
            is AppIntent.Login -> login(intent.fullCode)
            is AppIntent.Consume -> consume(intent.fullCode)
            is AppIntent.UploadAttendance -> uploadAttendance()
            // Sprint C1: Sync for all users
            is AppIntent.SyncBeneficiaries -> syncBeneficiariesNow()
            is AppIntent.SyncEndOfDay -> syncEndOfDayNow()
            is AppIntent.ForceResyncAll -> forceResyncAll()
            // Architecture update: Import from Sheets → Firebase (Owner only)
            is AppIntent.ImportFromSheets -> importFromSheets()
            // Task 1: Combined sync
            is AppIntent.SyncAll -> syncAllNow()
        }
    }

    // ==================== Sprint C1: Sync Functions ====================

    // Sync states exposed to UI
    val beneficiariesSyncState = beneficiariesSyncManager.syncState
    val eodSyncState = endOfDaySyncManager.syncState

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    fun clearSyncMessage() {
        _syncMessage.value = null
    }

    private fun syncBeneficiariesNow() {
        viewModelScope.launch {
            try {
                Log.d(TAG, "Starting beneficiaries sync...")
                val result = beneficiariesSyncManager.syncNow()

                // Also sync ALL guests from Firestore → Room (historical data)
                val guestsSynced = switchableGuestRepository.syncAllGuestsToRoom()
                Log.d(TAG, "Guest full sync: $guestsSynced guests synced to Room")

                _syncMessage.value = if (result.success) {
                    "✅ Synced ${result.syncedCount} beneficiaries + $guestsSynced guests"
                } else {
                    "❌ Sync failed: ${result.message}"
                }
                // Refresh local data after sync
                loadDatabase()
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing beneficiaries", e)
                _syncMessage.value = "❌ Error: ${e.message}"
            }
        }
    }

    /**
     * Task 1: Combined "Sync Now" — runs beneficiaries sync + upload attendance + import
     * Single button replaces 3 separate actions in drawer
     */
    private fun syncAllNow() {
        viewModelScope.launch {
            try {
                Log.d(TAG, "🔄 Starting full sync (SyncAll)...")
                _syncMessage.value = "🔄 جاري المزامنة..."

                // Step 1: Sync beneficiaries from Sheets/Firebase → Room
                val syncResult = beneficiariesSyncManager.syncNow()
                Log.d(TAG, "Beneficiaries sync: ${syncResult.syncedCount} synced")

                // Step 2: Sync guests
                val guestsSynced = switchableGuestRepository.syncAllGuestsToRoom()
                Log.d(TAG, "Guests sync: $guestsSynced synced")

                // Step 3: Upload attendance to Sheets
                try {
                    withContext(Dispatchers.IO) {
                        updateDataSourceRepository.uploadAttendance()
                    }
                    Log.d(TAG, "Attendance uploaded")
                } catch (e: Exception) {
                    Log.w(TAG, "Attendance upload failed (non-critical): ${e.message}")
                }

                // Step 4: Import from Sheets → Firebase (if owner)
                try {
                    val importResult = beneficiariesSyncManager.importFromSheets()
                    Log.d(TAG, "Import: ${importResult.message}")
                } catch (e: Exception) {
                    Log.w(TAG, "Import failed (non-critical): ${e.message}")
                }

                _syncMessage.value = "✅ تمت المزامنة: ${syncResult.syncedCount} مستفيد + $guestsSynced ضيف"

                // Refresh local data
                loadDatabase()
                val branch = authRepository.getSelectedBranch()
                refreshBranchFilteredStats(branch)

            } catch (e: Exception) {
                Log.e(TAG, "Error in SyncAll", e)
                _syncMessage.value = "❌ خطأ في المزامنة: ${e.message}"
            }
        }
    }

    private fun syncEndOfDayNow() {
        viewModelScope.launch {
            try {
                Log.d(TAG, "Starting end-of-day sync...")
                val result = endOfDaySyncManager.syncNow()
                _syncMessage.value = if (result.success) {
                    "✅ EOD sync: ${result.message}"
                } else {
                    "❌ EOD sync failed: ${result.message}"
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing end-of-day", e)
                _syncMessage.value = "❌ Error: ${e.message}"
            }
        }
    }

    private fun forceResyncAll() {
        viewModelScope.launch {
            try {
                Log.d(TAG, "Starting FORCE re-sync all...")
                _syncMessage.value = "🔄 Force re-syncing all records..."
                val result = endOfDaySyncManager.syncNow(forceResync = true)
                _syncMessage.value = if (result.success) {
                    "✅ Force re-sync: ${result.message}"
                } else {
                    "❌ Force re-sync failed: ${result.message}"
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in force re-sync", e)
                _syncMessage.value = "❌ Error: ${e.message}"
            }
        }
    }

    /**
     * Import beneficiaries from Google Sheets → Firebase RTDB.
     * Owner-only feature. ChildEventListener then syncs to all devices.
     */
    private fun importFromSheets() {
        viewModelScope.launch {
            try {
                Log.d(TAG, "Starting import from Sheets...")
                _syncMessage.value = "📥 Importing from Sheets..."
                val result = beneficiariesSyncManager.importFromSheets()
                _syncMessage.value = if (result.success) {
                    "✅ ${result.message}"
                } else {
                    "❌ Import failed: ${result.message}"
                }
                val branch = authRepository.getSelectedBranch()
                refreshBranchFilteredStats(branch)
            } catch (e: Exception) {
                Log.e(TAG, "Error importing from Sheets", e)
                _syncMessage.value = "❌ Error: ${e.message}"
            }
        }
    }

    // ==================== Auto Refresh ====================

    private var autoRefreshJob: Job? = null

    fun setAutoRefresh(enabled: Boolean) {
        _isAutoRefreshEnabled.value = enabled
        if (enabled) startAutoRefresh() else stopAutoRefresh()
    }

    private fun startAutoRefresh() {
        if (autoRefreshJob?.isActive == true) return

        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(AUTO_REFRESH_INTERVAL)
                if (!_isAutoRefreshEnabled.value) continue

                // ARCHITECTURE UPDATE: Stats from local Room (updated by ChildEventListener)
                // No more Sheets API polling
                try {
                    val branch = authRepository.getSelectedBranch()
                    refreshBranchFilteredStats(branch)
                } catch (e: Exception) {
                    Log.e(TAG, "Error refreshing local stats", e)
                }
            }
        }
    }

    private fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    // ==================== Periodic Beneficiary Sync (every 15 min) ====================

    private var periodicSyncJob: Job? = null

    private fun startPeriodicBeneficiarySync() {
        if (periodicSyncJob?.isActive == true) return

        periodicSyncJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(BENEFICIARY_SYNC_INTERVAL)
                try {
                    Log.d(TAG, "⏰ Periodic beneficiary sync triggered")
                    val result = beneficiariesSyncManager.silentSyncIfStale(BENEFICIARY_SYNC_INTERVAL / 2)
                    if (result.syncedCount > 0) {
                        Log.d(TAG, "✅ Periodic sync: ${result.syncedCount} beneficiaries updated")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Periodic beneficiary sync failed", e)
                }
            }
        }
    }

    // ==================== Database Operations ====================

    private fun loadDatabase() {
        viewModelScope.launch {
            _state.value = AppState.Loading
            try {
                withContext(Dispatchers.IO) {
                    val users = beneficiariesListDao.getAll()
                    if (users.isNullOrEmpty()) {
                        updateDataSourceRepository.getUsers()
                    }

                    // Refresh branch-filtered stats
                    val branch = authRepository.getSelectedBranch()
                    refreshBranchFilteredStats(branch)
                }
                _state.value = AppState.Ideal
            } catch (e: Exception) {
                Log.e(TAG, "Error loading database", e)
                _state.value = AppState.Error(e.message)
            }
        }
    }

    private fun refreshDatabase() {
        viewModelScope.launch {
            _state.value = AppState.Loading
            try {
                withContext(Dispatchers.IO) {
                    // Check for day change before refreshing
                    val todayDate = getTodayDateString()
                    val lastDate = sharedPreferencesHandler.getLastAttendanceDate()

                    if (lastDate.isNotEmpty() && lastDate != todayDate) {
                        Log.d(TAG, "Day changed during refresh - clearing old data")
                        attendanceLogDao.dropTable()
                        sharedPreferencesHandler.clearAttendanceCounts()
                        sharedPreferencesHandler.setLastAttendanceDate(todayDate)
                    }

                    updateDataSourceRepository.getUsers()
                    // Stats from local Room (ChildEventListener keeps queue updated)
                    val branch = authRepository.getSelectedBranch()
                    refreshBranchFilteredStats(branch)
                }
                _state.value = AppState.Ideal
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing database", e)
                _state.value = AppState.Error(e.message)
            }
        }
    }

    // ==================== Login/Consume Operations ====================

    /**
     * SPRINT 15-17 FIX: Login by fullCode to prevent cross-branch collision
     */
    private fun login(fullCode: String) {
        viewModelScope.launch {
            _state.value = AppState.Loading
            try {
                val user = withContext(Dispatchers.IO) {
                    val trackingInfo = getTrackingInfo()
                    loginRepository.loginByFullCode(fullCode, trackingInfo)  // ✅ Use fullCode!
                }

                // Refresh stats after login
                val branch = authRepository.getSelectedBranch()
                refreshBranchFilteredStats(branch)

                _state.value = AppState.UserFound(user)
            } catch (e: Exception) {
                Log.e(TAG, "Error during login", e)
                _state.value = AppState.Error(e.message)
            }
        }
    }

    /**
     * SPRINT 15-17 FIX: Consume by fullCode to prevent cross-branch collision
     */
    private fun consume(fullCode: String) {
        viewModelScope.launch {
            _state.value = AppState.Loading
            try {
                val user = withContext(Dispatchers.IO) {
                    val trackingInfo = getTrackingInfo()
                    loginRepository.consumeByFullCode(fullCode, trackingInfo)  // ✅ Use fullCode!
                }

                // Refresh stats after consume
                val branch = authRepository.getSelectedBranch()
                refreshBranchFilteredStats(branch)

                _state.value = AppState.UserFound(user)
            } catch (e: Exception) {
                Log.e(TAG, "Error during consumption", e)
                _state.value = AppState.Error(e.message)
            }
        }
    }

    // ==================== Upload Operations ====================

    private fun uploadAttendance() {
        viewModelScope.launch {
            _state.value = AppState.Loading
            try {
                withContext(Dispatchers.IO) {
                    // Check for day change before uploading
                    val todayDate = getTodayDateString()
                    val lastDate = sharedPreferencesHandler.getLastAttendanceDate()

                    if (lastDate.isNotEmpty() && lastDate != todayDate) {
                        Log.w(
                            TAG,
                            "Day changed! Cannot upload old data. Clearing and syncing fresh data."
                        )
                        attendanceLogDao.dropTable()
                        sharedPreferencesHandler.clearAttendanceCounts()
                        sharedPreferencesHandler.setLastAttendanceDate(todayDate)

                        // Stats from local Room - no Sheets call needed
                        val branch = authRepository.getSelectedBranch()
                        refreshBranchFilteredStats(branch)

                        throw Exception("Day has changed. Old data cleared. Please try again with today's data.")
                    }

                    updateDataSourceRepository.uploadAttendance()
                }
                _state.value = AppState.Ideal
            } catch (e: Exception) {
                Log.e(TAG, "Error uploading attendance", e)
                _state.value = AppState.Error(e.message)
            }
        }
    }

    // ==================== Helper Methods ====================

    suspend fun getAllBeneficiaries(): List<BeneficiaryEntity> {
        return withContext(Dispatchers.IO) {
            beneficiariesListDao.getAll() ?: emptyList()
        }
    }

    /**
     * Get beneficiaries filtered by current branch
     * SPRINT 16: Uses prefix-based filtering for accurate results
     */
    suspend fun getBranchFilteredBeneficiaries(): List<BeneficiaryEntity> {
        return withContext(Dispatchers.IO) {
            val branch = authRepository.getSelectedBranch()

            if (branch != null) {
                val prefix = branch.prefix
                val branchId = branch.branchId

                when {
                    prefix.isNotBlank() -> {
                        // Best option: filter by fullCode prefix
                        Log.d(TAG, "📋 Getting beneficiaries with prefix: $prefix")
                        beneficiariesListDao.getAllByPrefix(prefix)
                    }
                    branchId.isNotBlank() -> {
                        // Fallback: filter by branchId
                        Log.d(TAG, "📋 Getting beneficiaries with branchId: $branchId")
                        beneficiariesListDao.getAllByBranchId(branchId)
                    }
                    else -> {
                        Log.d(TAG, "📋 No filter - getting all beneficiaries")
                        beneficiariesListDao.getAll() ?: emptyList()
                    }
                }
            } else {
                beneficiariesListDao.getAll() ?: emptyList()
            }
        }
    }


    suspend fun uploadAndUpdateUserPhotos(
        userId: Int,
        profilePhotoUri: Uri?,
        idCardPhotoUri: Uri?
    ) {
        // Try to get fullCode from database
        val user = withContext(Dispatchers.IO) {
            beneficiariesListDao.findByOdooId(userId)
        }
        uploadAndUpdateUserPhotos(userId, user?.fullCode, profilePhotoUri, idCardPhotoUri)
    }

    /**
     * Upload and update user photos from confirmation dialog
     *
     * OPTIMIZED:
     * - Firebase uploads run in PARALLEL (not sequential)
     * - Room DB update is instant
     * - Sheets sync happens in BACKGROUND (non-blocking)
     */
    suspend fun uploadAndUpdateUserPhotos(
        userId: Int,
        fullCode: String?,
        profilePhotoUri: Uri?,
        idCardPhotoUri: Uri?
    ) {
        try {
            Log.d(TAG, "📸 uploadAndUpdateUserPhotos: userId=$userId, fullCode=$fullCode")

            // STEP 1: Upload photos to Firebase in PARALLEL (was sequential)
            val (profileUrl, idCardUrl) = coroutineScope {
                val profileDeferred = async(Dispatchers.IO) {
                    profilePhotoUri?.let { uri ->
                        Log.d(TAG, "📸 Uploading profile photo...")
                        uploadImageUseCase.uploadAndGetUrl(uri, "profiles")
                    }
                }

                val idCardDeferred = async(Dispatchers.IO) {
                    idCardPhotoUri?.let { uri ->
                        Log.d(TAG, "📸 Uploading ID card photo...")
                        uploadImageUseCase.uploadAndGetUrl(uri, "id_cards")
                    }
                }

                // Wait for both uploads in parallel
                Pair(profileDeferred.await(), idCardDeferred.await())
            }

            Log.d(TAG, "📸 Photos uploaded: profile=${profileUrl?.take(30)}, idCard=${idCardUrl?.take(30)}")

            // STEP 2: Update local database IMMEDIATELY (instant)
            withContext(Dispatchers.IO) {
                val user = if (!fullCode.isNullOrBlank()) {
                    beneficiariesListDao.findByFullCode(fullCode)
                        ?: beneficiariesListDao.findByOdooId(userId)
                } else {
                    beneficiariesListDao.findByOdooId(userId)
                }

                user?.let {
                    val updatedUser = it.copy(
                        image = profileUrl ?: it.image,
                        idCardImage = idCardUrl ?: it.idCardImage
                    )
                    beneficiariesListDao.insertAll(listOf(updatedUser))
                    Log.d(TAG, "📸 Local database updated for ${it.fullCode}")
                }
            }

            // STEP 3: Update Sheets in BACKGROUND (non-blocking)
            // User sees success immediately, Sheets syncs in background
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    profileUrl?.let { url ->
                        Log.d(TAG, "📸 Background: Updating profile photo in Sheets")
                        remoteDataSource.updateUserPhotos(userId, url, null, fullCode)
                    }
                    idCardUrl?.let { url ->
                        Log.d(TAG, "📸 Background: Updating ID card photo in Sheets")
                        remoteDataSource.updateUserPhotos(userId, null, url, fullCode)
                    }
                    Log.d(TAG, "📸 Background: Sheets sync completed")
                } catch (e: Exception) {
                    Log.e(TAG, "📸 Background: Failed to update photos in sheets", e)
                    // Data is in Room, will sync eventually
                }
            }

            Log.d(TAG, "📸 Photo update completed (Sheets syncing in background)")

        } catch (e: Exception) {
            Log.e(TAG, "📸 Failed to upload photos", e)
            throw e
        }
    }

    // ==================== Search Methods ====================

    /**
     * Find user by code - supports both fullCode (DMQ260227) and numeric ID
     */
    suspend fun findUserByCode(code: String): BeneficiaryEntity? {
        return withContext(Dispatchers.IO) {
            beneficiariesListDao.findByCodeOrId(code.trim())
        }
    }

    /**
     * Find user by national ID ONLY
     */
    suspend fun findUserByNationalId(nationalId: String): BeneficiaryEntity? {
        return withContext(Dispatchers.IO) {
            beneficiariesListDao.findByNationalId(nationalId)
        }
    }

    /**
     * Find user by ID, fullCode, or National ID - used for QR scanning
     * QR code could contain fullCode (DMQ260227), user ID, or national ID
     * NOTE: Phone search removed - phone numbers are not unique
     */
    suspend fun findUserByIdOrNationalId(value: String): BeneficiaryEntity? {
        return withContext(Dispatchers.IO) {
            val trimmed = value.trim()

            // Try by fullCode or numeric ID first
            val user = beneficiariesListDao.findByCodeOrId(trimmed)
            if (user != null) return@withContext user

            // If value is 14 digits, try national ID
            if (trimmed.length == 14 && trimmed.all { it.isDigit() }) {
                return@withContext beneficiariesListDao.findByNationalId(trimmed)
            }
            null
        }
    }

    suspend fun findUserBySearchType(value: String, searchType: SearchType): BeneficiaryEntity? {
        return withContext(Dispatchers.IO) {
            when (searchType) {
                SearchType.CODE -> beneficiariesListDao.findByCodeOrId(value.trim())
                SearchType.NATIONAL_ID -> beneficiariesListDao.findByNationalId(value)
            }
        }
    }

    /**
     * Get group meal status for a group
     * SPRINT 15-17 FIX: Uses fullCode for status checks
     */
    suspend fun getGroupMealStatus(groupId: Int): GroupMealStatus? {
        return withContext(Dispatchers.IO) {
            try {
                val members = beneficiariesListDao.getByGroupId(groupId)
                val totalMeals = members.sumOf { it.count }

                var collectedMeals = 0
                members.forEach { member ->
                    // SPRINT 15-17 FIX: Use fullCode for status check
                    val hasConsumed = if (!member.fullCode.isNullOrBlank()) {
                        checkUserConsumedByFullCode(member.fullCode!!)
                    } else {
                        checkUserConsumedFromSheets(member.odooId)
                    }
                    if (hasConsumed) {
                        collectedMeals += member.count
                    }
                }

                GroupMealStatus(
                    totalMeals = totalMeals,
                    collectedMeals = collectedMeals,
                    remainingMeals = totalMeals - collectedMeals,
                    pickupHistory = emptyList()
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error getting group meal status", e)
                null
            }
        }
    }

    /**
     * Get member statuses for a group
     * SPRINT 15-17 FIX: Uses fullCode for status checks
     */
    suspend fun getGroupMemberStatuses(groupId: Int): List<MemberMealStatus> {
        return withContext(Dispatchers.IO) {
            try {
                val members = beneficiariesListDao.getByGroupId(groupId)

                members.map { member ->
                    // SPRINT 15-17 FIX: Use fullCode for status check
                    val hasConsumed = if (!member.fullCode.isNullOrBlank()) {
                        checkUserConsumedByFullCode(member.fullCode!!)
                    } else {
                        checkUserConsumedFromSheets(member.odooId)
                    }

                    MemberMealStatus(
                        user = member,
                        mealCount = member.count,
                        hasCollectedOwnMeal = hasConsumed,
                        collectedByUserName = null,
                        collectedAt = null
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error getting member statuses", e)
                emptyList()
            }
        }
    }

    /**
     * Consume all group meals - SPRINT 15-17 FIXED to use fullCode
     */
    suspend fun consumeAllGroupMeals(groupId: Int, collectorId: Int) {
        withContext(Dispatchers.IO) {
            val members = beneficiariesListDao.getByGroupId(groupId)
            val trackingInfo = getTrackingInfo()

            members.forEach { member ->
                // SPRINT 15-17 FIX: Use fullCode for status check and consume
                val hasConsumed = if (!member.fullCode.isNullOrBlank()) {
                    checkUserConsumedByFullCode(member.fullCode!!)
                } else {
                    checkUserConsumedFromSheets(member.odooId)
                }
                if (!hasConsumed && !member.fullCode.isNullOrBlank()) {
                    loginRepository.consumeByFullCode(member.fullCode!!, trackingInfo)
                }
            }

            val branch = authRepository.getSelectedBranch()
            refreshBranchFilteredStats(branch)
        }
    }

    /**
     * Consume custom amount - SPRINT 15-17 FIXED to use fullCode
     */
    suspend fun consumeCustomAmount(groupId: Int, collectorId: Int, quantity: Int) {
        withContext(Dispatchers.IO) {
            val members = beneficiariesListDao.getByGroupId(groupId)
            val trackingInfo = getTrackingInfo()
            var remaining = quantity

            for (member in members) {
                if (remaining <= 0) break

                // SPRINT 15-17 FIX: Use fullCode for status check and consume
                val hasConsumed = if (!member.fullCode.isNullOrBlank()) {
                    checkUserConsumedByFullCode(member.fullCode!!)
                } else {
                    checkUserConsumedFromSheets(member.odooId)
                }
                if (!hasConsumed && !member.fullCode.isNullOrBlank()) {
                    loginRepository.consumeByFullCode(member.fullCode!!, trackingInfo)
                    remaining -= member.count
                }
            }

            val branch = authRepository.getSelectedBranch()
            refreshBranchFilteredStats(branch)
        }
    }

    /**
     * Consume selected members - SPRINT 15-17 FIXED to use fullCode
     */
    suspend fun consumeSelectedMembers(groupId: Int, collectorId: Int, memberIds: List<Int>) {
        withContext(Dispatchers.IO) {
            val trackingInfo = getTrackingInfo()

            memberIds.forEach { memberId ->
                val member = beneficiariesListDao.findByOdooId(memberId)
                // SPRINT 15-17 FIX: Use fullCode for status check and consume
                val hasConsumed = if (!member?.fullCode.isNullOrBlank()) {
                    checkUserConsumedByFullCode(member!!.fullCode!!)
                } else {
                    checkUserConsumedFromSheets(memberId)
                }
                if (!hasConsumed && member != null && !member.fullCode.isNullOrBlank()) {
                    loginRepository.consumeByFullCode(member.fullCode!!, trackingInfo)
                }
            }

            val branch = authRepository.getSelectedBranch()
            refreshBranchFilteredStats(branch)
        }
    }

    // ==================== SEARCH TYPE ENUM ====================
    // NOTE: PHONE removed - phone numbers are not unique identifiers

    override fun onCleared() {
        super.onCleared()
        queueRepository.stopQueueListener()
        periodicSyncJob?.cancel()
        // No beneficiary/group listeners to stop — they use Sheets → Room
    }

    enum class SearchType {
        CODE,
        NATIONAL_ID
    }
}
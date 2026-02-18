package com.darmasr.charity.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.GuestDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.StatisticsRepository
import com.darmasr.charity.model.BranchStats
import com.darmasr.charity.model.CrossBranchFilter
import com.darmasr.charity.model.DailyStats
import com.darmasr.charity.model.StaffStats
import com.darmasr.charity.model.StatsPeriod
import com.darmasr.charity.model.StatsTypeFilter
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.util.todayDate
import com.google.firebase.database.FirebaseDatabase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

/**
 * Sprint 16: Statistics ViewModel
 *
 * All data from Google Sheets (historical)
 * Staff filtering by NAME (not ID)
 *
 * Supports 7 Filters:
 * - Period: Today, Yesterday, This Week, This Month, Custom
 * - Branch: All / Specific (Owner only)
 * - Staff: By staff NAME
 * - Meals count: All / 1 / 2 / 3 / 4+
 * - Type: All / Login only / Consumed only
 * - CrossBranch: All / Home branch only / Cross-branch only
 * - FullCode: Search specific user's records
 */
@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val statisticsRepository: StatisticsRepository,
    private val authRepository: AuthRepository,
    private val sharedPreferencesHandler: SharedPreferencesHandler,
    private val firebaseDatabase: FirebaseDatabase,
    private val guestDao: GuestDao,
    private val queueRepository: com.darmasr.charity.data.repository.QueueRepository
) : ViewModel() {

    companion object {
        private const val TAG = "StatisticsVM"
        private const val STAFF_CACHE_TTL = 5 * 60 * 1000L // 5 minutes
    }

    /** Track current stats job so we can cancel stale requests */
    private var statsJob: Job? = null

    /** Track current staff-names job so we can cancel stale requests */
    private var staffNamesJob: Job? = null

    // ==================== PERFORMANCE: Staff names cache ====================

    private var staffNamesCache: List<String>? = null
    private var staffNamesCacheTime: Long = 0L
    private var staffNamesCacheBranchId: String? = "__unset__"

    // UI State
    private val _uiState = MutableStateFlow(StatisticsUiState())
    val uiState: StateFlow<StatisticsUiState> = _uiState.asStateFlow()

    // Latest RTDB stats — kept separate so it survives loadStatistics() overwrites
    private val _latestRtdbStats = MutableStateFlow<com.darmasr.charity.data.repository.RealtimeQueueStats?>(null)

    // Filter State
    private val _filterState = MutableStateFlow(StatsFilterState())
    val filterState: StateFlow<StatsFilterState> = _filterState.asStateFlow()

    // Available staff NAMES for filter dropdown
    private val _availableStaffNames = MutableStateFlow<List<String>>(emptyList())
    val availableStaffNames: StateFlow<List<String>> = _availableStaffNames.asStateFlow()

    // Available branches for filter dropdown (Owner only)
    // Initialize with defaults so they're available immediately
    private val _availableBranches = MutableStateFlow<List<Pair<String?, String>>>(
        listOf(
            null to "الكل | All",
            "darmasr" to "دار مصر",
            "maadi" to "المعادي",
            "helwan" to "حلوان"
        )
    )
    val availableBranches: StateFlow<List<Pair<String?, String>>> = _availableBranches.asStateFlow()

    // Current user info
    private val _isOwner = MutableStateFlow(false)
    val isOwner: StateFlow<Boolean> = _isOwner.asStateFlow()

    private val _currentBranchId = MutableStateFlow<String?>(null)

    init {
        loadUserInfo()
        loadSheetsUrl()
    }

    private fun loadUserInfo() {
        viewModelScope.launch {
            try {
                // Get current staff from AuthRepository (the reliable source)
                val staff = authRepository.getCurrentStaff()
                val branch = authRepository.getSelectedBranch()

                if (staff != null) {
                    val role = staff.getUserRole()
                    _isOwner.value = (role == UserRole.OWNER)
                    _currentBranchId.value = branch?.branchId ?: staff.branchId ?: "darmasr"

                    Log.d(TAG, "From AuthRepository: displayName=${staff.displayName}, role=${role?.name}, isOwner=${_isOwner.value}, branchId=${_currentBranchId.value}")
                } else {
                    // Fallback to Firebase lookup
                    Log.w(TAG, "No current staff from AuthRepository, trying Firebase")
                    loadUserInfoFromFirebase()
                }

                // For non-owners, lock to their branch
                if (!_isOwner.value) {
                    _filterState.value = _filterState.value.copy(selectedBranchId = _currentBranchId.value)
                }

                // ALWAYS load branches (UI will only show for owner)
                loadAvailableBranches()

                // Load data
                loadStatistics()
                loadAvailableStaffNamesFromFirebase()
                observeQueueStats()

            } catch (e: Exception) {
                Log.e(TAG, "Error loading user info", e)
                loadStatistics()
            }
        }
    }

    private suspend fun loadUserInfoFromFirebase() {
        try {
            // Try to get staff ID from selected branch or SharedPreferences
            val branch = authRepository.getSelectedBranch()

            // Fetch all staff to find current user (fallback approach)
            val staffSnapshot = firebaseDatabase.reference
                .child("staff")
                .get()
                .await()

            // Look for any owner
            for (child in staffSnapshot.children) {
                val role = child.child("role").getValue(String::class.java)
                    ?: child.child("userRole").getValue(String::class.java)
                if (role?.equals("owner", ignoreCase = true) == true) {
                    _isOwner.value = true
                    Log.d(TAG, "Found owner in Firebase: ${child.key}")
                    break
                }
            }

            _currentBranchId.value = branch?.branchId ?: "darmasr"
        } catch (e: Exception) {
            Log.e(TAG, "Error loading from Firebase", e)
        }
    }

    // ==================== FILTER METHODS ====================

    /**
     * Apply all filters at once — called from the UI "Apply" button.
     * Replaces the old per-filter approach that caused multiple API calls.
     */
    fun applyFilters(
        period: StatsPeriod,
        branchId: String?,
        staffName: String?,
        mealsFilter: Int?,
        typeFilter: StatsTypeFilter,
        crossBranchFilter: CrossBranchFilter,
        fullCodeSearch: String?,
        customDateFrom: String? = null,
        customDateTo: String? = null
    ) {
        Log.d(TAG, "Applying all filters at once: period=${period.name}, branch=${branchId ?: "ALL"}, staff=${staffName ?: "ALL"}, type=${typeFilter.name}")
        val effectiveBranchId = if (!_isOwner.value) _currentBranchId.value else branchId
        val oldBranchId = _filterState.value.selectedBranchId
        _filterState.value = StatsFilterState(
            selectedPeriod = period,
            selectedBranchId = effectiveBranchId,
            selectedStaffName = staffName,
            selectedMealsFilter = mealsFilter,
            selectedTypeFilter = typeFilter,
            selectedCrossBranchFilter = crossBranchFilter,
            fullCodeSearch = fullCodeSearch?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
            customDateFrom = customDateFrom,
            customDateTo = customDateTo
        )
        // Direct load — bypass debounce since user explicitly tapped "Apply"
        loadStatistics()
        loadAvailableStaffNamesFromFirebase()
        // Restart RTDB listener if branch changed
        if (oldBranchId != effectiveBranchId) {
            observeQueueStats()
        }
    }

    fun resetFilters() {
        Log.d(TAG, "Resetting all filters")
        _filterState.value = StatsFilterState(
            selectedBranchId = if (_isOwner.value) null else _currentBranchId.value
        )
        // Direct load — bypass debounce
        loadStatistics()
        loadAvailableStaffNamesFromFirebase()
        observeQueueStats()
    }

    // ==================== DATA LOADING (FROM SHEETS) ====================

    fun loadStatistics() {
        // PERFORMANCE FIX: Cancel previous stats job to prevent stale results
        statsJob?.cancel()
        statsJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)

            try {
                val filter = _filterState.value
                val branchId = if (_isOwner.value) filter.selectedBranchId else _currentBranchId.value

                Log.d(TAG, "Loading stats: period=${filter.selectedPeriod}, branch=${branchId ?: "ALL"}, staff=${filter.selectedStaffName ?: "ALL"}, type=${filter.selectedTypeFilter.name}")

                // ===== STEP 1: Get main stats (required) =====
                val stats: DailyStats = when (filter.selectedPeriod) {
                    StatsPeriod.TODAY, StatsPeriod.YESTERDAY -> {
                        val targetDate = getTargetDate(filter.selectedPeriod, filter.customDateFrom)
                        statisticsRepository.getStatsForDate(
                            date = targetDate,
                            branchId = branchId,
                            staffName = filter.selectedStaffName,
                            mealCount = filter.selectedMealsFilter,
                            type = filter.selectedTypeFilter.value,
                            crossBranch = filter.selectedCrossBranchFilter.value,
                            fullCode = filter.fullCodeSearch
                        )
                    }
                    StatsPeriod.THIS_WEEK -> {
                        val (dateFrom, dateTo) = getWeekDateRange()
                        statisticsRepository.getStatsForDateRange(dateFrom, dateTo, branchId)
                    }
                    StatsPeriod.THIS_MONTH -> {
                        val (dateFrom, dateTo) = getMonthDateRange()
                        statisticsRepository.getStatsForDateRange(dateFrom, dateTo, branchId)
                    }
                    StatsPeriod.CUSTOM -> {
                        if (filter.customDateTo != null && filter.customDateFrom != null) {
                            statisticsRepository.getStatsForDateRange(filter.customDateFrom, filter.customDateTo, branchId)
                        } else {
                            val targetDate = filter.customDateFrom ?: todayDate()
                            statisticsRepository.getStatsForDate(
                                date = targetDate, branchId = branchId,
                                staffName = filter.selectedStaffName,
                                mealCount = filter.selectedMealsFilter,
                                type = filter.selectedTypeFilter.value,
                                crossBranch = filter.selectedCrossBranchFilter.value,
                                fullCode = filter.fullCodeSearch
                            )
                        }
                    }
                }

                val displayDate = when (filter.selectedPeriod) {
                    StatsPeriod.TODAY -> todayDate()
                    StatsPeriod.YESTERDAY -> getYesterdayDate()
                    StatsPeriod.THIS_WEEK -> "${getWeekDateRange().first} - ${getWeekDateRange().second}"
                    StatsPeriod.THIS_MONTH -> "${getMonthDateRange().first} - ${getMonthDateRange().second}"
                    StatsPeriod.CUSTOM -> filter.customDateFrom ?: todayDate()
                }

                // ===== SHOW MAIN STATS IMMEDIATELY (don't wait for secondary data) =====
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    currentDate = displayDate,
                    stats = stats
                )

                // Re-apply RTDB overlay after Sheets data is set,
                // so real-time data always wins over potentially stale Sheets data
                _latestRtdbStats.value?.let { rtStats ->
                    applyRtdbOverlay(rtStats)
                }

                // ===== STEP 2: Load secondary data in PARALLEL (non-blocking) =====
                // NOTE: Queue stats (waiting/served/absent + login/consumed for Today)
                // are now handled by observeQueueStats() RTDB listener — no one-shot fetch needed.

                // Staff performance (Sheets) — only for single dates
                if (filter.fullCodeSearch == null &&
                    (filter.selectedPeriod == StatsPeriod.TODAY || filter.selectedPeriod == StatsPeriod.YESTERDAY)) {
                    launch {
                        try {
                            val targetDate = getTargetDate(filter.selectedPeriod, filter.customDateFrom)
                            var staffStats = statisticsRepository.getStaffStats(branchId, targetDate)
                            if (filter.selectedStaffName != null) {
                                staffStats = staffStats.filter { it.staffName == filter.selectedStaffName }
                            }
                            _uiState.value = _uiState.value.copy(staffStats = staffStats)
                        } catch (e: Exception) {
                            Log.w(TAG, "Staff stats failed: ${e.message}")
                        }
                    }
                } else {
                    _uiState.value = _uiState.value.copy(staffStats = emptyList())
                }

                // Branch comparison (owner only, no specific branch selected)
                if (_isOwner.value && branchId == null &&
                    filter.selectedStaffName == null && filter.fullCodeSearch == null &&
                    filter.selectedTypeFilter == StatsTypeFilter.ALL &&
                    filter.selectedCrossBranchFilter == CrossBranchFilter.ALL &&
                    (filter.selectedPeriod == StatsPeriod.TODAY || filter.selectedPeriod == StatsPeriod.YESTERDAY)
                ) {
                    launch {
                        try {
                            if (filter.selectedPeriod == StatsPeriod.TODAY) {
                                // For TODAY: use RTDB live data (Sheets hasn't been synced yet)
                                loadBranchComparisonFromRtdb()
                            } else {
                                // For YESTERDAY: use Sheets data (already synced)
                                val targetDate = getTargetDate(filter.selectedPeriod, filter.customDateFrom)
                                val branchStats = statisticsRepository.getAllBranchStats(targetDate)
                                _uiState.value = _uiState.value.copy(branchStats = branchStats)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Branch stats failed: ${e.message}")
                        }
                    }
                } else {
                    _uiState.value = _uiState.value.copy(branchStats = emptyList())
                }

                // Guest staff breakdown (Room DB — fast)
                loadGuestStaffBreakdown()

                Log.d(TAG, "Stats loaded: login=${stats.loggedInMembers}, consumed=${stats.consumedMembers}")

            } catch (e: Exception) {
                Log.e(TAG, "Error loading statistics", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "فشل تحميل الإحصائيات | Failed to load statistics"
                )
            }
        }
    }

    /**
     * Get date range for "This Week" (Saturday to Friday or Sunday to Saturday based on locale)
     * Returns Pair(startDate, endDate) in format "ddMMMyyyy"
     */
    private fun getWeekDateRange(): Pair<String, String> {
        val calendar = Calendar.getInstance()
        val today = calendar.time

        // Go to start of week (Sunday)
        calendar.set(Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
        val startOfWeek = calendar.time

        // End of week is today (or Saturday if we want full week)
        val endOfWeek = today

        return Pair(formatDateForApi(startOfWeek), formatDateForApi(endOfWeek))
    }

    /**
     * Get date range for "This Month" (1st to today)
     * Returns Pair(startDate, endDate) in format "ddMMMyyyy"
     */
    private fun getMonthDateRange(): Pair<String, String> {
        val calendar = Calendar.getInstance()
        val today = calendar.time

        // Go to 1st of month
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        val startOfMonth = calendar.time

        return Pair(formatDateForApi(startOfMonth), formatDateForApi(today))
    }

    /**
     * Format date for API (ddMMMyyyy format, e.g., "08Feb2026")
     */
    private fun formatDateForApi(date: Date): String {
        val sdf = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH)
        return sdf.format(date)
    }

    /**
     * Load staff names from Firebase /staff collection
     * This ensures we get actual staff names like "أحمد محمد" instead of roles like "Owner"
     *
     * PERFORMANCE FIX: 5-minute TTL cache per branch.
     * Staff names rarely change — no need to hit Firebase on every filter tap.
     */
    private fun loadAvailableStaffNamesFromFirebase() {
        val filter = _filterState.value
        val branchId = if (_isOwner.value) filter.selectedBranchId else _currentBranchId.value

        // Check cache: same branch + not expired → skip Firebase
        val now = System.currentTimeMillis()
        if (staffNamesCache != null &&
            staffNamesCacheBranchId == branchId &&
            (now - staffNamesCacheTime) < STAFF_CACHE_TTL
        ) {
            Log.d(TAG, "Staff names cache hit (branch=$branchId, age=${(now - staffNamesCacheTime) / 1000}s)")
            return
        }

        // Cancel previous staff-names request
        staffNamesJob?.cancel()
        staffNamesJob = viewModelScope.launch {
            try {
                val staffSnapshot = firebaseDatabase.reference
                    .child("staff")
                    .get()
                    .await()

                val staffNames = mutableListOf<String>()

                for (child in staffSnapshot.children) {
                    val displayName = child.child("displayName").getValue(String::class.java)
                    val displayNameAr = child.child("displayNameAr").getValue(String::class.java)
                    val staffBranchId = child.child("branchId").getValue(String::class.java)
                        ?: child.child("assignedBranchId").getValue(String::class.java)
                    val isActive = child.child("isActive").getValue(Boolean::class.java) ?: true

                    // Filter by branch if selected
                    val matchesBranch = branchId == null || staffBranchId == branchId

                    if (isActive && matchesBranch) {
                        // Prefer Arabic name, fallback to displayName
                        val name = displayNameAr?.takeIf { it.isNotBlank() }
                            ?: displayName?.takeIf { it.isNotBlank() }
                        if (name != null) {
                            staffNames.add(name)
                        }
                    }
                }

                val result = staffNames.distinct().sorted()
                _availableStaffNames.value = result

                // Update cache
                staffNamesCache = result
                staffNamesCacheTime = System.currentTimeMillis()
                staffNamesCacheBranchId = branchId

                Log.d(TAG, "Loaded ${staffNames.size} staff names from Firebase (cached for branch=$branchId)")
            } catch (e: Exception) {
                Log.e(TAG, "Error loading staff names from Firebase", e)
                // Fallback to empty list
                _availableStaffNames.value = emptyList()
            }
        }
    }

    /**
     * Load available branches from Firebase /branches collection
     * Only called for Owner role
     */
    private fun loadAvailableBranches() {
        viewModelScope.launch {
            try {
                val branchesSnapshot = firebaseDatabase.reference
                    .child("branches")
                    .get()
                    .await()

                val branches = mutableListOf<Pair<String?, String>>()
                branches.add(null to "الكل | All")  // Add "All" option first

                for (child in branchesSnapshot.children) {
                    val branchId = child.child("branchId").getValue(String::class.java) ?: child.key
                    val name = child.child("name").getValue(String::class.java)
                    val nameAr = child.child("nameAr").getValue(String::class.java)
                    val isActive = child.child("isActive").getValue(Boolean::class.java) ?: true

                    if (isActive && branchId != null) {
                        // Prefer Arabic name, fallback to English name
                        val displayName = nameAr?.takeIf { it.isNotBlank() }
                            ?: name?.takeIf { it.isNotBlank() }
                            ?: branchId
                        branches.add(branchId to displayName)
                    }
                }

                // If no branches found in Firebase, use default list
                if (branches.size == 1) {
                    _availableBranches.value = listOf(
                        null to "الكل | All",
                        "darmasr" to "دار مصر",
                        "maadi" to "المعادي",
                        "helwan" to "حلوان"
                    )
                } else {
                    _availableBranches.value = branches
                }

                Log.d(TAG, "Loaded ${branches.size} branches from Firebase")
            } catch (e: Exception) {
                Log.e(TAG, "Error loading branches from Firebase", e)
                // Fallback to hardcoded list
                _availableBranches.value = listOf(
                    null to "الكل | All",
                    "darmasr" to "دار مصر",
                    "maadi" to "المعادي",
                    "helwan" to "حلوان"
                )
            }
        }
    }

    /** Job for queue stats listener — cancelled/restarted on branch change */
    private var queueStatsJob: Job? = null

    /**
     * Real-time stats from RTDB /stats node.
     * When viewing "Today" period: overlays login/consumed + queue counts
     * from RTDB onto the UI, replacing stale Sheets data with live data.
     * This makes the Statistics screen fully real-time while open.
     */
    private fun observeQueueStats() {
        queueStatsJob?.cancel()
        queueStatsJob = viewModelScope.launch {
            val filter = _filterState.value
            val branchId = if (_isOwner.value) filter.selectedBranchId else _currentBranchId.value
            val date = com.darmasr.charity.util.todayDate()

            Log.d(TAG, "📊 Starting RTDB stats listener: branch=${branchId ?: "darmasr"}, date=$date")
            queueRepository.observeRealtimeStats(branchId ?: "darmasr", date)
                .catch { e -> Log.e(TAG, "Error observing queue stats", e) }
                .collect { rtStats ->
                    Log.d(TAG, "📊 RTDB stats received: login=${rtStats.totalLoginMembers}, served=${rtStats.totalServedMembers}, waiting=${rtStats.totalWaiting}")
                    // Store latest RTDB stats so they survive loadStatistics() overwrites
                    _latestRtdbStats.value = rtStats
                    // Apply overlay now
                    applyRtdbOverlay(rtStats)
                }
        }
    }

    /**
     * Apply RTDB real-time stats onto the current UI state.
     * For "Today": overlays login/consumed + queue counts.
     * For other periods: only overlays queue counts.
     */
    private fun applyRtdbOverlay(rtStats: com.darmasr.charity.data.repository.RealtimeQueueStats) {
        val currentPeriod = _filterState.value.selectedPeriod

        if (currentPeriod == StatsPeriod.TODAY) {
            _uiState.value = _uiState.value.copy(
                stats = _uiState.value.stats.copy(
                    loggedInMembers = rtStats.totalLoginMembers,
                    loggedInMeals = rtStats.totalLoginMeals,
                    consumedMembers = rtStats.totalServedMembers,
                    consumedMeals = rtStats.totalServedMeals,
                    queueWaiting = rtStats.totalWaiting,
                    queueServed = rtStats.totalServed,
                    queueAbsent = rtStats.totalAbsent
                )
            )
        } else {
            _uiState.value = _uiState.value.copy(
                stats = _uiState.value.stats.copy(
                    queueWaiting = rtStats.totalWaiting,
                    queueServed = rtStats.totalServed,
                    queueAbsent = rtStats.totalAbsent
                )
            )
        }
    }

    /**
     * Load branch comparison for TODAY from RTDB /queues/{branchId}/{date}/stats.
     * Sheets data isn't synced yet for today, so we use RTDB directly.
     */
    private suspend fun loadBranchComparisonFromRtdb() {
        val date = todayDate()
        // Get all known branch IDs (skip the "All" entry which has null id)
        val branches = _availableBranches.value.filter { it.first != null }

        if (branches.isEmpty()) {
            Log.w(TAG, "No branches available for RTDB comparison")
            return
        }

        val branchStatsList = mutableListOf<BranchStats>()

        for ((branchId, branchName) in branches) {
            if (branchId == null) continue
            try {
                val statsRef = firebaseDatabase.reference
                    .child("queues")
                    .child(branchId)
                    .child(date)
                    .child("stats")

                val snapshot = statsRef.get().await()

                if (snapshot.exists()) {
                    var totalLoginMembers = snapshot.child("totalLoginMembers").getValue(Int::class.java) ?: 0
                    val totalLoginMeals = snapshot.child("totalLoginMeals").getValue(Int::class.java) ?: 0
                    var totalServedMembers = snapshot.child("totalServedMembers").getValue(Int::class.java) ?: 0
                    val totalServedMeals = snapshot.child("totalServedMeals").getValue(Int::class.java) ?: 0
                    val totalWaiting = snapshot.child("totalWaiting").getValue(Int::class.java) ?: 0
                    val totalServed = snapshot.child("totalServed").getValue(Int::class.java) ?: 0

                    // Fallback for old-format stats nodes that don't have member/meal breakdowns
                    val hasItems = totalWaiting + totalServed > 0
                    if (totalLoginMembers == 0 && hasItems) {
                        totalLoginMembers = totalWaiting + totalServed
                        totalServedMembers = totalServed
                    }

                    branchStatsList.add(
                        BranchStats(
                            branchId = branchId,
                            branchName = branchName,
                            branchNameAr = branchName,
                            stats = DailyStats(
                                date = date,
                                branchId = branchId,
                                branchName = branchName,
                                loggedInMembers = totalLoginMembers,
                                loggedInMeals = totalLoginMeals,
                                consumedMembers = totalServedMembers,
                                consumedMeals = totalServedMeals
                            )
                        )
                    )
                } else {
                    // Branch has no queue data today — show zeros
                    branchStatsList.add(
                        BranchStats(
                            branchId = branchId,
                            branchName = branchName,
                            branchNameAr = branchName,
                            stats = DailyStats(date = date, branchId = branchId, branchName = branchName)
                        )
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to get RTDB stats for branch $branchId: ${e.message}")
            }
        }

        Log.d(TAG, "📊 RTDB branch comparison: ${branchStatsList.size} branches loaded")
        _uiState.value = _uiState.value.copy(branchStats = branchStatsList)
    }

    fun refresh() {
        // Direct call — bypass debounce for manual refresh
        loadStatistics()
        // Invalidate staff cache so refresh fetches fresh data
        staffNamesCache = null
        loadAvailableStaffNamesFromFirebase()
    }

    // ==================== HELPER METHODS ====================

    private fun getTargetDate(period: StatsPeriod, customDate: String?): String {
        val sdf = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH)
        val cal = Calendar.getInstance()

        return when (period) {
            StatsPeriod.TODAY -> todayDate()
            StatsPeriod.YESTERDAY -> getYesterdayDate()
            StatsPeriod.THIS_WEEK -> todayDate() // Range handled separately
            StatsPeriod.THIS_MONTH -> todayDate() // Range handled separately
            StatsPeriod.CUSTOM -> customDate ?: todayDate()
        }
    }

    /**
     * Get yesterday's date in format "ddMMMyyyy"
     */
    private fun getYesterdayDate(): String {
        val sdf = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH)
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return sdf.format(cal.time)
    }

    // ==================== Task 2: Sheets URL from Firebase ====================

    /**
     * Load Google Sheets URL from Firebase /config/sheetsUrl
     * Falls back to hardcoded URL if Firebase fails
     */
    private fun loadSheetsUrl() {
        // Set fallback immediately so button appears even if Firebase is slow
        val fallbackUrl = "https://docs.google.com/spreadsheets/d/15UA--AH8TLq7pdTz_GYtVq-EvPdFo0Fk3Remo5Occ8E/edit?gid=0#gid=0"
        _uiState.value = _uiState.value.copy(sheetsUrl = fallbackUrl)

        viewModelScope.launch {
            try {
                val snapshot = firebaseDatabase.reference
                    .child("config")
                    .child("sheetsUrl")
                    .get()
                    .await()
                val url = snapshot.getValue(String::class.java)
                if (!url.isNullOrBlank()) {
                    _uiState.value = _uiState.value.copy(sheetsUrl = url)
                    Log.d(TAG, "📊 Sheets URL from Firebase: $url")
                } else {
                    Log.d(TAG, "📊 Using fallback Sheets URL")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not load sheetsUrl from Firebase (using fallback): ${e.message}")
                // fallback already set above
            }
        }
    }

    // ==================== Task 3: Guest Stats by Staff/Branch ====================

    /**
     * Load guest stats breakdown by staff for today
     * Uses Room data (already synced from Firestore)
     */
    fun loadGuestStaffBreakdown() {
        viewModelScope.launch {
            try {
                val filter = _filterState.value
                val date = when (filter.selectedPeriod) {
                    StatsPeriod.TODAY -> todayDate()
                    StatsPeriod.YESTERDAY -> getYesterdayDate()
                    else -> todayDate()
                }
                val branchId = if (_isOwner.value) filter.selectedBranchId else _currentBranchId.value

                // Get all guests for this date (optionally filtered by branch)
                val guests = if (branchId != null) {
                    guestDao.getGuestsForDateAndBranch(date, branchId)
                } else {
                    guestDao.getGuestsForDate(date)
                }

                // Group by staff
                val staffBreakdown = guests
                    .filter { it.staffId != null }
                    .groupBy { it.staffId!! }
                    .map { (staffId, guestList) ->
                        GuestStaffEntry(
                            staffId = staffId,
                            staffName = guestList.firstOrNull()?.staffName ?: staffId,
                            guestCount = guestList.size,
                            totalMeals = guestList.sumOf { it.mealCount }
                        )
                    }
                    .sortedByDescending { it.guestCount }

                // Apply staff name filter if selected
                val filtered = if (filter.selectedStaffName != null) {
                    staffBreakdown.filter { it.staffName == filter.selectedStaffName }
                } else {
                    staffBreakdown
                }

                _uiState.value = _uiState.value.copy(guestStaffBreakdown = filtered)
                Log.d(TAG, "👤 Guest staff breakdown: ${filtered.size} staff entries for $date")

            } catch (e: Exception) {
                Log.e(TAG, "Error loading guest staff breakdown", e)
            }
        }
    }

    // ==================== Task 2: Firebase Cost Calculator ====================

    /**
     * Calculate estimated Firebase cost based on current architecture.
     *
     * Firebase RTDB (Blaze Plan free tier):
     * - Storage: 1 GB free, then $5/GB/month
     * - Downloads: 10 GB/month free, then $1/GB
     * - Connections: 200K max (irrelevant for staff-only)
     *
     * Architecture (updated):
     * 1. ChildEventListener on /items: each queue action pushes ~0.4 KB to each staff device
     *    → B × 0.4 × S KB/day for queue operations
     * 2. ValueEventListener on /stats: ~0.5 KB per update to Home/Statistics screens
     *    → B × 0.5 × O KB/day for stats listeners (O = owners/stats viewers, typically 3-4)
     * 3. Statistics screen: reads /stats node (~0.5 KB) instead of all /items (~100 KB)
     *
     * Other services: ALL FREE
     * - Google Sheets API: $0 (quota-limited only)
     * - Apps Script: $0 (20K URL Fetch/day limit)
     * - Firebase Auth: $0 (staff-only, under 50K MAU)
     * - Firebase Storage: $0 (logos only, ~20 MB)
     */
    fun calculateFirebaseCost(staffCount: Int, beneficiariesPerDay: Int) {
        viewModelScope.launch {
            try {
                val B = beneficiariesPerDay.toDouble()
                val S = staffCount.toDouble()
                val O = minOf(S, 4.0) // Stats viewers (owners), max 3-4

                // ===== DOWNLOADS (the ONLY real cost) =====
                // 1. ChildEventListener: each action → ~0.4 KB × each staff device
                val childListenerKB = B * 0.4 * S

                // 2. Stats ValueEventListener: each action → ~0.5 KB × stats viewers
                val statsListenerKB = B * 0.5 * O

                // 3. Bulk load on startup: ~0.4 KB × B items × S devices (once/day)
                val bulkLoadKB = 0.4 * B * S

                val dailyDownloadKB = childListenerKB + statsListenerKB + bulkLoadKB
                val dailyDownloadMB = dailyDownloadKB / 1024.0
                val monthlyDownloadMB = dailyDownloadMB * 30.0
                val monthlyDownloadGB = monthlyDownloadMB / 1024.0

                val downloadFreeGB = 10.0
                val downloadBillableGB = maxOf(0.0, monthlyDownloadGB - downloadFreeGB)
                val downloadCost = downloadBillableGB * 1.0  // $1/GB

                // ===== STORAGE =====
                // ~0.5 KB per queue item + ~0.5 KB per stats node. 1 GB free.
                val monthlyStorageMB = (B * 0.5 / 1024.0) * 30 + 1.0 // queue items + overhead
                val storageBillableGB = maxOf(0.0, (monthlyStorageMB / 1024.0) - 1.0)
                val storageCost = storageBillableGB * 5.0  // $5/GB — always $0 for normal usage

                val totalMonthlyCost = downloadCost + storageCost

                // Max free: solve dailyDownloadKB × 30 / 1,000,000 = 10 GB
                val perBeneficiaryKB = 0.4 * S + 0.5 * O + 0.4 * S
                val maxFreeBeneficiariesPerDay = if (perBeneficiaryKB > 0) {
                    (10_000_000.0 / (30.0 * perBeneficiaryKB)).toLong()
                } else 999_999L

                val breakdown = buildString {
                    appendLine("📐 المعادلة | Formula:")
                    appendLine("   ChildListener = B × 0.4 × S = ${String.format("%.0f", childListenerKB)} KB")
                    appendLine("   StatsListener = B × 0.5 × O = ${String.format("%.0f", statsListenerKB)} KB")
                    appendLine("   BulkLoad = B × 0.4 × S = ${String.format("%.0f", bulkLoadKB)} KB")
                    appendLine("   (S=$staffCount أجهزة, O=${O.toInt()} مالك)")
                    appendLine()
                    appendLine("📥 التنزيل | Downloads:")
                    appendLine("   يومي: ${String.format("%.1f", dailyDownloadMB)} MB/يوم")
                    appendLine("   شهري: ${String.format("%.1f", monthlyDownloadMB)} MB (${String.format("%.2f", monthlyDownloadGB)} GB)")
                    appendLine("   الحد المجاني: 10 GB")
                    if (downloadBillableGB <= 0) {
                        appendLine("   ✅ ضمن الحد المجاني")
                    } else {
                        appendLine("   ⚠️ ${String.format("%.1f", downloadBillableGB)} GB × \$1 = \$${String.format("%.2f", downloadCost)}")
                    }
                    appendLine()
                    appendLine("💾 التخزين: ~${String.format("%.0f", monthlyStorageMB)} MB/شهر ✅ (1 GB مجاني)")
                    appendLine()
                    appendLine("⚡ الإحصائيات الآن فورية | Stats now real-time:")
                    appendLine("   /stats node: ~500 bytes (لا ${String.format("%.0f", B * 0.4)} KB)")
                    appendLine("   الشاشة الرئيسية + الإحصائيات: <100ms تأخير")
                    appendLine()
                    appendLine("🆓 مجاني بالكامل: Sheets API, Apps Script, Auth, Storage")
                    appendLine()
                    appendLine("─────────────────")
                    if (totalMonthlyCost < 0.01) {
                        appendLine("💰 الإجمالي: \$0/شهر ✅ مجاني!")
                    } else {
                        appendLine("💰 الإجمالي: \$${String.format("%.2f", totalMonthlyCost)}/شهر")
                    }
                    appendLine("📈 الحد الأقصى المجاني: ${formatNumber(maxFreeBeneficiariesPerDay)} مستفيد/يوم")
                }

                val estimate = FirebaseCostEstimate(
                    staffCount = staffCount,
                    beneficiariesPerDay = beneficiariesPerDay,
                    estimatedReadsPerDay = dailyDownloadKB.toLong(),
                    estimatedWritesPerDay = (B * 1.5).toLong(),
                    estimatedStorageMB = monthlyStorageMB,
                    estimatedMonthlyCostUSD = totalMonthlyCost,
                    breakdown = breakdown,
                    maxFreeBeneficiariesPerDay = maxFreeBeneficiariesPerDay
                )

                _uiState.value = _uiState.value.copy(costEstimate = estimate)
                Log.d(TAG, "💰 Cost: \$${String.format("%.2f", totalMonthlyCost)}/month, max free: ${maxFreeBeneficiariesPerDay}/day")

            } catch (e: Exception) {
                Log.e(TAG, "Error calculating cost", e)
            }
        }
    }

    private fun formatNumber(n: Long): String {
        return when {
            n >= 1_000_000 -> "${String.format("%.0f", n / 1_000_000.0)}M"
            n >= 1_000 -> String.format("%,d", n)
            else -> n.toString()
        }
    }

    override fun onCleared() {
        super.onCleared()
        statsJob?.cancel()
        staffNamesJob?.cancel()
    }
}

/**
 * Filter state for Statistics
 * Supports all 7 filters available in Google Sheets API
 */
data class StatsFilterState(
    val selectedPeriod: StatsPeriod = StatsPeriod.TODAY,
    val customDateFrom: String? = null,
    val customDateTo: String? = null,
    val selectedBranchId: String? = null,
    val selectedStaffName: String? = null,  // Filter by NAME, not ID
    val selectedMealsFilter: Int? = null,   // null=all, 1, 2, 3, 4=4+
    val selectedTypeFilter: StatsTypeFilter = StatsTypeFilter.ALL,  // login/consumed/all
    val selectedCrossBranchFilter: CrossBranchFilter = CrossBranchFilter.ALL,  // home/cross/all
    val fullCodeSearch: String? = null      // Search by fullCode (e.g., "SECC261181")
) {
    fun hasActiveFilters(): Boolean {
        return selectedPeriod != StatsPeriod.TODAY ||
                selectedBranchId != null ||
                selectedStaffName != null ||
                selectedMealsFilter != null ||
                selectedTypeFilter != StatsTypeFilter.ALL ||
                selectedCrossBranchFilter != CrossBranchFilter.ALL ||
                fullCodeSearch != null
    }

    fun getActiveFilterCount(): Int {
        var count = 0
        if (selectedPeriod != StatsPeriod.TODAY) count++
        if (selectedBranchId != null) count++
        if (selectedStaffName != null) count++
        if (selectedMealsFilter != null) count++
        if (selectedTypeFilter != StatsTypeFilter.ALL) count++
        if (selectedCrossBranchFilter != CrossBranchFilter.ALL) count++
        if (fullCodeSearch != null) count++
        return count
    }
}

/**
 * UI State for Statistics Screen
 * UPDATED: Added sheetsUrl, guestStaffBreakdown, costEstimate
 */
data class StatisticsUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val currentDate: String = "",
    val stats: DailyStats = DailyStats(),
    val staffStats: List<StaffStats> = emptyList(),
    val branchStats: List<BranchStats> = emptyList(),
    // Task 2: Sheets URL
    val sheetsUrl: String? = null,
    // Task 3: Guest stats breakdown by staff
    val guestStaffBreakdown: List<GuestStaffEntry> = emptyList(),
    // Task 2: Firebase cost estimate
    val costEstimate: FirebaseCostEstimate? = null
)

/**
 * Task 3: Guest stats per staff member
 */
data class GuestStaffEntry(
    val staffId: String,
    val staffName: String,
    val guestCount: Int,
    val totalMeals: Int
)

/**
 * Task 2: Firebase cost estimate model
 */
data class FirebaseCostEstimate(
    val staffCount: Int,
    val beneficiariesPerDay: Int,
    val estimatedReadsPerDay: Long,
    val estimatedWritesPerDay: Long,
    val estimatedStorageMB: Double,
    val estimatedMonthlyCostUSD: Double,
    val breakdown: String,
    val maxFreeBeneficiariesPerDay: Long = 0
)
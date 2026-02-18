package com.darmasr.charity.data.sync

import android.content.Context
import android.util.Log
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.local.dao.GroupDao
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.GroupEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages syncing beneficiaries and groups.
 *
 * ARCHITECTURE: Sheets → Room (direct, no Firebase for beneficiaries)
 * - "Sync" / "Import from Sheets" → Sheets API → Room
 * - Queue uses Firebase RTDB (handled by QueueRepository)
 * - Beneficiaries do NOT use Firebase RTDB (saves ~2.6 GB/month bandwidth)
 */
@Singleton
class BeneficiariesSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val remoteDataSource: RemoteDataSource,
    private val beneficiariesDao: BeneficiariesListDao,
    private val groupDao: GroupDao,
    private val branchDao: BranchDao,
    private val sharedPreferencesHandler: SharedPreferencesHandler
) {
    companion object {
        private const val TAG = "BeneficiariesSyncMgr"
        private const val DEFAULT_PREFIX = "DMQ26"
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // ==================== State ====================

    private val _syncState = MutableStateFlow(SyncState.IDLE)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _lastSyncTime = MutableStateFlow<Long?>(null)
    val lastSyncTime: StateFlow<Long?> = _lastSyncTime.asStateFlow()

    private val _syncStats = MutableStateFlow(SyncStats())
    val syncStats: StateFlow<SyncStats> = _syncStats.asStateFlow()

    enum class SyncState { IDLE, SYNCING, SUCCESS, ERROR }

    data class SyncStats(
        val totalMembers: Int = 0,
        val totalMeals: Int = 0,
        val totalGroups: Int = 0,
        val lastSyncDuration: Long = 0
    )

    data class SyncResult(
        val success: Boolean,
        val message: String,
        val syncedCount: Int = 0,
        val errorDetails: String? = null
    )

    // ==================== LISTENERS (REMOVED — beneficiaries don't use Firebase) ====================

    /**
     * No-op: Beneficiaries and groups sync from Sheets → Room directly.
     * Only queue uses Firebase ChildEventListener (handled by QueueRepository).
     */
    fun startListeners() {
        Log.d(TAG, "startListeners() — no-op, beneficiaries use Sheets → Room")
    }

    fun stopListeners() {
        Log.d(TAG, "stopListeners() — no-op")
    }

    // ==================== MANUAL SYNC (Force Refresh) ====================

    /**
     * Manual sync: Force full refresh from Firebase → Room.
     * Used when user taps "Sync Beneficiaries" button.
     */
    suspend fun syncNow(): SyncResult {
        return withContext(Dispatchers.IO) {
            performSync()
        }
    }

    private suspend fun performSync(): SyncResult {
        if (_syncState.value == SyncState.SYNCING) {
            return SyncResult(false, "Sync already in progress")
        }

        _syncState.value = SyncState.SYNCING
        val startTime = System.currentTimeMillis()

        return try {
            // Sync from Sheets → Room directly (no Firebase involved)
            val branchPrefixCache = loadBranchPrefixes()

            Log.d(TAG, "📥 Fetching beneficiaries from Google Sheets...")
            val response = remoteDataSource.getUsers()

            if (response.data.isNullOrEmpty()) {
                _syncState.value = SyncState.SUCCESS
                return SyncResult(true, "No beneficiaries in Sheets", 0)
            }

            val entities = convertApiToBeneficiaries(response.data, branchPrefixCache)

            // Write directly to Room
            Log.d(TAG, "📤 Writing ${entities.size} beneficiaries to Room...")
            beneficiariesDao.insertAll(entities)

            // Extract and save groups to Room
            val groups = extractGroups(entities)
            if (groups.isNotEmpty()) {
                groups.forEach { group -> groupDao.insertGroup(group) }
            }

            val duration = System.currentTimeMillis() - startTime
            _syncState.value = SyncState.SUCCESS
            _lastSyncTime.value = System.currentTimeMillis()
            updateSyncStats(duration)

            Log.d(TAG, "✅ Sync complete in ${duration}ms: ${entities.size} beneficiaries, ${groups.size} groups")
            SyncResult(
                success = true,
                message = "${entities.size} beneficiaries, ${groups.size} groups",
                syncedCount = entities.size
            )
        } catch (e: Exception) {
            Log.e(TAG, "Sync failed", e)
            _syncState.value = SyncState.ERROR
            SyncResult(false, "Sync failed: ${e.message}", errorDetails = e.stackTraceToString())
        }
    }

    // ==================== IMPORT FROM SHEETS ====================

    /**
     * Import beneficiaries from Google Sheets → Room directly.
     * Owner-only feature.
     *
     * Flow: Sheets API → parse → Room (no Firebase RTDB involved)
     * This saves ~2.6 GB/month of Firebase bandwidth.
     */
    suspend fun importFromSheets(): SyncResult {
        if (_syncState.value == SyncState.SYNCING) {
            return SyncResult(false, "Import already in progress")
        }

        _syncState.value = SyncState.SYNCING
        val startTime = System.currentTimeMillis()

        return try {
            // Load branch prefixes for fullCode generation
            val branchPrefixCache = loadBranchPrefixes()

            // Step 1: Fetch from Sheets
            Log.d(TAG, "📥 Fetching beneficiaries from Google Sheets...")
            val response = remoteDataSource.getUsers()

            if (response.data.isNullOrEmpty()) {
                _syncState.value = SyncState.SUCCESS
                return SyncResult(true, "No beneficiaries in Sheets", 0)
            }

            // Step 2: Convert to entities
            val entities = convertApiToBeneficiaries(response.data, branchPrefixCache)

            if (entities.isEmpty()) {
                _syncState.value = SyncState.SUCCESS
                return SyncResult(true, "No valid beneficiaries to import", 0)
            }

            // Step 3: Write directly to Room (NOT Firebase)
            Log.d(TAG, "📤 Writing ${entities.size} beneficiaries to Room...")
            beneficiariesDao.insertAll(entities)

            // Step 4: Extract and save groups to Room
            val groups = extractGroups(entities)
            if (groups.isNotEmpty()) {
                groups.forEach { group -> groupDao.insertGroup(group) }
                Log.d(TAG, "✅ Saved ${groups.size} groups to Room")
            }

            val duration = System.currentTimeMillis() - startTime

            _syncState.value = SyncState.SUCCESS
            _lastSyncTime.value = System.currentTimeMillis()
            updateSyncStats(duration)

            Log.d(TAG, "✅ Import complete in ${duration}ms: ${entities.size} beneficiaries, ${groups.size} groups")
            SyncResult(true, "Imported ${entities.size} beneficiaries + ${groups.size} groups from Sheets", entities.size)

        } catch (e: Exception) {
            Log.e(TAG, "Import from Sheets failed", e)
            _syncState.value = SyncState.ERROR
            SyncResult(false, "Import failed: ${e.message}", errorDetails = e.stackTraceToString())
        }
    }

    // ==================== AUTO SYNC (LEGACY - now no-op) ====================

    /**
     * Silent sync for auto-import on startup.
     * Does NOT touch _syncState — so manual import/sync buttons still work.
     * If a manual sync is already running, this silently skips.
     */
    suspend fun silentSync(): SyncResult {
        return withContext(Dispatchers.IO) {
            // Skip if manual sync is already running
            if (_syncState.value == SyncState.SYNCING) {
                Log.d(TAG, "⏭️ Silent sync skipped — manual sync already running")
                return@withContext SyncResult(true, "Skipped (manual sync running)", 0)
            }

            try {
                val branchPrefixCache = loadBranchPrefixes()

                Log.d(TAG, "📥 [Silent] Fetching beneficiaries from Google Sheets...")
                val response = remoteDataSource.getUsers()

                if (response.data.isNullOrEmpty()) {
                    return@withContext SyncResult(true, "No beneficiaries in Sheets", 0)
                }

                val entities = convertApiToBeneficiaries(response.data, branchPrefixCache)

                if (entities.isNotEmpty()) {
                    beneficiariesDao.insertAll(entities)

                    val groups = extractGroups(entities)
                    if (groups.isNotEmpty()) {
                        groups.forEach { group -> groupDao.insertGroup(group) }
                    }

                    Log.d(TAG, "✅ [Silent] Imported ${entities.size} beneficiaries, ${groups.size} groups")
                }

                _lastSyncTime.value = System.currentTimeMillis()
                SyncResult(true, "${entities.size} beneficiaries", entities.size)
            } catch (e: Exception) {
                Log.e(TAG, "[Silent] Sync failed", e)
                SyncResult(false, "Silent sync failed: ${e.message}")
            }
        }
    }

    /**
     * Silent sync with cooldown — only syncs if enough time has passed since last sync.
     * Used by periodic auto-sync to avoid redundant calls when user just manually synced.
     *
     * @param minIntervalMs Minimum milliseconds between syncs
     */
    suspend fun silentSyncIfStale(minIntervalMs: Long): SyncResult {
        val lastSync = _lastSyncTime.value ?: 0L
        val elapsed = System.currentTimeMillis() - lastSync
        if (elapsed < minIntervalMs) {
            Log.d(TAG, "⏭️ Periodic sync skipped — last sync was ${elapsed / 1000}s ago")
            return SyncResult(true, "Skipped (synced ${elapsed / 1000}s ago)", 0)
        }
        return silentSync()
    }

    /**
     * @deprecated No longer polls Sheets. Listeners handle real-time sync.
     * Kept for backward compatibility — just starts Firebase listeners.
     */
    fun startAutoSync() {
        Log.d(TAG, "startAutoSync() called — starting Firebase listeners instead of Sheets polling")
        startListeners()
    }

    fun stopAutoSync() {
        Log.d(TAG, "stopAutoSync() called — stopping Firebase listeners")
        stopListeners()
    }

    fun isAutoSyncRunning(): Boolean = true  // Listeners are always "running"

    // ==================== HELPERS ====================

    private suspend fun loadBranchPrefixes(): Map<String, String> {
        return try {
            val branches = branchDao.getAllActiveBranches()
            branches.associate { it.branchId to it.prefix }.also {
                Log.d(TAG, "Loaded ${it.size} branch prefixes: $it")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load branch prefixes", e)
            emptyMap()
        }
    }

    private fun convertApiToBeneficiaries(
        users: List<com.darmasr.charity.model.UserModel>,
        branchPrefixCache: Map<String, String>
    ): List<BeneficiaryEntity> {
        return users.mapNotNull { user ->
            val fullCode = generateUniqueFullCode(user, branchPrefixCache)
            if (fullCode.isBlank()) return@mapNotNull null

            val numericPart = fullCode.filter { it.isDigit() }
            val odooId = numericPart.toIntOrNull() ?: user.id

            BeneficiaryEntity(
                fullCode = fullCode,
                odooId = odooId,
                name = user.name,
                count = user.count ?: 1,
                nationalId = user.nationalId,
                phoneNumber = user.phoneNumber,
                job = user.job,
                groupId = user.groupId,
                groupName = user.groupName,
                branchId = user.branchId,
                branchName = user.branchName,
                image = user.photoURL,
                idCardImage = user.idCardPhotoURL,
                addedBy = user.addedBy,
                addedByName = user.addedByName,
                addedAt = user.addedAt
            )
        }
    }

    private fun generateUniqueFullCode(
        user: com.darmasr.charity.model.UserModel,
        branchPrefixCache: Map<String, String>
    ): String {
        // Option 1: Use existing fullCode from Sheets
        if (!user.fullCode.isNullOrBlank()) {
            return user.fullCode.trim().uppercase()
        }

        val numericId = user.id
        if (numericId <= 0) return ""

        // Option 2: Use branch prefix
        if (!user.branchId.isNullOrBlank()) {
            val prefix = branchPrefixCache[user.branchId]
            if (!prefix.isNullOrBlank()) return "$prefix$numericId"

            val safeBranchId = user.branchId.uppercase().replace(Regex("[^A-Z0-9]"), "")
            if (safeBranchId.isNotEmpty()) return "${safeBranchId}_$numericId"
        }

        // Option 3: Default prefix
        return "$DEFAULT_PREFIX$numericId"
    }

    private suspend fun extractGroups(beneficiaries: List<BeneficiaryEntity>): List<GroupEntity> {
        val deletedGroupIds = sharedPreferencesHandler.getDeletedGroupIds()
        val groupMap = mutableMapOf<Int, GroupEntity>()
        beneficiaries.forEach { b ->
            val groupId = b.groupId ?: return@forEach
            if (groupId in deletedGroupIds) return@forEach // Skip deleted groups
            val existing = groupMap[groupId]
            if (existing != null) {
                groupMap[groupId] = existing.copy(totalMeals = existing.totalMeals + b.count)
            } else {
                groupMap[groupId] = GroupEntity(
                    groupId = groupId,
                    name = b.groupName ?: "Group $groupId",
                    totalMeals = b.count
                )
            }
        }
        if (deletedGroupIds.isNotEmpty()) {
            Log.d(TAG, "🚫 Filtered out ${deletedGroupIds.size} deleted groups during extract")
        }
        return groupMap.values.toList()
    }

    private suspend fun updateSyncStats(duration: Long) {
        try {
            val beneficiaries = beneficiariesDao.getAll()
            val groups = groupDao.loadAllGroups() ?: emptyList()
            _syncStats.value = SyncStats(
                totalMembers = beneficiaries.size,
                totalMeals = beneficiaries.sumOf { it.count },
                totalGroups = groups.size,
                lastSyncDuration = duration
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error updating sync stats", e)
        }
    }

    // ==================== UI Helpers ====================

    fun getSyncStatusText(isArabic: Boolean): String {
        return when (_syncState.value) {
            SyncState.IDLE -> if (isArabic) "في الانتظار" else "Idle"
            SyncState.SYNCING -> if (isArabic) "جاري المزامنة..." else "Syncing..."
            SyncState.SUCCESS -> if (isArabic) "تمت المزامنة" else "Synced"
            SyncState.ERROR -> if (isArabic) "خطأ في المزامنة" else "Sync Error"
        }
    }

    fun getLastSyncTimeText(isArabic: Boolean): String {
        val lastSync = _lastSyncTime.value ?: return if (isArabic) "لم تتم المزامنة" else "Never synced"
        val diffMs = System.currentTimeMillis() - lastSync
        val diffSec = diffMs / 1000
        val diffMin = diffSec / 60
        return when {
            diffSec < 60 -> if (isArabic) "منذ ${diffSec} ثانية" else "${diffSec}s ago"
            diffMin < 60 -> if (isArabic) "منذ ${diffMin} دقيقة" else "${diffMin}m ago"
            else -> {
                val diffHours = diffMin / 60
                if (isArabic) "منذ ${diffHours} ساعة" else "${diffHours}h ago"
            }
        }
    }
}
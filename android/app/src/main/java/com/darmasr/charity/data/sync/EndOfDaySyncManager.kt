package com.darmasr.charity.data.sync

import android.content.Context
import android.util.Log
import androidx.work.*
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.local.dao.GuestDao
import com.darmasr.charity.data.local.dao.QueueDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.QueueFirebaseModel
import com.darmasr.charity.model.QueueStatus
import com.darmasr.charity.util.todayDate
import com.google.firebase.database.FirebaseDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * End of Day Sync Manager
 *
 * ARCHITECTURE UPDATE:
 * - performSync() reads queue data from ALL branches via RTDB directly
 * - Marks records as syncedToSheets in both RTDB and Room after export
 * - Also syncs unsynced guests to Sheets
 * - No longer depends on ChildEventListener (may not be running at 11 PM)
 */
@Singleton
class EndOfDaySyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val remoteDataSource: RemoteDataSource,
    private val attendanceLogDao: AttendanceLogDao,
    private val beneficiariesDao: BeneficiariesListDao,
    private val queueDao: QueueDao,
    private val guestDao: GuestDao,
    private val branchDao: BranchDao,
    private val sharedPreferencesHandler: SharedPreferencesHandler,
    private val queueRepository: QueueRepository,
    private val authRepository: AuthRepository,
    private val firebaseDatabase: FirebaseDatabase
) {
    companion object {
        private const val TAG = "EndOfDaySyncManager"
        private const val WORK_NAME_DAILY_SYNC = "end_of_day_sync"
        private const val WORK_TAG = "eod_sync"
        private const val SYNC_HOUR = 23
        private const val SYNC_MINUTE = 0
        private const val KEY_AUTO_EOD_SYNC_ENABLED = "auto_eod_sync_enabled"
        private const val KEY_LAST_EOD_SYNC_TIME = "last_eod_sync_time"
        private const val KEY_LAST_EOD_SYNC_DATE = "last_eod_sync_date"
        private const val KEY_LAST_EOD_SYNC_RESULT = "last_eod_sync_result"
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val workManager = WorkManager.getInstance(context)

    // ==================== State ====================

    private val _syncState = MutableStateFlow(EndOfDaySyncState.IDLE)
    val syncState: StateFlow<EndOfDaySyncState> = _syncState.asStateFlow()

    private val _lastSyncTime = MutableStateFlow<Long?>(null)
    val lastSyncTime: StateFlow<Long?> = _lastSyncTime.asStateFlow()

    private val _lastSyncResult = MutableStateFlow<EndOfDaySyncResult?>(null)
    val lastSyncResult: StateFlow<EndOfDaySyncResult?> = _lastSyncResult.asStateFlow()

    private val _isAutoSyncEnabled = MutableStateFlow(true)
    val isAutoSyncEnabled: StateFlow<Boolean> = _isAutoSyncEnabled.asStateFlow()

    init {
        scope.launch {
            _isAutoSyncEnabled.value = sharedPreferencesHandler.getBoolean(KEY_AUTO_EOD_SYNC_ENABLED, true)
            _lastSyncTime.value = sharedPreferencesHandler.getString(KEY_LAST_EOD_SYNC_TIME, "0").toLongOrNull()
            checkDayChange()
            if (_isAutoSyncEnabled.value) {
                scheduleAutoSync()
            }
        }
    }

    // ==================== Day Change Detection ====================

    suspend fun checkDayChange() {
        val today = todayDate()
        val lastDate = sharedPreferencesHandler.getLastAttendanceDate()

        if (lastDate.isNotEmpty() && lastDate != today) {
            Log.i(TAG, "Day changed from $lastDate to $today - clearing local data")
            clearLocalAttendanceData()
        }

        sharedPreferencesHandler.setLastAttendanceDate(today)
    }

    private suspend fun clearLocalAttendanceData() {
        try {
            attendanceLogDao.dropTable()
            queueDao.clearAll()
            sharedPreferencesHandler.clearAttendanceCounts()
            Log.i(TAG, "Local attendance data cleared for new day")
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing local data", e)
        }
    }

    // ==================== Manual Sync ====================

    suspend fun syncNow(forceResync: Boolean = false): EndOfDaySyncResult {
        if (_syncState.value == EndOfDaySyncState.SYNCING) {
            return EndOfDaySyncResult(success = false, message = "Sync already in progress")
        }

        _syncState.value = EndOfDaySyncState.SYNCING
        Log.i(TAG, "Starting manual end-of-day sync... (force=$forceResync)")

        return try {
            val result = performSync(forceResync)

            if (result.success) {
                _syncState.value = EndOfDaySyncState.SUCCESS
                saveSyncResult(result)
                Log.i(TAG, "Manual sync completed: ${result.message}")
            } else {
                _syncState.value = EndOfDaySyncState.ERROR
                Log.e(TAG, "Manual sync failed: ${result.message}")
            }

            _lastSyncResult.value = result
            result

        } catch (e: Exception) {
            Log.e(TAG, "Manual sync error", e)
            _syncState.value = EndOfDaySyncState.ERROR
            val errorResult = EndOfDaySyncResult(
                success = false, message = e.message ?: "Sync failed", error = e
            )
            _lastSyncResult.value = errorResult
            errorResult
        }
    }

    // ==================== CORE: Export Queue → Sheets (ALL Branches) ====================

    /**
     * Export today's queue data to Google Sheets.
     *
     * FIXED:
     * 1. Only runs on OWNER devices (not staff/admin)
     * 2. Reads from ALL branches via RTDB directly (not just selected branch)
     * 3. Marks records as syncedToSheets in RTDB + Room after successful export
     * 4. Also syncs unsynced guests at the end
     */
    private suspend fun performSync(forceResync: Boolean = false): EndOfDaySyncResult {
        // Only owner devices should run EOD sync
        val currentStaff = authRepository.getCurrentStaff()
        if (currentStaff == null || !currentStaff.isOwner()) {
            val roleName = currentStaff?.role ?: "unknown"
            Log.i(TAG, "Skipping EOD sync — current user role is $roleName (only OWNER can sync)")
            return EndOfDaySyncResult(
                success = true,
                message = "Skipped: EOD sync only runs on owner devices"
            )
        }

        val today = todayDate()

        // Step 1: Load queue data from ALL branches directly from RTDB
        val allRecords = loadAllBranchesFromRtdb(today)

        Log.d(TAG, "Found ${allRecords.size} total queue records across all branches for $today")

        // Filter out records already synced to Sheets (unless force re-sync)
        val unsyncedRecords = if (forceResync) {
            Log.i(TAG, "🔄 FORCE RE-SYNC: treating all ${allRecords.size} records as unsynced")
            allRecords
        } else {
            allRecords.filter { !it.syncedToSheets }
        }
        val alreadySyncedCount = allRecords.size - unsyncedRecords.size

        if (alreadySyncedCount > 0 && !forceResync) {
            Log.d(TAG, "Skipping $alreadySyncedCount records already synced to Sheets")
        }

        val loginCount = unsyncedRecords.size
        val consumeCount = unsyncedRecords.count { it.status == QueueStatus.SERVED }
        val totalMeals = unsyncedRecords.sumOf { it.mealCount }

        // Step 2: Export unsynced today records to Sheets
        var syncedCount = 0
        var errorCount = 0
        var skippedCount = 0

        for (record in unsyncedRecords) {
            try {
                if (record.fullCode.isNullOrBlank()) {
                    Log.w(TAG, "Queue record has no fullCode, skipping")
                    skippedCount++
                    continue
                }

                val exported = exportRecordToSheets(record)
                if (exported) {
                    // Step 3: Mark as synced in RTDB + Room
                    markRecordAsSynced(record)
                    syncedCount++
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing queue record: ${record.fullCode}", e)
                errorCount++
            }
        }

        // Step 4: Sync unsynced guests (ALWAYS — even if no queue records)
        val guestSyncCount = syncUnsyncedGuests()

        // Step 5: Fallback — sync old missed dates (ALWAYS — even if today is fully synced)
        val oldDaysSynced = syncOldMissedDates(today, forceResync)

        val resultMessage = buildString {
            if (allRecords.isEmpty()) {
                append("No queue records for $today")
            } else if (unsyncedRecords.isEmpty()) {
                append("All ${allRecords.size} queue records for $today already synced")
            } else {
                append("Exported $syncedCount/$loginCount records to Sheets")
                append(" (login: $loginCount, served: $consumeCount, meals: $totalMeals)")
            }
            if (alreadySyncedCount > 0 && unsyncedRecords.isNotEmpty()) append(", $alreadySyncedCount already synced")
            if (guestSyncCount > 0) append(", $guestSyncCount guests synced")
            if (oldDaysSynced > 0) append(", $oldDaysSynced old records recovered")
            if (errorCount > 0) append(", $errorCount errors")
            if (skippedCount > 0) append(", $skippedCount skipped")
        }

        Log.i(TAG, "EOD Sync result: $resultMessage")

        return EndOfDaySyncResult(
            success = errorCount == 0,
            message = resultMessage,
            loginCount = loginCount,
            consumeCount = consumeCount,
            totalMeals = totalMeals,
            syncedCount = syncedCount + oldDaysSynced,
            errorCount = errorCount
        )
    }

    // ==================== Load ALL Branches from RTDB ====================

    /**
     * Load queue records from ALL branches directly from Firebase RTDB.
     * This doesn't depend on the ChildEventListener being active.
     * Path: /queues/{branchId}/{date}/items/{fullCode}
     */
    private suspend fun loadAllBranchesFromRtdb(date: String): List<QueueEntity> {
        val allRecords = mutableListOf<QueueEntity>()

        try {
            // Get all known branches from local DB
            val branches = branchDao.getAllBranches()

            if (branches.isEmpty()) {
                // Fallback: try just the selected branch
                val selectedBranch = authRepository.getSelectedBranch()
                val branchId = selectedBranch?.branchId ?: "darmasr"
                Log.w(TAG, "No branches in local DB, falling back to selected branch: $branchId")
                allRecords.addAll(loadBranchFromRtdb(branchId, date))
                return allRecords
            }

            Log.d(TAG, "Loading queue data from ${branches.size} branches for date $date: ${branches.map { "${it.name}(${it.branchId})" }}")

            for (branch in branches) {
                try {
                    val branchRecords = loadBranchFromRtdb(branch.branchId, date)
                    if (branchRecords.isNotEmpty()) {
                        Log.d(TAG, "  Branch ${branch.name} (${branch.branchId}): ${branchRecords.size} records")
                        allRecords.addAll(branchRecords)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading branch ${branch.branchId}", e)
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error loading branches from RTDB", e)

            // Last resort: try from Room (may have partial data)
            Log.w(TAG, "Falling back to Room data...")
            val roomRecords = queueDao.getQueueByDate(date)
            if (!roomRecords.isNullOrEmpty()) {
                allRecords.addAll(roomRecords)
            }
        }

        return allRecords
    }

    /**
     * Load queue records for a single branch from RTDB.
     */
    private suspend fun loadBranchFromRtdb(branchId: String, date: String): List<QueueEntity> {
        val records = mutableListOf<QueueEntity>()

        val snapshot = firebaseDatabase.reference
            .child("queues")
            .child(branchId)
            .child(date)
            .child("items")
            .get()
            .await()

        if (!snapshot.exists()) return records

        for (child in snapshot.children) {
            try {
                val model = child.getValue(QueueFirebaseModel::class.java) ?: continue
                records.add(model.toEntity())
            } catch (e: Exception) {
                Log.w(TAG, "Error parsing queue item: ${child.key}", e)
            }
        }

        // Also insert into Room for local consistency
        if (records.isNotEmpty()) {
            try {
                queueDao.insertAll(records)
            } catch (e: Exception) {
                Log.w(TAG, "Error inserting RTDB records into Room for branch $branchId", e)
            }
        }

        return records
    }

    // ==================== Fallback: Sync Old Missed Dates ====================

    /**
     * Scan RTDB for past dates that still have unsynced records.
     * For each branch, list all date children under /queues/{branchId}/,
     * skip today (already handled), and export any unsynced items.
     *
     * Returns total number of old records synced.
     */
    private suspend fun syncOldMissedDates(today: String, forceResync: Boolean = false): Int {
        var totalOldSynced = 0

        try {
            val branches = branchDao.getAllBranches()
            if (branches.isEmpty()) return 0

            for (branch in branches) {
                try {
                    // List all date nodes for this branch
                    val branchSnapshot = firebaseDatabase.reference
                        .child("queues")
                        .child(branch.branchId)
                        .get()
                        .await()

                    if (!branchSnapshot.exists()) {
                        Log.d(TAG, "  No RTDB data at all for branch ${branch.branchId}")
                        continue
                    }

                    val dateKeys = branchSnapshot.children.mapNotNull { it.key }
                    Log.d(TAG, "  Branch ${branch.name} (${branch.branchId}) has dates in RTDB: $dateKeys")

                    for (dateChild in branchSnapshot.children) {
                        val dateKey = dateChild.key ?: continue

                        // Skip today — already handled by performSync()
                        if (dateKey == today) continue

                        // Check if this date has items node
                        val itemsSnapshot = dateChild.child("items")
                        if (!itemsSnapshot.exists()) {
                            Log.d(TAG, "    Date $dateKey has no 'items' node, skipping")
                            continue
                        }

                        val totalItems = itemsSnapshot.childrenCount
                        Log.d(TAG, "    Date $dateKey has $totalItems items")

                        // Load all items and filter unsynced (or all if force)
                        val unsyncedItems = mutableListOf<QueueEntity>()
                        for (itemChild in itemsSnapshot.children) {
                            try {
                                val model = itemChild.getValue(QueueFirebaseModel::class.java) ?: continue
                                val entity = model.toEntity()
                                if (forceResync || !entity.syncedToSheets) {
                                    unsyncedItems.add(entity)
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Error parsing old queue item: ${itemChild.key}", e)
                            }
                        }

                        if (unsyncedItems.isEmpty()) continue

                        Log.i(TAG, "📋 Found ${unsyncedItems.size} unsynced records for old date $dateKey in branch ${branch.name}")

                        // Export each unsynced record
                        for (record in unsyncedItems) {
                            try {
                                val synced = exportRecordToSheets(record)
                                if (synced) {
                                    markRecordAsSynced(record)
                                    totalOldSynced++
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Error syncing old record ${record.fullCode} from $dateKey", e)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error scanning old dates for branch ${branch.branchId}", e)
                }
            }

            if (totalOldSynced > 0) {
                Log.i(TAG, "✅ Recovered $totalOldSynced old unsynced records from past dates")
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error in fallback old date sync", e)
        }

        return totalOldSynced
    }

    /**
     * Export a single queue record to Google Sheets (login + consume if served).
     * Passes targetDate so the backend writes to the correct daily sheet.
     * Returns true if successful.
     */
    private suspend fun exportRecordToSheets(record: QueueEntity): Boolean {
        val fullCode = record.fullCode
        if (fullCode.isNullOrBlank()) return false

        val beneficiary = beneficiariesDao.findByFullCode(fullCode)
        val loginTime = record.getLoginTimeFormatted()
        // Pass the record's original date so it goes to the correct daily sheet
        val targetDate = record.todayDate.ifBlank { null }

        Log.d(TAG, "Exporting record: $fullCode (date=$targetDate, status=${record.status}, branch=${record.branchId})")

        val loginResponse = remoteDataSource.loginUser(
            userId = record.odooId,
            userName = record.userName.ifBlank { beneficiary?.name ?: "" },
            mealCount = record.mealCount,
            loginTime = loginTime,
            staffId = record.addedByStaffId,
            staffName = record.addedByStaffName,
            branchId = record.branchId,
            branchName = record.branchName,
            fullCode = fullCode,
            userHomeBranchId = record.userHomeBranchId ?: beneficiary?.branchId,
            targetDate = targetDate
        )

        // "already logged in" is OK for EOD sync (means real-time sync worked)
        val loginOk = loginResponse.success || loginResponse.hasLoggedIn == true
        if (!loginOk) {
            Log.e(TAG, "❌ loginUser FAILED for $fullCode: ${loginResponse.error}")
            return false  // Don't mark as synced if login failed
        }
        Log.d(TAG, "✅ loginUser OK for $fullCode (already=${loginResponse.hasLoggedIn})")

        if (record.status == QueueStatus.SERVED) {
            val consumptionTime = record.getServedTimeFormatted() ?: loginTime

            val consumeResponse = remoteDataSource.consumeUser(
                userId = record.odooId,
                userName = record.userName.ifBlank { beneficiary?.name ?: "" },
                mealCount = record.mealCount,
                consumptionTime = consumptionTime,
                staffId = record.servedByStaffId ?: record.addedByStaffId,
                staffName = record.servedByStaffName ?: record.addedByStaffName,
                branchId = record.branchId,
                branchName = record.branchName,
                fullCode = fullCode,
                userHomeBranchId = record.userHomeBranchId ?: beneficiary?.branchId,
                targetDate = targetDate
            )

            // "already consumed" is OK for EOD sync
            val consumeOk = consumeResponse.success || consumeResponse.hasConsumed == true
            if (!consumeOk) {
                Log.e(TAG, "❌ consumeUser FAILED for $fullCode: ${consumeResponse.error}")
                return false  // Don't mark as synced if consume failed
            }
            Log.d(TAG, "✅ consumeUser OK for $fullCode (already=${consumeResponse.hasConsumed})")
        }

        return true
    }

    // ==================== Mark Record as Synced ====================

    /**
     * Mark a queue record as syncedToSheets in both RTDB and Room.
     */
    private suspend fun markRecordAsSynced(record: QueueEntity) {
        val fullCode = record.fullCode ?: return
        val branchId = record.branchId ?: return
        val date = record.todayDate

        // Update RTDB
        try {
            firebaseDatabase.reference
                .child("queues")
                .child(branchId)
                .child(date)
                .child("items")
                .child(fullCode.uppercase())
                .child("syncedToSheets")
                .setValue(true)
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Could not update RTDB syncedToSheets for $fullCode", e)
        }

        // Update Room
        try {
            queueDao.markAsSyncedToSheets(fullCode, date)
        } catch (e: Exception) {
            Log.w(TAG, "Could not update Room syncedToSheets for $fullCode", e)
        }
    }

    // ==================== Guest Sync ====================

    /**
     * Sync unsynced guests to Google Sheets.
     * Guests are stored locally and synced async at serve time,
     * but if that fails (no internet), EOD picks them up.
     * Returns the number of guests synced.
     */
    private suspend fun syncUnsyncedGuests(): Int {
        try {
            val unsyncedGuests = guestDao.getUnsyncedGuests()
            if (unsyncedGuests.isEmpty()) return 0

            Log.d(TAG, "Syncing ${unsyncedGuests.size} unsynced guests...")
            var syncedCount = 0

            for (guest in unsyncedGuests) {
                try {
                    // Guests are served immediately, so we only call consumeUser (no separate login)
                    remoteDataSource.consumeUser(
                        userId = guest.guestId,
                        userName = guest.name,
                        mealCount = guest.mealCount,
                        consumptionTime = guest.servedAt,
                        collectedById = guest.guestId,
                        collectedByName = "Self (Guest)",
                        staffId = guest.staffId,
                        staffName = guest.staffName,
                        branchId = guest.branchId,
                        branchName = guest.branchName,
                        fullCode = null,
                        userHomeBranchId = null
                    )

                    guestDao.markAsSynced(guest.guestId)
                    syncedCount++
                } catch (e: Exception) {
                    Log.e(TAG, "Error syncing guest ${guest.guestId}", e)
                }
            }

            Log.d(TAG, "Guest sync complete: $syncedCount/${unsyncedGuests.size}")
            return syncedCount

        } catch (e: Exception) {
            Log.e(TAG, "Error syncing guests", e)
            return 0
        }
    }

    // ==================== Save/Schedule ====================

    private suspend fun saveSyncResult(result: EndOfDaySyncResult) {
        val now = System.currentTimeMillis()
        _lastSyncTime.value = now
        sharedPreferencesHandler.putString(KEY_LAST_EOD_SYNC_TIME, now.toString())
        sharedPreferencesHandler.putString(KEY_LAST_EOD_SYNC_DATE, todayDate())
        sharedPreferencesHandler.putString(KEY_LAST_EOD_SYNC_RESULT, result.message)
    }

    // ==================== Automatic Sync (WorkManager) ====================

    fun enableAutoSync() {
        _isAutoSyncEnabled.value = true
        scope.launch { sharedPreferencesHandler.putBoolean(KEY_AUTO_EOD_SYNC_ENABLED, true) }
        scheduleAutoSync()
    }

    fun disableAutoSync() {
        _isAutoSyncEnabled.value = false
        scope.launch { sharedPreferencesHandler.putBoolean(KEY_AUTO_EOD_SYNC_ENABLED, false) }
        cancelAutoSync()
    }

    fun toggleAutoSync(): Boolean {
        return if (_isAutoSyncEnabled.value) {
            disableAutoSync()
            false
        } else {
            enableAutoSync()
            true
        }
    }

    private fun scheduleAutoSync() {
        Log.i(TAG, "Scheduling automatic end-of-day sync at $SYNC_HOUR:$SYNC_MINUTE")

        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, SYNC_HOUR)
            set(Calendar.MINUTE, SYNC_MINUTE)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
        }

        val delayMillis = target.timeInMillis - now.timeInMillis
        Log.d(TAG, "Auto sync scheduled in ${delayMillis / 1000 / 60} minutes")

        val workRequest = PeriodicWorkRequestBuilder<EndOfDaySyncWorker>(
            24, TimeUnit.HOURS
        )
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .addTag(WORK_TAG)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                WorkRequest.MIN_BACKOFF_MILLIS,
                TimeUnit.MILLISECONDS
            )
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_NAME_DAILY_SYNC,
            ExistingPeriodicWorkPolicy.REPLACE,
            workRequest
        )
    }

    private fun cancelAutoSync() {
        Log.i(TAG, "Cancelling automatic end-of-day sync")
        workManager.cancelUniqueWork(WORK_NAME_DAILY_SYNC)
    }

    // ==================== Utility ====================

    fun getSyncStatusText(isArabic: Boolean): String {
        return when (_syncState.value) {
            EndOfDaySyncState.IDLE -> if (isArabic) "في الانتظار" else "Idle"
            EndOfDaySyncState.SYNCING -> if (isArabic) "جاري المزامنة..." else "Syncing..."
            EndOfDaySyncState.SUCCESS -> if (isArabic) "تمت المزامنة" else "Synced"
            EndOfDaySyncState.ERROR -> if (isArabic) "خطأ في المزامنة" else "Sync Error"
        }
    }

    fun getNextSyncTime(): String {
        if (!_isAutoSyncEnabled.value) return "Disabled"

        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, SYNC_HOUR)
            set(Calendar.MINUTE, SYNC_MINUTE)
            if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
        }

        return String.format("%02d:%02d", target.get(Calendar.HOUR_OF_DAY), target.get(Calendar.MINUTE))
    }

    suspend fun hasSyncedToday(): Boolean {
        val lastSyncDate = sharedPreferencesHandler.getString(KEY_LAST_EOD_SYNC_DATE, "")
        return lastSyncDate == todayDate()
    }
}

enum class EndOfDaySyncState {
    IDLE, SYNCING, SUCCESS, ERROR
}

data class EndOfDaySyncResult(
    val success: Boolean,
    val message: String,
    val loginCount: Int = 0,
    val consumeCount: Int = 0,
    val totalMeals: Int = 0,
    val syncedCount: Int = 0,
    val errorCount: Int = 0,
    val error: Throwable? = null
)

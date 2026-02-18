package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.QueueDao
import com.darmasr.charity.data.repository.QueueRepository
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.QueueFirebaseModel
import com.darmasr.charity.model.QueueStats
import com.darmasr.charity.model.QueueStatus
import com.darmasr.charity.model.StaffTrackingInfo
import com.darmasr.charity.util.todayDate
import com.google.firebase.database.*
import com.darmasr.charity.data.repository.PrefixStats
import com.darmasr.charity.data.repository.RealtimeQueueStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Queue Repository Implementation using Firebase Realtime Database
 *
 * ARCHITECTURE UPDATE:
 * - Uses ChildEventListener instead of ValueEventListener
 *   → Downloads only changed items instead of ALL items on every change
 *   → Reduces bandwidth from ~125 GB/month to ~250 MB/month (at 5000 beneficiaries)
 * - Queue is now the single source of truth (attendance merged in)
 * - loginTime/consumptionTime stored as formatted strings for Sheets export
 *
 * Firebase path: /queues/{branchId}/{date}/items/{fullCode}
 */
@Singleton
class QueueRepositoryImpl @Inject constructor(
    private val queueDao: QueueDao,
    private val beneficiariesDao: BeneficiariesListDao,
    private val firebaseDatabase: FirebaseDatabase
) : QueueRepository {

    companion object {
        private const val TAG = "QueueRepository"
        private const val QUEUES_REF = "queues"
        private const val ITEMS_REF = "items"
        private const val STATS_REF = "stats"
    }

    // ==================== IN-MEMORY CACHE ====================
    // ConcurrentHashMap keyed by fullCode for efficient add/update/remove
    private val _cacheMap = ConcurrentHashMap<String, QueueEntity>()
    private val _queueCache = MutableStateFlow<List<QueueEntity>>(emptyList())

    private fun updateCacheFlow() {
        _queueCache.value = _cacheMap.values.toList()
    }

    // ==================== LISTENER STATE ====================

    private var currentChildListener: ChildEventListener? = null
    private var currentListenerRef: DatabaseReference? = null
    private var currentBranchId: String? = null
    private var currentDate: String? = null
    private var isInitialLoadComplete = false
    private var isCachePreloaded = false

    private val syncScope = CoroutineScope(Dispatchers.IO)
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.ENGLISH)

    // ==================== FIREBASE REFERENCES ====================

    private fun getQueueRef(branchId: String, date: String): DatabaseReference {
        return firebaseDatabase.reference
            .child(QUEUES_REF)
            .child(branchId)
            .child(date)
            .child(ITEMS_REF)
    }

    private fun getQueueItemRef(branchId: String, date: String, fullCode: String): DatabaseReference {
        return getQueueRef(branchId, date).child(fullCode.uppercase())
    }

    private fun getStatsRef(branchId: String, date: String): DatabaseReference {
        return firebaseDatabase.reference
            .child(QUEUES_REF)
            .child(branchId)
            .child(date)
            .child(STATS_REF)
    }

    // ==================== QUEUE LISTENER (ChildEventListener) ====================

    /**
     * Start listening to queue changes using ChildEventListener.
     *
     * BANDWIDTH FIX:
     * - OLD (ValueEventListener): Every change downloads ALL 5000 items = 2.5 MB per change
     * - NEW (ChildEventListener): Only downloads the 1 changed item = 0.5 KB per change
     *
     * On first connect, Firebase fires onChildAdded for each existing item (initial load).
     * After that, only changed/added/removed items trigger callbacks.
     */
    override fun startQueueListener(branchId: String, date: String) {
        // Don't restart if already listening to same branch+date
        if (currentBranchId == branchId && currentDate == date && currentChildListener != null) {
            Log.d(TAG, "Already listening to $branchId/$date")
            return
        }

        stopQueueListener()
        currentBranchId = branchId
        currentDate = date
        isInitialLoadComplete = false

        // Clear cache for new listener
        _cacheMap.clear()
        updateCacheFlow()

        Log.d(TAG, "🚀 Starting queue listener for branch=$branchId, date=$date")

        // Preload from Room (covers offline startup before Firebase responds)
        if (!isCachePreloaded) {
            syncScope.launch {
                try {
                    val roomItems = queueDao.getQueueByDate(date)
                    if (!roomItems.isNullOrEmpty() && _cacheMap.isEmpty()) {
                        Log.d(TAG, "📦 Preloading ${roomItems.size} queue items from Room (offline fallback)")
                        for (item in roomItems) {
                            val key = item.fullCode?.uppercase() ?: continue
                            _cacheMap.putIfAbsent(key, item)
                        }
                        updateCacheFlow()
                    }
                    isCachePreloaded = true
                } catch (e: Exception) {
                    Log.e(TAG, "Error preloading cache from Room", e)
                }
            }
        }

        val ref = getQueueRef(branchId, date)

        // ChildEventListener handles real-time changes AFTER initial bulk-load
        val listener = object : ChildEventListener {

            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val model = snapshot.getValue(QueueFirebaseModel::class.java) ?: return
                val entity = model.toEntity()
                val key = snapshot.key?.uppercase() ?: return

                _cacheMap[key] = entity
                updateCacheFlow()

                // Batch insert to Room (debounced during initial load)
                syncScope.launch {
                    try {
                        queueDao.insert(entity.copy(
                            id = queueDao.findByFullCodeAndDate(key, date)?.id ?: 0
                        ))
                    } catch (e: Exception) {
                        Log.e(TAG, "Error inserting queue item $key", e)
                    }
                }
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                val model = snapshot.getValue(QueueFirebaseModel::class.java) ?: return
                val entity = model.toEntity()
                val key = snapshot.key?.uppercase() ?: return

                _cacheMap[key] = entity
                updateCacheFlow()

                syncScope.launch {
                    try {
                        val existingId = queueDao.findByFullCodeAndDate(key, date)?.id ?: 0
                        queueDao.insert(entity.copy(id = existingId))
                    } catch (e: Exception) {
                        Log.e(TAG, "Error updating queue item $key", e)
                    }
                }

                Log.d(TAG, "📝 Queue item changed: $key → ${entity.status}")
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                val key = snapshot.key?.uppercase() ?: return
                _cacheMap.remove(key)
                updateCacheFlow()

                syncScope.launch {
                    try {
                        queueDao.deleteByFullCodeAndDate(key, date)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error removing queue item $key", e)
                    }
                }

                Log.d(TAG, "🗑️ Queue item removed: $key")
            }

            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {
                // Not used for queue ordering (we use queueNumber field)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Queue listener cancelled", error.toException())
            }
        }

        ref.addChildEventListener(listener)
        currentChildListener = listener
        currentListenerRef = ref

        Log.d(TAG, "✅ ChildEventListener started for $branchId/$date")
    }

    override fun stopQueueListener() {
        currentChildListener?.let { listener ->
            currentListenerRef?.removeEventListener(listener)
            Log.d(TAG, "🛑 ChildEventListener stopped")
        }
        currentChildListener = null
        currentListenerRef = null
        currentBranchId = null
        currentDate = null
    }

    /**
     * Bulk-load ALL queue items from Firebase in one shot using get().await().
     * This is a suspend function that blocks until all data is loaded into cache + Room.
     * Call this on startup BEFORE reading stats so the Home screen shows accurate numbers.
     *
     * Returns the number of items loaded.
     */
    override suspend fun bulkLoadFromFirebase(branchId: String, date: String): Int {
        return try {
            val snapshot = getQueueRef(branchId, date).get().await()
            val count = snapshot.childrenCount.toInt()
            Log.d(TAG, "📦 Bulk-loading $count queue items from Firebase (suspend)")

            val entitiesToInsert = mutableListOf<QueueEntity>()
            for (child in snapshot.children) {
                val model = child.getValue(QueueFirebaseModel::class.java) ?: continue
                val entity = model.toEntity()
                val key = child.key?.uppercase() ?: continue
                _cacheMap[key] = entity
                entitiesToInsert.add(entity)
            }

            updateCacheFlow()
            isInitialLoadComplete = true

            // Batch-insert to Room (awaited, not fire-and-forget)
            if (entitiesToInsert.isNotEmpty()) {
                queueDao.insertAll(entitiesToInsert)
                Log.d(TAG, "💾 Bulk-inserted ${entitiesToInsert.size} items to Room")
            }

            Log.d(TAG, "✅ Bulk-load complete: ${_cacheMap.size} items in cache + Room")

            // Seed the enhanced /stats node with new-format fields (totalLoginMembers, etc.)
            // This ensures the stats node is up-to-date immediately after bulk load,
            // so observeRealtimeStats() gets correct data without relying on fallback logic.
            if (_cacheMap.isNotEmpty()) {
                updateQueueStats(branchId, date)
                Log.d(TAG, "📊 Seeded /stats node with enhanced format after bulk-load")
            }

            count
        } catch (e: Exception) {
            Log.e(TAG, "Error during bulk-load from Firebase", e)
            0
        }
    }

    // ==================== ADD TO QUEUE (LOGIN) ====================

    override suspend fun addToQueue(
        beneficiary: BeneficiaryEntity,
        trackingInfo: StaffTrackingInfo?
    ): Result<QueueEntity> {
        return try {
            val date = todayDate()
            val branchId = trackingInfo?.branchId ?: currentBranchId ?: "default"

            val fullCode = beneficiary.fullCode
            if (fullCode.isNullOrEmpty()) {
                return Result.failure(IllegalArgumentException("Beneficiary has no fullCode"))
            }

            val existingItem = getQueueItemRef(branchId, date, fullCode).get().await()
            if (existingItem.exists()) {
                Log.d(TAG, "User $fullCode already in queue")
                val existingModel = existingItem.getValue(QueueFirebaseModel::class.java)
                return Result.success(existingModel?.toEntity()
                    ?: throw Exception("Failed to parse queue item"))
            }

            val queueNumber = getNextQueueNumber(branchId, date)
            val isHomeBranch = beneficiary.branchId == null || beneficiary.branchId == branchId
            val now = System.currentTimeMillis()

            val queueEntity = QueueEntity(
                todayDate = date,
                odooId = beneficiary.odooId,
                fullCode = fullCode.uppercase(),
                userName = beneficiary.name ?: "Unknown",
                mealCount = beneficiary.count,
                queueNumber = queueNumber,
                status = QueueStatus.WAITING,
                addedAt = now,
                loginTime = timeFormat.format(Date(now)),
                addedByStaffId = trackingInfo?.staffId,
                addedByStaffName = trackingInfo?.staffName,
                branchId = branchId,
                branchName = trackingInfo?.branchName,
                userHomeBranchId = beneficiary.branchId,
                userHomeBranchName = beneficiary.branchName,
                isHomeBranch = isHomeBranch
            )

            val firebaseModel = QueueFirebaseModel.fromEntity(queueEntity)
            getQueueItemRef(branchId, date, fullCode)
                .setValue(firebaseModel)
                .await()

            updateQueueStats(branchId, date)

            Log.d(TAG, "✅ Added $fullCode to queue at position $queueNumber")
            Result.success(queueEntity)

        } catch (e: Exception) {
            Log.e(TAG, "Error adding to queue", e)
            Result.failure(e)
        }
    }

    // ==================== MARK AS SERVED (CONSUME) ====================

    // ==================== SOFT LOCK (CLAIM) ====================

    // ==================== MARK AS SERVED ====================

    override suspend fun markAsServed(
        fullCode: String,
        trackingInfo: StaffTrackingInfo?
    ): Result<Unit> {
        return try {
            val date = todayDate()
            val branchId = trackingInfo?.branchId ?: currentBranchId ?: "default"
            val now = System.currentTimeMillis()

            // Determine if consumption is at home branch
            val existingItem = _cacheMap[fullCode.uppercase()]
            val isHomeForConsumption = existingItem?.let {
                it.userHomeBranchId.isNullOrBlank() || it.userHomeBranchId == branchId
            }

            Log.d(TAG, "Marking $fullCode as served")

            val updates = mapOf<String, Any?>(
                "status" to QueueStatus.SERVED.name,
                "servedAt" to now,
                "consumptionTime" to timeFormat.format(Date(now)),
                "servedByStaffId" to trackingInfo?.staffId,
                "servedByStaffName" to trackingInfo?.staffName,
                "isHomeForConsumption" to isHomeForConsumption
            )

            getQueueItemRef(branchId, date, fullCode)
                .updateChildren(updates)
                .await()

            updateQueueStats(branchId, date)

            Log.d(TAG, "✅ User $fullCode marked as served")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "Error marking as served", e)
            Result.failure(e)
        }
    }

    override suspend fun markAsServedByOdooId(
        odooId: Int,
        trackingInfo: StaffTrackingInfo?
    ): Result<Unit> {
        val beneficiary = beneficiariesDao.findByOdooId(odooId)
        val fullCode = beneficiary?.fullCode

        return if (!fullCode.isNullOrEmpty()) {
            markAsServed(fullCode, trackingInfo)
        } else {
            Log.e(TAG, "Cannot mark as served: user $odooId has no fullCode")
            Result.failure(IllegalArgumentException("User has no fullCode"))
        }
    }

    // ==================== MARK AS ABSENT ====================

    override suspend fun markAsAbsent(
        fullCode: String,
        trackingInfo: StaffTrackingInfo?
    ): Result<Unit> {
        return try {
            val date = todayDate()
            val branchId = trackingInfo?.branchId ?: currentBranchId ?: "default"

            Log.d(TAG, "Marking $fullCode as absent")

            val updates = mapOf<String, Any?>(
                "status" to QueueStatus.ABSENT.name,
                "markedAbsentAt" to System.currentTimeMillis(),
                "markedAbsentByStaffId" to trackingInfo?.staffId,
                "markedAbsentByStaffName" to trackingInfo?.staffName
            )

            getQueueItemRef(branchId, date, fullCode)
                .updateChildren(updates)
                .await()

            updateQueueStats(branchId, date)

            Log.d(TAG, "User $fullCode marked as absent")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "Error marking as absent", e)
            Result.failure(e)
        }
    }

    override suspend fun markAsAbsentByOdooId(
        odooId: Int,
        trackingInfo: StaffTrackingInfo?
    ): Result<Unit> {
        val beneficiary = beneficiariesDao.findByOdooId(odooId)
        val fullCode = beneficiary?.fullCode

        return if (!fullCode.isNullOrEmpty()) {
            markAsAbsent(fullCode, trackingInfo)
        } else {
            Log.e(TAG, "Cannot mark as absent: user $odooId has no fullCode")
            Result.failure(IllegalArgumentException("User has no fullCode"))
        }
    }

    // ==================== RETURN TO QUEUE ====================

    override suspend fun returnToQueue(fullCode: String): Result<Unit> {
        return try {
            val date = todayDate()
            val branchId = currentBranchId ?: "default"

            Log.d(TAG, "Returning $fullCode to queue")

            val updates = mapOf<String, Any?>(
                "status" to QueueStatus.WAITING.name,
                "markedAbsentAt" to null,
                "markedAbsentByStaffId" to null,
                "markedAbsentByStaffName" to null
            )

            getQueueItemRef(branchId, date, fullCode)
                .updateChildren(updates)
                .await()

            updateQueueStats(branchId, date)

            Log.d(TAG, "User $fullCode returned to queue")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "Error returning to queue", e)
            Result.failure(e)
        }
    }

    override suspend fun returnToQueueByOdooId(odooId: Int): Result<Unit> {
        val beneficiary = beneficiariesDao.findByOdooId(odooId)
        val fullCode = beneficiary?.fullCode

        return if (!fullCode.isNullOrEmpty()) {
            returnToQueue(fullCode)
        } else {
            Log.e(TAG, "Cannot return to queue: user $odooId has no fullCode")
            Result.failure(IllegalArgumentException("User has no fullCode"))
        }
    }

    // ==================== STATUS CHECKS (from local cache — NO Firebase reads) ====================

    /**
     * Check if user has logged in today.
     * Uses in-memory cache first, falls back to Room if cache not yet loaded.
     * FIX: Previously only checked cache which was empty until Firebase loaded all items.
     */
    override fun hasUserLoggedInToday(fullCode: String): Boolean {
        val inCache = _cacheMap.containsKey(fullCode.uppercase())
        if (inCache) return true
        // Fallback to Room DB (persisted from previous listener session)
        val date = currentDate ?: todayDate()
        return try {
            queueDao.findByFullCodeAndDateSync(fullCode.uppercase(), date) != null
        } catch (e: Exception) {
            Log.e(TAG, "Error checking login from Room for $fullCode", e)
            false
        }
    }

    /**
     * Check if user has consumed today.
     * Uses in-memory cache first, falls back to Room if cache not yet loaded.
     * FIX: Previously only checked cache which could differ across devices.
     */
    override fun hasUserConsumedToday(fullCode: String): Boolean {
        val item = _cacheMap[fullCode.uppercase()]
        if (item != null) return item.status == QueueStatus.SERVED
        // Fallback to Room DB
        val date = currentDate ?: todayDate()
        return try {
            val roomItem = queueDao.findByFullCodeAndDateSync(fullCode.uppercase(), date)
            roomItem?.status == QueueStatus.SERVED
        } catch (e: Exception) {
            Log.e(TAG, "Error checking consumption from Room for $fullCode", e)
            false
        }
    }

    override fun getAllQueueItemsFromCache(): List<QueueEntity> {
        return _cacheMap.values.toList()
    }

    // ==================== IS IN QUEUE ====================

    override suspend fun isInQueue(fullCode: String, branchId: String): Boolean {
        // Check cache first (instant, no Firebase read)
        val cached = _cacheMap[fullCode.uppercase()]
        if (cached != null) return cached.status != QueueStatus.SERVED

        // Fallback to Firebase if cache might not have it
        return try {
            val date = todayDate()
            val snapshot = getQueueItemRef(branchId, date, fullCode).get().await()
            if (!snapshot.exists()) return false
            val model = snapshot.getValue(QueueFirebaseModel::class.java)
            model?.status != QueueStatus.SERVED.name
        } catch (e: Exception) {
            Log.e(TAG, "Error checking if in queue", e)
            false
        }
    }

    override suspend fun isInQueueByOdooId(odooId: Int, branchId: String): Boolean {
        val beneficiary = beneficiariesDao.findByOdooId(odooId)
        val fullCode = beneficiary?.fullCode

        return if (!fullCode.isNullOrEmpty()) {
            isInQueue(fullCode, branchId)
        } else {
            false
        }
    }

    // ==================== GET QUEUE STATUS ====================

    override suspend fun getUserQueueStatus(fullCode: String): QueueEntity? {
        // Check cache first
        val cached = _cacheMap[fullCode.uppercase()]
        if (cached != null) return cached

        // Fallback to Firebase
        return try {
            val date = todayDate()
            val branchId = currentBranchId ?: "default"
            val snapshot = getQueueItemRef(branchId, date, fullCode).get().await()
            if (!snapshot.exists()) return null
            snapshot.getValue(QueueFirebaseModel::class.java)?.toEntity()
        } catch (e: Exception) {
            Log.e(TAG, "Error getting queue status", e)
            null
        }
    }

    override suspend fun getUserQueueStatusByOdooId(odooId: Int): QueueEntity? {
        val beneficiary = beneficiariesDao.findByOdooId(odooId)
        val fullCode = beneficiary?.fullCode

        return if (!fullCode.isNullOrEmpty()) {
            getUserQueueStatus(fullCode)
        } else {
            queueDao.findByUserId(odooId)
        }
    }

    // ==================== FLOW QUERIES ====================

    override fun getWaitingQueueFlow(branchId: String): Flow<List<QueueEntity>> {
        return _queueCache.map { items ->
            items.filter { it.status == QueueStatus.WAITING }
                .sortedBy { it.queueNumber }
        }
    }

    override fun getServedListFlow(branchId: String): Flow<List<QueueEntity>> {
        return _queueCache.map { items ->
            items.filter { it.status == QueueStatus.SERVED }
                .sortedByDescending { it.servedAt }
        }
    }

    override fun getAbsentListFlow(branchId: String): Flow<List<QueueEntity>> {
        return _queueCache.map { items ->
            items.filter { it.status == QueueStatus.ABSENT }
                .sortedByDescending { it.markedAbsentAt }
        }
    }

    override fun getQueueStatsFlow(branchId: String): Flow<QueueStats> {
        return _queueCache.map { items ->
            QueueStats(
                totalWaiting = items.count { it.status == QueueStatus.WAITING },
                totalServed = items.count { it.status == QueueStatus.SERVED },
                totalAbsent = items.count { it.status == QueueStatus.ABSENT },
                nextInQueue = items.filter { it.status == QueueStatus.WAITING }
                    .minByOrNull { it.queueNumber }
            )
        }
    }

    override fun getNextInQueueFlow(branchId: String): Flow<QueueEntity?> {
        return _queueCache.map { items ->
            items.filter { it.status == QueueStatus.WAITING }
                .minByOrNull { it.queueNumber }
        }
    }

    // ==================== SHEETS SYNC TRACKING ====================

    override suspend fun markAsSyncedToSheets(fullCode: String): Result<Unit> {
        return try {
            val date = todayDate()
            val branchId = currentBranchId ?: "default"

            // Update Firebase
            getQueueItemRef(branchId, date, fullCode)
                .child("syncedToSheets")
                .setValue(true)
                .await()

            // Update cache
            _cacheMap[fullCode.uppercase()]?.let { existing ->
                _cacheMap[fullCode.uppercase()] = existing.copy(syncedToSheets = true)
                updateCacheFlow()
            }

            // Update Room directly (don't wait for Firebase listener)
            try {
                queueDao.markAsSyncedToSheets(fullCode, date)
            } catch (e: Exception) {
                Log.w(TAG, "Could not update Room syncedToSheets for $fullCode", e)
            }

            Log.d(TAG, "✅ Marked $fullCode as synced to Sheets")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error marking $fullCode as synced to Sheets", e)
            Result.failure(e)
        }
    }

    // ==================== ONE-TIME QUERIES ====================

    override suspend fun getWaitingQueue(branchId: String): List<QueueEntity> {
        return _queueCache.value.filter { it.status == QueueStatus.WAITING }
            .sortedBy { it.queueNumber }
    }

    override suspend fun getServedList(branchId: String): List<QueueEntity> {
        return _queueCache.value.filter { it.status == QueueStatus.SERVED }
            .sortedByDescending { it.servedAt }
    }

    override suspend fun getAbsentList(branchId: String): List<QueueEntity> {
        return _queueCache.value.filter { it.status == QueueStatus.ABSENT }
    }

    override suspend fun getQueueStats(branchId: String): QueueStats {
        val items = _queueCache.value
        return QueueStats(
            totalWaiting = items.count { it.status == QueueStatus.WAITING },
            totalServed = items.count { it.status == QueueStatus.SERVED },
            totalAbsent = items.count { it.status == QueueStatus.ABSENT },
            nextInQueue = items.filter { it.status == QueueStatus.WAITING }
                .minByOrNull { it.queueNumber }
        )
    }

    override suspend fun getNextInQueue(branchId: String): QueueEntity? {
        return _queueCache.value.filter { it.status == QueueStatus.WAITING }
            .minByOrNull { it.queueNumber }
    }

    // ==================== HELPER METHODS ====================

    private suspend fun getNextQueueNumber(branchId: String, date: String): Int {
        return try {
            val snapshot = getQueueRef(branchId, date).get().await()
            var maxNumber = 0
            snapshot.children.forEach { child ->
                val model = child.getValue(QueueFirebaseModel::class.java)
                if (model != null && model.queueNumber > maxNumber) {
                    maxNumber = model.queueNumber
                }
            }
            maxNumber + 1
        } catch (e: Exception) {
            Log.e(TAG, "Error getting next queue number", e)
            1
        }
    }

    private suspend fun updateQueueStats(branchId: String, date: String) {
        try {
            // Use in-memory cache instead of Firebase read
            val items = _cacheMap.values
            val waiting = items.count { it.status == QueueStatus.WAITING }
            val served = items.count { it.status == QueueStatus.SERVED }
            val absent = items.count { it.status == QueueStatus.ABSENT }

            // Compute meal totals
            val loginItems = items.filter { it.status != QueueStatus.ABSENT }
            val servedItems = items.filter { it.status == QueueStatus.SERVED }
            val totalLoginMeals = loginItems.sumOf { it.mealCount }
            val totalServedMeals = servedItems.sumOf { it.mealCount }

            // Compute prefix-based breakdowns for branch-filtered stats
            val prefixMap = mutableMapOf<String, MutableMap<String, Int>>()
            for (item in items) {
                val code = item.fullCode ?: continue
                // Extract prefix: letters + 2-digit year (e.g., "DMQ26" from "DMQ261181")
                val prefix = code.takeWhile { it.isLetter() } +
                        code.dropWhile { it.isLetter() }.take(2)
                if (prefix.length < 3) continue // Skip invalid codes

                val bucket = prefixMap.getOrPut(prefix) {
                    mutableMapOf(
                        "loginCount" to 0, "loginMeals" to 0,
                        "servedCount" to 0, "servedMeals" to 0
                    )
                }
                if (item.status != QueueStatus.ABSENT) {
                    bucket["loginCount"] = (bucket["loginCount"] ?: 0) + 1
                    bucket["loginMeals"] = (bucket["loginMeals"] ?: 0) + item.mealCount
                }
                if (item.status == QueueStatus.SERVED) {
                    bucket["servedCount"] = (bucket["servedCount"] ?: 0) + 1
                    bucket["servedMeals"] = (bucket["servedMeals"] ?: 0) + item.mealCount
                }
            }

            val statsData = mutableMapOf<String, Any>(
                "totalWaiting" to waiting,
                "totalServed" to served,
                "totalAbsent" to absent,
                "totalLoginMembers" to loginItems.size,
                "totalLoginMeals" to totalLoginMeals,
                "totalServedMembers" to servedItems.size,
                "totalServedMeals" to totalServedMeals,
                "lastUpdated" to System.currentTimeMillis()
            )

            // Add prefix breakdowns
            if (prefixMap.isNotEmpty()) {
                statsData["byPrefix"] = prefixMap
            }

            getStatsRef(branchId, date).setValue(statsData)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating queue stats", e)
        }
    }

    // ==================== REAL-TIME STATS LISTENER ====================

    override fun observeRealtimeStats(branchId: String, date: String): Flow<RealtimeQueueStats> = callbackFlow {
        val statsRef = getStatsRef(branchId, date)

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    val totalWaiting = snapshot.child("totalWaiting").getValue(Int::class.java) ?: 0
                    val totalServed = snapshot.child("totalServed").getValue(Int::class.java) ?: 0
                    val totalAbsent = snapshot.child("totalAbsent").getValue(Int::class.java) ?: 0
                    var totalLoginMembers = snapshot.child("totalLoginMembers").getValue(Int::class.java) ?: 0
                    var totalLoginMeals = snapshot.child("totalLoginMeals").getValue(Int::class.java) ?: 0
                    var totalServedMembers = snapshot.child("totalServedMembers").getValue(Int::class.java) ?: 0
                    var totalServedMeals = snapshot.child("totalServedMeals").getValue(Int::class.java) ?: 0
                    val lastUpdated = snapshot.child("lastUpdated").getValue(Long::class.java) ?: 0

                    // Fallback for old-format /stats nodes (before enhanced updateQueueStats):
                    // Old format only had totalWaiting/totalServed/totalAbsent.
                    // Login members = waiting + served (all non-absent items).
                    val hasItems = totalWaiting + totalServed > 0
                    if (totalLoginMembers == 0 && hasItems) {
                        totalLoginMembers = totalWaiting + totalServed
                        totalServedMembers = totalServed
                        Log.d(TAG, "📊 Old-format stats detected, fallback: login=$totalLoginMembers, served=$totalServedMembers")
                    }

                    // Parse prefix breakdowns
                    val prefixMap = mutableMapOf<String, PrefixStats>()
                    val byPrefixSnapshot = snapshot.child("byPrefix")
                    for (prefixChild in byPrefixSnapshot.children) {
                        val key = prefixChild.key ?: continue
                        prefixMap[key] = PrefixStats(
                            loginCount = prefixChild.child("loginCount").getValue(Int::class.java) ?: 0,
                            loginMeals = prefixChild.child("loginMeals").getValue(Int::class.java) ?: 0,
                            servedCount = prefixChild.child("servedCount").getValue(Int::class.java) ?: 0,
                            servedMeals = prefixChild.child("servedMeals").getValue(Int::class.java) ?: 0
                        )
                    }

                    trySend(RealtimeQueueStats(
                        totalWaiting = totalWaiting,
                        totalServed = totalServed,
                        totalAbsent = totalAbsent,
                        totalLoginMembers = totalLoginMembers,
                        totalLoginMeals = totalLoginMeals,
                        totalServedMembers = totalServedMembers,
                        totalServedMeals = totalServedMeals,
                        lastUpdated = lastUpdated,
                        byPrefix = prefixMap
                    ))
                } catch (e: Exception) {
                    Log.e(TAG, "Error parsing realtime stats", e)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Realtime stats listener cancelled: ${error.message}")
            }
        }

        Log.d(TAG, "📊 Starting realtime stats listener: $branchId/$date/stats")
        statsRef.addValueEventListener(listener)

        awaitClose {
            Log.d(TAG, "📊 Removing realtime stats listener: $branchId/$date/stats")
            statsRef.removeEventListener(listener)
        }
    }
}
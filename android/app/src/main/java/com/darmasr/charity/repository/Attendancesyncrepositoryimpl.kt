package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.QueueDao
import com.darmasr.charity.data.repository.AttendanceSyncRecord
import com.darmasr.charity.data.repository.AttendanceSyncRepository
import com.darmasr.charity.data.repository.GroupMemberForConsumption
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.data.repository.UserAttendanceStatus
import com.darmasr.charity.model.AttendanceEntity
import com.darmasr.charity.model.AttendanceRecordModel
import com.darmasr.charity.model.ConsumeUserResponse
import com.darmasr.charity.model.GetTodayStatsResponse
import com.darmasr.charity.model.GroupConsumptionResponse
import com.darmasr.charity.model.LoginUserResponse
import com.darmasr.charity.model.requests.AddAttendacneRequest
import com.darmasr.charity.model.requests.GroupConsumptionRequest
import com.darmasr.charity.model.requests.GroupMemberConsumption
import com.darmasr.charity.util.time
import com.darmasr.charity.util.todayDate
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/**
 * SIMPLIFIED AttendanceSyncRepositoryImpl
 *
 * DataSourceMode REMOVED — always uses:
 * 1. Queue table first (real-time via ChildEventListener from Firebase RTDB)
 * 2. Attendance log table (local records from this device)
 * 3. Firebase RTDB /attendance/{date}/{fullCode} (fallback, rarely needed)
 * 4. Sheets API only for login/consume/export operations
 */
class AttendanceSyncRepositoryImpl @Inject constructor(
    private val remoteDataSource: RemoteDataSource,
    private val beneficiariesDao: BeneficiariesListDao,
    private val attendanceLogDao: AttendanceLogDao,
    private val firebaseDatabase: FirebaseDatabase,
    private val queueDao: QueueDao
) : AttendanceSyncRepository {

    companion object {
        private const val TAG = "AttendanceSyncRepo"
    }

    private val syncScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // ==================== Status Check: Queue → Room → Firebase ====================

    /**
     * Check user status — real-time from queue table.
     *
     * Priority:
     * 1. Queue table (REAL-TIME via ChildEventListener, <10ms) — synced across all devices
     * 2. Attendance log (local, <10ms) — this device's own records
     * 3. Firebase RTDB /attendance/ (fallback, ~200ms) — rarely needed
     */
    override suspend fun checkUserStatusByFullCode(fullCode: String): UserAttendanceStatus {
        val startTime = System.currentTimeMillis()

        try {
            Log.d(TAG, "🔍 Checking status for $fullCode...")
            val today = com.darmasr.charity.util.todayDate()

            // STEP 1: Check Queue table (REAL-TIME from ChildEventListener)
            val queueItem = queueDao.findByFullCodeAndDate(fullCode.uppercase(), today)
            if (queueItem != null) {
                val elapsed = System.currentTimeMillis() - startTime
                val hasLogged = !queueItem.loginTime.isNullOrBlank()
                val hasConsumed = !queueItem.consumptionTime.isNullOrBlank()
                Log.d(TAG, "⚡ Found in Queue in ${elapsed}ms: logged=$hasLogged, consumed=$hasConsumed")

                return UserAttendanceStatus(
                    hasLoggedIn = hasLogged,
                    hasConsumed = hasConsumed,
                    loginTime = queueItem.loginTime,
                    consumptionTime = queueItem.consumptionTime,
                    mealsConsumed = queueItem.mealCount,
                    loggedByStaffId = queueItem.addedByStaffId,
                    loggedByStaffName = queueItem.addedByStaffName,
                    consumedByStaffId = queueItem.servedByStaffId,
                    consumedByStaffName = queueItem.servedByStaffName,
                    fullCode = fullCode
                )
            }

            // STEP 2: Check Attendance Log (local records from this device)
            val localRecord = attendanceLogDao.findByFullCode(fullCode.uppercase())
            if (localRecord != null) {
                val elapsed = System.currentTimeMillis() - startTime
                Log.d(TAG, "✅ Found in AttendanceLog in ${elapsed}ms: logged=${localRecord.loginTime != null}, consumed=${localRecord.consumptionTime != null}")

                return UserAttendanceStatus(
                    hasLoggedIn = !localRecord.loginTime.isNullOrBlank(),
                    hasConsumed = !localRecord.consumptionTime.isNullOrBlank(),
                    loginTime = localRecord.loginTime,
                    consumptionTime = localRecord.consumptionTime,
                    mealsConsumed = localRecord.count,
                    loggedByStaffId = localRecord.loggedByStaffId,
                    loggedByStaffName = localRecord.loggedByStaffName,
                    loggedAtBranchId = localRecord.loggedAtBranchId,
                    loggedAtBranchName = localRecord.loggedAtBranchName,
                    consumedByStaffId = localRecord.consumedByStaffId,
                    consumedByStaffName = localRecord.consumedByStaffName,
                    consumedAtBranchId = localRecord.consumedAtBranchId,
                    consumedAtBranchName = localRecord.consumedAtBranchName,
                    fullCode = fullCode
                )
            }

            // STEP 3: Firebase RTDB fallback (rarely needed — only if queue missed it)
            Log.d(TAG, "📡 Not in Queue or AttendanceLog, checking Firebase...")
            return checkStatusFromFirebase(fullCode, startTime)

        } catch (e: Exception) {
            Log.e(TAG, "Error checking status for $fullCode", e)
            return UserAttendanceStatus(hasLoggedIn = false, hasConsumed = false, error = e.message)
        }
    }

    /**
     * Check status from Firebase (FAST - ~200ms)
     */
    private suspend fun checkStatusFromFirebase(fullCode: String, startTime: Long): UserAttendanceStatus {
        return try {
            val today = todayDate()
            val firebaseKey = fullCode.uppercase()

            val snapshot = firebaseDatabase.reference
                .child("attendance")
                .child(today)
                .child(firebaseKey)
                .get()
                .await()

            val elapsed = System.currentTimeMillis() - startTime

            if (!snapshot.exists()) {
                Log.d(TAG, "⚡ Firebase check in ${elapsed}ms: not found")
                return UserAttendanceStatus(hasLoggedIn = false, hasConsumed = false, fullCode = fullCode)
            }

            val loginTime = snapshot.child("loginTime").getValue(String::class.java)
            val consumptionTime = snapshot.child("consumptionTime").getValue(String::class.java)
            val mealCount = snapshot.child("mealCount").getValue(Int::class.java) ?: 0

            Log.d(TAG, "⚡ Firebase check in ${elapsed}ms: logged=${!loginTime.isNullOrEmpty()}, consumed=${!consumptionTime.isNullOrEmpty()}")

            // Restore to Room DB for future instant access
            if (!loginTime.isNullOrEmpty()) {
                restoreToRoomFromFirebase(fullCode, snapshot)
            }

            UserAttendanceStatus(
                hasLoggedIn = !loginTime.isNullOrEmpty(),
                hasConsumed = !consumptionTime.isNullOrEmpty(),
                loginTime = loginTime,
                consumptionTime = consumptionTime,
                mealsConsumed = mealCount,
                loggedByStaffId = snapshot.child("loggedByStaffId").getValue(String::class.java),
                loggedByStaffName = snapshot.child("loggedByStaffName").getValue(String::class.java),
                loggedAtBranchId = snapshot.child("loggedAtBranchId").getValue(String::class.java),
                loggedAtBranchName = snapshot.child("loggedAtBranchName").getValue(String::class.java),
                consumedByStaffId = snapshot.child("consumedByStaffId").getValue(String::class.java),
                consumedByStaffName = snapshot.child("consumedByStaffName").getValue(String::class.java),
                consumedAtBranchId = snapshot.child("consumedAtBranchId").getValue(String::class.java),
                consumedAtBranchName = snapshot.child("consumedAtBranchName").getValue(String::class.java),
                fullCode = fullCode
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error checking Firebase for $fullCode", e)
            UserAttendanceStatus(hasLoggedIn = false, hasConsumed = false, error = e.message)
        }
    }

    /**
     * Check status from Sheets API (SLOW - 3-5 seconds)
     * Only used when Sheets is the primary data source
     */
    private suspend fun checkStatusFromSheets(fullCode: String, startTime: Long): UserAttendanceStatus {
        return try {
            val response = remoteDataSource.checkUserStatusByFullCode(fullCode)
            val elapsed = System.currentTimeMillis() - startTime

            Log.d(TAG, "🐢 Sheets check in ${elapsed}ms: logged=${response.hasLoggedIn}, consumed=${response.hasConsumed}")

            // Restore to Room DB for future instant access
            if (response.hasLoggedIn || response.hasConsumed) {
                val numericId = fullCode.filter { it.isDigit() }.toIntOrNull()
                if (numericId != null) {
                    restoreUserToLocalDbByFullCode(numericId, fullCode, response)
                }
            }

            UserAttendanceStatus(
                hasLoggedIn = response.hasLoggedIn,
                hasConsumed = response.hasConsumed,
                loginTime = response.loginTime,
                consumptionTime = response.consumptionTime,
                mealsConsumed = response.mealsConsumed,
                error = response.error,
                loggedByStaffId = response.loggedByStaffId,
                loggedByStaffName = response.loggedByStaffName,
                loggedAtBranchId = response.loggedAtBranchId,
                loggedAtBranchName = response.loggedAtBranchName,
                consumedByStaffId = response.consumedByStaffId,
                consumedByStaffName = response.consumedByStaffName,
                consumedAtBranchId = response.consumedAtBranchId,
                consumedAtBranchName = response.consumedAtBranchName,
                fullCode = response.fullCode ?: fullCode
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error checking Sheets for $fullCode", e)
            UserAttendanceStatus(hasLoggedIn = false, hasConsumed = false, error = e.message)
        }
    }

    /**
     * Restore Firebase record to Room DB for future instant access
     */
    private suspend fun restoreToRoomFromFirebase(fullCode: String, snapshot: com.google.firebase.database.DataSnapshot) {
        try {
            val existing = attendanceLogDao.findByFullCode(fullCode.uppercase())
            if (existing != null) return // Already exists

            val odooId = snapshot.child("odooId").getValue(Int::class.java) ?: 0
            val userName = snapshot.child("userName").getValue(String::class.java)
            val mealCount = snapshot.child("mealCount").getValue(Int::class.java) ?: 0
            val loginTime = snapshot.child("loginTime").getValue(String::class.java)
            val consumptionTime = snapshot.child("consumptionTime").getValue(String::class.java)

            val entity = AttendanceEntity(
                fullCode = fullCode.uppercase(),
                odooId = odooId,
                userName = userName,
                count = mealCount,
                loginTime = loginTime,
                consumptionTime = consumptionTime,
                loggedByStaffId = snapshot.child("loggedByStaffId").getValue(String::class.java),
                loggedByStaffName = snapshot.child("loggedByStaffName").getValue(String::class.java),
                loggedAtBranchId = snapshot.child("loggedAtBranchId").getValue(String::class.java),
                loggedAtBranchName = snapshot.child("loggedAtBranchName").getValue(String::class.java),
                consumedByStaffId = snapshot.child("consumedByStaffId").getValue(String::class.java),
                consumedByStaffName = snapshot.child("consumedByStaffName").getValue(String::class.java),
                consumedAtBranchId = snapshot.child("consumedAtBranchId").getValue(String::class.java),
                consumedAtBranchName = snapshot.child("consumedAtBranchName").getValue(String::class.java),
                userHomeBranchId = snapshot.child("userHomeBranchId").getValue(String::class.java),
                isHomeBranch = snapshot.child("isHomeBranch").getValue(Boolean::class.java) ?: true,
                isHomeForConsumption = snapshot.child("isHomeForConsumption").getValue(Boolean::class.java)
            )

            attendanceLogDao.insert(entity)
            Log.d(TAG, "✅ Restored $fullCode from Firebase to Room")
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring $fullCode to Room", e)
        }
    }

    // ==================== Login Methods ====================

    override suspend fun loginUserToSheets(
        userId: Int,
        userName: String,
        mealCount: Int,
        staffId: String?,
        staffName: String?,
        branchId: String?,
        branchName: String?,
        fullCode: String?
    ): LoginUserResponse {
        return try {
            Log.d(TAG, "Logging in user $userId (fullCode: $fullCode) to sheets...")
            val loginTime = time()

            val response = remoteDataSource.loginUser(
                userId = userId,
                userName = userName,
                mealCount = mealCount,
                loginTime = loginTime,
                staffId = staffId,
                staffName = staffName,
                branchId = branchId,
                branchName = branchName,
                fullCode = fullCode
            )

            Log.d(TAG, "Login response: success=${response.success}")
            response
        } catch (e: Exception) {
            Log.e(TAG, "Error logging in user $userId to sheets", e)
            LoginUserResponse(success = false, error = e.message ?: "Network error")
        }
    }

    override fun loginUserToSheetsAsync(
        userId: Int, userName: String, mealCount: Int,
        staffId: String?, staffName: String?, branchId: String?, branchName: String?, fullCode: String?
    ) {
        syncScope.launch {
            try {
                loginUserToSheets(userId, userName, mealCount, staffId, staffName, branchId, branchName, fullCode)
            } catch (e: Exception) {
                Log.e(TAG, "Async login failed for user $userId", e)
            }
        }
    }

    // ==================== Consume Methods ====================

    override suspend fun consumeUserToSheets(
        userId: Int, userName: String, mealCount: Int,
        collectedById: Int?, collectedByName: String?,
        staffId: String?, staffName: String?, branchId: String?, branchName: String?, fullCode: String?
    ): ConsumeUserResponse {
        return try {
            Log.d(TAG, "Consuming user $userId (fullCode: $fullCode) to sheets...")
            val consumptionTime = time()

            val response = remoteDataSource.consumeUser(
                userId = userId, userName = userName, mealCount = mealCount,
                consumptionTime = consumptionTime, collectedById = collectedById, collectedByName = collectedByName,
                staffId = staffId, staffName = staffName, branchId = branchId, branchName = branchName, fullCode = fullCode
            )

            Log.d(TAG, "Consume response: success=${response.success}")
            response
        } catch (e: Exception) {
            Log.e(TAG, "Error consuming user $userId to sheets", e)
            ConsumeUserResponse(success = false, error = e.message ?: "Network error")
        }
    }

    override fun consumeUserToSheetsAsync(
        userId: Int, userName: String, mealCount: Int, collectedById: Int?, collectedByName: String?,
        staffId: String?, staffName: String?, branchId: String?, branchName: String?, fullCode: String?
    ) {
        syncScope.launch {
            try {
                consumeUserToSheets(userId, userName, mealCount, collectedById, collectedByName, staffId, staffName, branchId, branchName, fullCode)
            } catch (e: Exception) {
                Log.e(TAG, "Async consume failed for user $userId", e)
            }
        }
    }

    // ==================== Group Consumption ====================

    override suspend fun syncGroupConsumption(
        collectorId: Int, collectorName: String, groupId: Int?, groupName: String?,
        members: List<GroupMemberForConsumption>,
        staffId: String?, staffName: String?, branchId: String?, branchName: String?, collectorFullCode: String?
    ): GroupConsumptionResponse {
        return try {
            Log.d(TAG, "Syncing group consumption: collector=$collectorId, members=${members.size}")

            val request = GroupConsumptionRequest(
                collectorId = collectorId,
                collectorName = collectorName,
                collectorFullCode = collectorFullCode,
                consumptionTime = time(),
                groupId = groupId,
                groupName = groupName,
                members = members.map { member ->
                    GroupMemberConsumption(
                        userId = member.userId,
                        userName = member.userName,
                        fullCode = member.fullCode,
                        mealCount = member.mealCount,
                        userHomeBranchId = member.userHomeBranchId
                    )
                },
                staffId = staffId,
                staffName = staffName,
                branchId = branchId,
                branchName = branchName
            )

            remoteDataSource.groupConsumption(request)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing group consumption", e)
            GroupConsumptionResponse(success = false, error = e.message ?: "Unknown error")
        }
    }

    override fun syncGroupConsumptionAsync(
        collectorId: Int, collectorName: String, groupId: Int?, groupName: String?,
        members: List<GroupMemberForConsumption>,
        staffId: String?, staffName: String?, branchId: String?, branchName: String?, collectorFullCode: String?
    ) {
        syncScope.launch {
            try {
                syncGroupConsumption(collectorId, collectorName, groupId, groupName, members, staffId, staffName, branchId, branchName, collectorFullCode)
            } catch (e: Exception) {
                Log.e(TAG, "Async group consumption failed", e)
            }
        }
    }

    // ==================== Fetch Methods ====================

    override suspend fun fetchTodayAttendanceFromSheets(): List<AttendanceRecordModel> {
        return try {
            Log.d(TAG, "Fetching today's attendance from sheets...")
            val today = todayDate()
            val response = remoteDataSource.getTodayAttendance(today)
            response.records ?: emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching attendance from sheets", e)
            emptyList()
        }
    }

    override suspend fun fetchTodayStatsFromSheets(): GetTodayStatsResponse {
        return try {
            Log.d(TAG, "Fetching today's stats from sheets...")
            remoteDataSource.getTodayStatsFromSheet()
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching stats from sheets", e)
            GetTodayStatsResponse(success = false, error = e.message)
        }
    }

    override suspend fun fetchBranchAttendanceFromSheets(branchId: String): List<AttendanceRecordModel> {
        return try {
            Log.d(TAG, "Fetching attendance for branch $branchId from sheets...")
            val allRecords = fetchTodayAttendanceFromSheets()
            allRecords
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching branch attendance from sheets", e)
            emptyList()
        }
    }

    /**
     * Get statistics for a specific branch from Sheets
     */
    override suspend fun fetchBranchStatsFromSheets(branchId: String): GetTodayStatsResponse {
        return try {
            Log.d(TAG, "Fetching stats for branch $branchId from sheets...")
            // For now, return total stats - branch filtering can be added later
            remoteDataSource.getTodayStatsFromSheet()
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching branch stats from sheets", e)
            GetTodayStatsResponse(success = false, error = e.message)
        }
    }

    /**
     * Check multiple users' status at once
     * Always: Queue first, then Room, then Firebase for missing
     */
    override suspend fun checkMultipleUsersStatusFromSheets(userIds: List<Int>): Map<Int, UserAttendanceStatus> {
        val result = mutableMapOf<Int, UserAttendanceStatus>()

        if (userIds.isEmpty()) return result

        try {
            val today = com.darmasr.charity.util.todayDate()

            for (userId in userIds) {
                val user = beneficiariesDao.findByOdooId(userId)
                val fullCode = user?.fullCode?.uppercase()

                if (!fullCode.isNullOrBlank()) {
                    // Check queue first (real-time)
                    val queueItem = queueDao.findByFullCodeAndDate(fullCode, today)
                    if (queueItem != null) {
                        result[userId] = UserAttendanceStatus(
                            hasLoggedIn = !queueItem.loginTime.isNullOrBlank(),
                            hasConsumed = !queueItem.consumptionTime.isNullOrBlank(),
                            loginTime = queueItem.loginTime,
                            consumptionTime = queueItem.consumptionTime,
                            mealsConsumed = queueItem.mealCount,
                            fullCode = fullCode
                        )
                        continue
                    }

                    // Then check attendance log
                    val localRecord = attendanceLogDao.findByFullCode(fullCode)
                    if (localRecord != null) {
                        result[userId] = UserAttendanceStatus(
                            hasLoggedIn = !localRecord.loginTime.isNullOrBlank(),
                            hasConsumed = !localRecord.consumptionTime.isNullOrBlank(),
                            loginTime = localRecord.loginTime,
                            consumptionTime = localRecord.consumptionTime,
                            mealsConsumed = localRecord.count,
                            fullCode = fullCode
                        )
                        continue
                    }
                }
            }

            // For users not found locally, check Firebase
            val missingUserIds = userIds.filter { !result.containsKey(it) }

            if (missingUserIds.isNotEmpty()) {
                for (userId in missingUserIds) {
                    val user = beneficiariesDao.findByOdooId(userId)
                    val fullCode = user?.fullCode
                    if (!fullCode.isNullOrBlank()) {
                        val status = checkStatusFromFirebase(fullCode, System.currentTimeMillis())
                        result[userId] = status
                    } else {
                        result[userId] = UserAttendanceStatus(hasLoggedIn = false, hasConsumed = false)
                    }
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error checking multiple users status", e)
            for (userId in userIds) {
                if (!result.containsKey(userId)) {
                    result[userId] = UserAttendanceStatus(hasLoggedIn = false, hasConsumed = false, error = e.message)
                }
            }
        }

        return result
    }

    override suspend fun syncTodayAttendanceFromSheets() {
        try {
            Log.d(TAG, "Syncing today's attendance from sheets to local DB...")

            val todayRecords = fetchTodayAttendanceFromSheets()
            var restoredCount = 0

            for (record in todayRecords) {
                val beneficiary = beneficiariesDao.findByOdooId(record.id)
                val fullCode = beneficiary?.fullCode

                if (fullCode.isNullOrBlank()) {
                    Log.w(TAG, "Record ${record.id} has no fullCode - skipping")
                    continue
                }

                val existingLocal = attendanceLogDao.findByFullCode(fullCode)

                if (existingLocal == null) {
                    val entity = AttendanceEntity(
                        fullCode = fullCode.uppercase(),
                        odooId = record.id,
                        userName = record.name,
                        count = record.count,
                        loginTime = record.loginTime,
                        consumptionTime = record.consumptionTime
                    )
                    attendanceLogDao.insert(entity)
                    restoredCount++
                } else if (existingLocal.consumptionTime.isNullOrBlank() && !record.consumptionTime.isNullOrBlank()) {
                    attendanceLogDao.updateConsumptionTimeByFullCode(fullCode, record.consumptionTime)
                    restoredCount++
                }
            }

            Log.d(TAG, "Restored $restoredCount attendance records from sheets")
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing today's attendance from sheets", e)
        }
    }

    // ==================== Legacy Methods ====================

    override suspend fun checkUserStatusFromSheets(userId: Int): UserAttendanceStatus {
        return try {
            val user = beneficiariesDao.findByOdooId(userId)
            val fullCode = user?.fullCode

            if (!fullCode.isNullOrBlank()) {
                return checkUserStatusByFullCode(fullCode)
            }

            // Fallback to old method if no fullCode
            val response = remoteDataSource.checkUserStatusToday(userId)
            UserAttendanceStatus(
                hasLoggedIn = response.hasLoggedIn,
                hasConsumed = response.hasConsumed,
                loginTime = response.loginTime,
                consumptionTime = response.consumptionTime,
                mealsConsumed = response.mealsConsumed,
                error = response.error
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error checking user status from sheets for $userId", e)
            UserAttendanceStatus(hasLoggedIn = false, hasConsumed = false, error = e.message)
        }
    }

    override suspend fun syncAttendanceRecord(userId: Int, mealsConsumed: Int, consumptionTime: String, collectedById: Int?): Boolean {
        return try {
            val user = beneficiariesDao.findByOdooId(userId)
            val userName = user?.name ?: "Unknown"
            val record = AttendanceRecordModel(id = userId, name = userName, count = mealsConsumed, loginTime = consumptionTime, consumptionTime = consumptionTime)
            val request = AddAttendacneRequest(listOf(record))
            val response = remoteDataSource.uploadAttendance(time(), request)
            checkResponseSuccess(response)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing attendance for user $userId", e)
            false
        }
    }

    override suspend fun syncMultipleAttendanceRecords(records: List<AttendanceSyncRecord>): Boolean {
        if (records.isEmpty()) return true
        return try {
            val attendanceRecords = records.map { AttendanceRecordModel(id = it.userId, name = it.userName, count = it.mealsConsumed, loginTime = it.consumptionTime, consumptionTime = it.consumptionTime) }
            val request = AddAttendacneRequest(attendanceRecords)
            val response = remoteDataSource.uploadAttendance(time(), request)
            checkResponseSuccess(response)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing multiple attendance records", e)
            false
        }
    }

    override fun syncAttendanceAsync(userId: Int, mealsConsumed: Int, consumptionTime: String, collectedById: Int?) {
        syncScope.launch {
            try { syncAttendanceRecord(userId, mealsConsumed, consumptionTime, collectedById) } catch (e: Exception) { Log.e(TAG, "Async sync failed for $userId", e) }
        }
    }

    override fun syncMultipleAttendanceAsync(records: List<AttendanceSyncRecord>) {
        syncScope.launch {
            try { syncMultipleAttendanceRecords(records) } catch (e: Exception) { Log.e(TAG, "Async sync failed", e) }
        }
    }

    private fun checkResponseSuccess(response: Any): Boolean {
        return when (response) {
            is String -> response == "SUCCESS"
            is Map<*, *> -> response["status"] == "SUCCESS"
            else -> response.toString().contains("SUCCESS")
        }
    }

    /**
     * Restore user to local DB by fullCode
     */
    private suspend fun restoreUserToLocalDbByFullCode(numericId: Int, fullCode: String, response: com.darmasr.charity.model.CheckUserStatusResponse) {
        try {
            val existing = attendanceLogDao.findByFullCode(fullCode.uppercase())
            if (existing != null) return

            val beneficiary = beneficiariesDao.findByOdooId(numericId)

            val entity = AttendanceEntity(
                fullCode = fullCode.uppercase(),
                odooId = numericId,
                userName = beneficiary?.name,
                count = response.mealsConsumed,
                loginTime = response.loginTime,
                consumptionTime = response.consumptionTime,
                loggedByStaffId = response.loggedByStaffId,
                loggedByStaffName = response.loggedByStaffName,
                loggedAtBranchId = response.loggedAtBranchId,
                loggedAtBranchName = response.loggedAtBranchName,
                consumedByStaffId = response.consumedByStaffId,
                consumedByStaffName = response.consumedByStaffName,
                consumedAtBranchId = response.consumedAtBranchId,
                consumedAtBranchName = response.consumedAtBranchName
            )

            attendanceLogDao.insert(entity)
            Log.d(TAG, "✅ Restored $fullCode from Sheets to Room")
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring $fullCode to Room", e)
        }
    }
}
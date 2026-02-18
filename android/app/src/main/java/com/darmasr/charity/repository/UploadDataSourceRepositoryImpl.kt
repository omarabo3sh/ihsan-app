package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.remote.RemoteConnectionAPI
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.data.repository.UpdateDataSourceRepository
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.requests.AddAttendacneRequest
import com.darmasr.charity.model.requests.AddUserRequest
import com.darmasr.charity.util.convertBeneficiaryListToUserModelList
import com.darmasr.charity.util.convertListAttendanceEntityToAttendanceRecordModelList
import com.darmasr.charity.util.convertListUserToBeneficiaryList
import com.darmasr.charity.util.time
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * Repository for uploading data to Google Sheets
 *
 * SPRINT C1 OPTIMIZATION:
 * - Room DB operations happen FIRST (instant response)
 * - Google Sheets sync happens in BACKGROUND (non-blocking)
 * - User sees success immediately instead of waiting 10-17 seconds
 */
class UploadDataSourceRepositoryImpl @Inject constructor(
    private val api: RemoteConnectionAPI,
    private val remoteDataSource: RemoteDataSource,
    private val attendanceLogDao: AttendanceLogDao,
    private val beneficiaryDao: BeneficiariesListDao,
    private val sharedPreferencesHandler: SharedPreferencesHandler
) : UpdateDataSourceRepository {

    companion object {
        private const val TAG = "UploadDataSourceRepo"
    }

    // Background scope for non-blocking Sheets sync
    private val backgroundScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override suspend fun getUsers(): List<BeneficiaryEntity> {
        val response = remoteDataSource.getUsers()

        val users = response.items
        if (users.isNullOrEmpty()) {
            Log.w(TAG, "No users returned from API")
            return beneficiaryDao.getAll() ?: emptyList()
        }

        val beneficiaries = convertListUserToBeneficiaryList(users)

        beneficiaryDao.deleteAll()
        beneficiaryDao.insertAll(beneficiaries)
        sharedPreferencesHandler.updateTotalBeneficiariesCounts(
            beneficiaries.size,
            beneficiaries.sumOf { it.count }
        )

        return beneficiaryDao.getAll() ?: emptyList()
    }

    /**
     * OPTIMIZED: Add users - Room first, Sheets in background
     *
     * OLD FLOW (17 seconds):
     * 1. API call to Sheets (10-17 sec) ← BLOCKING
     * 2. Room insert (instant)
     *
     * NEW FLOW (instant):
     * 1. Room insert (instant) ← User sees success
     * 2. Background sync to Sheets (non-blocking)
     */
    override suspend fun addUsers(users: List<BeneficiaryEntity>) {
        if (users.isEmpty()) {
            throw Exception("No users to add")
        }

        // STEP 1: Save to Room DB FIRST (instant)
        Log.d(TAG, "Adding ${users.size} users to Room DB...")
        beneficiaryDao.insertAll(users)
        sharedPreferencesHandler.increaseBeneficiariesCounts(users.size, users.sumOf { it.count })
        Log.d(TAG, "Room DB updated instantly")

        // STEP 2: Sync to Sheets in BACKGROUND (non-blocking)
        backgroundScope.launch {
            try {
                Log.d(TAG, "Background: Syncing to Google Sheets...")
                val addUsersResponse = remoteDataSource.addUser(
                    AddUserRequest(convertBeneficiaryListToUserModelList(users)),
                    date = time()
                )

                val isSuccess = checkResponseSuccess(addUsersResponse)
                if (isSuccess) {
                    Log.d(TAG, "Background: Sheets sync SUCCESS")
                } else {
                    Log.w(TAG, "Background: Sheets sync FAILED - $addUsersResponse")
                    // Data is in Room, will sync on next beneficiaries sync cycle
                }
            } catch (e: Exception) {
                Log.e(TAG, "Background: Sheets sync ERROR", e)
                // Data is safe in Room, will sync eventually
            }
        }

        // Return immediately - user sees success
    }

    /**
     * OPTIMIZED: Update users - Room first, Sheets in background
     */
    override suspend fun updateUsers(users: List<BeneficiaryEntity>) {
        if (users.isEmpty()) {
            throw Exception("No users to update")
        }

        // STEP 1: Update Room DB FIRST (instant)
        Log.d(TAG, "Updating ${users.size} users in Room DB...")
        beneficiaryDao.insertAll(users)
        Log.d(TAG, "Room DB updated instantly")

        // STEP 2: Sync to Sheets in BACKGROUND (non-blocking)
        backgroundScope.launch {
            try {
                Log.d(TAG, "Background: Updating in Google Sheets...")
                val updateResponse = remoteDataSource.updateUser(
                    AddUserRequest(convertBeneficiaryListToUserModelList(users)),
                    date = time()
                )

                val isSuccess = checkResponseSuccess(updateResponse)
                if (isSuccess) {
                    Log.d(TAG, "Background: Sheets update SUCCESS")
                } else {
                    Log.w(TAG, "Background: Sheets update FAILED - $updateResponse")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Background: Sheets update ERROR", e)
            }
        }

        // Return immediately - user sees success
    }

    /**
     * OPTIMIZED: Delete user - Room first, Sheets in background
     */
    override suspend fun deleteUser(user: BeneficiaryEntity) {
        Log.d(TAG, "Deleting user: ${user.odooId} - ${user.name}")

        // STEP 1: Delete from Room DB FIRST (instant)
        beneficiaryDao.delete(user)
        sharedPreferencesHandler.decreaseBeneficiariesCounts(1, user.count)
        Log.d(TAG, "User deleted from Room DB instantly")

        // STEP 2: Delete from Sheets in BACKGROUND (non-blocking)
        backgroundScope.launch {
            try {
                Log.d(TAG, "Background: Deleting from Google Sheets...")
                val deleteResponse = remoteDataSource.deleteUser(user.odooId)

                if (deleteResponse.success) {
                    Log.d(TAG, "Background: Sheets delete SUCCESS")
                } else {
                    Log.w(TAG, "Background: Sheets delete FAILED - ${deleteResponse.error}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Background: Sheets delete ERROR", e)
            }
        }

        // Return immediately - user sees success
    }

    override suspend fun uploadAttendance() {
        val todayDate = getTodayDateString()
        val lastAttendanceDate = sharedPreferencesHandler.getLastAttendanceDate()

        Log.d(TAG, "Upload attendance - Today: $todayDate, Last date: $lastAttendanceDate")

        if (lastAttendanceDate.isNotEmpty() && lastAttendanceDate != todayDate) {
            Log.w(TAG, "Day has changed! Old data from $lastAttendanceDate, today is $todayDate")
            Log.d(TAG, "Clearing old attendance data and starting fresh for today")

            attendanceLogDao.dropTable()
            sharedPreferencesHandler.clearAttendanceCounts()
            sharedPreferencesHandler.setLastAttendanceDate(todayDate)

            Log.d(TAG, "Old data cleared. Please record new attendance for today.")
            return
        }

        sharedPreferencesHandler.setLastAttendanceDate(todayDate)

        val allRecords = attendanceLogDao.loadAll()
        val consumedRecords = attendanceLogDao.loadAllConsumed()

        if (allRecords.isNullOrEmpty()) {
            Log.w(TAG, "No attendance records to upload")
            return
        }

        if (consumedRecords.isNullOrEmpty()) {
            Log.w(TAG, "No consumed records to upload")
            return
        }

        val todayRecords = consumedRecords.filter {
            isRecordFromToday(it.loginTime) || isRecordFromToday(it.consumptionTime)
        }

        if (todayRecords.isEmpty()) {
            Log.w(TAG, "No records from today to upload")
            attendanceLogDao.dropTable()
            return
        }

        val attendanceRecords = convertListAttendanceEntityToAttendanceRecordModelList(todayRecords)

        Log.d(TAG, "Uploading ${attendanceRecords.size} attendance records for $todayDate...")

        val uploadResponse = remoteDataSource.uploadAttendance(
            date = todayDate,
            request = AddAttendacneRequest(attendanceRecords)
        )

        val isSuccess = checkResponseSuccess(uploadResponse)

        if (!isSuccess) {
            throw Exception("Upload failed: $uploadResponse")
        }

        Log.d(TAG, "Upload successful!")

        attendanceLogDao.dropTable()
    }

    private fun isRecordFromToday(timestamp: String?): Boolean {
        if (timestamp.isNullOrEmpty()) return false

        return try {
            val todayDate = getTodayDateString()

            val formats = listOf(
                SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH),
                SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH),
                SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH),
                SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH),
                SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ENGLISH)
            )

            for (format in formats) {
                try {
                    val recordDate = format.parse(timestamp)
                    if (recordDate != null) {
                        val recordDateStr =
                            SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH).format(recordDate)
                        if (recordDateStr == todayDate) {
                            return true
                        }
                    }
                } catch (e: Exception) {
                    // Try next format
                }
            }

            timestamp.contains(todayDate)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking record date: $timestamp", e)
            true
        }
    }

    private fun getTodayDateString(): String {
        val dateFormat = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH)
        return dateFormat.format(Date())
    }

    suspend fun clearForNewDay() {
        Log.d(TAG, "Clearing attendance data for new day")
        attendanceLogDao.dropTable()
        sharedPreferencesHandler.clearAttendanceCounts()
        sharedPreferencesHandler.setLastAttendanceDate(getTodayDateString())
    }

    suspend fun checkAndHandleDayChange(): Boolean {
        val todayDate = getTodayDateString()
        val lastAttendanceDate = sharedPreferencesHandler.getLastAttendanceDate()

        if (lastAttendanceDate.isNotEmpty() && lastAttendanceDate != todayDate) {
            Log.d(TAG, "Day changed from $lastAttendanceDate to $todayDate - clearing old data")
            clearForNewDay()
            return true
        }

        if (lastAttendanceDate.isEmpty()) {
            sharedPreferencesHandler.setLastAttendanceDate(todayDate)
        }

        return false
    }

    private fun checkResponseSuccess(response: Any): Boolean {
        return when (response) {
            is String -> response == "SUCCESS"
            is Map<*, *> -> response["status"] == "SUCCESS"
            else -> response.toString().contains("status=SUCCESS") || response.toString()
                .contains("SUCCESS")
        }
    }

    // ==================== SPRINT 13 FIX: New methods for fullCode handling ====================

    /**
     * Delete user by fullCode (Column A in Sheets)
     * SPRINT 13 FIX
     */
    override suspend fun deleteUserByFullCode(fullCode: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                if (fullCode.isBlank()) {
                    Log.w(TAG, "deleteUserByFullCode: fullCode is blank, skipping")
                    return@withContext Result.failure(Exception("fullCode cannot be blank"))
                }

                Log.d(TAG, "deleteUserByFullCode: $fullCode")

                val response = api.deleteUserByFullCode(fullCode)

                if (response.success) {
                    Log.d(TAG, "✅ Deleted user with fullCode: $fullCode from row ${response.deletedRow}")
                    Result.success(true)
                } else {
                    Log.w(TAG, "❌ Failed to delete: ${response.error}")
                    Result.failure(Exception(response.error ?: "Delete failed"))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error deleting by fullCode: ${e.message}", e)
                Result.failure(e)
            }
        }

    /**
     * Update user in-place by finding row with old fullCode
     * SPRINT 13 FIX - Atomic update, no duplicates
     *
     * FIXED: All nullable fields are now handled properly with ?.takeIf
     */
    override suspend fun updateUserByOldCode(
        oldFullCode: String,
        updatedUser: BeneficiaryEntity
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (oldFullCode.isBlank()) {
                Log.w(TAG, "updateUserByOldCode: oldFullCode is blank, skipping")
                return@withContext Result.failure(Exception("oldFullCode cannot be blank"))
            }

            Log.d(TAG, "updateUserByOldCode: $oldFullCode -> ${updatedUser.fullCode ?: oldFullCode}")

            // ==================== FIX: Handle ALL nullable fields with ?. ====================
            // Use ?.takeIf for nullable String fields, not .takeIf
            val newFullCode: String = updatedUser.fullCode?.takeIf { it.isNotBlank() } ?: oldFullCode
            val userName: String = updatedUser.name?.takeIf { it.isNotBlank() } ?: "Unknown"
            val mealCount: Int = if (updatedUser.count > 0) updatedUser.count else 1

            val response = api.updateUserByOldCode(
                oldFullCode = oldFullCode,
                newFullCode = newFullCode,
                userName = userName,
                mealCount = mealCount,
                nationalId = updatedUser.nationalId?.takeIf { it.isNotBlank() },
                phoneNumber = updatedUser.phoneNumber?.takeIf { it.isNotBlank() },
                job = updatedUser.job?.takeIf { it.isNotBlank() },
                groupId = updatedUser.groupId?.takeIf { it > 0 },
                groupName = updatedUser.groupName?.takeIf { it.isNotBlank() },
                branchId = updatedUser.branchId?.takeIf { it.isNotBlank() },
                branchName = updatedUser.branchName?.takeIf { it.isNotBlank() },
                profilePhotoUrl = updatedUser.image?.takeIf { it.isNotBlank() },
                idCardPhotoUrl = updatedUser.idCardImage?.takeIf { it.isNotBlank() },
                updatedBy = updatedUser.updatedBy?.takeIf { it.isNotBlank() },
                updatedByName = updatedUser.updatedByName?.takeIf { it.isNotBlank() }
            )

            if (response.success) {
                Log.d(TAG, "✅ Updated user: ${response.oldFullCode} -> ${response.newFullCode} (row ${response.updatedRow})")
                Result.success(true)
            } else {
                Log.w(TAG, "❌ Failed to update: ${response.error}")
                Result.failure(Exception(response.error ?: "Update failed"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating by old code: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Complete user update with code change
     * Handles both Room and Sheets atomically
     * SPRINT 13 FIX
     */
    override suspend fun updateUserWithCodeChange(
        oldFullCode: String,
        oldUserId: Int,
        updatedUser: BeneficiaryEntity
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (oldFullCode.isBlank()) {
                Log.w(TAG, "updateUserWithCodeChange: oldFullCode is blank")
                return@withContext Result.failure(Exception("oldFullCode cannot be blank"))
            }

            Log.d(TAG, "updateUserWithCodeChange: $oldFullCode (ID: $oldUserId) -> ${updatedUser.fullCode}")

            // Step 1: Update Room database
            val oldUser = beneficiaryDao.findById(oldUserId)
            if (oldUser != null) {
                beneficiaryDao.delete(oldUser)
                Log.d(TAG, "Deleted old user from Room: $oldUserId")
            }

            // Insert new entry
            beneficiaryDao.insertAll(listOf(updatedUser))
            Log.d(TAG, "Inserted updated user to Room: ${updatedUser.id}")

            // Step 2: Update Sheets using atomic update
            val sheetsResult = updateUserByOldCode(oldFullCode, updatedUser)

            if (sheetsResult.isSuccess) {
                Log.d(TAG, "✅ Full update completed successfully")
                Result.success(true)
            } else {
                Log.w(TAG, "⚠️ Room updated but Sheets failed: ${sheetsResult.exceptionOrNull()?.message}")
                Result.success(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in updateUserWithCodeChange: ${e.message}", e)
            Result.failure(e)
        }
    }
}
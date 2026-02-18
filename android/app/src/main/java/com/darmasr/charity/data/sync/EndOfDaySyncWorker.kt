package com.darmasr.charity.data.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.darmasr.charity.data.local.SharedPreferencesHandler

import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * WorkManager Worker for End of Day Sync
 *
 * Runs automatically at 11 PM to sync all queue data to Google Sheets.
 * Uses Hilt for dependency injection.
 *
 * ARCHITECTURE FIX: Delegates to EndOfDaySyncManager.syncNow() which reads
 * from QueueDao (source of truth). Previously read from AttendanceLogDao
 * which was always empty after the architecture migration to Queue.
 */
@HiltWorker
class EndOfDaySyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val endOfDaySyncManager: EndOfDaySyncManager,
    private val sharedPreferencesHandler: SharedPreferencesHandler
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "EndOfDaySyncWorker"
        private const val KEY_LAST_WORKER_SYNC = "last_worker_sync_time"
    }

    override suspend fun doWork(): Result {
        Log.i(TAG, "🌙 Starting end-of-day sync worker")

        return try {
            // Delegate to EndOfDaySyncManager which reads from QueueDao (correct data source)
            val syncResult = endOfDaySyncManager.syncNow()

            if (syncResult.success) {
                sharedPreferencesHandler.putString(
                    KEY_LAST_WORKER_SYNC,
                    System.currentTimeMillis().toString()
                )
                Log.i(TAG, "✅ End-of-day sync completed: ${syncResult.message}")
                Result.success()
            } else {
                Log.e(TAG, "❌ End-of-day sync failed: ${syncResult.message}")
                Result.retry()
            }

        } catch (e: Exception) {
            Log.e(TAG, "❌ End-of-day sync worker error", e)
            Result.retry()
        }
    }
}

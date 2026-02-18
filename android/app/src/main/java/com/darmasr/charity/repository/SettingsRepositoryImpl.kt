package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.repository.SettingsRepository
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firebase implementation of SettingsRepository
 *
 * DataSourceMode REMOVED — app is always hybrid.
 * Kept for getLastUpdatedBy() and future settings.
 */
@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val firebaseDatabase: FirebaseDatabase
) : SettingsRepository {

    companion object {
        private const val TAG = "SettingsRepo"
        private const val PATH = "settings"
    }

    private val settingsRef = firebaseDatabase.getReference(PATH)

    override suspend fun getLastUpdatedBy(): String? {
        return try {
            val snapshot = settingsRef.child("updatedByName").get().await()
            snapshot.getValue(String::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting last updated by", e)
            null
        }
    }
}
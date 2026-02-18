package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.repository.LogoRepository
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firebase implementation of LogoRepository
 *
 * Firebase Realtime Database structure:
 * /settings/logo
 *   - url: String (Firebase Storage download URL)
 *   - lastUpdated: Long (timestamp)
 */
@Singleton
class LogoRepositoryImpl @Inject constructor(
    private val firebaseDatabase: FirebaseDatabase
) : LogoRepository {

    companion object {
        private const val TAG = "LogoRepository"
        private const val SETTINGS_PATH = "settings"
        private const val LOGO_PATH = "logo"
        private const val URL_FIELD = "url"
        private const val LAST_UPDATED_FIELD = "lastUpdated"
    }

    private val logoRef = firebaseDatabase.reference
        .child(SETTINGS_PATH)
        .child(LOGO_PATH)

    override suspend fun getLogoUrl(): String? {
        return try {
            val snapshot = logoRef.child(URL_FIELD).get().await()
            val url = snapshot.getValue(String::class.java)
            Log.d(TAG, "Logo URL fetched: ${url?.take(50) ?: "null"}")
            url?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching logo URL", e)
            null
        }
    }

    override fun observeLogoUrl(): Flow<String?> = callbackFlow {
        Log.d(TAG, "Starting logo URL observation")

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val url = snapshot.child(URL_FIELD).getValue(String::class.java)
                Log.d(TAG, "Logo URL changed: ${url?.take(50) ?: "null"}")
                trySend(url?.takeIf { it.isNotBlank() })
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Logo observation cancelled: ${error.message}")
                trySend(null)
            }
        }

        logoRef.addValueEventListener(listener)

        awaitClose {
            Log.d(TAG, "Stopping logo URL observation")
            logoRef.removeEventListener(listener)
        }
    }

    override suspend fun updateLogoUrl(url: String): Result<Unit> {
        return try {
            Log.d(TAG, "Updating logo URL: ${url.take(50)}")

            val updates = mapOf(
                URL_FIELD to url,
                LAST_UPDATED_FIELD to System.currentTimeMillis()
            )

            logoRef.updateChildren(updates).await()

            Log.d(TAG, "Logo URL updated successfully")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating logo URL", e)
            Result.failure(e)
        }
    }

    override suspend fun clearLogo(): Result<Unit> {
        return try {
            Log.d(TAG, "Clearing custom logo")
            logoRef.removeValue().await()
            Log.d(TAG, "Logo cleared successfully")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing logo", e)
            Result.failure(e)
        }
    }
}
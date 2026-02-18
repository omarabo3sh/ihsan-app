package com.darmasr.charity

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.tasks.await

/**
 * Firebase Debug Utility
 *
 * Call from MainActivity.onCreate():
 *   FirebaseDebugUtil.checkFirebaseSetup()
 *
 * Check Logcat with filter: "FirebaseDebug"
 */
object FirebaseDebugUtil {

    private const val TAG = "FirebaseDebug"

    fun checkFirebaseSetup() {
        Log.d(TAG, "========== FIREBASE DEBUG ==========")

        val auth = FirebaseAuth.getInstance()
        val currentUser = auth.currentUser

        if (currentUser == null) {
            Log.e(TAG, "❌ NO USER LOGGED IN!")
            Log.d(TAG, "========================================")
            return
        }

        Log.d(TAG, "✅ User logged in:")
        Log.d(TAG, "   UID: ${currentUser.uid}")
        Log.d(TAG, "   Email: ${currentUser.email}")
        Log.d(TAG, "   Username: ${currentUser.email?.substringBefore("@")}")

        checkStaffPath(currentUser.uid, currentUser.email?.substringBefore("@"))

        Log.d(TAG, "========================================")
    }

    private fun checkStaffPath(uid: String, username: String?) {
        val database = FirebaseDatabase.getInstance()

        database.reference.child("staff").get().addOnSuccessListener { snapshot ->
            Log.d(TAG, "📂 /staff path exists: ${snapshot.exists()}")
            Log.d(TAG, "   Children count: ${snapshot.childrenCount}")

            if (snapshot.exists()) {
                Log.d(TAG, "   Staff members:")
                var foundCurrentUser = false

                snapshot.children.forEach { child ->
                    val key = child.key ?: "unknown"
                    val staffUsername = child.child("username").value as? String
                    val staffOdidUserId = child.child("odidUserId").value as? String
                    val staffRole = child.child("role").value as? String

                    // Check BOTH active fields
                    val isActive = child.child("isActive").value as? Boolean
                    val active = child.child("active").value as? Boolean

                    val isCurrentUser = key == uid ||
                            staffOdidUserId == uid ||
                            staffUsername == username

                    if (isCurrentUser) foundCurrentUser = true

                    val marker = if (isCurrentUser) "👤 (CURRENT)" else ""

                    Log.d(TAG, "   - $key: $staffUsername")
                    Log.d(TAG, "     odidUserId: $staffOdidUserId")
                    Log.d(TAG, "     role: $staffRole")
                    Log.d(TAG, "     isActive: $isActive | active: $active $marker")

                    // Warning about inconsistency
                    if (isActive != active) {
                        Log.w(TAG, "     ⚠️ WARNING: isActive ($isActive) != active ($active)")
                    }
                }

                if (!foundCurrentUser) {
                    Log.e(TAG, "❌ Current user NOT found in /staff!")
                    Log.e(TAG, "   Firebase Auth UID: $uid")
                    Log.e(TAG, "   Username: $username")
                }
            }
        }.addOnFailureListener { error ->
            Log.e(TAG, "❌ Failed to read /staff: ${error.message}")
        }
    }

    /**
     * Fix the active/isActive inconsistency for a staff member
     */
    suspend fun fixActiveFieldInconsistency(staffId: String, shouldBeActive: Boolean) {
        val database = FirebaseDatabase.getInstance()

        Log.d(TAG, "Fixing active field for: $staffId -> $shouldBeActive")

        try {
            val updates = mapOf<String, Any>(
                "isActive" to shouldBeActive,
                "active" to shouldBeActive
            )

            database.reference
                .child("staff")
                .child(staffId)
                .updateChildren(updates)
                .await()

            Log.d(TAG, "✅ Fixed! Both isActive and active are now: $shouldBeActive")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to fix: ${e.message}")
        }
    }

    /**
     * Test the real-time listener
     */
    fun testRealTimeListener() {
        val database = FirebaseDatabase.getInstance()

        Log.d(TAG, "🔄 Starting test listener on /staff...")

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                Log.d(TAG, "✅ Real-time update received! Staff count: ${snapshot.childrenCount}")
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "❌ Listener cancelled: ${error.message}")
            }
        }

        database.reference.child("staff").addValueEventListener(listener)

        // Remove after 10 seconds
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            database.reference.child("staff").removeEventListener(listener)
            Log.d(TAG, "🛑 Test listener removed")
        }, 10000)
    }
}
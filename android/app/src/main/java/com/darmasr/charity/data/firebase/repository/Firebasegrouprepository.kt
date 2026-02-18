package com.darmasr.charity.data.firebase.repository

import android.util.Log
import com.darmasr.charity.data.local.dao.GroupDao
import com.darmasr.charity.model.GroupEntity
import com.google.firebase.database.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firebase Realtime Database repository for groups.
 *
 * ARCHITECTURE:
 * - Firebase RTDB is the source of truth for groups
 * - ChildEventListener syncs changes to Room in real-time
 * - Small data (~30 KB for 100 groups) — negligible bandwidth
 *
 * Firebase path: /groups/{groupId}
 */
@Singleton
class FirebaseGroupRepository @Inject constructor(
    private val firebaseDatabase: FirebaseDatabase,
    private val groupDao: GroupDao
) {
    companion object {
        private const val TAG = "FirebaseGroupRepo"
        private const val GROUPS_REF = "groups"
    }

    private val _cache = ConcurrentHashMap<Int, GroupEntity>()
    private var currentListener: ChildEventListener? = null
    private var listenerRef: DatabaseReference? = null
    private val syncScope = CoroutineScope(Dispatchers.IO)

    // ==================== FIREBASE REFERENCE ====================

    private fun getGroupsRef(): DatabaseReference {
        return firebaseDatabase.reference.child(GROUPS_REF)
    }

    private fun getGroupRef(groupId: Int): DatabaseReference {
        return getGroupsRef().child(groupId.toString())
    }

    // ==================== LISTENER ====================

    fun startListener() {
        if (currentListener != null) {
            Log.d(TAG, "Listener already running")
            return
        }

        Log.d(TAG, "🚀 Starting groups ChildEventListener")

        val ref = getGroupsRef()
        val listener = object : ChildEventListener {

            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val entity = snapshotToEntity(snapshot) ?: return
                _cache[entity.groupId] = entity

                syncScope.launch {
                    try {
                        groupDao.insertGroup(entity)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error inserting group ${entity.groupId}", e)
                    }
                }
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                val entity = snapshotToEntity(snapshot) ?: return
                _cache[entity.groupId] = entity

                syncScope.launch {
                    try {
                        groupDao.insertGroup(entity)  // REPLACE on conflict
                        Log.d(TAG, "📝 Group updated: ${entity.groupId}")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error updating group ${entity.groupId}", e)
                    }
                }
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                val groupId = snapshot.key?.toIntOrNull() ?: return
                _cache.remove(groupId)

                syncScope.launch {
                    try {
                        groupDao.deleteGroupById(groupId)
                        Log.d(TAG, "🗑️ Group removed: $groupId")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error deleting group $groupId", e)
                    }
                }
            }

            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Groups listener cancelled", error.toException())
            }
        }

        ref.addChildEventListener(listener)
        currentListener = listener
        listenerRef = ref

        Log.d(TAG, "✅ Groups ChildEventListener started")
    }

    fun stopListener() {
        currentListener?.let { listener ->
            listenerRef?.removeEventListener(listener)
            Log.d(TAG, "🛑 Groups listener stopped")
        }
        currentListener = null
        listenerRef = null
    }

    // ==================== CRUD ====================

    suspend fun saveGroup(entity: GroupEntity): Result<Unit> {
        return try {
            val data = entityToMap(entity)
            getGroupRef(entity.groupId).setValue(data).await()
            Log.d(TAG, "✅ Saved group: ${entity.groupId}")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving group", e)
            Result.failure(e)
        }
    }

    suspend fun deleteGroup(groupId: Int): Result<Unit> {
        return try {
            getGroupRef(groupId).removeValue().await()
            Log.d(TAG, "✅ Deleted group: $groupId")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting group $groupId", e)
            Result.failure(e)
        }
    }

    /**
     * Force full sync from Firebase → Room
     */
    suspend fun forceFullSync(): Result<Int> {
        return try {
            val snapshot = getGroupsRef().get().await()
            val entities = mutableListOf<GroupEntity>()
            snapshot.children.forEach { child ->
                snapshotToEntity(child)?.let { entities.add(it) }
            }

            // Replace local data
            entities.forEach { groupDao.insertGroup(it) }

            _cache.clear()
            entities.forEach { _cache[it.groupId] = it }

            Log.d(TAG, "✅ Full sync: ${entities.size} groups")
            Result.success(entities.size)
        } catch (e: Exception) {
            Log.e(TAG, "Error in full sync", e)
            Result.failure(e)
        }
    }

    /**
     * Import groups from Sheets data → Firebase
     */
    suspend fun importFromSheets(groups: List<GroupEntity>): Result<Int> {
        return try {
            val updates = mutableMapOf<String, Any>()
            groups.forEach { group ->
                updates["$GROUPS_REF/${group.groupId}"] = entityToMap(group)
            }
            if (updates.isEmpty()) return Result.success(0)

            firebaseDatabase.reference.updateChildren(updates).await()
            Log.d(TAG, "✅ Imported ${groups.size} groups from Sheets")
            Result.success(groups.size)
        } catch (e: Exception) {
            Log.e(TAG, "Error importing groups", e)
            Result.failure(e)
        }
    }

    // ==================== CONVERSION ====================

    private fun snapshotToEntity(snapshot: DataSnapshot): GroupEntity? {
        return try {
            val map = snapshot.value as? Map<*, *> ?: return null
            val groupId = snapshot.key?.toIntOrNull()
                ?: (map["groupId"] as? Long)?.toInt()
                ?: return null

            GroupEntity(
                groupId = groupId,
                name = map["name"] as? String ?: "Group $groupId",
                totalMeals = (map["totalMeals"] as? Long)?.toInt() ?: 0,
                createdAt = map["createdAt"] as? String ?: ""
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing group: ${snapshot.key}", e)
            null
        }
    }

    private fun entityToMap(entity: GroupEntity): Map<String, Any?> {
        return mapOf(
            "groupId" to entity.groupId,
            "name" to entity.name,
            "totalMeals" to entity.totalMeals,
            "createdAt" to entity.createdAt
        )
    }
}
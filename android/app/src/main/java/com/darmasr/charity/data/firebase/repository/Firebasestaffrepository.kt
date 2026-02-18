package com.darmasr.charity.data.firebase.repository

import android.util.Log
import com.darmasr.charity.data.local.dao.StaffDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.StaffRepository
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.StaffRole
import com.darmasr.charity.model.UserRole
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firebase implementation of StaffRepository
 * Sprint 14: Branch & Role Enforcement
 *
 * UPDATED:
 * - Added deleteStaff() with master owner protection
 * - Master Owner ID: SExag70PxweYTMLMCSsIq3Ma8Me2
 * - Only master owner can delete other owners
 *
 * FIXED:
 * - Handles Firebase field inconsistencies (active vs isActive)
 * - Real-time listener finds staff by UID or username
 * - Deactivation updates correct field
 * - Uses resetStaffPassword to match AuthRepository
 */
@Singleton
class FirebaseStaffRepository @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firebaseDatabase: FirebaseDatabase,
    private val staffDao: StaffDao,
    private val authRepository: AuthRepository
) : StaffRepository {

    companion object {
        private const val TAG = "FirebaseStaffRepo"
        private const val STAFF_REF = "staff"
        private const val EMAIL_DOMAIN = "@charity.local"

        /**
         * Master Owner ID - ONLY this user can delete other Owners
         * This is the original owner_darmasr account
         */
        const val MASTER_OWNER_ID = "SExag70PxweYTMLMCSsIq3Ma8Me2"
    }

    private val _currentStaff = MutableStateFlow<StaffEntity?>(null)
    private var currentStaffListener: ValueEventListener? = null
    private var cachedCurrentStaffId: String? = null

    // ==================== HELPER ====================

    override fun getCurrentUserId(): String? = firebaseAuth.currentUser?.uid

    override fun isMasterOwner(): Boolean {
        return getCurrentUserId() == MASTER_OWNER_ID
    }

    /**
     * Parse staff from Firebase snapshot
     * Handles field name inconsistencies (active/isActive, role/userRole)
     */
    private fun parseStaffFromSnapshot(key: String, snapshot: DataSnapshot): StaffEntity? {
        return try {
            val username = snapshot.child("username").getValue(String::class.java) ?: ""
            val displayName = snapshot.child("displayName").getValue(String::class.java) ?: username
            val displayNameAr = snapshot.child("displayNameAr").getValue(String::class.java)

            // Handle role/userRole inconsistency
            val role = snapshot.child("role").getValue(String::class.java)
                ?: snapshot.child("userRole").getValue(String::class.java)
                ?: "USER"

            // Handle active/isActive inconsistency - prefer isActive
            val isActive = snapshot.child("isActive").getValue(Boolean::class.java)
                ?: snapshot.child("active").getValue(Boolean::class.java)
                ?: true

            val branchId = snapshot.child("branchId").getValue(String::class.java)
            val branchName = snapshot.child("branchName").getValue(String::class.java)
            val odidUserId = snapshot.child("odidUserId").getValue(String::class.java) ?: key
            val createdAt = snapshot.child("createdAt").getValue(Long::class.java)
            val lastLoginAt = snapshot.child("lastLoginAt").getValue(Long::class.java)

            StaffEntity(
                odidUserId = odidUserId,
                username = username,
                displayName = displayName,
                displayNameAr = displayNameAr,
                role = role,
                branchId = branchId,
                branchName = branchName,
                isActive = isActive,
                createdAt = createdAt,
                updatedAt = lastLoginAt
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing staff: $key", e)
            null
        }
    }

    // ==================== REAL-TIME LISTENERS ====================

    override fun observeAllStaff(): Flow<List<StaffEntity>> = callbackFlow {
        Log.d(TAG, "Starting observeAllStaff listener")

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val staffList = mutableListOf<StaffEntity>()
                snapshot.children.forEach { child ->
                    parseStaffFromSnapshot(child.key ?: "", child)?.let { staff ->
                        staffList.add(staff)
                    }
                }
                Log.d(TAG, "Staff list updated: ${staffList.size} members")
                trySend(staffList.sortedBy { it.displayName })
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Staff list listener cancelled: ${error.message}")
            }
        }

        firebaseDatabase.reference
            .child(STAFF_REF)
            .addValueEventListener(listener)

        awaitClose {
            Log.d(TAG, "Removing observeAllStaff listener")
            firebaseDatabase.reference
                .child(STAFF_REF)
                .removeEventListener(listener)
        }
    }

    override fun observeCurrentStaff(): Flow<StaffEntity?> = _currentStaff

    override fun startCurrentStaffListener() {
        val currentUser = firebaseAuth.currentUser
        if (currentUser == null) {
            Log.w(TAG, "No current user, cannot start staff listener")
            return
        }

        Log.d(TAG, "Starting current staff listener for: ${currentUser.uid}")

        stopCurrentStaffListener()

        currentStaffListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val email = currentUser.email
                val username = email?.substringBefore("@")
                val uid = currentUser.uid

                Log.d(TAG, "Staff data changed. Looking for uid=$uid or username=$username")

                var foundStaff: StaffEntity? = null
                var foundKey: String? = null

                snapshot.children.forEach { child ->
                    val staffKey = child.key ?: return@forEach
                    val staffUsername = child.child("username").getValue(String::class.java)
                    val staffOdidUserId = child.child("odidUserId").getValue(String::class.java)

                    // Match by: key, odidUserId, or username
                    if (staffKey == uid ||
                        staffOdidUserId == uid ||
                        staffUsername?.equals(username, ignoreCase = true) == true) {

                        foundStaff = parseStaffFromSnapshot(staffKey, child)
                        foundKey = staffKey
                        return@forEach
                    }
                }

                if (foundStaff != null) {
                    Log.d(TAG, "✅ Found current staff: ${foundStaff?.displayName}, role: ${foundStaff?.role}, active: ${foundStaff?.isActive}")
                    cachedCurrentStaffId = foundKey
                    _currentStaff.value = foundStaff
                } else {
                    Log.w(TAG, "❌ Current staff not found in ${snapshot.childrenCount} staff members")
                    _currentStaff.value = null
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Current staff listener cancelled: ${error.message}")
            }
        }

        firebaseDatabase.reference
            .child(STAFF_REF)
            .addValueEventListener(currentStaffListener!!)

        Log.d(TAG, "Current staff listener attached")
    }

    override fun stopCurrentStaffListener() {
        currentStaffListener?.let { listener ->
            firebaseDatabase.reference
                .child(STAFF_REF)
                .removeEventListener(listener)
            Log.d(TAG, "Staff listener removed")
        }
        currentStaffListener = null
        cachedCurrentStaffId = null
    }

    // ==================== CRUD OPERATIONS ====================

    override suspend fun getStaff(odooUserId: String): StaffEntity? {
        return try {
            Log.d(TAG, "Getting staff: $odooUserId")
            val snapshot = firebaseDatabase.reference
                .child(STAFF_REF)
                .child(odooUserId)
                .get()
                .await()

            if (snapshot.exists()) {
                parseStaffFromSnapshot(odooUserId, snapshot)
            } else {
                // Search by odidUserId field
                val allSnapshot = firebaseDatabase.reference
                    .child(STAFF_REF)
                    .get()
                    .await()

                var found: StaffEntity? = null
                allSnapshot.children.forEach { child ->
                    val staffOdidUserId = child.child("odidUserId").getValue(String::class.java)
                    if (staffOdidUserId == odooUserId || child.key == odooUserId) {
                        found = parseStaffFromSnapshot(child.key ?: "", child)
                        return@forEach
                    }
                }
                found
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting staff: $odooUserId", e)
            staffDao.getStaffById(odooUserId)
        }
    }

    override suspend fun getAllStaff(): List<StaffEntity> {
        return try {
            val snapshot = firebaseDatabase.reference
                .child(STAFF_REF)
                .get()
                .await()

            val staffList = mutableListOf<StaffEntity>()
            snapshot.children.forEach { child ->
                parseStaffFromSnapshot(child.key ?: "", child)?.let { staff ->
                    staffList.add(staff)
                }
            }

            Log.d(TAG, "Got ${staffList.size} staff members")
            staffDao.insertAllStaff(staffList)
            staffList.sortedBy { it.displayName }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting all staff", e)
            staffDao.getAllActiveStaff()
        }
    }

    override suspend fun getStaffByBranch(branchId: String): List<StaffEntity> {
        return try {
            val allStaff = getAllStaff()
            allStaff.filter {
                it.branchId == branchId || it.getUserRole() == UserRole.OWNER
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting staff by branch", e)
            staffDao.getStaffByBranch(branchId)
        }
    }

    override suspend fun createStaff(staff: StaffEntity, password: String): Result<StaffEntity> {
        return try {
            if (!canManageStaff()) {
                return Result.failure(Exception("Only owner can create staff"))
            }

            Log.d(TAG, "Creating staff: ${staff.username}")
            val email = staff.username.lowercase().trim() + EMAIL_DOMAIN

            val authResult = firebaseAuth.createUserWithEmailAndPassword(email, password).await()
            val user = authResult.user ?: throw Exception("Failed to create user")

            Log.d(TAG, "Firebase Auth user created: ${user.uid}")

            val currentStaff = authRepository.getCurrentStaff()

            val newStaff = staff.copy(
                odidUserId = user.uid,
                createdBy = currentStaff?.odidUserId,
                createdByName = currentStaff?.displayName,
                createdAt = System.currentTimeMillis(),
                isActive = true
            )

            // Save to Firebase with consistent field names
            val staffData = mapOf(
                "odidUserId" to newStaff.odidUserId,
                "username" to newStaff.username,
                "displayName" to newStaff.displayName,
                "displayNameAr" to newStaff.displayNameAr,
                "role" to newStaff.role,
                "userRole" to newStaff.role,
                "branchId" to newStaff.branchId,
                "branchName" to newStaff.branchName,
                "isActive" to true,
                "active" to true,
                "createdAt" to newStaff.createdAt,
                "createdBy" to newStaff.createdBy,
                "createdByName" to newStaff.createdByName
            )

            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(user.uid)
                .setValue(staffData)
                .await()

            Log.d(TAG, "Staff saved to Firebase: ${newStaff.username}")
            staffDao.insertStaff(newStaff)

            Result.success(newStaff)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating staff", e)
            Result.failure(e)
        }
    }

    override suspend fun updateStaff(staff: StaffEntity): Result<Unit> {
        return try {
            val currentUserId = getCurrentUserId()
            val isSelfEdit = staff.odidUserId == currentUserId

            // Self-edit is always allowed (for name/password changes)
            // Otherwise must have manage permission
            if (!isSelfEdit && !canManageStaff()) {
                return Result.failure(Exception("Insufficient permissions to update staff"))
            }

            Log.d(TAG, "Updating staff: ${staff.odidUserId} - ${staff.displayName} (selfEdit=$isSelfEdit)")

            val staffData = mapOf(
                "odidUserId" to staff.odidUserId,
                "username" to staff.username,
                "displayName" to staff.displayName,
                "displayNameAr" to staff.displayNameAr,
                "role" to staff.role,
                "userRole" to staff.role,
                "branchId" to staff.branchId,
                "branchName" to staff.branchName,
                "isActive" to staff.isActive,
                "active" to staff.isActive,
                "updatedAt" to System.currentTimeMillis()
            )

            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(staff.odidUserId)
                .updateChildren(staffData)
                .await()

            Log.d(TAG, "Staff updated in Firebase")
            staffDao.updateStaff(staff)

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating staff", e)
            Result.failure(e)
        }
    }

    override suspend fun updateStaffRole(odooUserId: String, role: StaffRole): Result<Unit> {
        return try {
            if (!canManageStaff()) {
                return Result.failure(Exception("Only owner can update roles"))
            }

            Log.d(TAG, "Updating staff role: $odooUserId -> ${role.name}")

            val updates = mapOf(
                "role" to role.name,
                "userRole" to role.name,
                "updatedAt" to System.currentTimeMillis()
            )

            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(odooUserId)
                .updateChildren(updates)
                .await()

            Log.d(TAG, "Staff role updated")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating staff role", e)
            Result.failure(e)
        }
    }

    override suspend fun updateStaffBranch(
        odooUserId: String,
        branchId: String,
        branchName: String
    ): Result<Unit> {
        return try {
            if (!canManageStaff()) {
                return Result.failure(Exception("Only owner can update branches"))
            }

            Log.d(TAG, "Updating staff branch: $odooUserId -> $branchName")

            val updates = mapOf(
                "branchId" to branchId,
                "branchName" to branchName,
                "updatedAt" to System.currentTimeMillis()
            )

            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(odooUserId)
                .updateChildren(updates)
                .await()

            Log.d(TAG, "Staff branch updated")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating staff branch", e)
            Result.failure(e)
        }
    }

    override suspend fun deactivateStaff(odooUserId: String): Result<Unit> {
        return try {
            if (!canManageStaff()) {
                return Result.failure(Exception("Only owner can deactivate staff"))
            }

            Log.d(TAG, "🔴 Deactivating staff: $odooUserId")

            // Update BOTH active and isActive fields for consistency
            val updates = mapOf<String, Any>(
                "isActive" to false,
                "active" to false,
                "updatedAt" to System.currentTimeMillis()
            )

            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(odooUserId)
                .updateChildren(updates)
                .await()

            Log.d(TAG, "✅ Staff deactivated in Firebase: $odooUserId")
            staffDao.setStaffActive(odooUserId, false)

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error deactivating staff: $odooUserId", e)
            Result.failure(e)
        }
    }

    override suspend fun reactivateStaff(odooUserId: String): Result<Unit> {
        return try {
            if (!canManageStaff()) {
                return Result.failure(Exception("Only owner can reactivate staff"))
            }

            Log.d(TAG, "🟢 Reactivating staff: $odooUserId")

            val updates = mapOf<String, Any>(
                "isActive" to true,
                "active" to true,
                "updatedAt" to System.currentTimeMillis()
            )

            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(odooUserId)
                .updateChildren(updates)
                .await()

            Log.d(TAG, "✅ Staff reactivated in Firebase")
            staffDao.setStaffActive(odooUserId, true)

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error reactivating staff", e)
            Result.failure(e)
        }
    }

    // ==================== DELETE OPERATIONS ====================

    override suspend fun deleteStaff(staffId: String): Result<Unit> {
        return try {
            val currentUserId = getCurrentUserId()

            // Check 1: Cannot delete yourself
            if (staffId == currentUserId) {
                Log.w(TAG, "❌ Cannot delete yourself")
                return Result.failure(Exception("Cannot delete your own account"))
            }

            // Check 2: Cannot delete master owner
            if (staffId == MASTER_OWNER_ID) {
                Log.w(TAG, "❌ Cannot delete master owner")
                return Result.failure(Exception("Cannot delete the master owner account"))
            }

            // Get staff to delete
            val staffToDelete = getStaff(staffId)
            if (staffToDelete == null) {
                Log.w(TAG, "❌ Staff not found: $staffId")
                return Result.failure(Exception("Staff not found"))
            }

            // Check 3: Only master owner can delete other owners
            if (staffToDelete.getUserRole() == UserRole.OWNER) {
                if (currentUserId != MASTER_OWNER_ID) {
                    Log.w(TAG, "❌ Only master owner can delete other owners")
                    return Result.failure(Exception("Only the master owner can delete other owner accounts"))
                }
            }

            // Check 4: Must be an owner to delete anyone
            if (!canManageStaff()) {
                Log.w(TAG, "❌ Only owners can delete staff")
                return Result.failure(Exception("Only owners can delete staff"))
            }

            Log.d(TAG, "🗑️ Deleting staff: $staffId (${staffToDelete.displayName})")

            // Step 1: Delete from Firebase Realtime Database
            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(staffId)
                .removeValue()
                .await()
            Log.d(TAG, "✅ Deleted from Firebase Database")

            // Step 2: Delete from local Room database
            staffDao.deleteStaffById(staffId)
            Log.d(TAG, "✅ Deleted from local database")

            // Step 3: Note about Firebase Auth
            // Firebase Auth user deletion requires Admin SDK (server-side)
            // The user won't be able to login because their /staff record is deleted
            // and our login flow checks for staff record existence
            Log.d(TAG, "⚠️ Note: Firebase Auth user still exists but cannot login without staff record")

            Log.d(TAG, "✅ Staff deleted successfully: $staffId")
            Result.success(Unit)

        } catch (e: Exception) {
            Log.e(TAG, "❌ Error deleting staff: $staffId", e)
            Result.failure(e)
        }
    }

    override suspend fun canDeleteStaff(staff: StaffEntity): Boolean {
        val currentUserId = getCurrentUserId() ?: return false
        val currentStaff = _currentStaff.value ?: authRepository.getCurrentStaff() ?: return false

        // Rule 1: Cannot delete yourself
        if (staff.odidUserId == currentUserId) {
            Log.d(TAG, "canDeleteStaff: false - Cannot delete yourself")
            return false
        }

        // Rule 2: Cannot delete master owner
        if (staff.odidUserId == MASTER_OWNER_ID) {
            Log.d(TAG, "canDeleteStaff: false - Cannot delete master owner")
            return false
        }

        // Rule 3: Must be an owner to delete anyone
        if (currentStaff.getUserRole() != UserRole.OWNER) {
            Log.d(TAG, "canDeleteStaff: false - Not an owner")
            return false
        }

        // Rule 4: Only master owner can delete other owners
        if (staff.getUserRole() == UserRole.OWNER) {
            val canDelete = currentUserId == MASTER_OWNER_ID
            Log.d(TAG, "canDeleteStaff: $canDelete - Target is owner, current is ${if (canDelete) "master" else "not master"}")
            return canDelete
        }

        // Owners can delete Admin/User
        Log.d(TAG, "canDeleteStaff: true - Owner can delete ${staff.getUserRole()}")
        return true
    }

    // ==================== PASSWORD MANAGEMENT ====================

    /**
     * Reset/change staff member's password
     * Uses same method name as AuthRepository for consistency
     */
    override suspend fun resetStaffPassword(
        odooUserId: String,
        newPassword: String,
        isCurrentUser: Boolean
    ): Result<Unit> {
        return try {
            Log.d(TAG, "Resetting password for: $odooUserId, isCurrentUser: $isCurrentUser")

            if (newPassword.length < 6) {
                return Result.failure(Exception("Password must be at least 6 characters"))
            }

            val currentUser = firebaseAuth.currentUser

            // Can only change OWN password directly
            if (isCurrentUser && currentUser != null) {
                Log.d(TAG, "Changing OWN password via Firebase Auth")
                currentUser.updatePassword(newPassword).await()
                Log.d(TAG, "✅ Password updated successfully")
                return Result.success(Unit)
            }

            // Cannot change other user's password without Admin SDK
            Log.w(TAG, "❌ Cannot change other user's password without Admin SDK")
            return Result.failure(Exception(
                "Cannot change another user's password.\n" +
                        "The user must change their own password."
            ))

        } catch (e: Exception) {
            Log.e(TAG, "Error resetting password", e)
            Result.failure(e)
        }
    }

    // ==================== PERMISSIONS ====================

    override suspend fun canManageStaff(): Boolean {
        // Master owner always can manage
        if (getCurrentUserId() == MASTER_OWNER_ID) return true
        val current = _currentStaff.value ?: authRepository.getCurrentStaff()
        val canManage = current?.getUserRole() != null && current.getUserRole()!!.level >= UserRole.ADMIN.level
        Log.d(TAG, "canManageStaff: $canManage (role: ${current?.getUserRole()})")
        return canManage
    }

    override suspend fun canEditStaff(staff: StaffEntity): Boolean {
        val currentAuthUid = getCurrentUserId()
        // Main owner can edit anyone
        if (currentAuthUid == MASTER_OWNER_ID) return true

        val current = _currentStaff.value ?: authRepository.getCurrentStaff() ?: return false
        val currentRole = current.getUserRole() ?: return false
        val targetRole = staff.getUserRole() ?: UserRole.USER

        return when (currentRole) {
            UserRole.OWNER -> targetRole != UserRole.OWNER || current.odidUserId == staff.odidUserId
            UserRole.ADMIN -> targetRole == UserRole.USER
            UserRole.USER -> false
        }
    }

    override suspend fun canDeactivateStaff(staff: StaffEntity): Boolean {
        val currentAuthUid = getCurrentUserId()
        if (staff.odidUserId == currentAuthUid) return false

        // Main owner can deactivate anyone
        if (currentAuthUid == MASTER_OWNER_ID) return true

        val current = _currentStaff.value ?: authRepository.getCurrentStaff() ?: return false
        if (current.odidUserId == staff.odidUserId) return false

        val currentRole = current.getUserRole() ?: return false
        val targetRole = staff.getUserRole() ?: UserRole.USER

        return when (currentRole) {
            UserRole.OWNER -> targetRole != UserRole.OWNER
            UserRole.ADMIN -> targetRole == UserRole.USER
            UserRole.USER -> false
        }
    }
}
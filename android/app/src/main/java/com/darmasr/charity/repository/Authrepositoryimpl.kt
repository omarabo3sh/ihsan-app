package com.darmasr.charity.repository

import android.util.Log
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.local.dao.StaffDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.CreateStaffRequest
import com.darmasr.charity.data.repository.LoginResult
import com.darmasr.charity.model.AuthState
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.CreateBranchRequest
import com.darmasr.charity.model.SelectedBranch
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.UserRole
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of AuthRepository
 *
 * SPRINT 14 UPDATE:
 * - Auto-branch selection for Admin/User
 * - Load FULL branch data including codeRangeStart/codeRangeEnd
 * - Force logout on account deactivation
 * - Real-time staff listener
 *
 * FIX: Made saveBranch, loadSavedBranch, clearSavedBranch suspend functions
 */
@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firebaseDatabase: FirebaseDatabase,
    private val staffDao: StaffDao,
    private val branchDao: BranchDao,
    private val sharedPreferencesHandler: SharedPreferencesHandler
) : AuthRepository {

    companion object {
        private const val TAG = "AuthRepositoryImpl"
        private const val STAFF_REF = "staff"
        private const val BRANCHES_REF = "branches"
        private const val EMAIL_DOMAIN = "@charity.local"

        // SharedPreferences keys for branch persistence
        private const val KEY_SELECTED_BRANCH_ID = "selected_branch_id"
        private const val KEY_SELECTED_BRANCH_NAME = "selected_branch_name"
        private const val KEY_SELECTED_BRANCH_NAME_AR = "selected_branch_name_ar"
        private const val KEY_SELECTED_BRANCH_CODE_START = "selected_branch_code_start"
        private const val KEY_SELECTED_BRANCH_CODE_END = "selected_branch_code_end"
        private const val KEY_SELECTED_BRANCH_PREFIX = "selected_branch_prefix"      // SPRINT 16
        private const val KEY_SELECTED_BRANCH_LOGO_URL = "selected_branch_logo_url"  // SPRINT 16
    }

    // Coroutine scope for background operations in listeners
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // ==================== STATE ====================

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    private val _currentStaff = MutableStateFlow<StaffEntity?>(null)
    private val _selectedBranch = MutableStateFlow<SelectedBranch?>(null)

    // Real-time listener for current staff
    private var currentStaffListener: ValueEventListener? = null
    private var cachedCurrentStaffKey: String? = null

    // ==================== AUTHENTICATION ====================

    override suspend fun login(username: String, password: String): LoginResult {
        return try {
            Log.d(TAG, "Attempting login for: $username")

            val email = username.lowercase().trim() + EMAIL_DOMAIN
            val result = firebaseAuth.signInWithEmailAndPassword(email, password).await()

            val user = result.user
            if (user == null) {
                Log.e(TAG, "Login failed: No user returned")
                return LoginResult.Error("Login failed", "فشل تسجيل الدخول")
            }

            Log.d(TAG, "Firebase Auth successful: ${user.uid}")

            // Get staff data from Firebase
            val staff = getStaffFromFirebase(user.uid, username)

            if (staff == null) {
                Log.e(TAG, "Staff not found in database")
                firebaseAuth.signOut()
                return LoginResult.Error("Account not found", "الحساب غير موجود")
            }

            if (!staff.isActive) {
                Log.e(TAG, "Staff account is deactivated")
                firebaseAuth.signOut()
                return LoginResult.Error("Account is deactivated", "الحساب معطل")
            }

            // Update last login
            updateLastLogin(staff.odidUserId)

            // Cache locally
            staffDao.insertStaff(staff)
            _currentStaff.value = staff
            _authState.value = AuthState.Authenticated(staff)

            // Start real-time listener
            startCurrentStaffListener()

            // ==================== SPRINT 14: Auto-select branch ====================
            autoSelectBranchIfNeeded(staff)
            // ======================================================================

            Log.d(TAG, "Login successful: ${staff.displayName}, role: ${staff.role}")
            LoginResult.Success(staff)

        } catch (e: Exception) {
            Log.e(TAG, "Login error", e)
            val message = when {
                e.message?.contains("password") == true -> "Invalid password"
                e.message?.contains("user") == true -> "User not found"
                e.message?.contains("network") == true -> "Network error"
                else -> e.message ?: "Login failed"
            }
            LoginResult.Error(message, getArabicError(message))
        }
    }

    // ==================== SPRINT 14: AUTO BRANCH SELECTION ====================

    /**
     * Auto-select branch for Admin/User based on their assigned branch
     * OWNER can choose branch manually (loads saved branch or shows selector)
     *
     * CRITICAL FIX: Load FULL branch data from Firebase including codeRangeStart/codeRangeEnd
     */
    private suspend fun autoSelectBranchIfNeeded(staff: StaffEntity) {
        val role = staff.getUserRole()

        when (role) {
            UserRole.OWNER -> {
                // Owner can choose - try to load saved branch
                Log.d(TAG, "👑 Owner logged in - loading saved branch or showing selector")
                loadSavedBranch()
            }

            UserRole.ADMIN, UserRole.USER -> {
                // Admin/User - auto-select their assigned branch (no choice)
                if (!staff.branchId.isNullOrBlank()) {
                    Log.d(TAG, "🔒 ${role?.name}: Loading full branch data for ${staff.branchId}")

                    // ==================== FIX: Load FULL branch data from Firebase ====================
                    try {
                        val branchSnapshot = firebaseDatabase.reference
                            .child(BRANCHES_REF)
                            .child(staff.branchId)
                            .get()
                            .await()

                        if (branchSnapshot.exists()) {
                            // Get code range from Firebase branch data
                            val codeStart = branchSnapshot.child("codeRangeStart").getValue(Int::class.java)
                                ?: branchSnapshot.child("codeRangeStart").getValue(Long::class.java)?.toInt()
                                ?: 0
                            val codeEnd = branchSnapshot.child("codeRangeEnd").getValue(Int::class.java)
                                ?: branchSnapshot.child("codeRangeEnd").getValue(Long::class.java)?.toInt()
                                ?: 0

                            val branchName = branchSnapshot.child("name").getValue(String::class.java)
                                ?: staff.branchName ?: "Unknown"
                            val branchNameAr = branchSnapshot.child("nameAr").getValue(String::class.java)
                                ?: staff.branchNameAr ?: staff.branchName

                            // SPRINT 16: Get prefix and logoUrl
                            val prefix = branchSnapshot.child("prefix").getValue(String::class.java) ?: ""
                            val logoUrl = branchSnapshot.child("logoUrl").getValue(String::class.java)

                            val assignedBranch = SelectedBranch(
                                branchId = staff.branchId,
                                name = branchName,
                                nameAr = branchNameAr,
                                prefix = prefix,
                                logoUrl = logoUrl,
                                codeRangeStart = codeStart,
                                codeRangeEnd = codeEnd
                            )
                            _selectedBranch.value = assignedBranch
                            saveBranch(assignedBranch)

                            Log.d(TAG, "✅ ${role?.name} auto-selected branch: $branchName ($codeStart-$codeEnd) logo: ${logoUrl?.take(30) ?: "none"}")
                        } else {
                            // Branch not found in Firebase - log error and use fallback
                            Log.e(TAG, "❌ Branch '${staff.branchId}' NOT FOUND in Firebase /branches collection!")
                            Log.e(TAG, "   Please add this branch to Firebase with codeRangeStart and codeRangeEnd")

                            // Fallback to staff data (will have 0-0 range which won't filter correctly)
                            val assignedBranch = SelectedBranch(
                                branchId = staff.branchId,
                                name = staff.branchName ?: "Unknown",
                                nameAr = staff.branchNameAr ?: staff.branchName,
                                codeRangeStart = 0,
                                codeRangeEnd = 0
                            )
                            _selectedBranch.value = assignedBranch
                            saveBranch(assignedBranch)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "❌ Error loading branch data for ${staff.branchId}", e)
                        // Fallback
                        val assignedBranch = SelectedBranch(
                            branchId = staff.branchId,
                            name = staff.branchName ?: "Unknown",
                            nameAr = staff.branchNameAr ?: staff.branchName,
                            codeRangeStart = 0,
                            codeRangeEnd = 0
                        )
                        _selectedBranch.value = assignedBranch
                        saveBranch(assignedBranch)
                    }
                    // ==============================================================================
                } else {
                    Log.w(TAG, "⚠️ ${role?.name} has no assigned branch!")
                }
            }

            null -> {
                // Unknown role - treat as USER
                Log.w(TAG, "Unknown role for ${staff.displayName} - treating as USER")
                if (!staff.branchId.isNullOrBlank()) {
                    loadBranchDataAndSelect(staff.branchId, staff.branchName, staff.branchNameAr)
                }
            }
        }
    }

    /**
     * Helper to load branch data and select it
     */
    private suspend fun loadBranchDataAndSelect(branchId: String, fallbackName: String?, fallbackNameAr: String?) {
        try {
            val branchSnapshot = firebaseDatabase.reference
                .child(BRANCHES_REF)
                .child(branchId)
                .get()
                .await()

            val codeStart = branchSnapshot.child("codeRangeStart").getValue(Int::class.java)
                ?: branchSnapshot.child("codeRangeStart").getValue(Long::class.java)?.toInt()
                ?: 0
            val codeEnd = branchSnapshot.child("codeRangeEnd").getValue(Int::class.java)
                ?: branchSnapshot.child("codeRangeEnd").getValue(Long::class.java)?.toInt()
                ?: 0

            // SPRINT 16: Get prefix and logoUrl
            val prefix = branchSnapshot.child("prefix").getValue(String::class.java) ?: ""
            val logoUrl = branchSnapshot.child("logoUrl").getValue(String::class.java)

            val assignedBranch = SelectedBranch(
                branchId = branchId,
                name = branchSnapshot.child("name").getValue(String::class.java) ?: fallbackName ?: "Unknown",
                nameAr = branchSnapshot.child("nameAr").getValue(String::class.java) ?: fallbackNameAr ?: fallbackName,
                prefix = prefix,
                logoUrl = logoUrl,
                codeRangeStart = codeStart,
                codeRangeEnd = codeEnd
            )
            _selectedBranch.value = assignedBranch
            saveBranch(assignedBranch)

            Log.d(TAG, "Branch loaded: ${assignedBranch.name} ($codeStart-$codeEnd) logo: ${logoUrl?.take(30) ?: "none"}")
        } catch (e: Exception) {
            Log.e(TAG, "Error loading branch $branchId", e)
        }
    }

    /**
     * Save selected branch to SharedPreferences
     * FIX: Made suspend to call suspend SharedPreferencesHandler methods
     */
    private suspend fun saveBranch(branch: SelectedBranch) {
        try {
            sharedPreferencesHandler.putString(KEY_SELECTED_BRANCH_ID, branch.branchId)
            sharedPreferencesHandler.putString(KEY_SELECTED_BRANCH_NAME, branch.name)
            sharedPreferencesHandler.putString(KEY_SELECTED_BRANCH_NAME_AR, branch.nameAr ?: branch.name)
            sharedPreferencesHandler.putInt(KEY_SELECTED_BRANCH_CODE_START, branch.codeRangeStart)
            sharedPreferencesHandler.putInt(KEY_SELECTED_BRANCH_CODE_END, branch.codeRangeEnd)
            // SPRINT 16: Save prefix and logoUrl
            sharedPreferencesHandler.putString(KEY_SELECTED_BRANCH_PREFIX, branch.prefix)
            sharedPreferencesHandler.putString(KEY_SELECTED_BRANCH_LOGO_URL, branch.logoUrl ?: "")
            Log.d(TAG, "💾 Saved branch: ${branch.name} (${branch.codeRangeStart}-${branch.codeRangeEnd}) logo: ${branch.logoUrl?.take(30) ?: "none"}")
        } catch (e: Exception) {
            Log.e(TAG, "Error saving branch", e)
        }
    }

    /**
     * Load saved branch from SharedPreferences
     * FIX: Made suspend to call suspend SharedPreferencesHandler methods
     */
    private suspend fun loadSavedBranch() {
        try {
            val branchId = sharedPreferencesHandler.getString(KEY_SELECTED_BRANCH_ID, "")
            val name = sharedPreferencesHandler.getString(KEY_SELECTED_BRANCH_NAME, "")

            if (branchId.isNotBlank() && name.isNotBlank()) {
                // SPRINT 16: Load prefix and logoUrl
                val prefix = sharedPreferencesHandler.getString(KEY_SELECTED_BRANCH_PREFIX, "")
                val logoUrl = sharedPreferencesHandler.getString(KEY_SELECTED_BRANCH_LOGO_URL, "")

                val branch = SelectedBranch(
                    branchId = branchId,
                    name = name,
                    nameAr = sharedPreferencesHandler.getString(KEY_SELECTED_BRANCH_NAME_AR, name),
                    prefix = prefix,
                    logoUrl = logoUrl.takeIf { it.isNotBlank() },  // Convert empty to null
                    codeRangeStart = sharedPreferencesHandler.getInt(KEY_SELECTED_BRANCH_CODE_START, 0),
                    codeRangeEnd = sharedPreferencesHandler.getInt(KEY_SELECTED_BRANCH_CODE_END, 0)
                )
                _selectedBranch.value = branch
                Log.d(TAG, "📂 Loaded saved branch: ${branch.name} (${branch.codeRangeStart}-${branch.codeRangeEnd}) logo: ${branch.logoUrl?.take(30) ?: "none"}")
            } else {
                Log.d(TAG, "📂 No saved branch found - will show selector")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading saved branch", e)
        }
    }

    /**
     * Clear saved branch (on logout)
     * FIX: Made suspend to call suspend SharedPreferencesHandler methods
     */
    private suspend fun clearSavedBranch() {
        try {
            sharedPreferencesHandler.putString(KEY_SELECTED_BRANCH_ID, "")
            sharedPreferencesHandler.putString(KEY_SELECTED_BRANCH_NAME, "")
            sharedPreferencesHandler.putString(KEY_SELECTED_BRANCH_NAME_AR, "")
            sharedPreferencesHandler.putInt(KEY_SELECTED_BRANCH_CODE_START, 0)
            sharedPreferencesHandler.putInt(KEY_SELECTED_BRANCH_CODE_END, 0)
            Log.d(TAG, "🗑️ Cleared saved branch")
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing saved branch", e)
        }
    }

    // ======================================================================

    override suspend fun logout() {
        try {
            Log.d(TAG, "Logging out")

            // Stop listener
            stopCurrentStaffListener()

            // Sign out
            firebaseAuth.signOut()

            // Clear state
            _currentStaff.value = null
            _selectedBranch.value = null
            _authState.value = AuthState.NotAuthenticated
            cachedCurrentStaffKey = null

            // SPRINT 14: Clear saved branch
            clearSavedBranch()

            Log.d(TAG, "Logout successful")
        } catch (e: Exception) {
            Log.e(TAG, "Logout error", e)
        }
    }

    override fun isLoggedIn(): Boolean {
        return firebaseAuth.currentUser != null
    }

    override suspend fun checkAuthState() {
        try {
            val user = firebaseAuth.currentUser
            if (user == null) {
                _authState.value = AuthState.NotAuthenticated
                return
            }

            val staff = getStaffFromFirebase(user.uid, user.email?.substringBefore("@"))

            if (staff == null || !staff.isActive) {
                logout()
                return
            }

            _currentStaff.value = staff
            _authState.value = AuthState.Authenticated(staff)

            // Start listener
            startCurrentStaffListener()

            // SPRINT 14: Auto-select branch on app restart
            autoSelectBranchIfNeeded(staff)

        } catch (e: Exception) {
            Log.e(TAG, "Error checking auth state", e)
            _authState.value = AuthState.Error(e.message ?: "Unknown error")
        }
    }

    override suspend fun getCurrentStaff(): StaffEntity? {
        return _currentStaff.value
    }

    override fun getCurrentStaffFlow(): Flow<StaffEntity?> = _currentStaff.asStateFlow()

    override fun getAuthStateFlow(): Flow<AuthState> = _authState.asStateFlow()

    // ==================== REAL-TIME STAFF LISTENER ====================

    override fun startCurrentStaffListener() {
        val currentUser = firebaseAuth.currentUser
        if (currentUser == null) {
            Log.w(TAG, "No current user, cannot start staff listener")
            return
        }

        Log.d(TAG, "Starting current staff listener for: ${currentUser.uid}")

        // Stop existing listener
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

                    if (staffKey == uid ||
                        staffOdidUserId == uid ||
                        staffUsername?.equals(username, ignoreCase = true) == true) {

                        foundStaff = parseStaffFromSnapshot(staffKey, child)
                        foundKey = staffKey
                        return@forEach
                    }
                }

                if (foundStaff != null) {
                    Log.d(TAG, "✅ Staff updated via listener: ${foundStaff?.displayName}, role: ${foundStaff?.role}, active: ${foundStaff?.isActive}")
                    cachedCurrentStaffKey = foundKey

                    val previousStaff = _currentStaff.value
                    _currentStaff.value = foundStaff

                    // Update auth state
                    if (foundStaff?.isActive == true) {
                        _authState.value = AuthState.Authenticated(foundStaff!!)

                        // SPRINT 14: Re-check branch assignment if changed
                        val role = foundStaff?.getUserRole()
                        if (role != UserRole.OWNER) {
                            val previousBranchId = previousStaff?.branchId
                            val newBranchId = foundStaff?.branchId

                            if (previousBranchId != newBranchId && !newBranchId.isNullOrBlank()) {
                                // Branch assignment changed by owner - load FULL branch data
                                Log.d(TAG, "🔄 Branch assignment changed: $previousBranchId -> $newBranchId")

                                // Load full branch data in background
                                repositoryScope.launch {
                                    loadBranchDataAndSelect(
                                        newBranchId,
                                        foundStaff?.branchName,
                                        foundStaff?.branchNameAr
                                    )
                                }
                            }
                        }
                    } else {
                        // Account was deactivated - will trigger force logout in HomeScreen
                        Log.w(TAG, "⚠️ Account deactivated via listener, setting NotAuthenticated")
                        _authState.value = AuthState.NotAuthenticated
                    }
                } else {
                    Log.w(TAG, "❌ Current staff not found in listener data")
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Staff listener cancelled: ${error.message}")
            }
        }

        firebaseDatabase.reference
            .child(STAFF_REF)
            .addValueEventListener(currentStaffListener!!)

        Log.d(TAG, "Staff listener attached")
    }

    override fun stopCurrentStaffListener() {
        currentStaffListener?.let { listener ->
            firebaseDatabase.reference
                .child(STAFF_REF)
                .removeEventListener(listener)
            Log.d(TAG, "Staff listener removed")
        }
        currentStaffListener = null
    }

    // ==================== BRANCH SELECTION ====================

    override suspend fun setSelectedBranch(branch: SelectedBranch) {
        // SPRINT 14: Only OWNER can change branch
        val currentStaff = _currentStaff.value
        if (currentStaff != null && !currentStaff.canSwitchBranch()) {
            Log.w(TAG, "⚠️ Non-owner trying to change branch - ignoring")
            return
        }

        _selectedBranch.value = branch
        saveBranch(branch)
        Log.d(TAG, "Selected branch: ${branch.name} (${branch.codeRangeStart}-${branch.codeRangeEnd})")
    }

    override fun getSelectedBranchFlow(): Flow<SelectedBranch?> = _selectedBranch.asStateFlow()

    override suspend fun getSelectedBranch(): SelectedBranch? = _selectedBranch.value

    // ==================== STAFF MANAGEMENT ====================

    override suspend fun createStaff(request: CreateStaffRequest): Result<StaffEntity> {
        return try {
            val currentStaff = getCurrentStaff()
            val currentRole = currentStaff?.getUserRole()

            // Permission check: Only Owner and Admin can create staff
            if (currentRole != UserRole.OWNER && currentRole != UserRole.ADMIN) {
                return Result.failure(Exception("Only owner or admin can create staff"))
            }

            // Admin cannot create Owner accounts
            if (currentRole == UserRole.ADMIN && request.role == UserRole.OWNER) {
                Log.w(TAG, "🚫 Admin attempted to create Owner account")
                return Result.failure(Exception("Admin cannot create owner accounts"))
            }

            Log.d(TAG, "Creating staff: ${request.username} by ${currentStaff?.displayName} (${currentRole?.name})")
            val email = request.username.lowercase().trim() + EMAIL_DOMAIN

            // Create Firebase Auth account
            val authResult = firebaseAuth.createUserWithEmailAndPassword(email, request.password).await()
            val user = authResult.user ?: throw Exception("Failed to create user")

            Log.d(TAG, "Firebase Auth user created: ${user.uid}")

            val newStaff = StaffEntity(
                odidUserId = user.uid,
                username = request.username,
                displayName = request.displayName,
                displayNameAr = request.displayNameAr,
                role = request.role.name,
                branchId = request.branchId,
                branchName = request.branchName,
                isActive = true,
                createdBy = currentStaff.odidUserId,
                createdByName = currentStaff.displayName,
                createdAt = System.currentTimeMillis()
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
                "branchNameAr" to newStaff.branchNameAr,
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

            Log.d(TAG, "Staff saved to Firebase")
            staffDao.insertStaff(newStaff)

            Result.success(newStaff)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating staff", e)
            Result.failure(e)
        }
    }

    override suspend fun updateStaff(staff: StaffEntity): Result<Unit> {
        return try {
            val currentStaff = getCurrentStaff()
            val currentRole = currentStaff?.getUserRole()

            // Permission check: Only Owner and Admin can update staff
            if (currentRole != UserRole.OWNER && currentRole != UserRole.ADMIN) {
                return Result.failure(Exception("Only owner or admin can update staff"))
            }

            // SECURITY: Fetch the target staff's current role from Firebase to prevent tampering
            val targetStaffSnapshot = firebaseDatabase.reference
                .child(STAFF_REF)
                .child(staff.odidUserId)
                .get()
                .await()

            val targetCurrentRole = targetStaffSnapshot.child("role").getValue(String::class.java)
                ?: targetStaffSnapshot.child("userRole").getValue(String::class.java)
            val isTargetOwner = targetCurrentRole?.equals("owner", ignoreCase = true) == true

            // SECURITY: Admin cannot edit Owner accounts
            if (currentRole == UserRole.ADMIN && isTargetOwner) {
                Log.w(TAG, "🚫 Admin attempted to edit owner account: ${staff.odidUserId}")
                return Result.failure(Exception("Admin cannot edit owner accounts"))
            }

            // SECURITY: Owner cannot edit OTHER owner accounts (can only edit self)
            if (currentRole == UserRole.OWNER && isTargetOwner &&
                currentStaff?.odidUserId != staff.odidUserId) {
                Log.w(TAG, "🚫 Owner attempted to edit another owner account: ${staff.odidUserId}")
                return Result.failure(Exception("Cannot edit another owner account"))
            }

            // SECURITY: Prevent promoting someone to owner (only existing owners can be owners)
            if (staff.role.equals("owner", ignoreCase = true) && !isTargetOwner) {
                Log.w(TAG, "🚫 Attempted to promote staff to owner: ${staff.odidUserId}")
                return Result.failure(Exception("Cannot promote staff to owner role"))
            }

            // SECURITY: Admin cannot change someone's role to Owner
            if (currentRole == UserRole.ADMIN && staff.role.equals("owner", ignoreCase = true)) {
                Log.w(TAG, "🚫 Admin attempted to set role to owner: ${staff.odidUserId}")
                return Result.failure(Exception("Admin cannot set owner role"))
            }

            Log.d(TAG, "Updating staff: ${staff.odidUserId} by ${currentStaff?.displayName} (${currentRole?.name})")

            val staffData = mapOf(
                "odidUserId" to staff.odidUserId,
                "username" to staff.username,
                "displayName" to staff.displayName,
                "displayNameAr" to staff.displayNameAr,
                "role" to staff.role,
                "userRole" to staff.role,
                "branchId" to staff.branchId,
                "branchName" to staff.branchName,
                "branchNameAr" to staff.branchNameAr,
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

    override suspend fun deactivateStaff(odidUserId: String): Result<Unit> {
        return try {
            val currentStaff = getCurrentStaff()
            if (currentStaff?.getUserRole() != UserRole.OWNER) {
                return Result.failure(Exception("Only owner can deactivate staff"))
            }

            if (currentStaff.odidUserId == odidUserId) {
                return Result.failure(Exception("Cannot deactivate yourself"))
            }

            Log.d(TAG, "🔴 Deactivating staff: $odidUserId")

            val updates = mapOf<String, Any>(
                "isActive" to false,
                "active" to false,
                "updatedAt" to System.currentTimeMillis()
            )

            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(odidUserId)
                .updateChildren(updates)
                .await()

            Log.d(TAG, "✅ Staff deactivated in Firebase")
            staffDao.setStaffActive(odidUserId, false)

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error deactivating staff", e)
            Result.failure(e)
        }
    }

    override suspend fun reactivateStaff(odidUserId: String): Result<Unit> {
        return try {
            val currentStaff = getCurrentStaff()
            if (currentStaff?.getUserRole() != UserRole.OWNER) {
                return Result.failure(Exception("Only owner can reactivate staff"))
            }

            Log.d(TAG, "🟢 Reactivating staff: $odidUserId")

            val updates = mapOf<String, Any>(
                "isActive" to true,
                "active" to true,
                "updatedAt" to System.currentTimeMillis()
            )

            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(odidUserId)
                .updateChildren(updates)
                .await()

            Log.d(TAG, "✅ Staff reactivated in Firebase")
            staffDao.setStaffActive(odidUserId, true)

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error reactivating staff", e)
            Result.failure(e)
        }
    }

    override suspend fun resetStaffPassword(
        odidUserId: String,
        newPassword: String,
        isCurrentUser: Boolean
    ): Result<Unit> {
        return try {
            Log.d(TAG, "Resetting password for: $odidUserId, isCurrentUser: $isCurrentUser")

            if (newPassword.length < 6) {
                return Result.failure(Exception("Password must be at least 6 characters"))
            }

            val currentUser = firebaseAuth.currentUser

            // Can only change OWN password directly via Firebase Auth
            val currentStaffId = _currentStaff.value?.odidUserId
            val isChangingOwnPassword = isCurrentUser ||
                    currentUser?.uid == odidUserId ||
                    currentStaffId == odidUserId

            if (isChangingOwnPassword && currentUser != null) {
                Log.d(TAG, "Changing OWN password via Firebase Auth")
                currentUser.updatePassword(newPassword).await()
                Log.d(TAG, "✅ Password updated successfully")
                return Result.success(Unit)
            }

            // Cannot change other user's password without Admin SDK
            Log.w(TAG, "❌ Cannot change other user's password without Admin SDK")
            return Result.failure(Exception(
                "Cannot change another user's password directly.\n\n" +
                        "Firebase limitation: Only the logged-in user can change their own password.\n\n" +
                        "The user must change their own password, or you need a backend server with Firebase Admin SDK."
            ))

        } catch (e: Exception) {
            Log.e(TAG, "Error resetting password", e)

            val message = when {
                e.message?.contains("requires-recent-login") == true ->
                    "Session expired. Please logout and login again, then try."
                e.message?.contains("weak-password") == true ->
                    "Password is too weak. Use at least 6 characters."
                else -> e.message ?: "Password reset failed"
            }

            Result.failure(Exception(message))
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

    // ==================== BRANCH MANAGEMENT ====================

    override suspend fun getAllBranches(): List<BranchEntity> {
        return try {
            val snapshot = firebaseDatabase.reference
                .child(BRANCHES_REF)
                .get()
                .await()

            val branchList = mutableListOf<BranchEntity>()
            snapshot.children.forEach { child ->
                parseBranchFromSnapshot(child)?.let { branch ->
                    branchList.add(branch)
                }
            }

            Log.d(TAG, "Got ${branchList.size} branches from Firebase")
            branchDao.insertAllBranches(branchList)
            branchList.sortedBy { it.name }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting branches", e)
            branchDao.getAllBranches()
        }
    }

    /**
     * Parse branch from Firebase snapshot with proper type handling
     */
    private fun parseBranchFromSnapshot(snapshot: DataSnapshot): BranchEntity? {
        return try {
            val branchId = snapshot.key ?: return null

            val name = snapshot.child("name").getValue(String::class.java) ?: ""
            val nameAr = snapshot.child("nameAr").getValue(String::class.java)
            val prefix = snapshot.child("prefix").getValue(String::class.java) ?: ""
            val address = snapshot.child("address").getValue(String::class.java)
            val addressAr = snapshot.child("addressAr").getValue(String::class.java)

            // Handle codeRangeStart/End - could be Int or Long
            val codeRangeStart = snapshot.child("codeRangeStart").getValue(Int::class.java)
                ?: snapshot.child("codeRangeStart").getValue(Long::class.java)?.toInt()
                ?: 0
            val codeRangeEnd = snapshot.child("codeRangeEnd").getValue(Int::class.java)
                ?: snapshot.child("codeRangeEnd").getValue(Long::class.java)?.toInt()
                ?: 0

            val nextCode = snapshot.child("nextCode").getValue(Int::class.java)
                ?: snapshot.child("nextCode").getValue(Long::class.java)?.toInt()
                ?: codeRangeStart

            val isActive = snapshot.child("isActive").getValue(Boolean::class.java)
                ?: snapshot.child("active").getValue(Boolean::class.java)
                ?: true

            val createdAt = snapshot.child("createdAt").getValue(Long::class.java)

            val logoUrl = snapshot.child("logoUrl").getValue(String::class.java)

            BranchEntity(
                branchId = branchId,
                name = name,
                nameAr = nameAr,
                prefix = prefix,
                address = address,
                addressAr = addressAr,
                codeRangeStart = codeRangeStart,
                codeRangeEnd = codeRangeEnd,
                nextCode = nextCode,
                isActive = isActive,
                createdAt = createdAt,
                logoUrl = logoUrl
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing branch: ${snapshot.key}", e)
            null
        }
    }

    override fun getBranchesFlow(): Flow<List<BranchEntity>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val branchList = mutableListOf<BranchEntity>()
                snapshot.children.forEach { child ->
                    parseBranchFromSnapshot(child)?.let { branch ->
                        branchList.add(branch)
                    }
                }
                trySend(branchList.sortedBy { it.name })
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Branch listener cancelled: ${error.message}")
            }
        }

        firebaseDatabase.reference
            .child(BRANCHES_REF)
            .addValueEventListener(listener)

        awaitClose {
            firebaseDatabase.reference
                .child(BRANCHES_REF)
                .removeEventListener(listener)
        }
    }

    override suspend fun getBranchById(branchId: String): BranchEntity? {
        return try {
            val snapshot = firebaseDatabase.reference
                .child(BRANCHES_REF)
                .child(branchId)
                .get()
                .await()

            parseBranchFromSnapshot(snapshot)
        } catch (e: Exception) {
            Log.e(TAG, "Error getting branch: $branchId", e)
            branchDao.getBranchById(branchId)
        }
    }

    override suspend fun getBranchByCode(code: Int): BranchEntity? {
        return try {
            val branches = getAllBranches()
            branches.find { branch ->
                code >= branch.codeRangeStart && code <= branch.codeRangeEnd
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting branch by code: $code", e)
            null
        }
    }

    override suspend fun createBranch(request: CreateBranchRequest): Result<BranchEntity> {
        return try {
            val currentStaff = getCurrentStaff()
            if (currentStaff?.getUserRole() != UserRole.OWNER) {
                return Result.failure(Exception("Only owner can create branches"))
            }

            Log.d(TAG, "Creating branch: ${request.name}")

            // Use provided branchId or generate one
            val branchId = request.branchId.ifBlank {
                firebaseDatabase.reference
                    .child(BRANCHES_REF)
                    .push()
                    .key ?: throw Exception("Failed to generate branch ID")
            }

            val newBranch = BranchEntity(
                branchId = branchId,
                name = request.name,
                nameAr = request.nameAr,
                prefix = request.prefix,
                nextCode = request.startingCode,
                address = request.address,
                addressAr = request.addressAr,
                codeRangeStart = request.codeRangeStart,
                codeRangeEnd = request.codeRangeEnd,
                isActive = true,
                createdAt = System.currentTimeMillis(),
                createdBy = currentStaff.odidUserId,
                createdByName = currentStaff.displayName
            )

            firebaseDatabase.reference
                .child(BRANCHES_REF)
                .child(branchId)
                .setValue(newBranch)
                .await()

            Log.d(TAG, "Branch created: $branchId")
            branchDao.insertBranch(newBranch)

            Result.success(newBranch)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating branch", e)
            Result.failure(e)
        }
    }

    override suspend fun updateBranch(branch: BranchEntity): Result<Unit> {
        return try {
            val currentStaff = getCurrentStaff()
            if (currentStaff?.getUserRole() != UserRole.OWNER) {
                return Result.failure(Exception("Only owner can update branches"))
            }

            Log.d(TAG, "Updating branch: ${branch.branchId}")

            firebaseDatabase.reference
                .child(BRANCHES_REF)
                .child(branch.branchId)
                .setValue(branch)
                .await()

            Log.d(TAG, "Branch updated")
            branchDao.updateBranch(branch)

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating branch", e)
            Result.failure(e)
        }
    }

    override suspend fun deactivateBranch(branchId: String): Result<Unit> {
        return try {
            val currentStaff = getCurrentStaff()
            if (currentStaff?.getUserRole() != UserRole.OWNER) {
                return Result.failure(Exception("Only owner can deactivate branches"))
            }

            Log.d(TAG, "Deactivating branch: $branchId")

            firebaseDatabase.reference
                .child(BRANCHES_REF)
                .child(branchId)
                .child("isActive")
                .setValue(false)
                .await()

            Log.d(TAG, "Branch deactivated")

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error deactivating branch", e)
            Result.failure(e)
        }
    }

    // ==================== HELPER METHODS ====================

    private suspend fun getStaffFromFirebase(uid: String, username: String?): StaffEntity? {
        return try {
            // Try direct lookup first
            val directSnapshot = firebaseDatabase.reference
                .child(STAFF_REF)
                .child(uid)
                .get()
                .await()

            if (directSnapshot.exists()) {
                return parseStaffFromSnapshot(uid, directSnapshot)
            }

            // Search by username
            if (username != null) {
                val allSnapshot = firebaseDatabase.reference
                    .child(STAFF_REF)
                    .get()
                    .await()

                allSnapshot.children.forEach { child ->
                    val staffUsername = child.child("username").getValue(String::class.java)
                    val staffOdidUserId = child.child("odidUserId").getValue(String::class.java)

                    if (staffUsername?.equals(username, ignoreCase = true) == true ||
                        staffOdidUserId == uid) {
                        return parseStaffFromSnapshot(child.key ?: "", child)
                    }
                }
            }

            null
        } catch (e: Exception) {
            Log.e(TAG, "Error getting staff from Firebase", e)
            null
        }
    }

    private fun parseStaffFromSnapshot(key: String, snapshot: DataSnapshot): StaffEntity? {
        return try {
            val username = snapshot.child("username").getValue(String::class.java) ?: ""
            val displayName = snapshot.child("displayName").getValue(String::class.java) ?: username
            val displayNameAr = snapshot.child("displayNameAr").getValue(String::class.java)

            // Handle role/userRole inconsistency
            val role = snapshot.child("role").getValue(String::class.java)
                ?: snapshot.child("userRole").getValue(String::class.java)
                ?: "USER"

            // Handle active/isActive inconsistency
            val isActive = snapshot.child("isActive").getValue(Boolean::class.java)
                ?: snapshot.child("active").getValue(Boolean::class.java)
                ?: true

            // Branch fields
            val branchId = snapshot.child("branchId").getValue(String::class.java)
            val branchName = snapshot.child("branchName").getValue(String::class.java)
            val branchNameAr = snapshot.child("branchNameAr").getValue(String::class.java)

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
                branchNameAr = branchNameAr,
                isActive = isActive,
                createdAt = createdAt,
                updatedAt = lastLoginAt
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing staff: $key", e)
            null
        }
    }

    private suspend fun updateLastLogin(odidUserId: String) {
        try {
            firebaseDatabase.reference
                .child(STAFF_REF)
                .child(odidUserId)
                .child("lastLoginAt")
                .setValue(System.currentTimeMillis())
                .await()
        } catch (e: Exception) {
            Log.e(TAG, "Error updating last login", e)
        }
    }

    private fun getArabicError(englishError: String): String {
        return when {
            englishError.contains("password", ignoreCase = true) -> "كلمة المرور غير صحيحة"
            englishError.contains("user", ignoreCase = true) -> "المستخدم غير موجود"
            englishError.contains("network", ignoreCase = true) -> "خطأ في الاتصال"
            englishError.contains("deactivated", ignoreCase = true) -> "الحساب معطل"
            else -> "فشل تسجيل الدخول"
        }
    }
}
package com.darmasr.charity.ui.viewmodels

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.local.dao.GroupDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.data.repository.UpdateDataSourceRepository
import com.darmasr.charity.model.AttendanceEntity
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.BranchSummary
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.GroupMemberEntity
import com.darmasr.charity.ui.usecases.UploadImageUseCase
import com.darmasr.charity.util.CodeParser
import com.google.firebase.database.FirebaseDatabase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * ViewModel for Update User Screen with Sprint 13 fullCode & branch support.
 * Supports manual code entry like AddUserScreen.
 *
 * Data Sources:
 * - Beneficiaries: Google Sheets → synced to Room every 10 seconds
 * - Branches: Firebase → synced to Room
 * - Validation: Room (local cache of Sheets data)
 *
 * SPRINT 15-17 UPDATE: Uses odooId instead of id for all comparisons
 * because BeneficiaryEntity now uses fullCode as primary key.
 *
 * FIX: checkFullCodeExistsWithUser now correctly handles different prefixes.
 * SEEC261170 is NOT a duplicate of DMQ261170 (different branches).
 */
@HiltViewModel
class UpdateUserViewModel @Inject constructor(
    private val beneficiariesListDao: BeneficiariesListDao,
    private val attendanceLogDao: AttendanceLogDao,
    private val groupDao: GroupDao,
    private val branchDao: BranchDao,
    private val updateDataSourceRepository: UpdateDataSourceRepository,
    private val remoteDataSource: RemoteDataSource,
    private val uploadImageUseCase: UploadImageUseCase,
    private val authRepository: AuthRepository,
    private val firebaseDatabase: FirebaseDatabase
) : ViewModel() {

    companion object {
        private const val TAG = "UpdateUserViewModel"
    }

    enum class SearchType { CODE, FULL_CODE, NATIONAL_ID, NAME }  // Added NAME

    // ==================== GROUP STATE ====================
    private val _groups = MutableStateFlow<List<GroupEntity>>(emptyList())
    val groups: StateFlow<List<GroupEntity>> = _groups.asStateFlow()

    private val _isLoadingGroups = MutableStateFlow(false)
    val isLoadingGroups: StateFlow<Boolean> = _isLoadingGroups.asStateFlow()

    // ==================== BRANCH STATE ====================
    private val _branches = MutableStateFlow<List<BranchSummary>>(emptyList())
    val branches: StateFlow<List<BranchSummary>> = _branches.asStateFlow()

    private val _isLoadingBranches = MutableStateFlow(false)
    val isLoadingBranches: StateFlow<Boolean> = _isLoadingBranches.asStateFlow()

    private val _previewCode = MutableStateFlow<String?>(null)
    val previewCode: StateFlow<String?> = _previewCode.asStateFlow()

    // ==================== TRACKING ====================
    private fun getCurrentTimestamp(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
    }

    private suspend fun getUpdatedByInfo(): Pair<String?, String?> {
        return try {
            val staff = authRepository.getCurrentStaff()
            staff?.odidUserId to staff?.displayName
        } catch (e: Exception) {
            null to null
        }
    }

    // ==================== BRANCH FUNCTIONS ====================

    fun loadBranches() {
        viewModelScope.launch {
            _isLoadingBranches.value = true
            try {
                syncBranchesFromFirebase()
                val branchList = withContext(Dispatchers.IO) {
                    branchDao.getAllActiveBranches().map { BranchSummary.fromEntity(it) }
                }
                _branches.value = branchList
            } catch (e: Exception) {
                Log.e(TAG, "Error loading branches", e)
            } finally {
                _isLoadingBranches.value = false
            }
        }
    }

    private suspend fun syncBranchesFromFirebase() {
        try {
            val snapshot = firebaseDatabase.reference.child("branches").get().await()
            val branches = snapshot.children.mapNotNull { child ->
                try {
                    val branchId = child.key ?: return@mapNotNull null
                    BranchEntity(
                        branchId = branchId,
                        name = child.child("name").getValue(String::class.java) ?: "",
                        nameAr = child.child("nameAr").getValue(String::class.java),
                        prefix = child.child("prefix").getValue(String::class.java) ?: "",
                        nextCode = child.child("nextCode").getValue(Int::class.java) ?: 1,
                        isActive = child.child("isActive").getValue(Boolean::class.java) ?: true,
                        sortOrder = child.child("sortOrder").getValue(Int::class.java) ?: 0
                    )
                } catch (e: Exception) { null }
            }
            if (branches.isNotEmpty()) {
                withContext(Dispatchers.IO) { branchDao.insertAllBranches(branches) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing branches", e)
        }
    }

    fun loadPreviewCode(branchId: String) {
        viewModelScope.launch {
            try {
                val branch = withContext(Dispatchers.IO) { branchDao.getBranchById(branchId) }
                _previewCode.value = branch?.generateNextFullCode()
            } catch (e: Exception) {
                _previewCode.value = null
            }
        }
    }

    suspend fun getUserBranchSummary(branchId: String?): BranchSummary? {
        if (branchId.isNullOrBlank()) return null
        return withContext(Dispatchers.IO) {
            branchDao.getBranchById(branchId)?.let { BranchSummary.fromEntity(it) }
        }
    }

    /**
     * Generate and reserve code from branch - loops until finding available code
     */
    suspend fun generateAndReserveCode(branchId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val branch = branchDao.getBranchById(branchId) ?: return@withContext null
                if (branch.prefix.isBlank()) return@withContext null

                var candidateCode = branch.nextCode
                var fullCode = branch.generateFullCode(candidateCode)
                var attempts = 0

                // Loop until we find a code that doesn't exist in Room
                while (attempts < 100) {
                    // SPRINT 15-17: Check by fullCode (primary key) and odooId
                    val existsInRoom = beneficiariesListDao.findByFullCode(fullCode) != null ||
                            beneficiariesListDao.findByOdooId(candidateCode) != null

                    if (!existsInRoom) break // Found available code

                    candidateCode++
                    fullCode = branch.generateFullCode(candidateCode)
                    attempts++
                }

                if (attempts >= 100) {
                    Log.e(TAG, "Could not find available code after 100 attempts")
                    return@withContext null
                }

                // Reserve: update nextCode in Room and Firebase
                val newNextCode = candidateCode + 1
                branchDao.updateNextCode(branchId, newNextCode)

                try {
                    firebaseDatabase.reference.child("branches").child(branchId)
                        .child("nextCode").setValue(newNextCode).await()
                } catch (e: Exception) {
                    Log.e(TAG, "Error syncing nextCode to Firebase", e)
                }

                _previewCode.value = branch.generateFullCode(newNextCode)
                fullCode
            } catch (e: Exception) {
                Log.e(TAG, "Error generating code", e)
                null
            }
        }
    }

    // ==================== MANUAL CODE VALIDATION ====================

    /**
     * Validate manual code entry - checks if code already exists in Room
     * @param fullCode The full code to validate (e.g., "DMQ260001")
     * @param excludeUserId User ID (odooId) to exclude from check (current user being edited)
     * @param onResult Callback with (isValid, errorMessage)
     */
    fun validateManualCode(
        fullCode: String,
        excludeUserId: Int? = null,
        onResult: (isValid: Boolean, errorMessage: String?) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val normalized = fullCode.uppercase().trim()

                // Check format
                val codeParts = CodeParser.parse(normalized)
                if (codeParts == null) {
                    onResult(false, "Invalid code format. Expected: PREFIX + NUMBER (e.g., DMQ260001)")
                    return@launch
                }

                // Check if prefix matches a valid branch
                val prefix = codeParts.prefix
                if (prefix.isNullOrBlank()) {
                    onResult(false, "Invalid code format - missing prefix")
                    return@launch
                }
                val matchingBranch = withContext(Dispatchers.IO) {
                    branchDao.getBranchByPrefix(prefix)
                }
                if (matchingBranch == null) {
                    onResult(false, "Unknown branch prefix: $prefix")
                    return@launch
                }

                // Check if code exists in Room (exact match by fullCode - primary key)
                val existingByFullCode = withContext(Dispatchers.IO) {
                    beneficiariesListDao.findByFullCode(normalized)
                }
                // SPRINT 15-17 FIX: Use odooId instead of id
                if (existingByFullCode != null && existingByFullCode.odooId != excludeUserId) {
                    onResult(false, "Code $normalized already exists (${existingByFullCode.name})")
                    return@launch
                }

                // Check if numeric ID exists WITH SAME PREFIX
                val existingByOdooId = withContext(Dispatchers.IO) {
                    beneficiariesListDao.findByOdooId(codeParts.number)
                }
                // SPRINT 15-17 FIX: Use odooId instead of id
                if (existingByOdooId != null && existingByOdooId.odooId != excludeUserId) {
                    // Check if same prefix
                    val existingFullCode = existingByOdooId.fullCode
                    if (!existingFullCode.isNullOrBlank()) {
                        val existingCodeParts = CodeParser.parse(existingFullCode.uppercase())
                        if (existingCodeParts != null) {
                            if (existingCodeParts.prefix.equals(prefix, ignoreCase = true)) {
                                // Same prefix = duplicate
                                onResult(false, "Code number ${codeParts.number} already exists (${existingByOdooId.name})")
                                return@launch
                            }
                            // Different prefix = NOT a duplicate, allow it
                            Log.d(TAG, "validateManualCode: different prefix ($prefix != ${existingCodeParts.prefix}), allowing")
                        } else {
                            onResult(false, "Code number ${codeParts.number} already exists (${existingByOdooId.name})")
                            return@launch
                        }
                    } else {
                        // Existing user has no fullCode (legacy) - block for safety
                        onResult(false, "Code number ${codeParts.number} already exists (${existingByOdooId.name})")
                        return@launch
                    }
                }

                // Valid!
                onResult(true, null)
            } catch (e: Exception) {
                Log.e(TAG, "Error validating manual code", e)
                onResult(false, "Validation error: ${e.message}")
            }
        }
    }

    /**
     * Get branch from code prefix
     */
    suspend fun getBranchFromCode(fullCode: String): BranchSummary? {
        val codeParts = CodeParser.parse(fullCode.uppercase().trim()) ?: return null
        val prefix = codeParts.prefix
        if (prefix.isNullOrBlank()) return null
        return withContext(Dispatchers.IO) {
            branchDao.getBranchByPrefix(prefix)?.let { BranchSummary.fromEntity(it) }
        }
    }

    // ==================== GROUP FUNCTIONS ====================

    fun loadGroups() {
        viewModelScope.launch {
            _isLoadingGroups.value = true
            try {
                _groups.value = withContext(Dispatchers.IO) { groupDao.loadAllGroups() ?: emptyList() }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading groups", e)
            } finally {
                _isLoadingGroups.value = false
            }
        }
    }

    suspend fun getUserGroup(userId: Int): GroupEntity? = withContext(Dispatchers.IO) {
        try {
            groupDao.getMembershipByUserId(userId)?.let { groupDao.findGroupById(it.groupId) }
        } catch (e: Exception) { null }
    }

    suspend fun updateUserGroup(userId: Int, newGroupId: Int?) {
        withContext(Dispatchers.IO) {
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val currentMembership = groupDao.getMembershipByUserId(userId)
            currentMembership?.let {
                groupDao.removeMemberFromGroup(it.groupId, userId, dateFormat.format(Date()))
            }
            if (newGroupId != null) {
                groupDao.addMemberToGroup(GroupMemberEntity(
                    groupId = newGroupId, userId = userId, joinedAt = dateFormat.format(Date()),
                    leftAt = null, canPickupForGroup = true, canPickupForMembers = "[]"
                ))
                val newGroup = groupDao.findGroupById(newGroupId)
                // SPRINT 15-17: Use findByOdooId for backward compatibility
                beneficiariesListDao.findByOdooId(userId)?.let {
                    beneficiariesListDao.insertAll(listOf(it.copy(groupId = newGroupId, groupName = newGroup?.name)))
                }
            } else {
                beneficiariesListDao.findByOdooId(userId)?.let {
                    beneficiariesListDao.insertAll(listOf(it.copy(groupId = null, groupName = null)))
                }
            }
        }
    }

    suspend fun createGroup(name: String): GroupEntity = withContext(Dispatchers.IO) {
        val newGroup = GroupEntity(groupId = 0, name = name, totalMeals = 0,
            createdAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()))
        val insertedId = groupDao.insertGroup(newGroup)
        _groups.value = groupDao.loadAllGroups() ?: emptyList()
        newGroup.copy(groupId = insertedId.toInt())
    }

    // ==================== SEARCH FUNCTIONS ====================

    suspend fun findUserById(userId: Int): BeneficiaryEntity? = withContext(Dispatchers.IO) {
        // SPRINT 15-17: Use findByOdooId for backward compatibility
        beneficiariesListDao.findByOdooId(userId)
    }

    suspend fun findUserByFullCode(fullCode: String): BeneficiaryEntity? = withContext(Dispatchers.IO) {
        val normalized = fullCode.uppercase().trim()
        // First try exact fullCode match (primary key)
        beneficiariesListDao.findByFullCode(normalized)?.let { return@withContext it }
        // Then try parsing and looking up by odooId
        CodeParser.parse(normalized)?.let { parts ->
            beneficiariesListDao.findByOdooId(parts.number)?.let { return@withContext it }
        }
        // Finally try as numeric ID
        normalized.toIntOrNull()?.let { beneficiariesListDao.findByOdooId(it) }
    }

    suspend fun findUserByCode(code: String): BeneficiaryEntity? = withContext(Dispatchers.IO) {
        val trimmed = code.trim().uppercase()

        // Parse as fullCode (must have prefix + number)
        CodeParser.parse(trimmed)?.let { parts ->
            // First try exact fullCode match (primary key)
            beneficiariesListDao.findByFullCode(parts.fullCode)?.let { return@withContext it }
            // Then try by odooId
            beneficiariesListDao.findByOdooId(parts.number)?.let { return@withContext it }
        }

        // Try direct fullCode lookup
        beneficiariesListDao.findByFullCode(trimmed)
    }
    suspend fun findUserBySearchType(value: String, type: SearchType): BeneficiaryEntity? = withContext(Dispatchers.IO) {
        when (type) {
            SearchType.CODE -> {
                // Legacy: try as numeric ID
                value.toIntOrNull()?.let { beneficiariesListDao.findByOdooId(it) }
            }
            SearchType.FULL_CODE -> {
                // Only accept fullCode format (PREFIX + NUMBER)
                val trimmed = value.trim().uppercase()

                // Must have both letters and numbers
                if (!trimmed.any { it.isLetter() } || !trimmed.any { it.isDigit() }) {
                    return@withContext null
                }

                // Parse the code
                CodeParser.parse(trimmed)?.let { parts ->
                    // First try exact fullCode match
                    beneficiariesListDao.findByFullCode(parts.fullCode)?.let { return@withContext it }
                    // Then try by odooId
                    beneficiariesListDao.findByOdooId(parts.number)?.let { return@withContext it }
                }

                // Try direct fullCode lookup
                beneficiariesListDao.findByFullCode(trimmed)
            }
            SearchType.NATIONAL_ID -> beneficiariesListDao.findByNationalId(value)
            SearchType.NAME -> findUserByName(value)  // NEW
        }
    }
    // ==================== VALIDATION FUNCTIONS ====================

    /**
     * Check if fullCode exists (for validation during editing).
     *
     * SPRINT 15-17 FIX: Now correctly handles different prefixes.
     * SEEC261170 is NOT a duplicate of DMQ261170 (different branches can have same numeric IDs).
     *
     * @param fullCode The code to check
     * @param excludeUserId The user being edited (odooId) - don't count as duplicate
     * @param onResult Callback with (exists, existingUser)
     */
    fun checkFullCodeExistsWithUser(
        fullCode: String,
        excludeUserId: Int? = null,
        onResult: (exists: Boolean, user: BeneficiaryEntity?) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val normalized = fullCode.uppercase().trim()

                Log.d(TAG, "checkFullCodeExistsWithUser: checking '$normalized' (exclude=$excludeUserId)")

                // Step 1: Check by EXACT fullCode (primary key) - if found, it's a duplicate
                val existingByFullCode = withContext(Dispatchers.IO) {
                    beneficiariesListDao.findByFullCode(normalized)
                }
                // SPRINT 15-17 FIX: Use odooId instead of id
                if (existingByFullCode != null && existingByFullCode.odooId != excludeUserId) {
                    Log.d(TAG, "checkFullCodeExistsWithUser: exact match found - ${existingByFullCode.fullCode}")
                    onResult(true, existingByFullCode)
                    return@launch
                }

                // Step 2: Parse the entered code to get prefix and number
                val codeParts = CodeParser.parse(normalized)
                if (codeParts == null) {
                    // Invalid format - not a duplicate
                    Log.d(TAG, "checkFullCodeExistsWithUser: invalid format, not a duplicate")
                    onResult(false, null)
                    return@launch
                }

                Log.d(TAG, "checkFullCodeExistsWithUser: parsed - prefix='${codeParts.prefix}', number=${codeParts.number}")

                // Step 3: Check if numeric ID exists
                val existingByOdooId = withContext(Dispatchers.IO) {
                    beneficiariesListDao.findByOdooId(codeParts.number)
                }

                if (existingByOdooId == null) {
                    // Numeric ID doesn't exist - not a duplicate
                    Log.d(TAG, "checkFullCodeExistsWithUser: numeric ID not found, not a duplicate")
                    onResult(false, null)
                    return@launch
                }

                // Exclude the user being edited
                // SPRINT 15-17 FIX: Use odooId instead of id
                if (existingByOdooId.odooId == excludeUserId) {
                    Log.d(TAG, "checkFullCodeExistsWithUser: found user is the one being edited, not a duplicate")
                    onResult(false, null)
                    return@launch
                }

                Log.d(TAG, "checkFullCodeExistsWithUser: found user with odooId ${codeParts.number}: fullCode='${existingByOdooId.fullCode}'")

                // Step 4: Numeric ID exists - check if it has the SAME prefix
                val existingFullCode = existingByOdooId.fullCode
                if (existingFullCode.isNullOrBlank()) {
                    // Existing user has no fullCode (legacy) - treat as duplicate for safety
                    Log.d(TAG, "checkFullCodeExistsWithUser: existing user has no fullCode (legacy), treating as duplicate")
                    onResult(true, existingByOdooId)
                    return@launch
                }

                // Parse the existing user's fullCode
                val existingCodeParts = CodeParser.parse(existingFullCode.uppercase())
                if (existingCodeParts == null) {
                    // Existing user has invalid fullCode - treat as duplicate for safety
                    Log.d(TAG, "checkFullCodeExistsWithUser: existing user has invalid fullCode, treating as duplicate")
                    onResult(true, existingByOdooId)
                    return@launch
                }

                // Step 5: Compare prefixes
                val enteredPrefix = codeParts.prefix ?: ""
                val existingPrefix = existingCodeParts.prefix ?: ""

                if (existingPrefix.equals(enteredPrefix, ignoreCase = true)) {
                    // SAME prefix + same number = DUPLICATE
                    Log.d(TAG, "checkFullCodeExistsWithUser: SAME prefix ($enteredPrefix == $existingPrefix) = DUPLICATE")
                    onResult(true, existingByOdooId)
                } else {
                    // DIFFERENT prefix + same number = NOT a duplicate
                    Log.d(TAG, "checkFullCodeExistsWithUser: DIFFERENT prefix ($enteredPrefix != $existingPrefix) = NOT duplicate ✓")
                    onResult(false, null)
                }

            } catch (e: Exception) {
                Log.e(TAG, "Error checking fullCode", e)
                onResult(false, null)
            }
        }
    }

    fun checkNationalIdExistsWithUser(
        nationalId: String,
        excludeUserId: Int? = null,
        onResult: (exists: Boolean, user: BeneficiaryEntity?) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existingUser = beneficiariesListDao.findByNationalId(nationalId)
                // SPRINT 15-17 FIX: Use odooId instead of id
                val exists = existingUser != null && existingUser.odooId != excludeUserId
                withContext(Dispatchers.Main) { onResult(exists, if (exists) existingUser else null) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onResult(false, null) }
            }
        }
    }

    fun checkPhoneNumberExistsWithUser(
        phoneNumber: String,
        excludeUserId: Int? = null,
        onResult: (exists: Boolean, user: BeneficiaryEntity?) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existingUser = beneficiariesListDao.findByPhoneNumber(phoneNumber)
                // SPRINT 15-17 FIX: Use odooId instead of id
                val exists = existingUser != null && existingUser.odooId != excludeUserId
                withContext(Dispatchers.Main) { onResult(exists, if (exists) existingUser else null) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onResult(false, null) }
            }
        }
    }

    fun checkCodeNumberExistsWithUser(
        codeNumber: Int,
        excludeUserId: Int? = null,
        onResult: (exists: Boolean, user: BeneficiaryEntity?) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existingUser = beneficiariesListDao.findByOdooId(codeNumber)
                // SPRINT 15-17 FIX: Use odooId instead of id
                val exists = existingUser != null && existingUser.odooId != excludeUserId
                withContext(Dispatchers.Main) { onResult(exists, if (exists) existingUser else null) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onResult(false, null) }
            }
        }
    }

    // ==================== IMAGE UPLOAD ====================

    suspend fun uploadImage(uri: Uri, folder: String): String? = withContext(Dispatchers.IO) {
        try { uploadImageUseCase.uploadAndGetUrl(uri, folder) } catch (e: Exception) { null }
    }

    // ==================== USER CRUD ====================

    suspend fun updateUser(user: BeneficiaryEntity) = withContext(Dispatchers.IO) {
        val (staffId, staffName) = getUpdatedByInfo()
        val userWithTracking = user.copy(
            updatedBy = staffId,
            updatedByName = staffName,
            updatedAt = getCurrentTimestamp()
        )
        beneficiariesListDao.insertAll(listOf(userWithTracking))
        try { updateDataSourceRepository.updateUsers(listOf(userWithTracking)) }
        catch (e: Exception) { Log.e(TAG, "Failed to update sheets", e) }
    }

    /**
     * Update user with new code (either from branch change or manual entry)
     *
     * SPRINT 13 FIX: Now uses atomic update to prevent duplicate rows
     * SPRINT 15-17 FIX: Uses fullCode as primary key for Room operations
     */
    suspend fun updateUserWithNewCode(oldUserId: Int, newUser: BeneficiaryEntity) = withContext(Dispatchers.IO) {
        Log.d(TAG, "updateUserWithNewCode: oldOdooId=$oldUserId -> newOdooId=${newUser.odooId}, newCode=${newUser.fullCode}")

        // Get old user by odooId to find their fullCode for atomic update
        val oldUser = beneficiariesListDao.findByOdooId(oldUserId)

        // Derive oldFullCode - use stored fullCode, or generate from ID
        val oldFullCode: String = oldUser?.fullCode
            ?: "DMQ26${String.format("%04d", oldUserId)}"  // Fallback format

        Log.d(TAG, "Old fullCode: $oldFullCode")

        // Update attendance in Sheets
        try {
            val response = remoteDataSource.updateUserIdInAttendance(oldUserId, newUser.odooId, newUser.name)
            if (response.success) Log.d(TAG, "Updated ${response.updatedRows} attendance rows")
        } catch (e: Exception) { Log.e(TAG, "Error updating attendance", e) }

        // Update local attendance in Room
        val oldAttendanceFullCode = oldUser?.fullCode ?: oldFullCode

        if (!oldAttendanceFullCode.isNullOrBlank()) {
            attendanceLogDao.findByFullCode(oldAttendanceFullCode)?.let { att ->
                attendanceLogDao.delete(att)
                // Create new record with updated fullCode as primary key
                val updatedAttendance = AttendanceEntity(
                    fullCode = newUser.fullCode.uppercase(),  // New PK
                    odooId = newUser.odooId,
                    userName = newUser.name,
                    count = att.count,
                    loginTime = att.loginTime,
                    consumptionTime = att.consumptionTime,
                    loggedByStaffId = att.loggedByStaffId,
                    loggedByStaffName = att.loggedByStaffName,
                    loggedAtBranchId = att.loggedAtBranchId,
                    loggedAtBranchName = att.loggedAtBranchName,
                    consumedByStaffId = att.consumedByStaffId,
                    consumedByStaffName = att.consumedByStaffName,
                    consumedAtBranchId = att.consumedAtBranchId,
                    consumedAtBranchName = att.consumedAtBranchName,
                    userHomeBranchId = att.userHomeBranchId,
                    isHomeBranch = att.isHomeBranch
                )
                attendanceLogDao.insert(updatedAttendance)
                Log.d(TAG, "✅ Updated attendance record: $oldAttendanceFullCode -> ${newUser.fullCode}")
            }
        } else {
            Log.w(TAG, "⚠️ Could not update attendance - no fullCode for old user $oldUserId")
        }

        // Update group membership
        try { groupDao.updateMemberUserId(oldUserId, newUser.odooId) } catch (e: Exception) { }

        // Delete old user from Room (by fullCode - primary key)
        oldUser?.let { beneficiariesListDao.deleteByFullCode(it.fullCode) }

        val (staffId, staffName) = getUpdatedByInfo()
        val finalUser = newUser.copy(
            groupId = oldUser?.groupId ?: newUser.groupId,
            groupName = oldUser?.groupName ?: newUser.groupName,
            addedBy = oldUser?.addedBy ?: newUser.addedBy,
            addedByName = oldUser?.addedByName ?: newUser.addedByName,
            addedAt = oldUser?.addedAt ?: newUser.addedAt,
            updatedBy = staffId,
            updatedByName = staffName,
            updatedAt = getCurrentTimestamp()
        )

        // Insert new user to Room
        beneficiariesListDao.insertAll(listOf(finalUser))

        // ========== SPRINT 13 FIX: Use atomic update instead of delete+add ==========
        try {
            // Use the new atomic update method - NO DUPLICATES!
            val result = updateDataSourceRepository.updateUserByOldCode(
                oldFullCode = oldFullCode,
                updatedUser = finalUser
            )

            if (result.isSuccess) {
                Log.d(TAG, "✅ Sheets updated successfully (atomic, no duplicates)")
            } else {
                Log.w(TAG, "⚠️ updateUserByOldCode failed, trying fallback...")
                // Fallback: Use deleteByFullCode + addUsers
                try {
                    updateDataSourceRepository.deleteUserByFullCode(oldFullCode)
                    updateDataSourceRepository.addUsers(listOf(finalUser))
                    Log.d(TAG, "✅ Fallback succeeded")
                } catch (fallbackError: Exception) {
                    Log.e(TAG, "❌ Fallback also failed: ${fallbackError.message}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update sheets", e)
        }
    }

    suspend fun deleteUser(user: BeneficiaryEntity) = withContext(Dispatchers.IO) {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        groupDao.getMembershipByUserId(user.odooId)?.let {
            groupDao.removeMemberFromGroup(it.groupId, user.odooId, dateFormat.format(Date()))
        }
        // SPRINT 15-17: Delete by fullCode (primary key)
        beneficiariesListDao.deleteByFullCode(user.fullCode)
        try { updateDataSourceRepository.deleteUser(user) }
        catch (e: Exception) { Log.e(TAG, "Failed to delete from sheets", e) }
    }
    /**
     * Find users by name (partial match)
     * Returns list of matching users sorted by relevance
     */
    suspend fun findUsersByName(name: String): List<BeneficiaryEntity> = withContext(Dispatchers.IO) {
        try {
            val searchTerm = name.trim()
            if (searchTerm.length < 2) return@withContext emptyList()

            // Search with LIKE query - matches anywhere in name
            val results = beneficiariesListDao.findByNameContaining("%$searchTerm%")

            // Sort by relevance: exact match first, then starts with, then contains
            results.sortedWith(compareBy(
                { !(it.name?.equals(searchTerm, ignoreCase = true) ?: false) },  // Exact match first
                { !(it.name?.startsWith(searchTerm, ignoreCase = true) ?: false) },  // Starts with second
                { it.name ?: "" }  // Alphabetical
            ))
        } catch (e: Exception) {
            Log.e(TAG, "Error finding users by name", e)
            emptyList()
        }
    }

    /**
     * Find single user by name (first match)
     */
    suspend fun findUserByName(name: String): BeneficiaryEntity? = withContext(Dispatchers.IO) {
        try {
            val searchTerm = name.trim()
            if (searchTerm.length < 2) return@withContext null

            // Try exact match first
            beneficiariesListDao.findByNameExact(searchTerm)?.let { return@withContext it }

            // Then try partial match
            beneficiariesListDao.findByNameContaining("%$searchTerm%").firstOrNull()
        } catch (e: Exception) {
            Log.e(TAG, "Error finding user by name", e)
            null
        }
    }
}

sealed class UpdateUserUiState {
    object Idle : UpdateUserUiState()
    object Saving : UpdateUserUiState()
    data class Success(val message: String = "User updated") : UpdateUserUiState()
    data class Error(val message: String) : UpdateUserUiState()
}
package com.darmasr.charity.ui.viewmodels

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.StaffDao
import com.darmasr.charity.data.remote.RemoteConnectionAPI
import com.darmasr.charity.data.repository.BranchRepository
import com.darmasr.charity.data.repository.UpdateDataSourceRepository
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.ui.usecases.UploadImageUseCase
import com.darmasr.charity.util.CodeParser
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * ViewModel for Branch Management with FULL Migration Support
 *
 * UPDATED: Added hardDeleteBranch for permanent deletion
 * SPRINT 16: Added logo upload functionality
 *
 * When prefix changes, migrates:
 * 1. Room database (beneficiary_entity)
 * 2. MembersList in Google Sheets
 * 3. ALL daily attendance sheets in Google Sheets
 * 4. Firebase /attendance history
 */
@HiltViewModel
class BranchManagementViewModel @Inject constructor(
    private val branchRepository: BranchRepository,
    private val beneficiariesListDao: BeneficiariesListDao,
    private val staffDao: StaffDao,
    private val updateDataSourceRepository: UpdateDataSourceRepository,
    private val remoteConnectionAPI: RemoteConnectionAPI,
    private val uploadImageUseCase: UploadImageUseCase  // SPRINT 16: Logo upload
) : ViewModel() {

    companion object {
        private const val TAG = "BranchManagementVM"
    }

    private val _uiState = MutableStateFlow(BranchManagementUiState())
    val uiState: StateFlow<BranchManagementUiState> = _uiState.asStateFlow()

    private val _branches = MutableStateFlow<List<BranchEntity>>(emptyList())
    val branches: StateFlow<List<BranchEntity>> = _branches.asStateFlow()

    private val _selectedBranch = MutableStateFlow<BranchEntity?>(null)
    val selectedBranch: StateFlow<BranchEntity?> = _selectedBranch.asStateFlow()

    private val _branchStaffCount = MutableStateFlow(0)
    val branchStaffCount: StateFlow<Int> = _branchStaffCount.asStateFlow()

    private val _branchBeneficiaryCount = MutableStateFlow(0)
    val branchBeneficiaryCount: StateFlow<Int> = _branchBeneficiaryCount.asStateFlow()

    // Migration state with detailed progress
    private val _migrationState = MutableStateFlow<MigrationState>(MigrationState.Idle)
    val migrationState: StateFlow<MigrationState> = _migrationState.asStateFlow()

    // Delete dialog state
    private val _showDeleteDialog = MutableStateFlow<BranchEntity?>(null)
    val showDeleteDialog: StateFlow<BranchEntity?> = _showDeleteDialog.asStateFlow()

    private val _deleteInProgress = MutableStateFlow(false)
    val deleteInProgress: StateFlow<Boolean> = _deleteInProgress.asStateFlow()

    // SPRINT 16: Logo upload states
    private val _logoUploadProgress = MutableStateFlow(false)
    val logoUploadProgress: StateFlow<Boolean> = _logoUploadProgress.asStateFlow()

    private val _uploadedLogoUrl = MutableStateFlow<String?>(null)
    val uploadedLogoUrl: StateFlow<String?> = _uploadedLogoUrl.asStateFlow()

    private val firebaseDatabase = FirebaseDatabase.getInstance()

    init {
        loadAllBranches()
    }

    // ==================== SPRINT 16: LOGO UPLOAD ====================

    /**
     * Upload branch logo to Firebase Storage
     * @param imageUri Local URI of the image
     * @param branchId Branch ID for naming the file
     */
    fun uploadBranchLogo(imageUri: Uri, branchId: String? = null) {
        viewModelScope.launch {
            _logoUploadProgress.value = true
            try {
                val folder = "branch_logos"
                val url = uploadImageUseCase.uploadAndGetUrl(imageUri, folder)
                _uploadedLogoUrl.value = url
                Log.d(TAG, "✅ Branch logo uploaded: ${url.take(50)}...")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Failed to upload branch logo", e)
                _uiState.value = _uiState.value.copy(error = "Failed to upload logo: ${e.message}")
            } finally {
                _logoUploadProgress.value = false
            }
        }
    }

    /**
     * Clear the uploaded logo URL (for form reset)
     */
    fun clearUploadedLogo() {
        _uploadedLogoUrl.value = null
    }

    // ==================== LOAD FUNCTIONS ====================

    fun loadAllBranches() {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)
                val branchList = branchRepository.getAllBranches()
                _branches.value = branchList
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    branchList = branchList
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message
                )
            }
        }
    }

    fun loadBranches() = loadAllBranches()

    fun loadBranch(branchId: String) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)
                val branch = branchRepository.getBranchById(branchId)
                _selectedBranch.value = branch
                _uiState.value = _uiState.value.copy(isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to load branch"
                )
            }
        }
    }

    fun loadBranchCounts(branchId: String) {
        viewModelScope.launch {
            try {
                val branch = branchRepository.getBranchById(branchId)
                val staffCount = staffDao.countStaffByBranch(branchId)
                _branchStaffCount.value = staffCount

                if (branch != null) {
                    val beneficiaryCount = withContext(Dispatchers.IO) {
                        beneficiariesListDao.getBeneficiariesByPrefix(branch.prefix).size
                    }
                    _branchBeneficiaryCount.value = beneficiaryCount
                }
            } catch (e: Exception) {
                _branchStaffCount.value = 0
                _branchBeneficiaryCount.value = 0
            }
        }
    }

    // ==================== CREATE BRANCH ====================

    fun createBranch(
        name: String,
        nameAr: String?,
        prefix: String,
        startingCode: Int,
        address: String?,
        addressAr: String?,
        logoUrl: String? = null,  // SPRINT 16: Branch logo URL
        codeRangeStart: Int = startingCode,
        codeRangeEnd: Int = startingCode + 9998
    ) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)

                val existingBranch = branchRepository.getBranchByPrefix(prefix)
                if (existingBranch != null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Prefix '$prefix' already exists"
                    )
                    return@launch
                }

                val branchId = UUID.randomUUID().toString()
                val branch = BranchEntity(
                    branchId = branchId,
                    name = name,
                    nameAr = nameAr,
                    prefix = prefix.uppercase(),
                    nextCode = startingCode,
                    codeRangeStart = codeRangeStart,
                    codeRangeEnd = codeRangeEnd,
                    address = address,
                    addressAr = addressAr,
                    logoUrl = logoUrl,  // SPRINT 16: Branch logo
                    isActive = true,
                    createdAt = System.currentTimeMillis(),
                    sortOrder = _branches.value.size
                )

                branchRepository.createBranch(branch)
                loadAllBranches()

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isSuccess = true
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to create branch"
                )
            }
        }
    }

    // ==================== UPDATE BRANCH (NO MIGRATION) ====================

    fun updateBranch(
        branchId: String,
        name: String,
        nameAr: String?,
        prefix: String,
        codeRangeStart: Int,
        codeRangeEnd: Int,
        nextCode: Int,
        address: String?,
        addressAr: String?,
        isActive: Boolean,
        logoUrl: String? = null  // SPRINT 16: Branch logo URL
    ) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)

                val existingBranch = branchRepository.getBranchById(branchId)
                if (existingBranch == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Branch not found"
                    )
                    return@launch
                }

                val newPrefix = prefix.uppercase().trim()
                if (newPrefix != existingBranch.prefix.uppercase()) {
                    val prefixExists = branchRepository.getBranchByPrefix(newPrefix)
                    if (prefixExists != null) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = "Prefix '$newPrefix' already exists"
                        )
                        return@launch
                    }
                }

                val updatedBranch = existingBranch.copy(
                    name = name,
                    nameAr = nameAr,
                    prefix = newPrefix,
                    codeRangeStart = codeRangeStart,
                    codeRangeEnd = codeRangeEnd,
                    nextCode = nextCode,
                    address = address,
                    addressAr = addressAr,
                    logoUrl = logoUrl ?: existingBranch.logoUrl,  // SPRINT 16: Keep existing if null
                    isActive = isActive,
                    updatedAt = System.currentTimeMillis()
                )

                branchRepository.updateBranch(updatedBranch)
                _selectedBranch.value = updatedBranch
                loadAllBranches()

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isSuccess = true
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to update branch"
                )
            }
        }
    }

    // ==================== UPDATE BRANCH WITH FULL MIGRATION ====================

    /**
     * Update branch with COMPLETE migration:
     * 1. Room database
     * 2. MembersList sheet
     * 3. ALL attendance sheets
     * 4. Firebase attendance history
     */
    fun updateBranchWithMigration(
        branchId: String,
        name: String,
        nameAr: String?,
        oldPrefix: String,
        newPrefix: String,
        codeRangeStart: Int,
        codeRangeEnd: Int,
        nextCode: Int,
        address: String?,
        addressAr: String?,
        isActive: Boolean,
        logoUrl: String? = null  // SPRINT 16: Branch logo
    ) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)
                _migrationState.value = MigrationState.InProgress(
                    phase = MigrationPhase.STARTING,
                    message = "Starting migration...",
                    currentStep = 0,
                    totalSteps = 4
                )

                val existingBranch = branchRepository.getBranchById(branchId)
                if (existingBranch == null) {
                    _uiState.value = _uiState.value.copy(isLoading = false, error = "Branch not found")
                    _migrationState.value = MigrationState.Error("Branch not found")
                    return@launch
                }

                val cleanNewPrefix = newPrefix.uppercase().trim()
                val cleanOldPrefix = oldPrefix.uppercase().trim()

                // Check prefix uniqueness
                val prefixExists = branchRepository.getBranchByPrefix(cleanNewPrefix)
                if (prefixExists != null && prefixExists.branchId != branchId) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Prefix '$cleanNewPrefix' already exists"
                    )
                    _migrationState.value = MigrationState.Error("Prefix '$cleanNewPrefix' already exists")
                    return@launch
                }

                Log.d(TAG, "====== STARTING FULL MIGRATION: $cleanOldPrefix → $cleanNewPrefix ======")

                val results = MigrationResults()

                // ==================== STEP 1: Room Database ====================
                _migrationState.value = MigrationState.InProgress(
                    phase = MigrationPhase.ROOM_DATABASE,
                    message = "Migrating local database...",
                    currentStep = 1,
                    totalSteps = 4
                )

                val roomResult = migrateRoomDatabase(cleanOldPrefix, cleanNewPrefix)
                results.roomUsers = roomResult.migratedCount
                results.roomErrors = roomResult.errorCount
                Log.d(TAG, "Room: ${roomResult.migratedCount} migrated, ${roomResult.errorCount} errors")

                // ==================== STEP 2: Google Sheets (MembersList + Attendance) ====================
                _migrationState.value = MigrationState.InProgress(
                    phase = MigrationPhase.GOOGLE_SHEETS,
                    message = "Migrating Google Sheets...",
                    currentStep = 2,
                    totalSteps = 4
                )

                val sheetsResult = migrateGoogleSheets(cleanOldPrefix, cleanNewPrefix)
                results.sheetsCount = sheetsResult.sheetsProcessed
                results.sheetsRows = sheetsResult.totalRowsUpdated
                results.sheetsErrors = sheetsResult.errors.size
                Log.d(TAG, "Sheets: ${sheetsResult.sheetsProcessed} sheets, ${sheetsResult.totalRowsUpdated} rows")

                // ==================== STEP 3: Firebase Attendance ====================
                _migrationState.value = MigrationState.InProgress(
                    phase = MigrationPhase.FIREBASE_ATTENDANCE,
                    message = "Migrating Firebase attendance...",
                    currentStep = 3,
                    totalSteps = 4
                )

                val firebaseResult = migrateFirebaseAttendance(cleanOldPrefix, cleanNewPrefix)
                results.firebaseDates = firebaseResult.datesProcessed
                results.firebaseRecords = firebaseResult.recordsUpdated
                results.firebaseErrors = firebaseResult.errorCount
                Log.d(TAG, "Firebase: ${firebaseResult.datesProcessed} dates, ${firebaseResult.recordsUpdated} records")

                // ==================== STEP 4: Update Branch ====================
                _migrationState.value = MigrationState.InProgress(
                    phase = MigrationPhase.UPDATING_BRANCH,
                    message = "Updating branch...",
                    currentStep = 4,
                    totalSteps = 4
                )

                val updatedBranch = existingBranch.copy(
                    name = name,
                    nameAr = nameAr,
                    prefix = cleanNewPrefix,
                    codeRangeStart = codeRangeStart,
                    codeRangeEnd = codeRangeEnd,
                    nextCode = nextCode,
                    address = address,
                    addressAr = addressAr,
                    logoUrl = logoUrl ?: existingBranch.logoUrl,  // SPRINT 16: Keep existing if null
                    isActive = isActive,
                    updatedAt = System.currentTimeMillis()
                )

                branchRepository.updateBranch(updatedBranch)
                _selectedBranch.value = updatedBranch
                loadAllBranches()
                loadBranchCounts(branchId)

                Log.d(TAG, "====== MIGRATION COMPLETE ======")

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isSuccess = true
                )

                _migrationState.value = MigrationState.Completed(results)

            } catch (e: Exception) {
                Log.e(TAG, "Migration failed", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Migration failed"
                )
                _migrationState.value = MigrationState.Error(e.message ?: "Unknown error")
            }
        }
    }

    // ==================== ROOM DATABASE MIGRATION ====================

    private suspend fun migrateRoomDatabase(
        oldPrefix: String,
        newPrefix: String
    ): RoomMigrationResult = withContext(Dispatchers.IO) {
        var migratedCount = 0
        var errorCount = 0

        try {
            val usersToMigrate = beneficiariesListDao.getBeneficiariesByPrefix(oldPrefix)
            Log.d(TAG, "Found ${usersToMigrate.size} users in Room with prefix $oldPrefix")

            for (user in usersToMigrate) {
                try {
                    val oldFullCode = user.fullCode ?: continue
                    val codeParts = CodeParser.parse(oldFullCode) ?: continue
                    val newFullCode = "$newPrefix${codeParts.number}"

                    val updatedUser = user.copy(fullCode = newFullCode)
                    beneficiariesListDao.insertAll(listOf(updatedUser))
                    migratedCount++
                } catch (e: Exception) {
                    errorCount++
                    Log.e(TAG, "Error migrating user ${user.odooId}", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Room migration failed", e)
        }

        RoomMigrationResult(migratedCount, errorCount)
    }

    // ==================== GOOGLE SHEETS MIGRATION ====================

    private suspend fun migrateGoogleSheets(
        oldPrefix: String,
        newPrefix: String
    ): SheetsMigrationResult = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Calling migrateAllAttendance API...")
            val response = remoteConnectionAPI.migrateAllAttendanceSheets(
                oldPrefix = oldPrefix,
                newPrefix = newPrefix
            )

            Log.d(TAG, "Sheets migration response: ${response.success}, sheets=${response.sheetsProcessed}, rows=${response.totalRowsUpdated}")

            SheetsMigrationResult(
                success = response.success,
                sheetsProcessed = response.sheetsProcessed,
                totalRowsUpdated = response.totalRowsUpdated,
                errors = response.errors
            )
        } catch (e: Exception) {
            Log.e(TAG, "Sheets migration failed", e)
            SheetsMigrationResult(
                success = false,
                errors = listOf(e.message ?: "API error")
            )
        }
    }

    // ==================== FIREBASE ATTENDANCE MIGRATION ====================

    private suspend fun migrateFirebaseAttendance(
        oldPrefix: String,
        newPrefix: String
    ): FirebaseMigrationResult = withContext(Dispatchers.IO) {
        var datesProcessed = 0
        var recordsUpdated = 0
        var errorCount = 0

        try {
            val attendanceRef = firebaseDatabase.getReference("attendance")

            // Get all date nodes
            val dateNodes = suspendCancellableCoroutine<List<String>> { cont ->
                attendanceRef.addListenerForSingleValueEvent(object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val dates = snapshot.children.mapNotNull { it.key }
                        cont.resume(dates)
                    }

                    override fun onCancelled(error: DatabaseError) {
                        cont.resume(emptyList())
                    }
                })
            }

            Log.d(TAG, "Found ${dateNodes.size} attendance dates in Firebase")

            for (dateKey in dateNodes) {
                try {
                    val dateRef = attendanceRef.child(dateKey)

                    // Get all records for this date
                    val records = suspendCancellableCoroutine<DataSnapshot?> { cont ->
                        dateRef.addListenerForSingleValueEvent(object : ValueEventListener {
                            override fun onDataChange(snapshot: DataSnapshot) {
                                cont.resume(snapshot)
                            }

                            override fun onCancelled(error: DatabaseError) {
                                cont.resume(null)
                            }
                        })
                    }

                    records?.children?.forEach { recordSnapshot ->
                        val fullCode = recordSnapshot.child("fullCode").getValue(String::class.java)
                        if (fullCode != null && fullCode.uppercase().startsWith(oldPrefix.uppercase())) {
                            try {
                                val newFullCode = newPrefix + fullCode.substring(oldPrefix.length)
                                recordSnapshot.ref.child("fullCode").setValue(newFullCode)
                                recordsUpdated++
                            } catch (e: Exception) {
                                errorCount++
                            }
                        }
                    }

                    datesProcessed++
                } catch (e: Exception) {
                    errorCount++
                    Log.e(TAG, "Error processing date $dateKey", e)
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Firebase migration failed", e)
        }

        FirebaseMigrationResult(datesProcessed, recordsUpdated, errorCount)
    }

    // ==================== RESET MIGRATION STATE ====================

    fun resetMigrationState() {
        _migrationState.value = MigrationState.Idle
    }

    // ==================== DELETE BRANCH OPERATIONS ====================

    /**
     * Open delete confirmation dialog
     */
    fun openDeleteDialog(branch: BranchEntity) {
        _showDeleteDialog.value = branch
    }

    /**
     * Close delete confirmation dialog
     */
    fun closeDeleteDialog() {
        _showDeleteDialog.value = null
    }

    /**
     * Check if branch can be deleted
     * Returns error message if cannot delete, null if OK to delete
     */
    suspend fun canDeleteBranch(branchId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val staffCount = staffDao.countStaffByBranch(branchId)
                if (staffCount > 0) {
                    return@withContext "Cannot delete: $staffCount staff members assigned to this branch"
                }

                val branch = branchRepository.getBranchById(branchId)
                if (branch != null) {
                    val beneficiaryCount = beneficiariesListDao.getBeneficiariesByPrefix(branch.prefix).size
                    if (beneficiaryCount > 0) {
                        return@withContext "Cannot delete: $beneficiaryCount beneficiaries with prefix ${branch.prefix}"
                    }
                }

                null // OK to delete
            } catch (e: Exception) {
                "Error checking delete eligibility: ${e.message}"
            }
        }
    }

    /**
     * Soft delete branch (sets isActive = false)
     * Branch data is preserved for historical records
     */
    fun deleteBranch(branchId: String) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)

                val errorMessage = canDeleteBranch(branchId)
                if (errorMessage != null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = errorMessage
                    )
                    return@launch
                }

                branchRepository.deleteBranch(branchId)
                loadAllBranches()

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isSuccess = true,
                    successMessage = "Branch deactivated successfully"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to delete branch"
                )
            }
        }
    }

    /**
     * Hard delete branch (permanently removes from Room and Firebase)
     * This is irreversible!
     */
    fun hardDeleteBranch(branchId: String) {
        viewModelScope.launch {
            try {
                _deleteInProgress.value = true
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)

                // Check if can delete
                val errorMessage = canDeleteBranch(branchId)
                if (errorMessage != null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = errorMessage
                    )
                    _deleteInProgress.value = false
                    return@launch
                }

                val branch = branchRepository.getBranchById(branchId)
                val branchName = branch?.name ?: "Branch"

                Log.d(TAG, "Starting hard delete for branch: $branchName ($branchId)")

                val result = branchRepository.hardDeleteBranch(branchId)

                result.fold(
                    onSuccess = {
                        Log.d(TAG, "Hard delete successful for branch: $branchId")
                        loadAllBranches()
                        _showDeleteDialog.value = null
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isSuccess = true,
                            successMessage = "$branchName deleted permanently"
                        )
                    },
                    onFailure = { error ->
                        Log.e(TAG, "Hard delete failed for branch: $branchId", error)
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            error = error.message ?: "Failed to delete branch"
                        )
                    }
                )

                _deleteInProgress.value = false

            } catch (e: Exception) {
                Log.e(TAG, "Error during hard delete", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to delete branch"
                )
                _deleteInProgress.value = false
            }
        }
    }

    // ==================== OTHER BRANCH OPERATIONS ====================

    fun deactivateBranch(branchId: String) {
        viewModelScope.launch {
            try {
                val branch = branchRepository.getBranchById(branchId) ?: return@launch
                val updated = branch.copy(isActive = false, updatedAt = System.currentTimeMillis())
                branchRepository.updateBranch(updated)
                loadAllBranches()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun activateBranch(branchId: String) {
        viewModelScope.launch {
            try {
                val branch = branchRepository.getBranchById(branchId) ?: return@launch
                val updated = branch.copy(isActive = true, updatedAt = System.currentTimeMillis())
                branchRepository.updateBranch(updated)
                loadAllBranches()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun toggleBranchActive(branchId: String) {
        viewModelScope.launch {
            try {
                val branch = branchRepository.getBranchById(branchId) ?: return@launch
                val updated = branch.copy(isActive = !branch.isActive, updatedAt = System.currentTimeMillis())
                branchRepository.updateBranch(updated)
                loadAllBranches()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    fun clearSuccess() {
        _uiState.value = _uiState.value.copy(isSuccess = false, successMessage = null)
    }
}

// ==================== DATA CLASSES ====================

data class BranchManagementUiState(
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val successMessage: String? = null,
    val error: String? = null,
    val branchList: List<BranchEntity> = emptyList()
)

enum class MigrationPhase {
    STARTING,
    ROOM_DATABASE,
    GOOGLE_SHEETS,
    FIREBASE_ATTENDANCE,
    UPDATING_BRANCH
}

sealed class MigrationState {
    object Idle : MigrationState()

    data class InProgress(
        val phase: MigrationPhase,
        val message: String,
        val currentStep: Int,
        val totalSteps: Int
    ) : MigrationState()

    data class Completed(val results: MigrationResults) : MigrationState()

    data class Error(val message: String) : MigrationState()
}

data class MigrationResults(
    var roomUsers: Int = 0,
    var roomErrors: Int = 0,
    var sheetsCount: Int = 0,
    var sheetsRows: Int = 0,
    var sheetsErrors: Int = 0,
    var firebaseDates: Int = 0,
    var firebaseRecords: Int = 0,
    var firebaseErrors: Int = 0
) {
    val totalUpdated: Int
        get() = roomUsers + sheetsRows + firebaseRecords

    val totalErrors: Int
        get() = roomErrors + sheetsErrors + firebaseErrors

    val hasErrors: Boolean
        get() = totalErrors > 0
}

data class RoomMigrationResult(
    val migratedCount: Int,
    val errorCount: Int
)

data class SheetsMigrationResult(
    val success: Boolean = false,
    val sheetsProcessed: Int = 0,
    val totalRowsUpdated: Int = 0,
    val errors: List<String> = emptyList()
)

data class FirebaseMigrationResult(
    val datesProcessed: Int,
    val recordsUpdated: Int,
    val errorCount: Int
)
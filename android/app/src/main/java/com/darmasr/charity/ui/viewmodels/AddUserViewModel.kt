package com.darmasr.charity.ui.viewmodels

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.local.dao.GroupDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.data.repository.UpdateDataSourceRepository
import com.darmasr.charity.data.sync.ImageUploadManager
import com.darmasr.charity.model.AddUserIntent
import com.darmasr.charity.model.AddUserState
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.BranchSummary
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.GroupMemberEntity
import com.darmasr.charity.ui.usecases.NationalIdOcrUseCase
import com.darmasr.charity.ui.usecases.UploadImageUseCase
import com.darmasr.charity.util.CodeParser
import com.google.firebase.database.FirebaseDatabase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * UPDATED AddUserViewModel v5
 *
 * NEW: Guest Promotion Support
 * - Reads prefill data from SavedStateHandle (name, phone, mealCount)
 * - After successful save, marks GuestPhones sheet as promoted via Apps Script
 *
 * Everything else unchanged from v4.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class AddUserViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val updateData: UpdateDataSourceRepository,
    private val uploadImageUseCase: UploadImageUseCase,
    private val nationalIdOcrUseCase: NationalIdOcrUseCase,
    private val beneficiariesDao: BeneficiariesListDao,
    private val groupDao: GroupDao,
    private val branchDao: BranchDao,
    private val authRepository: AuthRepository,
    private val firebaseDatabase: FirebaseDatabase,
    private val remoteDataSource: RemoteDataSource,
    val imageUploadManager: ImageUploadManager
) : ViewModel() {

    companion object {
        private const val TAG = "AddUserVM"
        private const val VALIDATION_DEBOUNCE_MS = 300L
        @Volatile
        private var branchesSyncedThisSession = false
    }

    private val backgroundScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // ==================== PROMOTION PRE-FILL ====================
    val prefillName: String = try {
        URLDecoder.decode(savedStateHandle.get<String>("promoteName") ?: "", "UTF-8")
    } catch (e: Exception) { "" }
    val prefillPhone: String = savedStateHandle.get<String>("promotePhone") ?: ""
    val prefillMealCount: Int = savedStateHandle.get<Int>("promoteMeals") ?: 1
    val isFromPromotion: Boolean = prefillPhone.isNotBlank()

    // ==================== STATE ====================
    private val _state = MutableStateFlow<AddUserState>(AddUserState.Ideal)
    val state: StateFlow<AddUserState> = _state.asStateFlow()

    // ==================== LOADING STATE (COMBINED) ====================
    private val _isInitialLoading = MutableStateFlow(true)
    val isInitialLoading: StateFlow<Boolean> = _isInitialLoading.asStateFlow()

    // ==================== GROUP STATE ====================
    private val _groups = MutableStateFlow<List<GroupEntity>>(emptyList())
    val groups: StateFlow<List<GroupEntity>> = _groups.asStateFlow()

    // ==================== BRANCH STATE ====================
    private val _branches = MutableStateFlow<List<BranchSummary>>(emptyList())
    val branches: StateFlow<List<BranchSummary>> = _branches.asStateFlow()

    private val _previewCode = MutableStateFlow<String?>(null)
    val previewCode: StateFlow<String?> = _previewCode.asStateFlow()

    // ==================== VALIDATION FLOWS (DEBOUNCED) ====================
    private val nationalIdInput = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val phoneInput = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val codeInput = MutableSharedFlow<String>(extraBufferCapacity = 1)

    private val _nationalIdValidation = MutableStateFlow<ValidationResult>(ValidationResult.Idle)
    val nationalIdValidation: StateFlow<ValidationResult> = _nationalIdValidation.asStateFlow()

    private val _phoneValidation = MutableStateFlow<ValidationResult>(ValidationResult.Idle)
    val phoneValidation: StateFlow<ValidationResult> = _phoneValidation.asStateFlow()

    private val _codeValidation = MutableStateFlow<ValidationResult>(ValidationResult.Idle)
    val codeValidation: StateFlow<ValidationResult> = _codeValidation.asStateFlow()

    private val validationCache = mutableMapOf<String, ValidationResult>()

    init {
        setupDebouncedValidation()
    }

    // ==================== DEBOUNCED VALIDATION (unchanged) ====================

    private fun setupDebouncedValidation() {
        viewModelScope.launch {
            nationalIdInput.debounce(VALIDATION_DEBOUNCE_MS).distinctUntilChanged()
                .collect { validateNationalIdInternal(it) }
        }
        viewModelScope.launch {
            phoneInput.debounce(VALIDATION_DEBOUNCE_MS).distinctUntilChanged()
                .collect { validatePhoneInternal(it) }
        }
        viewModelScope.launch {
            codeInput.debounce(VALIDATION_DEBOUNCE_MS).distinctUntilChanged()
                .collect { validateCodeInternal(it) }
        }
    }

    fun validateNationalId(id: String) {
        nationalIdInput.tryEmit(id)
        if (id.length == 14) _nationalIdValidation.value = ValidationResult.Loading
    }

    fun validatePhone(phone: String) {
        phoneInput.tryEmit(phone)
        if (phone.length == 11) _phoneValidation.value = ValidationResult.Loading
    }

    fun validateCode(code: String) {
        codeInput.tryEmit(code)
        if (code.isNotEmpty()) _codeValidation.value = ValidationResult.Loading
    }

    private suspend fun validateNationalIdInternal(id: String) {
        if (id.isEmpty()) { _nationalIdValidation.value = ValidationResult.Idle; return }
        if (id.length != 14) { _nationalIdValidation.value = ValidationResult.FormatError("Must be 14 digits"); return }
        if (!id.all { it.isDigit() }) { _nationalIdValidation.value = ValidationResult.FormatError("Numbers only"); return }
        val cacheKey = "nid_$id"
        validationCache[cacheKey]?.let { _nationalIdValidation.value = it; return }
        _nationalIdValidation.value = ValidationResult.Loading
        withContext(Dispatchers.IO) {
            val existing = beneficiariesDao.findByNationalId(id)
            val result = if (existing != null) ValidationResult.Exists(existing) else ValidationResult.Valid
            validationCache[cacheKey] = result
            _nationalIdValidation.value = result
        }
    }

    private suspend fun validatePhoneInternal(phone: String) {
        if (phone.isEmpty()) { _phoneValidation.value = ValidationResult.Idle; return }
        if (phone.length != 11) { _phoneValidation.value = ValidationResult.FormatError("Must be 11 digits"); return }
        if (!phone.all { it.isDigit() }) { _phoneValidation.value = ValidationResult.FormatError("Numbers only"); return }
        val cacheKey = "phone_$phone"
        validationCache[cacheKey]?.let { _phoneValidation.value = it; return }
        _phoneValidation.value = ValidationResult.Loading
        withContext(Dispatchers.IO) {
            val existing = beneficiariesDao.findByPhoneNumber(phone)
            val result = if (existing != null) ValidationResult.Warning("Phone registered to: ${existing.name}", existing) else ValidationResult.Valid
            validationCache[cacheKey] = result
            _phoneValidation.value = result
        }
    }

    private suspend fun validateCodeInternal(code: String) {
        if (code.isEmpty()) { _codeValidation.value = ValidationResult.Idle; return }
        val cacheKey = "code_${code.uppercase()}"
        validationCache[cacheKey]?.let { _codeValidation.value = it; return }
        _codeValidation.value = ValidationResult.Loading
        withContext(Dispatchers.IO) {
            val normalizedCode = code.uppercase().trim()
            val existingByFullCode = beneficiariesDao.findByFullCode(normalizedCode)
            if (existingByFullCode != null) {
                val result = ValidationResult.Exists(existingByFullCode)
                validationCache[cacheKey] = result; _codeValidation.value = result; return@withContext
            }
            val codeParts = CodeParser.parse(normalizedCode)
            if (codeParts != null) {
                val existingByOdooId = beneficiariesDao.findByOdooId(codeParts.number)
                if (existingByOdooId != null) {
                    val existingParts = existingByOdooId.fullCode?.let { CodeParser.parse(it) }
                    if (existingParts?.prefix.equals(codeParts.prefix, ignoreCase = true)) {
                        val result = ValidationResult.Exists(existingByOdooId)
                        validationCache[cacheKey] = result; _codeValidation.value = result; return@withContext
                    }
                }
            }
            val result = ValidationResult.Valid
            validationCache[cacheKey] = result; _codeValidation.value = result
        }
    }

    // ==================== PARALLEL LOADING (unchanged) ====================

    fun loadInitialData() {
        viewModelScope.launch {
            _isInitialLoading.value = true
            try {
                coroutineScope {
                    val branchesDeferred = async(Dispatchers.IO) {
                        branchDao.getAllActiveBranches().map { BranchSummary.fromEntity(it) }
                    }
                    val groupsDeferred = async(Dispatchers.IO) {
                        groupDao.loadAllGroups() ?: emptyList()
                    }
                    _branches.value = branchesDeferred.await()
                    _groups.value = groupsDeferred.await()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading local data", e)
            } finally {
                _isInitialLoading.value = false
            }
            if (!branchesSyncedThisSession) {
                launch(Dispatchers.IO) {
                    try {
                        syncBranchesFromFirebase()
                        branchesSyncedThisSession = true
                        val fresh = branchDao.getAllActiveBranches().map { BranchSummary.fromEntity(it) }
                        if (fresh != _branches.value) _branches.value = fresh
                    } catch (e: Exception) {
                        Log.e(TAG, "Background branch sync failed", e)
                    }
                }
            }
        }
    }

    fun refreshGroups() {
        viewModelScope.launch(Dispatchers.IO) {
            try { _groups.value = groupDao.loadAllGroups() ?: emptyList() }
            catch (e: Exception) { Log.e(TAG, "Error refreshing groups", e) }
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
                        codeRangeStart = child.child("codeRangeStart").getValue(Int::class.java)
                            ?: 1,
                        codeRangeEnd = child.child("codeRangeEnd").getValue(Int::class.java)
                            ?: 999999,
                        address = child.child("address").getValue(String::class.java),
                        addressAr = child.child("addressAr").getValue(String::class.java),
                        isActive = child.child("isActive").getValue(Boolean::class.java) ?: true,
                        sortOrder = child.child("sortOrder").getValue(Int::class.java) ?: 0
                    )
                } catch (e: Exception) { null }
            }
            if (branches.isNotEmpty()) branchDao.insertAllBranches(branches)
        } catch (e: Exception) { Log.e(TAG, "Error syncing branches", e) }
    }

    fun loadPreviewCode(branchId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val branch = branchDao.getBranchById(branchId) ?: return@launch
                if (branch.prefix.isBlank()) { _previewCode.value = null; return@launch }
                val maxCodeInRoom = beneficiariesDao.getMaxCodeNumberForPrefix(branch.prefix) ?: 0
                val nextCode = maxOf(branch.nextCode, maxCodeInRoom + 1)
                _previewCode.value = branch.generateFullCode(nextCode)
            } catch (e: Exception) { _previewCode.value = null }
        }
    }

    // ==================== TRACKING HELPERS ====================

    private fun getCurrentTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

    private suspend fun getAddedByInfo(): Pair<String?, String?> {
        return try {
            val staff = authRepository.getCurrentStaff()
            staff?.odidUserId to staff?.displayName
        } catch (e: Exception) { null to null }
    }

    // ==================== CODE GENERATION (unchanged) ====================

    suspend fun generateAndReserveCode(branchId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val branch = branchDao.getBranchById(branchId) ?: return@withContext null
                if (branch.prefix.isBlank()) return@withContext null
                val maxCodeInRoom = beneficiariesDao.getMaxCodeNumberForPrefix(branch.prefix) ?: 0
                var candidateCode = maxOf(branch.nextCode, maxCodeInRoom + 1)
                var fullCode = branch.generateFullCode(candidateCode)
                var attempts = 0
                while (attempts < 100) {
                    val existsInRoom = beneficiariesDao.findByFullCode(fullCode) != null ||
                            beneficiariesDao.findByOdooId(candidateCode) != null
                    if (!existsInRoom) break
                    candidateCode++; fullCode = branch.generateFullCode(candidateCode); attempts++
                }
                if (attempts >= 100) return@withContext null
                val newNextCode = candidateCode + 1
                branchDao.updateNextCode(branchId, newNextCode)
                backgroundScope.launch {
                    try { firebaseDatabase.reference.child("branches").child(branchId).child("nextCode").setValue(newNextCode).await() }
                    catch (e: Exception) { Log.e(TAG, "Error syncing nextCode", e) }
                }
                _previewCode.value = "${branch.prefix}$newNextCode"
                fullCode
            } catch (e: Exception) { Log.e(TAG, "Error generating code", e); null }
        }
    }

    // ==================== GROUP OPERATIONS (unchanged) ====================

    suspend fun createGroup(name: String): GroupEntity {
        return withContext(Dispatchers.IO) {
            val newGroup = GroupEntity(
                name = name, totalMeals = 0,
                createdAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
            )
            val groupId = groupDao.insertGroup(newGroup).toInt()
            val createdGroup = newGroup.copy(groupId = groupId)
            _groups.value = groupDao.loadAllGroups() ?: emptyList()
            createdGroup
        }
    }

    private suspend fun addUserToGroup(userId: Int, groupId: Int) {
        try {
            val member = GroupMemberEntity(
                groupId = groupId,
                userId = userId,
                joinedAt = getCurrentTimestamp()
            )
            groupDao.addMemberToGroup(member)
        } catch (e: Exception) { Log.e(TAG, "Error adding to group", e) }
    }

    // ==================== MARK GUEST PROMOTED (NEW) ====================

    /**
     * After AddUser saves successfully, mark the GuestPhones sheet
     * so this phone shows as "promoted" with the fullCode.
     *
     * Called in background — fire and forget.
     */
    private fun markGuestPromotedInSheets(phone: String, fullCode: String) {
        backgroundScope.launch {
            try {
                Log.d(TAG, "📋 Marking GuestPhones promoted: phone=$phone → fullCode=$fullCode")
                val branch = authRepository.getSelectedBranch()
                val staff = authRepository.getCurrentStaff()
                val prefix = fullCode.takeWhile { !it.isDigit() }
                remoteDataSource.promoteGuest(
                    phone = phone,
                    name = prefillName.ifBlank { null },
                    mealCount = prefillMealCount,
                    fullCode = fullCode,
                    branchPrefix = prefix,
                    branchId = branch?.branchId ?: "",
                    branchName = branch?.name ?: "",
                    staffId = staff?.odidUserId,
                    staffName = staff?.displayName
                )
                Log.d(TAG, "✅ GuestPhones marked promoted")
            } catch (e: Exception) {
                Log.w(TAG, "⚠️ Failed to mark GuestPhones promoted (non-critical): ${e.message}")
            }
        }
    }

    // ==================== EVENT HANDLER ====================

    fun handleEvent(event: AddUserIntent) {
        viewModelScope.launch {
            try {
                when (event) {
                    is AddUserIntent.UploadProfileImage -> {
                        _state.emit(AddUserState.Loading)
                        withContext(Dispatchers.IO) {
                            val url = uploadImageUseCase.uploadAndGetUrl(event.imageUri, "profiles")
                            _state.emit(AddUserState.ProfileImageUploaded(url ?: ""))
                        }
                    }

                    is AddUserIntent.UploadIdCardImage -> {
                        _state.emit(AddUserState.Loading)
                        withContext(Dispatchers.IO) {
                            val url = uploadImageUseCase.uploadAndGetUrl(event.imageUri, "id_cards")
                            _state.emit(AddUserState.IdCardImageUploaded(url ?: ""))
                        }
                    }

                    is AddUserIntent.UploadUSer -> {
                        _state.emit(AddUserState.Loading)
                        withContext(Dispatchers.IO) {
                            val (staffId, staffName) = getAddedByInfo()
                            val timestamp = getCurrentTimestamp()
                            val userToSave = if (event.groupId != null) {
                                val group = groupDao.findGroupById(event.groupId)
                                event.user.copy(
                                    fullCode = event.user.fullCode?.uppercase() ?: "",
                                    groupId = event.groupId, groupName = group?.name,
                                    addedBy = staffId, addedByName = staffName, addedAt = timestamp
                                )
                            } else {
                                event.user.copy(
                                    fullCode = event.user.fullCode?.uppercase() ?: "",
                                    addedBy = staffId, addedByName = staffName, addedAt = timestamp
                                )
                            }
                            updateData.addUsers(listOf(userToSave))
                            if (event.groupId != null) addUserToGroup(userToSave.odooId, event.groupId)
                            validationCache.remove("nid_${userToSave.nationalId}")
                            validationCache.remove("code_${userToSave.fullCode}")

                            // NEW: Mark GuestPhones as promoted
                            if (isFromPromotion && prefillPhone.isNotBlank()) {
                                markGuestPromotedInSheets(prefillPhone, userToSave.fullCode ?: "")
                            }

                            _state.emit(AddUserState.Success())
                        }
                    }

                    is AddUserIntent.SetStatusIdeal -> {
                        _state.emit(AddUserState.Ideal)
                    }

                    is AddUserIntent.UploadAllAndSave -> {
                        _state.emit(AddUserState.Loading)
                        withContext(Dispatchers.IO) {
                            val (staffId, staffName) = getAddedByInfo()
                            val timestamp = getCurrentTimestamp()
                            val userToSave = if (event.groupId != null) {
                                val group = groupDao.findGroupById(event.groupId)
                                event.user.copy(
                                    fullCode = event.user.fullCode?.uppercase() ?: "",
                                    image = null, idCardImage = null,
                                    groupId = event.groupId, groupName = group?.name,
                                    addedBy = staffId, addedByName = staffName, addedAt = timestamp
                                )
                            } else {
                                event.user.copy(
                                    fullCode = event.user.fullCode?.uppercase() ?: "",
                                    image = null, idCardImage = null,
                                    addedBy = staffId, addedByName = staffName, addedAt = timestamp
                                )
                            }
                            updateData.addUsers(listOf(userToSave))
                            if (event.groupId != null) addUserToGroup(userToSave.odooId, event.groupId)
                            validationCache.remove("nid_${userToSave.nationalId}")
                            validationCache.remove("code_${userToSave.fullCode}")

                            _state.emit(AddUserState.Success())

                            // Enqueue images
                            if (event.profileImageUri != null || event.idCardImageUri != null) {
                                imageUploadManager.enqueue(
                                    fullCode = userToSave.fullCode ?: "",
                                    profileImageUri = event.profileImageUri,
                                    idCardImageUri = event.idCardImageUri
                                )
                            }

                            // NEW: Mark GuestPhones as promoted
                            if (isFromPromotion && prefillPhone.isNotBlank()) {
                                markGuestPromotedInSheets(prefillPhone, userToSave.fullCode ?: "")
                            }
                        }
                    }

                    is AddUserIntent.ExtractIdData -> {
                        _state.emit(AddUserState.OcrProcessing)
                        withContext(Dispatchers.IO) {
                            try {
                                val extractedData = nationalIdOcrUseCase.extractFromImage(event.imageUri)
                                if (extractedData != null && extractedData.hasAnyData()) {
                                    _state.emit(AddUserState.IdDataExtracted(extractedData))
                                } else {
                                    _state.emit(AddUserState.OcrFailed("Could not extract data"))
                                }
                            } catch (e: Exception) {
                                _state.emit(AddUserState.OcrFailed(e.message))
                            }
                        }
                    }

                    else -> {}
                }
            } catch (ex: Exception) {
                _state.emit(AddUserState.Error(ex.message))
                ex.printStackTrace()
            }
        }
    }

    fun clearValidationCache() { validationCache.clear() }
}

/**
 * Validation result sealed class
 */
sealed class ValidationResult {
    object Idle : ValidationResult()
    object Loading : ValidationResult()
    object Valid : ValidationResult()
    data class FormatError(val message: String) : ValidationResult()
    data class Exists(val user: BeneficiaryEntity) : ValidationResult()
    data class Warning(val message: String, val user: BeneficiaryEntity?) : ValidationResult()
}
package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import com.darmasr.charity.R
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.BranchSummary
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.ImageType
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.ui.custom_compose.ErrorDialog
import com.darmasr.charity.ui.custom_compose.GroupSelector
import com.darmasr.charity.ui.custom_compose.CreateGroupDialog
import com.darmasr.charity.ui.custom_compose.LoadingDialog
import com.darmasr.charity.ui.custom_compose.SuccessDialog
import com.darmasr.charity.ui.viewmodels.AuthViewModel
import com.darmasr.charity.ui.viewmodels.UpdateUserViewModel
import com.darmasr.charity.ui.viewmodels.UploadStatusViewModel
import com.darmasr.charity.data.sync.ImageUploadManager
import com.darmasr.charity.ui.custom_compose.UploadStatusCard
import com.darmasr.charity.util.CodeParser
import com.darmasr.charity.util.LocaleHelper
import com.github.dhaval2404.imagepicker.ImagePicker
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode
import kotlinx.coroutines.launch
import com.darmasr.charity.ui.theme.AppColors

/**
 * UpdateUserScreen with FIXES:
 * 1. Phone number can be duplicated (warning only, not blocking)
 * 2. Code section is smaller (compact UI)
 * 3. Photo sections are bigger (120dp profile, 180x120 ID card)
 * 4. Admin can also edit users (not just Owner)
 * 5. SEARCH: Name search instead of phone search
 * 6. SEARCH: Code search only accepts fullCode format (DMQ260001)
 * 7. STRUCTURE FIX: Edit form is now separate from search block
 * 8. MODERN SEARCH UI: Tabs for search type, better layout
 * 9. MULTI-USER SELECTION: Dialog when multiple users have same name
 * 10. MANUAL CODE FIX: Field size fixed to show fully
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateUserScreen(
    navController: NavHostController,
    userId: Int = -1,
    viewModel: UpdateUserViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel(),
    uploadStatusViewModel: UploadStatusViewModel = hiltViewModel()
) {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isArabic = remember { LocaleHelper.isArabic(context) }
    val focusManager = LocalFocusManager.current

    // Upload status (same singleton as HomeScreen/AddUser)
    val uploadQueueState by uploadStatusViewModel.uploadState.collectAsState()
    var showUploadDetails by remember { mutableStateOf(false) }

    // ==================== PERMISSIONS ====================
    val currentStaff by authViewModel.currentStaff.collectAsState()
    val canDelete by remember {
        derivedStateOf {
            currentStaff?.getUserRole().let { it == UserRole.OWNER || it == UserRole.ADMIN }
        }
    }
    val canCreateGroup by remember {
        derivedStateOf {
            currentStaff?.getUserRole().let { it == UserRole.OWNER || it == UserRole.ADMIN }
        }
    }
    val canChangeBranchOrCode by remember {
        derivedStateOf {
            currentStaff?.getUserRole().let { it == UserRole.OWNER || it == UserRole.ADMIN }
        }
    }
    val isOwner by remember { derivedStateOf { currentStaff?.getUserRole() == UserRole.OWNER } }

    // ==================== BRANCH STATE ====================
    val branches by viewModel.branches.collectAsState()
    val isLoadingBranches by viewModel.isLoadingBranches.collectAsState()
    var selectedBranch by remember { mutableStateOf<BranchSummary?>(null) }
    var originalBranch by remember { mutableStateOf<BranchSummary?>(null) }
    var branchDropdownExpanded by remember { mutableStateOf(false) }
    val previewCode by viewModel.previewCode.collectAsState()
    var showBranchChangeWarning by remember { mutableStateOf(false) }
    var pendingBranchChange by remember { mutableStateOf<BranchSummary?>(null) }

    // ==================== CODE ENTRY MODE ====================
    var isManualCodeEntry by remember { mutableStateOf(false) }
    var manualCode by remember { mutableStateOf(TextFieldValue()) }
    var manualCodeError by remember { mutableStateOf<String?>(null) }
    var isValidatingManualCode by remember { mutableStateOf(false) }
    var isManualCodeValid by remember { mutableStateOf(false) }

    // ==================== GROUP STATE ====================
    var selectedGroup by remember { mutableStateOf<GroupEntity?>(null) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    val groups by viewModel.groups.collectAsState()
    val isLoadingGroups by viewModel.isLoadingGroups.collectAsState()

    // ==================== SEARCH STATE ====================
    var searchQuery by remember { mutableStateOf(TextFieldValue()) }
    var selectedSearchTab by remember { mutableStateOf(0) }  // 0=Code, 1=Name, 2=NationalID
    var searchError by remember { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }

    // Multiple users selection
    var showUserSelectionDialog by remember { mutableStateOf(false) }
    var matchingUsers by remember { mutableStateOf<List<BeneficiaryEntity>>(emptyList()) }

    // ==================== USER STATE ====================
    var userToEdit by remember { mutableStateOf<BeneficiaryEntity?>(null) }
    var isUserLoaded by remember { mutableStateOf(false) }
    var originalUserId by remember { mutableStateOf<Int?>(null) }
    var originalFullCode by remember { mutableStateOf<String?>(null) }
    var originalNationalId by remember { mutableStateOf<String?>(null) }
    var originalPhoneNumber by remember { mutableStateOf<String?>(null) }

    // ==================== FORM STATE ====================
    var name by remember { mutableStateOf(TextFieldValue()) }
    var numberOfMeals by remember { mutableStateOf(TextFieldValue()) }
    var fullCodeDisplay by remember { mutableStateOf(TextFieldValue()) }
    var nationalIdNumber by remember { mutableStateOf(TextFieldValue()) }
    var phoneNumber by remember { mutableStateOf(TextFieldValue()) }
    var job by remember { mutableStateOf(TextFieldValue()) }

    // ==================== PHOTO STATE ====================
    var profileImageUri by remember { mutableStateOf<Uri?>(null) }
    var idCardImageUri by remember { mutableStateOf<Uri?>(null) }
    var existingProfileImageUrl by remember { mutableStateOf<String?>(null) }
    var existingIdCardImageUrl by remember { mutableStateOf<String?>(null) }
    var currentImageType by remember { mutableStateOf<ImageType?>(null) }

    // ==================== DIALOG STATE ====================
    var showSuccessDialog by remember { mutableStateOf(false) }
    var showErrorDialog by remember { mutableStateOf(false) }
    var showLoading by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    // ==================== VALIDATION STATE ====================
    var nationalIdError by remember { mutableStateOf<String?>(null) }
    var isCheckingNationalId by remember { mutableStateOf(false) }
    var nationalIdExists by remember { mutableStateOf(false) }

    var phoneWarning by remember { mutableStateOf<String?>(null) }
    var isCheckingPhone by remember { mutableStateOf(false) }
    var phoneExists by remember { mutableStateOf(false) }

    // String resources
    val nationalIdMust14 = stringResource(R.string.national_id_must_14)
    val nationalIdOnlyNumbers = stringResource(R.string.national_id_only_numbers)
    val nationalIdExistsMsg = stringResource(R.string.national_id_exists)
    val phoneMust11 = stringResource(R.string.phone_must_11)
    val phoneOnlyNumbers = stringResource(R.string.phone_only_numbers)
    val phoneExistsWarning = if (isArabic) "رقم الهاتف مسجل لمستفيد آخر" else "Phone registered to another beneficiary"

    // Search tab titles
    val searchTabs = listOf(
        if (isArabic) "الكود" else "Code",
        if (isArabic) "الاسم" else "Name",
        if (isArabic) "الرقم القومي" else "National ID"
    )

    // ==================== LOAD DATA ====================
    LaunchedEffect(Unit) {
        viewModel.loadGroups()
        viewModel.loadBranches()
    }

    LaunchedEffect(userToEdit) {
        userToEdit?.let { user ->
            selectedGroup = viewModel.getUserGroup(user.odooId)
            viewModel.getUserBranchSummary(user.branchId).let { selectedBranch = it; originalBranch = it }
            if (selectedBranch == null && !user.fullCode.isNullOrBlank()) {
                CodeParser.parse(user.fullCode!!)?.let { parts ->
                    branches.find { it.prefix.equals(parts.prefix, ignoreCase = true) }?.let {
                        selectedBranch = it; originalBranch = it
                    }
                }
            }
        }
    }

    LaunchedEffect(selectedBranch) {
        selectedBranch?.let { viewModel.loadPreviewCode(it.branchId) }
    }

    // ==================== HELPER FUNCTIONS ====================
    fun clearUserAndForm() {
        userToEdit = null
        isUserLoaded = false
        originalUserId = null
        originalFullCode = null
        originalNationalId = null
        originalPhoneNumber = null
        originalBranch = null
        name = TextFieldValue()
        numberOfMeals = TextFieldValue()
        fullCodeDisplay = TextFieldValue()
        nationalIdNumber = TextFieldValue()
        phoneNumber = TextFieldValue()
        job = TextFieldValue()
        existingProfileImageUrl = null
        existingIdCardImageUrl = null
        profileImageUri = null
        idCardImageUri = null
        nationalIdError = null
        nationalIdExists = false
        phoneWarning = null
        phoneExists = false
        selectedGroup = null
        selectedBranch = null
        isManualCodeEntry = false
        manualCode = TextFieldValue()
        manualCodeError = null
        isManualCodeValid = false
        searchQuery = TextFieldValue()
        searchError = null
    }

    fun loadUserIntoForm(user: BeneficiaryEntity) {
        userToEdit = user
        originalUserId = user.odooId
        originalFullCode = user.fullCode ?: user.odooId.toString()
        originalNationalId = user.nationalId
        originalPhoneNumber = user.phoneNumber
        name = TextFieldValue(user.name ?: "")
        numberOfMeals = TextFieldValue(user.count.toString())
        fullCodeDisplay = TextFieldValue(user.fullCode ?: user.odooId.toString())
        nationalIdNumber = TextFieldValue(user.nationalId ?: "")
        phoneNumber = TextFieldValue(user.phoneNumber ?: "")
        job = TextFieldValue(user.job ?: "")
        existingProfileImageUrl = user.image
        existingIdCardImageUrl = user.idCardImage
        profileImageUri = null
        idCardImageUri = null
        nationalIdError = null
        nationalIdExists = false
        phoneWarning = null
        phoneExists = false
        isUserLoaded = true
        isManualCodeEntry = false
        manualCode = TextFieldValue()
        manualCodeError = null
        isManualCodeValid = false
    }

    fun performSearch() {
        searchError = null
        val value = searchQuery.text.trim()

        if (value.isBlank()) {
            searchError = if (isArabic) "أدخل قيمة للبحث" else "Enter a value to search"
            return
        }

        // Validation based on selected tab
        when (selectedSearchTab) {
            0 -> { // Code - must be fullCode format
                if (!value.any { it.isLetter() } || !value.any { it.isDigit() }) {
                    searchError = if (isArabic) "أدخل الكود الكامل مثل DMQ260001" else "Enter full code like DMQ260001"
                    return
                }
            }
            1 -> { // Name - at least 2 chars
                if (value.length < 2) {
                    searchError = if (isArabic) "أدخل حرفين على الأقل" else "Enter at least 2 characters"
                    return
                }
            }
            2 -> { // National ID - exactly 14 digits
                if (value.length != 14 || !value.all { it.isDigit() }) {
                    searchError = if (isArabic) "الرقم القومي يجب أن يكون 14 رقم" else "National ID must be exactly 14 digits"
                    return
                }
            }
        }

        focusManager.clearFocus()

        coroutineScope.launch {
            isSearching = true

            when (selectedSearchTab) {
                0 -> { // Code search
                    val user = viewModel.findUserBySearchType(value, UpdateUserViewModel.SearchType.FULL_CODE)
                    isSearching = false
                    if (user != null) {
                        loadUserIntoForm(user)
                    } else {
                        searchError = context.getString(R.string.user_not_found)
                    }
                }
                1 -> { // Name search
                    val users = viewModel.findUsersByName(value)
                    isSearching = false
                    when {
                        users.isEmpty() -> {
                            searchError = context.getString(R.string.user_not_found)
                        }
                        users.size == 1 -> {
                            loadUserIntoForm(users.first())
                        }
                        else -> {
                            // Multiple users found - show selection dialog
                            matchingUsers = users
                            showUserSelectionDialog = true
                        }
                    }
                }
                2 -> { // National ID search
                    val user = viewModel.findUserBySearchType(value, UpdateUserViewModel.SearchType.NATIONAL_ID)
                    isSearching = false
                    if (user != null) {
                        loadUserIntoForm(user)
                    } else {
                        searchError = context.getString(R.string.user_not_found)
                    }
                }
            }
        }
    }

    // ==================== MANUAL CODE VALIDATION ====================
    fun validateManualCodeInput(code: String) {
        val normalized = code.uppercase().trim()

        if (normalized == originalFullCode?.uppercase()) {
            manualCodeError = null
            isManualCodeValid = true
            return
        }

        if (normalized.isEmpty()) {
            manualCodeError = null
            isManualCodeValid = false
            return
        }

        isValidatingManualCode = true
        viewModel.validateManualCode(normalized, excludeUserId = originalUserId) { isValid, error ->
            isValidatingManualCode = false
            isManualCodeValid = isValid
            manualCodeError = error

            if (isValid) {
                coroutineScope.launch {
                    viewModel.getBranchFromCode(normalized)?.let { branch ->
                        selectedBranch = branch
                    }
                }
            }
        }
    }

    // ==================== VALIDATION ====================
    fun validateNationalId(id: String) {
        nationalIdError = when {
            id.isEmpty() -> null
            id.length != 14 -> nationalIdMust14
            !id.all { it.isDigit() } -> nationalIdOnlyNumbers
            else -> null
        }
        if (id == originalNationalId) {
            nationalIdExists = false
            if (id.length == 14) nationalIdError = null
            return
        }
        if (nationalIdError == null && id.length == 14) {
            isCheckingNationalId = true
            viewModel.checkNationalIdExistsWithUser(id, excludeUserId = originalUserId) { exists, _ ->
                isCheckingNationalId = false
                nationalIdExists = exists
                if (exists) nationalIdError = nationalIdExistsMsg
            }
        } else {
            nationalIdExists = false
        }
    }

    fun validatePhone(phone: String) {
        phoneWarning = null

        if (phone.isNotEmpty()) {
            if (phone.length != 11) {
                phoneWarning = phoneMust11
            } else if (!phone.all { it.isDigit() }) {
                phoneWarning = phoneOnlyNumbers
            }
        }

        if (phone == originalPhoneNumber) {
            phoneExists = false
            if (phone.length == 11 && phone.all { it.isDigit() }) phoneWarning = null
            return
        }

        if (phoneWarning == null && phone.length == 11) {
            isCheckingPhone = true
            viewModel.checkPhoneNumberExistsWithUser(phone, excludeUserId = originalUserId) { exists, _ ->
                isCheckingPhone = false
                phoneExists = exists
                if (exists) {
                    phoneWarning = phoneExistsWarning
                }
            }
        } else {
            phoneExists = false
        }
    }

    // ==================== LOAD USER ====================
    LaunchedEffect(userId) {
        if (userId > 0) {
            isSearching = true
            viewModel.findUserById(userId)?.let { loadUserIntoForm(it) }
                ?: run { searchError = context.getString(R.string.user_not_found) }
            isSearching = false
        }
    }

    // ==================== QR SCANNER FOR SEARCH ====================
    val searchQrCodeLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        when (result) {
            is QRResult.QRSuccess -> {
                searchQuery = TextFieldValue(result.content.rawValue ?: "")
                selectedSearchTab = 0  // Switch to code tab
                performSearch()
            }
            is QRResult.QRError -> {
                showErrorDialog = true
                errorMsg = "${result.exception.message}"
            }
            QRResult.QRMissingPermission -> {
                showErrorDialog = true
                errorMsg = context.getString(R.string.camera_permission_required)
            }
            QRResult.QRUserCanceled -> {}
        }
    }

    // ==================== QR SCANNER FOR MANUAL CODE ENTRY ====================
    val manualCodeQrLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        when (result) {
            is QRResult.QRSuccess -> {
                val scannedCode = result.content.rawValue ?: ""
                isManualCodeEntry = true
                manualCode = TextFieldValue(scannedCode.uppercase())
                if (scannedCode.length >= 3) validateManualCodeInput(scannedCode)
            }
            is QRResult.QRError -> {
                showErrorDialog = true
                errorMsg = "${result.exception.message}"
            }
            QRResult.QRMissingPermission -> {
                showErrorDialog = true
                errorMsg = context.getString(R.string.camera_permission_required)
            }
            QRResult.QRUserCanceled -> {}
        }
    }

    // ==================== IMAGE PICKER ====================
    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        showLoading = false
        result.data?.data?.let { uri ->
            when (currentImageType) {
                ImageType.PROFILE -> profileImageUri = uri
                ImageType.ID_CARD -> idCardImageUri = uri
                null -> {}
            }
        }
        currentImageType = null
    }

    fun openImagePicker(imageType: ImageType) {
        currentImageType = imageType
        (context as? Activity)?.let { activity ->
            ImagePicker.with(activity)
                .compress(512)
                .crop(
                    if (imageType == ImageType.PROFILE) 1f else 16f,
                    if (imageType == ImageType.PROFILE) 1f else 10f
                )
                .createIntent {
                    imageLauncher.launch(it)
                }
        }
    }

    // ==================== FORM VALIDATION ====================
    val branchChanged = originalBranch != null && selectedBranch != null && originalBranch!!.branchId != selectedBranch!!.branchId
    val codeChanged = isManualCodeEntry && manualCode.text.uppercase().trim() != originalFullCode?.uppercase()

    val isPhoneFormatValid = phoneNumber.text.isEmpty() ||
            (phoneNumber.text.length == 11 && phoneNumber.text.all { it.isDigit() })

    val isFormValid = name.text.isNotBlank() &&
            (nationalIdNumber.text.isEmpty() || (nationalIdNumber.text.length == 14 && !nationalIdExists && nationalIdError == null)) &&
            isPhoneFormatValid &&
            numberOfMeals.text.isNotEmpty() &&
            (!isManualCodeEntry || (isManualCodeValid && manualCode.text.isNotBlank())) &&
            (selectedBranch != null || (isManualCodeEntry && isManualCodeValid))

    // ==================== UPDATE USER ====================
    fun updateUser() {
        val user = userToEdit ?: return
        if (name.text.isBlank()) {
            showErrorDialog = true
            errorMsg = context.getString(R.string.please_enter_name)
            return
        }
        if (numberOfMeals.text.isBlank()) {
            showErrorDialog = true
            errorMsg = context.getString(R.string.please_enter_meals)
            return
        }
        if (nationalIdNumber.text.isNotEmpty() && nationalIdNumber.text.length != 14) {
            showErrorDialog = true
            errorMsg = context.getString(R.string.national_id_must_exactly_14)
            return
        }
        if (nationalIdExists) {
            showErrorDialog = true
            errorMsg = context.getString(R.string.national_id_exists_db)
            return
        }
        if (phoneNumber.text.isNotEmpty() && phoneNumber.text.length != 11) {
            showErrorDialog = true
            errorMsg = context.getString(R.string.phone_must_exactly_11)
            return
        }

        if (isManualCodeEntry) {
            if (manualCode.text.isBlank()) {
                showErrorDialog = true
                errorMsg = context.getString(R.string.please_enter_code)
                return
            }
            if (!isManualCodeValid) {
                showErrorDialog = true
                errorMsg = manualCodeError ?: context.getString(R.string.invalid_code)
                return
            }
        }

        showLoading = true
        coroutineScope.launch {
            try {
                val newFullCode: String
                val newNumericId: Int

                when {
                    isManualCodeEntry && codeChanged -> {
                        val normalizedCode = manualCode.text.uppercase().trim()
                        val codeParts = CodeParser.parse(normalizedCode)
                        if (codeParts == null) {
                            showLoading = false
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.invalid_code_format)
                            return@launch
                        }
                        newFullCode = normalizedCode
                        newNumericId = codeParts.number
                    }
                    branchChanged && !isManualCodeEntry -> {
                        val generatedCode = viewModel.generateAndReserveCode(selectedBranch!!.branchId)
                        if (generatedCode == null) {
                            showLoading = false
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.failed_to_generate_code)
                            return@launch
                        }
                        newFullCode = generatedCode
                        newNumericId = CodeParser.extractNumber(generatedCode) ?: user.odooId
                    }
                    else -> {
                        newFullCode = user.fullCode.ifBlank { user.odooId.toString() }
                        newNumericId = user.odooId
                    }
                }

                var finalProfileUrl = existingProfileImageUrl
                var finalIdCardUrl = existingIdCardImageUrl
                // Save immediately — images upload in background (same as AddUser)

                val finalBranch = if (isManualCodeEntry && isManualCodeValid) {
                    viewModel.getBranchFromCode(newFullCode) ?: selectedBranch
                } else selectedBranch

                val updatedUser = user.copy(
                    fullCode = newFullCode,
                    odooId = newNumericId,
                    name = name.text.trim(),
                    count = numberOfMeals.text.toIntOrNull() ?: user.count,
                    nationalId = nationalIdNumber.text.trim().ifBlank { null },
                    phoneNumber = phoneNumber.text.trim().ifBlank { null },
                    job = job.text.trim().ifBlank { null },
                    image = finalProfileUrl,
                    idCardImage = finalIdCardUrl,
                    groupId = selectedGroup?.groupId,
                    groupName = selectedGroup?.name,
                    branchId = finalBranch?.branchId,
                    branchName = finalBranch?.name
                )

                if (newNumericId != originalUserId && originalUserId != null) {
                    viewModel.updateUserWithNewCode(originalUserId!!, updatedUser)
                } else {
                    viewModel.updateUser(updatedUser)
                }
                viewModel.updateUserGroup(updatedUser.odooId, selectedGroup?.groupId)

                // Enqueue images to background upload (same as AddUser)
                if (profileImageUri != null || idCardImageUri != null) {
                    uploadStatusViewModel.enqueueUpload(
                        newFullCode,
                        profileImageUri,
                        idCardImageUri
                    )
                }

                showLoading = false
                showSuccessDialog = true
                userToEdit = updatedUser
                originalUserId = updatedUser.odooId
                originalFullCode = updatedUser.fullCode
                originalNationalId = updatedUser.nationalId
                originalPhoneNumber = updatedUser.phoneNumber
                originalBranch = finalBranch
                selectedBranch = finalBranch
                fullCodeDisplay = TextFieldValue(newFullCode)
                existingProfileImageUrl = finalProfileUrl
                existingIdCardImageUrl = finalIdCardUrl
                profileImageUri = null
                idCardImageUri = null
                isManualCodeEntry = false
                manualCode = TextFieldValue()
                manualCodeError = null
            } catch (e: Exception) {
                showLoading = false
                showErrorDialog = true
                errorMsg = e.message ?: context.getString(R.string.update_failed)
            }
        }
    }

    fun deleteUser() {
        if (!canDelete) return
        val user = userToEdit ?: return
        showLoading = true
        coroutineScope.launch {
            try {
                viewModel.deleteUser(user)
                showLoading = false
                navController.navigateUp()
            } catch (e: Exception) {
                showLoading = false
                showErrorDialog = true
                errorMsg = e.message ?: context.getString(R.string.delete_failed)
            }
        }
    }

    // ==================== UI ====================
    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.update_user),
                showBack = true,
                onBackClick = { navController.navigateUp() },
                actions = {
                    if (isUserLoaded && userToEdit != null && canDelete) {
                        IconButton(onClick = { showDeleteConfirmDialog = true }) {
                            Icon(Icons.Default.Delete, stringResource(R.string.delete_user), tint = AppColors.errorBright)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ==================== MODERN SEARCH SECTION ====================
            if (!isUserLoaded) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.PersonSearch,
                                null,
                                Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(R.string.search_for_user),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(Modifier.height(20.dp))

                        // Search Type Tabs
                        TabRow(
                            selectedTabIndex = selectedSearchTab,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp)),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.primary
                        ) {
                            searchTabs.forEachIndexed { index, title ->
                                Tab(
                                    selected = selectedSearchTab == index,
                                    onClick = {
                                        selectedSearchTab = index
                                        searchError = null
                                        searchQuery = TextFieldValue()
                                    },
                                    text = {
                                        Text(
                                            title,
                                            fontWeight = if (selectedSearchTab == index) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 14.sp
                                        )
                                    },
                                    icon = {
                                        Icon(
                                            when (index) {
                                                0 -> Icons.Default.QrCode
                                                1 -> Icons.Default.Person
                                                else -> Icons.Default.Badge
                                            },
                                            null,
                                            Modifier.size(20.dp)
                                        )
                                    }
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Search Input Field
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = when (selectedSearchTab) {
                                    2 -> { // National ID - only digits, max 14
                                        if (it.text.length <= 14 && it.text.all { c -> c.isDigit() }) it else searchQuery
                                    }
                                    else -> it
                                }
                                searchError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(
                                    when (selectedSearchTab) {
                                        0 -> "DMQ260001"
                                        1 -> if (isArabic) "محمد أحمد" else "Ahmed Mohamed"
                                        else -> "29901011234567"
                                    },
                                    color = AppColors.textSecondary
                                )
                            },
                            label = {
                                Text(
                                    when (selectedSearchTab) {
                                        0 -> if (isArabic) "الكود الكامل" else "Full Code"
                                        1 -> if (isArabic) "اسم المستفيد" else "Beneficiary Name"
                                        else -> if (isArabic) "الرقم القومي (14 رقم)" else "National ID (14 digits)"
                                    }
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    when (selectedSearchTab) {
                                        0 -> Icons.Default.QrCode
                                        1 -> Icons.Default.Person
                                        else -> Icons.Default.Badge
                                    },
                                    null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.text.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = TextFieldValue() }) {
                                        Icon(Icons.Default.Clear, null)
                                    }
                                }
                            },
                            isError = searchError != null,
                            supportingText = searchError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (selectedSearchTab == 2) KeyboardType.Number else KeyboardType.Text,
                                imeAction = ImeAction.Search
                            ),
                            keyboardActions = KeyboardActions(onSearch = { performSearch() }),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(Modifier.height(16.dp))

                        // Search Button
                        Button(
                            onClick = { performSearch() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !isSearching && searchQuery.text.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    Modifier.size(24.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Search, null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (isArabic) "بحث" else "Search",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // QR Scanner Button
                        OutlinedButton(
                            onClick = { searchQrCodeLauncher.launch(null) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(
                                painterResource(R.drawable.qr_code_svgrepo_com),
                                stringResource(R.string.scan_qr),
                                Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.scan_qr), fontWeight = FontWeight.Medium)
                        }

                        // Hint text
                        Spacer(Modifier.height(12.dp))
                        Text(
                            when (selectedSearchTab) {
                                0 -> if (isArabic) "أدخل الكود الكامل مثل DMQ260001" else "Enter full code like DMQ260001"
                                1 -> if (isArabic) "أدخل جزء من الاسم (حرفين على الأقل)" else "Enter part of name (at least 2 chars)"
                                else -> if (isArabic) "أدخل الرقم القومي المكون من 14 رقم" else "Enter 14-digit national ID"
                            },
                            fontSize = 12.sp,
                            color = AppColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }  // ← END OF SEARCH SECTION

            // ==================== EDIT FORM ====================
            if (isUserLoaded && userToEdit != null) {
                // User Header Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(Color.LightGray),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                profileImageUri != null -> Image(
                                    rememberAsyncImagePainter(profileImageUri),
                                    null,
                                    Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                !existingProfileImageUrl.isNullOrEmpty() -> AsyncImage(
                                    existingProfileImageUrl,
                                    null,
                                    Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                else -> Icon(Icons.Default.Person, null, Modifier.size(32.dp), tint = AppColors.textSecondary)
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.editing_user),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                            Text(
                                userToEdit!!.name ?: stringResource(R.string.unknown),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                if (isManualCodeEntry && manualCode.text.isNotBlank())
                                    manualCode.text.uppercase()
                                else
                                    fullCodeDisplay.text,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = {
                            clearUserAndForm()
                        }) {
                            Icon(
                                Icons.Default.Close,
                                stringResource(R.string.search_another),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))

                // ==================== CODE ENTRY SECTION (FIXED SIZE) ====================
                if (canChangeBranchOrCode) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                stringResource(R.string.beneficiary_code),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(12.dp))

                            // Toggle: Auto vs Manual
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !isManualCodeEntry,
                                    onClick = {
                                        isManualCodeEntry = false
                                        manualCode = TextFieldValue()
                                        manualCodeError = null
                                        isManualCodeValid = false
                                    },
                                    label = { Text(stringResource(R.string.use_auto), fontSize = 13.sp) },
                                    leadingIcon = if (!isManualCodeEntry) {
                                        { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) }
                                    } else null,
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = isManualCodeEntry,
                                    onClick = {
                                        isManualCodeEntry = true
                                        manualCode = TextFieldValue(originalFullCode ?: "")
                                        isManualCodeValid = true
                                    },
                                    label = { Text(stringResource(R.string.enter_manually), fontSize = 13.sp) },
                                    leadingIcon = if (isManualCodeEntry) {
                                        { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) }
                                    } else null,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(12.dp))

                            if (isManualCodeEntry) {
                                // Manual code entry with QR scanner
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    OutlinedTextField(
                                        value = manualCode,
                                        onValueChange = {
                                            manualCode = it
                                            if (it.text.length >= 3) validateManualCodeInput(it.text)
                                            else { manualCodeError = null; isManualCodeValid = false }
                                        },
                                        label = { Text(stringResource(R.string.enter_code)) },
                                        placeholder = { Text("DMQ260001") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        isError = manualCodeError != null,
                                        supportingText = {
                                            when {
                                                manualCodeError != null -> Text(manualCodeError!!, color = MaterialTheme.colorScheme.error)
                                                manualCode.text == originalFullCode -> Text(stringResource(R.string.original_code), color = AppColors.textSecondary)
                                            }
                                        },
                                        trailingIcon = {
                                            when {
                                                isValidatingManualCode -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                                manualCodeError != null -> Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
                                                isManualCodeValid && manualCode.text.isNotBlank() -> Icon(Icons.Default.CheckCircle, null, tint = AppColors.success)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    )

                                    Spacer(Modifier.width(8.dp))

                                    // QR Scanner Button for manual code
                                    IconButton(
                                        onClick = { manualCodeQrLauncher.launch(null) },
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .size(48.dp)
                                            .background(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                                RoundedCornerShape(10.dp)
                                            )
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.qr_code_svgrepo_com),
                                            contentDescription = stringResource(R.string.scan_qr),
                                            modifier = Modifier.size(26.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            } else {
                                // Auto code display
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = AppColors.successBg,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Code, null, tint = AppColors.success, modifier = Modifier.size(22.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = if (branchChanged) previewCode ?: "..." else fullCodeDisplay.text,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp
                                        )
                                        if (branchChanged) {
                                            Spacer(Modifier.width(8.dp))
                                            Surface(
                                                color = AppColors.warning.copy(alpha = 0.2f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    if (isArabic) "جديد" else "NEW",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AppColors.warningDark,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                // ==================== BRANCH SELECTOR ====================
                if (canChangeBranchOrCode && !isManualCodeEntry) {
                    Text(
                        stringResource(R.string.branch) + " *",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                    )

                    ExposedDropdownMenuBox(
                        expanded = branchDropdownExpanded,
                        onExpandedChange = { branchDropdownExpanded = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    ) {
                        OutlinedTextField(
                            value = selectedBranch?.getDisplayWithPrefix(isArabic) ?: stringResource(R.string.select_branch),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.branch)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = branchDropdownExpanded) },
                            leadingIcon = { Icon(Icons.Default.Business, null) },
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = branchDropdownExpanded,
                            onDismissRequest = { branchDropdownExpanded = false }
                        ) {
                            if (isLoadingBranches) {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(24.dp))
                                }
                            } else {
                                branches.forEach { branch ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(branch.getDisplayWithPrefix(isArabic), fontWeight = FontWeight.Medium)
                                                if (branch.branchId != originalBranch?.branchId) {
                                                    Text(
                                                        stringResource(R.string.new_code_will_be, branch.previewNextCode()),
                                                        fontSize = 12.sp,
                                                        color = AppColors.warning
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            if (branch.branchId != originalBranch?.branchId) {
                                                pendingBranchChange = branch
                                                showBranchChangeWarning = true
                                            } else {
                                                selectedBranch = branch
                                            }
                                            branchDropdownExpanded = false
                                        },
                                        leadingIcon = {
                                            if (selectedBranch?.branchId == branch.branchId)
                                                Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (branchChanged && !isManualCodeEntry) {
                        Spacer(Modifier.height(8.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                            colors = CardDefaults.cardColors(containerColor = AppColors.warningBg),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, null, tint = AppColors.warning)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(stringResource(R.string.branch_change_warning), fontWeight = FontWeight.Bold, color = AppColors.warningDark)
                                    Text(stringResource(R.string.new_code_will_be, previewCode ?: "..."), fontSize = 14.sp, color = AppColors.warningDark)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                if (isManualCodeEntry && codeChanged && isManualCodeValid) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = AppColors.warningBg),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, null, tint = AppColors.warning)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(stringResource(R.string.code_will_change), fontWeight = FontWeight.Bold, color = AppColors.warningDark)
                                Text("${originalFullCode} → ${manualCode.text.uppercase()}", fontSize = 14.sp, color = AppColors.warningDark)
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                // ==================== UPLOAD STATUS ====================
                UploadStatusCard(
                    state = uploadQueueState,
                    isArabic = isArabic,
                    expanded = showUploadDetails,
                    onToggleExpand = { showUploadDetails = !showUploadDetails },
                    onRetryAll = { uploadStatusViewModel.retryAll() },
                    onRetrySingle = { code -> uploadStatusViewModel.retrySingle(code) },
                    onDismiss = { uploadStatusViewModel.dismissAll(); showUploadDetails = false },
                    onDismissSingle = { code -> uploadStatusViewModel.dismissSingle(code) }
                )

                // ==================== PHOTOS SECTION ====================
                Text(
                    stringResource(R.string.photos),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(120.dp)
                                .clip(CircleShape)
                                .background(Color.LightGray)
                                .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .clickable { openImagePicker(ImageType.PROFILE) }
                        ) {
                            when {
                                profileImageUri != null -> Image(rememberAsyncImagePainter(profileImageUri), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                !existingProfileImageUrl.isNullOrEmpty() -> AsyncImage(existingProfileImageUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                else -> Icon(Icons.Default.AddAPhoto, null, Modifier.size(40.dp), tint = AppColors.textSecondary)
                            }
                        }
                        // X button to clear profile photo
                        if (profileImageUri != null || !existingProfileImageUrl.isNullOrEmpty()) {
                            Box(
                                modifier = Modifier
                                    .offset(x = 40.dp, y = (-28).dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color.Red)
                                    .clickable {
                                        profileImageUri = null
                                        existingProfileImageUrl = null
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Close, null, Modifier.size(16.dp), tint = Color.White)
                            }
                        }
                        if (profileImageUri == null && existingProfileImageUrl.isNullOrEmpty()) Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.profile_photo), fontSize = 12.sp, color = AppColors.textSecondary)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(180.dp)
                                .height(120.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.LightGray)
                                .border(3.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(12.dp))
                                .clickable { openImagePicker(ImageType.ID_CARD) }
                        ) {
                            when {
                                idCardImageUri != null -> Image(rememberAsyncImagePainter(idCardImageUri), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                !existingIdCardImageUrl.isNullOrEmpty() -> AsyncImage(existingIdCardImageUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.AddAPhoto, null, Modifier.size(32.dp), tint = AppColors.textSecondary)
                                    Text(stringResource(R.string.id_card), fontSize = 11.sp, color = AppColors.textSecondary)
                                }
                            }
                        }
                        // X button to clear ID card photo
                        if (idCardImageUri != null || !existingIdCardImageUrl.isNullOrEmpty()) {
                            Box(
                                modifier = Modifier
                                    .offset(x = 76.dp, y = (-28).dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color.Red)
                                    .clickable {
                                        idCardImageUri = null
                                        existingIdCardImageUrl = null
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Close, null, Modifier.size(16.dp), tint = Color.White)
                            }
                        }
                        if (idCardImageUri == null && existingIdCardImageUrl.isNullOrEmpty()) Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.id_card_photo), fontSize = 12.sp, color = AppColors.textSecondary)
                    }
                }
                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                // ==================== FORM FIELDS ====================
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name_label) + " *") },
                    leadingIcon = { Icon(Icons.Default.Person, null) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    singleLine = true
                )

                OutlinedTextField(
                    value = nationalIdNumber,
                    onValueChange = {
                        if (it.text.length <= 14 && it.text.all { c -> c.isDigit() }) {
                            nationalIdNumber = it
                            validateNationalId(it.text)
                        }
                    },
                    label = { Text(stringResource(R.string.national_id_14_digits)) },
                    leadingIcon = { Icon(Icons.Default.Badge, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    singleLine = true,
                    isError = nationalIdError != null,
                    trailingIcon = {
                        when {
                            isCheckingNationalId -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            nationalIdError != null -> Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
                            nationalIdNumber.text.length == 14 && !nationalIdExists -> Icon(Icons.Default.CheckCircle, null, tint = AppColors.success)
                        }
                    },
                    supportingText = {
                        when {
                            nationalIdError != null -> Text(nationalIdError!!, color = MaterialTheme.colorScheme.error)
                            nationalIdNumber.text.isNotEmpty() -> Text(
                                "${nationalIdNumber.text.length}/14",
                                color = if (nationalIdNumber.text.length == 14) AppColors.success else AppColors.textSecondary
                            )
                        }
                    }
                )

                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = {
                        if (it.text.length <= 11 && it.text.all { c -> c.isDigit() }) {
                            phoneNumber = it
                            validatePhone(it.text)
                        }
                    },
                    label = { Text(stringResource(R.string.phone_11_digits)) },
                    leadingIcon = { Icon(Icons.Default.Phone, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    singleLine = true,
                    isError = phoneWarning != null && !phoneExists,
                    trailingIcon = {
                        when {
                            isCheckingPhone -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            phoneExists -> Icon(Icons.Default.Info, null, tint = AppColors.warning)
                            phoneWarning != null && !phoneExists -> Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
                            phoneNumber.text.length == 11 -> Icon(Icons.Default.CheckCircle, null, tint = AppColors.success)
                        }
                    },
                    supportingText = {
                        when {
                            phoneExists -> Text(
                                phoneWarning!! + " " + (if (isArabic) "(مسموح التكرار)" else "(duplicates allowed)"),
                                color = AppColors.warning
                            )
                            phoneWarning != null && !phoneExists -> Text(phoneWarning!!, color = MaterialTheme.colorScheme.error)
                            phoneNumber.text.isNotEmpty() -> Text(
                                "${phoneNumber.text.length}/11",
                                color = if (phoneNumber.text.length == 11) AppColors.success else AppColors.textSecondary
                            )
                        }
                    }
                )

                OutlinedTextField(
                    value = job,
                    onValueChange = { job = it },
                    label = { Text(stringResource(R.string.job_occupation)) },
                    leadingIcon = { Icon(Icons.Default.Work, null) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))

                GroupSelector(
                    selectedGroup = selectedGroup,
                    groups = groups,
                    isLoading = isLoadingGroups,
                    onGroupSelected = { selectedGroup = it },
                    onCreateNewGroup = if (canCreateGroup) {{ showCreateGroupDialog = true }} else null,
                    enabled = !showLoading
                )
                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = numberOfMeals,
                    onValueChange = { if (it.text.all { c -> c.isDigit() }) numberOfMeals = it },
                    label = { Text(stringResource(R.string.number_of_meals) + " *") },
                    leadingIcon = { Icon(Icons.Default.Restaurant, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    singleLine = true
                )
                Spacer(Modifier.height(24.dp))

                Button(
                    onClick = { updateUser() },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !showLoading && isFormValid,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.success)
                ) {
                    Icon(Icons.Default.Save, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.save_changes), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    // ==================== DIALOGS ====================

    // User Selection Dialog - when multiple users have same name
    if (showUserSelectionDialog && matchingUsers.isNotEmpty()) {
        Dialog(
            onDismissRequest = {
                showUserSelectionDialog = false
                matchingUsers = emptyList()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .heightIn(max = 500.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.People,
                                null,
                                Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    if (isArabic) "اختر المستفيد" else "Select Beneficiary",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (isArabic) "تم العثور على ${matchingUsers.size} مستفيدين"
                                    else "${matchingUsers.size} users found",
                                    fontSize = 13.sp,
                                    color = AppColors.textSecondary
                                )
                            }
                        }
                        IconButton(onClick = {
                            showUserSelectionDialog = false
                            matchingUsers = emptyList()
                        }) {
                            Icon(Icons.Default.Close, null)
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))

                    // Users List
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(matchingUsers) { user ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        loadUserIntoForm(user)
                                        showUserSelectionDialog = false
                                        matchingUsers = emptyList()
                                    },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // User photo
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(Color.LightGray),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!user.image.isNullOrEmpty()) {
                                            AsyncImage(
                                                user.image,
                                                null,
                                                Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Icon(
                                                Icons.Default.Person,
                                                null,
                                                Modifier.size(28.dp),
                                                tint = AppColors.textSecondary
                                            )
                                        }
                                    }

                                    Spacer(Modifier.width(12.dp))

                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            user.name ?: "",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.QrCode,
                                                null,
                                                Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                user.fullCode ?: user.odooId.toString(),
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        if (!user.branchName.isNullOrEmpty()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.Business,
                                                    null,
                                                    Modifier.size(14.dp),
                                                    tint = AppColors.textSecondary
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    user.branchName!!,
                                                    fontSize = 12.sp,
                                                    color = AppColors.textSecondary
                                                )
                                            }
                                        }
                                    }

                                    // Meals badge
                                    Surface(
                                        color = AppColors.success.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.Restaurant,
                                                null,
                                                Modifier.size(16.dp),
                                                tint = AppColors.success
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                "${user.count}",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = AppColors.success
                                            )
                                        }
                                    }

                                    Spacer(Modifier.width(8.dp))

                                    Icon(
                                        Icons.Default.ChevronRight,
                                        null,
                                        tint = AppColors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBranchChangeWarning && pendingBranchChange != null) {
        AlertDialog(
            onDismissRequest = {
                showBranchChangeWarning = false
                pendingBranchChange = null
            },
            icon = { Icon(Icons.Default.Warning, null, Modifier.size(48.dp), tint = AppColors.warning) },
            title = { Text(stringResource(R.string.change_branch_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.change_branch_warning))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.new_code_will_be, pendingBranchChange!!.previewNextCode()),
                        fontWeight = FontWeight.Bold,
                        color = AppColors.warningDark
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedBranch = pendingBranchChange
                        showBranchChangeWarning = false
                        pendingBranchChange = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.warning)
                ) {
                    Text(stringResource(R.string.confirm_change))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBranchChangeWarning = false
                    pendingBranchChange = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showDeleteConfirmDialog && canDelete) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            icon = { Icon(Icons.Default.Warning, null, Modifier.size(48.dp), tint = AppColors.errorBright) },
            title = { Text(stringResource(R.string.delete_user)) },
            text = {
                Column {
                    Text(stringResource(R.string.delete_user_confirm, userToEdit?.name ?: ""))
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.this_action_cannot_be_undone), fontSize = 14.sp, color = AppColors.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        deleteUser()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.errorBright)
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { groupName ->
                coroutineScope.launch {
                    try {
                        selectedGroup = viewModel.createGroup(groupName)
                        showCreateGroupDialog = false
                    } catch (e: Exception) {
                        errorMsg = e.message ?: "Failed"
                        showErrorDialog = true
                        showCreateGroupDialog = false
                    }
                }
            }
        )
    }

    if (showSuccessDialog) {
        SuccessDialog(
            stringResource(R.string.success),
            stringResource(R.string.user_updated_successfully)
        ) {
            showSuccessDialog = false
            navController.popBackStack()
        }
    }

    if (showErrorDialog) {
        ErrorDialog(stringResource(R.string.error), errorMsg) {
            showErrorDialog = false
        }
    }

    if (showLoading) {
        LoadingDialog()
    }
}
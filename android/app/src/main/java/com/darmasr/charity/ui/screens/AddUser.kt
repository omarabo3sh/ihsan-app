package com.darmasr.charity.ui.screens

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil.compose.rememberAsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.darmasr.charity.R
import com.darmasr.charity.model.AddUserIntent
import com.darmasr.charity.model.AddUserState
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.BranchSummary
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.model.ImageType
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.ui.custom_compose.ErrorDialog
import com.darmasr.charity.ui.custom_compose.ExistingUserDialog
import com.darmasr.charity.ui.custom_compose.GroupSelector
import com.darmasr.charity.ui.custom_compose.CreateGroupDialog
import com.darmasr.charity.ui.custom_compose.LoadingDialog
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.AddUserViewModel
import com.darmasr.charity.ui.viewmodels.AuthViewModel
import com.darmasr.charity.ui.viewmodels.ValidationResult
import com.darmasr.charity.util.CodeParser
import com.darmasr.charity.util.LocaleHelper
import com.github.dhaval2404.imagepicker.ImagePicker
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * OPTIMIZED AddUserScreen
 *
 * PERFORMANCE IMPROVEMENTS:
 * 1. PARALLEL loading of branches and groups via loadInitialData()
 * 2. DEBOUNCED validation - waits 300ms after typing stops before DB query
 * 3. Uses ValidationResult sealed class for cleaner state management
 * 4. Reduced recomposition by using derived state
 *
 * Phone number can be duplicated (warning only, not blocking)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddUserScreen(
    navController: NavHostController?,
    viewModel: AddUserViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isArabic = remember { LocaleHelper.isArabic(context) }

    // ==================== ROLE-BASED PERMISSIONS ====================
    val currentStaff by authViewModel.currentStaff.collectAsState()
    val currentBranch by authViewModel.selectedBranch.collectAsState()
    val canCreateGroup = currentStaff?.getUserRole()?.let {
        it == UserRole.OWNER || it == UserRole.ADMIN
    } ?: false
    val isOwner = currentStaff?.getUserRole() == UserRole.OWNER

    // ==================== OPTIMIZED: LOADING STATE ====================
    val isInitialLoading by viewModel.isInitialLoading.collectAsState()
    val branches by viewModel.branches.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val previewCode by viewModel.previewCode.collectAsState()

    // ==================== BRANCH SELECTOR STATE ====================
    var selectedBranch by remember { mutableStateOf<BranchSummary?>(null) }
    var branchDropdownExpanded by remember { mutableStateOf(false) }

    // ==================== AUTO-GENERATED CODE ====================
    var useAutoCode by remember { mutableStateOf(true) }
    var manualCodeInput by remember { mutableStateOf(TextFieldValue()) }

    // ==================== GROUP SELECTOR STATE ====================
    var selectedGroup by remember { mutableStateOf<GroupEntity?>(null) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    // ==================== FORM FIELDS (pre-fill from promotion if available) ====================
    var name by remember { mutableStateOf(TextFieldValue(viewModel.prefillName)) }
    var numberOfMeals by remember { mutableStateOf(TextFieldValue(viewModel.prefillMealCount.toString())) }
    var nationalIdNumber by remember { mutableStateOf(TextFieldValue()) }
    var phoneNumber by remember { mutableStateOf(TextFieldValue(viewModel.prefillPhone)) }
    var job by remember { mutableStateOf(TextFieldValue()) }

    // ==================== PHOTOS ====================
    var profileImageUri by remember { mutableStateOf<Uri?>(null) }
    var idCardImageUri by remember { mutableStateOf<Uri?>(null) }
    var currentImageType by remember { mutableStateOf<ImageType?>(null) }
    var ocrEnabled by remember { mutableStateOf(false) }  // OCR off by default

    // ==================== DIALOGS ====================
    var showSuccessDialog by remember { mutableStateOf(false) }
    var showErrorDialog by remember { mutableStateOf(false) }
    var showLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    // ==================== OPTIMIZED: VALIDATION STATES (FROM VIEWMODEL) ====================
    val nationalIdValidation by viewModel.nationalIdValidation.collectAsState()
    val phoneValidation by viewModel.phoneValidation.collectAsState()
    val codeValidation by viewModel.codeValidation.collectAsState()

    // Derived validation info for UI
    val nationalIdError = remember(nationalIdValidation) {
        when (nationalIdValidation) {
            is ValidationResult.FormatError -> (nationalIdValidation as ValidationResult.FormatError).message
            is ValidationResult.Exists -> "National ID already exists"
            else -> null
        }
    }
    val existingUserByNationalId = remember(nationalIdValidation) {
        (nationalIdValidation as? ValidationResult.Exists)?.user
    }
    val isCheckingNationalId = nationalIdValidation is ValidationResult.Loading

    val phoneWarning = remember(phoneValidation) {
        when (phoneValidation) {
            is ValidationResult.FormatError -> (phoneValidation as ValidationResult.FormatError).message
            is ValidationResult.Warning -> (phoneValidation as ValidationResult.Warning).message
            else -> null
        }
    }
    val existingUserByPhone = remember(phoneValidation) {
        when (phoneValidation) {
            is ValidationResult.Warning -> (phoneValidation as ValidationResult.Warning).user
            else -> null
        }
    }
    val isCheckingPhone = phoneValidation is ValidationResult.Loading
    val phoneExists = phoneValidation is ValidationResult.Warning

    val codeNumberError = remember(codeValidation) {
        when (codeValidation) {
            is ValidationResult.Exists -> "Code already exists"
            else -> null
        }
    }
    val existingUserByCode = remember(codeValidation) {
        (codeValidation as? ValidationResult.Exists)?.user
    }
    val isCheckingCodeNumber = codeValidation is ValidationResult.Loading
    val codeNumberExists = codeValidation is ValidationResult.Exists

    // Existing user dialog state
    var showExistingUserDialog by remember { mutableStateOf(false) }
    var existingUserToShow by remember { mutableStateOf<BeneficiaryEntity?>(null) }
    var existingUserSource by remember { mutableStateOf("") }

    val addState = rememberUpdatedState(viewModel.state)

    // ==================== STRING RESOURCES ====================
    val nationalIdMust14 = stringResource(R.string.national_id_must_14)
    val phoneExistsWarning = if (isArabic) "رقم الهاتف مسجل لمستفيد آخر" else "Phone registered to another beneficiary"

    // ==================== OPTIMIZED: PARALLEL LOAD ON START ====================
    LaunchedEffect(Unit) {
        viewModel.loadInitialData()  // Loads branches AND groups in parallel
    }

    // Auto-select default branch for non-owners
    LaunchedEffect(branches, currentStaff) {
        if (selectedBranch == null && branches.isNotEmpty()) {
            val staffBranchId = currentStaff?.branchId
            selectedBranch = if (staffBranchId != null) {
                branches.find { it.branchId == staffBranchId }
            } else {
                branches.firstOrNull()
            }
        }
    }

    // Update preview code when branch changes
    LaunchedEffect(selectedBranch) {
        selectedBranch?.let { branch ->
            viewModel.loadPreviewCode(branch.branchId)
        }
    }

    // Auto-validate pre-filled phone from guest promotion
    LaunchedEffect(viewModel.isFromPromotion) {
        if (viewModel.isFromPromotion && viewModel.prefillPhone.isNotBlank()) {
            viewModel.validatePhone(viewModel.prefillPhone)
        }
    }

    // ==================== STATE HANDLER ====================
    LaunchedEffect(Unit) {
        launch {
            addState.value.collect { state ->
                when (state) {
                    is AddUserState.Error -> withContext(Dispatchers.Main) {
                        showLoading = false
                        showErrorDialog = true
                        errorMsg = state.message ?: "Unknown error"
                    }
                    AddUserState.Ideal -> {
                        showLoading = false
                    }
                    AddUserState.Loading -> {
                        showLoading = true
                    }
                    is AddUserState.Success -> {
                        showLoading = false
                        showSuccessDialog = true
                        selectedBranch?.let { branch ->
                            viewModel.loadPreviewCode(branch.branchId)
                        }
                    }
                    is AddUserState.ProfileImageUploaded -> {
                        // Handle legacy flow if needed
                    }
                    is AddUserState.IdCardImageUploaded -> {
                        // Handle legacy flow if needed
                    }
                    is AddUserState.ImageUploadedtoFireStore -> {
                        // Handle legacy flow if needed
                    }

                    // OCR States
                    AddUserState.OcrProcessing -> {
                        showLoading = true
                    }
                    is AddUserState.IdDataExtracted -> {
                        showLoading = false
                        val data = state.data

                        // Fill national ID if extracted and field is empty
                        if (!data.nationalId.isNullOrBlank() && nationalIdNumber.text.isBlank()) {
                            nationalIdNumber = TextFieldValue(data.nationalId)
                            viewModel.validateNationalId(data.nationalId)  // Trigger validation
                        }

                        // Fill name if extracted and field is empty
                        if (!data.name.isNullOrBlank() && name.text.isBlank()) {
                            name = TextFieldValue(data.name)
                        }

                        // Show toast
                        val extractedFields = mutableListOf<String>()
                        if (!data.nationalId.isNullOrBlank()) extractedFields.add("National ID")
                        if (!data.name.isNullOrBlank()) extractedFields.add("Name")

                        if (extractedFields.isNotEmpty()) {
                            val warnings = mutableListOf<String>()
                            if (!data.nationalId.isNullOrBlank() && data.shouldPromptForManualIdEntry()) {
                                warnings.add("⚠️ ID may be incorrect")
                            }
                            if (!data.name.isNullOrBlank() && data.shouldPromptForManualNameEntry()) {
                                warnings.add("⚠️ Name may be incorrect")
                            }

                            val message = if (warnings.isNotEmpty()) {
                                "Extracted: ${extractedFields.joinToString(", ")}\n${warnings.joinToString("\n")} - please verify!"
                            } else {
                                "✅ Extracted: ${extractedFields.joinToString(", ")}"
                            }

                            android.widget.Toast.makeText(
                                context,
                                message,
                                if (warnings.isNotEmpty()) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }

                        viewModel.handleEvent(AddUserIntent.SetStatusIdeal)
                    }
                    is AddUserState.OcrFailed -> {
                        showLoading = false
                        android.widget.Toast.makeText(
                            context,
                            "⚠️ Could not read ID card. Please enter data manually.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        viewModel.handleEvent(AddUserIntent.SetStatusIdeal)
                    }
                }
            }
        }
    }

    // ==================== QR SCANNER ====================
    val scanQrCodeLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        when (result) {
            is QRResult.QRError -> {
                showErrorDialog = true
                errorMsg = "${result.exception.message}"
            }
            QRResult.QRMissingPermission -> {
                showErrorDialog = true
                errorMsg = context.getString(R.string.camera_permission_required)
            }
            is QRResult.QRSuccess -> {
                val scannedCode = result.content.rawValue ?: ""
                useAutoCode = false
                manualCodeInput = TextFieldValue(scannedCode)
                viewModel.validateCode(scannedCode)  // OPTIMIZED: Use debounced validation
            }
            QRResult.QRUserCanceled -> {}
        }
    }

    // ==================== IMAGE PICKER ====================
    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        showLoading = false
        val uri = result.data?.data
        if (uri != null) {
            when (currentImageType) {
                ImageType.PROFILE -> profileImageUri = uri
                ImageType.ID_CARD -> {
                    idCardImageUri = uri
                    if (ocrEnabled) {
                        coroutineScope.launch {
                            viewModel.handleEvent(AddUserIntent.ExtractIdData(uri))
                        }
                    }
                }
                null -> {}
            }
        }
        currentImageType = null
    }

    fun openImagePicker(imageType: ImageType) {
        currentImageType = imageType
        (navController?.context as? Activity)?.let { activity ->
            ImagePicker.with(activity)
                .compress(512)
                .crop(
                    if (imageType == ImageType.PROFILE) 1f else 16f,
                    if (imageType == ImageType.PROFILE) 1f else 10f
                )
                .createIntent { intent ->
                    imageLauncher.launch(intent)
                    // Don't show loading - picker opens as system activity
                }
        }
    }

    // ==================== FORM VALIDATION ====================
    val isPhoneFormatValid = phoneNumber.text.isEmpty() ||
            (phoneNumber.text.length == 11 && phoneNumber.text.all { it.isDigit() })

    val isNationalIdValid = nationalIdNumber.text.length == 14 &&
            nationalIdValidation !is ValidationResult.Exists &&
            nationalIdValidation !is ValidationResult.FormatError

    val isCodeValid = useAutoCode || (
            manualCodeInput.text.isNotEmpty() &&
                    codeValidation !is ValidationResult.Exists
            )

    val isFormValid = name.text.isNotBlank() &&
            selectedBranch != null &&
            isNationalIdValid &&
            isPhoneFormatValid &&
            isCodeValid &&
            numberOfMeals.text.isNotEmpty()

    // ==================== UI ====================

    // Show loading overlay during initial load
    if (isInitialLoading) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CircularProgressIndicator()
                Text(
                    if (isArabic) "جاري التحميل..." else "Loading...",
                    color = Color.Gray
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ==================== HEADER ====================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { navController?.navigateUp() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
            }

            val branchLogoUrl = currentBranch?.logoUrl
            if (!branchLogoUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(branchLogoUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Branch Logo",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Fit,
                    loading = {
                        Image(
                            painter = painterResource(id = R.drawable.logo_small),
                            contentDescription = null,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Fit
                        )
                    },
                    error = {
                        Image(
                            painter = painterResource(id = R.drawable.logo_small),
                            contentDescription = "App Logo",
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.logo_small),
                    contentDescription = "Logo",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Fit
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.add_user_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = currentBranch?.getLocalizedName(isArabic)
                        ?: if (isArabic) "مؤسسة دار مصر الخيرية" else "Dar Masr Charity",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ==================== PROMOTION BANNER ====================
        if (viewModel.isFromPromotion) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Upgrade,
                        contentDescription = null,
                        tint = Color(0xFF4CAF50),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            "ترقية ضيف لمستفيد",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2E7D32),
                            fontSize = 14.sp
                        )
                        Text(
                            "أكمل بيانات المستفيد وأضف الصورة والرقم القومي",
                            fontSize = 12.sp,
                            color = Color(0xFF558B2F)
                        )
                    }
                }
            }
        }

        // ==================== PHOTOS SECTION ====================
        Text(
            stringResource(R.string.photos),
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // Profile Photo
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
                    if (profileImageUri != null) {
                        Image(
                            painter = rememberAsyncImagePainter(profileImageUri),
                            contentDescription = stringResource(R.string.profile_photo),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            Icons.Default.AddAPhoto,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = Color.Gray
                        )
                    }
                }
                // X button to clear profile photo
                if (profileImageUri != null) {
                    Box(
                        modifier = Modifier
                            .offset(x = 40.dp, y = (-28).dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.Red)
                            .clickable { profileImageUri = null },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, null, Modifier.size(16.dp), tint = Color.White)
                    }
                }
                if (profileImageUri == null) Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.profile_photo), fontSize = 12.sp, color = Color.Gray)
            }

            // ID Card Photo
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
                    if (idCardImageUri != null) {
                        Image(
                            painter = rememberAsyncImagePainter(idCardImageUri),
                            contentDescription = stringResource(R.string.id_card_photo),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.AddAPhoto,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = Color.Gray
                            )
                            Text(stringResource(R.string.id_card), fontSize = 11.sp, color = Color.Gray)
                        }
                    }
                }
                // X button to clear ID card photo
                if (idCardImageUri != null) {
                    Box(
                        modifier = Modifier
                            .offset(x = 76.dp, y = (-28).dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.Red)
                            .clickable { idCardImageUri = null },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, null, Modifier.size(16.dp), tint = Color.White)
                    }
                }
                if (idCardImageUri == null) Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.id_card_photo), fontSize = 12.sp, color = Color.Gray)
            }
        }

        // ==================== OCR TOGGLE ====================
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.DocumentScanner,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = if (ocrEnabled) MaterialTheme.colorScheme.primary else Color.Gray
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (isArabic) "قراءة البطاقة تلقائياً" else "Auto-read ID card (OCR)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (ocrEnabled) MaterialTheme.colorScheme.onSurface else Color.Gray
                    )
                    Text(
                        text = if (isArabic) "استخراج الاسم والرقم القومي" else "Extract name & national ID",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }
            }
            Switch(
                checked = ocrEnabled,
                onCheckedChange = { ocrEnabled = it }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(8.dp))

        // ==================== BRANCH SELECTOR ====================
        Text(
            text = stringResource(R.string.branch) + " *",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )

        ExposedDropdownMenuBox(
            expanded = branchDropdownExpanded,
            onExpandedChange = {
                if (isOwner || selectedBranch == null) {
                    branchDropdownExpanded = it
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            OutlinedTextField(
                value = selectedBranch?.getDisplayWithPrefix(isArabic)
                    ?: stringResource(R.string.select_branch),
                onValueChange = {},
                readOnly = true,
                enabled = isOwner || selectedBranch == null,
                label = { Text(stringResource(R.string.branch)) },
                trailingIcon = {
                    if (isOwner || selectedBranch == null) {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = branchDropdownExpanded)
                    } else {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color.Gray)
                    }
                },
                leadingIcon = { Icon(Icons.Default.Business, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(),
                colors = OutlinedTextFieldDefaults.colors()
            )

            ExposedDropdownMenu(
                expanded = branchDropdownExpanded,
                onDismissRequest = { branchDropdownExpanded = false }
            ) {
                branches.forEach { branch ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = branch.getDisplayWithPrefix(isArabic),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = stringResource(R.string.next_code_preview, branch.previewNextCode()),
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }
                        },
                        onClick = {
                            selectedBranch = branch
                            branchDropdownExpanded = false
                        },
                        leadingIcon = {
                            if (selectedBranch?.branchId == branch.branchId) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // ==================== CODE SECTION ====================
        if (selectedBranch != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (useAutoCode)
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    else
                        MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (useAutoCode) Icons.Default.AutoAwesome else Icons.Default.Edit,
                            contentDescription = null,
                            tint = if (useAutoCode) MaterialTheme.colorScheme.primary else Color.Gray,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.beneficiary_code),
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.weight(1f))

                        TextButton(
                            onClick = {
                                useAutoCode = !useAutoCode
                                if (useAutoCode) {
                                    manualCodeInput = TextFieldValue()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                if (useAutoCode)
                                    stringResource(R.string.enter_manually)
                                else
                                    stringResource(R.string.use_auto),
                                fontSize = 12.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (useAutoCode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = previewCode ?: "...",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = Color(0xFFE8F5E9),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = if (isArabic) "تلقائي" else "Auto",
                                    fontSize = 10.sp,
                                    color = Color(0xFF2E7D32),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = manualCodeInput,
                                    onValueChange = {
                                        manualCodeInput = it
                                        viewModel.validateCode(it.text)  // OPTIMIZED: Debounced
                                    },
                                    label = { Text(stringResource(R.string.enter_code)) },
                                    placeholder = { Text("${selectedBranch?.prefix}...") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    isError = codeNumberError != null,
                                    supportingText = if (codeNumberError != null) {
                                        { Text(codeNumberError!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                                    } else null,
                                    trailingIcon = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            when {
                                                isCheckingCodeNumber -> CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.dp
                                                )
                                                codeNumberExists && existingUserByCode != null -> Icon(
                                                    Icons.Default.Info,
                                                    contentDescription = "User exists",
                                                    tint = Color(0xFFFF9800),
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clickable {
                                                            existingUserToShow = existingUserByCode
                                                            existingUserSource = "code"
                                                            showExistingUserDialog = true
                                                        }
                                                )
                                                codeNumberError != null -> Icon(
                                                    Icons.Default.Error,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                manualCodeInput.text.isNotEmpty() && !codeNumberExists -> Icon(
                                                    Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = Color(0xFF4CAF50),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )

                                Spacer(modifier = Modifier.width(8.dp))

                                IconButton(
                                    onClick = { scanQrCodeLauncher.launch(null) },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                            RoundedCornerShape(10.dp)
                                        )
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.qr_code_svgrepo_com),
                                        contentDescription = stringResource(R.string.scan_qr),
                                        modifier = Modifier.size(28.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ==================== FORM FIELDS ====================

            // Name
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.name_label) + " *") },
                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                singleLine = true
            )

            // National ID - OPTIMIZED: Uses debounced validation
            OutlinedTextField(
                value = nationalIdNumber,
                onValueChange = {
                    if (it.text.length <= 14 && it.text.all { char -> char.isDigit() }) {
                        nationalIdNumber = it
                        viewModel.validateNationalId(it.text)  // OPTIMIZED: Debounced
                    }
                },
                label = { Text(stringResource(R.string.national_id_14_digits) + " *") },
                leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                singleLine = true,
                isError = nationalIdError != null,
                trailingIcon = {
                    when {
                        isCheckingNationalId -> CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                        existingUserByNationalId != null -> {
                            IconButton(
                                onClick = {
                                    existingUserToShow = existingUserByNationalId
                                    existingUserSource = "nationalId"
                                    showExistingUserDialog = true
                                }
                            ) {
                                Icon(Icons.Default.Info, null, tint = Color(0xFFFF9800))
                            }
                        }
                        nationalIdError != null -> Icon(
                            Icons.Default.Error, null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        nationalIdNumber.text.length == 14 && nationalIdValidation is ValidationResult.Valid -> Icon(
                            Icons.Default.CheckCircle, null,
                            tint = Color(0xFF4CAF50)
                        )
                    }
                },
                supportingText = {
                    when {
                        existingUserByNationalId != null -> {
                            Text(
                                stringResource(R.string.exists_for_user, existingUserByNationalId!!.name ?: ""),
                                color = Color(0xFFFF9800),
                                modifier = Modifier.clickable {
                                    existingUserToShow = existingUserByNationalId
                                    existingUserSource = "nationalId"
                                    showExistingUserDialog = true
                                }
                            )
                        }
                        nationalIdError != null -> Text(nationalIdError!!, color = MaterialTheme.colorScheme.error)
                        nationalIdNumber.text.isNotEmpty() -> Text(
                            "${nationalIdNumber.text.length}/14",
                            color = if (nationalIdNumber.text.length == 14) Color(0xFF4CAF50) else Color.Gray
                        )
                    }
                }
            )

            // Phone Number - OPTIMIZED: Uses debounced validation, warning for duplicates
            OutlinedTextField(
                value = phoneNumber,
                onValueChange = {
                    if (it.text.length <= 11 && it.text.all { char -> char.isDigit() }) {
                        phoneNumber = it
                        viewModel.validatePhone(it.text)  // OPTIMIZED: Debounced
                    }
                },
                label = { Text(stringResource(R.string.phone_11_digits)) },
                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                singleLine = true,
                isError = phoneWarning != null && !phoneExists,
                trailingIcon = {
                    when {
                        isCheckingPhone -> CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                        phoneExists && existingUserByPhone != null -> {
                            IconButton(
                                onClick = {
                                    existingUserToShow = existingUserByPhone
                                    existingUserSource = "phone"
                                    showExistingUserDialog = true
                                }
                            ) {
                                Icon(Icons.Default.Info, null, tint = Color(0xFFFF9800))
                            }
                        }
                        phoneWarning != null && !phoneExists -> Icon(
                            Icons.Default.Error, null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        phoneNumber.text.length == 11 && phoneValidation is ValidationResult.Valid -> Icon(
                            Icons.Default.CheckCircle, null,
                            tint = Color(0xFF4CAF50)
                        )
                    }
                },
                supportingText = {
                    when {
                        phoneExists && existingUserByPhone != null -> {
                            Text(
                                stringResource(R.string.exists_for_user, existingUserByPhone!!.name ?: "") +
                                        " " + (if (isArabic) "(مسموح التكرار)" else "(duplicates allowed)"),
                                color = Color(0xFFFF9800),
                                modifier = Modifier.clickable {
                                    existingUserToShow = existingUserByPhone
                                    existingUserSource = "phone"
                                    showExistingUserDialog = true
                                }
                            )
                        }
                        phoneWarning != null && !phoneExists -> Text(phoneWarning!!, color = MaterialTheme.colorScheme.error)
                        phoneNumber.text.isNotEmpty() -> Text(
                            "${phoneNumber.text.length}/11",
                            color = if (phoneNumber.text.length == 11) Color(0xFF4CAF50) else Color.Gray
                        )
                    }
                }
            )

            // Job
            OutlinedTextField(
                value = job,
                onValueChange = { job = it },
                label = { Text(stringResource(R.string.job_occupation)) },
                leadingIcon = { Icon(Icons.Default.Work, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            // ==================== GROUP SELECTOR ====================
            GroupSelector(
                selectedGroup = selectedGroup,
                groups = groups,
                isLoading = false,  // Groups loaded in parallel now
                onGroupSelected = { group ->
                    selectedGroup = group
                },
                onCreateNewGroup = if (canCreateGroup) {
                    { showCreateGroupDialog = true }
                } else null,
                enabled = !showLoading,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Number of Meals
            OutlinedTextField(
                value = numberOfMeals,
                onValueChange = {
                    if (it.text.all { char -> char.isDigit() }) {
                        numberOfMeals = it
                    }
                },
                label = { Text(stringResource(R.string.number_of_meals) + " *") },
                leadingIcon = { Icon(Icons.Default.Restaurant, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(24.dp))

            // ==================== SUBMIT BUTTON ====================
            Button(
                onClick = {
                    when {
                        name.text.isEmpty() -> {
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.please_enter_name)
                        }
                        selectedBranch == null -> {
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.please_select_branch)
                        }
                        nationalIdNumber.text.length != 14 -> {
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.national_id_must_exactly_14)
                        }
                        nationalIdValidation is ValidationResult.Exists -> {
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.national_id_exists_db)
                        }
                        !useAutoCode && manualCodeInput.text.isEmpty() -> {
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.please_enter_code)
                        }
                        !useAutoCode && codeValidation is ValidationResult.Exists -> {
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.code_exists_db)
                        }
                        phoneNumber.text.isNotEmpty() && phoneNumber.text.length != 11 -> {
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.phone_must_exactly_11)
                        }
                        numberOfMeals.text.isEmpty() -> {
                            showErrorDialog = true
                            errorMsg = context.getString(R.string.please_enter_meals)
                        }
                        else -> {
                            coroutineScope.launch {
                                submitUserWithParallelUpload(
                                    viewModel = viewModel,
                                    name = name,
                                    numberOfMeals = numberOfMeals,
                                    nationalIdNumber = nationalIdNumber,
                                    phoneNumber = phoneNumber,
                                    job = job,
                                    profileImageUri = profileImageUri,
                                    idCardImageUri = idCardImageUri,
                                    selectedGroup = selectedGroup,
                                    selectedBranch = selectedBranch,
                                    useAutoCode = useAutoCode,
                                    manualCodeInput = manualCodeInput
                                )
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                enabled = !showLoading && isFormValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 32.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                if (showLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Default.PersonAdd, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.add),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }

        // ==================== DIALOGS ====================

        if (showExistingUserDialog && existingUserToShow != null) {
            ExistingUserDialog(
                user = existingUserToShow!!,
                source = existingUserSource,
                onDismiss = {
                    showExistingUserDialog = false
                    existingUserToShow = null
                },
                onEditUser = {
                    showExistingUserDialog = false
                    navController?.navigate(Destination.updateUser(existingUserToShow!!.id))
                }
            )
        }

        if (showSuccessDialog) {
            AlertDialog(
                onDismissRequest = {
                    showSuccessDialog = false
                    coroutineScope.launch {
                        viewModel.handleEvent(AddUserIntent.SetStatusIdeal)
                    }
                },
                icon = {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = Color(0xFF4CAF50)
                    )
                },
                title = { Text(stringResource(R.string.success)) },
                text = { Text(stringResource(R.string.user_added_successfully)) },
                confirmButton = {
                    Button(onClick = {
                        showSuccessDialog = false
                        // Clear form
                        name = TextFieldValue()
                        nationalIdNumber = TextFieldValue()
                        phoneNumber = TextFieldValue()
                        job = TextFieldValue()
                        numberOfMeals = TextFieldValue("1")
                        manualCodeInput = TextFieldValue()
                        useAutoCode = true
                        profileImageUri = null
                        idCardImageUri = null
                        selectedGroup = null
                        viewModel.clearValidationCache()  // Clear cached validations
                        coroutineScope.launch {
                            viewModel.handleEvent(AddUserIntent.SetStatusIdeal)
                        }
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.add_another))
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showSuccessDialog = false
                        navController?.navigateUp()
                    }) {
                        Text(stringResource(R.string.done))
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
                            val newGroup = viewModel.createGroup(groupName)
                            selectedGroup = newGroup
                            showCreateGroupDialog = false
                        } catch (e: Exception) {
                            errorMsg = e.message ?: "Failed to create group"
                            showErrorDialog = true
                            showCreateGroupDialog = false
                        }
                    }
                }
            )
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
}

/**
 * OPTIMIZED: Submit user with PARALLEL image upload
 */
private suspend fun submitUserWithParallelUpload(
    viewModel: AddUserViewModel,
    name: TextFieldValue,
    numberOfMeals: TextFieldValue,
    nationalIdNumber: TextFieldValue,
    phoneNumber: TextFieldValue,
    job: TextFieldValue,
    profileImageUri: Uri?,
    idCardImageUri: Uri?,
    selectedGroup: GroupEntity?,
    selectedBranch: BranchSummary?,
    useAutoCode: Boolean,
    manualCodeInput: TextFieldValue
) {
    val branch = selectedBranch ?: return

    val fullCode = if (useAutoCode) {
        viewModel.generateAndReserveCode(branch.branchId) ?: return
    } else {
        manualCodeInput.text.uppercase().trim()
    }

    val numericPart = CodeParser.extractNumber(fullCode) ?: return

    val user = BeneficiaryEntity(
        fullCode = fullCode,
        odooId = numericPart,
        name = name.text.trim(),
        nationalId = nationalIdNumber.text.trim(),
        phoneNumber = phoneNumber.text.trim().ifEmpty { null },
        job = job.text.trim().ifEmpty { null },
        count = numberOfMeals.text.toIntOrNull() ?: 1,
        image = null,
        idCardImage = null,
        groupId = selectedGroup?.groupId,
        groupName = selectedGroup?.name,
        branchId = branch.branchId,
        branchName = branch.name
    )

    viewModel.handleEvent(AddUserIntent.UploadAllAndSave(
        user = user,
        profileImageUri = profileImageUri,
        idCardImageUri = idCardImageUri,
        groupId = selectedGroup?.groupId
    ))
}
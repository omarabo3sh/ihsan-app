package com.darmasr.charity.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.darmasr.charity.ui.components.AppTopBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.darmasr.charity.ui.viewmodels.BranchManagementViewModel
import com.darmasr.charity.ui.viewmodels.MigrationPhase
import com.darmasr.charity.ui.viewmodels.MigrationResults
import com.darmasr.charity.ui.viewmodels.MigrationState
import com.darmasr.charity.util.LocaleHelper
import com.darmasr.charity.ui.theme.AppColors

/**
 * Edit Branch Screen with FULL Migration Support
 * SPRINT 16: Added logo picker with Firebase Storage upload
 *
 * Shows detailed progress for:
 * 1. Room Database migration
 * 2. Google Sheets migration (MembersList + ALL attendance sheets)
 * 3. Firebase attendance migration
 * 4. Branch update
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditBranchScreen(
    navController: NavHostController,
    branchId: String,
    viewModel: BranchManagementViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val uiState by viewModel.uiState.collectAsState()
    val branchDetails by viewModel.selectedBranch.collectAsState()
    val staffCount by viewModel.branchStaffCount.collectAsState()
    val beneficiaryCount by viewModel.branchBeneficiaryCount.collectAsState()
    val migrationState by viewModel.migrationState.collectAsState()

    // SPRINT 16: Logo upload states
    val logoUploadProgress by viewModel.logoUploadProgress.collectAsState()
    val uploadedLogoUrl by viewModel.uploadedLogoUrl.collectAsState()

    // Form state
    var name by remember { mutableStateOf("") }
    var nameAr by remember { mutableStateOf("") }
    var prefix by remember { mutableStateOf("") }
    var originalPrefix by remember { mutableStateOf("") }
    var codeRangeStart by remember { mutableStateOf("") }
    var codeRangeEnd by remember { mutableStateOf("") }
    var nextCode by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var addressAr by remember { mutableStateOf("") }
    var isActive by remember { mutableStateOf(true) }

    // SPRINT 16: Logo state
    var currentLogoUrl by remember { mutableStateOf<String?>(null) }
    var selectedLogoUri by remember { mutableStateOf<Uri?>(null) }

    // Validation errors
    var nameError by remember { mutableStateOf<String?>(null) }
    var prefixError by remember { mutableStateOf<String?>(null) }
    var codeRangeError by remember { mutableStateOf<String?>(null) }

    // Dialog states
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showDeactivateDialog by remember { mutableStateOf(false) }
    var showMigrationDialog by remember { mutableStateOf(false) }

    // SPRINT 16: Image picker launcher
    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            selectedLogoUri = it
            viewModel.uploadBranchLogo(it, branchId)
        }
    }

    // Load branch data
    LaunchedEffect(branchId) {
        viewModel.loadBranch(branchId)
        viewModel.loadBranchCounts(branchId)
    }

    // Populate form when branch loads
    LaunchedEffect(branchDetails) {
        branchDetails?.let { branch ->
            name = branch.name
            nameAr = branch.nameAr ?: ""
            prefix = branch.prefix
            originalPrefix = branch.prefix
            codeRangeStart = branch.codeRangeStart.toString()
            codeRangeEnd = branch.codeRangeEnd.toString()
            nextCode = branch.nextCode.toString()
            address = branch.address ?: ""
            addressAr = branch.addressAr ?: ""
            isActive = branch.isActive
            currentLogoUrl = branch.logoUrl  // SPRINT 16: Load existing logo
        }
    }

    // Handle success (when not in migration)
    LaunchedEffect(uiState.isSuccess, migrationState) {
        if (uiState.isSuccess && migrationState is MigrationState.Completed) {
            // Migration done, keep dialog to show result
        } else if (uiState.isSuccess && migrationState is MigrationState.Idle) {
            viewModel.clearUploadedLogo()  // SPRINT 16: Clear logo state
            navController.popBackStack()
        }
    }

    val prefixChanged = prefix.uppercase().trim() != originalPrefix.uppercase()
    val hasAssignments = staffCount > 0 || beneficiaryCount > 0

    fun validate(): Boolean {
        var isValid = true

        if (name.isBlank()) {
            nameError = if (isArabic) "اسم الفرع مطلوب" else "Branch name is required"
            isValid = false
        } else {
            nameError = null
        }

        val cleanPrefix = prefix.uppercase().trim()
        if (cleanPrefix.isBlank()) {
            prefixError = if (isArabic) "البادئة مطلوبة" else "Prefix is required"
            isValid = false
        } else if (cleanPrefix.length < 2 || cleanPrefix.length > 6) {
            prefixError = if (isArabic) "البادئة يجب أن تكون 2-6 أحرف" else "Prefix must be 2-6 characters"
            isValid = false
        } else if (!cleanPrefix.all { it.isLetter() }) {
            prefixError = if (isArabic) "البادئة يجب أن تحتوي على حروف فقط" else "Prefix must contain only letters"
            isValid = false
        } else {
            prefixError = null
        }

        val startNum = codeRangeStart.toIntOrNull()
        val endNum = codeRangeEnd.toIntOrNull()
        if (startNum == null || endNum == null) {
            codeRangeError = if (isArabic) "أدخل أرقام صحيحة" else "Enter valid numbers"
            isValid = false
        } else if (startNum >= endNum) {
            codeRangeError = if (isArabic) "نهاية النطاق يجب أن تكون أكبر من البداية" else "End must be greater than start"
            isValid = false
        } else {
            codeRangeError = null
        }

        return isValid
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Scaffold(
            topBar = {
                AppTopBar(
                    title = if (isArabic) "تعديل الفرع" else "Edit Branch",
                    showBack = true,
                    onBackClick = { navController.popBackStack() },
                    actions = {
                        if (!hasAssignments) {
                            IconButton(onClick = { showDeleteDialog = true }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete",
                                    tint = AppColors.errorBright
                                )
                            }
                        }
                    }
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                // ==================== STATUS CARD ====================
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) AppColors.successBg else AppColors.errorBg
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isActive) Icons.Default.CheckCircle else Icons.Default.Cancel,
                            contentDescription = null,
                            tint = if (isActive) AppColors.success else AppColors.errorBright
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isActive)
                                    (if (isArabic) "فرع نشط" else "Active Branch")
                                else
                                    (if (isArabic) "فرع غير نشط" else "Inactive Branch"),
                                fontWeight = FontWeight.Bold,
                                color = if (isActive) AppColors.successDark else AppColors.error
                            )
                            Text(
                                text = if (isArabic)
                                    "👥 $staffCount موظف  •  👤 $beneficiaryCount مستفيد"
                                else
                                    "👥 $staffCount staff  •  👤 $beneficiaryCount beneficiaries",
                                fontSize = 12.sp,
                                color = AppColors.textSecondary
                            )
                        }

                        Switch(
                            checked = isActive,
                            onCheckedChange = { newValue ->
                                if (!newValue && hasAssignments) {
                                    showDeactivateDialog = true
                                } else {
                                    isActive = newValue
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AppColors.success,
                                checkedTrackColor = AppColors.success
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // ==================== SPRINT 16: LOGO SECTION ====================
                Text(
                    text = if (isArabic) "شعار الفرع" else "Branch Logo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Logo Picker
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Determine which URL to show: uploaded > selected > current
                    val displayLogoUrl = uploadedLogoUrl ?: currentLogoUrl

                    Card(
                        modifier = Modifier
                            .size(100.dp)
                            .clickable(enabled = !logoUploadProgress) {
                                logoPickerLauncher.launch("image/*")
                            },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                logoUploadProgress -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(32.dp),
                                        strokeWidth = 3.dp
                                    )
                                }
                                !displayLogoUrl.isNullOrBlank() -> {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(displayLogoUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = if (isArabic) "شعار الفرع" else "Branch Logo",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                                selectedLogoUri != null -> {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(selectedLogoUri)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = if (isArabic) "شعار الفرع" else "Branch Logo",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                                else -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AddPhotoAlternate,
                                            contentDescription = null,
                                            modifier = Modifier.size(32.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (isArabic) "اختر شعار" else "Select Logo",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Remove button if logo exists
                    if ((!displayLogoUrl.isNullOrBlank() || selectedLogoUri != null) && !logoUploadProgress) {
                        IconButton(
                            onClick = {
                                selectedLogoUri = null
                                currentLogoUrl = null
                                viewModel.clearUploadedLogo()
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 8.dp, y = (-8).dp)
                                .size(28.dp)
                                .background(Color.Red, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = if (isArabic) "إزالة" else "Remove",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // ==================== BRANCH NAME ====================
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; nameError = null },
                    label = { Text(if (isArabic) "اسم الفرع (إنجليزي) *" else "Branch Name (English) *") },
                    placeholder = { Text(if (isArabic) "مثال: Main Branch" else "e.g., Main Branch") },
                    leadingIcon = { Icon(Icons.Default.Business, null) },
                    isError = nameError != null,
                    supportingText = nameError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = nameAr,
                    onValueChange = { nameAr = it },
                    label = { Text(if (isArabic) "اسم الفرع (عربي)" else "Branch Name (Arabic)") },
                    leadingIcon = { Icon(Icons.Default.Translate, null) },
                    supportingText = { Text(if (isArabic) "اختياري" else "Optional") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                // ==================== PREFIX SECTION ====================
                Text(
                    text = if (isArabic) "بادئة الكود *" else "Code Prefix *",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = prefix,
                    onValueChange = {
                        prefix = it.filter { c -> c.isLetter() }.take(6).uppercase()
                        prefixError = null
                    },
                    label = { Text(if (isArabic) "البادئة *" else "Prefix *") },
                    placeholder = { Text("DMQ, ALEX, MAADI") },
                    leadingIcon = { Icon(Icons.Default.Code, null) },
                    isError = prefixError != null,
                    supportingText = {
                        when {
                            prefixError != null -> Text(prefixError!!, color = MaterialTheme.colorScheme.error)
                            prefixChanged && beneficiaryCount > 0 -> Text(
                                if (isArabic) "⚠️ سيتم ترحيل $beneficiaryCount مستفيد + سجلات الحضور"
                                else "⚠️ Will migrate $beneficiaryCount users + attendance history",
                                color = AppColors.infoDark
                            )
                            else -> Text(if (isArabic) "2-6 حروف إنجليزية" else "2-6 English letters")
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // Prefix change preview
                AnimatedVisibility(visible = prefixChanged && beneficiaryCount > 0) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        colors = CardDefaults.cardColors(containerColor = AppColors.infoBg),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.SwapHoriz, null, tint = AppColors.infoDark, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isArabic) "الترحيل الكامل:" else "Full Migration:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = AppColors.infoDark
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${originalPrefix}261170  →  ${prefix.uppercase()}261170",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = AppColors.infoDark
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            // Migration scope
                            Text(
                                text = if (isArabic) "سيتم تحديث:" else "Will update:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.textSecondary
                            )
                            Text("• ${if (isArabic) "قاعدة البيانات المحلية" else "Local database"} ($beneficiaryCount)", fontSize = 11.sp, color = AppColors.textSecondary)
                            Text("• ${if (isArabic) "قائمة الأعضاء في Sheets" else "MembersList in Sheets"}", fontSize = 11.sp, color = AppColors.textSecondary)
                            Text("• ${if (isArabic) "جميع سجلات الحضور اليومية" else "ALL daily attendance sheets"}", fontSize = 11.sp, color = AppColors.textSecondary)
                            Text("• ${if (isArabic) "سجلات Firebase" else "Firebase attendance records"}", fontSize = 11.sp, color = AppColors.textSecondary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // ==================== CODE RANGE SECTION ====================
                Text(
                    text = if (isArabic) "نطاق الأكواد *" else "Code Range *",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = codeRangeStart,
                        onValueChange = { codeRangeStart = it.filter { c -> c.isDigit() }; codeRangeError = null },
                        label = { Text(if (isArabic) "من" else "From") },
                        placeholder = { Text("260001") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = codeRangeEnd,
                        onValueChange = { codeRangeEnd = it.filter { c -> c.isDigit() }; codeRangeError = null },
                        label = { Text(if (isArabic) "إلى" else "To") },
                        placeholder = { Text("269999") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                if (codeRangeError != null) {
                    Text(codeRangeError!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Next code
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AppColors.infoBg),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NextPlan, null, tint = AppColors.infoDark, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(if (isArabic) "الكود التالي:" else "Next Code:", fontSize = 12.sp, color = AppColors.textSecondary)
                            Text("${prefix.uppercase().ifBlank { "???" }}$nextCode", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AppColors.infoDark)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = nextCode,
                            onValueChange = { nextCode = it.filter { c -> c.isDigit() } },
                            label = { Text(if (isArabic) "رقم" else "Number") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(100.dp),
                            textStyle = LocalTextStyle.current.copy(fontSize = 14.sp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // ==================== ADDRESS ====================
                Text(
                    text = if (isArabic) "العنوان (اختياري)" else "Address (Optional)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(if (isArabic) "العنوان (إنجليزي)" else "Address (English)") },
                    leadingIcon = { Icon(Icons.Default.LocationOn, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = addressAr,
                    onValueChange = { addressAr = it },
                    label = { Text(if (isArabic) "العنوان (عربي)" else "Address (Arabic)") },
                    leadingIcon = { Icon(Icons.Default.Translate, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // Error Message
                AnimatedVisibility(visible = uiState.error != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(uiState.error ?: "", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // ==================== SAVE BUTTON ====================
                Button(
                    onClick = {
                        if (validate()) {
                            if (prefixChanged && beneficiaryCount > 0) {
                                showMigrationDialog = true
                            } else {
                                viewModel.updateBranch(
                                    branchId = branchId,
                                    name = name,
                                    nameAr = nameAr.ifBlank { null },
                                    prefix = prefix.uppercase().trim(),
                                    codeRangeStart = codeRangeStart.toIntOrNull() ?: 1,
                                    codeRangeEnd = codeRangeEnd.toIntOrNull() ?: 999999,
                                    nextCode = nextCode.toIntOrNull() ?: 1,
                                    address = address.ifBlank { null },
                                    addressAr = addressAr.ifBlank { null },
                                    isActive = isActive,
                                    logoUrl = uploadedLogoUrl ?: currentLogoUrl  // SPRINT 16: Branch logo
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !uiState.isLoading && !logoUploadProgress,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (prefixChanged && beneficiaryCount > 0) AppColors.infoDark else AppColors.success
                    )
                ) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(if (prefixChanged && beneficiaryCount > 0) Icons.Default.SwapHoriz else Icons.Default.Save, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (prefixChanged && beneficiaryCount > 0)
                                (if (isArabic) "حفظ مع الترحيل الكامل" else "Save with Full Migration")
                            else
                                (if (isArabic) "حفظ التغييرات" else "Save Changes"),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // ==================== DIALOGS ====================

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            icon = { Icon(Icons.Default.Delete, null, modifier = Modifier.size(48.dp), tint = AppColors.errorBright) },
            title = { Text(if (isArabic) "حذف الفرع" else "Delete Branch") },
            text = { Text(if (isArabic) "هل أنت متأكد من حذف فرع \"$name\"؟" else "Are you sure you want to delete \"$name\"?") },
            confirmButton = {
                Button(onClick = { showDeleteDialog = false; viewModel.deleteBranch(branchId) }, colors = ButtonDefaults.buttonColors(containerColor = AppColors.errorBright)) {
                    Text(if (isArabic) "حذف" else "Delete")
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text(if (isArabic) "إلغاء" else "Cancel") } }
        )
    }

    if (showDeactivateDialog) {
        AlertDialog(
            onDismissRequest = { showDeactivateDialog = false },
            icon = { Icon(Icons.Default.Warning, null, modifier = Modifier.size(48.dp), tint = AppColors.warning) },
            title = { Text(if (isArabic) "تعطيل الفرع" else "Deactivate Branch") },
            text = {
                Column {
                    Text(if (isArabic) "هذا الفرع لديه:" else "This branch has:")
                    Text("• $staffCount ${if (isArabic) "موظف" else "staff"}")
                    Text("• $beneficiaryCount ${if (isArabic) "مستفيد" else "beneficiaries"}")
                }
            },
            confirmButton = {
                Button(onClick = { showDeactivateDialog = false; isActive = false }, colors = ButtonDefaults.buttonColors(containerColor = AppColors.warning)) {
                    Text(if (isArabic) "تعطيل" else "Deactivate")
                }
            },
            dismissButton = { TextButton(onClick = { showDeactivateDialog = false }) { Text(if (isArabic) "إلغاء" else "Cancel") } }
        )
    }

    // ==================== FULL MIGRATION DIALOG ====================
    if (showMigrationDialog || migrationState !is MigrationState.Idle) {
        FullMigrationDialog(
            isArabic = isArabic,
            oldPrefix = originalPrefix,
            newPrefix = prefix.uppercase().trim(),
            userCount = beneficiaryCount,
            migrationState = migrationState,
            onConfirm = {
                viewModel.updateBranchWithMigration(
                    branchId = branchId,
                    name = name,
                    nameAr = nameAr.ifBlank { null },
                    oldPrefix = originalPrefix,
                    newPrefix = prefix.uppercase().trim(),
                    codeRangeStart = codeRangeStart.toIntOrNull() ?: 1,
                    codeRangeEnd = codeRangeEnd.toIntOrNull() ?: 999999,
                    nextCode = nextCode.toIntOrNull() ?: 1,
                    address = address.ifBlank { null },
                    addressAr = addressAr.ifBlank { null },
                    isActive = isActive,
                    logoUrl = uploadedLogoUrl ?: currentLogoUrl  // SPRINT 16: Branch logo
                )
            },
            onDismiss = { showMigrationDialog = false; viewModel.resetMigrationState() },
            onComplete = { showMigrationDialog = false; viewModel.resetMigrationState(); viewModel.clearUploadedLogo(); navController.popBackStack() }
        )
    }
}

/**
 * Full Migration Dialog with detailed progress for all phases
 */
@Composable
fun FullMigrationDialog(
    isArabic: Boolean,
    oldPrefix: String,
    newPrefix: String,
    userCount: Int,
    migrationState: MigrationState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onComplete: () -> Unit
) {
    val canDismiss = migrationState is MigrationState.Idle || migrationState is MigrationState.Completed || migrationState is MigrationState.Error

    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = canDismiss, dismissOnClickOutside = canDismiss)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (migrationState) {
                    is MigrationState.Idle -> {
                        Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(56.dp), tint = AppColors.infoDark)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(if (isArabic) "ترحيل كامل" else "Full Migration", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(12.dp))

                        Card(colors = CardDefaults.cardColors(containerColor = AppColors.infoBg), shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$oldPrefix  →  $newPrefix", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = AppColors.infoDark)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(if (isArabic) "$userCount مستفيد" else "$userCount users", color = AppColors.textSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Migration scope
                        Card(colors = CardDefaults.cardColors(containerColor = AppColors.warningBg), shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(12.dp).fillMaxWidth()) {
                                Text(if (isArabic) "⚠️ سيتم تحديث:" else "⚠️ Will update:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("1. ${if (isArabic) "قاعدة البيانات المحلية" else "Local Room database"}", fontSize = 12.sp)
                                Text("2. ${if (isArabic) "MembersList في Google Sheets" else "MembersList in Google Sheets"}", fontSize = 12.sp)
                                Text("3. ${if (isArabic) "جميع سجلات الحضور اليومية في Sheets" else "ALL daily attendance sheets"}", fontSize = 12.sp)
                                Text("4. ${if (isArabic) "سجلات الحضور في Firebase" else "Firebase attendance records"}", fontSize = 12.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(if (isArabic) "إلغاء" else "Cancel") }
                            Button(onClick = onConfirm, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = AppColors.infoDark)) {
                                Text(if (isArabic) "بدء الترحيل" else "Start Migration")
                            }
                        }
                    }

                    is MigrationState.InProgress -> {
                        CircularProgressIndicator(modifier = Modifier.size(56.dp), color = AppColors.infoDark)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(if (isArabic) "جاري الترحيل..." else "Migrating...", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(16.dp))

                        // Progress steps
                        Column(modifier = Modifier.fillMaxWidth()) {
                            MigrationStepItem(
                                step = 1,
                                title = if (isArabic) "قاعدة البيانات المحلية" else "Local Database",
                                isActive = migrationState.phase == MigrationPhase.ROOM_DATABASE,
                                isCompleted = migrationState.currentStep > 1
                            )
                            MigrationStepItem(
                                step = 2,
                                title = if (isArabic) "Google Sheets" else "Google Sheets",
                                isActive = migrationState.phase == MigrationPhase.GOOGLE_SHEETS,
                                isCompleted = migrationState.currentStep > 2
                            )
                            MigrationStepItem(
                                step = 3,
                                title = if (isArabic) "Firebase" else "Firebase",
                                isActive = migrationState.phase == MigrationPhase.FIREBASE_ATTENDANCE,
                                isCompleted = migrationState.currentStep > 3
                            )
                            MigrationStepItem(
                                step = 4,
                                title = if (isArabic) "تحديث الفرع" else "Update Branch",
                                isActive = migrationState.phase == MigrationPhase.UPDATING_BRANCH,
                                isCompleted = migrationState.currentStep > 4
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(migrationState.message, fontSize = 12.sp, color = AppColors.infoDark, textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(if (isArabic) "يرجى عدم إغلاق التطبيق" else "Please don't close the app", fontSize = 11.sp, color = AppColors.warning)
                    }

                    is MigrationState.Completed -> {
                        val results = migrationState.results
                        val hasErrors = results.hasErrors
                        Icon(
                            if (hasErrors) Icons.Default.Warning else Icons.Default.CheckCircle,
                            null,
                            modifier = Modifier.size(72.dp),
                            tint = if (hasErrors) AppColors.warning else AppColors.success
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            if (hasErrors) (if (isArabic) "الترحيل مكتمل (مع تحذيرات)" else "Migration Complete (with warnings)")
                            else (if (isArabic) "تم الترحيل بنجاح!" else "Migration Successful!"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (hasErrors) AppColors.warningDark else AppColors.successDark
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        // Results summary
                        MigrationResultCard(isArabic, results)

                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onComplete, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = if (hasErrors) AppColors.warning else AppColors.success)) {
                            Text(if (isArabic) "تم" else "Done")
                        }
                    }

                    is MigrationState.Error -> {
                        Icon(Icons.Default.Error, null, modifier = Modifier.size(72.dp), tint = AppColors.errorBright)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(if (isArabic) "فشل الترحيل" else "Migration Failed", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = AppColors.error)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(migrationState.message, fontSize = 14.sp, color = AppColors.textSecondary, textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AppColors.errorBright)) {
                            Text(if (isArabic) "إغلاق" else "Close")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MigrationStepItem(step: Int, title: String, isActive: Boolean, isCompleted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                isCompleted -> Icon(Icons.Default.CheckCircle, null, tint = AppColors.success, modifier = Modifier.size(24.dp))
                isActive -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = AppColors.infoDark)
                else -> Text("$step", fontSize = 14.sp, color = AppColors.textSecondary)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            title,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
            color = when {
                isCompleted -> AppColors.success
                isActive -> AppColors.infoDark
                else -> AppColors.textSecondary
            }
        )
    }
}

@Composable
fun MigrationResultCard(isArabic: Boolean, results: MigrationResults) {
    Card(colors = CardDefaults.cardColors(containerColor = AppColors.cardSurface), shape = RoundedCornerShape(8.dp)) {
        Column(modifier = Modifier.padding(12.dp).fillMaxWidth()) {
            ResultRow(if (isArabic) "قاعدة البيانات" else "Room Database", "${results.roomUsers} ${if (isArabic) "مستفيد" else "users"}", results.roomErrors)
            ResultRow(if (isArabic) "Google Sheets" else "Google Sheets", "${results.sheetsCount} ${if (isArabic) "ورقة" else "sheets"}, ${results.sheetsRows} ${if (isArabic) "صف" else "rows"}", results.sheetsErrors)
            ResultRow(if (isArabic) "Firebase" else "Firebase", "${results.firebaseDates} ${if (isArabic) "يوم" else "dates"}, ${results.firebaseRecords} ${if (isArabic) "سجل" else "records"}", results.firebaseErrors)
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (isArabic) "الإجمالي:" else "Total:", fontWeight = FontWeight.Bold)
                Text("${results.totalUpdated} ${if (isArabic) "تحديث" else "updates"}", fontWeight = FontWeight.Bold, color = AppColors.success)
            }
        }
    }
}

@Composable
fun ResultRow(label: String, value: String, errors: Int) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 13.sp, color = AppColors.textSecondary)
        Row {
            Text(value, fontSize = 13.sp)
            if (errors > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Text("($errors ❌)", fontSize = 11.sp, color = AppColors.errorBright)
            }
        }
    }
}
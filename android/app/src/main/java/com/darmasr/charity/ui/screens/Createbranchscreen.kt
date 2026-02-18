package com.darmasr.charity.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.darmasr.charity.ui.components.AppTopBar
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.darmasr.charity.ui.viewmodels.BranchManagementViewModel
import com.darmasr.charity.util.LocaleHelper
import com.darmasr.charity.ui.theme.AppColors

/**
 * Create Branch Screen - Add new branch (Owner only)
 *
 * SPRINT 16: Added logo picker with Firebase Storage upload
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateBranchScreen(
    navController: NavHostController,
    viewModel: BranchManagementViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val uiState by viewModel.uiState.collectAsState()
    val logoUploadProgress by viewModel.logoUploadProgress.collectAsState()
    val uploadedLogoUrl by viewModel.uploadedLogoUrl.collectAsState()

    // Form state
    var name by remember { mutableStateOf("") }
    var nameAr by remember { mutableStateOf("") }
    var prefix by remember { mutableStateOf("") }
    var startingCode by remember { mutableStateOf("1") }  // Default starting code
    var address by remember { mutableStateOf("") }
    var addressAr by remember { mutableStateOf("") }

    // SPRINT 16: Logo state
    var selectedLogoUri by remember { mutableStateOf<Uri?>(null) }

    // Validation errors
    var nameError by remember { mutableStateOf<String?>(null) }
    var prefixError by remember { mutableStateOf<String?>(null) }
    var startingCodeError by remember { mutableStateOf<String?>(null) }

    // SPRINT 16: Image picker launcher
    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            selectedLogoUri = it
            viewModel.uploadBranchLogo(it)
        }
    }

    // Handle success
    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            viewModel.clearUploadedLogo()
            navController.popBackStack()
        }
    }

    fun validate(): Boolean {
        var isValid = true

        // Validate name
        if (name.isBlank()) {
            nameError = if (isArabic) "اسم الفرع مطلوب" else "Branch name is required"
            isValid = false
        } else {
            nameError = null
        }

        // Validate prefix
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

        // Validate starting code
        val codeNum = startingCode.toIntOrNull()
        if (codeNum == null || codeNum <= 0) {
            startingCodeError = if (isArabic) "أدخل رقم بداية صحيح" else "Enter valid starting number"
            isValid = false
        } else {
            startingCodeError = null
        }

        return isValid
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Scaffold(
            topBar = {
                AppTopBar(
                    title = if (isArabic) "إضافة فرع" else "Add Branch",
                    showBack = true,
                    onBackClick = { navController.popBackStack() }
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
                // Info Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = if (isArabic)
                                "كل فرع له بادئة (Prefix) خاصة به. الأكواد ستكون بالشكل: PREFIX + رقم (مثل DMQ260001)"
                            else
                                "Each branch has a unique prefix. Codes will be: PREFIX + number (e.g., DMQ260001)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // SPRINT 16: Logo Section
                Text(
                    text = if (isArabic) "شعار الفرع (اختياري)" else "Branch Logo (Optional)",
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
                                !uploadedLogoUrl.isNullOrBlank() -> {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(uploadedLogoUrl)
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

                    // Remove button if logo selected
                    if (!uploadedLogoUrl.isNullOrBlank() && !logoUploadProgress) {
                        IconButton(
                            onClick = {
                                selectedLogoUri = null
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

                // Branch Name (English)
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = { Text(if (isArabic) "اسم الفرع (إنجليزي) *" else "Branch Name (English) *") },
                    placeholder = { Text(if (isArabic) "مثال: Main Branch" else "e.g., Main Branch") },
                    leadingIcon = { Icon(Icons.Default.Business, contentDescription = null) },
                    isError = nameError != null,
                    supportingText = nameError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Branch Name (Arabic)
                OutlinedTextField(
                    value = nameAr,
                    onValueChange = { nameAr = it },
                    label = { Text(if (isArabic) "اسم الفرع (عربي)" else "Branch Name (Arabic)") },
                    placeholder = { Text(if (isArabic) "مثال: الفرع الرئيسي" else "e.g., الفرع الرئيسي") },
                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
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
                        // Only allow letters, max 6 chars
                        val filtered = it.filter { c -> c.isLetter() }.take(6).uppercase()
                        prefix = filtered
                        prefixError = null
                    },
                    label = { Text(if (isArabic) "البادئة *" else "Prefix *") },
                    placeholder = { Text("DMQ, ALEX, MAADI") },
                    leadingIcon = { Icon(Icons.Default.Code, contentDescription = null) },
                    isError = prefixError != null,
                    supportingText = {
                        when {
                            prefixError != null -> Text(prefixError!!, color = MaterialTheme.colorScheme.error)
                            prefix.isNotBlank() -> Text(
                                if (isArabic) "مثال للكود: ${prefix.uppercase()}${startingCode}"
                                else "Example code: ${prefix.uppercase()}${startingCode}",
                                color = MaterialTheme.colorScheme.primary
                            )
                            else -> Text(
                                if (isArabic) "2-6 حروف إنجليزية (مثل DMQ)"
                                else "2-6 English letters (e.g., DMQ)"
                            )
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

                Spacer(modifier = Modifier.height(24.dp))

                // ==================== STARTING CODE SECTION ====================
                Text(
                    text = if (isArabic) "رقم البداية *" else "Starting Number *",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = startingCode,
                    onValueChange = {
                        startingCode = it.filter { c -> c.isDigit() }
                        startingCodeError = null
                    },
                    label = { Text(if (isArabic) "رقم البداية *" else "Starting Number *") },
                    placeholder = { Text("260001") },
                    leadingIcon = { Icon(Icons.Default.Numbers, contentDescription = null) },
                    isError = startingCodeError != null,
                    supportingText = {
                        when {
                            startingCodeError != null -> Text(startingCodeError!!, color = MaterialTheme.colorScheme.error)
                            else -> Text(
                                if (isArabic) "الرقم الذي سيبدأ منه الأكواد"
                                else "The number codes will start from"
                            )
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // Code Preview
                val codeNum = startingCode.toIntOrNull()
                if (prefix.length >= 2 && codeNum != null && codeNum > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = AppColors.successBg
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = AppColors.success,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isArabic) "معاينة الكود الأول:" else "First Code Preview:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AppColors.successDark
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${prefix.uppercase()}$codeNum",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = AppColors.successDark
                            )
                            Text(
                                text = if (isArabic)
                                    "الأكواد التالية: ${prefix.uppercase()}${codeNum + 1}, ${prefix.uppercase()}${codeNum + 2}, ..."
                                else
                                    "Next codes: ${prefix.uppercase()}${codeNum + 1}, ${prefix.uppercase()}${codeNum + 2}, ...",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.success
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Address Section
                Text(
                    text = if (isArabic) "العنوان (اختياري)" else "Address (Optional)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Address (English)
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(if (isArabic) "العنوان (إنجليزي)" else "Address (English)") },
                    placeholder = { Text(if (isArabic) "مثال: 123 Main Street" else "e.g., 123 Main Street") },
                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Address (Arabic)
                OutlinedTextField(
                    value = addressAr,
                    onValueChange = { addressAr = it },
                    label = { Text(if (isArabic) "العنوان (عربي)" else "Address (Arabic)") },
                    placeholder = { Text(if (isArabic) "مثال: 123 شارع الرئيسي" else "e.g., 123 شارع الرئيسي") },
                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // Error Message
                AnimatedVisibility(visible = uiState.error != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Error,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = uiState.error ?: "",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Create Button
                Button(
                    onClick = {
                        if (validate()) {
                            viewModel.createBranch(
                                name = name,
                                nameAr = nameAr.ifBlank { null },
                                prefix = prefix.uppercase().trim(),
                                startingCode = startingCode.toIntOrNull() ?: 1,
                                address = address.ifBlank { null },
                                addressAr = addressAr.ifBlank { null },
                                logoUrl = uploadedLogoUrl  // SPRINT 16: Branch logo
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !uiState.isLoading && !logoUploadProgress
                ) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Default.AddBusiness, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isArabic) "إنشاء الفرع" else "Create Branch",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}
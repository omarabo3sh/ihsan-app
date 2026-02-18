package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.ui.viewmodels.StaffManagementViewModel
import com.darmasr.charity.util.LocaleHelper
import com.darmasr.charity.ui.theme.AppColors

/**
 * Edit Staff Screen - Edit existing staff member (Owner only)
 *
 * Sprint 14: Branch & Role Enforcement
 *
 * UPDATED:
 * - Added DELETE button with master owner protection
 * - Only master owner (SExag70PxweYTMLMCSsIq3Ma8Me2) can delete other owners
 * - Any owner can delete Admin/User
 * - Shows master owner indicator
 *
 * FIXED:
 * - Password change ONLY works for your own account
 * - Deactivation actually calls Firebase
 * - Proper error handling
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditStaffScreen(
    navController: NavHostController,
    odidUserId: String,
    viewModel: StaffManagementViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val uiState by viewModel.uiState.collectAsState()
    val branches by viewModel.branches.collectAsState()
    val currentStaff by viewModel.currentStaff.collectAsState()

    // Form state
    var displayName by remember { mutableStateOf("") }
    var displayNameAr by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.USER) }
    var selectedBranch by remember { mutableStateOf<BranchEntity?>(null) }
    var isActive by remember { mutableStateOf(true) }

    // Password reset (only for own account)
    var showPasswordReset by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }

    // UI state
    var showRoleMenu by remember { mutableStateOf(false) }
    var showBranchMenu by remember { mutableStateOf(false) }
    var showDeactivateDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var isInitialized by remember { mutableStateOf(false) }

    // Validation
    var displayNameError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }

    // Check if editing own account
    val isEditingOwnAccount = currentStaff?.odidUserId == odidUserId

    // Check if target is master owner
    val isTargetMasterOwner = odidUserId == StaffManagementViewModel.MASTER_OWNER_ID

    // Check if can delete
    val canDelete = uiState.selectedStaff?.let { viewModel.canDeleteStaff(it) } ?: false

    // Load data
    LaunchedEffect(odidUserId) {
        viewModel.loadStaffById(odidUserId)
        viewModel.loadBranches()
    }

    // Initialize form
    LaunchedEffect(uiState.selectedStaff) {
        uiState.selectedStaff?.let { staff ->
            if (!isInitialized) {
                displayName = staff.displayName
                displayNameAr = staff.displayNameAr ?: ""
                selectedRole = staff.getUserRole() ?: UserRole.USER
                isActive = staff.isActive
                selectedBranch = branches.find { it.branchId == staff.branchId }
                isInitialized = true
            }
        }
    }

    // Update branch when list loads
    LaunchedEffect(branches, uiState.selectedStaff) {
        if (branches.isNotEmpty() && uiState.selectedStaff != null) {
            selectedBranch = branches.find { it.branchId == uiState.selectedStaff?.branchId }
        }
    }

    // Handle success - navigate back
    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            navController.popBackStack()
        }
    }

    fun validate(): Boolean {
        var isValid = true

        if (displayName.isBlank()) {
            displayNameError = if (isArabic) "الاسم مطلوب" else "Name is required"
            isValid = false
        } else {
            displayNameError = null
        }

        if (showPasswordReset) {
            if (newPassword.length < 6) {
                passwordError = if (isArabic) "كلمة المرور يجب أن تكون 6 أحرف على الأقل"
                else "Password must be at least 6 characters"
                isValid = false
            } else if (newPassword != confirmPassword) {
                passwordError = if (isArabic) "كلمات المرور غير متطابقة"
                else "Passwords do not match"
                isValid = false
            } else {
                passwordError = null
            }
        }

        return isValid
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Scaffold(
            topBar = {
                AppTopBar(
                    title = if (isArabic) "تعديل مستخدم" else "Edit Staff",
                    showBack = true,
                    onBackClick = { navController.popBackStack() },
                    actions = {
                        // Master owner indicator
                        if (isTargetMasterOwner) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = AppColors.gold.copy(alpha = 0.2f),
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Star,
                                        null,
                                        modifier = Modifier.size(14.dp),
                                        tint = AppColors.gold
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        if (isArabic) "رئيسي" else "Master",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppColors.gold,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // DELETE button (if allowed)
                        if (canDelete) {
                            IconButton(onClick = { showDeleteDialog = true }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = if (isArabic) "حذف" else "Delete",
                                    tint = AppColors.error
                                )
                            }
                        }

                        // Deactivate button (not for owners or yourself)
                        if (uiState.selectedStaff?.getUserRole() != UserRole.OWNER && !isEditingOwnAccount) {
                            IconButton(
                                onClick = { showDeactivateDialog = true }
                            ) {
                                Icon(
                                    imageVector = if (isActive) Icons.Default.PersonOff else Icons.Default.PersonAdd,
                                    contentDescription = if (isActive) "Deactivate" else "Activate",
                                    tint = if (isActive) MaterialTheme.colorScheme.error else AppColors.success
                                )
                            }
                        }
                    }
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when {
                    uiState.isLoading && !isInitialized -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    uiState.selectedStaff == null && !uiState.isLoading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonOff,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (isArabic) "المستخدم غير موجود" else "Staff not found",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = { navController.popBackStack() }) {
                                Text(if (isArabic) "رجوع" else "Go Back")
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                        ) {
                            // Staff Info Card
                            uiState.selectedStaff?.let { staff ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isTargetMasterOwner)
                                            AppColors.gold.copy(alpha = 0.1f)
                                        else
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isTargetMasterOwner) Icons.Default.Star else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = if (isTargetMasterOwner) AppColors.gold else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = "@${staff.username}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            if (isEditingOwnAccount) {
                                                Text(
                                                    text = if (isArabic) "(حسابك)" else "(Your Account)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = AppColors.success,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            if (isTargetMasterOwner) {
                                                Text(
                                                    text = if (isArabic) "المالك الرئيسي - لا يمكن حذفه" else "Master Owner - Cannot be deleted",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = AppColors.gold,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            // Active status badge
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = if (isActive) AppColors.success else AppColors.textSecondary,
                                                modifier = Modifier.padding(top = 4.dp)
                                            ) {
                                                Text(
                                                    text = if (isActive) {
                                                        if (isArabic) "نشط" else "Active"
                                                    } else {
                                                        if (isArabic) "معطل" else "Inactive"
                                                    },
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            // Display Name (English)
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = {
                                    displayName = it
                                    displayNameError = null
                                },
                                label = { Text(if (isArabic) "الاسم (إنجليزي)" else "Display Name (English)") },
                                placeholder = { Text(if (isArabic) "مثال: Ahmed Ali" else "e.g., Ahmed Ali") },
                                leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                                isError = displayNameError != null,
                                supportingText = displayNameError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            // Display Name (Arabic)
                            OutlinedTextField(
                                value = displayNameAr,
                                onValueChange = { displayNameAr = it },
                                label = { Text(if (isArabic) "الاسم (عربي)" else "Display Name (Arabic)") },
                                placeholder = { Text(if (isArabic) "مثال: أحمد علي" else "e.g., أحمد علي") },
                                leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
                                supportingText = { Text(if (isArabic) "اختياري" else "Optional") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            // Role Dropdown (not editable for OWNER or yourself)
                            if (uiState.selectedStaff?.getUserRole() != UserRole.OWNER && !isEditingOwnAccount) {
                                ExposedDropdownMenuBox(
                                    expanded = showRoleMenu,
                                    onExpandedChange = { showRoleMenu = it }
                                ) {
                                    OutlinedTextField(
                                        value = when (selectedRole) {
                                            UserRole.ADMIN -> if (isArabic) "مدير" else "Admin"
                                            UserRole.USER -> if (isArabic) "مستخدم" else "User"
                                            UserRole.OWNER -> if (isArabic) "مالك" else "Owner"
                                        },
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text(if (isArabic) "الصلاحية" else "Role") },
                                        leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null) },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showRoleMenu) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .menuAnchor(),
                                        shape = RoundedCornerShape(12.dp)
                                    )

                                    ExposedDropdownMenu(
                                        expanded = showRoleMenu,
                                        onDismissRequest = { showRoleMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(if (isArabic) "مستخدم" else "User") },
                                            onClick = {
                                                selectedRole = UserRole.USER
                                                showRoleMenu = false
                                            },
                                            leadingIcon = {
                                                Icon(Icons.Default.Person, contentDescription = null, tint = AppColors.success)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isArabic) "مدير" else "Admin") },
                                            onClick = {
                                                selectedRole = UserRole.ADMIN
                                                showRoleMenu = false
                                            },
                                            leadingIcon = {
                                                Icon(Icons.Default.SupervisorAccount, contentDescription = null, tint = AppColors.info)
                                            }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            // Branch Dropdown
                            ExposedDropdownMenuBox(
                                expanded = showBranchMenu,
                                onExpandedChange = { showBranchMenu = it }
                            ) {
                                OutlinedTextField(
                                    value = selectedBranch?.let {
                                        if (isArabic) it.nameAr ?: it.name else it.name
                                    } ?: (if (isArabic) "جميع الفروع" else "All Branches"),
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(if (isArabic) "الفرع" else "Branch") },
                                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showBranchMenu) },
                                    supportingText = {
                                        Text(
                                            if (selectedRole == UserRole.USER)
                                                if (isArabic) "مطلوب للمستخدمين" else "Required for users"
                                            else
                                                if (isArabic) "اختياري للمديرين" else "Optional for admins"
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                ExposedDropdownMenu(
                                    expanded = showBranchMenu,
                                    onDismissRequest = { showBranchMenu = false }
                                ) {
                                    if (selectedRole == UserRole.ADMIN || selectedRole == UserRole.OWNER) {
                                        DropdownMenuItem(
                                            text = { Text(if (isArabic) "جميع الفروع" else "All Branches") },
                                            onClick = {
                                                selectedBranch = null
                                                showBranchMenu = false
                                            },
                                            leadingIcon = {
                                                Icon(Icons.Default.Public, contentDescription = null)
                                            }
                                        )
                                        HorizontalDivider()
                                    }

                                    branches.forEach { branch ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(if (isArabic) branch.nameAr ?: branch.name else branch.name)
                                            },
                                            onClick = {
                                                selectedBranch = branch
                                                showBranchMenu = false
                                            },
                                            leadingIcon = {
                                                Icon(Icons.Default.LocationOn, contentDescription = null)
                                            },
                                            trailingIcon = {
                                                Text(
                                                    branch.prefix.ifEmpty { "${branch.codeRangeStart}-${branch.codeRangeEnd}" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            // Password Reset Section - ONLY for own account
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isEditingOwnAccount)
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    else
                                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                                )
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Lock,
                                                contentDescription = null,
                                                tint = if (isEditingOwnAccount)
                                                    MaterialTheme.colorScheme.primary
                                                else
                                                    AppColors.textSecondary
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (isArabic) "تغيير كلمة المرور" else "Change Password",
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isEditingOwnAccount)
                                                    MaterialTheme.colorScheme.onSurface
                                                else
                                                    AppColors.textSecondary
                                            )
                                        }
                                        Switch(
                                            checked = showPasswordReset,
                                            onCheckedChange = {
                                                if (isEditingOwnAccount) {
                                                    showPasswordReset = it
                                                    if (!it) {
                                                        newPassword = ""
                                                        confirmPassword = ""
                                                        passwordError = null
                                                    }
                                                }
                                            },
                                            enabled = isEditingOwnAccount
                                        )
                                    }

                                    // Show warning if not editing own account
                                    if (!isEditingOwnAccount) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (isArabic)
                                                    "لا يمكن تغيير كلمة مرور مستخدم آخر. يجب على المستخدم تغييرها بنفسه."
                                                else
                                                    "Cannot change another user's password. They must change it themselves.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }

                                    AnimatedVisibility(visible = showPasswordReset && isEditingOwnAccount) {
                                        Column(modifier = Modifier.padding(top = 16.dp)) {
                                            OutlinedTextField(
                                                value = newPassword,
                                                onValueChange = {
                                                    newPassword = it
                                                    passwordError = null
                                                },
                                                label = { Text(if (isArabic) "كلمة المرور الجديدة" else "New Password") },
                                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                                trailingIcon = {
                                                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                                        Icon(
                                                            imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff
                                                            else Icons.Default.Visibility,
                                                            contentDescription = null
                                                        )
                                                    }
                                                },
                                                visualTransformation = if (isPasswordVisible) VisualTransformation.None
                                                else PasswordVisualTransformation(),
                                                isError = passwordError != null,
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Password,
                                                    imeAction = ImeAction.Next
                                                ),
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp)
                                            )

                                            Spacer(modifier = Modifier.height(12.dp))

                                            OutlinedTextField(
                                                value = confirmPassword,
                                                onValueChange = {
                                                    confirmPassword = it
                                                    passwordError = null
                                                },
                                                label = { Text(if (isArabic) "تأكيد كلمة المرور" else "Confirm Password") },
                                                leadingIcon = { Icon(Icons.Default.LockReset, contentDescription = null) },
                                                visualTransformation = if (isPasswordVisible) VisualTransformation.None
                                                else PasswordVisualTransformation(),
                                                isError = passwordError != null,
                                                supportingText = passwordError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Password,
                                                    imeAction = ImeAction.Done
                                                ),
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Delete Section (if allowed)
                            if (canDelete) {
                                Spacer(modifier = Modifier.height(16.dp))

                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = AppColors.errorBg
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteForever,
                                                contentDescription = null,
                                                tint = AppColors.error,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (isArabic) "حذف المستخدم" else "Delete User",
                                                    fontWeight = FontWeight.Bold,
                                                    color = AppColors.error
                                                )
                                                Text(
                                                    text = if (isArabic) "حذف هذا الحساب نهائياً" else "Permanently delete this account",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = AppColors.error.copy(alpha = 0.7f)
                                                )
                                            }
                                            Button(
                                                onClick = { showDeleteDialog = true },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = AppColors.error
                                                )
                                            ) {
                                                Icon(Icons.Default.DeleteForever, null, Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isArabic) "حذف" else "Delete")
                                            }
                                        }
                                    }
                                }
                            }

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
                                        verticalAlignment = Alignment.Top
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

                            // Save Button
                            Button(
                                onClick = {
                                    if (validate()) {
                                        if (selectedRole == UserRole.USER && selectedBranch == null) {
                                            passwordError = if (isArabic) "الفرع مطلوب للمستخدمين"
                                            else "Branch is required for users"
                                            return@Button
                                        }

                                        val updatedStaff = uiState.selectedStaff!!.copy(
                                            displayName = displayName,
                                            displayNameAr = displayNameAr.ifBlank { null },
                                            role = selectedRole.name,
                                            branchId = selectedBranch?.branchId,
                                            branchName = selectedBranch?.name,
                                            isActive = isActive
                                        )

                                        // Only pass password if changing own password
                                        val passwordToSet = if (showPasswordReset &&
                                            isEditingOwnAccount &&
                                            newPassword.isNotBlank()) {
                                            newPassword
                                        } else {
                                            null
                                        }

                                        viewModel.updateStaff(updatedStaff, passwordToSet)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                shape = RoundedCornerShape(12.dp),
                                enabled = !uiState.isLoading
                            ) {
                                if (uiState.isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Default.Save, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isArabic) "حفظ التغييرات" else "Save Changes",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(32.dp))
                        }
                    }
                }
            }
        }

        // Deactivate/Activate Confirmation Dialog
        if (showDeactivateDialog) {
            AlertDialog(
                onDismissRequest = { showDeactivateDialog = false },
                icon = {
                    Icon(
                        imageVector = if (isActive) Icons.Default.PersonOff else Icons.Default.PersonAdd,
                        contentDescription = null,
                        tint = if (isActive) MaterialTheme.colorScheme.error else AppColors.success
                    )
                },
                title = {
                    Text(
                        text = if (isActive) {
                            if (isArabic) "تعطيل المستخدم" else "Deactivate Staff"
                        } else {
                            if (isArabic) "تفعيل المستخدم" else "Activate Staff"
                        },
                        textAlign = TextAlign.Center
                    )
                },
                text = {
                    Text(
                        text = if (isActive) {
                            if (isArabic)
                                "هل أنت متأكد من تعطيل حساب ${uiState.selectedStaff?.displayName}؟\nلن يتمكن من تسجيل الدخول."
                            else
                                "Are you sure you want to deactivate ${uiState.selectedStaff?.displayName}'s account?\nThey will not be able to login."
                        } else {
                            if (isArabic)
                                "هل أنت متأكد من تفعيل حساب ${uiState.selectedStaff?.displayName}؟"
                            else
                                "Are you sure you want to activate ${uiState.selectedStaff?.displayName}'s account?"
                        },
                        textAlign = TextAlign.Center
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            uiState.selectedStaff?.let { staff ->
                                if (isActive) {
                                    viewModel.deactivateStaff(staff)
                                } else {
                                    viewModel.reactivateStaff(staff)
                                }
                            }
                            showDeactivateDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isActive) MaterialTheme.colorScheme.error else AppColors.success
                        )
                    ) {
                        Text(
                            if (isActive) {
                                if (isArabic) "تعطيل" else "Deactivate"
                            } else {
                                if (isArabic) "تفعيل" else "Activate"
                            }
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeactivateDialog = false }) {
                        Text(if (isArabic) "إلغاء" else "Cancel")
                    }
                }
            )
        }

        // DELETE Confirmation Dialog
        if (showDeleteDialog && uiState.selectedStaff != null) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                icon = {
                    Icon(
                        Icons.Default.DeleteForever,
                        null,
                        tint = AppColors.error,
                        modifier = Modifier.size(48.dp)
                    )
                },
                title = {
                    Text(
                        text = if (isArabic) "⚠️ حذف المستخدم نهائياً" else "⚠️ Permanently Delete Staff",
                        fontWeight = FontWeight.Bold,
                        color = AppColors.error
                    )
                },
                text = {
                    Column {
                        Text(
                            text = if (isArabic)
                                "أنت على وشك حذف حساب ${uiState.selectedStaff?.displayName} نهائياً."
                            else
                                "You are about to permanently delete ${uiState.selectedStaff?.displayName}'s account."
                        )
                        Spacer(Modifier.height(12.dp))

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = AppColors.errorBg
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (isArabic) "هذا الإجراء لا يمكن التراجع عنه!"
                                    else "This action cannot be undone!",
                                    fontWeight = FontWeight.Bold,
                                    color = AppColors.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (isArabic)
                                        "• سيتم حذف جميع بيانات المستخدم\n• لن يتمكن من تسجيل الدخول\n• سيتم حذف سجلاته من النظام"
                                    else
                                        "• All user data will be deleted\n• They will not be able to login\n• Their records will be removed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.error
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            uiState.selectedStaff?.let { viewModel.deleteStaff(it) }
                            showDeleteDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.error)
                    ) {
                        Icon(Icons.Default.DeleteForever, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isArabic) "حذف نهائياً" else "Delete Permanently")
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { showDeleteDialog = false }) {
                        Text(if (isArabic) "إلغاء" else "Cancel")
                    }
                }
            )
        }
    }
}
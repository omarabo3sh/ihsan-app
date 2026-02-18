package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.ui.viewmodels.StaffManagementViewModel
import com.darmasr.charity.util.LocaleHelper
import com.darmasr.charity.ui.theme.AppColors

/**
 * Create Staff Screen - Add new staff member
 *
 * PERMISSIONS:
 * - Owner: Can create Owner, Admin, User
 * - Admin: Can create User only
 *
 * UPDATED:
 * - Added success dialog after creating staff
 * - Role-based creation permissions
 * - Owner role option with warning
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateStaffScreen(
    navController: NavHostController,
    viewModel: StaffManagementViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val uiState by viewModel.uiState.collectAsState()
    val branches by viewModel.branches.collectAsState()
    val currentStaff by viewModel.currentStaff.collectAsState()

    // Check if current user is Owner
    val isCurrentUserOwner = currentStaff?.getUserRole() == UserRole.OWNER
    val isCurrentUserAdmin = currentStaff?.getUserRole() == UserRole.ADMIN

    // Form state
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var displayNameAr by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.USER) }
    var selectedBranch by remember { mutableStateOf<BranchEntity?>(null) }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var showRoleMenu by remember { mutableStateOf(false) }
    var showBranchMenu by remember { mutableStateOf(false) }

    // Owner confirmation dialog
    var showOwnerConfirmDialog by remember { mutableStateOf(false) }

    // Validation
    var usernameError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var displayNameError by remember { mutableStateOf<String?>(null) }

    // Success dialog state
    var showSuccessDialog by remember { mutableStateOf(false) }
    var createdStaffInfo by remember { mutableStateOf<CreatedStaffInfo?>(null) }

    // Load branches
    LaunchedEffect(Unit) {
        viewModel.loadBranches()
    }

    // For Admin users, auto-select their branch
    LaunchedEffect(currentStaff, branches) {
        if (isCurrentUserAdmin && currentStaff?.branchId != null) {
            selectedBranch = branches.find { it.branchId == currentStaff?.branchId }
        }
    }

    // Handle success - show dialog instead of navigating immediately
    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            createdStaffInfo = CreatedStaffInfo(
                username = username,
                email = "$username@charity.local",
                displayName = displayName,
                displayNameAr = displayNameAr.ifBlank { null },
                role = selectedRole,
                branchName = selectedBranch?.let {
                    if (isArabic) it.nameAr ?: it.name else it.name
                }
            )
            showSuccessDialog = true
            viewModel.resetState()
        }
    }

    fun validate(): Boolean {
        var isValid = true

        if (username.isBlank() || username.length < 3) {
            usernameError = if (isArabic) "اسم المستخدم يجب أن يكون 3 أحرف على الأقل"
            else "Username must be at least 3 characters"
            isValid = false
        } else if (username.contains(" ") || username.contains("@")) {
            usernameError = if (isArabic) "اسم المستخدم لا يمكن أن يحتوي على مسافات أو @"
            else "Username cannot contain spaces or @"
            isValid = false
        } else {
            usernameError = null
        }

        if (password.length < 6) {
            passwordError = if (isArabic) "كلمة المرور يجب أن تكون 6 أحرف على الأقل"
            else "Password must be at least 6 characters"
            isValid = false
        } else if (password != confirmPassword) {
            passwordError = if (isArabic) "كلمات المرور غير متطابقة"
            else "Passwords do not match"
            isValid = false
        } else {
            passwordError = null
        }

        if (displayName.isBlank()) {
            displayNameError = if (isArabic) "الاسم مطلوب" else "Name is required"
            isValid = false
        } else {
            displayNameError = null
        }

        return isValid
    }

    fun resetForm() {
        username = ""
        password = ""
        confirmPassword = ""
        displayName = ""
        displayNameAr = ""
        selectedRole = UserRole.USER
        // For Admin, keep their branch selected
        if (!isCurrentUserAdmin) {
            selectedBranch = null
        }
        usernameError = null
        passwordError = null
        displayNameError = null
    }

    // Owner Confirmation Dialog
    if (showOwnerConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showOwnerConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = AppColors.deepOrange,
                    modifier = Modifier.size(48.dp)
                )
            },
            title = {
                Text(
                    text = if (isArabic) "⚠️ إنشاء حساب مالك" else "⚠️ Create Owner Account",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = if (isArabic)
                            "أنت على وشك إنشاء حساب بصلاحيات المالك الكاملة."
                        else
                            "You are about to create an account with full Owner permissions."
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isArabic)
                            "المالك يمكنه:\n• إدارة جميع الموظفين\n• تغيير إعدادات النظام\n• الوصول لجميع الفروع\n• إنشاء حسابات مالك أخرى"
                        else
                            "Owner can:\n• Manage all staff\n• Change system settings\n• Access all branches\n• Create other Owner accounts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isArabic)
                            "هل أنت متأكد؟"
                        else
                            "Are you sure?",
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.deepOrange
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOwnerConfirmDialog = false
                        selectedRole = UserRole.OWNER
                        showRoleMenu = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.deepOrange
                    )
                ) {
                    Text(if (isArabic) "نعم، إنشاء مالك" else "Yes, Create Owner")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showOwnerConfirmDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        )
    }

    // Success Dialog
    if (showSuccessDialog && createdStaffInfo != null) {
        SuccessDialog(
            staffInfo = createdStaffInfo!!,
            isArabic = isArabic,
            onDismiss = {
                showSuccessDialog = false
                navController.popBackStack()
            },
            onCreateAnother = {
                showSuccessDialog = false
                resetForm()
            }
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Scaffold(
            topBar = {
                AppTopBar(
                    title = if (isArabic) "إضافة مستخدم" else "Add Staff",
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
                // Info card showing what roles current user can create
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isCurrentUserOwner) {
                                if (isArabic) "يمكنك إنشاء: مالك، مدير، مستخدم"
                                else "You can create: Owner, Admin, User"
                            } else {
                                if (isArabic) "يمكنك إنشاء: مستخدم فقط"
                                else "You can create: User only"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Username Field
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' }
                        usernameError = null
                    },
                    label = { Text(if (isArabic) "اسم المستخدم" else "Username") },
                    placeholder = { Text(if (isArabic) "مثال: ahmed_ali" else "e.g., ahmed_ali") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    supportingText = {
                        Column {
                            Text(
                                text = if (isArabic) "سيتم تسجيل الدخول بـ: $username@charity.local"
                                else "Will login with: $username@charity.local"
                            )
                            usernameError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    },
                    isError = usernameError != null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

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

                // Display Name (Arabic) - Optional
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

                // Password Field
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        passwordError = null
                    },
                    label = { Text(if (isArabic) "كلمة المرور" else "Password") },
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

                Spacer(modifier = Modifier.height(16.dp))

                // Confirm Password Field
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
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Role Dropdown - Different options based on current user's role
                if (isCurrentUserOwner) {
                    // Owner can select from all roles
                    ExposedDropdownMenuBox(
                        expanded = showRoleMenu,
                        onExpandedChange = { showRoleMenu = it }
                    ) {
                        OutlinedTextField(
                            value = when (selectedRole) {
                                UserRole.ADMIN -> if (isArabic) "مدير" else "Admin"
                                UserRole.USER -> if (isArabic) "مستخدم" else "User"
                                UserRole.OWNER -> if (isArabic) "مالك ⚠️" else "Owner ⚠️"
                            },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(if (isArabic) "الصلاحية" else "Role") },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = when (selectedRole) {
                                        UserRole.OWNER -> AppColors.deepOrange
                                        UserRole.ADMIN -> AppColors.info
                                        UserRole.USER -> AppColors.success
                                    }
                                )
                            },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showRoleMenu) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            shape = RoundedCornerShape(12.dp),
                            colors = if (selectedRole == UserRole.OWNER) {
                                OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AppColors.deepOrange,
                                    unfocusedBorderColor = AppColors.deepOrange.copy(alpha = 0.5f)
                                )
                            } else {
                                OutlinedTextFieldDefaults.colors()
                            }
                        )

                        ExposedDropdownMenu(
                            expanded = showRoleMenu,
                            onDismissRequest = { showRoleMenu = false }
                        ) {
                            // User role
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(if (isArabic) "مستخدم" else "User")
                                        Text(
                                            text = if (isArabic) "عمليات أساسية فقط" else "Basic operations only",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    selectedRole = UserRole.USER
                                    showRoleMenu = false
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = AppColors.success)
                                }
                            )

                            // Admin role
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(if (isArabic) "مدير" else "Admin")
                                        Text(
                                            text = if (isArabic) "إدارة الفرع + إنشاء مستخدمين" else "Branch management + Create users",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    selectedRole = UserRole.ADMIN
                                    showRoleMenu = false
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.SupervisorAccount, contentDescription = null, tint = AppColors.info)
                                }
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            // Owner role (with warning)
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = if (isArabic) "مالك" else "Owner",
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = AppColors.deepOrange,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = if (isArabic) "⚠️ صلاحيات كاملة - استخدم بحذر!"
                                            else "⚠️ Full access - Use with caution!",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AppColors.deepOrange
                                        )
                                    }
                                },
                                onClick = {
                                    showOwnerConfirmDialog = true
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Shield, contentDescription = null, tint = AppColors.deepOrange)
                                }
                            )
                        }
                    }
                } else {
                    // Admin can only create User - show as read-only
                    OutlinedTextField(
                        value = if (isArabic) "مستخدم" else "User",
                        onValueChange = {},
                        readOnly = true,
                        enabled = false,
                        label = { Text(if (isArabic) "الصلاحية" else "Role") },
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null, tint = AppColors.success)
                        },
                        supportingText = {
                            Text(
                                text = if (isArabic) "المديرون يمكنهم إنشاء مستخدمين فقط"
                                else "Admins can only create Users",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Branch Dropdown
                // For Admin: locked to their branch
                // For Owner: can select any branch or all branches
                if (isCurrentUserAdmin) {
                    // Admin - locked to their branch
                    OutlinedTextField(
                        value = selectedBranch?.let {
                            if (isArabic) it.nameAr ?: it.name else it.name
                        } ?: (currentStaff?.branchName ?: ""),
                        onValueChange = {},
                        readOnly = true,
                        enabled = false,
                        label = { Text(if (isArabic) "الفرع" else "Branch") },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                        supportingText = {
                            Text(
                                text = if (isArabic) "سيتم إنشاء المستخدم في فرعك"
                                else "User will be created in your branch",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                } else {
                    // Owner - can select any branch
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
                                    when (selectedRole) {
                                        UserRole.USER -> if (isArabic) "مطلوب للمستخدمين" else "Required for users"
                                        UserRole.ADMIN -> if (isArabic) "اختياري للمديرين" else "Optional for admins"
                                        UserRole.OWNER -> if (isArabic) "اختياري للمالك" else "Optional for owners"
                                    }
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
                            // All branches option (for ADMIN and OWNER roles only)
                            if (selectedRole != UserRole.USER) {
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
                                            branch.prefix,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Warning for Owner role
                AnimatedVisibility(visible = selectedRole == UserRole.OWNER) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = AppColors.warningBg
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
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = AppColors.deepOrange,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isArabic) "تحذير: صلاحيات المالك" else "Warning: Owner Permissions",
                                    fontWeight = FontWeight.Bold,
                                    color = AppColors.warningDark
                                )
                                Text(
                                    text = if (isArabic)
                                        "هذا المستخدم سيحصل على صلاحيات كاملة مثلك تماماً، بما في ذلك إنشاء وحذف حسابات أخرى."
                                    else
                                        "This user will have full permissions like you, including creating and deleting other accounts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.warningDark
                                )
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
                            // Check branch requirement for USER role
                            if (selectedRole == UserRole.USER && selectedBranch == null && !isCurrentUserAdmin) {
                                passwordError = if (isArabic) "الفرع مطلوب للمستخدمين"
                                else "Branch is required for users"
                                return@Button
                            }

                            // For Admin, use their branch
                            val branchIdToUse = if (isCurrentUserAdmin) currentStaff?.branchId else selectedBranch?.branchId
                            val branchNameToUse = if (isCurrentUserAdmin) currentStaff?.branchName else selectedBranch?.name

                            viewModel.createStaff(
                                username = username,
                                password = password,
                                displayName = displayName,
                                displayNameAr = displayNameAr.ifBlank { null },
                                role = selectedRole,
                                branchId = branchIdToUse,
                                branchName = branchNameToUse
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !uiState.isLoading,
                    colors = if (selectedRole == UserRole.OWNER) {
                        ButtonDefaults.buttonColors(containerColor = AppColors.deepOrange)
                    } else {
                        ButtonDefaults.buttonColors()
                    }
                ) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (selectedRole == UserRole.OWNER) Icons.Default.Shield else Icons.Default.PersonAdd,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (selectedRole) {
                                UserRole.OWNER -> if (isArabic) "إنشاء حساب مالك" else "Create Owner Account"
                                else -> if (isArabic) "إنشاء الحساب" else "Create Account"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

/**
 * Data class to hold created staff information for the success dialog
 */
private data class CreatedStaffInfo(
    val username: String,
    val email: String,
    val displayName: String,
    val displayNameAr: String?,
    val role: UserRole,
    val branchName: String?
)

/**
 * Success Dialog shown after successfully creating a staff member
 */
@Composable
private fun SuccessDialog(
    staffInfo: CreatedStaffInfo,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onCreateAnother: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Success Icon - different color for Owner
                val iconColor = if (staffInfo.role == UserRole.OWNER) AppColors.deepOrange else AppColors.success

                Box(
                    modifier = Modifier.size(72.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.size(72.dp),
                        shape = RoundedCornerShape(36.dp),
                        color = iconColor.copy(alpha = 0.15f)
                    ) {}
                    Icon(
                        imageVector = if (staffInfo.role == UserRole.OWNER) Icons.Default.Shield else Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = iconColor
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Title
                Text(
                    text = if (isArabic) "تم إنشاء الحساب بنجاح!" else "Account Created Successfully!",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Account Details Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        // Display Name
                        DetailRow(
                            icon = Icons.Default.Person,
                            label = if (isArabic) "الاسم" else "Name",
                            value = staffInfo.displayNameAr ?: staffInfo.displayName,
                            isArabic = isArabic
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Login Email
                        DetailRow(
                            icon = Icons.Default.Email,
                            label = if (isArabic) "البريد الإلكتروني" else "Login Email",
                            value = staffInfo.email,
                            isArabic = isArabic,
                            isImportant = true
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Role
                        DetailRow(
                            icon = when (staffInfo.role) {
                                UserRole.OWNER -> Icons.Default.Shield
                                UserRole.ADMIN -> Icons.Default.SupervisorAccount
                                UserRole.USER -> Icons.Default.Person
                            },
                            label = if (isArabic) "الصلاحية" else "Role",
                            value = when (staffInfo.role) {
                                UserRole.ADMIN -> if (isArabic) "مدير" else "Admin"
                                UserRole.USER -> if (isArabic) "مستخدم" else "User"
                                UserRole.OWNER -> if (isArabic) "مالك" else "Owner"
                            },
                            isArabic = isArabic,
                            highlightColor = if (staffInfo.role == UserRole.OWNER) AppColors.deepOrange else null
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Branch
                        DetailRow(
                            icon = Icons.Default.LocationOn,
                            label = if (isArabic) "الفرع" else "Branch",
                            value = staffInfo.branchName ?: (if (isArabic) "جميع الفروع" else "All Branches"),
                            isArabic = isArabic
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Note about password
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = AppColors.warningBg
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
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = AppColors.warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isArabic)
                                "تأكد من إرسال بيانات الدخول للمستخدم الجديد"
                            else
                                "Make sure to share the login credentials with the new user",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.warningDark
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Create Another Button
                    OutlinedButton(
                        onClick = onCreateAnother,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isArabic) "إضافة آخر" else "Add Another",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    // Done Button
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (staffInfo.role == UserRole.OWNER) AppColors.deepOrange else AppColors.success
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Done,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isArabic) "تم" else "Done",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

/**
 * Detail row component for the success dialog
 */
@Composable
private fun DetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    isArabic: Boolean,
    isImportant: Boolean = false,
    highlightColor: Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = highlightColor ?: if (isImportant) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isImportant || highlightColor != null) FontWeight.SemiBold else FontWeight.Normal,
                color = highlightColor ?: if (isImportant) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
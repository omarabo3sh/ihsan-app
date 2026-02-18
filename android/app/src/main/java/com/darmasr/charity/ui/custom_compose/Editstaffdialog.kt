package com.darmasr.charity.ui.custom_compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.darmasr.charity.R
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.UserRole

/**
 * Edit Staff Dialog
 * Sprint 14: Branch & Role Enforcement
 *
 * UPDATED: Added password change functionality
 * FIXED: Handle nullable UserRole from getUserRole()
 *
 * Allows Owner to edit:
 * - Display name (English and Arabic)
 * - Role assignment
 * - Branch assignment
 * - Active status
 * - Password (NEW)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditStaffDialog(
    staff: StaffEntity,
    branches: List<BranchEntity>,
    isCurrentUser: Boolean,
    onDismiss: () -> Unit,
    onSave: (StaffEntity, String?) -> Unit,  // UPDATED: Added password parameter
    modifier: Modifier = Modifier
) {
    // Get locale
    val context = androidx.compose.ui.platform.LocalContext.current
    val isArabic = com.darmasr.charity.util.LocaleHelper.isArabic(context)

    // Cache initial role (with default for null)
    val initialRole = remember { staff.getUserRole() ?: UserRole.USER }

    // Local state for editing
    var displayName by remember { mutableStateOf(staff.displayName) }
    var displayNameAr by remember { mutableStateOf(staff.displayNameAr ?: "") }
    var selectedRole by remember { mutableStateOf(initialRole) }
    var selectedBranchId by remember { mutableStateOf(staff.branchId ?: "") }
    var selectedBranchName by remember { mutableStateOf(staff.branchName ?: "") }
    var isActive by remember { mutableStateOf(staff.isActive) }

    // Password change state (NEW)
    var showPasswordSection by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf<String?>(null) }

    // Validation
    val isValid = displayName.isNotBlank() &&
            (!showPasswordSection || (newPassword.length >= 6 && newPassword == confirmPassword))

    val hasChanges = displayName != staff.displayName ||
            displayNameAr != (staff.displayNameAr ?: "") ||
            selectedRole != initialRole ||
            selectedBranchId != (staff.branchId ?: "") ||
            isActive != staff.isActive ||
            (showPasswordSection && newPassword.isNotBlank())

    // Password validation function
    fun validatePassword(): Boolean {
        if (!showPasswordSection || newPassword.isBlank()) {
            passwordError = null
            return true
        }

        when {
            newPassword.length < 6 -> {
                passwordError = if (isArabic) "كلمة المرور يجب أن تكون 6 أحرف على الأقل"
                else "Password must be at least 6 characters"
                return false
            }
            newPassword != confirmPassword -> {
                passwordError = if (isArabic) "كلمات المرور غير متطابقة"
                else "Passwords do not match"
                return false
            }
            else -> {
                passwordError = null
                return true
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.edit_staff),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.close)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.edit_staff_ar),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Username (Read-only)
                    Text(
                        text = stringResource(R.string.username),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = "@${staff.username}",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Display Name (English)
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text(stringResource(R.string.display_name_en)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = displayName.isBlank()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Display Name (Arabic)
                    OutlinedTextField(
                        value = displayNameAr,
                        onValueChange = { displayNameAr = it },
                        label = { Text(stringResource(R.string.display_name_ar)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(20.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(16.dp))

                    // Role Selection
                    RoleSelector(
                        selectedRole = selectedRole,
                        onRoleSelected = { selectedRole = it },
                        isOwnerDisabled = isCurrentUser // Can't change own role to/from Owner
                    )

                    if (isCurrentUser) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.cannot_change_own_role),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(16.dp))

                    // Branch Selection
                    BranchSelector(
                        branches = branches,
                        selectedBranchId = selectedBranchId,
                        onBranchSelected = { branchId, branchName ->
                            selectedBranchId = branchId
                            selectedBranchName = branchName
                        },
                        isArabic = isArabic
                    )

                    // Note for Owner role
                    if (selectedRole == UserRole.OWNER) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.owner_can_access_all_branches),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(16.dp))

                    // Active Status
                    if (!isCurrentUser) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isActive,
                                onCheckedChange = { isActive = it }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.active_account),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = if (isActive) {
                                        stringResource(R.string.account_can_login)
                                    } else {
                                        stringResource(R.string.account_cannot_login)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.cannot_deactivate_self),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // ==================== PASSWORD SECTION (NEW) ====================
                    Spacer(modifier = Modifier.height(20.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(16.dp))

                    // Password change toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isArabic) "تغيير كلمة المرور" else "Change Password",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isArabic) "اختياري" else "Optional",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = showPasswordSection,
                            onCheckedChange = {
                                showPasswordSection = it
                                if (!it) {
                                    newPassword = ""
                                    confirmPassword = ""
                                    passwordError = null
                                }
                            }
                        )
                    }

                    // Password fields (shown when toggle is on)
                    if (showPasswordSection) {
                        Spacer(modifier = Modifier.height(16.dp))

                        // Info card for non-current user
                        if (!isCurrentUser) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                                ),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isArabic)
                                            "⚠️ لا يمكن تغيير كلمة مرور مستخدم آخر. يجب على المستخدم تغييرها بنفسه."
                                        else
                                            "⚠️ Cannot change another user's password. They must change it themselves.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        // Only show password fields for current user
                        if (isCurrentUser) {
                            // New Password field
                            OutlinedTextField(
                                value = newPassword,
                                onValueChange = {
                                    newPassword = it
                                    passwordError = null
                                },
                                label = {
                                    Text(if (isArabic) "كلمة المرور الجديدة" else "New Password")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Lock, contentDescription = null)
                                },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible)
                                                Icons.Default.VisibilityOff
                                            else
                                                Icons.Default.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                visualTransformation = if (passwordVisible)
                                    VisualTransformation.None
                                else
                                    PasswordVisualTransformation(),
                                isError = newPassword.isNotEmpty() && newPassword.length < 6,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                supportingText = {
                                    if (newPassword.isNotEmpty() && newPassword.length < 6) {
                                        Text(
                                            text = if (isArabic) "6 أحرف على الأقل" else "At least 6 characters",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Confirm Password field
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = {
                                    confirmPassword = it
                                    passwordError = null
                                },
                                label = {
                                    Text(if (isArabic) "تأكيد كلمة المرور" else "Confirm Password")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.LockReset, contentDescription = null)
                                },
                                visualTransformation = if (passwordVisible)
                                    VisualTransformation.None
                                else
                                    PasswordVisualTransformation(),
                                isError = confirmPassword.isNotEmpty() && confirmPassword != newPassword,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                supportingText = {
                                    when {
                                        passwordError != null -> Text(
                                            text = passwordError!!,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        confirmPassword.isNotEmpty() && confirmPassword != newPassword -> Text(
                                            text = if (isArabic) "كلمات المرور غير متطابقة" else "Passwords don't match",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        confirmPassword.isNotEmpty() && confirmPassword == newPassword && newPassword.length >= 6 -> Text(
                                            text = if (isArabic) "✓ كلمات المرور متطابقة" else "✓ Passwords match",
                                            color = Color(0xFF4CAF50)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel))
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Button(
                        onClick = {
                            if (validatePassword()) {
                                val updatedStaff = staff.copy(
                                    displayName = displayName.trim(),
                                    displayNameAr = displayNameAr.trim().ifBlank { null },
                                    role = selectedRole.name,
                                    branchId = selectedBranchId.ifBlank { null },
                                    branchName = selectedBranchName.ifBlank { null },
                                    isActive = isActive
                                )

                                // Pass password only if section is enabled, is current user, and password is entered
                                val passwordToUpdate = if (showPasswordSection && isCurrentUser && newPassword.isNotBlank() && newPassword.length >= 6) {
                                    newPassword
                                } else {
                                    null
                                }

                                onSave(updatedStaff, passwordToUpdate)
                            }
                        },
                        enabled = isValid && hasChanges
                    ) {
                        Text(stringResource(R.string.save_changes))
                    }
                }
            }
        }
    }
}

/**
 * Create Staff Dialog
 * For creating new staff members
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateStaffDialog(
    branches: List<BranchEntity>,
    onDismiss: () -> Unit,
    onCreate: (
        username: String,
        password: String,
        displayName: String,
        displayNameAr: String?,
        role: UserRole,
        branchId: String?,
        branchName: String?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    // Get locale
    val context = androidx.compose.ui.platform.LocalContext.current
    val isArabic = com.darmasr.charity.util.LocaleHelper.isArabic(context)

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var displayNameAr by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.USER) }
    var selectedBranchId by remember { mutableStateOf("") }
    var selectedBranchName by remember { mutableStateOf("") }

    // Validation
    val isUsernameValid = username.length >= 3 && username.all { it.isLetterOrDigit() || it == '_' }
    val isPasswordValid = password.length >= 6
    val isPasswordMatch = password == confirmPassword
    val isDisplayNameValid = displayName.isNotBlank()
    val isBranchSelected = selectedBranchId.isNotBlank() || selectedRole == UserRole.OWNER

    val isValid = isUsernameValid && isPasswordValid && isPasswordMatch &&
            isDisplayNameValid && isBranchSelected

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.create_staff),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.close)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.create_staff_ar),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Username
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' } },
                        label = { Text(stringResource(R.string.username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = username.isNotEmpty() && !isUsernameValid,
                        supportingText = {
                            if (username.isNotEmpty() && !isUsernameValid) {
                                Text(stringResource(R.string.username_requirements))
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Password
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.password)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = password.isNotEmpty() && !isPasswordValid,
                        supportingText = {
                            if (password.isNotEmpty() && !isPasswordValid) {
                                Text(stringResource(R.string.password_requirements))
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Confirm Password
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text(stringResource(R.string.confirm_password)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = confirmPassword.isNotEmpty() && !isPasswordMatch,
                        supportingText = {
                            if (confirmPassword.isNotEmpty() && !isPasswordMatch) {
                                Text(stringResource(R.string.passwords_dont_match))
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(16.dp))

                    // Display Name (English)
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text(stringResource(R.string.display_name_en)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = displayName.isBlank()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Display Name (Arabic)
                    OutlinedTextField(
                        value = displayNameAr,
                        onValueChange = { displayNameAr = it },
                        label = { Text(stringResource(R.string.display_name_ar)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(20.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(16.dp))

                    // Role Selection
                    RoleSelector(
                        selectedRole = selectedRole,
                        onRoleSelected = { selectedRole = it },
                        isOwnerDisabled = false
                    )

                    Spacer(modifier = Modifier.height(20.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(16.dp))

                    // Branch Selection
                    BranchSelector(
                        branches = branches,
                        selectedBranchId = selectedBranchId,
                        onBranchSelected = { branchId, branchName ->
                            selectedBranchId = branchId
                            selectedBranchName = branchName
                        },
                        isArabic = isArabic
                    )

                    if (selectedRole == UserRole.OWNER) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.owner_can_access_all_branches),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (selectedBranchId.isBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.branch_required_for_non_owner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel))
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Button(
                        onClick = {
                            onCreate(
                                username,
                                password,
                                displayName.trim(),
                                displayNameAr.trim().ifBlank { null },
                                selectedRole,
                                selectedBranchId.ifBlank { null },
                                selectedBranchName.ifBlank { null }
                            )
                        },
                        enabled = isValid
                    ) {
                        Text(stringResource(R.string.create_account))
                    }
                }
            }
        }
    }
}

/**
 * Deactivate Confirmation Dialog
 */
@Composable
fun DeactivateStaffDialog(
    staff: StaffEntity,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDeactivating = staff.isActive

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isDeactivating) {
                        stringResource(R.string.deactivate_staff_title)
                    } else {
                        stringResource(R.string.reactivate_staff_title)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isDeactivating) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (isDeactivating) {
                        stringResource(R.string.deactivate_staff_message, staff.displayName)
                    } else {
                        stringResource(R.string.reactivate_staff_message, staff.displayName)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel))
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Button(
                        onClick = onConfirm,
                        colors = if (isDeactivating) {
                            androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        } else {
                            androidx.compose.material3.ButtonDefaults.buttonColors()
                        }
                    ) {
                        Text(
                            text = if (isDeactivating) {
                                stringResource(R.string.deactivate)
                            } else {
                                stringResource(R.string.reactivate)
                            }
                        )
                    }
                }
            }
        }
    }
}

// ==================== ROLE SELECTOR ====================

/**
 * Role Selector Component
 * Allows selection of user role (USER, ADMIN, OWNER)
 */
@Composable
fun RoleSelector(
    selectedRole: UserRole,
    onRoleSelected: (UserRole) -> Unit,
    isOwnerDisabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isArabic = com.darmasr.charity.util.LocaleHelper.isArabic(context)

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.role),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Role options
        val roles = listOf(UserRole.OWNER, UserRole.ADMIN, UserRole.USER)
        for (role in roles) {
            val isEnabled = !(role == UserRole.OWNER && isOwnerDisabled)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.RadioButton(
                    selected = selectedRole == role,
                    onClick = { if (isEnabled) onRoleSelected(role) },
                    enabled = isEnabled
                )

                Spacer(modifier = Modifier.width(8.dp))

                Column {
                    Text(
                        text = when (role) {
                            UserRole.OWNER -> stringResource(R.string.role_owner)
                            UserRole.ADMIN -> stringResource(R.string.role_admin)
                            UserRole.USER -> stringResource(R.string.role_user)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        }
                    )

                    Text(
                        text = when (role) {
                            UserRole.OWNER -> stringResource(R.string.role_owner_desc)
                            UserRole.ADMIN -> stringResource(R.string.role_admin_desc)
                            UserRole.USER -> stringResource(R.string.role_user_desc)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isEnabled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        }
                    )
                }
            }
        }
    }
}

// ==================== BRANCH SELECTOR ====================

/**
 * Branch Selector Component
 * Allows selection of a branch from available branches
 */
@Composable
fun BranchSelector(
    branches: List<BranchEntity>,
    selectedBranchId: String,
    onBranchSelected: (branchId: String, branchName: String) -> Unit,
    isArabic: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.branch),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (branches.isEmpty()) {
            Text(
                text = stringResource(R.string.no_branches_available),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            for (branch in branches) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.RadioButton(
                        selected = selectedBranchId == branch.branchId,
                        onClick = {
                            onBranchSelected(branch.branchId, branch.getLocalizedName(isArabic))
                        }
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Column {
                        Text(
                            text = branch.getLocalizedName(isArabic),
                            style = MaterialTheme.typography.bodyLarge
                        )

                        if (branch.prefix.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.branch_code_prefix, branch.prefix),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
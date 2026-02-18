package com.darmasr.charity.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.darmasr.charity.R
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.ui.viewmodels.StaffManagementViewModel
import com.darmasr.charity.util.LocaleHelper
import com.darmasr.charity.ui.theme.AppColors

/**
 * Staff Management Screen with Delete Functionality
 *
 * UPDATED:
 * - Added delete button with master owner protection
 * - Only master owner (SExag70PxweYTMLMCSsIq3Ma8Me2) can delete other owners
 * - Any owner can delete Admin/User
 * - Shows master owner indicator
 *
 * Features:
 * - Search and filter staff
 * - Active/Inactive toggle
 * - Branch filter
 * - Edit, Deactivate, Reactivate, DELETE actions
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffManagementScreen(
    onBackClick: () -> Unit,
    viewModel: StaffManagementViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)

    // Use the ViewModel's combined UI state
    val uiState by viewModel.uiState.collectAsState()
    val staffList by viewModel.staffList.collectAsState()
    val filteredStaffList by viewModel.filteredStaffList.collectAsState()
    val branches by viewModel.branches.collectAsState()
    val currentStaff by viewModel.currentStaff.collectAsState()

    // Filter states from ViewModel
    val searchQuery by viewModel.searchQuery.collectAsState()
    val showActiveOnly by viewModel.showActiveOnly.collectAsState()
    val selectedBranchFilter by viewModel.selectedBranchFilter.collectAsState()

    // Dialog states
    var showDeactivateDialog by remember { mutableStateOf(false) }
    var showReactivateDialog by remember { mutableStateOf(false) }
    var selectedStaff by remember { mutableStateOf<StaffEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    // Show error messages
    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Short)
            viewModel.clearError()
        }
    }

    // Show success messages
    LaunchedEffect(uiState.successMessage) {
        uiState.successMessage?.let {
            snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Short)
            viewModel.clearSuccessMessage()
        }
    }

    // Calculate counts for display
    val activeCount = staffList.count { it.isActive }
    val inactiveCount = staffList.count { !it.isActive }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.staff_management))
                        Text(
                            "${filteredStaffList.size} of ${staffList.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Show master owner indicator
                    if (uiState.isMasterOwner) {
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
                                    "Master",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppColors.gold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    IconButton(onClick = { viewModel.loadAllStaff() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (uiState.canManageStaff) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.openCreateDialog() },
                    icon = { Icon(Icons.Default.PersonAdd, null) },
                    text = { Text(stringResource(R.string.add_staff)) }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // ==================== FILTER CARD ====================
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Search
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.search)) },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(Icons.Default.Clear, "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Active Only Toggle + Branch Filter
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // ========== ACTIVE ONLY SWITCH ==========
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = showActiveOnly,
                                onCheckedChange = { viewModel.setShowActiveOnly(it) }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.active_only),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "✅ $activeCount  •  ❌ $inactiveCount",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        // ========================================

                        // Branch dropdown
                        if (branches.size > 1) {
                            BranchFilterChip(
                                branches = branches,
                                selectedBranchId = selectedBranchFilter,
                                onBranchSelected = { viewModel.setBranchFilter(it) }
                            )
                        }
                    }
                }
            }

            // Loading
            AnimatedVisibility(visible = uiState.isLoading, enter = fadeIn(), exit = fadeOut()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Empty state
            if (filteredStaffList.isEmpty() && !uiState.isLoading) {
                EmptyStaffState(
                    showActiveOnly = showActiveOnly,
                    inactiveCount = inactiveCount,
                    onShowAll = { viewModel.setShowActiveOnly(false) }
                )
            } else {
                // Staff list
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = filteredStaffList, key = { it.odidUserId }) { staff ->
                        StaffCardWithDelete(
                            staff = staff,
                            isCurrentUser = staff.odidUserId == currentStaff?.odidUserId,
                            isMasterOwner = viewModel.isStaffMasterOwner(staff),
                            canEdit = viewModel.canEditStaff(staff),
                            canDeactivate = viewModel.canDeactivateStaff(staff),
                            canDelete = viewModel.canDeleteStaff(staff),
                            isArabic = isArabic,
                            onEditClick = { viewModel.openEditDialog(staff) },
                            onDeactivateClick = {
                                selectedStaff = staff
                                showDeactivateDialog = true
                            },
                            onReactivateClick = {
                                selectedStaff = staff
                                showReactivateDialog = true
                            },
                            onDeleteClick = { viewModel.openDeleteDialog(staff) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }

    // ==================== DIALOGS ====================

    // Deactivate Dialog
    if (showDeactivateDialog && selectedStaff != null) {
        AlertDialog(
            onDismissRequest = {
                showDeactivateDialog = false
                selectedStaff = null
            },
            icon = { Icon(Icons.Default.PersonOff, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.deactivate_staff)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.deactivate_staff_confirm, selectedStaff!!.displayName)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (isArabic) "⚠️ سيتم تسجيل خروج المستخدم فوراً."
                        else "⚠️ This will immediately log out the user.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedStaff?.let { viewModel.deactivateStaff(it) }
                        showDeactivateDialog = false
                        selectedStaff = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.deactivate))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDeactivateDialog = false
                    selectedStaff = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Reactivate Dialog
    if (showReactivateDialog && selectedStaff != null) {
        AlertDialog(
            onDismissRequest = {
                showReactivateDialog = false
                selectedStaff = null
            },
            icon = { Icon(Icons.Default.PersonAdd, null, tint = AppColors.success) },
            title = { Text(stringResource(R.string.reactivate_staff)) },
            text = {
                Text(stringResource(R.string.reactivate_staff_confirm, selectedStaff!!.displayName))
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedStaff?.let { viewModel.reactivateStaff(it) }
                        showReactivateDialog = false
                        selectedStaff = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.success)
                ) {
                    Text(stringResource(R.string.reactivate))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showReactivateDialog = false
                    selectedStaff = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Delete Dialog
    if (uiState.showDeleteDialog && uiState.staffToDelete != null) {
        DeleteStaffDialog(
            staff = uiState.staffToDelete!!,
            isArabic = isArabic,
            onDismiss = { viewModel.closeDeleteDialog() },
            onConfirm = { viewModel.deleteStaff(uiState.staffToDelete!!) }
        )
    }
}

// ==================== DELETE DIALOG ====================

@Composable
private fun DeleteStaffDialog(
    staff: StaffEntity,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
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
                        "أنت على وشك حذف حساب ${staff.displayName} نهائياً."
                    else
                        "You are about to permanently delete ${staff.displayName}'s account."
                )
                Spacer(Modifier.height(12.dp))

                // Warning card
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

                Spacer(Modifier.height(12.dp))

                // Staff info
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Person,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = staff.displayName,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "@${staff.username} • ${staff.getUserRole()?.name ?: "USER"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.error)
            ) {
                Icon(Icons.Default.DeleteForever, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isArabic) "حذف نهائياً" else "Delete Permanently")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(if (isArabic) "إلغاء" else "Cancel")
            }
        }
    )
}

// ==================== COMPOSABLES ====================

@Composable
private fun BranchFilterChip(
    branches: List<BranchEntity>,
    selectedBranchId: String?,
    onBranchSelected: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val displayText = branches.find { it.branchId == selectedBranchId }?.name ?: stringResource(R.string.all)

    Box {
        FilterChip(
            selected = selectedBranchId != null,
            onClick = { expanded = true },
            label = { Text(displayText) },
            leadingIcon = { Icon(Icons.Default.Business, null, Modifier.size(18.dp)) },
            trailingIcon = {
                Icon(
                    if (expanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    null
                )
            }
        )

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.all)) },
                onClick = {
                    onBranchSelected(null)
                    expanded = false
                }
            )
            HorizontalDivider()
            branches.forEach { branch ->
                DropdownMenuItem(
                    text = { Text(branch.name) },
                    onClick = {
                        onBranchSelected(branch.branchId)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun EmptyStaffState(
    showActiveOnly: Boolean,
    inactiveCount: Int,
    onShowAll: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = if (showActiveOnly && inactiveCount > 0)
                    Icons.Default.FilterAlt else Icons.Default.People,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (showActiveOnly && inactiveCount > 0)
                    "No active staff found.\nTurn off filter to see $inactiveCount inactive."
                else stringResource(R.string.no_staff_found),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (showActiveOnly && inactiveCount > 0) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onShowAll) {
                    Icon(Icons.Default.Visibility, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.show_all))
                }
            }
        }
    }
}

@Composable
private fun StaffCardWithDelete(
    staff: StaffEntity,
    isCurrentUser: Boolean,
    isMasterOwner: Boolean,
    canEdit: Boolean,
    canDeactivate: Boolean,
    canDelete: Boolean,
    isArabic: Boolean,
    onEditClick: () -> Unit,
    onDeactivateClick: () -> Unit,
    onReactivateClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val role = staff.getUserRole() ?: UserRole.USER
    val isActive = staff.isActive

    val roleColor = when (role) {
        UserRole.OWNER -> AppColors.gold
        UserRole.ADMIN -> AppColors.info
        UserRole.USER -> AppColors.success
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                !isActive -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                isCurrentUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                isMasterOwner -> AppColors.gold.copy(alpha = 0.1f)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(if (isActive) 2.dp else 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) roleColor.copy(alpha = 0.2f)
                            else AppColors.textSecondary.copy(alpha = 0.2f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = staff.displayName.firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) roleColor else AppColors.textSecondary
                    )

                    // Master owner star
                    if (isMasterOwner) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(AppColors.gold),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Star,
                                null,
                                modifier = Modifier.size(10.dp),
                                tint = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = staff.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isActive) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                        if (isCurrentUser) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "(${stringResource(R.string.you)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isMasterOwner) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = AppColors.gold.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    if (isArabic) "رئيسي" else "Master",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppColors.gold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Text(
                        "@${staff.username}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Role badge
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = roleColor.copy(alpha = 0.2f)
                        ) {
                            Text(
                                role.name,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = roleColor,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Branch
                        staff.branchName?.let { branchName ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Business,
                                    null,
                                    Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    branchName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // INACTIVE badge
                        if (!isActive) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    stringResource(R.string.inactive),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Action buttons
            if (canEdit || canDeactivate || canDelete) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (canEdit) {
                        TextButton(onClick = onEditClick) {
                            Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.edit))
                        }
                    }

                    if (canDeactivate) {
                        if (isActive) {
                            TextButton(
                                onClick = onDeactivateClick,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Icon(Icons.Default.PersonOff, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.deactivate))
                            }
                        } else {
                            TextButton(
                                onClick = onReactivateClick,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = AppColors.success
                                )
                            ) {
                                Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.reactivate))
                            }
                        }
                    }

                    // DELETE button
                    if (canDelete) {
                        TextButton(
                            onClick = onDeleteClick,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = AppColors.error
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
    }
}
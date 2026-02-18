package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.AuthViewModel
import com.darmasr.charity.ui.viewmodels.StaffManagementViewModel
import com.darmasr.charity.util.LocaleHelper
import com.darmasr.charity.ui.theme.AppColors

/**
 * Staff List Screen - Role-based access:
 *
 * OWNER: Full access (add, edit, delete/deactivate)
 * ADMIN: Limited access (add, edit ONLY - NO delete)
 * USER: Should not reach this screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffListScreen(
    navController: NavHostController,
    viewModel: StaffManagementViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val uiState by viewModel.uiState.collectAsState()
    val staffList by viewModel.staffList.collectAsState()
    val currentStaff by authViewModel.currentStaff.collectAsState()

    var showDeactivateDialog by remember { mutableStateOf<StaffEntity?>(null) }

    // Get current user role
    val currentUserRole = currentStaff?.getUserRole()
    val isOwner = currentUserRole == UserRole.OWNER
    val isAdmin = currentUserRole == UserRole.ADMIN

    // Permission: Who can do what
    // Owner: Can add, edit all (except other owners), delete
    // Admin: Can add, edit non-owners only, cannot delete
    // User: View only
    val canAdd = isOwner || isAdmin
    val canDelete = isOwner  // Only Owner can delete

    // Load staff on first composition
    LaunchedEffect(Unit) {
        viewModel.loadAllStaff()
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Scaffold(
            topBar = {
                AppTopBar(
                    title = if (isArabic) "إدارة المستخدمين" else "Manage Staff",
                    showBack = true,
                    onBackClick = { navController.popBackStack() }
                )
            },
            floatingActionButton = {
                // Owner and Admin can add staff
                if (canAdd) {
                    ExtendedFloatingActionButton(
                        onClick = { navController.navigate(Destination.CREATE_STAFF_SCREEN) },
                        icon = {
                            Icon(Icons.Default.PersonAdd, contentDescription = null)
                        },
                        text = {
                            Text(if (isArabic) "إضافة مستخدم" else "Add Staff")
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    )
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when {
                    uiState.isLoading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    staffList.isEmpty() -> {
                        EmptyStaffState(isArabic = isArabic)
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Stats Card
                            item {
                                StaffStatsCard(
                                    totalStaff = staffList.size,
                                    owners = staffList.count { it.getUserRole() == UserRole.OWNER },
                                    admins = staffList.count { it.getUserRole() == UserRole.ADMIN },
                                    users = staffList.count { it.getUserRole() == UserRole.USER },
                                    isArabic = isArabic
                                )
                            }

                            // Admin Info Banner (show for admin only)
                            if (isAdmin) {
                                item {
                                    AdminInfoBanner(isArabic = isArabic)
                                }
                            }

                            items(staffList, key = { it.odidUserId }) { staff ->
                                StaffCard(
                                    modifier = Modifier.animateItem(),
                                    staff = staff,
                                    isArabic = isArabic,
                                    canDelete = canDelete,
                                    currentUserRole = currentUserRole,
                                    currentUserId = currentStaff?.odidUserId,
                                    onEdit = {
                                        val staffRole = staff.getUserRole()
                                        val isTargetOwner = staffRole == UserRole.OWNER

                                        // Owner can edit anyone except other owners
                                        // Admin can edit anyone except owners
                                        val canEdit = when (currentUserRole) {
                                            UserRole.OWNER -> {
                                                // Can edit self (even if owner) or non-owners
                                                currentStaff?.odidUserId == staff.odidUserId || !isTargetOwner
                                            }
                                            UserRole.ADMIN -> {
                                                // Can only edit non-owners
                                                !isTargetOwner
                                            }
                                            else -> false
                                        }

                                        if (canEdit) {
                                            navController.navigate(Destination.editStaff(staff.odidUserId))
                                        }
                                    },
                                    onDeactivate = {
                                        // Only Owner can deactivate, and cannot deactivate other Owners
                                        if (canDelete && staff.getUserRole() != UserRole.OWNER) {
                                            showDeactivateDialog = staff
                                        }
                                    }
                                )
                            }

                            // Bottom spacing for FAB
                            item {
                                Spacer(modifier = Modifier.height(80.dp))
                            }
                        }
                    }
                }

                // Error Snackbar
                uiState.error?.let { error ->
                    Snackbar(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp)
                    ) {
                        Text(error)
                    }
                }
            }
        }

        // Deactivate Confirmation Dialog (Owner only)
        showDeactivateDialog?.let { staff ->
            AlertDialog(
                onDismissRequest = { showDeactivateDialog = null },
                icon = {
                    Icon(
                        imageVector = Icons.Default.PersonOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = {
                    Text(
                        text = if (isArabic) "تعطيل المستخدم" else "Deactivate Staff",
                        textAlign = TextAlign.Center
                    )
                },
                text = {
                    Text(
                        text = if (isArabic)
                            "هل أنت متأكد من تعطيل حساب ${staff.displayName}؟"
                        else
                            "Are you sure you want to deactivate ${staff.displayName}'s account?",
                        textAlign = TextAlign.Center
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.toggleStaffActive(staff)
                            showDeactivateDialog = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text(if (isArabic) "تعطيل" else "Deactivate")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeactivateDialog = null }) {
                        Text(if (isArabic) "إلغاء" else "Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun AdminInfoBanner(isArabic: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = AppColors.infoBg
        )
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
                tint = AppColors.infoDark,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isArabic)
                    "يمكنك إضافة وتعديل المستخدمين. لا يمكنك تعديل أو حذف المالك."
                else
                    "You can add and edit users. You cannot edit or delete Owners.",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.infoDark
            )
        }
    }
}

@Composable
private fun StaffStatsCard(
    totalStaff: Int,
    owners: Int,
    admins: Int,
    users: Int,
    isArabic: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = if (isArabic) "إجمالي المستخدمين: $totalStaff" else "Total Staff: $totalStaff",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatItem(
                    count = owners,
                    label = if (isArabic) "مالكين" else "Owners",
                    color = AppColors.accent
                )
                StatItem(
                    count = admins,
                    label = if (isArabic) "مديرين" else "Admins",
                    color = AppColors.info
                )
                StatItem(
                    count = users,
                    label = if (isArabic) "مستخدمين" else "Users",
                    color = AppColors.success
                )
            }
        }
    }
}

@Composable
private fun StatItem(
    count: Int,
    label: String,
    color: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = count.toString(),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun StaffCard(
    modifier: Modifier = Modifier,
    staff: StaffEntity,
    isArabic: Boolean,
    canDelete: Boolean,
    currentUserRole: UserRole?,
    currentUserId: String?,
    onEdit: () -> Unit,
    onDeactivate: () -> Unit
) {
    val staffRole = staff.getUserRole()
    val isOwner = currentUserRole == UserRole.OWNER
    val isAdmin = currentUserRole == UserRole.ADMIN
    val isTargetOwner = staffRole == UserRole.OWNER

    // Determine if delete button should show:
    // 1. Current user must be Owner (canDelete = true)
    // 2. Cannot delete other Owners
    val showDeleteButton = canDelete && !isTargetOwner

    // Determine if edit button should show:
    // Owner: Can edit anyone except OTHER owners (can edit self)
    // Admin: Can edit anyone except owners
    // User: Cannot edit
    val showEditButton = when (currentUserRole) {
        UserRole.OWNER -> {
            // Can edit self or non-owners
            currentUserId == staff.odidUserId || !isTargetOwner
        }
        UserRole.ADMIN -> {
            // Can edit non-owners only
            !isTargetOwner
        }
        else -> false
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (showEditButton) Modifier.clickable(onClick = onEdit)
                    else Modifier
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        when (staffRole) {
                            UserRole.OWNER -> AppColors.accent
                            UserRole.ADMIN -> AppColors.info
                            UserRole.USER -> AppColors.success
                            null -> AppColors.success
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = staff.displayName.take(1).uppercase(),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = staff.getLocalizedName(isArabic),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = "@${staff.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Role Badge
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = when (staffRole) {
                            UserRole.OWNER -> AppColors.accent
                            UserRole.ADMIN -> AppColors.info
                            UserRole.USER -> AppColors.success
                            null -> AppColors.success
                        }
                    ) {
                        Text(
                            text = when (staffRole) {
                                UserRole.OWNER -> if (isArabic) "مالك" else "Owner"
                                UserRole.ADMIN -> if (isArabic) "مدير" else "Admin"
                                UserRole.USER -> if (isArabic) "مستخدم" else "User"
                                null -> if (isArabic) "مستخدم" else "User"
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Branch Badge
                    staff.branchName?.let { branch ->
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = branch,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Inactive Badge
                    if (!staff.isActive) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = AppColors.errorBg
                        ) {
                            Text(
                                text = if (isArabic) "معطل" else "Inactive",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                color = AppColors.errorBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Actions
            // Delete button - Only for Owner, and cannot delete other Owners
            if (showDeleteButton) {
                IconButton(onClick = onDeactivate) {
                    Icon(
                        imageVector = Icons.Default.PersonOff,
                        contentDescription = if (isArabic) "تعطيل" else "Deactivate",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            // Edit button - Owner/Admin can edit (with restrictions)
            if (showEditButton) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (isArabic) "تعديل" else "Edit",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            } else if (!showEditButton && (currentUserRole == UserRole.USER ||
                        (currentUserRole == UserRole.ADMIN && isTargetOwner))) {
                // Show lock icon when:
                // - User role (can't edit anyone)
                // - Admin viewing an Owner card (can't edit owners)
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = if (isArabic) "للقراءة فقط" else "Read only",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyStaffState(isArabic: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.PeopleOutline,
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = if (isArabic) "لا يوجد مستخدمين" else "No Staff Members",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = if (isArabic)
                "اضغط على زر الإضافة لإنشاء مستخدم جديد"
            else
                "Tap the add button to create a new staff member",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.BranchManagementViewModel
import com.darmasr.charity.util.LocaleHelper
import kotlinx.coroutines.launch

/**
 * Branch List Screen - View and manage all branches (Owner only)
 *
 * UPDATED: Added delete button and confirmation dialog
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BranchListScreen(
    navController: NavHostController,
    viewModel: BranchManagementViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val scope = rememberCoroutineScope()

    val uiState by viewModel.uiState.collectAsState()
    val showDeleteDialog by viewModel.showDeleteDialog.collectAsState()
    val deleteInProgress by viewModel.deleteInProgress.collectAsState()

    var showDeactivateDialog by remember { mutableStateOf<BranchEntity?>(null) }
    var deleteErrorMessage by remember { mutableStateOf<String?>(null) }

    // Load branches on first composition
    LaunchedEffect(Unit) {
        viewModel.loadAllBranches()
    }

    // Handle success
    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            // Show success briefly then clear
            kotlinx.coroutines.delay(2000)
            viewModel.clearSuccess()
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Scaffold(
            topBar = {
                AppTopBar(
                    title = if (isArabic) "إدارة الفروع" else "Manage Branches",
                    showBack = true,
                    onBackClick = { navController.popBackStack() }
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { navController.navigate(Destination.CREATE_BRANCH_SCREEN) },
                    icon = {
                        Icon(Icons.Default.AddBusiness, contentDescription = null)
                    },
                    text = {
                        Text(if (isArabic) "إضافة فرع" else "Add Branch")
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            },
            snackbarHost = {
                // Success message
                if (uiState.isSuccess && uiState.successMessage != null) {
                    Snackbar(
                        modifier = Modifier.padding(16.dp),
                        containerColor = Color(0xFF4CAF50)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(uiState.successMessage!!, color = Color.White)
                        }
                    }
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

                    uiState.branchList.isEmpty() -> {
                        EmptyBranchState(isArabic = isArabic)
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Stats Card
                            item {
                                BranchStatsCard(
                                    totalBranches = uiState.branchList.size,
                                    totalCodeRange = uiState.branchList.sumOf { it.codeRangeEnd - it.codeRangeStart + 1 },
                                    isArabic = isArabic
                                )
                            }

                            items(uiState.branchList, key = { it.branchId }) { branch ->
                                BranchCard(
                                    modifier = Modifier.animateItem(),
                                    branch = branch,
                                    isArabic = isArabic,
                                    onEdit = {
                                        navController.navigate(Destination.editBranch(branch.branchId))
                                    },
                                    onDeactivate = {
                                        showDeactivateDialog = branch
                                    },
                                    onDelete = {
                                        // Check if can delete before showing dialog
                                        scope.launch {
                                            val error = viewModel.canDeleteBranch(branch.branchId)
                                            if (error != null) {
                                                deleteErrorMessage = error
                                            } else {
                                                viewModel.openDeleteDialog(branch)
                                            }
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
                            .padding(16.dp),
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(error, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }

                // Delete error message
                deleteErrorMessage?.let { error ->
                    Snackbar(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        action = {
                            TextButton(onClick = { deleteErrorMessage = null }) {
                                Text(if (isArabic) "حسناً" else "OK")
                            }
                        }
                    ) {
                        Text(error, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        // ==================== DEACTIVATE DIALOG ====================
        showDeactivateDialog?.let { branch ->
            AlertDialog(
                onDismissRequest = { showDeactivateDialog = null },
                icon = {
                    Icon(
                        imageVector = Icons.Default.DomainDisabled,
                        contentDescription = null,
                        tint = Color(0xFFFF9800),
                        modifier = Modifier.size(48.dp)
                    )
                },
                title = {
                    Text(
                        text = if (isArabic) "تعطيل الفرع" else "Deactivate Branch",
                        textAlign = TextAlign.Center
                    )
                },
                text = {
                    Text(
                        text = if (isArabic)
                            "هل أنت متأكد من تعطيل فرع ${branch.name}؟\nلن يتمكن المستخدمون من العمل في هذا الفرع."
                        else
                            "Are you sure you want to deactivate ${branch.name}?\nUsers will not be able to work in this branch.",
                        textAlign = TextAlign.Center
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deactivateBranch(branch.branchId)
                            showDeactivateDialog = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF9800)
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

        // ==================== DELETE CONFIRMATION DIALOG ====================
        showDeleteDialog?.let { branch ->
            DeleteBranchDialog(
                branch = branch,
                isArabic = isArabic,
                isDeleting = deleteInProgress,
                onConfirm = {
                    viewModel.hardDeleteBranch(branch.branchId)
                },
                onDismiss = {
                    viewModel.closeDeleteDialog()
                }
            )
        }
    }
}

/**
 * Delete Branch Confirmation Dialog
 */
@Composable
fun DeleteBranchDialog(
    branch: BranchEntity,
    isArabic: Boolean,
    isDeleting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        icon = {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xFFFFEBEE)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = Color(0xFFD32F2F),
                    modifier = Modifier.size(36.dp)
                )
            }
        },
        title = {
            Text(
                text = if (isArabic) "⚠️ حذف الفرع نهائياً" else "⚠️ Permanently Delete Branch",
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = Color(0xFFD32F2F)
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Warning Card
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFFFEBEE)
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
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color(0xFFD32F2F),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isArabic)
                                "هذا الإجراء لا يمكن التراجع عنه!"
                            else
                                "This action cannot be undone!",
                            color = Color(0xFFD32F2F),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Branch Info
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Business,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = branch.getLocalizedName(isArabic),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isArabic) "البادئة: ${branch.prefix}" else "Prefix: ${branch.prefix}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isArabic)
                                "نطاق الأكواد: ${branch.codeRangeStart} - ${branch.codeRangeEnd}"
                            else
                                "Code Range: ${branch.codeRangeStart} - ${branch.codeRangeEnd}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Consequences
                Text(
                    text = if (isArabic) "سيتم حذف:" else "Will be deleted:",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isArabic)
                        "• بيانات الفرع من قاعدة البيانات\n• بيانات الفرع من Firebase"
                    else
                        "• Branch data from local database\n• Branch data from Firebase",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isDeleting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFD32F2F)
                )
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isArabic) "جاري الحذف..." else "Deleting...")
                } else {
                    Icon(
                        Icons.Default.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isArabic) "حذف نهائياً" else "Delete Permanently")
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isDeleting
            ) {
                Text(if (isArabic) "إلغاء" else "Cancel")
            }
        }
    )
}

@Composable
private fun BranchStatsCard(
    totalBranches: Int,
    totalCodeRange: Int,
    isArabic: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Business,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = totalBranches.toString(),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (isArabic) "فروع" else "Branches",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
            }

            VerticalDivider(
                modifier = Modifier.height(80.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Numbers,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = totalCodeRange.toString(),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (isArabic) "إجمالي الأكواد" else "Total Codes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun BranchCard(
    modifier: Modifier = Modifier,
    branch: BranchEntity,
    isArabic: Boolean,
    onEdit: () -> Unit,
    onDeactivate: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onEdit)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Branch Icon
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = branch.getLocalizedName(isArabic),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    // Prefix badge
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = branch.prefix,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                branch.getLocalizedAddress(isArabic)?.let { address ->
                    Text(
                        text = address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Code Range Badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tag,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic)
                                "الأكواد: ${branch.codeRangeStart} - ${branch.codeRangeEnd}"
                            else
                                "Codes: ${branch.codeRangeStart} - ${branch.codeRangeEnd}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                // Capacity info
                Text(
                    text = if (isArabic)
                        "${branch.codeRangeEnd - branch.codeRangeStart + 1} كود متاح"
                    else
                        "${branch.codeRangeEnd - branch.codeRangeStart + 1} codes available",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // Actions
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Edit button
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (isArabic) "تعديل" else "Edit",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                // Deactivate button
                IconButton(onClick = onDeactivate) {
                    Icon(
                        imageVector = Icons.Default.DomainDisabled,
                        contentDescription = if (isArabic) "تعطيل" else "Deactivate",
                        tint = Color(0xFFFF9800)
                    )
                }

                // Delete button
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = if (isArabic) "حذف" else "Delete",
                        tint = Color(0xFFD32F2F)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyBranchState(isArabic: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Business,
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = if (isArabic) "لا توجد فروع" else "No Branches",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = if (isArabic)
                "اضغط على زر الإضافة لإنشاء فرع جديد"
            else
                "Tap the add button to create a new branch",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.darmasr.charity.R
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.ui.custom_compose.ErrorDialog
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.AuthViewModel
import com.darmasr.charity.ui.viewmodels.GroupListViewModel
import com.darmasr.charity.util.LocaleHelper
import kotlinx.coroutines.launch
import com.darmasr.charity.ui.theme.AppColors

/**
 * GroupListScreen v3
 *
 * Adds search, branch filtering, and role-based access:
 * - Owner: sees all groups + search bar + branch filter chips
 * - Admin: sees only their branch's groups + search bar (no filter chips)
 *
 * Keeps all v2 optimizations (Flow-based, initial sync once, auto-update).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupListScreen(
    navController: NavHostController,
    viewModel: GroupListViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)

    val groups by viewModel.groups.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val error by viewModel.error.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()

    // Search & filter state
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedBranch by viewModel.selectedBranchFilter.collectAsState()
    val branches by viewModel.branches.collectAsState()
    val canSwitchBranch by viewModel.canSwitchBranch.collectAsState()

    val hasActiveFilters = searchQuery.isNotBlank() || selectedBranch != null

    var showDeleteDialog by remember { mutableStateOf(false) }
    var groupToDelete by remember { mutableStateOf<GroupEntity?>(null) }

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.onScreenVisible()
    }

    LaunchedEffect(syncStatus) {
        syncStatus?.let { status ->
            snackbarHostState.showSnackbar(status)
            viewModel.clearSyncStatus()
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.groups),
                showBack = true,
                onBackClick = { navController.navigateUp() },
                actions = {
                    IconButton(
                        onClick = { viewModel.performFullSync() },
                        enabled = !isLoading && !isSyncing
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            Icon(Icons.Default.CloudSync, stringResource(R.string.full_sync))
                        }
                    }
                    IconButton(
                        onClick = { viewModel.refreshGroups() },
                        enabled = !isSyncing && !isLoading
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            Icon(Icons.Default.Refresh, stringResource(R.string.refresh))
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { navController.navigate(Destination.CREATE_GROUP_SCREEN) }
            ) {
                Icon(Icons.Default.Add, stringResource(R.string.create_group))
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // ==================== SEARCH BAR ====================
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.updateSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = {
                    Text(if (isArabic) "بحث في المجموعات..." else "Search groups...")
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            // ==================== BRANCH FILTER CHIPS (Owner only) ====================
            if (canSwitchBranch && branches.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedBranch == null,
                            onClick = { viewModel.setBranchFilter(null) },
                            label = { Text(if (isArabic) "الكل" else "All") }
                        )
                    }
                    items(branches) { branch ->
                        FilterChip(
                            selected = selectedBranch == branch.branchId,
                            onClick = { viewModel.setBranchFilter(branch.branchId) },
                            label = {
                                Text(
                                    if (isArabic) branch.nameAr ?: branch.name else branch.name,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }

            // ==================== SYNC PROGRESS ====================
            if (isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // ==================== CONTENT ====================
            when {
                isLoading && groups.isEmpty() && !hasActiveFilters -> {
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
                                stringResource(R.string.syncing_with_sheets),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.textSecondary
                            )
                        }
                    }
                }

                groups.isEmpty() && !isLoading && hasActiveFilters -> {
                    // No groups matching search/filter
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.SearchOff,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = AppColors.textSecondary
                            )
                            Text(
                                if (isArabic) "لا توجد مجموعات مطابقة" else "No groups matching filters",
                                fontSize = 18.sp,
                                color = AppColors.textSecondary
                            )
                            OutlinedButton(onClick = { viewModel.clearFilters() }) {
                                Icon(
                                    Icons.Default.FilterListOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isArabic) "مسح الفلاتر" else "Clear filters")
                            }
                        }
                    }
                }

                groups.isEmpty() && !isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                Icons.Default.Groups,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = AppColors.textSecondary
                            )
                            Text(
                                stringResource(R.string.no_groups_found),
                                fontSize = 18.sp,
                                color = AppColors.textSecondary
                            )
                            Text(
                                stringResource(R.string.groups_will_sync),
                                fontSize = 14.sp,
                                color = AppColors.textSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.performFullSync() },
                                    enabled = !isSyncing
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.CloudSync,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.sync_from_sheets))
                                }
                                Button(onClick = { navController.navigate(Destination.CREATE_GROUP_SCREEN) }) {
                                    Text(stringResource(R.string.create_group))
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(items = groups, key = { it.groupId }) { group ->
                            GroupCard(
                                modifier = Modifier.animateItem(),
                                group = group,
                                onClick = {
                                    navController.navigate(
                                        Destination.GROUP_MANAGEMENT_SCREEN.replace(
                                            "{groupId}",
                                            group.groupId.toString()
                                        )
                                    )
                                },
                                onDelete = {
                                    groupToDelete = group
                                    showDeleteDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog && groupToDelete != null) {
        AlertDialog(
            onDismissRequest = {
                showDeleteDialog = false
                groupToDelete = null
            },
            icon = {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = AppColors.errorBright
                )
            },
            title = { Text(stringResource(R.string.delete_group)) },
            text = {
                Column {
                    Text(stringResource(R.string.delete_group_confirm, groupToDelete?.name ?: ""))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.delete_group_warning),
                        fontSize = 14.sp,
                        color = AppColors.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        groupToDelete?.let { group ->
                            viewModel.deleteGroup(group.groupId)
                        }
                        showDeleteDialog = false
                        groupToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.errorBright)
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        groupToDelete = null
                    }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    error?.let { errorMsg ->
        ErrorDialog(
            title = stringResource(R.string.error),
            message = errorMsg
        ) {
            viewModel.clearError()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupCard(
    modifier: Modifier = Modifier,
    group: GroupEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Groups,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    group.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    stringResource(R.string.id_label, group.groupId),
                    fontSize = 12.sp,
                    color = AppColors.textSecondary
                )
                Text(
                    stringResource(R.string.total_meals_count, group.totalMeals),
                    fontSize = 14.sp,
                    color = AppColors.textSecondary
                )
            }

            IconButton(onClick = { onDelete() }) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.delete_group),
                    tint = AppColors.errorBright
                )
            }

            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = AppColors.textSecondary
            )
        }
    }
}

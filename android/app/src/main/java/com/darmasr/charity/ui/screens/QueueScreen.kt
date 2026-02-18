package com.darmasr.charity.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.darmasr.charity.ui.components.AppTopBar
import com.darmasr.charity.ui.components.GuestServeDialog
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.*
import androidx.compose.ui.text.TextStyle
import com.darmasr.charity.ui.theme.AnimatedCounter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.darmasr.charity.R
import com.darmasr.charity.data.repository.GuestStats
import com.darmasr.charity.data.repository.RepeatGuestInfo
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.GuestEntity
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.model.QueueStats
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.model.count
import com.darmasr.charity.model.loginTime
import com.darmasr.charity.model.name
import com.darmasr.charity.model.odooId
import com.darmasr.charity.model.servedAtTime
import com.darmasr.charity.ui.custom_compose.ConsumptionType
import com.darmasr.charity.ui.custom_compose.DialogMode
import com.darmasr.charity.ui.custom_compose.LoadingDialog
import com.darmasr.charity.ui.custom_compose.UnifiedUserActionDialog
import com.darmasr.charity.ui.viewmodels.*
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalContext
import com.darmasr.charity.ui.theme.AppColors
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    onNavigateBack: () -> Unit,
    viewModel: QueueViewModel = hiltViewModel(),
    guestViewModel: GuestViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val context = LocalContext.current

    // Queue states
    val uiState by viewModel.uiState.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    val waitingQueue by viewModel.waitingQueue.collectAsState()
    val servedList by viewModel.servedList.collectAsState()
    val absentList by viewModel.absentList.collectAsState()
    val queueStats by viewModel.queueStats.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    // Dialog states
    val showUnifiedDialog by viewModel.showUnifiedDialog.collectAsState()
    val showAbsentConfirmation by viewModel.showAbsentConfirmation.collectAsState()
    val showManualEntryDialog by viewModel.showManualEntryDialog.collectAsState()

    // Auth states
    val currentStaff by authViewModel.currentStaff.collectAsState()
    val isOwner = currentStaff?.getUserRole() == UserRole.OWNER

    // Guest states
    val showGuestDialog by guestViewModel.showGuestDialog.collectAsState()
    val guestUiState by guestViewModel.uiState.collectAsState()
    val repeatGuestInfo by guestViewModel.repeatGuestInfo.collectAsState()
    val isGuestLoading by guestViewModel.isLoading.collectAsState()
    val guestStats by guestViewModel.guestStats.collectAsState()
    val todayGuests by guestViewModel.todayGuests.collectAsState()
    val phoneHistory by guestViewModel.phoneHistory.collectAsState()
    val showPhoneHistoryDialog by guestViewModel.showPhoneHistoryDialog.collectAsState()
    val currentPhoneNumber by guestViewModel.currentPhoneNumber.collectAsState()

    // Snackbar
    val snackbarHostState = remember { SnackbarHostState() }

    // String resources for messages
    val serveSuccessStr = stringResource(R.string.serve_success)
    val mealsStr = stringResource(R.string.meals)
    val absentSuccessStr = stringResource(R.string.absent_success)
    val returnSuccessStr = stringResource(R.string.return_success)
    val guestServedStr = stringResource(R.string.guest_served_success)

    // QR Scanner
    val qrScannerLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        when (result) {
            is QRResult.QRSuccess -> {
                val scannedValue = result.content.rawValue ?: ""
                viewModel.processServeInput(scannedValue)
            }
            is QRResult.QRError -> {}
            QRResult.QRMissingPermission -> {}
            QRResult.QRUserCanceled -> {}
        }
    }

    // Handle UI state changes
    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is QueueUiState.ServeSuccess -> {
                snackbarHostState.showSnackbar(
                    "$serveSuccessStr\n${state.userName} - ${state.mealCount} $mealsStr"
                )
                viewModel.resetState()
            }
            is QueueUiState.AbsentSuccess -> {
                snackbarHostState.showSnackbar("${state.userName} - $absentSuccessStr")
                viewModel.resetState()
            }
            is QueueUiState.ReturnSuccess -> {
                snackbarHostState.showSnackbar("${state.userName} - $returnSuccessStr")
                viewModel.resetState()
            }
            is QueueUiState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.resetState()
            }
            else -> {}
        }
    }

    // Handle Guest UI state changes
    LaunchedEffect(guestUiState) {
        when (val state = guestUiState) {
            is GuestUiState.GuestServed -> {
                snackbarHostState.showSnackbar(
                    "$guestServedStr\n${state.name} - ${state.mealCount} $mealsStr"
                )
                guestViewModel.resetState()
                guestViewModel.refreshData()
            }
            is GuestUiState.GuestPromoted -> {
                snackbarHostState.showSnackbar(
                    "✅ تمت ترقية ${state.name} لمستفيد — الكود: ${state.fullCode}"
                )
                guestViewModel.resetState()
                guestViewModel.refreshData()
            }
            is GuestUiState.SyncComplete -> {
                snackbarHostState.showSnackbar(
                    "✅ تم مزامنة ${state.count} ضيف"
                )
                guestViewModel.resetState()
            }
            is GuestUiState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                guestViewModel.resetState()
            }
            else -> {}
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.queue),
                showBack = true,
                onBackClick = onNavigateBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { guestViewModel.showGuestDialog() },
                containerColor = AppColors.warning
            ) {
                Icon(
                    Icons.Default.PersonAdd,
                    contentDescription = stringResource(R.string.add_guest),
                    tint = Color.White
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Stats Header (with guest count)
            QueueStatsHeaderWithGuests(queueStats, guestStats.totalGuests, guestStats.totalMeals)

            // Serve Actions (QR + Manual)
            ServeActionsRow(
                onScanQR = { qrScannerLauncher.launch(null) },
                onManualEntry = { viewModel.showManualEntry() }
            )

            // Tabs - Show GUESTS tab only for Owner
            QueueTabs(
                selectedTab = selectedTab,
                stats = queueStats,
                guestCount = guestStats.totalGuests,
                isOwner = isOwner,
                onTabSelected = { viewModel.selectTab(it) }
            )

            // Content based on selected tab
            Box(modifier = Modifier.fillMaxSize()) {
                when (selectedTab) {
                    QueueTab.WAITING -> {
                        WaitingTabContent(
                            waitingQueue = waitingQueue,
                            onViewInfo = { viewModel.viewQueueItemInfo(it) },
                            onMarkAbsent = { viewModel.requestMarkAbsent(it) }
                        )
                    }
                    QueueTab.SERVED -> {
                        ServedTabContent(servedList = servedList)
                    }
                    QueueTab.ABSENT -> {
                        AbsentTabContent(
                            absentList = absentList,
                            onReturnToQueue = { viewModel.returnToQueue(it) },
                            onViewInfo = { viewModel.viewQueueItemInfo(it) }
                        )
                    }
                    QueueTab.GUESTS -> {
                        if (isOwner) {
                            GuestsTabContent(
                                guests = todayGuests,
                                onViewPhoneHistory = { phone ->
                                    guestViewModel.viewPhoneHistory(phone)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Loading Dialog
    if (isLoading || isGuestLoading) {
        LoadingDialog()
    }

    // Manual Entry Dialog
    if (showManualEntryDialog) {
        QueueManualEntryDialog(
            onDismiss = { viewModel.hideManualEntry() },
            onConfirm = { value, searchType ->
                viewModel.processServeInput(value, searchType)
            }
        )
    }

    // Unified User Action Dialog (handles both group and non-group)
    showUnifiedDialog?.let { state ->
        UnifiedUserActionDialog(
            user = state.user,
            mode = DialogMode.Queue(queueEntity = state.queueEntity),
            groupData = state.groupData,
            onConfirm = { viewModel.confirmServe() },
            onGroupConfirm = { selection ->
                viewModel.confirmGroupConsumption(
                    memberId = selection.memberId,
                    quantity = selection.quantity,
                    consumptionType = when (selection.type) {
                        ConsumptionType.OWN_MEALS -> GroupConsumptionType.OWN_MEALS
                        ConsumptionType.ALL_GROUP -> GroupConsumptionType.ALL_GROUP
                        ConsumptionType.CUSTOM_AMOUNT -> GroupConsumptionType.CUSTOM_AMOUNT
                        ConsumptionType.SELECT_MEMBERS -> GroupConsumptionType.SELECT_MEMBERS
                    },
                    selectedMemberIds = selection.selectedMemberIds
                )
            },
            onDismiss = { viewModel.cancelUnifiedDialog() }
        )
    }

    // Absent Confirmation Dialog
    showAbsentConfirmation?.let { queueEntity ->
        AbsentConfirmationDialog(
            user = queueEntity,
            onConfirm = { viewModel.confirmMarkAbsent() },
            onDismiss = { viewModel.cancelAbsentConfirmation() }
        )
    }

    // Guest Dialog
    if (showGuestDialog) {
        GuestServeDialog(
            repeatGuestInfo = repeatGuestInfo,
            onPhoneChanged = { guestViewModel.checkRepeatGuest(it) },
            onDismiss = { guestViewModel.hideGuestDialog() },
            onConfirm = { name, mealCount, phone ->
                guestViewModel.quickServeGuest(name, mealCount, phone)
            },
            onPromote = { phone, name, mealCount ->
                guestViewModel.hideGuestDialog()
                guestViewModel.promoteGuest(phone, name, mealCount)
            }
        )
    }

    // Phone History Dialog
    if (showPhoneHistoryDialog && phoneHistory.isNotEmpty()) {
        PhoneHistoryDialog(
            phoneNumber = currentPhoneNumber ?: "",
            history = phoneHistory,
            onDismiss = { guestViewModel.hidePhoneHistoryDialog() }
        )
    }
}

// ==================== STATS HEADER WITH GUESTS ====================

@Composable
fun QueueStatsHeaderWithGuests(stats: QueueStats, guestCount: Int, guestMeals: Int) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatItem(
                    label = stringResource(R.string.stat_waiting),
                    value = stats.totalWaiting.toString(),
                    color = MaterialTheme.colorScheme.primary
                )
                StatItem(
                    label = stringResource(R.string.stat_served),
                    value = stats.totalServed.toString(),
                    color = AppColors.success
                )
                StatItem(
                    label = stringResource(R.string.stat_absent),
                    value = stats.totalAbsent.toString(),
                    color = AppColors.warning
                )
            }

            // Guest stats row
            if (guestCount > 0) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.PersonAdd,
                        contentDescription = null,
                        tint = AppColors.warning,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.guests_today_count, guestCount, guestMeals),
                        fontSize = 12.sp,
                        color = AppColors.warning,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

// Sprint G2: GuestServeDialog moved to ui.components.GuestServeDialog
// (removed local duplicate — now using shared version with onPromote support)

@Composable
fun ServeActionsRow(
    onScanQR: () -> Unit,
    onManualEntry: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onScanQR,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.success
                )
            ) {
                Icon(
                    Icons.Default.QrCodeScanner,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.scan_qr_serve))
            }

            OutlinedButton(
                onClick = onManualEntry,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.manual_entry))
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
}

// ==================== MANUAL ENTRY DIALOG ====================

@Composable
fun QueueManualEntryDialog(
    onDismiss: () -> Unit,
    onConfirm: (value: String, searchType: SearchType) -> Unit
) {
    var inputValue by remember { mutableStateOf("") }
    var searchType by remember { mutableStateOf(SearchType.CODE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = AppColors.success,
                modifier = Modifier.size(48.dp)
            )
        },
        title = {
            Text(
                stringResource(R.string.serve_from_queue),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    stringResource(R.string.enter_user_to_serve),
                    fontSize = 14.sp,
                    color = AppColors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = searchType == SearchType.CODE,
                        onClick = { searchType = SearchType.CODE },
                        label = { Text(stringResource(R.string.search_by_code), fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Badge, null, Modifier.size(14.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = searchType == SearchType.NATIONAL_ID,
                        onClick = { searchType = SearchType.NATIONAL_ID },
                        label = { Text(stringResource(R.string.search_by_national_id), fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.CreditCard, null, Modifier.size(14.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { inputValue = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            when (searchType) {
                                SearchType.CODE -> stringResource(R.string.enter_code_hint)
                                SearchType.NATIONAL_ID -> stringResource(R.string.enter_national_id_hint)
                            }
                        )
                    },
                    leadingIcon = {
                        Icon(
                            when (searchType) {
                                SearchType.CODE -> Icons.Default.Badge
                                SearchType.NATIONAL_ID -> Icons.Default.CreditCard
                            },
                            null
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = when (searchType) {
                            SearchType.CODE -> KeyboardType.Text
                            SearchType.NATIONAL_ID -> KeyboardType.Number
                        }
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (inputValue.isNotBlank()) onConfirm(inputValue.trim(), searchType) },
                enabled = inputValue.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.success)
            ) {
                Icon(Icons.Default.Search, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.search_and_serve))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun StatItem(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val intValue = value.toIntOrNull()
        if (intValue != null) {
            AnimatedCounter(
                targetValue = intValue,
                style = TextStyle(fontSize = 28.sp),
                fontWeight = FontWeight.Bold,
                color = color
            )
        } else {
            Text(
                text = value,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ==================== TABS ====================
@Composable
fun QueueTabs(
    selectedTab: QueueTab,
    stats: QueueStats,
    guestCount: Int = 0,
    isOwner: Boolean = false,
    onTabSelected: (QueueTab) -> Unit
) {
    val context = LocalContext.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // Define tabs in logical order (LTR)
    val baseTabs = if (isOwner) {
        listOf(QueueTab.WAITING, QueueTab.SERVED, QueueTab.ABSENT, QueueTab.GUESTS)
    } else {
        listOf(QueueTab.WAITING, QueueTab.SERVED, QueueTab.ABSENT)
    }

    // For RTL, we need to reverse the visual order
    // but keep the logical selection the same
    val displayTabs = if (isRtl) baseTabs.reversed() else baseTabs

    // Calculate the correct selected index based on display order
    val selectedIndex = displayTabs.indexOf(selectedTab).coerceAtLeast(0)

    // Use TabRow for fixed tabs (better RTL support) or ScrollableTabRow
    if (baseTabs.size <= 4) {
        TabRow(
            selectedTabIndex = selectedIndex,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            displayTabs.forEach { tab ->
                val tabText = when (tab) {
                    QueueTab.WAITING -> "${stringResource(R.string.tab_waiting)} (${stats.totalWaiting})"
                    QueueTab.SERVED -> "${stringResource(R.string.tab_served)} (${stats.totalServed})"
                    QueueTab.ABSENT -> "${stringResource(R.string.tab_absent)} (${stats.totalAbsent})"
                    QueueTab.GUESTS -> "${stringResource(R.string.tab_guests)} ($guestCount)"
                }

                Tab(
                    selected = selectedTab == tab,
                    onClick = { onTabSelected(tab) },
                    text = {
                        Text(
                            text = tabText,
                            maxLines = 1,
                            fontSize = 12.sp
                        )
                    }
                )
            }
        }
    } else {
        // Fallback to ScrollableTabRow for more than 4 tabs
        ScrollableTabRow(
            selectedTabIndex = selectedIndex,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = 8.dp
        ) {
            displayTabs.forEach { tab ->
                val tabText = when (tab) {
                    QueueTab.WAITING -> "${stringResource(R.string.tab_waiting)} (${stats.totalWaiting})"
                    QueueTab.SERVED -> "${stringResource(R.string.tab_served)} (${stats.totalServed})"
                    QueueTab.ABSENT -> "${stringResource(R.string.tab_absent)} (${stats.totalAbsent})"
                    QueueTab.GUESTS -> "${stringResource(R.string.tab_guests)} ($guestCount)"
                }

                Tab(
                    selected = selectedTab == tab,
                    onClick = { onTabSelected(tab) },
                    text = {
                        Text(
                            text = tabText,
                            maxLines = 1
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun WaitingTabContent(
    waitingQueue: List<QueueEntity>,
    onViewInfo: (QueueEntity) -> Unit,
    onMarkAbsent: (QueueEntity) -> Unit
) {
    if (waitingQueue.isEmpty()) {
        EmptyQueueMessage(stringResource(R.string.empty_waiting_queue))
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(waitingQueue, key = { _, entity -> entity.fullCode ?: entity.odooId }) { index, queueEntity ->
                WaitingQueueCard(
                    modifier = Modifier.animateItem(),
                    position = index + 1,
                    queueEntity = queueEntity,
                    isNext = index == 0,
                    onViewInfo = { onViewInfo(queueEntity) },
                    onMarkAbsent = { onMarkAbsent(queueEntity) }
                )
            }
        }
    }
}

// =============================================================================
// 2. UPDATED ServedItemCard - Replace your existing function
// =============================================================================

@Composable
fun ServedItemCard(user: QueueEntity, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = AppColors.success,
                modifier = Modifier.size(32.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.userName,
                    fontWeight = FontWeight.Medium
                )
                // SPRINT 13B: Show fullCode instead of just userId
                Text(
                    text = "${user.getDisplayCode()} • ${user.mealCount} ${stringResource(R.string.meal)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = user.servedAtTime ?: "",
                    fontSize = 12.sp,
                    color = AppColors.success
                )
                Text(
                    text = user.servedByStaffName ?: "",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// =============================================================================
// 3. UPDATED AbsentItemCard - Replace your existing function
// =============================================================================

@Composable
fun AbsentItemCard(
    modifier: Modifier = Modifier,
    user: QueueEntity,
    onReturnToQueue: () -> Unit,
    onViewInfo: () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = AppColors.warning,
                modifier = Modifier.size(32.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.name,
                    fontWeight = FontWeight.Medium
                )
                // SPRINT 13B: Show fullCode instead of just odooId
                Text(
                    text = "${user.getDisplayCode()} • ${user.count} ${stringResource(R.string.meal)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }

            IconButton(onClick = onReturnToQueue) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.return_to_queue),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onViewInfo) {
                Icon(
                    Icons.Default.Visibility,
                    contentDescription = stringResource(R.string.view_and_serve),
                    tint = AppColors.success
                )
            }
        }
    }
}

@Composable
fun GuestItemCard(
    modifier: Modifier = Modifier,
    guest: GuestEntity,
    onViewHistory: () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = AppColors.warning.copy(alpha = 0.15f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(AppColors.warning),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PersonAdd,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = guest.name,
                    fontWeight = FontWeight.Medium
                )
                Row {
                    Text(
                        text = stringResource(R.string.guest_id_format, guest.guestId),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Text(
                        text = " • ${guest.mealCount} ${stringResource(R.string.meal)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                if (!guest.phoneNumber.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.guest_phone_format, guest.phoneNumber!!),
                        color = AppColors.info,
                        fontSize = 11.sp
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = guest.servedAt,
                    fontSize = 11.sp,
                    color = AppColors.warning
                )
                Text(
                    text = guest.staffName ?: "",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!guest.phoneNumber.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = onViewHistory,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.view_history), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

// ==================== PHONE HISTORY DIALOG ====================

@Composable
fun PhoneHistoryDialog(
    phoneNumber: String,
    history: List<GuestEntity>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.History,
                contentDescription = null,
                tint = AppColors.info,
                modifier = Modifier.size(48.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.visit_history),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    phoneNumber,
                    fontSize = 14.sp,
                    color = AppColors.textSecondary
                )
            }
        },
        text = {
            Column {
                if (history.isEmpty()) {
                    Text(
                        stringResource(R.string.no_history_for_phone),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(history) { index, guest ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (index == 0)
                                        AppColors.info.copy(alpha = 0.15f)
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            guest.name,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            "${guest.mealCount} ${stringResource(R.string.meal)} • ${guest.branchName ?: ""}",
                                            fontSize = 12.sp,
                                            color = AppColors.textSecondary
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            guest.date,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            guest.servedAt,
                                            fontSize = 11.sp,
                                            color = AppColors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Summary Card
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = AppColors.success.copy(alpha = 0.15f)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${history.size}",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppColors.success
                                )
                                Text(
                                    stringResource(R.string.visit),
                                    fontSize = 12.sp,
                                    color = AppColors.textSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${history.sumOf { it.mealCount }}",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppColors.success
                                )
                                Text(
                                    stringResource(R.string.meal),
                                    fontSize = 12.sp,
                                    color = AppColors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

// ==================== EMPTY MESSAGE ====================

@Composable
fun EmptyQueueMessage(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.People,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ==================== ABSENT CONFIRMATION DIALOG ====================

@Composable
fun AbsentConfirmationDialog(
    user: QueueEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = AppColors.warning,
                modifier = Modifier.size(48.dp)
            )
        },
        title = {
            Text(
                stringResource(R.string.mark_absent_title),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = user.userName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
                // SPRINT 13B: Show fullCode
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = user.getDisplayCode(),
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.mark_absent_message),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.mark_absent_note),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.warning
                )
            ) {
                Text(stringResource(R.string.confirm_absent))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

// ==================== SERVED TAB ====================

@Composable
fun ServedTabContent(servedList: List<QueueEntity>) {
    if (servedList.isEmpty()) {
        EmptyQueueMessage(stringResource(R.string.empty_served_list))
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(servedList, key = { it.fullCode ?: it.odooId }) { user ->
                ServedItemCard(user = user, modifier = Modifier.animateItem())
            }
        }
    }
}

// ==================== ABSENT TAB ====================

@Composable
fun AbsentTabContent(
    absentList: List<QueueEntity>,
    onReturnToQueue: (QueueEntity) -> Unit,
    onViewInfo: (QueueEntity) -> Unit
) {
    if (absentList.isEmpty()) {
        EmptyQueueMessage(stringResource(R.string.empty_absent_list))
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(absentList, key = { it.fullCode ?: it.odooId }) { user ->
                AbsentItemCard(
                    modifier = Modifier.animateItem(),
                    user = user,
                    onReturnToQueue = { onReturnToQueue(user) },
                    onViewInfo = { onViewInfo(user) }
                )
            }
        }
    }
}

// ==================== GUESTS TAB ====================

@Composable
fun GuestsTabContent(
    guests: List<GuestEntity>,
    onViewPhoneHistory: (String) -> Unit
) {
    if (guests.isEmpty()) {
        EmptyQueueMessage(stringResource(R.string.empty_guests_list))
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(guests, key = { it.id }) { guest ->
                GuestItemCard(
                    modifier = Modifier.animateItem(),
                    guest = guest,
                    onViewHistory = {
                        guest.phoneNumber?.let { onViewPhoneHistory(it) }
                    }
                )
            }
        }
    }
}

// ==================== WAITING QUEUE CARD ====================

@Composable
fun WaitingQueueCard(
    modifier: Modifier = Modifier,
    position: Int,
    queueEntity: QueueEntity,
    isNext: Boolean,
    onViewInfo: () -> Unit,
    onMarkAbsent: () -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onViewInfo() },
        colors = CardDefaults.cardColors(
            containerColor = if (isNext) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isNext) 4.dp else 1.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Position Number
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (isNext)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = position.toString(),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isNext)
                        MaterialTheme.colorScheme.onPrimary
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            // User Info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = queueEntity.userName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                // SPRINT 13B: Show fullCode instead of just userId
                Text(
                    text = "${queueEntity.getDisplayCode()} • ${queueEntity.mealCount} ${stringResource(R.string.meal)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    text = stringResource(R.string.login_time_format, queueEntity.getLoginTimeFormatted()),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }

            // Actions
            Column(horizontalAlignment = Alignment.End) {
                if (isNext) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.success
                    ) {
                        Text(
                            text = stringResource(R.string.next),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Row {
                    IconButton(
                        onClick = onMarkAbsent,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.PersonOff,
                            contentDescription = stringResource(R.string.mark_absent),
                            tint = AppColors.warning,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onViewInfo,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.Visibility,
                            contentDescription = stringResource(R.string.view_info),
                            tint = AppColors.success,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
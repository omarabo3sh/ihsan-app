package com.darmasr.charity.ui.screens

import android.app.Activity
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.darmasr.charity.R
import com.darmasr.charity.model.SelectedBranch
import com.darmasr.charity.model.AppIntent
import com.darmasr.charity.model.AppState
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.HomeScreenModel
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.ui.custom_compose.CircularBar
import com.darmasr.charity.ui.custom_compose.ErrorDialog
import com.darmasr.charity.ui.custom_compose.LoadingDialog
import com.darmasr.charity.ui.custom_compose.SuccessDialog
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.AuthViewModel
import com.darmasr.charity.ui.viewmodels.GuestUiState
import com.darmasr.charity.ui.viewmodels.GuestViewModel
import com.darmasr.charity.ui.components.GuestServeDialog
import com.darmasr.charity.ui.viewmodels.LoadDataViewModel
import com.darmasr.charity.ui.viewmodels.LogoViewModel
import com.darmasr.charity.util.LocaleHelper
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.github.dhaval2404.imagepicker.ImagePicker
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode
import kotlinx.coroutines.launch
import com.darmasr.charity.data.repository.GroupMealStatus
import com.darmasr.charity.data.repository.GuestStats
import com.darmasr.charity.data.sync.BeneficiariesSyncManager
import com.darmasr.charity.data.sync.EndOfDaySyncState
import com.darmasr.charity.ui.custom_compose.ConsumptionType
import com.darmasr.charity.ui.custom_compose.DialogMode
import com.darmasr.charity.ui.custom_compose.GroupActionData
import com.darmasr.charity.ui.custom_compose.UnifiedUserActionDialog
import com.darmasr.charity.data.sync.UploadQueueState
import com.darmasr.charity.ui.custom_compose.UploadStatusIcon
import com.darmasr.charity.ui.custom_compose.UploadStatusCard
import com.darmasr.charity.ui.viewmodels.UploadStatusViewModel
import com.darmasr.charity.ui.theme.AnimatedCounter
import com.darmasr.charity.ui.theme.AppColors
import com.darmasr.charity.ui.theme.bounceClick
import androidx.compose.ui.text.TextStyle

private val OrangeColor = AppColors.warning
private val OrangeDark = AppColors.warningDark
private val OrangeLight = AppColors.warningBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavHostController,
    viewModel: LoadDataViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel(),
    guestViewModel: GuestViewModel = hiltViewModel(),
    logoViewModel: LogoViewModel = hiltViewModel(),
    uploadStatusViewModel: UploadStatusViewModel = hiltViewModel(),
    onLogout: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = context as? Activity

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    // ⚡ Image upload queue status (global singleton)
    val uploadQueueState by uploadStatusViewModel.uploadState.collectAsState()
    var showUploadDetails by remember { mutableStateOf(false) }

    // Get logo URL from Firebase
    val logoUrl by logoViewModel.logoUrl.collectAsState()

    val homeModelResult by viewModel.homeData.collectAsState()
    val isAutoRefreshEnabled by viewModel.isAutoRefreshEnabled.collectAsState()
    val state by viewModel.state.collectAsState(initial = AppState.Ideal)

    val currentStaff by authViewModel.currentStaff.collectAsState()
    val selectedBranch by authViewModel.selectedBranch.collectAsState()
    val branchSelectionState by authViewModel.branchSelectionState.collectAsState()

    val isOwner = currentStaff?.getUserRole() == UserRole.OWNER
    val isOwnerOrAdmin = isOwner || currentStaff?.getUserRole() == UserRole.ADMIN

    val isArabic = remember { LocaleHelper.isArabic(context) }

    var userFound by remember { mutableStateOf<BeneficiaryEntity?>(null) }
    var pendingAction by remember { mutableStateOf<PendingAction?>(null) }

    var showConfirmDialog by remember { mutableStateOf(false) }
    var showSuccessDialog by remember { mutableStateOf(false) }
    var successMessage by remember { mutableStateOf("") }
    var showLoading by remember { mutableStateOf(false) }
    var showCheckingStatus by remember { mutableStateOf(false) }
    var showErrorMessage by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    var isRefreshing by remember { mutableStateOf(false) }

    var showBranchSelector by remember { mutableStateOf(false) }
    val needsBranchSelection = selectedBranch == null

    var isUploadingPhoto by remember { mutableStateOf(false) }

    var showManualLoginDialog by remember { mutableStateOf(false) }
    var showManualConsumeDialog by remember { mutableStateOf(false) }

    val pullToRefreshState = rememberPullToRefreshState()

    val showGuestDialog by guestViewModel.showGuestDialog.collectAsState()
    val guestUiState by guestViewModel.uiState.collectAsState()
    val repeatGuestInfo by guestViewModel.repeatGuestInfo.collectAsState()
    val isGuestLoading by guestViewModel.isLoading.collectAsState()
    val guestStats by guestViewModel.guestStats.collectAsState()

    // Sprint C1: Sync states
    val syncMessage by viewModel.syncMessage.collectAsState()
    val beneficiariesSyncState by viewModel.beneficiariesSyncState.collectAsState()
    val eodSyncState by viewModel.eodSyncState.collectAsState()
    var showSyncSnackbar by remember { mutableStateOf(false) }

    // Show snackbar when sync message changes
    LaunchedEffect(syncMessage) {
        if (syncMessage != null) {
            showSyncSnackbar = true
        }
    }

    LaunchedEffect(needsBranchSelection) {
        if (needsBranchSelection) {
            authViewModel.loadBranches()
        }

    }
    LaunchedEffect(currentStaff?.isActive) {
        val staff = currentStaff
        if (staff != null && !staff.isActive) {
            // Account was deactivated by admin - force logout
            android.util.Log.d("HomeScreen", "Account deactivated for ${staff.displayName}, forcing logout")
            errorMsg = context.getString(R.string.account_deactivated)
            showErrorMessage = true
            // Give user time to read the message
            kotlinx.coroutines.delay(2500)
            // Force logout
            onLogout()
        }
    }
    // Sprint 14: Detect when admin changes this staff's branch
    LaunchedEffect(currentStaff?.branchId) {
        val staff = currentStaff
        val branch = selectedBranch

        // If staff's assigned branch changed and doesn't match selected branch
        if (staff != null && branch != null &&
            staff.getUserRole() != UserRole.OWNER &&
            staff.branchId != null &&
            staff.branchId != branch.branchId) {

            android.util.Log.d("HomeScreen", "Staff branch changed from ${branch.branchId} to ${staff.branchId}")
            // The AuthRepositoryImpl will auto-select the new branch
            // Show notification to user
            successMessage = context.getString(R.string.branch_changed_notification)
            showSuccessDialog = true
        }
    }

    suspend fun checkUserAndShowConfirmation(scannedValue: String, isLogin: Boolean) {
        showCheckingStatus = true
        try {
            val user = viewModel.findUserByIdOrNationalId(scannedValue)
            if (user == null) {
                showCheckingStatus = false
                showErrorMessage = true
                errorMsg = context.getString(R.string.user_not_found)
                return
            }

            // SPRINT 15-17 FIX: Use fullCode for status checks to prevent cross-branch collision
            val userFullCode = user.fullCode
            if (userFullCode.isNullOrBlank()) {
                showCheckingStatus = false
                showErrorMessage = true
                errorMsg = context.getString(R.string.user_has_no_code)
                return
            }

            val hasLoggedIn = viewModel.checkUserLoggedInByFullCode(userFullCode)
            val hasConsumed = viewModel.checkUserConsumedByFullCode(userFullCode)
            showCheckingStatus = false
            if (isLogin && hasLoggedIn) {
                showErrorMessage = true
                errorMsg = context.getString(R.string.user_already_logged_in)
                return
            }
            if (!isLogin && hasConsumed) {
                showErrorMessage = true
                errorMsg = context.getString(R.string.user_already_consumed)
                return
            }
            userFound = user
            pendingAction = if (isLogin) PendingAction.LOGIN else PendingAction.CONSUME
            showConfirmDialog = true
        } catch (e: Exception) {
            showCheckingStatus = false
            showErrorMessage = true
            errorMsg = e.message ?: context.getString(R.string.unknown_error)
        }
    }

    suspend fun checkUserAndShowConfirmationWithType(
        value: String,
        searchType: LoadDataViewModel.SearchType,
        isLogin: Boolean
    ) {
        showCheckingStatus = true
        try {
            val user = viewModel.findUserBySearchType(value, searchType)
            if (user == null) {
                showCheckingStatus = false
                showErrorMessage = true
                errorMsg = context.getString(R.string.user_not_found)
                return
            }

            // SPRINT 15-17 FIX: Use fullCode for status checks to prevent cross-branch collision
            val userFullCode = user.fullCode
            if (userFullCode.isNullOrBlank()) {
                showCheckingStatus = false
                showErrorMessage = true
                errorMsg = context.getString(R.string.user_has_no_code)
                return
            }

            val hasLoggedIn = viewModel.checkUserLoggedInByFullCode(userFullCode)
            val hasConsumed = viewModel.checkUserConsumedByFullCode(userFullCode)
            showCheckingStatus = false
            if (isLogin && hasLoggedIn) {
                showErrorMessage = true
                errorMsg = context.getString(R.string.user_already_logged_in)
                return
            }
            if (!isLogin && hasConsumed) {
                showErrorMessage = true
                errorMsg = context.getString(R.string.user_already_consumed)
                return
            }
            userFound = user
            pendingAction = if (isLogin) PendingAction.LOGIN else PendingAction.CONSUME
            showConfirmDialog = true
        } catch (e: Exception) {
            showCheckingStatus = false
            showErrorMessage = true
            errorMsg = e.message ?: context.getString(R.string.unknown_error)
        }
    }

    fun handleManualEntry(value: String, searchType: LoadDataViewModel.SearchType, isLogin: Boolean) {
        coroutineScope.launch {
            checkUserAndShowConfirmationWithType(value, searchType, isLogin)
        }
    }

    fun handleQrResult(result: QRResult, isLogin: Boolean) {
        when (result) {
            is QRResult.QRError -> {
                showErrorMessage = true
                errorMsg = "${result.exception.message}"
            }
            QRResult.QRMissingPermission -> {
                errorMsg = context.getString(R.string.camera_permission_required)
                showErrorMessage = true
            }
            is QRResult.QRSuccess -> {
                val scannedValue = result.content.rawValue ?: ""
                coroutineScope.launch {
                    checkUserAndShowConfirmation(scannedValue, isLogin)
                }
            }
            QRResult.QRUserCanceled -> {}
        }
    }

    fun performAction() {
        val user = userFound ?: return
        val action = pendingAction ?: return

        // SPRINT 15-17 FIX: Check fullCode before proceeding
        val fullCode = user.fullCode
        if (fullCode.isNullOrBlank()) {
            errorMsg = context.getString(R.string.user_has_no_code)
            showErrorMessage = true
            return
        }

        showConfirmDialog = false
        userFound = null       // Clear synchronously to prevent double-tap
        pendingAction = null
        showLoading = true
        coroutineScope.launch {
            try {
                if (action == PendingAction.LOGIN) {
                    viewModel.handleEvent(AppIntent.Login(fullCode))
                } else {
                    viewModel.handleEvent(AppIntent.Consume(fullCode))
                }
            } catch (e: Exception) {
                showLoading = false
                showErrorMessage = true
                errorMsg = e.message ?: context.getString(R.string.operation_failed)
            }
        }
    }
    val loginScanQrCodeLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        handleQrResult(result, isLogin = true)
    }

    val consumeScanQrCodeLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        handleQrResult(result, isLogin = false)
    }

    LaunchedEffect(state) {
        when (val currentState = state) {
            is AppState.Error -> {
                showLoading = false
                isRefreshing = false
                errorMsg = currentState.message ?: context.getString(R.string.unknown_error)
                showErrorMessage = true
            }
            AppState.Ideal -> {
                showLoading = false
                isRefreshing = false
            }
            AppState.Loading -> {
                if (!showConfirmDialog) showLoading = true
                showErrorMessage = false
            }
            is AppState.Success -> {
                showLoading = false
                isRefreshing = false
            }
            is AppState.UserFound -> {
                showLoading = false
                isRefreshing = false
                if (pendingAction != null) {
                    val actionName = if (pendingAction == PendingAction.LOGIN) {
                        context.getString(R.string.login_successful)
                    } else {
                        context.getString(R.string.consumption_successful)
                    }
                    successMessage = "$actionName\n${currentState.user.name}\n${currentState.user.count} ${context.getString(R.string.meals)}"
                    showSuccessDialog = true
                    userFound = null
                    pendingAction = null
                }
            }
        }
    }

    LaunchedEffect(guestUiState) {
        when (val guestState = guestUiState) {
            is GuestUiState.GuestServed -> {
                successMessage = "✓ ${context.getString(R.string.guest_served_message, guestState.mealCount, guestState.name)}"
                showSuccessDialog = true
                guestViewModel.resetState()
            }
            is GuestUiState.GuestPromoted -> {
                guestViewModel.resetState()
                // Navigate to AddUser with pre-filled promotion data
                navController.navigate(
                    Destination.addUserFromPromotion(
                        name = guestState.name,
                        phone = guestState.phone,
                        mealCount = 1
                    )
                )
            }
            is GuestUiState.SyncComplete -> {
                successMessage = "✅ تم مزامنة ${guestState.count} ضيف"
                showSuccessDialog = true
                guestViewModel.resetState()
            }
            is GuestUiState.Error -> {
                errorMsg = guestState.message
                showErrorMessage = true
                guestViewModel.resetState()
            }
            else -> {}
        }
    }

    LaunchedEffect(Unit) {
        viewModel.handleEvent(AppIntent.LoadDataBase)
    }

    // ==================== NAVIGATION DRAWER ====================
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                Column(modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
                    // Drawer Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(24.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                // SPRINT 16: Use branch logo first, then global logo, then local
                                val branchLogoUrl = selectedBranch?.logoUrl
                                val displayLogoUrl = branchLogoUrl ?: logoUrl  // Branch logo > Global logo

                                if (!displayLogoUrl.isNullOrBlank()) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(displayLogoUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "Branch Logo",
                                        modifier = Modifier.size(64.dp).padding(4.dp),
                                        contentScale = ContentScale.Fit,
                                        loading = {
                                            Image(
                                                painter = painterResource(id = R.drawable.logo_small),
                                                contentDescription = null,
                                                modifier = Modifier.size(64.dp).padding(4.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        },
                                        error = {
                                            Image(
                                                painter = painterResource(id = R.drawable.logo_small),
                                                contentDescription = "App Logo",
                                                modifier = Modifier.size(64.dp).padding(4.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        }
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.logo_small),
                                        contentDescription = "App Logo",
                                        modifier = Modifier.size(64.dp).padding(4.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))

                            // SPRINT 16: Show branch name if available
                            Text(
                                text = selectedBranch?.getLocalizedName(isArabic)
                                    ?: stringResource(R.string.app_name_full),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            currentStaff?.let { staff ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = staff.getLocalizedName(isArabic) ?: staff.displayName ?: "",
                                    fontSize = 14.sp,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                                Text(
                                    text = when (staff.getUserRole()) {
                                        UserRole.OWNER -> stringResource(R.string.role_owner)
                                        UserRole.ADMIN -> stringResource(R.string.role_admin)
                                        UserRole.USER -> stringResource(R.string.role_user)
                                        null -> ""
                                    },
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Settings
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text(stringResource(R.string.settings)) },
                        selected = false,
                        onClick = {
                            coroutineScope.launch {
                                drawerState.close()
                                navController.navigate(Destination.SETTINGS_SCREEN)
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    // Search - Owner/Admin only
                    if (isOwnerOrAdmin) {
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Search, contentDescription = null) },
                            label = { Text(if (isArabic) "بحث" else "Search") },
                            selected = false,
                            onClick = {
                                coroutineScope.launch {
                                    drawerState.close()
                                    navController.navigate(Destination.SEARCH_SCREEN)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    // Add/Edit Beneficiary - Owner/Admin
                    if (isOwnerOrAdmin) {
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
                            label = { Text(stringResource(R.string.add_user)) },
                            selected = false,
                            onClick = {
                                coroutineScope.launch {
                                    drawerState.close()
                                    navController.navigate(Destination.ADD_USER_SCREEN)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            label = { Text(stringResource(R.string.update_user)) },
                            selected = false,
                            onClick = {
                                coroutineScope.launch {
                                    drawerState.close()
                                    navController.navigate(Destination.UPDATE_USER_SCREEN)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    // Owner + Admin items
                    if (isOwnerOrAdmin) {
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Groups, contentDescription = null) },
                            label = { Text(stringResource(R.string.groups)) },
                            selected = false,
                            onClick = {
                                coroutineScope.launch {
                                    drawerState.close()
                                    navController.navigate(Destination.GROUP_LIST_SCREEN)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    // Statistics - Owner only
                    if (isOwner) {
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                            label = { Text(stringResource(R.string.statistics)) },
                            selected = false,
                            onClick = {
                                coroutineScope.launch {
                                    drawerState.close()
                                    navController.navigate(Destination.STATISTICS_SCREEN)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp, horizontal = 16.dp))

                    // Sync Now + End of Day — available to ALL roles (Owner, Admin, User)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                Icons.Default.Sync,
                                contentDescription = null
                            )
                        },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (isArabic) "مزامنة الآن" else "Sync Now")
                                if (beneficiariesSyncState == BeneficiariesSyncManager.SyncState.SYNCING) {
                                    Spacer(Modifier.width(8.dp))
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                }
                            }
                        },
                        selected = false,
                        onClick = {
                            coroutineScope.launch {
                                drawerState.close()
                                viewModel.handleEvent(AppIntent.SyncAll)
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                Icons.Default.Backup,
                                contentDescription = null
                            )
                        },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (isArabic) "مزامنة نهاية اليوم" else "End of Day Sync")
                                if (eodSyncState == EndOfDaySyncState.SYNCING) {
                                    Spacer(Modifier.width(8.dp))
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                }
                            }
                        },
                        selected = false,
                        onClick = {
                            coroutineScope.launch {
                                drawerState.close()
                                viewModel.handleEvent(AppIntent.SyncEndOfDay)
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    // Owner only: Force Re-sync All (ignores syncedToSheets flags)
                    if (isOwner) {
                        NavigationDrawerItem(
                            icon = {
                                Icon(
                                    Icons.Default.RestartAlt,
                                    contentDescription = null
                                )
                            },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (isArabic) "إعادة مزامنة الكل" else "Force Re-sync All",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    if (eodSyncState == EndOfDaySyncState.SYNCING) {
                                        Spacer(Modifier.width(8.dp))
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    }
                                }
                            },
                            selected = false,
                            onClick = {
                                coroutineScope.launch {
                                    drawerState.close()
                                    viewModel.handleEvent(AppIntent.ForceResyncAll)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    // Owner only: Change Branch
                    if (isOwner) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp))

                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                            label = {
                                Column {
                                    Text(stringResource(R.string.change_branch))
                                    selectedBranch?.let {
                                        Text(
                                            text = if (isArabic) it.nameAr ?: it.name else it.name,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            selected = false,
                            onClick = {
                                coroutineScope.launch {
                                    drawerState.close()
                                    authViewModel.loadBranches()
                                    showBranchSelector = true
                                }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp))

                    // Logout
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Logout, contentDescription = null, tint = Color.Red) },
                        label = { Text(stringResource(R.string.logout), color = Color.Red) },
                        selected = false,
                        onClick = {
                            coroutineScope.launch {
                                drawerState.close()
                                onLogout()
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = stringResource(R.string.app_version),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    ) {
        // Main Content
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                coroutineScope.launch {
                    viewModel.handleEvent(AppIntent.RefreshDataBase)
                }
            },
            state = pullToRefreshState,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HomeToolbar(
                    viewModel = viewModel,
                    isArabic = isArabic,
                    currentStaff = currentStaff,
                    selectedBranch = selectedBranch,
                    uploadQueueState = uploadQueueState,
                    onMenuClick = {
                        coroutineScope.launch { drawerState.open() }
                    },
                    onBranchClick = {
                        if (currentStaff?.getUserRole() == UserRole.OWNER) {
                            authViewModel.loadBranches()
                            showBranchSelector = true
                        }
                    },
                    onUploadStatusClick = {
                        showUploadDetails = !showUploadDetails
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // ⚡ Upload status expandable card
                UploadStatusCard(
                    state = uploadQueueState,
                    isArabic = isArabic,
                    expanded = showUploadDetails,
                    onToggleExpand = { showUploadDetails = !showUploadDetails },
                    onRetryAll = { uploadStatusViewModel.retryAll() },
                    onRetrySingle = { code -> uploadStatusViewModel.retrySingle(code) },
                    onDismiss = { uploadStatusViewModel.dismissAll(); showUploadDetails = false },
                    onDismissSingle = { code -> uploadStatusViewModel.dismissSingle(code) }
                )

                LiveIndicator(isLive = isAutoRefreshEnabled) {
                    viewModel.setAutoRefresh(!isAutoRefreshEnabled)
                }

                Spacer(modifier = Modifier.height(24.dp))
                SummaryCard(homeModelResult)
                Spacer(modifier = Modifier.height(24.dp))
                StatisticsGrid(homeModelResult, guestStats)
                Spacer(modifier = Modifier.height(32.dp))

                ActionButtonsSection(
                    onLoginClick = { loginScanQrCodeLauncher.launch(null) },
                    onConsumeClick = { consumeScanQrCodeLauncher.launch(null) },
                    onQueueClick = { navController.navigate(Destination.QUEUE_SCREEN) },
                    onGuestClick = { guestViewModel.showGuestDialog() },
                    onGroupsClick = { navController.navigate(Destination.GROUP_LIST_SCREEN) },
                    onStatisticsClick = { navController.navigate(Destination.STATISTICS_SCREEN) },
                    showGroups = isOwnerOrAdmin,
                    showStatistics = isOwner
                )

                Spacer(modifier = Modifier.height(16.dp))

                ManualEntrySection(
                    onManualLoginClick = { showManualLoginDialog = true },
                    onManualConsumeClick = { showManualConsumeDialog = true }
                )

                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }

    // ==================== DIALOGS ====================
    if (needsBranchSelection) {
        BranchSelectorDialog(
            currentBranch = null,
            branches = branchSelectionState.branches,
            isLoading = branchSelectionState.isLoading,
            currentStaff = currentStaff,
            isDismissible = false,
            onBranchSelected = { branch -> authViewModel.selectBranch(branch) },
            onDismiss = { },
            onLogout = onLogout
        )
    }

    if (showBranchSelector && !needsBranchSelection) {
        BranchSelectorDialog(
            currentBranch = selectedBranch,
            branches = branchSelectionState.branches,
            isLoading = branchSelectionState.isLoading,
            currentStaff = currentStaff,
            isDismissible = true,
            onBranchSelected = { branch ->
                authViewModel.selectBranch(branch)
                showBranchSelector = false
            },
            onDismiss = { showBranchSelector = false },
            onLogout = null
        )
    }

    if (showManualLoginDialog) {
        ManualEntryDialog(
            title = stringResource(R.string.manual_login),
            description = stringResource(R.string.select_search_type),
            icon = Icons.Default.PersonAdd,
            iconColor = AppColors.info,
            onDismiss = { showManualLoginDialog = false },
            onConfirm = { value, searchType ->
                showManualLoginDialog = false
                handleManualEntry(value, searchType, isLogin = true)
            }
        )
    }

    if (showManualConsumeDialog) {
        ManualEntryDialog(
            title = stringResource(R.string.manual_consume),
            description = stringResource(R.string.select_search_type),
            icon = Icons.Default.RestaurantMenu,
            iconColor = AppColors.success,
            onDismiss = { showManualConsumeDialog = false },
            onConfirm = { value, searchType ->
                showManualConsumeDialog = false
                handleManualEntry(value, searchType, isLogin = false)
            }
        )
    }

    if (showConfirmDialog && userFound != null) {
        val canEdit = isOwnerOrAdmin
        val hasGroup = userFound?.groupId != null
        val isConsume = pendingAction == PendingAction.CONSUME

        // Auto-load group data when dialog opens
        var groupActionData by remember { mutableStateOf<GroupActionData?>(null) }
        var isLoadingGroupData by remember { mutableStateOf(false) }

        LaunchedEffect(userFound?.groupId) {
            val gId = userFound?.groupId
            if (gId != null && isConsume) {
                isLoadingGroupData = true
                try {
                    val groupStatus = viewModel.getGroupMealStatus(gId)
                    val memberStatuses = viewModel.getGroupMemberStatuses(gId)
                    val currentMember = memberStatuses.find { it.user.odooId == userFound!!.id }
                    if (currentMember != null && groupStatus != null) {
                        groupActionData = GroupActionData(currentMember, groupStatus, memberStatuses)
                    }
                } catch (_: Exception) { }
                isLoadingGroupData = false
            }
        }

        UnifiedUserActionDialog(
            user = userFound!!,
            mode = DialogMode.Home(
                isLogin = pendingAction == PendingAction.LOGIN,
                activity = activity,
                isUploadingPhoto = isUploadingPhoto,
                onPhotoSelected = { uri: Uri, isProfile: Boolean ->
                    isUploadingPhoto = true
                    coroutineScope.launch {
                        try {
                            val userId = userFound!!.odooId
                            val fullCode = userFound!!.fullCode
                            if (isProfile) {
                                viewModel.uploadAndUpdateUserPhotos(userId, fullCode, uri, null)
                                userFound = userFound?.copy(image = uri.toString())
                            } else {
                                viewModel.uploadAndUpdateUserPhotos(userId, fullCode, null, uri)
                                userFound = userFound?.copy(idCardImage = uri.toString())
                            }
                            isUploadingPhoto = false
                        } catch (e: Exception) {
                            isUploadingPhoto = false
                            errorMsg = e.message ?: context.getString(R.string.failed_to_upload_photo)
                            showErrorMessage = true
                        }
                    }
                }
            ),
            groupData = groupActionData,
            isLoadingGroupData = isLoadingGroupData,
            canEdit = canEdit,
            onConfirm = { performAction() },
            onGroupConfirm = { selection ->
                val groupId = groupActionData?.memberStatus?.user?.groupId
                val memberId = selection.memberId
                val quantity = selection.quantity
                val selectedMemberIds = selection.selectedMemberIds
                val consumptionType = selection.type

                val memberFullCode = when (consumptionType) {
                    ConsumptionType.OWN_MEALS -> {
                        groupActionData?.allMemberStatuses
                            ?.find { it.user.id == memberId || it.user.odooId == memberId }
                            ?.user?.fullCode
                    }
                    else -> null
                }

                showConfirmDialog = false
                showLoading = true
                userFound = null
                pendingAction = null

                coroutineScope.launch {
                    try {
                        if (groupId == null) throw Exception("Group ID is null")
                        when (consumptionType) {
                            ConsumptionType.OWN_MEALS -> {
                                if (memberFullCode.isNullOrBlank()) {
                                    showLoading = false
                                    errorMsg = context.getString(R.string.user_has_no_code)
                                    showErrorMessage = true
                                } else {
                                    viewModel.handleEvent(AppIntent.Consume(memberFullCode))
                                }
                            }
                            ConsumptionType.ALL_GROUP -> {
                                viewModel.consumeAllGroupMeals(groupId, memberId)
                                showLoading = false
                                successMessage = context.getString(R.string.consumption_successful) + "\n$quantity ${context.getString(R.string.meals)}"
                                showSuccessDialog = true
                            }
                            ConsumptionType.CUSTOM_AMOUNT -> {
                                viewModel.consumeCustomAmount(groupId, memberId, quantity)
                                showLoading = false
                                successMessage = context.getString(R.string.consumption_successful) + "\n$quantity ${context.getString(R.string.meals)}"
                                showSuccessDialog = true
                            }
                            ConsumptionType.SELECT_MEMBERS -> {
                                viewModel.consumeSelectedMembers(groupId, memberId, selectedMemberIds)
                                showLoading = false
                                successMessage = context.getString(R.string.consumption_successful) + "\n$quantity ${context.getString(R.string.meals)}"
                                showSuccessDialog = true
                            }
                        }
                    } catch (e: Exception) {
                        showLoading = false
                        errorMsg = e.message ?: context.getString(R.string.consumption_failed)
                        showErrorMessage = true
                    }
                }
            },
            onUpdateUser = if (canEdit) { { userId: Int ->
                showConfirmDialog = false
                userFound = null
                pendingAction = null
                navController.navigate(Destination.updateUser(userId))
            } } else null,
            onNavigateToGroupManagement = if (hasGroup && isConsume) { {
                val groupId = userFound!!.groupId!!
                val odoo = userFound!!.id
                showConfirmDialog = false
                userFound = null
                pendingAction = null
                navController.navigate(Destination.groupManagementWithConsume(groupId, odoo))
            } } else null,
            onDismiss = {
                showConfirmDialog = false
                userFound = null
                pendingAction = null
            }
        )
    }

    if (showSuccessDialog) {
        SuccessDialog(title = stringResource(R.string.success), msg = successMessage) {
            showSuccessDialog = false
        }
    }

    if (showErrorMessage) {
        ErrorDialog(title = stringResource(R.string.error), message = errorMsg) {
            showErrorMessage = false
        }
    }

    // Sprint C1: Show sync message as a brief snackbar-like dialog
    if (showSyncSnackbar && syncMessage != null) {
        AlertDialog(
            onDismissRequest = {
                showSyncSnackbar = false
                viewModel.clearSyncMessage()
            },
            icon = {
                Icon(
                    imageVector = if (syncMessage!!.startsWith("✅")) Icons.Default.CheckCircle else Icons.Default.Error,
                    contentDescription = null,
                    tint = if (syncMessage!!.startsWith("✅")) AppColors.success else AppColors.errorBright,
                    modifier = Modifier.size(48.dp)
                )
            },
            title = {
                Text(
                    text = if (syncMessage!!.startsWith("✅"))
                        (if (isArabic) "تمت المزامنة" else "Sync Complete")
                    else
                        (if (isArabic) "فشلت المزامنة" else "Sync Failed"),
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = syncMessage!!.removePrefix("✅ ").removePrefix("❌ "),
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSyncSnackbar = false
                    viewModel.clearSyncMessage()
                }) {
                    Text(stringResource(R.string.ok))
                }
            }
        )
    }

    if ((showLoading || isGuestLoading) && !isRefreshing) {
        LoadingDialog()
    }

    if (showCheckingStatus) {
        CheckingStatusDialog()
    }

    if (showGuestDialog) {
        GuestServeDialog(
            repeatGuestInfo = repeatGuestInfo,
            onPhoneChanged = { phoneNumber -> guestViewModel.checkRepeatGuest(phoneNumber) },
            onDismiss = { guestViewModel.hideGuestDialog() },
            onConfirm = { name, mealCount, phone -> guestViewModel.quickServeGuest(name, mealCount, phone) },
            onPromote = { phone, name, mealCount ->
                guestViewModel.hideGuestDialog()
                guestViewModel.promoteGuest(phone, name, mealCount)
            },
            staffName = currentStaff?.displayName
        )
    }
}

// ==================== HELPER COMPOSABLES ====================

enum class PendingAction { LOGIN, CONSUME }

@Composable
fun CheckingStatusDialog() {
    AlertDialog(
        onDismissRequest = { },
        title = null,
        text = {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text(stringResource(R.string.checking_status), textAlign = TextAlign.Center)
            }
        },
        confirmButton = { }
    )
}

@Composable
fun HomeToolbar(
    viewModel: LoadDataViewModel,
    isArabic: Boolean,
    currentStaff: com.darmasr.charity.model.StaffEntity?,
    selectedBranch: SelectedBranch?,
    uploadQueueState: UploadQueueState = UploadQueueState(),
    onMenuClick: () -> Unit,
    onBranchClick: () -> Unit,
    onUploadStatusClick: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val isOwner = currentStaff?.getUserRole() == UserRole.OWNER

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMenuClick) {
                    Icon(Icons.Default.Menu, contentDescription = "Menu", tint = MaterialTheme.colorScheme.primary)
                }
                // SPRINT 16: Use branch logo if available
                val branchLogoUrl = selectedBranch?.logoUrl
                if (!branchLogoUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(branchLogoUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Branch Logo",
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Fit,
                        loading = {
                            Image(
                                painter = painterResource(id = R.drawable.logo_small),
                                contentDescription = null,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Fit
                            )
                        },
                        error = {
                            Image(
                                painter = painterResource(id = R.drawable.logo_small),
                                contentDescription = "App Logo",
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Fit
                            )
                        }
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.logo_small),
                        contentDescription = "App Logo",
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    // SPRINT 16: Show branch name if available
                    Text(
                        text = selectedBranch?.getLocalizedName(isArabic)
                            ?: stringResource(R.string.app_name_short),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.app_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // ⚡ Upload status icon with badge
            UploadStatusIcon(
                state = uploadQueueState,
                onClick = onUploadStatusClick
            )
            IconButton(onClick = {
                coroutineScope.launch { viewModel.handleEvent(AppIntent.RefreshDataBase) }
            }) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth().clickable(enabled = isOwner) { onBranchClick() },
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = currentStaff?.displayName?.take(1)?.uppercase() ?: "?",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = currentStaff?.getLocalizedName(isArabic) ?: stringResource(R.string.user),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when (currentStaff?.getUserRole()) {
                                UserRole.OWNER -> stringResource(R.string.role_owner)
                                UserRole.ADMIN -> stringResource(R.string.role_admin)
                                UserRole.USER -> stringResource(R.string.role_user)
                                null -> ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = when (currentStaff?.getUserRole()) {
                                UserRole.OWNER -> AppColors.accent
                                UserRole.ADMIN -> AppColors.info
                                UserRole.USER -> AppColors.success
                                null -> AppColors.textSecondary
                            }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = selectedBranch?.let { if (isArabic) it.nameAr ?: it.name else it.name } ?: stringResource(R.string.branch_not_selected),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        selectedBranch?.let {
                            Text(
                                text = "${it.codeRangeStart}-${it.codeRangeEnd}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (isOwner) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.UnfoldMore, stringResource(R.string.change_branch), modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun ManualEntryDialog(
    title: String,
    description: String,
    icon: ImageVector,
    iconColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (value: String, searchType: LoadDataViewModel.SearchType) -> Unit
) {
    var inputValue by remember { mutableStateOf("") }
    var searchType by remember { mutableStateOf(LoadDataViewModel.SearchType.CODE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(icon, null, tint = iconColor, modifier = Modifier.size(48.dp)) },
        title = { Text(title, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(description, fontSize = 14.sp, color = AppColors.textSecondary, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = searchType == LoadDataViewModel.SearchType.CODE,
                        onClick = { searchType = LoadDataViewModel.SearchType.CODE },
                        label = { Text(stringResource(R.string.user_code), fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Badge, null, Modifier.size(14.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = searchType == LoadDataViewModel.SearchType.NATIONAL_ID,
                        onClick = { searchType = LoadDataViewModel.SearchType.NATIONAL_ID },
                        label = { Text(stringResource(R.string.national_id), fontSize = 11.sp) },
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
                        Text(when (searchType) {
                            LoadDataViewModel.SearchType.CODE -> stringResource(R.string.enter_user_code)
                            LoadDataViewModel.SearchType.NATIONAL_ID -> stringResource(R.string.enter_national_id)
                        })
                    },
                    leadingIcon = {
                        Icon(when (searchType) {
                            LoadDataViewModel.SearchType.CODE -> Icons.Default.Badge
                            LoadDataViewModel.SearchType.NATIONAL_ID -> Icons.Default.CreditCard
                        }, null)
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = when (searchType) {
                            LoadDataViewModel.SearchType.CODE -> KeyboardType.Text
                            LoadDataViewModel.SearchType.NATIONAL_ID -> KeyboardType.Number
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
                colors = ButtonDefaults.buttonColors(containerColor = iconColor)
            ) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
fun ManualEntrySection(onManualLoginClick: () -> Unit, onManualConsumeClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.manual_entry_no_qr), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AppColors.textSecondary, modifier = Modifier.padding(start = 4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onManualLoginClick, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.manual_login))
            }
            OutlinedButton(onClick = onManualConsumeClick, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.manual_consume))
            }
        }
    }
}

@Composable
fun LiveIndicator(isLive: Boolean, onToggle: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 0.3f,
        animationSpec = infiniteRepeatable(animation = tween(800), repeatMode = RepeatMode.Reverse),
        label = "pulse"
    )
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isLive) AppColors.success.copy(alpha = 0.1f) else AppColors.textSecondary.copy(alpha = 0.1f)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(if (isLive) AppColors.success.copy(alpha = alpha) else AppColors.textSecondary))
            Text(if (isLive) stringResource(R.string.live_auto_refresh_on) else stringResource(R.string.auto_refresh_off), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (isLive) AppColors.success else AppColors.textSecondary)
            Icon(if (isLive) Icons.Default.Sync else Icons.Default.SyncDisabled, null, modifier = Modifier.size(16.dp), tint = if (isLive) AppColors.success else AppColors.textSecondary)
        }
    }
}

@Composable
fun SummaryCard(homeModel: HomeScreenModel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.total_overview), fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SummaryItem(value = homeModel.totalCountOfBeneficiaries, label = stringResource(R.string.beneficiaries), icon = Icons.Default.People)
                SummaryItem(value = homeModel.totalCountOfMeal, label = stringResource(R.string.total_meals), icon = Icons.Default.Restaurant)
            }
        }
    }
}

@Composable
fun SummaryItem(value: Int, label: String, icon: ImageVector) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        Spacer(modifier = Modifier.height(4.dp))
        AnimatedCounter(targetValue = value, style = TextStyle(fontSize = 32.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
    }
}

@Composable
fun StatisticsGrid(homeModel: HomeScreenModel, guestStats: GuestStats = GuestStats()) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.today_statistics), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(Modifier.weight(1f), stringResource(R.string.logged_in), homeModel.totalLoginMember, stringResource(R.string.members), AppColors.info, Icons.Default.PersonAdd)
            StatCard(Modifier.weight(1f), stringResource(R.string.login_meals), homeModel.totalLoginMeal, stringResource(R.string.meals), AppColors.accent, Icons.Default.Badge)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(Modifier.weight(1f), stringResource(R.string.consumed), homeModel.totalConsumptionMeal, stringResource(R.string.members), AppColors.success, Icons.Default.CheckCircle)
            StatCard(Modifier.weight(1f), stringResource(R.string.meals_served), homeModel.totalConsumedMeal + guestStats.totalMeals, stringResource(R.string.meals), OrangeColor, Icons.Default.RestaurantMenu)
        }
        if (guestStats.totalGuests > 0) {
            GuestStatCard(modifier = Modifier.fillMaxWidth(), guestCount = guestStats.totalGuests, guestMeals = guestStats.totalMeals)
        }
    }
}

@Composable
fun GuestStatCard(modifier: Modifier = Modifier, guestCount: Int, guestMeals: Int) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = OrangeColor.copy(alpha = 0.1f)), shape = RoundedCornerShape(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PersonAdd, null, tint = OrangeColor, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(stringResource(R.string.guests_today), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = OrangeColor)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedCounter(targetValue = guestCount, style = TextStyle(fontSize = 24.sp), fontWeight = FontWeight.Bold, color = OrangeColor)
                    Text(stringResource(R.string.guest), fontSize = 10.sp, color = AppColors.textSecondary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedCounter(targetValue = guestMeals, style = TextStyle(fontSize = 24.sp), fontWeight = FontWeight.Bold, color = OrangeColor)
                    Text(stringResource(R.string.meal), fontSize = 10.sp, color = AppColors.textSecondary)
                }
            }
        }
    }
}

@Composable
fun StatCard(modifier: Modifier = Modifier, title: String, value: Int, subtitle: String, color: Color, icon: ImageVector) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f)), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 12.sp, color = color, fontWeight = FontWeight.Medium)
                Icon(icon, null, modifier = Modifier.size(20.dp), tint = color)
            }
            Spacer(modifier = Modifier.height(8.dp))
            AnimatedCounter(targetValue = value, style = TextStyle(fontSize = 28.sp), fontWeight = FontWeight.Bold, color = color)
            Text(subtitle, fontSize = 12.sp, color = AppColors.textSecondary)
        }
    }
}

@Composable
fun ActionButtonsSection(
    onLoginClick: () -> Unit, onConsumeClick: () -> Unit, onQueueClick: () -> Unit,
    onGuestClick: () -> Unit, onGroupsClick: () -> Unit, onStatisticsClick: () -> Unit,
    showGroups: Boolean = true,
    showStatistics: Boolean = true
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.quick_actions_qr), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionButton(Modifier.weight(1f), stringResource(R.string.login), Icons.Default.QrCodeScanner, stringResource(R.string.scan_qr_login), AppColors.info, onLoginClick)
            ActionButton(Modifier.weight(1f), stringResource(R.string.consume), Icons.Default.QrCodeScanner, stringResource(R.string.scan_qr_serve), AppColors.success, onConsumeClick)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionButton(Modifier.weight(1f), stringResource(R.string.queue), Icons.Default.FormatListNumbered, stringResource(R.string.serve_in_order), AppColors.deepOrange, onQueueClick)
            ActionButton(Modifier.weight(1f), stringResource(R.string.guest), Icons.Default.PersonAdd, stringResource(R.string.serve_to_visitor), OrangeColor, onGuestClick)
        }
        if (showGroups || showStatistics) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (showGroups) {
                    ActionButton(Modifier.weight(1f), stringResource(R.string.groups), Icons.Default.Groups, stringResource(R.string.manage_groups), AppColors.accent, onGroupsClick)
                }
                if (showStatistics) {
                    ActionButton(Modifier.weight(1f), stringResource(R.string.statistics), Icons.Default.BarChart, stringResource(R.string.view_statistics), AppColors.accent, onStatisticsClick)
                }
            }
        }
    }
}

@Composable
fun ActionButton(modifier: Modifier = Modifier, text: String, icon: ImageVector, description: String, color: Color, onClick: () -> Unit) {
    Card(modifier = modifier.bounceClick(onClick), colors = CardDefaults.cardColors(containerColor = color), shape = RoundedCornerShape(16.dp), elevation = CardDefaults.cardElevation(4.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, modifier = Modifier.size(32.dp), tint = Color.White)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(description, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

@Composable
fun CircleWithFraction(numerator: Float, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CircularBar(progress = numerator)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = label, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}


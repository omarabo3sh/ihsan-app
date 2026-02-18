package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import com.darmasr.charity.data.repository.GroupMealStatus
import com.darmasr.charity.data.repository.MemberMealStatus
import com.darmasr.charity.model.*
import com.darmasr.charity.ui.custom_compose.ConsumptionType
import com.darmasr.charity.ui.custom_compose.DialogMode
import com.darmasr.charity.ui.custom_compose.ErrorDialog
import com.darmasr.charity.ui.custom_compose.GroupActionData
import com.darmasr.charity.ui.custom_compose.SuccessDialog
import com.darmasr.charity.ui.custom_compose.UnifiedUserActionDialog
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.AuthViewModel
import com.darmasr.charity.ui.viewmodels.GroupViewModel
import com.darmasr.charity.util.formatDateForDisplay
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode
import kotlinx.coroutines.launch
import com.darmasr.charity.ui.theme.AppColors

private val OrangeColor = AppColors.warning
private val OrangeDark = AppColors.warningDark
private val OrangeLight = AppColors.warningBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupManagementScreen(
    navController: NavHostController,
    groupId: Int,
    autoConsumeUserId: Int = -1,
    viewModel: GroupViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    val coroutineScope = rememberCoroutineScope()

    // ==================== ROLE-BASED PERMISSIONS ====================
    val currentStaff by authViewModel.currentStaff.collectAsState()
    val userRole = currentStaff?.getUserRole()
    val isOwner = userRole == UserRole.OWNER
    val isOwnerOrAdmin = isOwner || userRole == UserRole.ADMIN

    // Permissions:
    // - Owner: Full access (add, remove, consume, update)
    // - Admin: Add, consume, update (NO remove)
    // - User: Consume ONLY
    val canAddMember = isOwnerOrAdmin
    val canRemoveMember = isOwner
    val canUpdateMember = isOwnerOrAdmin

    // Dialog states
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showErrorDialog by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    var showSuccessDialog by remember { mutableStateOf(false) }
    var successMsg by remember { mutableStateOf("") }
    var unifiedDialogMember by remember { mutableStateOf<MemberMealStatus?>(null) }
    var isCheckingStatus by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    val pullToRefreshState = rememberPullToRefreshState()
    var autoConsumeHandled by remember { mutableStateOf(false) }
    var isConsumptionInProgress by remember { mutableStateOf(false) }

    val strUserAlreadyConsumed = stringResource(R.string.user_already_consumed)
    val strUserNotInGroup = stringResource(R.string.user_not_in_group)
    val strQrScanError = stringResource(R.string.qr_scan_error)
    val strCameraPermission = stringResource(R.string.camera_permission_required)
    val strMemberAddedSuccess = stringResource(R.string.member_added_success, "%s")

    LaunchedEffect(groupId) { viewModel.handleEvent(GroupIntent.LoadGroupStatus(groupId)) }

    LaunchedEffect(state, autoConsumeUserId, autoConsumeHandled) {
        if (autoConsumeUserId > 0 && !autoConsumeHandled && state is GroupState.GroupStatus) {
            val currentState = state as GroupState.GroupStatus
            val member = currentState.memberStatuses.find { it.user.odooId == autoConsumeUserId }
            if (member != null) {
                autoConsumeHandled = true
                isCheckingStatus = true
                try {
                    val status = viewModel.checkUserStatusByFullCode(member.user.fullCode ?: "")
                    isCheckingStatus = false
                    if (status.hasConsumed) {
                        Toast.makeText(context, strUserAlreadyConsumed, Toast.LENGTH_LONG).show()
                    } else {
                        unifiedDialogMember = member
                    }
                } catch (e: Exception) {
                    isCheckingStatus = false
                    unifiedDialogMember = member
                }
            } else {
                autoConsumeHandled = true
                Toast.makeText(context, strUserNotInGroup, Toast.LENGTH_LONG).show()
            }
        }
    }

    val addMemberQrLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        if (!canAddMember) return@rememberLauncherForActivityResult
        when (result) {
            is QRResult.QRSuccess -> {
                coroutineScope.launch {
                    viewModel.handleEvent(
                        GroupIntent.AddMemberByNationalId(
                            groupId,
                            result.content.rawValue ?: ""
                        )
                    )
                }
            }

            is QRResult.QRError -> {
                showErrorDialog = true; errorMsg = result.exception.message ?: strQrScanError
            }

            QRResult.QRMissingPermission -> {
                showErrorDialog = true; errorMsg = strCameraPermission
            }

            QRResult.QRUserCanceled -> {}
        }
    }

    val consumeQrLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        when (result) {
            is QRResult.QRSuccess -> {
                val scannedValue = result.content.rawValue ?: ""
                coroutineScope.launch {
                    val currentState = state
                    if (currentState is GroupState.GroupStatus) {
                        val member =
                            currentState.memberStatuses.find { it.user.odooId.toString() == scannedValue || it.user.nationalId == scannedValue }
                        if (member != null) {
                            isCheckingStatus = true
                            try {
                                val status =
                                    viewModel.checkUserStatusByFullCode(member.user.fullCode ?: "")
                                isCheckingStatus = false
                                if (status.hasConsumed) Toast.makeText(
                                    context,
                                    strUserAlreadyConsumed,
                                    Toast.LENGTH_LONG
                                ).show()
                                else {
                                    unifiedDialogMember = member
                                }
                            } catch (e: Exception) {
                                isCheckingStatus = false
                                unifiedDialogMember = member
                            }
                        } else Toast.makeText(context, strUserNotInGroup, Toast.LENGTH_SHORT).show()
                    }
                }
            }

            is QRResult.QRError -> {
                showErrorDialog = true; errorMsg = result.exception.message ?: strQrScanError
            }

            QRResult.QRMissingPermission -> {
                showErrorDialog = true; errorMsg = strCameraPermission
            }

            QRResult.QRUserCanceled -> {}
        }
    }

    LaunchedEffect(state) {
        when (val currentState = state) {
            is GroupState.Error -> {
                isRefreshing = false; isConsumptionInProgress = false; isCheckingStatus =
                    false; showErrorDialog = true; errorMsg = currentState.message
            }

            is GroupState.MemberAdded -> {
                isRefreshing = false; isConsumptionInProgress = false; showSuccessDialog =
                    true; successMsg = strMemberAddedSuccess.replace(
                    "%s",
                    currentState.user.name ?: ""
                ); viewModel.handleEvent(GroupIntent.LoadGroupStatus(groupId))
            }

            is GroupState.MembersUpdated -> {
                isRefreshing = false; isConsumptionInProgress = false; viewModel.handleEvent(
                    GroupIntent.LoadGroupStatus(groupId)
                )
            }

            is GroupState.GroupStatus -> {
                isRefreshing = false; isConsumptionInProgress = false
            }

            is GroupState.PickupSuccess -> {
                isRefreshing = false; isConsumptionInProgress = false; showSuccessDialog =
                    true; successMsg =
                    currentState.message; viewModel.handleEvent(GroupIntent.LoadGroupStatus(groupId))
            }

            is GroupState.ConsumptionSuccess -> {
                isRefreshing = false; isConsumptionInProgress = false; showSuccessDialog =
                    true; successMsg =
                    currentState.message; viewModel.handleEvent(GroupIntent.LoadGroupStatus(groupId))
            }

            else -> {
                isConsumptionInProgress = false
            }
        }
    }

    fun refresh() {
        isRefreshing = true; viewModel.handleEvent(GroupIntent.LoadGroupStatus(groupId))
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.group_management),
                showBack = true,
                onBackClick = { navController.navigateUp() },
                actions = {
                    IconButton(onClick = { consumeQrLauncher.launch(null) }) {
                        Icon(
                            Icons.Default.RestaurantMenu,
                            stringResource(R.string.scan_qr_to_serve)
                        )
                    }
                    if (canAddMember) {
                        IconButton(onClick = {
                            showAddMemberDialog = true
                        }) {
                            Icon(
                                Icons.Default.PersonAdd,
                                stringResource(R.string.add_member_to_group)
                            )
                        }
                    }
                    IconButton(onClick = { refresh() }) {
                        Icon(
                            Icons.Default.Refresh,
                            stringResource(R.string.refresh_data)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { consumeQrLauncher.launch(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                icon = { Icon(Icons.Default.QrCodeScanner, null) },
                text = { Text(stringResource(R.string.scan_and_serve)) })
        }
    ) { padding ->
        when (val currentState = state) {
            is GroupState.Loading -> {
                if (!isCheckingStatus && !isConsumptionInProgress && unifiedDialogMember == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }
                }
            }

            is GroupState.GroupStatus -> {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { refresh() },
                    state = pullToRefreshState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Spacer(modifier = Modifier.height(8.dp)); GroupInfoCard(
                            currentState.group,
                            currentState.members.size,
                            currentState.mealStatus.totalMeals
                        )
                        }
                        item { MealStatusCard(currentState.mealStatus, true) }
                        item {
                            QuickActionsCard(
                                { showAddMemberDialog = true },
                                { consumeQrLauncher.launch(null) },
                                canAddMember
                            )
                        }
                        item {
                            Text(
                                stringResource(
                                    R.string.members_list,
                                    currentState.members.size
                                ), fontSize = 20.sp, fontWeight = FontWeight.Bold
                            )
                        }
                        items(
                            items = currentState.memberStatuses,
                            key = { it.user.odooId }) { memberStatus ->
                            MemberStatusCardWithPhoto(
                                modifier = Modifier.animateItem(),
                                memberStatus = memberStatus,
                                canRemove = canRemoveMember,
                                canUpdate = canUpdateMember,
                                onRemove = {
                                    if (canRemoveMember) coroutineScope.launch {
                                        viewModel.handleEvent(
                                            GroupIntent.RemoveMember(
                                                groupId,
                                                memberStatus.user.odooId
                                            )
                                        )
                                    }
                                }, onConsume = {
                                    coroutineScope.launch {
                                        isCheckingStatus = true
                                        try {
                                            val status = viewModel.checkUserStatusByFullCode(
                                                memberStatus.user.fullCode ?: ""
                                            )
                                            isCheckingStatus = false
                                            if (status.hasConsumed) {
                                                Toast.makeText(
                                                    context,
                                                    strUserAlreadyConsumed,
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } else {
                                                unifiedDialogMember = memberStatus
                                            }
                                        } catch (e: Exception) {
                                            isCheckingStatus = false
                                            unifiedDialogMember = memberStatus
                                        }
                                    }
                                },


                                onUpdate = {
                                    if (canUpdateMember) navController.navigate(
                                        Destination.updateUser(
                                            memberStatus.user.odooId
                                        )
                                    )
                                }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(80.dp)) }
                    }
                }
            }

            else -> {
                if (!isCheckingStatus && !isConsumptionInProgress) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                stringResource(R.string.failed_to_load_group)
                            ); Spacer(Modifier.height(8.dp)); Button(onClick = { refresh() }) {
                            Text(
                                stringResource(R.string.retry)
                            )
                        }
                        }
                    }
                }
            }
        }
    }

    if (isCheckingStatus) {
        AlertDialog(
            onDismissRequest = {},
            title = null,
            text = {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(); Spacer(Modifier.height(16.dp)); Text(
                    stringResource(
                        R.string.checking_status
                    ), textAlign = TextAlign.Center
                )
                }
            },
            confirmButton = {})
    }

    unifiedDialogMember?.let { member ->
        val currentState = state
        if (currentState is GroupState.GroupStatus) {
            UnifiedUserActionDialog(
                user = member.user,
                mode = DialogMode.GroupManagement,
                groupData = GroupActionData(member, currentState.mealStatus, currentState.memberStatuses),
                canEdit = canUpdateMember,
                onConfirm = {},
                onGroupConfirm = { selection ->
                    isConsumptionInProgress = true
                    unifiedDialogMember = null
                    coroutineScope.launch {
                        when (selection.type) {
                            ConsumptionType.OWN_MEALS -> viewModel.handleEvent(
                                GroupIntent.ConsumeOwnMeals(groupId, selection.memberId)
                            )
                            ConsumptionType.ALL_GROUP -> viewModel.handleEvent(
                                GroupIntent.ConsumeAllGroupMeals(groupId, selection.memberId)
                            )
                            ConsumptionType.CUSTOM_AMOUNT -> viewModel.handleEvent(
                                GroupIntent.ConsumeCustomAmount(groupId, selection.memberId, selection.quantity)
                            )
                            ConsumptionType.SELECT_MEMBERS -> viewModel.handleEvent(
                                GroupIntent.ConsumeSelectedMembers(groupId, selection.memberId, selection.selectedMemberIds)
                            )
                        }
                    }
                },
                onUpdateUser = if (canUpdateMember) { { userId: Int ->
                    unifiedDialogMember = null
                    navController.navigate(Destination.updateUser(userId))
                } } else null,
                onDismiss = { unifiedDialogMember = null }
            )
        }
    }

    if (showAddMemberDialog && canAddMember) {
        ImprovedAddMemberDialog(
            { showAddMemberDialog = false },
            { showAddMemberDialog = false; addMemberQrLauncher.launch(null) }) { value, inputType ->
            coroutineScope.launch {
                viewModel.handleEvent(
                    GroupIntent.AddMemberBySearchType(
                        groupId,
                        value,
                        inputType
                    )
                )
            }; showAddMemberDialog = false
        }
    }

    if (showErrorDialog) {
        ErrorDialog(stringResource(R.string.error), errorMsg) {
            showErrorDialog = false; viewModel.handleEvent(GroupIntent.ResetState)
        }
    }
    if (showSuccessDialog) {
        SuccessDialog(stringResource(R.string.success), successMsg) { showSuccessDialog = false }
    }
    if (isConsumptionInProgress) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(); Spacer(Modifier.height(16.dp)); Text(
                    stringResource(
                        R.string.processing
                    )
                )
                }
            }
        }
    }
}
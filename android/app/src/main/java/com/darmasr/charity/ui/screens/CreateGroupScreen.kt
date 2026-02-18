package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.darmasr.charity.R
import com.darmasr.charity.model.GroupIntent
import com.darmasr.charity.model.GroupState
import com.darmasr.charity.ui.custom_compose.ErrorDialog
import com.darmasr.charity.ui.custom_compose.LoadingDialog
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.GroupViewModel
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode
import kotlinx.coroutines.launch
import com.darmasr.charity.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupScreen(
    navController: NavHostController,
    viewModel: GroupViewModel = hiltViewModel()
) {
    var groupName by remember { mutableStateOf(TextFieldValue()) }
    var adminNationalId by remember { mutableStateOf(TextFieldValue()) }
    var showErrorDialog by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    var foundUserName by remember { mutableStateOf<String?>(null) }
    // SPRINT 13B: Store found user's fullCode
    var foundUserFullCode by remember { mutableStateOf<String?>(null) }

    val state by viewModel.state.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    // String resources for Toast messages
    val userNotFoundMsg = stringResource(R.string.user_not_found)
    val cameraPermissionMsg = stringResource(R.string.camera_permission_required)
    val pleaseEnterGroupNameMsg = stringResource(R.string.please_enter_group_name)
    val pleaseScanOrEnterIdMsg = stringResource(R.string.please_scan_or_enter_id)

    // QR Scanner launcher
    val scanQrCodeLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        when (result) {
            is QRResult.QRSuccess -> {
                val scannedValue = result.content.rawValue ?: ""
                adminNationalId = TextFieldValue(scannedValue)
                Toast.makeText(context, context.getString(R.string.scanned_value, scannedValue), Toast.LENGTH_SHORT).show()

                // Try to find user
                coroutineScope.launch {
                    val user = viewModel.findUserByNationalIdOrQr(scannedValue)
                    foundUserName = user?.name
                    // SPRINT 13B: Get fullCode
                    foundUserFullCode = user?.getDisplayCode()
                    if (user == null) {
                        Toast.makeText(context, userNotFoundMsg, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, context.getString(R.string.found_name, user.name), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            is QRResult.QRUserCanceled -> {
                // User cancelled
            }
            is QRResult.QRMissingPermission -> {
                Toast.makeText(context, cameraPermissionMsg, Toast.LENGTH_SHORT).show()
            }
            is QRResult.QRError -> {
                Toast.makeText(context, "${context.getString(R.string.error)}: ${result.exception.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Validate National ID input when it changes
    LaunchedEffect(adminNationalId.text) {
        if (adminNationalId.text.isNotBlank()) {
            val user = viewModel.findUserByNationalIdOrQr(adminNationalId.text)
            foundUserName = user?.name
            // SPRINT 13B: Get fullCode
            foundUserFullCode = user?.getDisplayCode()
        } else {
            foundUserName = null
            foundUserFullCode = null
        }
    }

    LaunchedEffect(state) {
        when (val currentState = state) {
            is GroupState.Error -> {
                showErrorDialog = true
                errorMsg = currentState.message
            }
            is GroupState.GroupCreated -> {
                // Navigate to group management screen
                navController.navigate(
                    Destination.GROUP_MANAGEMENT_SCREEN.replace("{groupId}", currentState.group.groupId.toString())
                ) {
                    popUpTo(Destination.GROUP_LIST_SCREEN) { inclusive = false }
                }
            }
            else -> {}
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.create_group_title),
                showBack = true,
                onBackClick = { navController.navigateUp() }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.create_new_group),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Group Name
            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it },
                label = { Text(stringResource(R.string.group_name)) },
                placeholder = { Text(stringResource(R.string.enter_group_name)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Admin National ID / QR
            Text(
                text = stringResource(R.string.admin_user_you),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = adminNationalId,
                    onValueChange = { adminNationalId = it },
                    label = { Text(stringResource(R.string.national_id_or_user_id)) },
                    placeholder = { Text(stringResource(R.string.scan_qr_or_enter_id)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    supportingText = {
                        // SPRINT 13B: Show both name AND fullCode when found
                        if (foundUserName != null) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = AppColors.success
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = foundUserName!!,
                                        color = AppColors.success,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                if (foundUserFullCode != null) {
                                    Text(
                                        text = stringResource(R.string.code_label, foundUserFullCode!!),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                )

                // QR Scan Button
                FilledTonalButton(
                    onClick = { scanQrCodeLauncher.launch(null) },
                    modifier = Modifier.height(56.dp)
                ) {
                    Icon(
                        Icons.Default.QrCodeScanner,
                        contentDescription = stringResource(R.string.scan_qr)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.admin_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (groupName.text.isBlank()) {
                        showErrorDialog = true
                        errorMsg = pleaseEnterGroupNameMsg
                        return@Button
                    }

                    if (adminNationalId.text.isBlank()) {
                        showErrorDialog = true
                        errorMsg = pleaseScanOrEnterIdMsg
                        return@Button
                    }

                    coroutineScope.launch {
                        viewModel.handleEvent(
                            GroupIntent.CreateGroupWithAdmin(
                                name = groupName.text.trim(),
                                adminNationalIdOrQr = adminNationalId.text.trim()
                            )
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                enabled = groupName.text.isNotBlank() && adminNationalId.text.isNotBlank()
            ) {
                Text(stringResource(R.string.create_group), fontSize = 18.sp)
            }
        }

        // Loading
        if (state is GroupState.Loading) {
            LoadingDialog()
        }

        // Error dialog
        if (showErrorDialog) {
            ErrorDialog(
                title = stringResource(R.string.error),
                message = errorMsg
            ) {
                showErrorDialog = false
                viewModel.handleEvent(GroupIntent.ResetState)
            }
        }
    }
}
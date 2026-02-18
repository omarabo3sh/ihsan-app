package com.darmasr.charity.ui.custom_compose

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.darmasr.charity.R
import com.darmasr.charity.model.AppIntent
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.LoadDataViewModel
import kotlinx.coroutines.launch


@Composable
fun Toolbar(navController: NavHostController, viewModel: LoadDataViewModel = hiltViewModel()) {
    val coroutineScope = rememberCoroutineScope()
    val isArabic by viewModel.isArabic.collectAsState(initial = true)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Start Icons
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                coroutineScope.launch {
                    viewModel.handleEvent(AppIntent.UploadAttendance)
                }
            }) {
                Icon(
                    imageVector = Icons.Default.CloudUpload,
                    contentDescription = stringResource(R.string.upload_attendance)
                )
            }

            // Groups button
            IconButton(onClick = {
                navController.navigate(Destination.GROUP_LIST_SCREEN)
            }) {
                Icon(
                    imageVector = Icons.Default.Groups,
                    contentDescription = stringResource(R.string.groups)
                )
            }
        }

        // End Icons
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Language Toggle Button
            TextButton(onClick = {
                coroutineScope.launch {
                    viewModel.toggleLanguage()
                }
            }) {
                Text(
                    if (isArabic) "EN" else "ع",
                    fontWeight = FontWeight.Bold
                )
            }

            IconButton(onClick = { navController.navigate(Destination.ADD_USER_SCREEN) }) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.add_user)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(onClick = {
                coroutineScope.launch {
                    viewModel.handleEvent(AppIntent.RefreshDataBase)
                }
            }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.refresh)
                )
            }
        }
    }
}
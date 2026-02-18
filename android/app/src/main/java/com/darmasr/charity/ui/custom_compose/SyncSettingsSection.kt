package com.darmasr.charity.ui.custom_compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darmasr.charity.data.sync.BeneficiariesSyncManager
import com.darmasr.charity.data.sync.EndOfDaySyncState

/**
 * Sync Settings Section
 *
 * UI component for controlling sync settings:
 * - Beneficiaries 10-second sync toggle
 * - End of Day sync controls
 * - Sync status display
 * - Manual sync buttons
 */
@Composable
fun SyncSettingsSection(
    isArabic: Boolean,
    // Beneficiaries Sync
    isBeneficiariesSyncEnabled: Boolean,
    beneficiariesSyncState: BeneficiariesSyncManager.SyncState,
    lastBeneficiariesSync: String,
    onToggleBeneficiariesSync: () -> Unit,
    onSyncBeneficiariesNow: () -> Unit,
    // End of Day Sync
    isEodSyncEnabled: Boolean,
    eodSyncState: EndOfDaySyncState,
    nextEodSyncTime: String,
    lastEodSync: String,
    onToggleEodSync: () -> Unit,
    onSyncEodNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Section Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Sync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = if (isArabic) "إعدادات المزامنة" else "Sync Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            HorizontalDivider(modifier = Modifier.padding(bottom = 16.dp))

            // ==================== Beneficiaries Sync ====================
            SyncOptionItem(
                isArabic = isArabic,
                title = if (isArabic) "مزامنة المستفيدين" else "Beneficiaries Sync",
                subtitle = if (isArabic) "مزامنة كل 10 ثواني" else "Sync every 10 seconds",
                icon = Icons.Default.People,
                isEnabled = isBeneficiariesSyncEnabled,
                syncState = beneficiariesSyncState,
                lastSync = lastBeneficiariesSync,
                onToggle = onToggleBeneficiariesSync,
                onSyncNow = onSyncBeneficiariesNow
            )

            Spacer(modifier = Modifier.height(16.dp))

            // ==================== End of Day Sync ====================
            EndOfDaySyncItem(
                isArabic = isArabic,
                isEnabled = isEodSyncEnabled,
                syncState = eodSyncState,
                nextSyncTime = nextEodSyncTime,
                lastSync = lastEodSync,
                onToggle = onToggleEodSync,
                onSyncNow = onSyncEodNow
            )
        }
    }
}

@Composable
private fun SyncOptionItem(
    isArabic: Boolean,
    title: String,
    subtitle: String,
    icon: ImageVector,
    isEnabled: Boolean,
    syncState: BeneficiariesSyncManager.SyncState,
    lastSync: String,
    onToggle: () -> Unit,
    onSyncNow: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Text
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Toggle
            Switch(
                checked = isEnabled,
                onCheckedChange = { onToggle() }
            )
        }

        // Sync Status (when enabled)
        AnimatedVisibility(visible = isEnabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 52.dp, top = 8.dp)
            ) {
                // Status Row
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Status Indicator
                    val (statusColor, statusText) = when (syncState) {
                        BeneficiariesSyncManager.SyncState.IDLE -> Color.Gray to (if (isArabic) "في الانتظار" else "Idle")
                        BeneficiariesSyncManager.SyncState.SYNCING -> MaterialTheme.colorScheme.primary to (if (isArabic) "جاري المزامنة..." else "Syncing...")
                        BeneficiariesSyncManager.SyncState.SUCCESS -> Color(0xFF4CAF50) to (if (isArabic) "تم" else "Synced")
                        BeneficiariesSyncManager.SyncState.ERROR -> Color(0xFFE53935) to (if (isArabic) "خطأ" else "Error")
                    }

                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor
                    )

                    Spacer(modifier = Modifier.width(16.dp))

                    // Last Sync
                    Text(
                        text = if (isArabic) "آخر: $lastSync" else "Last: $lastSync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Sync Now Button
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onSyncNow,
                    enabled = syncState != BeneficiariesSyncManager.SyncState.SYNCING,
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    if (syncState == BeneficiariesSyncManager.SyncState.SYNCING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isArabic) "مزامنة الآن" else "Sync Now",
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun EndOfDaySyncItem(
    isArabic: Boolean,
    isEnabled: Boolean,
    syncState: EndOfDaySyncState,
    nextSyncTime: String,
    lastSync: String,
    onToggle: () -> Unit,
    onSyncNow: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Text
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isArabic) "مزامنة نهاية اليوم" else "End of Day Sync",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (isArabic) "تلقائي الساعة 11 مساءً" else "Auto at 11 PM",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Toggle
            Switch(
                checked = isEnabled,
                onCheckedChange = { onToggle() }
            )
        }

        // Status Details
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, top = 8.dp)
        ) {
            // Next Sync Time (if enabled)
            if (isEnabled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isArabic) "المزامنة القادمة: $nextSyncTime" else "Next sync: $nextSyncTime",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Status Row
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Status Indicator
                val (statusColor, statusText) = when (syncState) {
                    EndOfDaySyncState.IDLE -> Color.Gray to (if (isArabic) "في الانتظار" else "Idle")
                    EndOfDaySyncState.SYNCING -> MaterialTheme.colorScheme.primary to (if (isArabic) "جاري المزامنة..." else "Syncing...")
                    EndOfDaySyncState.SUCCESS -> Color(0xFF4CAF50) to (if (isArabic) "تم" else "Synced")
                    EndOfDaySyncState.ERROR -> Color(0xFFE53935) to (if (isArabic) "خطأ" else "Error")
                }

                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor
                )

                Spacer(modifier = Modifier.width(16.dp))

                // Last Sync
                Text(
                    text = if (isArabic) "آخر: $lastSync" else "Last: $lastSync",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Manual Sync Button
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onSyncNow,
                enabled = syncState != EndOfDaySyncState.SYNCING,
                modifier = Modifier.height(36.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                if (syncState == EndOfDaySyncState.SYNCING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isArabic) "مزامنة الآن" else "Sync Now",
                    fontSize = 14.sp
                )
            }
        }
    }
}

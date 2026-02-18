package com.darmasr.charity.ui.custom_compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darmasr.charity.data.sync.UploadQueueState
import com.darmasr.charity.data.sync.UploadTask
import com.darmasr.charity.data.sync.UploadTaskStatus

private val BlueUpload = Color(0xFF1565C0)
private val GreenDone = Color(0xFF2E7D32)
private val OrangeFail = Color(0xFFE65100)

// ==================== 1. TOOLBAR ICON ====================

/**
 * Compact upload status icon for HomeScreen toolbar.
 * Shows cloud icon with badge count. Hidden when queue empty.
 */
@Composable
fun UploadStatusIcon(
    state: UploadQueueState,
    onClick: () -> Unit
) {
    if (state.isEmpty) return

    val color = when {
        state.hasActiveUploads -> BlueUpload
        state.hasFailures -> OrangeFail
        else -> GreenDone
    }

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.CloudUpload,
            contentDescription = "Upload status",
            modifier = Modifier.size(24.dp),
            tint = color
        )

        // Badge
        val count = if (state.hasActiveUploads) state.uploadingCount
        else if (state.hasFailures) state.failedCount
        else state.completedCount

        if (count > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(color),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (count > 99) "99" else "$count",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // Progress ring for active uploads
        if (state.hasActiveUploads) {
            CircularProgressIndicator(
                modifier = Modifier.size(32.dp),
                color = color.copy(alpha = 0.3f),
                strokeWidth = 2.dp
            )
        }
    }
}

// ==================== 2. EXPANDABLE DETAIL CARD ====================

/**
 * Expandable upload status card.
 *
 * Collapsed: "↻ Uploading 3 images...    ▼  [✕]"
 * Expanded:  Shows per-task rows with retry/dismiss
 */
@Composable
fun UploadStatusCard(
    state: UploadQueueState,
    isArabic: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onRetryAll: () -> Unit,
    onRetrySingle: (String) -> Unit,
    onDismiss: () -> Unit,
    onDismissSingle: (String) -> Unit
) {
    AnimatedVisibility(
        visible = !state.isEmpty,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        val bgColor = when {
            state.hasActiveUploads -> BlueUpload.copy(alpha = 0.06f)
            state.hasFailures -> OrangeFail.copy(alpha = 0.06f)
            else -> GreenDone.copy(alpha = 0.06f)
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(),
            shape = RoundedCornerShape(12.dp),
            color = bgColor,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {

                // ── Header row ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleExpand)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Status icon
                    when {
                        state.hasActiveUploads -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = BlueUpload,
                                strokeWidth = 2.dp
                            )
                        }
                        state.hasFailures -> Icon(Icons.Default.Warning, null, Modifier.size(16.dp), tint = OrangeFail)
                        else -> Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp), tint = GreenDone)
                    }

                    // Summary text
                    val (summaryText, summaryColor) = buildSummaryText(state, isArabic)
                    Text(
                        text = summaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = summaryColor,
                        modifier = Modifier.weight(1f)
                    )

                    // Expand/collapse
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = summaryColor.copy(alpha = 0.6f)
                    )

                    // Retry all (only if failures + not active)
                    if (state.hasFailures && !state.hasActiveUploads) {
                        IconButton(onClick = onRetryAll, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Refresh, null, Modifier.size(14.dp), tint = OrangeFail)
                        }
                    }

                    // Dismiss (only if not active)
                    if (!state.hasActiveUploads) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            val tint = if (state.hasFailures) OrangeFail else GreenDone
                            Icon(Icons.Default.Close, null, Modifier.size(14.dp), tint = tint.copy(alpha = 0.5f))
                        }
                    }
                }

                // ── Expanded detail list ──
                AnimatedVisibility(visible = expanded) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            color = Color.Gray.copy(alpha = 0.15f)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            state.tasks.forEach { task ->
                                TaskRow(
                                    task = task,
                                    isArabic = isArabic,
                                    onRetry = { onRetrySingle(task.fullCode) },
                                    onDismiss = { onDismissSingle(task.fullCode) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskRow(
    task: UploadTask,
    isArabic: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val (statusColor, statusIcon) = when (task.status) {
        UploadTaskStatus.UPLOADING -> BlueUpload to null
        UploadTaskStatus.COMPLETED -> GreenDone to Icons.Default.CheckCircle
        UploadTaskStatus.FAILED -> OrangeFail to Icons.Default.Warning
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Status icon
        if (task.status == UploadTaskStatus.UPLOADING) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                color = statusColor,
                strokeWidth = 1.5.dp
            )
        } else {
            Icon(statusIcon!!, null, Modifier.size(12.dp), tint = statusColor)
        }

        // Code
        Text(
            text = task.fullCode,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = statusColor
        )

        // Image count
        Icon(Icons.Default.Image, null, Modifier.size(10.dp), tint = statusColor.copy(alpha = 0.5f))
        Text(
            text = "${task.imageCount}",
            fontSize = 10.sp,
            color = statusColor.copy(alpha = 0.5f)
        )

        Spacer(Modifier.weight(1f))

        // Error text
        if (task.status == UploadTaskStatus.FAILED) {
            Text(
                text = if (isArabic) "فشل" else "Failed",
                fontSize = 10.sp,
                color = OrangeFail.copy(alpha = 0.7f)
            )
        }

        // Retry button (failed only)
        if (task.status == UploadTaskStatus.FAILED) {
            IconButton(onClick = onRetry, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Default.Refresh, null, Modifier.size(12.dp), tint = OrangeFail)
            }
        }

        // Dismiss single (not active)
        if (task.status != UploadTaskStatus.UPLOADING) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Default.Close, null, Modifier.size(10.dp), tint = statusColor.copy(alpha = 0.4f))
            }
        }
    }
}

private fun buildSummaryText(state: UploadQueueState, isArabic: Boolean): Pair<String, Color> {
    return when {
        state.hasActiveUploads -> {
            val total = state.totalCount
            val text = if (total == 1) {
                if (isArabic) "جاري رفع الصور..." else "Uploading images..."
            } else {
                val done = state.completedCount + state.failedCount
                if (isArabic) "جاري رفع الصور... ($done/$total)" else "Uploading... ($done/$total)"
            }
            text to BlueUpload
        }
        state.hasFailures -> {
            val n = state.failedCount
            val text = if (isArabic) "فشل رفع $n" else "$n failed"
            text to OrangeFail
        }
        else -> {
            val n = state.completedCount
            val text = if (isArabic) "تم رفع $n صور ✅" else "$n uploaded ✅"
            text to GreenDone
        }
    }
}
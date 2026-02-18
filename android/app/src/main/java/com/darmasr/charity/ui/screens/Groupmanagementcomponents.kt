package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.theme.AnimatedCounter
import com.darmasr.charity.ui.theme.bounceClick
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.darmasr.charity.R
import com.darmasr.charity.data.repository.GroupMealStatus
import com.darmasr.charity.data.repository.MemberMealStatus
import com.darmasr.charity.model.GroupEntity
import com.darmasr.charity.util.formatDateForDisplay
import com.darmasr.charity.ui.theme.AppColors

private val OrangeColor = AppColors.warning

/**
 * Member Status Card WITH PHOTO - Permission-based buttons
 */
@Composable
fun MemberStatusCardWithPhoto(
    modifier: Modifier = Modifier,
    memberStatus: MemberMealStatus,
    canRemove: Boolean = true,
    canUpdate: Boolean = true,
    onRemove: () -> Unit,
    onConsume: () -> Unit,
    onUpdate: () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth().clickable { if (!memberStatus.hasCollectedOwnMeal) onConsume() },
        colors = CardDefaults.cardColors(containerColor = if (memberStatus.hasCollectedOwnMeal) AppColors.successBg else MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(if (memberStatus.hasCollectedOwnMeal) AppColors.success else AppColors.textSecondary))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(50.dp).clip(CircleShape).background(Color.LightGray.copy(alpha = 0.5f)).border(1.dp, if (memberStatus.user.image.isNullOrEmpty()) OrangeColor else AppColors.textSecondary, CircleShape), contentAlignment = Alignment.Center) {
                if (!memberStatus.user.image.isNullOrEmpty()) AsyncImage(memberStatus.user.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(Icons.Default.Person, null, Modifier.size(24.dp), tint = AppColors.textSecondary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(memberStatus.user.name ?: stringResource(R.string.unknown), fontWeight = FontWeight.Medium, fontSize = 16.sp)
                Text("${memberStatus.user.getDisplayCode()} • ${stringResource(R.string.meals)}: ${memberStatus.mealCount}", fontSize = 12.sp, color = AppColors.textSecondary)
                if (memberStatus.hasCollectedOwnMeal) {
                    Text(stringResource(R.string.delivered_by, memberStatus.collectedByUserName ?: stringResource(R.string.unknown)), fontSize = 12.sp, color = AppColors.success)
                    memberStatus.collectedAt?.let { Text(formatDateForDisplay(it), fontSize = 11.sp, color = AppColors.textSecondary) }
                }
            }
            if (canUpdate) IconButton(onClick = onUpdate, Modifier.size(32.dp)) { Icon(Icons.Default.Edit, stringResource(R.string.update_user), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
            if (canRemove) IconButton(onClick = onRemove) { Icon(Icons.Default.RemoveCircle, stringResource(R.string.remove_from_group), tint = AppColors.errorBright) }
        }
    }
}

@Composable
fun QuickActionsCard(onAddMember: () -> Unit, onScanConsume: () -> Unit, canAddMember: Boolean = true) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.quick_actions), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AppColors.textSecondary)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (canAddMember) QuickActionButton(Modifier.weight(1f), Icons.Default.PersonAdd, stringResource(R.string.add_member), stringResource(R.string.qr_or_manual), AppColors.info, onAddMember)
                QuickActionButton(if (canAddMember) Modifier.weight(1f) else Modifier.fillMaxWidth(), Icons.Default.QrCodeScanner, stringResource(R.string.serve_meal), stringResource(R.string.scan_to_serve), AppColors.success, onScanConsume)
            }
        }
    }
}

@Composable
fun QuickActionButton(modifier: Modifier = Modifier, icon: ImageVector, title: String, description: String, color: Color, onClick: () -> Unit) {
    Card(modifier = modifier.bounceClick(onClick), colors = CardDefaults.cardColors(containerColor = color), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(description, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

@Composable
fun ImprovedAddMemberDialog(onDismiss: () -> Unit, onAddByQr: () -> Unit, onAddManually: (String, InputType) -> Unit) {
    var inputValue by remember { mutableStateOf("") }
    var inputType by remember { mutableStateOf(InputType.USER_ID) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.PersonAdd, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp)) },
        title = { Text(stringResource(R.string.add_member_to_group_title), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Card(onClick = onAddByQr, Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.QrCodeScanner, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Column(Modifier.weight(1f)) { Text(stringResource(R.string.scan_qr_code), fontWeight = FontWeight.Bold, fontSize = 16.sp); Text(stringResource(R.string.fast_and_easy), fontSize = 12.sp, color = AppColors.textSecondary) }
                        Icon(Icons.Default.ChevronRight, null, tint = AppColors.textSecondary)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { HorizontalDivider(Modifier.weight(1f)); Text("  ${stringResource(R.string.or)}  ", fontSize = 12.sp, color = AppColors.textSecondary); HorizontalDivider(Modifier.weight(1f)) }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.manual_entry), fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.Start))
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(inputType == InputType.USER_ID, { inputType = InputType.USER_ID }, { Text(stringResource(R.string.user_code), fontSize = 12.sp) }, leadingIcon = { Icon(Icons.Default.Badge, null, Modifier.size(16.dp)) })
                    FilterChip(inputType == InputType.NATIONAL_ID, { inputType = InputType.NATIONAL_ID }, { Text(stringResource(R.string.national_id), fontSize = 12.sp) }, leadingIcon = { Icon(Icons.Default.CreditCard, null, Modifier.size(16.dp)) })
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { inputValue = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            if (inputType == InputType.USER_ID)
                                stringResource(R.string.enter_user_code)
                            else
                                stringResource(R.string.enter_national_id)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            if (inputType == InputType.USER_ID) Icons.Default.Badge else Icons.Default.CreditCard,
                            contentDescription = null
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = when (inputType) {
                            InputType.USER_ID -> KeyboardType.Text
                            InputType.NATIONAL_ID -> KeyboardType.Number
                        }
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = { Button(onClick = { if (inputValue.isNotBlank()) onAddManually(inputValue.trim(), inputType) }, enabled = inputValue.isNotBlank()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

enum class InputType { USER_ID, NATIONAL_ID }

@Composable
fun GroupInfoCard(group: GroupEntity, memberCount: Int, totalMeals: Int = 0) {
    Card(Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(4.dp), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(group.name, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column { Text("$memberCount", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Text(stringResource(R.string.members_count), fontSize = 14.sp, color = AppColors.textSecondary) }
                Column { Text("$totalMeals", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Text(stringResource(R.string.total_meals), fontSize = 14.sp, color = AppColors.textSecondary) }
            }
        }
    }
}

@Composable
fun MealStatusCard(mealStatus: GroupMealStatus, isLive: Boolean = false) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.todays_meal_status), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (isLive) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Box(Modifier.size(8.dp).clip(CircleShape).background(AppColors.success)); Text(stringResource(R.string.live), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AppColors.success) }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                MealStatItem(mealStatus.totalMeals, stringResource(R.string.total), MaterialTheme.colorScheme.onPrimaryContainer)
                MealStatItem(mealStatus.collectedMeals, stringResource(R.string.delivered), AppColors.success)
                MealStatItem(mealStatus.remainingMeals, stringResource(R.string.remaining), AppColors.deepOrange)
            }
            if (mealStatus.totalMeals > 0) { Spacer(Modifier.height(12.dp)); LinearProgressIndicator({ mealStatus.collectedMeals.toFloat() / mealStatus.totalMeals }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) }
        }
    }
}

@Composable
fun MealStatItem(value: Int, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedCounter(targetValue = value, style = androidx.compose.ui.text.TextStyle(fontSize = 32.sp), fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 14.sp)
    }
}
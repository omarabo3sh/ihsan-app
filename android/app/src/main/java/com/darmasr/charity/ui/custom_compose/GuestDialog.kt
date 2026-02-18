package com.darmasr.charity.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darmasr.charity.data.repository.RepeatGuestInfo
import com.darmasr.charity.ui.theme.AppColors

/**
 * FIXED GuestServeDialog:
 * - Phone: optional but if entered must be exactly 11 digits
 * - Promote button: shows when phone is entered AND guest is repeat (any visits)
 * - Name auto-fills from repeat guest info
 * - Shows collected by info (staff name)
 */
@Composable
fun GuestServeDialog(
    repeatGuestInfo: RepeatGuestInfo?,
    onPhoneChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (name: String?, mealCount: Int, phone: String?) -> Unit,
    onPromote: ((phone: String, name: String?, mealCount: Int) -> Unit)? = null,
    staffName: String? = null
) {
    var phoneNumber by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var mealCount by remember { mutableIntStateOf(1) }

    // Phone validation: empty is OK, but if entered must be exactly 11 digits
    val phoneIsValid = phoneNumber.isBlank() || phoneNumber.length == 11
    val phoneHasError = phoneNumber.isNotBlank() && phoneNumber.length != 11
    val canServe = phoneIsValid  // Can serve if phone is empty or exactly 11
    // Promote: phone must be 11 digits AND repeat guest detected
    val canPromote = onPromote != null && phoneNumber.length == 11 && repeatGuestInfo != null

    // Auto-fill name if repeat guest
    LaunchedEffect(repeatGuestInfo) {
        if (repeatGuestInfo != null && name.isBlank()) {
            name = repeatGuestInfo.lastVisitName
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.PersonAdd,
                contentDescription = null,
                tint = AppColors.warning,
                modifier = Modifier.size(48.dp)
            )
        },
        title = {
            Text(
                "تسليم وجبة لضيف",
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Phone Number (Optional - but must be 11 digits if entered)
                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { input ->
                        // Only allow digits, max 11
                        val filtered = input.filter { it.isDigit() }.take(11)
                        phoneNumber = filtered
                        if (filtered.length == 11) {
                            onPhoneChanged(filtered)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("رقم الهاتف (اختياري)") },
                    placeholder = { Text("01xxxxxxxxx") },
                    leadingIcon = {
                        Icon(Icons.Default.Phone, contentDescription = null)
                    },
                    trailingIcon = {
                        if (phoneNumber.isNotBlank()) {
                            if (phoneNumber.length == 11) {
                                Icon(Icons.Default.CheckCircle, null, tint = AppColors.success)
                            } else {
                                Text(
                                    "${phoneNumber.length}/11",
                                    fontSize = 11.sp,
                                    color = AppColors.deepOrange
                                )
                            }
                        }
                    },
                    isError = phoneHasError,
                    supportingText = if (phoneHasError) {
                        { Text("يجب أن يكون 11 رقم", color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                // Repeat Guest Info + Promote Button
                if (repeatGuestInfo != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = AppColors.warningBg
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.History,
                                    contentDescription = null,
                                    tint = AppColors.warning,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "ضيف متكرر",
                                        fontWeight = FontWeight.Bold,
                                        color = AppColors.warningDark,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        "${repeatGuestInfo.lastVisitName} - ${repeatGuestInfo.totalVisits} زيارة",
                                        fontSize = 12.sp,
                                        color = AppColors.warningDark
                                    )
                                    if (repeatGuestInfo.totalMeals > 0) {
                                        Text(
                                            "إجمالي الوجبات: ${repeatGuestInfo.totalMeals}",
                                            fontSize = 11.sp,
                                            color = AppColors.warningDark
                                        )
                                    }
                                }
                            }

                            // Promote button: shows when phone is valid 11 digits AND repeat guest
                            if (canPromote) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        onPromote!!(
                                            phoneNumber.ifBlank { repeatGuestInfo.phoneNumber },
                                            name.takeIf { it.isNotBlank() } ?: repeatGuestInfo.lastVisitName,
                                            mealCount
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AppColors.success
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Upgrade,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "ترقية لمستفيد",
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Name (Optional)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("الاسم (اختياري)") },
                    placeholder = { Text("سيتم توليده تلقائياً") },
                    leadingIcon = {
                        Icon(Icons.Default.Person, contentDescription = null)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                // Meal Count
                Text(
                    "عدد الوجبات",
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 8.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = { if (mealCount > 1) mealCount-- },
                        enabled = mealCount > 1
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = "Decrease",
                            tint = if (mealCount > 1) MaterialTheme.colorScheme.primary else AppColors.textSecondary
                        )
                    }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = mealCount.toString(),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    IconButton(
                        onClick = { if (mealCount < 10) mealCount++ },
                        enabled = mealCount < 10
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Increase",
                            tint = if (mealCount < 10) MaterialTheme.colorScheme.primary else AppColors.textSecondary
                        )
                    }
                }

                // Collected By (staff info display)
                if (!staffName.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Badge,
                            contentDescription = null,
                            tint = AppColors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "بواسطة: $staffName",
                            fontSize = 12.sp,
                            color = AppColors.textSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name.takeIf { it.isNotBlank() },
                        mealCount,
                        phoneNumber.takeIf { it.length == 11 }  // Only pass phone if valid 11 digits
                    )
                },
                enabled = canServe,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.warning
                )
            ) {
                Icon(Icons.Default.CheckCircle, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("تسليم وجبة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
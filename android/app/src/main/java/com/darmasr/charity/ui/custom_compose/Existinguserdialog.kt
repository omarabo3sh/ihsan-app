package com.darmasr.charity.ui.custom_compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.darmasr.charity.R
import com.darmasr.charity.model.BeneficiaryEntity

/**
 * Dialog to show existing user details when a duplicate is found
 * (by national ID, phone, or code)
 */
@Composable
fun ExistingUserDialog(
    user: BeneficiaryEntity,
    source: String,
    onDismiss: () -> Unit,
    onEditUser: () -> Unit
) {
    val sourceText = when (source) {
        "nationalId" -> stringResource(R.string.national_id)
        "phone" -> stringResource(R.string.phone)
        "code" -> stringResource(R.string.code_number)
        else -> source
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.PersonSearch,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = Color(0xFFFF9800)
            )
        },
        title = { Text(stringResource(R.string.user_already_exists)) },
        text = {
            Column {
                Text(stringResource(R.string.found_existing_user_with, sourceText))
                Spacer(modifier = Modifier.height(12.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        // Name
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color(0xFFFF9800)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "${stringResource(R.string.name_label)}: ${user.name ?: "-"}",
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Code
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Badge,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color(0xFFFF9800)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${stringResource(R.string.code_number)}: ${user.getDisplayCode()}")
                        }

                        // National ID
                        user.nationalId?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.CreditCard,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color(0xFFFF9800)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("${stringResource(R.string.national_id)}: $it")
                            }
                        }

                        // Phone
                        user.phoneNumber?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Phone,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color(0xFFFF9800)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("${stringResource(R.string.phone)}: $it")
                            }
                        }

                        // Branch
                        user.branchName?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Business,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color(0xFFFF9800)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("${stringResource(R.string.branch)}: $it")
                            }
                        }

                        // Meals
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Restaurant,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color(0xFFFF9800)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${stringResource(R.string.meals)}: ${user.count}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onEditUser) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.edit_this_user))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}
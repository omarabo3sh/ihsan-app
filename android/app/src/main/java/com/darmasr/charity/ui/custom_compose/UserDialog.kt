
package com.darmasr.charity.ui.custom_compose

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.darmasr.charity.R
import com.darmasr.charity.model.BeneficiaryEntity

@Composable
fun ProfileDialog(
    context: Context,
    user: BeneficiaryEntity,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Profile Photo
                item {
                    AsyncImage(
                        model = user.image?.ifEmpty { "https://via.placeholder.com/200" }
                            ?: "https://via.placeholder.com/200",
                        contentDescription = "Profile Photo",
                        modifier = Modifier
                            .size(120.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }

                // Name
                item {
                    Text(
                        text = user.name ?: stringResource(R.string.unknown),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                // SPRINT 13B: Show fullCode prominently
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = user.getDisplayCode(),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // User Details
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // SPRINT 13B: Show fullCode instead of just User ID
                            DetailRowInDialog(
                                icon = Icons.Default.Badge,
                                label = stringResource(R.string.code_number),
                                value = user.getDisplayCode()
                            )

                            // National ID
                            if (!user.nationalId.isNullOrEmpty()) {
                                DetailRowInDialog(
                                    icon = Icons.Default.CreditCard,
                                    label = stringResource(R.string.national_id),
                                    value = user.nationalId!!
                                )
                            }

                            // Phone Number
                            if (!user.phoneNumber.isNullOrEmpty()) {
                                DetailRowInDialog(
                                    icon = Icons.Default.Phone,
                                    label = stringResource(R.string.phone),
                                    value = user.phoneNumber!!
                                )
                            }

                            // Meal Count
                            DetailRowInDialog(
                                icon = Icons.Default.Restaurant,
                                label = stringResource(R.string.meal_count),
                                value = "${user.count} ${stringResource(R.string.meals)}"
                            )

                            // Branch
                            if (!user.branchName.isNullOrEmpty()) {
                                DetailRowInDialog(
                                    icon = Icons.Default.Business,
                                    label = stringResource(R.string.branch),
                                    value = user.branchName!!
                                )
                            }

                            // Group Status
                            DetailRowInDialog(
                                icon = Icons.Default.Group,
                                label = stringResource(R.string.group),
                                value = if (user.groupId != null && !user.groupName.isNullOrEmpty()) {
                                    user.groupName!!
                                } else {
                                    stringResource(R.string.no_group)
                                }
                            )
                        }
                    }
                }

                // ID Card Photo (if available)
                if (!user.idCardImage.isNullOrEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                stringResource(R.string.id_card_photo),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                AsyncImage(
                                    model = user.idCardImage,
                                    contentDescription = "ID Card Photo",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }

                // Action Buttons
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.confirm))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRowInDialog(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

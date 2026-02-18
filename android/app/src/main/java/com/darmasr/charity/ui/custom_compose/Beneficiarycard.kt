package com.darmasr.charity.ui.custom_compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.darmasr.charity.model.BeneficiaryEntity

/**
 * Reusable beneficiary card with expandable details and optional edit.
 *
 * Usage:
 *   BeneficiaryCard(user = user, isArabic = true, onEdit = { navController.navigate(...) })
 *   BeneficiaryCard(user = user, isArabic = false) // read-only, no edit
 */
@Composable
fun BeneficiaryCard(
    modifier: Modifier = Modifier,
    user: BeneficiaryEntity,
    isArabic: Boolean,
    onEdit: ((Int) -> Unit)? = null,
    initiallyExpanded: Boolean = false
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // ==================== HEADER ROW ====================
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Photo
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (!user.image.isNullOrEmpty()) {
                        AsyncImage(
                            model = user.image,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            Icons.Default.Person, null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                // Name + Code + Branch
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.name ?: "—",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = user.fullCode,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (!user.branchName.isNullOrEmpty()) {
                            Spacer(Modifier.width(6.dp))
                            Text(user.branchName!!, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // Meal count badge
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(
                            "${user.count}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                // Expand indicator
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ==================== EXPANDED DETAILS ====================
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(modifier = Modifier.padding(bottom = 10.dp))

                    // Info grid
                    if (!user.phoneNumber.isNullOrEmpty()) {
                        DetailRow(
                            icon = Icons.Default.Phone,
                            label = if (isArabic) "الهاتف" else "Phone",
                            value = user.phoneNumber!!
                        )
                    }
                    if (!user.nationalId.isNullOrEmpty()) {
                        DetailRow(
                            icon = Icons.Default.CreditCard,
                            label = if (isArabic) "الرقم القومي" else "National ID",
                            value = user.nationalId!!
                        )
                    }
                    if (!user.job.isNullOrEmpty()) {
                        DetailRow(
                            icon = Icons.Default.Work,
                            label = if (isArabic) "الوظيفة" else "Job",
                            value = user.job!!
                        )
                    }
                    if (user.groupName != null) {
                        DetailRow(
                            icon = Icons.Default.Groups,
                            label = if (isArabic) "المجموعة" else "Group",
                            value = user.groupName!!
                        )
                    }
                    DetailRow(
                        icon = Icons.Default.Restaurant,
                        label = if (isArabic) "عدد الوجبات" else "Meals",
                        value = "${user.count}"
                    )
                    if (!user.addedByName.isNullOrEmpty()) {
                        DetailRow(
                            icon = Icons.Default.PersonAdd,
                            label = if (isArabic) "أضافه" else "Added by",
                            value = "${user.addedByName}${if (!user.addedAt.isNullOrEmpty()) " • ${user.addedAt}" else ""}"
                        )
                    }
                    if (!user.updatedByName.isNullOrEmpty()) {
                        DetailRow(
                            icon = Icons.Default.Update,
                            label = if (isArabic) "آخر تعديل" else "Updated by",
                            value = "${user.updatedByName}${if (!user.updatedAt.isNullOrEmpty()) " • ${user.updatedAt}" else ""}"
                        )
                    }

                    // ID Card image
                    if (!user.idCardImage.isNullOrEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (isArabic) "صورة البطاقة" else "ID Card",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        AsyncImage(
                            model = user.idCardImage,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }

                    // Edit button
                    if (onEdit != null) {
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onEdit(user.odooId) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isArabic) "تعديل البيانات" else "Edit")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(80.dp)
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
package com.darmasr.charity.ui.custom_compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.darmasr.charity.R
import com.darmasr.charity.model.BranchEntity
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.ui.theme.AppColors

/**
 * Staff List Item Component
 * Sprint 14: Branch & Role Enforcement
 *
 * FIXED:
 * - Handle nullable getUserRole() with default USER
 * - Show Reactivate icon for inactive staff
 *
 * Displays staff information in a card format with:
 * - Avatar with initials
 * - Name (English and Arabic)
 * - Role badge with color coding
 * - Branch assignment
 * - Active/Inactive status
 * - Edit and Deactivate/Reactivate buttons
 */
@Composable
fun StaffListItem(
    staff: StaffEntity,
    canEdit: Boolean,
    canDeactivate: Boolean,
    isCurrentUser: Boolean,
    onEditClick: () -> Unit,
    onDeactivateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // FIXED: Handle nullable getUserRole() with default USER
    val role = staff.getUserRole() ?: UserRole.USER

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (staff.isActive) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            StaffAvatar(
                name = staff.displayName,
                role = role,
                isActive = staff.isActive
            )

            Spacer(modifier = Modifier.width(12.dp))

            // Info Column
            Column(
                modifier = Modifier.weight(1f)
            ) {
                // Name Row with Role Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Display Name
                    Text(
                        text = staff.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (staff.isActive) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        },
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    // Role Badge
                    RoleBadge(role = role)

                    // Current User Indicator
                    if (isCurrentUser) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "(أنت)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Arabic Name (if different)
                staff.displayNameAr?.let { nameAr ->
                    if (nameAr != staff.displayName && nameAr.isNotBlank()) {
                        Text(
                            text = nameAr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Branch Info
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = staff.branchName ?: stringResource(R.string.no_branch_assigned),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Username
                Text(
                    text = "@${staff.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Inactive Badge
                if (!staff.isActive) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = stringResource(R.string.inactive),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Action Buttons
            if (canEdit || canDeactivate) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (canEdit) {
                        IconButton(
                            onClick = onEditClick,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.edit),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (canDeactivate) {
                        IconButton(
                            onClick = onDeactivateClick,
                            modifier = Modifier.size(40.dp)
                        ) {
                            // FIXED: Show different icon for reactivate vs deactivate
                            Icon(
                                imageVector = if (staff.isActive) {
                                    Icons.Outlined.Delete
                                } else {
                                    Icons.Outlined.Refresh  // Reactivate icon
                                },
                                contentDescription = if (staff.isActive) {
                                    stringResource(R.string.deactivate)
                                } else {
                                    stringResource(R.string.reactivate)
                                },
                                tint = if (staff.isActive) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    AppColors.success  // Green for reactivate
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Staff Avatar with initials
 */
@Composable
private fun StaffAvatar(
    name: String,
    role: UserRole,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val initials = name.split(" ")
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifEmpty { "?" }

    val backgroundColor = when (role) {
        UserRole.OWNER -> AppColors.accent // Indigo
        UserRole.ADMIN -> AppColors.info // Cyan
        UserRole.USER -> AppColors.success  // Emerald
    }.let { if (isActive) it else it.copy(alpha = 0.4f) }

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        // Owner star badge
        if (role == UserRole.OWNER) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(AppColors.gold), // Amber
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    modifier = Modifier.size(10.dp),
                    tint = Color.White
                )
            }
        }
    }
}

/**
 * Role Badge Component
 */
@Composable
fun RoleBadge(
    role: UserRole,
    modifier: Modifier = Modifier
) {
    val (backgroundColor, textColor, text) = when (role) {
        UserRole.OWNER -> Triple(
            AppColors.accent.copy(alpha = 0.15f),
            AppColors.accent,
            stringResource(R.string.role_owner)
        )
        UserRole.ADMIN -> Triple(
            AppColors.info.copy(alpha = 0.15f),
            AppColors.info,
            stringResource(R.string.role_admin)
        )
        UserRole.USER -> Triple(
            AppColors.success.copy(alpha = 0.15f),
            AppColors.success,
            stringResource(R.string.role_user)
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = backgroundColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = textColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/**
 * Role Selector Component for Edit Dialog
 */
@Composable
fun RoleSelectorCard(
    selectedRole: UserRole,
    onRoleSelected: (UserRole) -> Unit,
    isOwnerDisabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.select_role),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        UserRole.entries.forEach { role ->
            val isEnabled = !(role == UserRole.OWNER && isOwnerDisabled)

            RoleOptionItem(
                role = role,
                isSelected = selectedRole == role,
                isEnabled = isEnabled,
                onClick = { if (isEnabled) onRoleSelected(role) }
            )

            if (role != UserRole.entries.last()) {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun RoleOptionItem(
    role: UserRole,
    isSelected: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit
) {
    val (description, descriptionAr) = when (role) {
        UserRole.OWNER -> "Full access to all branches and settings" to "وصول كامل لجميع الفروع والإعدادات"
        UserRole.ADMIN -> "Manage branch operations" to "إدارة عمليات الفرع"
        UserRole.USER -> "Basic operations only" to "العمليات الأساسية فقط"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isEnabled, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            !isEnabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            else -> MaterialTheme.colorScheme.surface
        },
        border = if (isSelected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoleBadge(role = role)

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isEnabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    }
                )
                Text(
                    text = descriptionAr,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isEnabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    }
                )
            }
        }
    }
}

/**
 * Branch Selector Component for Edit Dialog
 */
@Composable
fun BranchSelectorCard(
    branches: List<BranchEntity>,
    selectedBranchId: String?,
    onBranchSelected: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.select_branch),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        if (branches.isEmpty()) {
            Text(
                text = stringResource(R.string.no_branches_available),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            branches.forEach { branch ->
                BranchOptionItem(
                    branch = branch,
                    isSelected = selectedBranchId == branch.branchId,
                    onClick = { onBranchSelected(branch.branchId, branch.name) }
                )

                if (branch != branches.last()) {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun BranchOptionItem(
    branch: BranchEntity,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = if (isSelected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.LocationOn,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = branch.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                )
                branch.nameAr?.let { nameAr ->
                    if (nameAr.isNotBlank()) {
                        Text(
                            text = nameAr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                // Show code range if available
                if (branch.codeRangeStart > 0 && branch.codeRangeEnd > 0) {
                    Text(
                        text = "Code: ${branch.codeRangeStart} - ${branch.codeRangeEnd}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}
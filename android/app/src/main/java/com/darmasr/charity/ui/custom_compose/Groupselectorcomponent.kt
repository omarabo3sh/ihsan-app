package com.darmasr.charity.ui.custom_compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darmasr.charity.R
import com.darmasr.charity.model.GroupEntity

/**
 * Reusable Group Selector Dropdown
 * Used in AddUserScreen, UpdateUserScreen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupSelector(
    modifier: Modifier = Modifier,
    selectedGroup: GroupEntity?,
    groups: List<GroupEntity>,
    isLoading: Boolean,
    onGroupSelected: (GroupEntity?) -> Unit,
    onCreateNewGroup: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.group_optional),
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { if (enabled && !isLoading) expanded = it }
        ) {
            OutlinedTextField(
                value = selectedGroup?.name ?: stringResource(R.string.no_group),
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled),
                label = { Text(stringResource(R.string.group)) },
                leadingIcon = {
                    Icon(
                        imageVector = if (selectedGroup != null) Icons.Default.Group else Icons.Default.GroupRemove,
                        contentDescription = null,
                        tint = if (selectedGroup != null) MaterialTheme.colorScheme.primary else Color.Gray
                    )
                },
                trailingIcon = {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    }
                },
                shape = RoundedCornerShape(12.dp)
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                // No Group option
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.GroupRemove,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = Color.Gray
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(stringResource(R.string.no_group), color = Color.Gray)
                        }
                    },
                    onClick = {
                        onGroupSelected(null)
                        expanded = false
                    },
                    leadingIcon = {
                        if (selectedGroup == null) {
                            Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                )

                if (groups.isNotEmpty()) {
                    HorizontalDivider()
                }

                // Group list
                groups.forEach { group ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Group,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(group.name, fontWeight = FontWeight.Medium)
                            }
                        },
                        onClick = {
                            onGroupSelected(group)
                            expanded = false
                        },
                        leadingIcon = {
                            if (selectedGroup?.groupId == group.groupId) {
                                Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    )
                }

                // Create new group option
                if (onCreateNewGroup != null) {
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = Color(0xFF4CAF50)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    stringResource(R.string.create_new_group),
                                    color = Color(0xFF4CAF50),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        },
                        onClick = {
                            expanded = false
                            onCreateNewGroup()
                        }
                    )
                }
            }
        }
    }
}

/**
 * Dialog for creating a new group
 */
@Composable
fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String) -> Unit,
    isLoading: Boolean = false
) {
    var groupName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val enterGroupNameText = stringResource(R.string.enter_group_name)

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        icon = {
            Icon(
                Icons.Default.GroupAdd,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(stringResource(R.string.create_new_group), fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = {
                        groupName = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.group_name)) },
                    placeholder = { Text(stringResource(R.string.enter_group_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !isLoading,
                    isError = error != null,
                    supportingText = error?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                    leadingIcon = { Icon(Icons.Default.Group, null) },
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (groupName.isBlank()) {
                        error = enterGroupNameText
                    } else {
                        onCreate(groupName.trim())
                    }
                },
                enabled = groupName.isNotBlank() && !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(Icons.Default.Check, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.add))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/**
 * Compact Group Badge - shows group assignment inline
 * Used in HomeScreen after login/consume
 */
@Composable
fun GroupBadge(
    modifier: Modifier = Modifier,
    group: GroupEntity?,
    onClick: (() -> Unit)? = null
) {
    val backgroundColor = if (group != null) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Gray.copy(alpha = 0.2f)
    }

    val contentColor = if (group != null) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        Color.Gray
    }

    Surface(
        modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(20.dp),
        color = backgroundColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (group != null) Icons.Default.Group else Icons.Default.GroupRemove,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = contentColor
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = group?.name ?: stringResource(R.string.no_group),
                fontSize = 12.sp,
                color = contentColor,
                fontWeight = FontWeight.Medium
            )
            if (onClick != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    Icons.Default.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = contentColor
                )
            }
        }
    }
}

/**
 * Minimal inline group selector for HomeScreen
 * Shows current group with option to change
 */
@Composable
fun InlineGroupSelector(
    modifier: Modifier = Modifier,
    currentGroup: GroupEntity?,
    groups: List<GroupEntity>,
    onGroupChanged: (GroupEntity?) -> Unit,
    onCreateGroup: (() -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        GroupBadge(
            group = currentGroup,
            onClick = { expanded = true }
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            // No group
            DropdownMenuItem(
                text = { Text(stringResource(R.string.no_group)) },
                onClick = {
                    onGroupChanged(null)
                    expanded = false
                },
                leadingIcon = {
                    Icon(Icons.Default.GroupRemove, null, tint = Color.Gray)
                }
            )

            if (groups.isNotEmpty()) {
                HorizontalDivider()
            }

            groups.forEach { group ->
                DropdownMenuItem(
                    text = { Text(group.name) },
                    onClick = {
                        onGroupChanged(group)
                        expanded = false
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Group, null, tint = MaterialTheme.colorScheme.primary)
                    },
                    trailingIcon = {
                        if (currentGroup?.groupId == group.groupId) {
                            Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                )
            }

            if (onCreateGroup != null) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.create_new_group), color = Color(0xFF4CAF50)) },
                    onClick = {
                        expanded = false
                        onCreateGroup()
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Add, null, tint = Color(0xFF4CAF50))
                    }
                )
            }
        }
    }
}
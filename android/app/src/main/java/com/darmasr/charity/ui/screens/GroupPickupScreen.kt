    package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
    import androidx.compose.foundation.layout.*
    import androidx.compose.foundation.lazy.LazyColumn
    import androidx.compose.foundation.lazy.items
    import androidx.compose.foundation.shape.RoundedCornerShape
    import androidx.compose.material.icons.Icons
    import androidx.compose.material.icons.filled.*
    import androidx.compose.material3.*
    import androidx.compose.runtime.*
    import androidx.compose.ui.Alignment
    import androidx.compose.ui.Modifier
    import androidx.compose.ui.graphics.Color
    import androidx.compose.ui.graphics.vector.ImageVector
    import androidx.compose.ui.text.font.FontWeight
    import androidx.compose.ui.unit.dp
    import androidx.compose.ui.unit.sp
    import androidx.hilt.navigation.compose.hiltViewModel
    import androidx.navigation.NavHostController
    import com.darmasr.charity.model.*
    import com.darmasr.charity.ui.custom_compose.ErrorDialog
    import com.darmasr.charity.ui.custom_compose.LoadingDialog
    import com.darmasr.charity.ui.custom_compose.SuccessDialog
    import com.darmasr.charity.ui.viewmodels.GroupViewModel
    import kotlinx.coroutines.launch

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun GroupPickupScreen(
        navController: NavHostController,
        userId: Int,
        viewModel: GroupViewModel = hiltViewModel()
    ) {
        val state by viewModel.state.collectAsState()
        var showQuantityDialog by remember { mutableStateOf(false) }
        var showMemberSelectDialog by remember { mutableStateOf(false) }
        var showErrorDialog by remember { mutableStateOf(false) }
        var errorMsg by remember { mutableStateOf("") }
        var showSuccessDialog by remember { mutableStateOf(false) }
        var successMsg by remember { mutableStateOf("") }
        var canPickupForGroup by remember { mutableStateOf(false) }
        var groupMembers by remember { mutableStateOf<List<BeneficiaryEntity>>(emptyList()) }
        var currentGroup by remember { mutableStateOf<GroupEntity?>(null) }

        val coroutineScope = rememberCoroutineScope()

        // Load user's group info
        LaunchedEffect(userId) {
            try {
                val group = viewModel.getUserGroup(userId)
                if (group != null) {
                    currentGroup = group
                    canPickupForGroup = viewModel.canUserPickupForGroup(userId)
                    groupMembers = viewModel.getGroupMembers(group.groupId)
                } else {
                    showErrorDialog = true
                    errorMsg = "User is not in any group"
                }
            } catch (e: Exception) {
                showErrorDialog = true
                errorMsg = e.message ?: "Failed to load group info"
            }
        }

        LaunchedEffect(state) {
            when (val currentState = state) {
                is GroupState.Error -> {
                    showErrorDialog = true
                    errorMsg = currentState.message
                }
                is GroupState.PickupSuccess -> {
                    showSuccessDialog = true
                    successMsg = currentState.message
                }
                else -> {}
            }
        }

        Scaffold(
            topBar = {
                AppTopBar(
                    title = "Group Meal Pickup",
                    showBack = true,
                    onBackClick = { navController.navigateUp() }
                )
            }
        ) { padding ->
            if (currentGroup == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Group Info
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                currentGroup!!.name,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${groupMembers.size} members",
                                color = Color.Gray
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Pickup Options
                    Text(
                        "Select Pickup Type",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )

                    // Option 1: Own Meal
                    PickupOptionCard(
                        title = "My Own Meal",
                        description = "Pickup your personal meal allocation",
                        icon = Icons.Default.Person,
                        onClick = {
                            coroutineScope.launch {
                                try {
                                    viewModel.handleEvent(
                                        GroupIntent.PickupForMember(userId, userId)
                                    )
                                } catch (e: Exception) {
                                    showErrorDialog = true
                                    errorMsg = e.message ?: "Pickup failed"
                                }
                            }
                        }
                    )

                    // Option 2: Group Meals (if permitted)
                    if (canPickupForGroup) {
                        PickupOptionCard(
                            title = "Group Meals",
                            description = "Pickup meals from group pool",
                            icon = Icons.Default.Groups,
                            onClick = { showQuantityDialog = true }
                        )
                    }

                    // Option 3: For Another Member
                    PickupOptionCard(
                        title = "For Another Member",
                        description = "Pickup meals on behalf of a group member",
                        icon = Icons.Default.PersonSearch,
                        onClick = { showMemberSelectDialog = true }
                    )
                }
            }
        }

        // Quantity Dialog for Group Meals
        if (showQuantityDialog) {
            QuantityPickupDialog(
                maxQuantity = currentGroup?.totalMeals ?: 0,
                onDismiss = { showQuantityDialog = false },
                onConfirm = { quantity ->
                    coroutineScope.launch {
                        viewModel.handleEvent(GroupIntent.PickupGroupMeal(userId, quantity))
                    }
                    showQuantityDialog = false
                }
            )
        }

        // Member Select Dialog
        if (showMemberSelectDialog) {
            MemberSelectDialog(
                members = groupMembers.filter { it.id != userId },
                onDismiss = { showMemberSelectDialog = false },
                onSelect = { selectedMember ->
                    coroutineScope.launch {
                        viewModel.handleEvent(
                            GroupIntent.PickupForMember(userId, selectedMember.id)
                        )
                    }
                    showMemberSelectDialog = false
                }
            )
        }

        // Loading
        if (state is GroupState.Loading) {
            LoadingDialog()
        }

        // Error Dialog
        if (showErrorDialog) {
            ErrorDialog(
                title = "Error",
                message = errorMsg
            ) {
                showErrorDialog = false
                viewModel.handleEvent(GroupIntent.ResetState)
            }
        }

        // Success Dialog
        if (showSuccessDialog) {
            SuccessDialog(
                title = "Success",
                msg = successMsg
            ) {
                showSuccessDialog = false
                navController.navigateUp()
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun PickupOptionCard(
        title: String,
        description: String,
        icon: ImageVector,
        onClick: () -> Unit
    ) {
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        description,
                        fontSize = 14.sp,
                        color = Color.Gray
                    )
                }
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = Color.Gray
                )
            }
        }
    }

    @Composable
    fun QuantityPickupDialog(
        maxQuantity: Int,
        onDismiss: () -> Unit,
        onConfirm: (Int) -> Unit
    ) {
        var quantity by remember { mutableStateOf(1) }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Select Quantity") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("How many meals to pickup?")
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        IconButton(
                            onClick = { if (quantity > 1) quantity-- },
                            enabled = quantity > 1
                        ) {
                            Icon(Icons.Default.Remove, "Decrease")
                        }

                        Text(
                            "$quantity",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold
                        )

                        IconButton(
                            onClick = { if (quantity < maxQuantity) quantity++ },
                            enabled = quantity < maxQuantity
                        ) {
                            Icon(Icons.Default.Add, "Increase")
                        }
                    }

                    Text(
                        "Max available: $maxQuantity",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onConfirm(quantity) }) {
                    Text("Pickup")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun MemberSelectDialog(
        members: List<BeneficiaryEntity>,
        onDismiss: () -> Unit,
        onSelect: (BeneficiaryEntity) -> Unit
    ) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Select Member") },
            text = {
                if (members.isEmpty()) {
                    Text("No other members in the group")
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(members) { member ->
                            Card(
                                onClick = { onSelect(member) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            member.name ?: "Unknown",
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            "ID: ${member.id} • Meals: ${member.count}",
                                            fontSize = 12.sp,
                                            color = Color.Gray
                                        )
                                    }
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = Color.Gray
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        )
    }
package com.darmasr.charity.ui.custom_compose

import android.app.Activity
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.darmasr.charity.R
import com.darmasr.charity.data.repository.GroupMealStatus
import com.darmasr.charity.data.repository.MemberMealStatus
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.QueueEntity
import com.darmasr.charity.ui.theme.AppColors
import com.darmasr.charity.util.formatDateForDisplay
import com.github.dhaval2404.imagepicker.ImagePicker

// ==================== Types ====================

sealed class DialogMode {
    data class Home(
        val isLogin: Boolean,
        val activity: Activity?,
        val isUploadingPhoto: Boolean = false,
        val onPhotoSelected: ((uri: Uri, isProfile: Boolean) -> Unit)? = null
    ) : DialogMode()

    data class Queue(
        val queueEntity: QueueEntity? = null
    ) : DialogMode()

    data object GroupManagement : DialogMode()
}

data class GroupActionData(
    val memberStatus: MemberMealStatus,
    val groupMealStatus: GroupMealStatus,
    val allMemberStatuses: List<MemberMealStatus>
)

private enum class PhotoType { PROFILE, ID_CARD }

// ==================== Main Dialog ====================

@Composable
fun UnifiedUserActionDialog(
    user: BeneficiaryEntity,
    mode: DialogMode,
    groupData: GroupActionData? = null,
    isLoadingGroupData: Boolean = false,
    canEdit: Boolean = false,
    onConfirm: () -> Unit,
    onGroupConfirm: ((ConsumptionSelection) -> Unit)? = null,
    onUpdateUser: ((Int) -> Unit)? = null,
    onNavigateToGroupManagement: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val focusManager = LocalFocusManager.current

    // Full-screen image viewer state
    var showFullScreenImage by remember { mutableStateOf(false) }
    var fullScreenImageUrl by remember { mutableStateOf<String?>(null) }

    // Photo upload state (Home mode only)
    var localProfileUri by remember { mutableStateOf<Uri?>(null) }
    var localIdCardUri by remember { mutableStateOf<Uri?>(null) }
    var currentPhotoType by remember { mutableStateOf<PhotoType?>(null) }

    // Image picker launcher (Home mode only)
    val homeMode = mode as? DialogMode.Home
    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (uri != null) {
            when (currentPhotoType) {
                PhotoType.PROFILE -> {
                    localProfileUri = uri
                    homeMode?.onPhotoSelected?.invoke(uri, true)
                }
                PhotoType.ID_CARD -> {
                    localIdCardUri = uri
                    homeMode?.onPhotoSelected?.invoke(uri, false)
                }
                null -> {}
            }
        }
        currentPhotoType = null
    }

    fun openImagePicker(photoType: PhotoType) {
        currentPhotoType = photoType
        homeMode?.activity?.let { act ->
            ImagePicker.with(act)
                .compress(512)
                .crop(
                    if (photoType == PhotoType.PROFILE) 1f else 16f,
                    if (photoType == PhotoType.PROFILE) 1f else 10f
                )
                .createIntent { intent -> imageLauncher.launch(intent) }
        }
    }

    // Group consumption state
    var selectedType by remember { mutableStateOf<ConsumptionType?>(null) }
    var customAmount by remember { mutableStateOf("") }
    var selectedMemberIds by remember { mutableStateOf<Set<Int>>(setOf()) }

    val hasGroup = groupData != null
    val isLoginMode = homeMode?.isLogin == true
    val isUploadingPhoto = homeMode?.isUploadingPhoto == true

    // Group meal calculations
    val ownMeals = groupData?.memberStatus?.mealCount ?: 0
    val remainingMeals = groupData?.groupMealStatus?.remainingMeals ?: 0
    val hasOwnMealsAvailable = groupData?.memberStatus?.hasCollectedOwnMeal == false && ownMeals > 0
    val hasRemainingMeals = remainingMeals > 0
    val uncollectedMembers = groupData?.allMemberStatuses?.filter { !it.hasCollectedOwnMeal } ?: emptyList()

    val confirmQuantity = when (selectedType) {
        ConsumptionType.OWN_MEALS -> ownMeals
        ConsumptionType.ALL_GROUP -> remainingMeals
        ConsumptionType.CUSTOM_AMOUNT -> customAmount.toIntOrNull() ?: 0
        ConsumptionType.SELECT_MEMBERS -> {
            groupData?.allMemberStatuses
                ?.filter { it.user.odooId in selectedMemberIds }
                ?.sumOf { it.mealCount } ?: 0
        }
        null -> 0
    }

    val isCustomAmountValid = when (selectedType) {
        ConsumptionType.CUSTOM_AMOUNT -> {
            val amount = customAmount.toIntOrNull() ?: 0
            amount > 0 && amount <= remainingMeals
        }
        ConsumptionType.SELECT_MEMBERS -> selectedMemberIds.isNotEmpty()
        else -> true
    }

    // Dialog title
    val title = when {
        isLoginMode -> stringResource(R.string.confirm_login)
        mode is DialogMode.Queue -> stringResource(R.string.confirm_serve)
        hasGroup -> stringResource(R.string.meal_consumption)
        else -> stringResource(R.string.confirm_consumption)
    }

    Dialog(onDismissRequest = onDismiss) {
        // Dialog enter animation: scale up from 0.9
        var dialogVisible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { dialogVisible = true }
        val animatedScale by animateFloatAsState(
            targetValue = if (dialogVisible) 1f else 0.9f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "dialogScale"
        )
        val animatedAlpha by animateFloatAsState(
            targetValue = if (dialogVisible) 1f else 0f,
            animationSpec = tween(200),
            label = "dialogAlpha"
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(8.dp)
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                    alpha = animatedAlpha
                },
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // ==================== HEADER ====================
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (onUpdateUser != null && canEdit) {
                        IconButton(onClick = { onUpdateUser(user.odooId) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.update_user), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // ==================== SCROLLABLE CONTENT ====================
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // --- Photos ---
                    item {
                        PhotoVerificationSection(
                            user = user,
                            canUpload = homeMode != null && !isLoginMode,
                            isUploadingPhoto = isUploadingPhoto,
                            localProfileUri = localProfileUri,
                            localIdCardUri = localIdCardUri,
                            onIdCardClick = {
                                if (homeMode != null && !isLoginMode) {
                                    if (!user.idCardImage.isNullOrEmpty() && localIdCardUri == null) {
                                        fullScreenImageUrl = user.idCardImage
                                        showFullScreenImage = true
                                    } else {
                                        openImagePicker(PhotoType.ID_CARD)
                                    }
                                } else if (!user.idCardImage.isNullOrEmpty()) {
                                    fullScreenImageUrl = user.idCardImage
                                    showFullScreenImage = true
                                }
                            },
                            onProfileClick = {
                                if (homeMode != null && !isLoginMode) {
                                    if (!user.image.isNullOrEmpty() && localProfileUri == null) {
                                        fullScreenImageUrl = user.image
                                        showFullScreenImage = true
                                    } else {
                                        openImagePicker(PhotoType.PROFILE)
                                    }
                                } else if (!user.image.isNullOrEmpty()) {
                                    fullScreenImageUrl = user.image
                                    showFullScreenImage = true
                                }
                            },
                            currentPhotoType = currentPhotoType
                        )
                    }

                    // --- User Identity ---
                    item {
                        UserIdentitySection(user = user)
                    }

                    // --- Context Badge ---
                    item {
                        ContextBadgeSection(mode = mode, groupData = groupData)
                    }

                    // --- User Details Card ---
                    item {
                        UserDetailsCard(user = user, groupData = groupData)
                    }

                    // --- Navigate to Group Management (Home mode only) ---
                    if (onNavigateToGroupManagement != null && hasGroup && !isLoginMode) {
                        item {
                            OutlinedButton(
                                onClick = onNavigateToGroupManagement,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.info)
                            ) {
                                Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.open_group_management))
                            }
                        }
                    }

                    // ==================== GROUP CONSUMPTION OPTIONS ====================
                    if (hasGroup && !isLoginMode && groupData != null) {
                        // Meal Status Summary
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                MealStatChip(stringResource(R.string.total), groupData.groupMealStatus.totalMeals, MaterialTheme.colorScheme.primary)
                                MealStatChip(stringResource(R.string.collected), groupData.groupMealStatus.collectedMeals, AppColors.success)
                                MealStatChip(stringResource(R.string.remaining), remainingMeals, AppColors.deepOrange)
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(stringResource(R.string.select_consumption_type), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        }

                        // Option 1: Own meals only
                        if (hasOwnMealsAvailable) {
                            item {
                                ConsumptionOptionCard(
                                    title = stringResource(R.string.own_meals_only),
                                    description = stringResource(R.string.own_meals_desc, ownMeals, user.name ?: ""),
                                    icon = Icons.Default.Person,
                                    color = AppColors.info,
                                    selected = selectedType == ConsumptionType.OWN_MEALS,
                                    onClick = { selectedType = ConsumptionType.OWN_MEALS; focusManager.clearFocus() }
                                )
                            }
                        }

                        // Option 2: All remaining meals
                        if (hasRemainingMeals) {
                            item {
                                ConsumptionOptionCard(
                                    title = stringResource(R.string.all_remaining_meals),
                                    description = stringResource(R.string.all_remaining_desc, remainingMeals),
                                    icon = Icons.Default.Group,
                                    color = AppColors.success,
                                    selected = selectedType == ConsumptionType.ALL_GROUP,
                                    onClick = { selectedType = ConsumptionType.ALL_GROUP; focusManager.clearFocus() }
                                )
                            }
                        }

                        // Option 3: Select specific members
                        if (uncollectedMembers.size > 1) {
                            item {
                                ConsumptionOptionCard(
                                    title = stringResource(R.string.select_members),
                                    description = stringResource(R.string.select_members_desc),
                                    icon = Icons.Default.Checklist,
                                    color = AppColors.accent,
                                    selected = selectedType == ConsumptionType.SELECT_MEMBERS,
                                    onClick = {
                                        selectedType = ConsumptionType.SELECT_MEMBERS
                                        selectedMemberIds = selectedMemberIds + user.odooId
                                        focusManager.clearFocus()
                                    }
                                )
                            }

                            if (selectedType == ConsumptionType.SELECT_MEMBERS) {
                                item {
                                    MemberSelectionPanel(
                                        uncollectedMembers = uncollectedMembers,
                                        allMemberStatuses = groupData.allMemberStatuses,
                                        selectedMemberIds = selectedMemberIds,
                                        currentUserId = user.odooId,
                                        onSelectionChanged = { selectedMemberIds = it },
                                        onUpdateUser = if (canEdit) onUpdateUser else null,
                                        onDismissDialog = onDismiss
                                    )
                                }
                            }
                        }

                        // Option 4: Custom amount
                        if (hasRemainingMeals) {
                            item {
                                ConsumptionOptionCard(
                                    title = stringResource(R.string.custom_amount),
                                    description = stringResource(R.string.custom_amount_desc),
                                    icon = Icons.Default.Edit,
                                    color = AppColors.warning,
                                    selected = selectedType == ConsumptionType.CUSTOM_AMOUNT,
                                    onClick = { selectedType = ConsumptionType.CUSTOM_AMOUNT }
                                )
                            }

                            if (selectedType == ConsumptionType.CUSTOM_AMOUNT) {
                                item {
                                    CustomAmountInput(
                                        customAmount = customAmount,
                                        onAmountChanged = { newValue ->
                                            if (newValue.isEmpty() || newValue.all { it.isDigit() }) {
                                                val intValue = newValue.toIntOrNull() ?: 0
                                                if (intValue <= remainingMeals || newValue.isEmpty()) {
                                                    customAmount = newValue
                                                }
                                            }
                                        },
                                        remainingMeals = remainingMeals,
                                        isValid = isCustomAmountValid,
                                        focusManager = focusManager
                                    )
                                }
                            }
                        }
                    } else if (isLoadingGroupData && user.groupId != null && !isLoginMode) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(stringResource(R.string.loading), fontSize = 12.sp, color = AppColors.textSecondary)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // ==================== BOTTOM ACTION BUTTON ====================
                if (hasGroup && !isLoginMode && groupData != null) {
                    // Group: "Consume X meals"
                    Button(
                        onClick = {
                            selectedType?.let { type ->
                                onGroupConfirm?.invoke(
                                    ConsumptionSelection(
                                        type = type,
                                        memberId = user.odooId,
                                        quantity = confirmQuantity,
                                        selectedMemberIds = selectedMemberIds.toList()
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        enabled = selectedType != null && confirmQuantity > 0 && isCustomAmountValid,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.success)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.consume_meals, confirmQuantity),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    // Non-group or login: simple confirm
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isUploadingPhoto,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                        Button(
                            onClick = onConfirm,
                            enabled = !isUploadingPhoto,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isLoginMode) AppColors.info else AppColors.success
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isUploadingPhoto) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Icon(Icons.Default.Check, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                when {
                                    isLoginMode -> stringResource(R.string.confirm_login)
                                    mode is DialogMode.Queue -> stringResource(R.string.confirm_serve)
                                    else -> stringResource(R.string.confirm)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Full-screen image viewer
    if (showFullScreenImage && fullScreenImageUrl != null) {
        FullScreenImageDialog(
            imageUrl = fullScreenImageUrl!!,
            onDismiss = { showFullScreenImage = false }
        )
    }
}

// ==================== Photo Verification Section ====================

@Composable
private fun PhotoVerificationSection(
    user: BeneficiaryEntity,
    canUpload: Boolean,
    isUploadingPhoto: Boolean,
    localProfileUri: Uri?,
    localIdCardUri: Uri?,
    onIdCardClick: () -> Unit,
    onProfileClick: () -> Unit,
    currentPhotoType: PhotoType?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // ID Card Photo
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(140.dp, 90.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.LightGray.copy(alpha = 0.3f))
                    .border(
                        2.dp,
                        if (user.idCardImage.isNullOrEmpty() && localIdCardUri == null) AppColors.warning
                        else MaterialTheme.colorScheme.secondary,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(enabled = !isUploadingPhoto) { onIdCardClick() },
                contentAlignment = Alignment.Center
            ) {
                when {
                    isUploadingPhoto && currentPhotoType == PhotoType.ID_CARD -> {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    }
                    localIdCardUri != null -> {
                        AsyncImage(model = localIdCardUri, contentDescription = "ID Card", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Icon(Icons.Default.CheckCircle, null, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(24.dp), tint = AppColors.success)
                    }
                    !user.idCardImage.isNullOrEmpty() -> {
                        AsyncImage(model = user.idCardImage, contentDescription = "ID Card", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Icon(Icons.Default.ZoomIn, null, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(20.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(2.dp), tint = Color.White)
                    }
                    canUpload -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.AddAPhoto, null, modifier = Modifier.size(32.dp), tint = AppColors.warning)
                            Text(stringResource(R.string.tap_to_add), fontSize = 10.sp, color = AppColors.warning)
                        }
                    }
                    else -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.CreditCard, null, modifier = Modifier.size(32.dp), tint = AppColors.warning)
                            Text(stringResource(R.string.no_id_card), fontSize = 10.sp, color = AppColors.warning)
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.id_card_photo),
                fontSize = 11.sp,
                color = if (user.idCardImage.isNullOrEmpty() && localIdCardUri == null) AppColors.warning else AppColors.textSecondary
            )
        }

        // Profile Photo
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .clip(CircleShape)
                    .background(Color.LightGray.copy(alpha = 0.3f))
                    .border(
                        2.dp,
                        if (user.image.isNullOrEmpty() && localProfileUri == null) AppColors.warning
                        else MaterialTheme.colorScheme.primary,
                        CircleShape
                    )
                    .clickable(enabled = !isUploadingPhoto) { onProfileClick() },
                contentAlignment = Alignment.Center
            ) {
                when {
                    isUploadingPhoto && currentPhotoType == PhotoType.PROFILE -> {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    }
                    localProfileUri != null -> {
                        AsyncImage(model = localProfileUri, contentDescription = "Profile", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Icon(Icons.Default.CheckCircle, null, modifier = Modifier.align(Alignment.BottomEnd).size(24.dp), tint = AppColors.success)
                    }
                    !user.image.isNullOrEmpty() -> {
                        AsyncImage(model = user.image, contentDescription = "Profile", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Icon(Icons.Default.ZoomIn, null, modifier = Modifier.align(Alignment.BottomEnd).size(20.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(2.dp), tint = Color.White)
                    }
                    canUpload -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.AddAPhoto, null, modifier = Modifier.size(32.dp), tint = AppColors.warning)
                            Text(stringResource(R.string.tap_to_add), fontSize = 9.sp, color = AppColors.warning)
                        }
                    }
                    else -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Person, null, modifier = Modifier.size(32.dp), tint = AppColors.textSecondary)
                            Text(stringResource(R.string.no_photo), fontSize = 9.sp, color = AppColors.warning)
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.profile_photo),
                fontSize = 11.sp,
                color = if (user.image.isNullOrEmpty() && localProfileUri == null) AppColors.warning else AppColors.textSecondary
            )
        }
    }

    // Missing photo warning
    if ((user.idCardImage.isNullOrEmpty() && localIdCardUri == null) || (user.image.isNullOrEmpty() && localProfileUri == null)) {
        Spacer(modifier = Modifier.height(8.dp))
        Card(colors = CardDefaults.cardColors(containerColor = AppColors.warningBg), shape = RoundedCornerShape(8.dp)) {
            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, null, tint = AppColors.warning, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (canUpload) stringResource(R.string.photos_missing_tap_to_add)
                    else if (canUpload) stringResource(R.string.photos_missing_tap_edit)
                    else stringResource(R.string.photos_missing),
                    fontSize = 11.sp,
                    color = AppColors.warningDark
                )
            }
        }
    }
}

// ==================== User Identity Section ====================

@Composable
private fun UserIdentitySection(user: BeneficiaryEntity) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(user.name ?: stringResource(R.string.unknown), fontSize = 20.sp, fontWeight = FontWeight.Bold)

        Spacer(modifier = Modifier.height(4.dp))
        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                text = user.getDisplayCode(),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        val hasGroup = user.groupId != null && !user.groupName.isNullOrEmpty()
        if (hasGroup) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Group, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(user.groupName!!, fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Medium)
                }
            }
        } else {
            Surface(shape = RoundedCornerShape(20.dp), color = AppColors.textSecondary.copy(alpha = 0.2f)) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GroupRemove, null, modifier = Modifier.size(16.dp), tint = AppColors.textSecondary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.no_group), fontSize = 12.sp, color = AppColors.textSecondary, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

// ==================== Context Badge ====================

@Composable
private fun ContextBadgeSection(mode: DialogMode, groupData: GroupActionData?) {
    when (mode) {
        is DialogMode.Queue -> {
            mode.queueEntity?.let { queueEntity ->
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            text = stringResource(R.string.in_queue_since, queueEntity.getLoginTimeFormatted()),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
        is DialogMode.GroupManagement -> {
            groupData?.memberStatus?.let { member ->
                if (member.hasCollectedOwnMeal) {
                    Card(colors = CardDefaults.cardColors(containerColor = AppColors.successBg), shape = RoundedCornerShape(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, null, tint = AppColors.success, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(stringResource(R.string.already_collected), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AppColors.successDark)
                                Text(
                                    stringResource(R.string.delivered_by, member.collectedByUserName ?: stringResource(R.string.unknown)),
                                    fontSize = 11.sp, color = AppColors.textSecondary
                                )
                                member.collectedAt?.let {
                                    Text(formatDateForDisplay(it), fontSize = 11.sp, color = AppColors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
        is DialogMode.Home -> { /* No extra badge */ }
    }
}

// ==================== User Details Card ====================

@Composable
private fun UserDetailsCard(user: BeneficiaryEntity, groupData: GroupActionData?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            DialogInfoRow(Icons.Default.Badge, stringResource(R.string.code_number), user.getDisplayCode())

            if (!user.nationalId.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                DialogInfoRow(Icons.Default.CreditCard, stringResource(R.string.national_id), user.nationalId!!)
            }

            Spacer(modifier = Modifier.height(6.dp))
            DialogInfoRow(
                Icons.Default.Restaurant,
                stringResource(R.string.meal_count),
                "${groupData?.memberStatus?.mealCount ?: user.count} ${stringResource(R.string.meals)}"
            )

            if (user.groupId != null && !user.groupName.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                DialogInfoRow(Icons.Default.Group, stringResource(R.string.group), user.groupName!!)
            }

            if (!user.phoneNumber.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                DialogInfoRow(Icons.Default.Phone, stringResource(R.string.phone_number), user.phoneNumber!!)
            }
        }
    }
}

// ==================== Member Selection Panel ====================

@Composable
private fun MemberSelectionPanel(
    uncollectedMembers: List<MemberMealStatus>,
    allMemberStatuses: List<MemberMealStatus>,
    selectedMemberIds: Set<Int>,
    currentUserId: Int,
    onSelectionChanged: (Set<Int>) -> Unit,
    onUpdateUser: ((Int) -> Unit)?,
    onDismissDialog: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AppColors.accent.copy(alpha = 0.05f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Select All / Deselect All
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onSelectionChanged(uncollectedMembers.map { it.user.odooId }.toSet()) }) {
                    Text(stringResource(R.string.select_all))
                }
                TextButton(onClick = { onSelectionChanged(setOf(currentUserId)) }) {
                    Text(stringResource(R.string.deselect_all))
                }
            }

            HorizontalDivider()

            uncollectedMembers.forEach { member ->
                val isSelf = member.user.odooId == currentUserId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isSelf) {
                            onSelectionChanged(
                                if (member.user.odooId in selectedMemberIds)
                                    selectedMemberIds - member.user.odooId
                                else
                                    selectedMemberIds + member.user.odooId
                            )
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = member.user.odooId in selectedMemberIds,
                        onCheckedChange = if (isSelf) null else { checked ->
                            onSelectionChanged(
                                if (checked) selectedMemberIds + member.user.odooId
                                else selectedMemberIds - member.user.odooId
                            )
                        },
                        enabled = !isSelf
                    )
                    Spacer(modifier = Modifier.width(8.dp))

                    // Member Photo
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape)
                            .background(Color.LightGray.copy(alpha = 0.5f))
                            .border(1.dp, if (member.user.image.isNullOrEmpty()) AppColors.warning else Color.Gray, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!member.user.image.isNullOrEmpty()) {
                            AsyncImage(model = member.user.image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Icon(Icons.Default.Person, null, modifier = Modifier.size(20.dp), tint = Color.Gray)
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(member.user.name ?: "Unknown", fontWeight = FontWeight.Medium)
                        Text("${member.user.getDisplayCode()} \u2022 ${member.mealCount} ${stringResource(R.string.meals)}", fontSize = 12.sp, color = Color.Gray)
                    }

                    if (onUpdateUser != null) {
                        IconButton(onClick = { onDismissDialog(); onUpdateUser(member.user.odooId) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp), tint = Color.Gray)
                        }
                    }
                }
            }

            if (selectedMemberIds.isNotEmpty()) {
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(
                        R.string.selected_members_count,
                        selectedMemberIds.size,
                        allMemberStatuses.filter { it.user.odooId in selectedMemberIds }.sumOf { it.mealCount }
                    ),
                    fontWeight = FontWeight.Bold,
                    color = AppColors.accent
                )
            }
        }
    }
}

// ==================== Custom Amount Input ====================

@Composable
private fun CustomAmountInput(
    customAmount: String,
    onAmountChanged: (String) -> Unit,
    remainingMeals: Int,
    isValid: Boolean,
    focusManager: androidx.compose.ui.focus.FocusManager
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AppColors.warning.copy(alpha = 0.1f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(stringResource(R.string.enter_meal_count), fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = customAmount,
                onValueChange = onAmountChanged,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.max_meals, remainingMeals), color = Color.Gray) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                singleLine = true,
                isError = customAmount.isNotEmpty() && !isValid,
                leadingIcon = { Icon(Icons.Default.Restaurant, null, tint = AppColors.warning) },
                trailingIcon = {
                    if (customAmount.isNotEmpty()) {
                        IconButton(onClick = { onAmountChanged("") }) { Icon(Icons.Default.Clear, contentDescription = "Clear") }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AppColors.warning,
                    unfocusedBorderColor = Color.Gray.copy(alpha = 0.5f)
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Quick select buttons
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 5, 10).forEach { num ->
                    if (num <= remainingMeals) {
                        FilterChip(
                            selected = customAmount == num.toString(),
                            onClick = { onAmountChanged(num.toString()) },
                            label = { Text("$num") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (remainingMeals > 10) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = { onAmountChanged(remainingMeals.toString()) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.max_meals, remainingMeals))
                }
            }

            if (customAmount.isNotEmpty() && !isValid) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.invalid_amount_error, remainingMeals), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        }
    }
}

// ==================== Shared Helper Composables ====================

@Composable
private fun ConsumptionOptionCard(
    title: String, description: String, icon: ImageVector, color: Color,
    selected: Boolean, onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .then(if (selected) Modifier.border(2.dp, color, RoundedCornerShape(12.dp)) else Modifier),
        colors = CardDefaults.cardColors(containerColor = if (selected) color.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(description, fontSize = 13.sp, color = Color.Gray)
            }
            Icon(
                if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                null,
                tint = if (selected) color else Color.Gray,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun MealStatChip(label: String, value: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 12.sp, color = Color.Gray)
    }
}

@Composable
private fun DialogInfoRow(icon: ImageVector, label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(label, fontSize = 12.sp, color = AppColors.textSecondary)
            Text(value, fontWeight = FontWeight.Medium, color = valueColor)
        }
    }
}

@Composable
fun FullScreenImageDialog(imageUrl: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(0.95f),
        title = null,
        text = {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))) {
                AsyncImage(model = imageUrl, contentDescription = "Full size image", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}

package com.darmasr.charity.ui.screens

import com.darmasr.charity.ui.components.AppTopBar
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.sync.ExportManager
import com.darmasr.charity.ui.viewmodels.SettingsViewModel
import java.io.File
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.darmasr.charity.R
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.model.StaffEntity
import com.darmasr.charity.ui.custom_compose.EditStaffDialog
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.AuthViewModel
import com.darmasr.charity.ui.viewmodels.StaffManagementViewModel
import com.darmasr.charity.util.LocaleHelper
import com.darmasr.charity.ui.theme.AppColors

// Owner Contact Information
private const val OWNER_NAME = "Dr Muhammad Hodhod"
private const val OWNER_NAME_AR = "د. محمد هدهد"
private const val OWNER_PHONE = "+201064444337"
private const val OWNER_PHONE_DISPLAY = "+20 10 64444337"
private const val OWNER_EMAIL = "mhodhod7@yahoo.com"
private const val OWNER_WHATSAPP = "201064444337"

// WhatsApp Green Color
private val WhatsAppGreen = Color(0xFF25D366)

/**
 * Settings Screen with ROLE-BASED ACCESS:
 *
 * OWNER: All settings (Staff, Branches, Data Source, Statistics)
 * ADMIN: Only Staff Management (Add/Update users - NO delete)
 * USER: No management settings (only language, logout)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavHostController,
    authViewModel: AuthViewModel = hiltViewModel(),
    staffViewModel: StaffManagementViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    // ✅ Dark mode: get SharedPreferencesHandler
    val sharedPreferencesHandler = remember { SharedPreferencesHandler(context) }
    val themeMode by sharedPreferencesHandler.themeModeFlow.collectAsState(initial = "system")
    val coroutineScope = rememberCoroutineScope()

    // ✅ Export CSV state
    var isIsExportingCsv by remember { mutableStateOf(false) }
    val isExportingCsv = isIsExportingCsv
    var isIsExportingMembers by remember { mutableStateOf(false) }
    val isExportingMembers = isIsExportingMembers
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }

    val currentStaff by authViewModel.currentStaff.collectAsState()
    val selectedBranch by authViewModel.selectedBranch.collectAsState()
    val branchSelectionState by authViewModel.branchSelectionState.collectAsState()

    // Staff management state for edit profile
    val staffUiState by staffViewModel.uiState.collectAsState()
    val branches by staffViewModel.branches.collectAsState()

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showBranchSelector by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }

    // Get user role
    val userRole = currentStaff?.getUserRole()
    val isOwner = userRole == UserRole.OWNER
    val isAdmin = userRole == UserRole.ADMIN
    val isUser = userRole == UserRole.USER

    // Contact action functions
    fun openPhone() {
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$OWNER_PHONE")
        }
        context.startActivity(intent)
    }

    fun openEmail() {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$OWNER_EMAIL")
            putExtra(Intent.EXTRA_SUBJECT, if (isArabic) "استفسار - تطبيق دار مصر" else "Inquiry - Dar Masr App")
        }
        context.startActivity(intent)
    }

    fun openWhatsApp() {
        try {
            val message = if (isArabic) "مرحباً، أحتاج مساعدة بخصوص تطبيق دار مصر" else "Hello, I need help with Dar Masr App"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://wa.me/$OWNER_WHATSAPP?text=${Uri.encode(message)}")
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            openPhone()
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Scaffold(
            topBar = {
                AppTopBar(
                    title = if (isArabic) "الإعدادات" else "Settings",
                    showBack = true,
                    onBackClick = { navController.popBackStack() }
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
            ) {
                // User Profile Card
                currentStaff?.let { staff ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Avatar
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = staff.displayName.take(1).uppercase(),
                                    color = Color.White,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = staff.getLocalizedName(isArabic),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )

                                Text(
                                    text = "@${staff.username}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                // Role Badge
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = when (staff.getUserRole()) {
                                        UserRole.OWNER -> AppColors.accent
                                        UserRole.ADMIN -> AppColors.info
                                        UserRole.USER -> AppColors.success
                                        null -> AppColors.success
                                    }
                                ) {
                                    Text(
                                        text = when (staff.getUserRole()) {
                                            UserRole.OWNER -> if (isArabic) "مالك" else "Owner"
                                            UserRole.ADMIN -> if (isArabic) "مدير" else "Admin"
                                            UserRole.USER -> if (isArabic) "مستخدم" else "User"
                                            null -> if (isArabic) "مستخدم" else "User"
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // Current Branch
                        selectedBranch?.let { branch ->
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = if (isArabic) "الفرع الحالي" else "Current Branch",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                    )
                                    Text(
                                        text = if (isArabic) branch.nameAr ?: branch.name else branch.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        // Edit Profile Button — inside card, available to ALL roles
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showEditProfileDialog = true }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isArabic) "تعديل الملف الشخصي" else "Edit My Profile",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // ==================== GENERAL SECTION (All users) ====================
                SettingsSection(
                    title = if (isArabic) "عام" else "General"
                ) {
                    // Language Setting
                    SettingsItem(
                        icon = Icons.Default.Language,
                        title = if (isArabic) "اللغة" else "Language",
                        subtitle = if (isArabic) "العربية" else "English",
                        onClick = {
                            (context as? Activity)?.let { activity ->
                                LocaleHelper.toggleLanguage(activity)
                            }
                        }
                    )

                    // Dark Mode Setting
                    SettingsItem(
                        icon = if (themeMode == "dark") Icons.Default.DarkMode else Icons.Default.LightMode,
                        title = if (isArabic) "المظهر" else "Theme",
                        subtitle = when (themeMode) {
                            "dark" -> if (isArabic) "داكن" else "Dark"
                            "light" -> if (isArabic) "فاتح" else "Light"
                            else -> if (isArabic) "حسب النظام" else "System"
                        },
                        onClick = {
                            // Cycle: system → light → dark → system
                            val nextMode = when (themeMode) {
                                "system" -> "light"
                                "light" -> "dark"
                                else -> "system"
                            }
                            coroutineScope.launch {
                                sharedPreferencesHandler.setThemeMode(nextMode)
                            }
                        }
                    )

                    // Change Branch (Owner only)
                    if (isOwner) {
                        SettingsItem(
                            icon = Icons.Default.SwapHoriz,
                            title = if (isArabic) "تغيير الفرع" else "Change Branch",
                            subtitle = selectedBranch?.let {
                                if (isArabic) it.nameAr ?: it.name else it.name
                            } ?: (if (isArabic) "اختر فرعاً" else "Select branch"),
                            onClick = {
                                authViewModel.loadBranches()
                                showBranchSelector = true
                            }
                        )
                    }

                    // Export (Owner/Admin)
                    if (isOwner || isAdmin) {
                        // 1. Export Daily Attendance
                        SettingsItem(
                            icon = Icons.Default.Today,
                            title = if (isArabic) "تصدير كشف اليوم" else "Export Daily Attendance",
                            subtitle = if (isExportingCsv) {
                                if (isArabic) "جاري التصدير..." else "Exporting..."
                            } else {
                                if (isArabic) "CSV - حضور وتسليم اليوم" else "CSV - Today's login & serve"
                            },
                            onClick = {
                                if (!isIsExportingCsv) {
                                    isIsExportingCsv = true
                                    coroutineScope.launch {
                                        val branchId = selectedBranch?.branchId
                                        val result = settingsViewModel.exportManager.exportDailyAttendance(branchId)
                                        isIsExportingCsv = false
                                        if (result.success && result.file != null) {
                                            exportedFile = result.file
                                            showExportDialog = true
                                        } else {
                                            android.widget.Toast.makeText(
                                                context,
                                                result.error ?: (if (isArabic) "فشل التصدير" else "Export failed"),
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            }
                        )

                        // 2. Export Beneficiaries List
                        SettingsItem(
                            icon = Icons.Default.People,
                            title = if (isArabic) "تصدير قائمة المستفيدين" else "Export Beneficiaries List",
                            subtitle = if (isExportingMembers) {
                                if (isArabic) "جاري التصدير..." else "Exporting..."
                            } else {
                                if (isArabic) "CSV - بيانات المستفيدين للفرع" else "CSV - Branch members data"
                            },
                            onClick = {
                                if (!isIsExportingMembers) {
                                    isIsExportingMembers = true
                                    coroutineScope.launch {
                                        val branchId = selectedBranch?.branchId
                                        val result = settingsViewModel.exportManager.exportBeneficiariesList(branchId)
                                        isIsExportingMembers = false
                                        if (result.success && result.file != null) {
                                            exportedFile = result.file
                                            showExportDialog = true
                                        } else {
                                            android.widget.Toast.makeText(
                                                context,
                                                result.error ?: (if (isArabic) "فشل التصدير" else "Export failed"),
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            }
                        )
                    }
                }

                // ==================== ADMIN SECTION (Admin: Staff only) ====================
                if (isAdmin) {
                    SettingsSection(
                        title = if (isArabic) "الإدارة" else "Management"
                    ) {
                        // Staff Management (Add/Update only - no delete for Admin)
                        SettingsItem(
                            icon = Icons.Default.PersonAdd,
                            title = if (isArabic) "إدارة المستخدمين" else "Manage Staff",
                            subtitle = if (isArabic) "إضافة وتحديث المستخدمين" else "Add and update users",
                            onClick = {
                                navController.navigate(Destination.STAFF_LIST_SCREEN)
                            }
                        )
                    }
                }

                // ==================== OWNER SECTION (Owner: ALL settings) ====================
                if (isOwner) {
                    SettingsSection(
                        title = if (isArabic) "الإدارة" else "Management"
                    ) {
                        // Staff Management (Full access)
                        SettingsItem(
                            icon = Icons.Default.People,
                            title = if (isArabic) "إدارة المستخدمين" else "Manage Staff",
                            subtitle = if (isArabic) "إضافة وتعديل وحذف المستخدمين" else "Add, edit, and delete staff",
                            onClick = {
                                navController.navigate(Destination.STAFF_LIST_SCREEN)
                            }
                        )

                        // Branch Management (Owner only)
                        SettingsItem(
                            icon = Icons.Default.Business,
                            title = if (isArabic) "إدارة الفروع" else "Manage Branches",
                            subtitle = if (isArabic) "إضافة وتعديل الفروع" else "Add and edit branches",
                            onClick = {
                                navController.navigate(Destination.BRANCH_LIST_SCREEN)
                            }
                        )

                        // Statistics (Owner only)
                        SettingsItem(
                            icon = Icons.Default.BarChart,
                            title = if (isArabic) "الإحصائيات" else "Statistics",
                            subtitle = if (isArabic) "عرض التقارير والإحصائيات" else "View reports and statistics",
                            onClick = {
                                navController.navigate(Destination.STATISTICS_SCREEN)
                            }
                        )
                    }
                }

                // ==================== ACCOUNT SECTION (All users) ====================
                SettingsSection(
                    title = if (isArabic) "الحساب" else "Account"
                ) {
                    SettingsItem(
                        icon = Icons.AutoMirrored.Filled.Logout,
                        title = if (isArabic) "تسجيل الخروج" else "Logout",
                        subtitle = if (isArabic) "الخروج من الحساب" else "Sign out of your account",
                        titleColor = MaterialTheme.colorScheme.error,
                        onClick = { showLogoutDialog = true }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // ==================== CONTACT & APP INFO SECTION ====================
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // SPRINT 16: Branch Logo (falls back to local drawable)
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            val branchLogoUrl = selectedBranch?.logoUrl
                            if (!branchLogoUrl.isNullOrBlank()) {
                                SubcomposeAsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(branchLogoUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Branch Logo",
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Fit,
                                    loading = {
                                        Image(
                                            painter = painterResource(id = R.drawable.logo_small),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(60.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Fit
                                        )
                                    },
                                    error = {
                                        Image(
                                            painter = painterResource(id = R.drawable.logo_small),
                                            contentDescription = "App Logo",
                                            modifier = Modifier
                                                .size(60.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.logo_small),
                                    contentDescription = "App Logo",
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // SPRINT 16: Show branch name if available
                        Text(
                            text = selectedBranch?.getLocalizedName(isArabic)
                                ?: if (isArabic) "جمعية دار مصر الخيرية" else "Dar Masr Charity",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Text(
                            text = "v1.0.0",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 32.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Developer Info
                        Text(
                            text = if (isArabic) "تطوير وتصميم" else "Developed by",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = if (isArabic) OWNER_NAME_AR else OWNER_NAME,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Contact Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ContactButton(
                                icon = Icons.Default.Phone,
                                label = if (isArabic) "اتصال" else "Call",
                                color = MaterialTheme.colorScheme.primary,
                                onClick = { openPhone() }
                            )

                            ContactButton(
                                icon = Icons.AutoMirrored.Filled.Chat,
                                label = "WhatsApp",
                                color = WhatsAppGreen,
                                onClick = { openWhatsApp() }
                            )

                            ContactButton(
                                icon = Icons.Default.Email,
                                label = if (isArabic) "بريد" else "Email",
                                color = AppColors.errorBright,
                                onClick = { openEmail() }
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Contact Info (LTR for phone/email)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Phone (always LTR)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Phone,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = OWNER_PHONE_DISPLAY,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            // Email (always LTR)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Email,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = OWNER_EMAIL,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }

        // Logout Confirmation Dialog
        if (showLogoutDialog) {
            AlertDialog(
                onDismissRequest = { showLogoutDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = {
                    Text(
                        text = if (isArabic) "تسجيل الخروج" else "Logout",
                        textAlign = TextAlign.Center
                    )
                },
                text = {
                    Text(
                        text = if (isArabic)
                            "هل أنت متأكد من تسجيل الخروج؟"
                        else
                            "Are you sure you want to logout?",
                        textAlign = TextAlign.Center
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showLogoutDialog = false
                            authViewModel.logout()
                            navController.navigate(Destination.LOGIN_SCREEN) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text(if (isArabic) "خروج" else "Logout")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLogoutDialog = false }) {
                        Text(if (isArabic) "إلغاء" else "Cancel")
                    }
                }
            )
        }

        // Branch Selector Dialog
        if (showBranchSelector) {
            BranchSelectorDialog(
                currentBranch = selectedBranch,
                branches = branchSelectionState.branches,
                isLoading = branchSelectionState.isLoading,
                currentStaff = currentStaff,
                isDismissible = true,
                onBranchSelected = { branch ->
                    authViewModel.selectBranch(branch)
                    showBranchSelector = false
                },
                onDismiss = { showBranchSelector = false },
                onLogout = null
            )
        }

        // Edit Profile Dialog — available to ALL roles
        if (showEditProfileDialog && currentStaff != null) {
            EditStaffDialog(
                staff = currentStaff!!,
                branches = branches,
                isCurrentUser = true,
                onDismiss = { showEditProfileDialog = false },
                onSave = { updatedStaff, newPassword ->
                    staffViewModel.updateStaff(updatedStaff, newPassword)
                    showEditProfileDialog = false
                }
            )
        }

        // Show success snackbar from staff edits
        LaunchedEffect(staffUiState.isSuccess) {
            if (staffUiState.isSuccess) {
                staffViewModel.resetState()
            }
        }

        // ==================== EXPORT OPEN/SHARE DIALOG ====================
        if (showExportDialog && exportedFile != null) {
            AlertDialog(
                onDismissRequest = {
                    showExportDialog = false
                    exportedFile = null
                },
                icon = { Icon(Icons.Default.CheckCircle, null, tint = AppColors.success) },
                title = {
                    Text(if (isArabic) "تم التصدير بنجاح" else "Export Successful")
                },
                text = {
                    Text(
                        if (isArabic) "الملف: ${exportedFile?.name}"
                        else "File: ${exportedFile?.name}"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            try {
                                val openIntent = settingsViewModel.exportManager.openFile(exportedFile!!)
                                context.startActivity(openIntent)
                            } catch (e: Exception) {
                                // No app can open CSV, fall back to share
                                val shareIntent = settingsViewModel.exportManager.shareFile(exportedFile!!)
                                context.startActivity(Intent.createChooser(shareIntent,
                                    if (isArabic) "فتح الملف" else "Open File"
                                ))
                            }
                            showExportDialog = false
                            exportedFile = null
                        }
                    ) {
                        Icon(Icons.Default.OpenInNew, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isArabic) "فتح" else "Open")
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = {
                            val shareIntent = settingsViewModel.exportManager.shareFile(exportedFile!!)
                            context.startActivity(Intent.createChooser(shareIntent,
                                if (isArabic) "مشاركة" else "Share"
                            ))
                            showExportDialog = false
                            exportedFile = null
                        }
                    ) {
                        Icon(Icons.Default.Share, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isArabic) "مشاركة" else "Share")
                    }
                }
            )
        }
    }
}

@Composable
private fun ContactButton(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Surface(
            shape = CircleShape,
            color = color.copy(alpha = 0.15f),
            modifier = Modifier.size(56.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = color,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (titleColor == MaterialTheme.colorScheme.error)
                    MaterialTheme.colorScheme.error
                else
                    MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = titleColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}
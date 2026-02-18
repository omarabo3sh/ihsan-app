package com.darmasr.charity.ui.screens

import androidx.compose.animation.animateContentSize
import com.darmasr.charity.ui.theme.AnimatedCounter
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.darmasr.charity.model.BranchStats
import com.darmasr.charity.model.CrossBranchFilter
import com.darmasr.charity.model.DailyStats
import com.darmasr.charity.model.StaffStats
import com.darmasr.charity.model.StatsPeriod
import com.darmasr.charity.model.StatsTypeFilter
import com.darmasr.charity.ui.viewmodels.StatisticsViewModel
import com.darmasr.charity.ui.viewmodels.StatsFilterState
import com.darmasr.charity.ui.viewmodels.GuestStaffEntry
import com.darmasr.charity.ui.viewmodels.FirebaseCostEstimate
import java.text.SimpleDateFormat
import java.util.*
import com.darmasr.charity.ui.theme.AppColors

/**
 * Sprint 16: Modern Statistics Screen with Full Filtering
 *
 * Features:
 * - Date filter: Today, This Week, This Month, Custom
 * - Branch filter (Owner only)
 * - Staff filter
 * - Meals count filter
 * - Summary cards with gradient backgrounds
 * - Real-time data from Firebase
 * - Staff performance table
 * - Branch comparison (Owner only)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    navController: androidx.navigation.NavController,
    viewModel: StatisticsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val isOwner by viewModel.isOwner.collectAsState()
    val filterState by viewModel.filterState.collectAsState()
    val availableStaffNames by viewModel.availableStaffNames.collectAsState()
    val availableBranches by viewModel.availableBranches.collectAsState()

    // Date picker state
    var showDatePicker by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "الإحصائيات | Statistics",
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.currentDate.isNotEmpty()) {
                            Text(
                                uiState.currentDate,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Task 2: View in Sheets button
                    uiState.sheetsUrl?.let { url ->
                        IconButton(onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            context.startActivity(intent)
                        }) {
                            Icon(
                                Icons.Default.Launch,
                                contentDescription = "View in Sheets",
                                tint = AppColors.success // Google green
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { padding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ==================== FILTERS SECTION ====================
                item {
                    FiltersSection(
                        filterState = filterState,
                        isOwner = isOwner,
                        availableStaffNames = availableStaffNames,
                        availableBranches = availableBranches,
                        onApplyFilters = { period, branchId, staffName, mealsFilter, typeFilter, crossBranchFilter, fullCodeSearch ->
                            viewModel.applyFilters(
                                period = period,
                                branchId = branchId,
                                staffName = staffName,
                                mealsFilter = mealsFilter,
                                typeFilter = typeFilter,
                                crossBranchFilter = crossBranchFilter,
                                fullCodeSearch = fullCodeSearch
                            )
                        },
                        onCustomDateClick = { showDatePicker = true },
                        onResetFilters = { viewModel.resetFilters() }
                    )
                }

                // Active filters indicator
                if (filterState.hasActiveFilters()) {
                    item {
                        ActiveFiltersChip(
                            filterState = filterState,
                            onClear = { viewModel.resetFilters() }
                        )
                    }
                }

                // ==================== SUMMARY CARDS ====================
                item {
                    Text(
                        "ملخص | Summary",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                item {
                    SummaryCardsGrid(stats = uiState.stats)
                }

                // Queue Stats
                item {
                    QueueStatsCard(stats = uiState.stats)
                }

                // ==================== MATCHED RECORDS (FullCode Search Results) ====================
                if (uiState.stats.hasMatchedRecords) {
                    item {
                        Text(
                            "🔍 نتائج البحث | Search Results",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                        )
                    }

                    item {
                        MatchedRecordsCard(
                            records = uiState.stats.matchedRecords ?: emptyList(),
                            searchCode = filterState.fullCodeSearch ?: ""
                        )
                    }
                }

                // ==================== CROSS-BRANCH STATS ====================
                if (uiState.stats.hasCrossBranchData && filterState.selectedCrossBranchFilter == CrossBranchFilter.ALL) {
                    item {
                        CrossBranchStatsCard(
                            homeBranchCount = uiState.stats.homeBranchCount,
                            crossBranchCount = uiState.stats.crossBranchCount
                        )
                    }
                }

                // ==================== BRANCH COMPARISON (Owner only) ====================
                if (isOwner && uiState.branchStats.isNotEmpty() && filterState.selectedBranchId == null) {
                    item {
                        Text(
                            "مقارنة الفروع | Branch Comparison",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                        )
                    }

                    item {
                        BranchComparisonCard(branches = uiState.branchStats)
                    }
                }

                // ==================== STAFF PERFORMANCE ====================
                if (uiState.staffStats.isNotEmpty()) {
                    item {
                        Text(
                            "أداء الموظفين | Staff Performance",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                        )
                    }

                    item {
                        StaffPerformanceCard(staffStats = uiState.staffStats)
                    }
                }

                // ==================== GUEST STATS BY STAFF (Task 3) ====================
                if (uiState.guestStaffBreakdown.isNotEmpty()) {
                    item {
                        Text(
                            "إحصائيات الضيوف | Guest Stats",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                        )
                    }

                    item {
                        GuestStaffBreakdownCard(entries = uiState.guestStaffBreakdown)
                    }
                }

                // ==================== FIREBASE COST CALCULATOR (Task 2) ====================
                if (isOwner) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        FirebaseCostCalculatorCard(
                            costEstimate = uiState.costEstimate,
                            onCalculate = { staff, beneficiaries ->
                                viewModel.calculateFirebaseCost(staff, beneficiaries)
                            }
                        )
                    }
                }

                // Error message
                uiState.error?.let { error ->
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Text(
                                text = error,
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                // Bottom spacing
                item { Spacer(modifier = Modifier.height(32.dp)) }
            }
        }
    }

    // Date picker dialog
    if (showDatePicker) {
        DatePickerDialog(
            onDismiss = { showDatePicker = false },
            onDateSelected = { date ->
                viewModel.applyFilters(
                    period = StatsPeriod.CUSTOM,
                    branchId = filterState.selectedBranchId,
                    staffName = filterState.selectedStaffName,
                    mealsFilter = filterState.selectedMealsFilter,
                    typeFilter = filterState.selectedTypeFilter,
                    crossBranchFilter = filterState.selectedCrossBranchFilter,
                    fullCodeSearch = filterState.fullCodeSearch,
                    customDateFrom = date,
                    customDateTo = date
                )
                showDatePicker = false
            }
        )
    }
}

// ==================== FILTERS SECTION ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FiltersSection(
    filterState: StatsFilterState,
    isOwner: Boolean,
    availableStaffNames: List<String>,
    availableBranches: List<Pair<String?, String>>,
    onApplyFilters: (
        period: StatsPeriod,
        branchId: String?,
        staffName: String?,
        mealsFilter: Int?,
        typeFilter: StatsTypeFilter,
        crossBranchFilter: CrossBranchFilter,
        fullCodeSearch: String?
    ) -> Unit,
    onCustomDateClick: () -> Unit,
    onResetFilters: () -> Unit
) {
    var expandedFilters by remember { mutableStateOf(false) }

    // ===== LOCAL DRAFT STATE — not applied until "Apply" button is clicked =====
    var draftPeriod by remember { mutableStateOf(filterState.selectedPeriod) }
    var draftBranchId by remember { mutableStateOf(filterState.selectedBranchId) }
    var draftStaffName by remember { mutableStateOf(filterState.selectedStaffName) }
    var draftMealsFilter by remember { mutableStateOf(filterState.selectedMealsFilter) }
    var draftTypeFilter by remember { mutableStateOf(filterState.selectedTypeFilter) }
    var draftCrossBranchFilter by remember { mutableStateOf(filterState.selectedCrossBranchFilter) }
    var draftFullCodeSearch by remember { mutableStateOf(filterState.fullCodeSearch ?: "") }

    // Sync draft state when filterState changes externally (e.g., reset)
    LaunchedEffect(filterState) {
        draftPeriod = filterState.selectedPeriod
        draftBranchId = filterState.selectedBranchId
        draftStaffName = filterState.selectedStaffName
        draftMealsFilter = filterState.selectedMealsFilter
        draftTypeFilter = filterState.selectedTypeFilter
        draftCrossBranchFilter = filterState.selectedCrossBranchFilter
        draftFullCodeSearch = filterState.fullCodeSearch ?: ""
    }

    // Check if draft differs from applied filters
    val hasPendingChanges = draftPeriod != filterState.selectedPeriod ||
            draftBranchId != filterState.selectedBranchId ||
            draftStaffName != filterState.selectedStaffName ||
            draftMealsFilter != filterState.selectedMealsFilter ||
            draftTypeFilter != filterState.selectedTypeFilter ||
            draftCrossBranchFilter != filterState.selectedCrossBranchFilter ||
            (draftFullCodeSearch.uppercase().trim().takeIf { it.isNotEmpty() }) != filterState.fullCodeSearch

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header with expand/collapse
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedFilters = !expandedFilters },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.FilterList,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "الفلاتر | Filters",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (filterState.hasActiveFilters()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Badge { Text("${filterState.getActiveFilterCount()}") }
                    }
                }
                Row {
                    if (filterState.hasActiveFilters()) {
                        TextButton(onClick = onResetFilters) {
                            Text("إعادة تعيين | Reset", fontSize = 12.sp)
                        }
                    }
                    Icon(
                        if (expandedFilters) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null
                    )
                }
            }

            // Date Period Filter (Always visible)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "📅 الفترة | Period",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StatsPeriod.values().toList()) { period ->
                    FilterChip(
                        selected = draftPeriod == period,
                        onClick = {
                            if (period == StatsPeriod.CUSTOM) {
                                onCustomDateClick()
                            } else {
                                draftPeriod = period
                            }
                        },
                        label = { Text(period.displayNameAr, fontSize = 12.sp) },
                        leadingIcon = if (draftPeriod == period) {
                            { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            // Expandable filters
            if (expandedFilters) {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))

                // FullCode Search
                Text(
                    "🔍 بحث برقم المستفيد | Search by Code",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = draftFullCodeSearch,
                    onValueChange = { draftFullCodeSearch = it.uppercase() },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("مثال: SECC261181", fontSize = 14.sp) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                    trailingIcon = {
                        if (draftFullCodeSearch.isNotEmpty()) {
                            IconButton(onClick = { draftFullCodeSearch = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", Modifier.size(20.dp))
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Type Filter (Login / Consumed / All)
                Text(
                    "📋 النوع | Type",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StatsTypeFilter.values().toList()) { typeFilter ->
                        FilterChip(
                            selected = draftTypeFilter == typeFilter,
                            onClick = { draftTypeFilter = typeFilter },
                            label = { Text(typeFilter.displayNameAr, fontSize = 12.sp) },
                            leadingIcon = if (draftTypeFilter == typeFilter) {
                                { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Cross-Branch Filter
                Text(
                    "🏢 نوع الفرع | Branch Type",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CrossBranchFilter.values().toList()) { crossFilter ->
                        FilterChip(
                            selected = draftCrossBranchFilter == crossFilter,
                            onClick = { draftCrossBranchFilter = crossFilter },
                            label = { Text(crossFilter.displayNameAr, fontSize = 12.sp) },
                            leadingIcon = if (draftCrossBranchFilter == crossFilter) {
                                { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Branch Filter (Owner only)
                if (isOwner && availableBranches.isNotEmpty()) {
                    Text(
                        "🏠 الفرع | Branch",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableBranches) { (id, name) ->
                            FilterChip(
                                selected = draftBranchId == id,
                                onClick = { draftBranchId = id },
                                label = { Text(name, fontSize = 12.sp) },
                                leadingIcon = if (draftBranchId == id) {
                                    { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp)) }
                                } else null
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Staff Filter (By NAME)
                if (availableStaffNames.isNotEmpty()) {
                    Text(
                        "👤 الموظف | Staff",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = draftStaffName == null,
                                onClick = { draftStaffName = null },
                                label = { Text("الكل | All", fontSize = 12.sp) },
                                leadingIcon = if (draftStaffName == null) {
                                    { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp)) }
                                } else null
                            )
                        }
                        items(availableStaffNames) { staffName ->
                            FilterChip(
                                selected = draftStaffName == staffName,
                                onClick = { draftStaffName = staffName },
                                label = { Text(staffName, fontSize = 12.sp, maxLines = 1) },
                                leadingIcon = if (draftStaffName == staffName) {
                                    { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp)) }
                                } else null
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Meals Filter
                Text(
                    "🍽️ عدد الوجبات | Meals Count",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                val mealsOptions = listOf(
                    null to "الكل | All",
                    1 to "1 وجبة",
                    2 to "2 وجبة",
                    3 to "3 وجبات",
                    4 to "4+ وجبات"
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(mealsOptions) { (count, label) ->
                        FilterChip(
                            selected = draftMealsFilter == count,
                            onClick = { draftMealsFilter = count },
                            label = { Text(label, fontSize = 12.sp) },
                            leadingIcon = if (draftMealsFilter == count) {
                                { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }

                // ===== APPLY BUTTON =====
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        onApplyFilters(
                            draftPeriod,
                            draftBranchId,
                            draftStaffName,
                            draftMealsFilter,
                            draftTypeFilter,
                            draftCrossBranchFilter,
                            draftFullCodeSearch.takeIf { it.isNotBlank() }
                        )
                        expandedFilters = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = hasPendingChanges
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (hasPendingChanges) "تطبيق الفلاتر | Apply Filters"
                        else "لا توجد تغييرات | No Changes",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveFiltersChip(
    filterState: StatsFilterState,
    onClear: () -> Unit
) {
    val activeFilters = mutableListOf<String>()

    if (filterState.selectedPeriod != StatsPeriod.TODAY) {
        activeFilters.add(filterState.selectedPeriod.displayNameAr)
    }
    if (filterState.selectedBranchId != null) {
        activeFilters.add("فرع محدد")
    }
    if (filterState.selectedStaffName != null) {
        activeFilters.add(filterState.selectedStaffName)
    }
    if (filterState.selectedMealsFilter != null) {
        activeFilters.add("${filterState.selectedMealsFilter}${if (filterState.selectedMealsFilter == 4) "+" else ""} وجبات")
    }
    if (filterState.selectedTypeFilter != StatsTypeFilter.ALL) {
        activeFilters.add(filterState.selectedTypeFilter.displayNameAr)
    }
    if (filterState.selectedCrossBranchFilter != CrossBranchFilter.ALL) {
        activeFilters.add(filterState.selectedCrossBranchFilter.displayNameAr)
    }
    if (filterState.fullCodeSearch != null) {
        activeFilters.add("🔍 ${filterState.fullCodeSearch}")
    }

    if (activeFilters.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "فلاتر نشطة: ${activeFilters.joinToString(" • ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(onClick = onClear) {
                Icon(Icons.Default.Clear, contentDescription = null, Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("مسح", fontSize = 12.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerDialog(
    onDismiss: () -> Unit,
    onDateSelected: (String) -> Unit
) {
    val datePickerState = rememberDatePickerState()

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val sdf = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH)
                        val date = sdf.format(Date(millis))
                        onDateSelected(date)
                    }
                }
            ) {
                Text("تأكيد | Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء | Cancel")
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

// ==================== SUMMARY CARDS ====================

@Composable
private fun SummaryCardsGrid(stats: DailyStats) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // First row: Login, Served
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                modifier = Modifier.weight(1f),
                title = "تسجيل",
                subtitle = "Login",
                value = stats.loggedInMembers.toString(),
                subValue = "${stats.loggedInMeals} وجبة",
                icon = Icons.Default.Login,
                gradientColors = listOf(AppColors.success, AppColors.successDark)
            )
            StatCard(
                modifier = Modifier.weight(1f),
                title = "تم التقديم",
                subtitle = "Served",
                value = stats.consumedMembers.toString(),
                subValue = "${stats.consumedMeals} وجبة",
                icon = Icons.Default.Restaurant,
                gradientColors = listOf(AppColors.info, AppColors.infoDark)
            )
        }

        // Second row: Guests, Groups
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                modifier = Modifier.weight(1f),
                title = "ضيوف",
                subtitle = "Guests",
                value = stats.guestCount.toString(),
                subValue = "${stats.guestMeals} وجبة",
                icon = Icons.Default.PersonAdd,
                gradientColors = listOf(AppColors.warning, AppColors.warningDark)
            )
            StatCard(
                modifier = Modifier.weight(1f),
                title = "مجموعات",
                subtitle = "Groups",
                value = stats.groupsServed.toString(),
                subValue = "${stats.groupMeals} وجبة",
                icon = Icons.Default.Groups,
                gradientColors = listOf(AppColors.accent, AppColors.accent)
            )
        }

        // Third row: Remaining, Rate
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                modifier = Modifier.weight(1f),
                title = "متبقي",
                subtitle = "Remaining",
                value = stats.remainingMembers.toString(),
                subValue = "${stats.remainingMeals} وجبة",
                icon = Icons.Default.PendingActions,
                gradientColors = listOf(AppColors.errorBright, AppColors.error)
            )
            StatCard(
                modifier = Modifier.weight(1f),
                title = "نسبة التقديم",
                subtitle = "Rate",
                value = "${String.format("%.1f", stats.consumptionRate)}%",
                subValue = "consumption",
                icon = Icons.Default.TrendingUp,
                gradientColors = listOf(AppColors.info, AppColors.infoDark)
            )
        }
    }
}

@Composable
private fun StatCard(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    value: String,
    subValue: String,
    icon: ImageVector,
    gradientColors: List<Color>
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(16.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                val intValue = value.toIntOrNull()
                if (intValue != null) {
                    AnimatedCounter(
                        targetValue = intValue,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                } else {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Text(
                    text = subValue,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
        }
    }
}

// ==================== QUEUE STATS ====================

@Composable
private fun QueueStatsCard(stats: DailyStats) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "طابور الانتظار | Queue",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    Icons.Default.QueuePlayNext,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                QueueStatItem(
                    label = "منتظر",
                    sublabel = "Waiting",
                    value = stats.queueWaiting,
                    color = AppColors.warning
                )
                QueueStatItem(
                    label = "تم التقديم",
                    sublabel = "Served",
                    value = stats.queueServed,
                    color = AppColors.success
                )
                QueueStatItem(
                    label = "غائب",
                    sublabel = "Absent",
                    value = stats.queueAbsent,
                    color = AppColors.errorBright
                )
            }
        }
    }
}

@Composable
private fun QueueStatItem(
    label: String,
    sublabel: String,
    value: Int,
    color: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium
        )
        Text(
            text = sublabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ==================== BRANCH COMPARISON ====================

@Composable
private fun BranchComparisonCard(branches: List<BranchStats>) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("الفرع", modifier = Modifier.weight(1.5f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("تسجيل", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("تقديم", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("ضيوف", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("الإجمالي", modifier = Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            Divider(modifier = Modifier.padding(vertical = 8.dp))

            // Rows
            branches.forEach { branch ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(branch.branchNameAr.ifEmpty { branch.branchName }, modifier = Modifier.weight(1.5f), fontSize = 13.sp)
                    Text(branch.stats.loggedInMembers.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp)
                    Text(branch.stats.consumedMembers.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp)
                    Text(branch.stats.guestCount.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp)
                    Text(
                        (branch.stats.consumedMeals + branch.stats.guestMeals).toString(),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            Divider(modifier = Modifier.padding(vertical = 8.dp))

            // Total
            val totalLogin = branches.sumOf { it.stats.loggedInMembers }
            val totalConsumed = branches.sumOf { it.stats.consumedMembers }
            val totalGuests = branches.sumOf { it.stats.guestCount }
            val totalMeals = branches.sumOf { it.stats.consumedMeals + it.stats.guestMeals }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("الإجمالي", modifier = Modifier.weight(1.5f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(totalLogin.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(totalConsumed.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(totalGuests.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(totalMeals.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            }
        }
    }
}

// ==================== STAFF PERFORMANCE ====================

@Composable
private fun StaffPerformanceCard(staffStats: List<StaffStats>) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("#", modifier = Modifier.width(24.dp), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("الموظف", modifier = Modifier.weight(1.5f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("تسجيل", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("تقديم", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("ضيوف", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("الإجمالي", modifier = Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            Divider(modifier = Modifier.padding(vertical = 8.dp))

            // Staff rows (top 10)
            staffStats.take(10).forEachIndexed { index, staff ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Rank with medal for top 3
                    Box(modifier = Modifier.width(24.dp)) {
                        when (index) {
                            0 -> Text("🥇", fontSize = 14.sp)
                            1 -> Text("🥈", fontSize = 14.sp)
                            2 -> Text("🥉", fontSize = 14.sp)
                            else -> Text("${index + 1}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        staff.staffName,
                        modifier = Modifier.weight(1.5f),
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                    Text(staff.loginCount.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp)
                    Text(staff.consumeCount.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp)
                    Text(staff.guestCount.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp)
                    Text(
                        staff.totalActions.toString(),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                        fontWeight = FontWeight.Bold,
                        color = when (index) {
                            0 -> AppColors.gold
                            1 -> AppColors.textSecondary
                            2 -> AppColors.warning
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        fontSize = 13.sp
                    )
                }
            }

            if (staffStats.size > 10) {
                Text(
                    "... و ${staffStats.size - 10} آخرين",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

// ==================== MATCHED RECORDS (FullCode Search) ====================

@Composable
private fun MatchedRecordsCard(
    records: List<com.darmasr.charity.model.response.MatchedRecord>,
    searchCode: String
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "نتائج البحث عن: $searchCode",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            if (records.isEmpty()) {
                Text(
                    "لم يتم العثور على نتائج | No results found",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                records.forEachIndexed { index, record ->
                    if (index > 0) {
                        Divider(modifier = Modifier.padding(vertical = 8.dp))
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                record.name ?: "Unknown",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                record.fullCode ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Meal count
                            Text(
                                "🍽️ ${record.mealCount ?: 0} وجبات",
                                style = MaterialTheme.typography.bodySmall
                            )

                            // Login time
                            record.loginTime?.let {
                                Text(
                                    "⏰ تسجيل: $it",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            // Consumption time
                            record.consumptionTime?.let {
                                Text(
                                    "✅ تقديم: $it",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.success
                                )
                            }
                        }

                        // Branch info
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "🏢 ${record.branchName ?: "Unknown"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (record.isHomeBranch == false) {
                                Text(
                                    "👤 زائر من فرع آخر",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.warning
                                )
                            }
                        }

                        // Staff info
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            record.loggedByStaffName?.let {
                                Text(
                                    "سجله: $it",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            record.consumedByStaffName?.let {
                                Text(
                                    "قدمه: $it",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Text(
                    "تم العثور على ${records.size} سجل",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

// ==================== CROSS-BRANCH STATS CARD ====================

@Composable
private fun CrossBranchStatsCard(
    homeBranchCount: Int,
    crossBranchCount: Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "📊 إحصائيات الزيارات بين الفروع | Cross-Branch Stats",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        homeBranchCount.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.success
                    )
                    Text(
                        "من الفرع الأصلي",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Home Branch",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Divider(
                    modifier = Modifier
                        .height(60.dp)
                        .width(1.dp)
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        crossBranchCount.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.warning
                    )
                    Text(
                        "زائرين من فروع أخرى",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Cross-Branch Visitors",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Percentage
            val total = homeBranchCount + crossBranchCount
            if (total > 0) {
                val crossPercentage = (crossBranchCount.toFloat() / total * 100).toInt()
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = crossBranchCount.toFloat() / total,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = AppColors.warning,
                    trackColor = AppColors.success
                )
                Text(
                    "$crossPercentage% من الزيارات من فروع أخرى",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

// ==================== GUEST STAFF BREAKDOWN CARD (Task 3) ====================

@Composable
private fun GuestStaffBreakdownCard(entries: List<GuestStaffEntry>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("الموظف | Staff", modifier = Modifier.weight(1.5f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("ضيوف", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("وجبات", modifier = Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // Rows
            entries.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(entry.staffName, modifier = Modifier.weight(1.5f), fontSize = 13.sp)
                    Text(entry.guestCount.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp)
                    Text(entry.totalMeals.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.End, fontSize = 13.sp)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // Total
            val totalGuests = entries.sumOf { it.guestCount }
            val totalMeals = entries.sumOf { it.totalMeals }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("الإجمالي", modifier = Modifier.weight(1.5f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(totalGuests.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(totalMeals.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            }
        }
    }
}

// ==================== FIREBASE COST CALCULATOR (Task 2) ====================

@Composable
private fun FirebaseCostCalculatorCard(
    costEstimate: FirebaseCostEstimate?,
    onCalculate: (staffCount: Int, beneficiariesPerDay: Int) -> Unit
) {
    var staffCount by remember { mutableStateOf("3") }
    var beneficiariesPerDay by remember { mutableStateOf("200") }
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Calculate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "حاسبة تكلفة Firebase | Cost Calculator",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(12.dp))

                // Staff count input
                OutlinedTextField(
                    value = staffCount,
                    onValueChange = { staffCount = it.filter { c -> c.isDigit() } },
                    label = { Text("عدد الموظفين | Staff Count") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.People, null, modifier = Modifier.size(18.dp)) }
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Beneficiaries per day input
                OutlinedTextField(
                    value = beneficiariesPerDay,
                    onValueChange = { beneficiariesPerDay = it.filter { c -> c.isDigit() } },
                    label = { Text("مستفيدين/يوم | Beneficiaries/Day") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Group, null, modifier = Modifier.size(18.dp)) }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Calculate button
                Button(
                    onClick = {
                        val staff = staffCount.toIntOrNull() ?: 3
                        val beneficiaries = beneficiariesPerDay.toIntOrNull() ?: 200
                        onCalculate(staff, beneficiaries)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Calculate, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("حساب التكلفة | Calculate")
                }

                // Result
                costEstimate?.let { estimate ->
                    Spacer(modifier = Modifier.height(12.dp))

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (estimate.estimatedMonthlyCostUSD < 1.0)
                                AppColors.successBg else AppColors.warningBg
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                estimate.breakdown,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
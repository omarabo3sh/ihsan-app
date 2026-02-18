package com.darmasr.charity.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.darmasr.charity.model.UserRole
import com.darmasr.charity.ui.custom_compose.BeneficiaryCard
import com.darmasr.charity.ui.navigationi.Destination
import com.darmasr.charity.ui.viewmodels.AuthViewModel
import com.darmasr.charity.ui.viewmodels.SearchField
import com.darmasr.charity.ui.viewmodels.SearchViewModel
import com.darmasr.charity.util.LocaleHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    navController: NavHostController,
    viewModel: SearchViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isArabic = LocaleHelper.isArabic(context)

    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchField by viewModel.searchField.collectAsState()
    val results by viewModel.paginatedResults.collectAsState()
    val totalResults by viewModel.totalResults.collectAsState()
    val currentPage by viewModel.currentPage.collectAsState()
    val totalPages by viewModel.totalPages.collectAsState()
    val branches by viewModel.branches.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val selectedBranch by viewModel.selectedBranchFilter.collectAsState()
    val selectedMeal by viewModel.selectedMealFilter.collectAsState()
    val hasGroup by viewModel.hasGroupFilter.collectAsState()
    val activeFilters by viewModel.activeFilterCount.collectAsState()

    // Check edit permission
    val currentStaff by authViewModel.currentStaff.collectAsState()
    val canEdit = currentStaff?.getUserRole().let { it == UserRole.OWNER || it == UserRole.ADMIN }

    var showFilters by remember { mutableStateOf(false) }
    var showFieldDropdown by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isArabic) "بحث" else "Search") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    // Filter toggle with badge
                    BadgedBox(
                        badge = {
                            if (activeFilters > 0) Badge { Text("$activeFilters") }
                        }
                    ) {
                        IconButton(onClick = { showFilters = !showFilters }) {
                            Icon(
                                if (showFilters) Icons.Default.FilterListOff else Icons.Default.FilterList,
                                contentDescription = null
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // ==================== SEARCH BAR + FIELD DROPDOWN ====================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Field dropdown button
                Box {
                    OutlinedButton(
                        onClick = { showFieldDropdown = true },
                        shape = RoundedCornerShape(12.dp, 0.dp, 0.dp, 12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
                        modifier = Modifier.height(56.dp)
                    ) {
                        Icon(searchField.icon, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = showFieldDropdown,
                        onDismissRequest = { showFieldDropdown = false }
                    ) {
                        SearchField.entries.forEach { field ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(field.icon, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (isArabic) field.labelAr else field.labelEn)
                                    }
                                },
                                onClick = {
                                    viewModel.setSearchField(field)
                                    showFieldDropdown = false
                                },
                                trailingIcon = {
                                    if (searchField == field) {
                                        Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )
                        }
                    }
                }

                // Search text field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    placeholder = {
                        Text(
                            when (searchField) {
                                SearchField.ALL -> if (isArabic) "بحث..." else "Search..."
                                SearchField.NAME -> if (isArabic) "اسم..." else "Name..."
                                SearchField.CODE -> if (isArabic) "كود..." else "Code..."
                                SearchField.PHONE -> if (isArabic) "هاتف..." else "Phone..."
                                SearchField.NATIONAL_ID -> if (isArabic) "رقم قومي..." else "NID..."
                                SearchField.JOB -> if (isArabic) "وظيفة..." else "Job..."
                            },
                            fontSize = 14.sp
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(Icons.Default.Clear, null)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(0.dp, 12.dp, 12.dp, 0.dp)
                )
            }

            // ==================== FILTERS PANEL ====================
            AnimatedVisibility(visible = showFilters) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    // Branch
                    FilterLabel(if (isArabic) "الفرع" else "Branch")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedBranch == null,
                                onClick = { viewModel.setBranchFilter(null) },
                                label = { Text(if (isArabic) "الكل" else "All") }
                            )
                        }
                        items(branches) { branch ->
                            FilterChip(
                                selected = selectedBranch == branch.branchId,
                                onClick = { viewModel.setBranchFilter(branch.branchId) },
                                label = { Text(if (isArabic) branch.nameAr ?: branch.name else branch.name, maxLines = 1) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Meals
                    FilterLabel(if (isArabic) "الوجبات" else "Meals")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedMeal == null,
                                onClick = { viewModel.setMealFilter(null) },
                                label = { Text(if (isArabic) "الكل" else "All") }
                            )
                        }
                        items(listOf(1, 2, 3, 4, 5)) { n ->
                            FilterChip(
                                selected = selectedMeal == n,
                                onClick = { viewModel.setMealFilter(n) },
                                label = { Text("$n") }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Group
                    FilterLabel(if (isArabic) "المجموعة" else "Group")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = hasGroup == null, onClick = { viewModel.setGroupFilter(null) }, label = { Text(if (isArabic) "الكل" else "All") })
                        FilterChip(selected = hasGroup == true, onClick = { viewModel.setGroupFilter(true) }, label = { Text(if (isArabic) "في مجموعة" else "In group") })
                        FilterChip(selected = hasGroup == false, onClick = { viewModel.setGroupFilter(false) }, label = { Text(if (isArabic) "بدون" else "No group") })
                    }

                    if (activeFilters > 0) {
                        TextButton(
                            onClick = { viewModel.clearAllFilters() },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Default.ClearAll, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isArabic) "مسح الفلاتر" else "Clear all")
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                }
            }

            // ==================== RESULTS HEADER ====================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isArabic) "$totalResults نتيجة" else "$totalResults results",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (totalPages > 1) {
                    Text(
                        if (isArabic) "صفحة $currentPage من $totalPages" else "Page $currentPage / $totalPages",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ==================== RESULTS ====================
            when {
                isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                results.isEmpty() && (searchQuery.isNotEmpty() || activeFilters > 0) -> {
                    EmptyState(
                        icon = Icons.Default.SearchOff,
                        text = if (isArabic) "لا توجد نتائج" else "No results found",
                        modifier = Modifier.weight(1f)
                    )
                }
                results.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Default.Search,
                        text = if (isArabic) "ابدأ البحث أو اختر فلتر" else "Start searching or pick a filter",
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(results, key = { it.fullCode }) { user ->
                            BeneficiaryCard(
                                modifier = Modifier.animateItem(),
                                user = user,
                                isArabic = isArabic,
                                onEdit = if (canEdit) { { userId ->
                                    navController.navigate(Destination.updateUser(userId))
                                } } else null
                            )
                        }
                    }
                }
            }

            // ==================== PAGINATION ====================
            if (totalPages > 1) {
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.prevPage() }, enabled = currentPage > 1) {
                        Icon(Icons.Default.ChevronLeft, null)
                    }

                    getPageRange(currentPage, totalPages).forEach { page ->
                        if (page == currentPage) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text("$page", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        } else {
                            TextButton(
                                onClick = { viewModel.goToPage(page) },
                                modifier = Modifier.size(36.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("$page", fontSize = 13.sp)
                            }
                        }
                    }

                    IconButton(onClick = { viewModel.nextPage() }, enabled = currentPage < totalPages) {
                        Icon(Icons.Default.ChevronRight, null)
                    }
                }
            }
        }
    }
}

// ==================== HELPERS ====================

@Composable
private fun FilterLabel(text: String) {
    Text(
        text, fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun EmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
            Spacer(Modifier.height(8.dp))
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun getPageRange(current: Int, total: Int): List<Int> {
    if (total <= 5) return (1..total).toList()
    val start = maxOf(1, current - 2)
    val end = minOf(total, start + 4)
    val adjustedStart = maxOf(1, end - 4)
    return (adjustedStart..end).toList()
}
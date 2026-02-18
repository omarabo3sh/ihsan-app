package com.darmasr.charity.ui.viewmodels

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.model.BeneficiaryEntity
import com.darmasr.charity.model.BranchEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SearchField(
    val labelEn: String,
    val labelAr: String,
    val icon: ImageVector
) {
    ALL("All fields", "كل الحقول", Icons.Default.Search),
    NAME("Name", "الاسم", Icons.Default.Person),
    CODE("Code", "الكود", Icons.Default.QrCode),
    PHONE("Phone", "الهاتف", Icons.Default.Phone),
    NATIONAL_ID("National ID", "الرقم القومي", Icons.Default.CreditCard),
    JOB("Job", "الوظيفة", Icons.Default.Work)
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val beneficiariesDao: BeneficiariesListDao,
    private val branchDao: BranchDao
) : ViewModel() {

    companion object {
        const val PAGE_SIZE = 20
    }

    // ==================== STATE ====================

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchField = MutableStateFlow(SearchField.ALL)
    val searchField: StateFlow<SearchField> = _searchField.asStateFlow()

    private val _selectedBranchFilter = MutableStateFlow<String?>(null)
    val selectedBranchFilter: StateFlow<String?> = _selectedBranchFilter.asStateFlow()

    private val _selectedMealFilter = MutableStateFlow<Int?>(null)
    val selectedMealFilter: StateFlow<Int?> = _selectedMealFilter.asStateFlow()

    private val _hasGroupFilter = MutableStateFlow<Boolean?>(null)
    val hasGroupFilter: StateFlow<Boolean?> = _hasGroupFilter.asStateFlow()

    private val _branches = MutableStateFlow<List<BranchEntity>>(emptyList())
    val branches: StateFlow<List<BranchEntity>> = _branches.asStateFlow()

    private val _allBeneficiaries = MutableStateFlow<List<BeneficiaryEntity>>(emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _currentPage = MutableStateFlow(1)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    // ==================== FILTERED + PAGINATED ====================

    @OptIn(FlowPreview::class)
    private val _allFilteredResults = combine(
        _searchQuery.debounce(300),
        _allBeneficiaries,
        _searchField,
        _selectedBranchFilter,
        _selectedMealFilter,
        _hasGroupFilter
    ) { params ->
        val query = params[0] as String
        @Suppress("UNCHECKED_CAST")
        val all = params[1] as List<BeneficiaryEntity>
        val field = params[2] as SearchField
        val branchFilter = params[3] as String?
        val mealFilter = params[4] as Int?
        val groupFilter = params[5] as Boolean?

        var results = all

        if (query.isNotBlank()) {
            val q = query.lowercase().trim()
            results = when (field) {
                SearchField.ALL -> results.filter { it.matchesSearch(query) }
                SearchField.NAME -> results.filter { it.name?.lowercase()?.contains(q) == true }
                SearchField.CODE -> results.filter { it.fullCode.lowercase().contains(q) || it.odooId.toString().contains(q) }
                SearchField.PHONE -> results.filter { it.phoneNumber?.contains(q) == true }
                SearchField.NATIONAL_ID -> results.filter { it.nationalId?.contains(q) == true }
                SearchField.JOB -> results.filter { it.job?.lowercase()?.contains(q) == true }
            }
        }

        if (branchFilter != null) results = results.filter { it.branchId == branchFilter }
        if (mealFilter != null) results = results.filter { it.count == mealFilter }
        when (groupFilter) {
            true -> results = results.filter { it.groupId != null }
            false -> results = results.filter { it.groupId == null }
            null -> {}
        }

        results
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalResults: StateFlow<Int> = _allFilteredResults
        .combine(MutableStateFlow(Unit)) { results, _ -> results.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalPages: StateFlow<Int> = _allFilteredResults
        .combine(MutableStateFlow(Unit)) { results, _ ->
            maxOf(1, (results.size + PAGE_SIZE - 1) / PAGE_SIZE)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    val paginatedResults: StateFlow<List<BeneficiaryEntity>> = combine(
        _allFilteredResults,
        _currentPage
    ) { results, page ->
        val start = (page - 1) * PAGE_SIZE
        val end = minOf(start + PAGE_SIZE, results.size)
        if (start < results.size) results.subList(start, end) else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Reset page when any filter changes
    init {
        loadData()
        viewModelScope.launch {
            combine(
                _searchQuery, _searchField, _selectedBranchFilter, _selectedMealFilter, _hasGroupFilter
            ) { _ -> Unit }.collect { _currentPage.value = 1 }
        }
    }

    // ==================== ACTIONS ====================

    private fun loadData() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                _allBeneficiaries.value = beneficiariesDao.getAll()
                _branches.value = branchDao.getAllActiveBranches()
            } catch (_: Exception) {}
            _isLoading.value = false
        }
    }

    fun refresh() { loadData() }
    fun updateSearchQuery(query: String) { _searchQuery.value = query }
    fun setSearchField(field: SearchField) { _searchField.value = field }
    fun setBranchFilter(branchId: String?) { _selectedBranchFilter.value = branchId }
    fun setMealFilter(count: Int?) { _selectedMealFilter.value = count }
    fun setGroupFilter(hasGroup: Boolean?) { _hasGroupFilter.value = hasGroup }

    fun nextPage() { if (_currentPage.value < totalPages.value) _currentPage.value++ }
    fun prevPage() { if (_currentPage.value > 1) _currentPage.value-- }
    fun goToPage(page: Int) { _currentPage.value = page.coerceIn(1, totalPages.value) }

    fun clearAllFilters() {
        _searchQuery.value = ""
        _searchField.value = SearchField.ALL
        _selectedBranchFilter.value = null
        _selectedMealFilter.value = null
        _hasGroupFilter.value = null
        _currentPage.value = 1
    }

    val activeFilterCount: StateFlow<Int> = combine(
        _selectedBranchFilter, _selectedMealFilter, _hasGroupFilter
    ) { branch, meal, group ->
        listOfNotNull(branch, meal, group).size
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
}
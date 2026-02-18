package com.darmasr.charity.model

import com.darmasr.charity.model.response.MatchedRecord

/**
 * Sprint 16: Statistics data models
 *
 * Daily statistics for a branch or all branches
 * Updated with crossBranch and fullCode filter support
 */
data class DailyStats(
    val date: String = "",
    val branchId: String? = null,
    val branchName: String? = null,

    // Login stats
    val loggedInMembers: Int = 0,
    val loggedInMeals: Int = 0,

    // Consumption stats
    val consumedMembers: Int = 0,
    val consumedMeals: Int = 0,

    // Queue stats
    val queueWaiting: Int = 0,
    val queueServed: Int = 0,
    val queueAbsent: Int = 0,

    // Guest stats
    val guestCount: Int = 0,
    val guestMeals: Int = 0,

    // Group stats
    val groupsServed: Int = 0,
    val groupMeals: Int = 0,

    // Cross-branch stats (when crossBranch filter is used)
    val homeBranchCount: Int = 0,
    val crossBranchCount: Int = 0,

    // Matched records (when fullCode filter is used)
    val matchedRecords: List<MatchedRecord>? = null
) {
    // Calculated fields
    val remainingMembers: Int
        get() = loggedInMembers - consumedMembers

    val remainingMeals: Int
        get() = loggedInMeals - consumedMeals

    val consumptionRate: Float
        get() = if (loggedInMembers > 0) {
            (consumedMembers.toFloat() / loggedInMembers * 100)
        } else 0f

    val totalMealsServed: Int
        get() = consumedMeals + guestMeals + groupMeals

    val queueTotal: Int
        get() = queueWaiting + queueServed + queueAbsent

    // Check if cross-branch data is available
    val hasCrossBranchData: Boolean
        get() = homeBranchCount > 0 || crossBranchCount > 0

    // Check if fullCode search returned results
    val hasMatchedRecords: Boolean
        get() = !matchedRecords.isNullOrEmpty()
}

/**
 * Branch-specific statistics with additional metadata
 */
data class BranchStats(
    val branchId: String,
    val branchName: String,
    val branchNameAr: String = "",
    val stats: DailyStats,
    val staffCount: Int = 0,
    val isActive: Boolean = true
)

/**
 * Staff performance statistics
 */
data class StaffStats(
    val staffId: String,
    val staffName: String,
    val branchId: String,
    val branchName: String,
    val loginCount: Int = 0,
    val consumeCount: Int = 0,
    val guestCount: Int = 0,
    val date: String = ""
) {
    val totalActions: Int
        get() = loginCount + consumeCount + guestCount
}

/**
 * Statistics filter options
 */
data class StatsFilter(
    val period: StatsPeriod = StatsPeriod.TODAY,
    val dateFrom: String? = null,       // For custom range
    val dateTo: String? = null,         // For custom range
    val branchId: String? = null,       // null = all branches (owner only)
    val staffId: String? = null,        // null = all staff
    val mealCountFilter: MealCountFilter = MealCountFilter.ALL,
    val typeFilter: StatsTypeFilter = StatsTypeFilter.ALL,
    val crossBranchFilter: CrossBranchFilter = CrossBranchFilter.ALL,
    val fullCodeSearch: String? = null  // Search by fullCode (e.g., "SECC261181")
)

/**
 * Time period for stats
 */
enum class StatsPeriod(val days: Int, val displayName: String, val displayNameAr: String) {
    TODAY(0, "Today", "اليوم"),
    YESTERDAY(1, "Yesterday", "أمس"),
    THIS_WEEK(7, "This Week", "هذا الأسبوع"),
    THIS_MONTH(30, "This Month", "هذا الشهر"),
    CUSTOM(-1, "Custom", "مخصص")
}

/**
 * Meal count filter options
 */
enum class MealCountFilter(val value: Int?, val displayName: String, val displayNameAr: String) {
    ALL(null, "All", "الكل"),
    ONE(1, "1 Meal", "وجبة واحدة"),
    TWO(2, "2 Meals", "وجبتين"),
    THREE(3, "3 Meals", "3 وجبات"),
    FOUR_PLUS(4, "4+ Meals", "4+ وجبات")
}

/**
 * Type filter for statistics (login/consumed/both)
 */
enum class StatsTypeFilter(val value: String?, val displayName: String, val displayNameAr: String) {
    ALL(null, "All", "الكل"),
    LOGIN("login", "Login Only", "تسجيل فقط"),
    CONSUMED("consumed", "Consumed Only", "تقديم فقط"),
    GUESTS("guests", "Guests Only", "ضيوف فقط")
}

/**
 * Cross-branch filter for tracking users across branches
 */
enum class CrossBranchFilter(val value: String?, val displayName: String, val displayNameAr: String) {
    ALL(null, "All Users", "كل المستخدمين"),
    HOME("home", "Home Branch Only", "الفرع الأصلي فقط"),
    CROSS("cross", "Cross-Branch Only", "زائرين من فروع أخرى")
}

/**
 * Staff item for dropdown
 */
data class StaffFilterItem(
    val staffId: String,
    val staffName: String,
    val branchName: String = ""
)
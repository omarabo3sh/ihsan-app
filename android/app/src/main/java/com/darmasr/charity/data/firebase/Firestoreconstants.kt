package com.darmasr.charity.data.firebase

/**
 * Constants for Firestore collections and fields
 * Centralized location to avoid typos and ensure consistency
 *
 * SPRINT 15-17 FIX: Document IDs now use fullCode instead of odooId
 * to prevent cross-branch collisions (DMQ261181 vs SECC261181)
 */
object FirestoreConstants {

    // ==================== COLLECTION NAMES ====================

    object Collections {
        const val GUESTS = "guests"
        const val CONSUMPTION = "consumption"
        const val ATTENDANCE = "attendance"
        const val GROUPS = "groups"
        const val GROUP_MEMBERS = "group_members"
        const val BENEFICIARIES = "beneficiaries"
        const val DAILY_STATS = "daily_stats"
    }

    // ==================== GUEST FIELDS ====================

    object GuestFields {
        const val GUEST_ID = "guestId"
        const val NAME = "name"
        const val PHONE_NUMBER = "phoneNumber"
        const val MEAL_COUNT = "mealCount"
        const val DATE = "date"
        const val SERVED_AT = "servedAt"
        const val STAFF_ID = "staffId"
        const val STAFF_NAME = "staffName"
        const val BRANCH_ID = "branchId"
        const val BRANCH_NAME = "branchName"
        const val CREATED_AT = "createdAt"
        const val IS_SYNCED_TO_SHEETS = "syncedToSheets"
    }

    // ==================== CONSUMPTION FIELDS ====================

    object ConsumptionFields {
        const val ODOO_ID = "odooId"
        const val ODOO_NAME = "odooName"
        const val FULL_CODE = "fullCode"  // SPRINT 15-17: Added
        const val MEAL_COUNT = "mealCount"
        const val DATE = "date"
        const val CONSUMED_AT = "consumedAt"
        const val COLLECTED_BY_ID = "collectedById"
        const val COLLECTED_BY_NAME = "collectedByName"
        const val STAFF_ID = "staffId"
        const val STAFF_NAME = "staffName"
        const val BRANCH_ID = "branchId"
        const val BRANCH_NAME = "branchName"
        const val GROUP_ID = "groupId"
        const val GROUP_NAME = "groupName"
        const val IS_GROUP_CONSUMPTION = "isGroupConsumption"
        const val CREATED_AT = "createdAt"
        const val IS_SYNCED_TO_SHEETS = "isSyncedToSheets"
    }

    // ==================== ATTENDANCE FIELDS ====================

    object AttendanceFields {
        const val ODOO_ID = "odooId"
        const val ODOO_NAME = "odooName"
        const val FULL_CODE = "fullCode"  // SPRINT 15-17: Added
        const val DATE = "date"
        const val LOGIN_TIME = "loginTime"
        const val MEAL_COUNT = "mealCount"
        const val STAFF_ID = "staffId"
        const val STAFF_NAME = "staffName"
        const val BRANCH_ID = "branchId"
        const val BRANCH_NAME = "branchName"
        const val STATUS = "status"
        const val SERVED_AT = "servedAt"
        const val SERVED_BY_STAFF_ID = "servedByStaffId"
        const val SERVED_BY_STAFF_NAME = "servedByStaffName"
        const val CREATED_AT = "createdAt"
        const val IS_SYNCED_TO_SHEETS = "isSyncedToSheets"
    }

    // ==================== GROUP FIELDS ====================

    object GroupFields {
        const val GROUP_ID = "groupId"
        const val GROUP_NAME = "groupName"
        const val HEAD_ID = "headId"
        const val HEAD_NAME = "headName"
        const val TOTAL_MEMBERS = "totalMembers"
        const val TOTAL_MEALS = "totalMeals"
        const val BRANCH_ID = "branchId"
        const val IS_ACTIVE = "isActive"
        const val CREATED_AT = "createdAt"
        const val UPDATED_AT = "updatedAt"
    }

    // ==================== GROUP MEMBER FIELDS ====================

    object GroupMemberFields {
        const val ODOO_ID = "odooId"
        const val ODOO_NAME = "odooName"
        const val GROUP_ID = "groupId"
        const val GROUP_NAME = "groupName"
        const val MEAL_COUNT = "mealCount"
        const val IS_HEAD = "isHead"
        const val CAN_COLLECT = "canCollect"
        const val JOINED_AT = "joinedAt"
        const val UPDATED_AT = "updatedAt"
    }

    // ==================== BENEFICIARY FIELDS ====================

    object BeneficiaryFields {
        const val ODOO_ID = "odooId"
        const val NAME = "name"
        const val NAME_EN = "nameEn"
        const val NATIONAL_ID = "nationalId"
        const val PHONE_NUMBER = "phoneNumber"
        const val MEAL_COUNT = "mealCount"
        const val IMAGE = "image"
        const val ID_CARD_IMAGE = "idCardImage"
        const val GROUP_ID = "groupId"
        const val GROUP_NAME = "groupName"
        const val BRANCH_ID = "branchId"
        const val IS_ACTIVE = "isActive"
        const val CREATED_AT = "createdAt"
        const val UPDATED_AT = "updatedAt"
    }

    // ==================== DAILY STATS FIELDS ====================

    object DailyStatsFields {
        const val DATE = "date"
        const val BRANCH_ID = "branchId"
        const val BRANCH_NAME = "branchName"
        const val TOTAL_BENEFICIARIES = "totalBeneficiaries"
        const val TOTAL_MEALS = "totalMeals"
        const val LOGIN_COUNT = "loginCount"
        const val LOGIN_MEALS = "loginMeals"
        const val CONSUMPTION_COUNT = "consumptionCount"
        const val CONSUMED_MEALS = "consumedMeals"
        const val GUEST_COUNT = "guestCount"
        const val GUEST_MEALS = "guestMeals"
        const val UPDATED_AT = "updatedAt"
    }

    // ==================== ATTENDANCE STATUS ====================

    object AttendanceStatus {
        const val WAITING = "waiting"
        const val SERVED = "served"
        const val ABSENT = "absent"
    }

    // ==================== DOCUMENT ID HELPERS ====================
    // SPRINT 15-17 FIX: All document IDs now use fullCode to prevent cross-branch collision

    /**
     * Generate document ID for consumption using fullCode
     * SPRINT 15-17 FIX: Uses fullCode instead of odooId
     *
     * @param date The date string (e.g., "01Feb2026")
     * @param fullCode The full code with prefix (e.g., "SECC261181")
     * @return Document ID like "01Feb2026_SECC261181"
     */
    fun consumptionDocId(date: String, fullCode: String): String {
        return "${date}_${fullCode.uppercase()}"
    }

    /**
     * @deprecated Use consumptionDocId(date, fullCode) instead
     * Kept for backward compatibility during migration
     */
    @Deprecated("Use consumptionDocId(date, fullCode) instead", ReplaceWith("consumptionDocId(date, fullCode)"))
    fun consumptionDocIdLegacy(date: String, odooId: Int): String {
        return "${date}_${odooId}"
    }

    /**
     * Generate document ID for attendance using fullCode
     * SPRINT 15-17 FIX: Uses fullCode instead of odooId
     *
     * @param date The date string (e.g., "01Feb2026")
     * @param fullCode The full code with prefix (e.g., "SECC261181")
     * @return Document ID like "01Feb2026_SECC261181"
     */
    fun attendanceDocId(date: String, fullCode: String): String {
        return "${date}_${fullCode.uppercase()}"
    }

    /**
     * @deprecated Use attendanceDocId(date, fullCode) instead
     * Kept for backward compatibility during migration
     */
    @Deprecated("Use attendanceDocId(date, fullCode) instead", ReplaceWith("attendanceDocId(date, fullCode)"))
    fun attendanceDocIdLegacy(date: String, odooId: Int): String {
        return "${date}_${odooId}"
    }

    /**
     * Generate document ID for guest: {date}_{guestId}
     */
    fun guestDocId(date: String, guestId: Int): String {
        return "${date}_${guestId}"
    }

    /**
     * Generate document ID for daily stats: {date}_{branchId}
     */
    fun dailyStatsDocId(date: String, branchId: String): String {
        return "${date}_${branchId}"
    }

    /**
     * Generate group ID from head's odoo ID
     */
    fun groupIdFromHeadId(headOdooId: Int): String {
        return "group_$headOdooId"
    }
}
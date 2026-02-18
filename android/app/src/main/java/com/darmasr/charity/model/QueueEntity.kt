package com.darmasr.charity.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Queue entity for local Room database.
 *
 * ARCHITECTURE UPDATE: Merged attendance data into queue.
 * Queue is now the single source of truth for daily operations.
 *
 * - odooId: Numeric ID for local Room operations and API calls
 * - fullCode: Used as Firebase key to prevent cross-branch collision
 * - loginTime/consumptionTime: Formatted time strings for Sheets export
 * - collectedById/Name: Who physically collected the meals (may differ from served staff)
 * - isHomeForConsumption: Whether consumption happened at user's home branch
 *
 * Firebase path: /queues/{branchId}/{date}/items/{fullCode}
 */
@Entity(
    tableName = "queue_entity",
    indices = [
        Index(value = ["todayDate"]),
        Index(value = ["fullCode", "todayDate"], unique = true),
        Index(value = ["odooId"]),
        Index(value = ["status"])
    ]
)
data class QueueEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val todayDate: String = "",

    // ==================== USER IDENTIFICATION ====================

    val odooId: Int = 0,
    val fullCode: String? = null,
    val userName: String = "",
    val mealCount: Int = 1,

    // ==================== QUEUE STATUS ====================

    val queueNumber: Int = 0,
    val status: QueueStatus = QueueStatus.WAITING,

    // ==================== TIMESTAMPS ====================

    val addedAt: Long = 0L,
    val servedAt: Long? = null,
    val markedAbsentAt: Long? = null,

    // ==================== FORMATTED TIMES (for Sheets export) ====================

    /** Formatted login time string (e.g., "10:30 AM") */
    val loginTime: String? = null,

    /** Formatted consumption time string (e.g., "11:45 AM") */
    val consumptionTime: String? = null,

    // ==================== STAFF TRACKING ====================

    val addedByStaffId: String? = null,
    val addedByStaffName: String? = null,
    val servedByStaffId: String? = null,
    val servedByStaffName: String? = null,
    val markedAbsentByStaffId: String? = null,
    val markedAbsentByStaffName: String? = null,

    // ==================== COLLECTION TRACKING (merged from attendance) ====================

    /** Who physically collected the meals (may differ from servedBy staff) */
    val collectedById: String? = null,
    val collectedByName: String? = null,

    // ==================== BRANCH INFO ====================

    val branchId: String? = null,
    val branchName: String? = null,

    /** User's home branch (from beneficiary record) */
    val userHomeBranchId: String? = null,
    val userHomeBranchName: String? = null,

    /** True if user is being served at their home branch */
    val isHomeBranch: Boolean = true,

    /** True if consumption (serve) happened at user's home branch */
    val isHomeForConsumption: Boolean? = null,

    /** True if this record was already synced to Google Sheets (e.g., via group consume) */
    val syncedToSheets: Boolean = false

) {
    // ==================== BACKWARD COMPATIBILITY ====================

    @Deprecated("Use odooId instead", ReplaceWith("odooId"))
    val userId: Int get() = odooId

    // ==================== HELPERS ====================

    fun getDisplayCode(): String {
        return fullCode ?: odooId.toString()
    }

    fun getFirebaseKey(): String {
        return fullCode?.uppercase()
            ?: throw IllegalStateException("QueueEntity has no fullCode, cannot get Firebase key")
    }

    fun isCrossBranchVisit(): Boolean = !isHomeBranch

    fun getLoginTimeFormatted(): String {
        // Use stored loginTime string if available, else format from timestamp
        if (!loginTime.isNullOrEmpty()) return loginTime
        if (addedAt == 0L) return ""
        val sdf = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.ENGLISH)
        return sdf.format(java.util.Date(addedAt))
    }

    fun getServedTimeFormatted(): String? {
        // Use stored consumptionTime string if available, else format from timestamp
        if (!consumptionTime.isNullOrEmpty()) return consumptionTime
        if (servedAt == null) return null
        val sdf = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.ENGLISH)
        return sdf.format(java.util.Date(servedAt))
    }

    fun getWaitTimeMinutes(): Long {
        val now = System.currentTimeMillis()
        return (now - addedAt) / 60000
    }

    /** Check if user has logged in (is in queue) */
    fun hasLoggedIn(): Boolean = true  // If entity exists, user logged in

    /** Check if user has consumed (been served) */
    fun hasConsumed(): Boolean = status == QueueStatus.SERVED

    companion object {
        fun fromBeneficiary(
            beneficiary: BeneficiaryEntity,
            queueNumber: Int,
            branchId: String,
            branchName: String?,
            trackingInfo: StaffTrackingInfo?
        ): QueueEntity {
            val now = System.currentTimeMillis()
            val isHomeBranch = beneficiary.branchId == null || beneficiary.branchId == branchId
            val sdf = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.ENGLISH)

            return QueueEntity(
                todayDate = com.darmasr.charity.util.todayDate(),
                odooId = beneficiary.odooId,
                fullCode = beneficiary.fullCode?.uppercase(),
                userName = beneficiary.name ?: "",
                mealCount = beneficiary.count,
                queueNumber = queueNumber,
                status = QueueStatus.WAITING,
                addedAt = now,
                loginTime = sdf.format(java.util.Date(now)),
                addedByStaffId = trackingInfo?.staffId,
                addedByStaffName = trackingInfo?.staffName,
                branchId = branchId,
                branchName = branchName,
                userHomeBranchId = beneficiary.branchId,
                userHomeBranchName = beneficiary.branchName,
                isHomeBranch = isHomeBranch
            )
        }
    }
}
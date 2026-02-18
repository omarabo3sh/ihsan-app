package com.darmasr.charity.model

import com.google.firebase.database.IgnoreExtraProperties
import com.google.firebase.database.PropertyName

/**
 * Firebase model for queue items
 * Used for serialization/deserialization with Firebase Realtime Database
 *
 * ARCHITECTURE UPDATE: Merged attendance fields into queue.
 * Queue is now the single source of truth for daily operations.
 *
 * Firebase path: /queues/{branchId}/{date}/items/{fullCode}
 */
@IgnoreExtraProperties
data class QueueFirebaseModel(

    @get:PropertyName("odooId")
    @set:PropertyName("odooId")
    var odooId: Int = 0,

    @get:PropertyName("fullCode")
    @set:PropertyName("fullCode")
    var fullCode: String = "",

    @get:PropertyName("userName")
    @set:PropertyName("userName")
    var userName: String = "",

    @get:PropertyName("mealCount")
    @set:PropertyName("mealCount")
    var mealCount: Int = 1,

    @get:PropertyName("queueNumber")
    @set:PropertyName("queueNumber")
    var queueNumber: Int = 0,

    @get:PropertyName("status")
    @set:PropertyName("status")
    var status: String = "WAITING",

    @get:PropertyName("branchId")
    @set:PropertyName("branchId")
    var branchId: String = "",

    @get:PropertyName("branchName")
    @set:PropertyName("branchName")
    var branchName: String? = null,

    @get:PropertyName("userHomeBranchId")
    @set:PropertyName("userHomeBranchId")
    var userHomeBranchId: String? = null,

    @get:PropertyName("userHomeBranchName")
    @set:PropertyName("userHomeBranchName")
    var userHomeBranchName: String? = null,

    @get:PropertyName("isHomeBranch")
    @set:PropertyName("isHomeBranch")
    var isHomeBranch: Boolean = true,

    @get:PropertyName("todayDate")
    @set:PropertyName("todayDate")
    var todayDate: String = "",

    @get:PropertyName("addedAt")
    @set:PropertyName("addedAt")
    var addedAt: Long = 0L,

    @get:PropertyName("servedAt")
    @set:PropertyName("servedAt")
    var servedAt: Long? = null,

    @get:PropertyName("markedAbsentAt")
    @set:PropertyName("markedAbsentAt")
    var markedAbsentAt: Long? = null,

    // ==================== FORMATTED TIMES (for Sheets export) ====================

    @get:PropertyName("loginTime")
    @set:PropertyName("loginTime")
    var loginTime: String? = null,

    @get:PropertyName("consumptionTime")
    @set:PropertyName("consumptionTime")
    var consumptionTime: String? = null,

    // ==================== STAFF TRACKING ====================

    @get:PropertyName("addedByStaffId")
    @set:PropertyName("addedByStaffId")
    var addedByStaffId: String? = null,

    @get:PropertyName("addedByStaffName")
    @set:PropertyName("addedByStaffName")
    var addedByStaffName: String? = null,

    @get:PropertyName("servedByStaffId")
    @set:PropertyName("servedByStaffId")
    var servedByStaffId: String? = null,

    @get:PropertyName("servedByStaffName")
    @set:PropertyName("servedByStaffName")
    var servedByStaffName: String? = null,

    @get:PropertyName("markedAbsentByStaffId")
    @set:PropertyName("markedAbsentByStaffId")
    var markedAbsentByStaffId: String? = null,

    @get:PropertyName("markedAbsentByStaffName")
    @set:PropertyName("markedAbsentByStaffName")
    var markedAbsentByStaffName: String? = null,

    // ==================== COLLECTION TRACKING (merged from attendance) ====================

    @get:PropertyName("collectedById")
    @set:PropertyName("collectedById")
    var collectedById: String? = null,

    @get:PropertyName("collectedByName")
    @set:PropertyName("collectedByName")
    var collectedByName: String? = null,

    // ==================== CONSUMPTION BRANCH TRACKING ====================

    @get:PropertyName("isHomeForConsumption")
    @set:PropertyName("isHomeForConsumption")
    var isHomeForConsumption: Boolean? = null,

    @get:PropertyName("syncedToSheets")
    @set:PropertyName("syncedToSheets")
    var syncedToSheets: Boolean = false

) {
    fun toEntity(): QueueEntity {
        return QueueEntity(
            id = 0,
            todayDate = todayDate,
            odooId = odooId,
            fullCode = fullCode.takeIf { it.isNotBlank() },
            userName = userName,
            mealCount = mealCount,
            queueNumber = queueNumber,
            status = try {
                QueueStatus.valueOf(status)
            } catch (e: Exception) {
                QueueStatus.WAITING
            },
            addedAt = addedAt,
            servedAt = servedAt,
            markedAbsentAt = markedAbsentAt,
            loginTime = loginTime,
            consumptionTime = consumptionTime,
            addedByStaffId = addedByStaffId,
            addedByStaffName = addedByStaffName,
            servedByStaffId = servedByStaffId,
            servedByStaffName = servedByStaffName,
            markedAbsentByStaffId = markedAbsentByStaffId,
            markedAbsentByStaffName = markedAbsentByStaffName,
            collectedById = collectedById,
            collectedByName = collectedByName,
            branchId = branchId.takeIf { it.isNotBlank() },
            branchName = branchName,
            userHomeBranchId = userHomeBranchId,
            userHomeBranchName = userHomeBranchName,
            isHomeBranch = isHomeBranch,
            isHomeForConsumption = isHomeForConsumption,
            syncedToSheets = syncedToSheets,
        )
    }

    fun getFirebaseKey(): String = fullCode.uppercase()

    companion object {
        fun fromEntity(entity: QueueEntity): QueueFirebaseModel {
            return QueueFirebaseModel(
                odooId = entity.odooId,
                fullCode = entity.fullCode ?: entity.odooId.toString(),
                userName = entity.userName,
                mealCount = entity.mealCount,
                queueNumber = entity.queueNumber,
                status = entity.status.name,
                branchId = entity.branchId ?: "",
                branchName = entity.branchName,
                userHomeBranchId = entity.userHomeBranchId,
                userHomeBranchName = entity.userHomeBranchName,
                isHomeBranch = entity.isHomeBranch,
                todayDate = entity.todayDate,
                addedAt = entity.addedAt,
                servedAt = entity.servedAt,
                markedAbsentAt = entity.markedAbsentAt,
                loginTime = entity.loginTime,
                consumptionTime = entity.consumptionTime,
                addedByStaffId = entity.addedByStaffId,
                addedByStaffName = entity.addedByStaffName,
                servedByStaffId = entity.servedByStaffId,
                servedByStaffName = entity.servedByStaffName,
                markedAbsentByStaffId = entity.markedAbsentByStaffId,
                markedAbsentByStaffName = entity.markedAbsentByStaffName,
                collectedById = entity.collectedById,
                collectedByName = entity.collectedByName,
                isHomeForConsumption = entity.isHomeForConsumption,
                syncedToSheets = entity.syncedToSheets,
            )
        }
    }
}
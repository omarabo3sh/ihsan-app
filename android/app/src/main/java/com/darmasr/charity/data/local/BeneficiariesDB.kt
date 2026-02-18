package com.darmasr.charity.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.darmasr.charity.data.local.dao.*
import com.darmasr.charity.model.*

/**
 * Room Database for Charity App
 *
 * SPRINT 15-17: Version 19 - AttendanceEntity PK changed from id to fullCode
 * SPRINT B: Version 20 - Added isHomeForConsumption to AttendanceEntity
 *
 * Includes all entities:
 * - BeneficiaryEntity: Beneficiaries list (PK: fullCode)
 * - AttendanceEntity: Daily attendance log (PK: fullCode) ← CHANGED IN v19, isHomeForConsumption added in v20
 * - GroupEntity: Groups
 * - GroupMemberEntity: Group members
 * - GroupMealEntity: Group meal assignments
 * - GroupMealPickupEntity: Group meal pickups
 * - QueueEntity: Queue management
 * - BranchEntity: Branches
 * - StaffEntity: Staff members
 * - GuestEntity: Guest records
 */
@Database(
    entities = [
        BeneficiaryEntity::class,
        AttendanceEntity::class,
        GroupEntity::class,
        GroupMemberEntity::class,
        GroupMealEntity::class,
        GroupMealPickupEntity::class,
        QueueEntity::class,
        BranchEntity::class,
        StaffEntity::class,
        GuestEntity::class
    ],
    version = 26,  // Unique index on QueueEntity(fullCode, todayDate) to prevent duplicate rows
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class BeneficiariesDB : RoomDatabase() {

    abstract fun beneficiariesListDao(): BeneficiariesListDao

    abstract fun attendanceLogDao(): AttendanceLogDao

    abstract fun groupDao(): GroupDao

    abstract fun groupMealDao(): GroupMealDao

    abstract fun queueDao(): QueueDao

    abstract fun branchDao(): BranchDao

    abstract fun staffDao(): StaffDao

    abstract fun guestDao(): GuestDao
}

/**
 * Type converters for Room
 * Converts enums and complex types to/from primitives for Room storage
 */
class Converters {

    // ==================== QueueStatus ====================

    @TypeConverter
    fun fromQueueStatus(status: QueueStatus?): String? {
        return status?.name
    }

    @TypeConverter
    fun toQueueStatus(value: String?): QueueStatus? {
        return value?.let {
            try {
                QueueStatus.valueOf(it)
            } catch (e: IllegalArgumentException) {
                QueueStatus.WAITING
            }
        }
    }

    // ==================== StaffRole ====================

    @TypeConverter
    fun fromStaffRole(role: StaffRole?): String? {
        return role?.name
    }

    @TypeConverter
    fun toStaffRole(value: String?): StaffRole? {
        return value?.let {
            try {
                StaffRole.valueOf(it)
            } catch (e: IllegalArgumentException) {
                StaffRole.STAFF
            }
        }
    }

    // ==================== List<String> ====================

    @TypeConverter
    fun fromStringList(list: List<String>?): String? {
        return list?.joinToString(",")
    }

    @TypeConverter
    fun toStringList(value: String?): List<String>? {
        return value?.split(",")?.filter { it.isNotEmpty() }
    }

    // ==================== List<Int> ====================

    @TypeConverter
    fun fromIntList(list: List<Int>?): String? {
        return list?.joinToString(",")
    }

    @TypeConverter
    fun toIntList(value: String?): List<Int>? {
        return value?.split(",")?.filter { it.isNotEmpty() }?.map { it.toInt() }
    }
}
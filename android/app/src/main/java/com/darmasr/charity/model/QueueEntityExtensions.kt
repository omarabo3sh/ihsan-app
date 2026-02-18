package com.darmasr.charity.model

import java.text.SimpleDateFormat
import java.util.*

/**
 * Extension properties for QueueEntity
 * Provides aliased names for UI compatibility
 *
 * SPRINT 13B: Added fullCode display helper
 */

// ==================== ALIASED PROPERTIES ====================

/** Alias for userId */
val QueueEntity.odooId: Int
    get() = userId

/** Alias for userName */
val QueueEntity.name: String
    get() = userName

/** Alias for mealCount */
val QueueEntity.count: Int
    get() = mealCount

// ==================== SPRINT 13B - FULL CODE DISPLAY ====================

/**
 * Get display code - fullCode if available, otherwise userId
 * Use this in UI to show the proper code format
 */
val QueueEntity.displayCode: String
    get() = fullCode ?: userId.toString()

/**
 * Get display name with code
 * Example: "أحمد محمد (DMQ260001)"
 */
fun QueueEntity.getDisplayNameWithCode(): String {
    val code = displayCode
    return "$userName ($code)"
}

/**
 * Get display name with meal count and code
 * Example: "أحمد محمد (3) - DMQ260001"
 */
fun QueueEntity.getFullDisplayInfo(): String {
    val code = displayCode
    return if (mealCount > 1) {
        "$userName ($mealCount) - $code"
    } else {
        "$userName - $code"
    }
}

// ==================== FORMATTED TIME PROPERTIES ====================

private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
private val timeFormatShort = SimpleDateFormat("HH:mm", Locale.getDefault())

/** Login time as formatted string (HH:mm:ss) */
val QueueEntity.loginTime: String
    get() = if (addedAt > 0) timeFormat.format(Date(addedAt)) else ""

/** Login time as formatted string (HH:mm) */
val QueueEntity.loginTimeShort: String
    get() = if (addedAt > 0) timeFormatShort.format(Date(addedAt)) else ""

/** Login timestamp (alias for addedAt) */
val QueueEntity.loginTimestamp: Long
    get() = addedAt

/** Served time as formatted string (HH:mm:ss) - shadows the Long? property */
val QueueEntity.servedAtTime: String
    get() = servedAt?.let { timeFormat.format(Date(it)) } ?: ""

/** Marked absent time as formatted string (HH:mm:ss) */
val QueueEntity.markedAbsentAtTime: String
    get() = markedAbsentAt?.let { timeFormat.format(Date(it)) } ?: ""

// ==================== DISPLAY HELPERS ====================

/**
 * Get display name with meal count
 */
fun QueueEntity.getDisplayName(): String {
    return if (mealCount > 1) {
        "$userName ($mealCount)"
    } else {
        userName
    }
}

/**
 * Get status display text (English)
 */
fun QueueEntity.getStatusText(): String {
    return when (status) {
        QueueStatus.WAITING -> "Waiting"
        QueueStatus.SERVED -> "Served"
        QueueStatus.ABSENT -> "Absent"
        QueueStatus.SERVING -> "Serving"
        QueueStatus.SKIPPED -> "Skipped"
    }
}

/**
 * Get status display text (Arabic)
 */
fun QueueEntity.getStatusTextArabic(): String {
    return when (status) {
        QueueStatus.WAITING -> "في الانتظار"
        QueueStatus.SERVED -> "تم الاستلام"
        QueueStatus.ABSENT -> "غائب"
        QueueStatus.SERVING -> "قيد الخدمة"
        QueueStatus.SKIPPED -> "تم تخطيه"
    }
}

/**
 * Check if user is waiting
 */
val QueueEntity.isWaiting: Boolean
    get() = status == QueueStatus.WAITING

/**
 * Check if user is served
 */
val QueueEntity.isServed: Boolean
    get() = status == QueueStatus.SERVED

/**
 * Check if user is absent
 */
val QueueEntity.isAbsent: Boolean
    get() = status == QueueStatus.ABSENT

/**
 * Get wait time in minutes since added to queue
 */
fun QueueEntity.getWaitTimeMinutes(): Long {
    if (addedAt <= 0) return 0
    val now = System.currentTimeMillis()
    return (now - addedAt) / 60000 // Convert ms to minutes
}

/**
 * Get formatted wait time string
 */
fun QueueEntity.getWaitTimeFormatted(): String {
    val minutes = getWaitTimeMinutes()
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}

/**
 * Get formatted wait time string (Arabic)
 */
fun QueueEntity.getWaitTimeFormattedArabic(): String {
    val minutes = getWaitTimeMinutes()
    return when {
        minutes < 1 -> "الآن"
        minutes < 60 -> "$minutes دقيقة"
        else -> "${minutes / 60} ساعة ${minutes % 60} دقيقة"
    }
}
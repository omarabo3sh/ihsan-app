package com.darmasr.charity.model

/**
 * Queue Statistics Data Class
 * Used by QueueRepository for tracking queue status
 */
data class QueueStats(
    /** Number of people waiting to be served */
    val totalWaiting: Int = 0,

    /** Number of people already served */
    val totalServed: Int = 0,

    /** Number of people marked as absent */
    val totalAbsent: Int = 0,

    /** Next person in queue */
    val nextInQueue: QueueEntity? = null
) {
    /**
     * Get total count in queue today
     */
    val totalInQueue: Int
        get() = totalWaiting + totalServed + totalAbsent

    /**
     * Check if queue is empty
     */
    val isQueueEmpty: Boolean
        get() = totalWaiting == 0

    /**
     * Get completion percentage
     */
    val completionPercentage: Float
        get() = if (totalInQueue > 0) {
            (totalServed.toFloat() / totalInQueue.toFloat()) * 100f
        } else {
            0f
        }

    /**
     * Get summary text (English)
     */
    fun getSummaryText(): String {
        return "Waiting: $totalWaiting | Served: $totalServed | Absent: $totalAbsent"
    }

    /**
     * Get summary text (Arabic)
     */
    fun getSummaryTextArabic(): String {
        return "في الانتظار: $totalWaiting | تم الاستلام: $totalServed | غائب: $totalAbsent"
    }
}

package com.darmasr.charity.model

/**
 * Queue status enum
 * Tracks the state of a user in the queue
 */
enum class QueueStatus {
    WAITING,    // In queue, waiting to be served
    SERVING,    // Currently being served
    SERVED,     // Has been served
    ABSENT,     // Marked as absent
    SKIPPED     // Skipped (can be returned to queue)
}

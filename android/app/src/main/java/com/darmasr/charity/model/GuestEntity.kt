package com.darmasr.charity.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Entity for tracking guest (walk-in) beneficiaries
 * Guests are temporary visitors who need meals but aren't fully registered
 *
 * Key features:
 * - Negative guestId to avoid conflict with regular Odoo IDs
 * - guestId resets each day (-1, -2, -3...) so UNIQUE must be (guestId + date)
 * - Phone number is optional, UNIQUE per day for repeat guest tracking
 * - Name is optional (auto-generated if empty)
 */
@Entity(
    tableName = "guests",
    indices = [
        Index(value = ["phoneNumber", "date"], unique = true),
        Index(value = ["date"]),
        Index(value = ["guestId", "date"], unique = true)
    ]
)
data class GuestEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // Guest identification (negative to avoid conflict with regular users)
    val guestId: Int,  // e.g., -1, -2, -3...

    // Basic info
    val name: String,           // "[ضيف] محمد" or "[ضيف] ضيف#1"
    val mealCount: Int = 1,
    val phoneNumber: String? = null,  // Optional but UNIQUE for tracking

    // Timing
    val date: String,           // Format: "24Jan2026"
    val servedAt: String,       // Timestamp when served

    // Tracking - who added/served
    val staffId: String? = null,
    val staffName: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,

    // Sync status
    val isSyncedToSheets: Boolean = false
)
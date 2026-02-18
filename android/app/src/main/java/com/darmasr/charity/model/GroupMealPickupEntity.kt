package com.darmasr.charity.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity
data class GroupMealPickupEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val groupMealId: Int,
    val collectedByUserId: Int,
    val forUserId: Int? = null,  // null = group meal, otherwise specific member
    val quantity: Int,
    val collectedAt: String
)
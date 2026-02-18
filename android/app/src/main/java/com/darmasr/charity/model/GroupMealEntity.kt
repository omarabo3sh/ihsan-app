package com.darmasr.charity.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity
data class GroupMealEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val groupId: Int,
    val mealDate: String,
    val totalQuantity: Int,
    val collectedQuantity: Int = 0
)
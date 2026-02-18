package com.darmasr.charity.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity
data class GroupEntity(
    @PrimaryKey(autoGenerate = true)
    val groupId: Int = 0,
    val name: String,
    val totalMeals: Int = 0,
    val createdAt: String = ""  // ADD DEFAULT VALUE
)
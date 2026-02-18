package com.darmasr.charity.model

import androidx.room.Entity

@Entity(primaryKeys = ["groupId", "userId"])
data class GroupMemberEntity(
    val groupId: Int,
    val userId: Int,  // References BeneficiaryEntity.id
    val joinedAt: String,
    val leftAt: String? = null,  // null = still active
    val canPickupForGroup: Boolean = true,  // Admin controls this
    val canPickupForMembers: String = "[]"  // JSON array of user IDs this member can pickup for
)
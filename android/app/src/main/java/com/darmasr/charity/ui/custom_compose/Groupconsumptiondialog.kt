package com.darmasr.charity.ui.custom_compose

/**
 * Consumption type enum
 */
enum class ConsumptionType {
    OWN_MEALS,
    ALL_GROUP,
    CUSTOM_AMOUNT,
    SELECT_MEMBERS
}

/**
 * Data class for consumption selection
 */
data class ConsumptionSelection(
    val type: ConsumptionType,
    val memberId: Int,
    val quantity: Int,
    val selectedMemberIds: List<Int> = emptyList()
)

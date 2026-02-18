package com.ihsan.app.model

/**
 * Helper class to pass staff tracking information
 */
data class StaffTrackingInfo(
    val staffId: String,
    val staffName: String,
    val branchId: String,
    val branchName: String
) {
    companion object {
        fun empty() = StaffTrackingInfo("", "", "", "")
    }
}
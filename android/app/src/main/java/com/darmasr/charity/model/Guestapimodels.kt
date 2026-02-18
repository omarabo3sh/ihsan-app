package com.darmasr.charity.model

import com.google.gson.annotations.SerializedName

/**
 * Sprint G1: Guest System API Response Models
 */

/**
 * Response from AddGuest endpoint
 */
data class AddGuestResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("guestId") val guestId: Int? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("mealCount") val mealCount: Int? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("phone") val phone: String? = null,
    @SerializedName("servedTime") val servedTime: String? = null,
    @SerializedName("error") val error: String? = null
)

/**
 * Response from CheckGuestPhone endpoint
 */
data class CheckGuestPhoneResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("found") val found: Boolean = false,
    @SerializedName("phone") val phone: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("totalVisits") val totalVisits: Int? = 0,
    @SerializedName("totalMeals") val totalMeals: Int? = 0,
    @SerializedName("lastDate") val lastDate: String? = null,
    @SerializedName("lastBranch") val lastBranch: String? = null,
    @SerializedName("lastBranchId") val lastBranchId: String? = null,
    @SerializedName("lastStaff") val lastStaff: String? = null,
    @SerializedName("lastStaffId") val lastStaffId: String? = null,
    @SerializedName("promoted") val promoted: String? = null,
    @SerializedName("error") val error: String? = null
)

/**
 * Response from GetGuestPhones endpoint
 */
data class GetGuestPhonesResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("guests") val guests: List<GuestPhoneRecord>? = null,
    @SerializedName("count") val count: Int? = 0,
    @SerializedName("error") val error: String? = null
)

/**
 * Single guest phone record from GuestPhones sheet
 */
data class GuestPhoneRecord(
    @SerializedName("phone") val phone: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("totalVisits") val totalVisits: Int? = 0,
    @SerializedName("totalMeals") val totalMeals: Int? = 0,
    @SerializedName("lastDate") val lastDate: String? = null,
    @SerializedName("lastBranch") val lastBranch: String? = null,
    @SerializedName("lastBranchId") val lastBranchId: String? = null,
    @SerializedName("lastStaff") val lastStaff: String? = null,
    @SerializedName("lastStaffId") val lastStaffId: String? = null,
    @SerializedName("promoted") val promoted: String? = null
)

/**
 * Response from PromoteGuest endpoint
 */
data class PromoteGuestResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("fullCode") val fullCode: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("phone") val phone: String? = null,
    @SerializedName("mealCount") val mealCount: Int? = null,
    @SerializedName("error") val error: String? = null
)

/**
 * Response from GetTodayGuests endpoint
 */
data class GetTodayGuestsResponse(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("date") val date: String? = null,
    @SerializedName("guests") val guests: List<TodayGuestRecord>? = null,
    @SerializedName("count") val count: Int? = 0,
    @SerializedName("totalMeals") val totalMeals: Int? = 0,
    @SerializedName("error") val error: String? = null
)

/**
 * Single guest record from today's daily sheet
 */
data class TodayGuestRecord(
    @SerializedName("guestId") val guestId: Int? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("mealCount") val mealCount: Int? = null,
    @SerializedName("servedTime") val servedTime: String? = null,
    @SerializedName("staffId") val staffId: String? = null,
    @SerializedName("staffName") val staffName: String? = null,
    @SerializedName("branchId") val branchId: String? = null,
    @SerializedName("branchName") val branchName: String? = null,
    @SerializedName("phone") val phone: String? = null
)
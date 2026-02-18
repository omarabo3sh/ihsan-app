package com.darmasr.charity.model

/**
 * User roles for the Charity App
 *
 * Permissions:
 * - USER: Login/consume beneficiaries, serve from queue (in order), add guests
 * - ADMIN: All USER permissions + add/edit beneficiaries, view branch reports, serve absent from queue
 * - OWNER: All ADMIN permissions + delete data, manage users/branches, view all reports
 */
enum class UserRole(val level: Int) {
    USER(1),
    ADMIN(2),
    OWNER(3);

    fun canAddBeneficiary(): Boolean = this.level >= ADMIN.level
    fun canEditBeneficiary(): Boolean = this.level >= ADMIN.level
    fun canDeleteBeneficiary(): Boolean = this == OWNER
    fun canManageUsers(): Boolean = this.level >= ADMIN.level  // Admin can manage Users, Owner can manage all
    fun canManageBranches(): Boolean = this == OWNER
    fun canViewAllBranches(): Boolean = this == OWNER
    fun canViewBranchReports(): Boolean = this.level >= ADMIN.level
    fun canServeOutOfOrder(): Boolean = this.level >= ADMIN.level // Can serve absent people
    fun canTransferBeneficiary(): Boolean = this == OWNER
    fun canViewRawSheets(): Boolean = this == OWNER
    fun canSync(): Boolean = true  // All roles can sync

    companion object {
        fun fromString(role: String?): UserRole {
            return when (role?.uppercase()) {
                "OWNER" -> OWNER
                "ADMIN" -> ADMIN
                else -> USER
            }
        }
    }
}
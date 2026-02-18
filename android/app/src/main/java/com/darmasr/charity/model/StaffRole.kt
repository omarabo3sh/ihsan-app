package com.darmasr.charity.model

/**
 * Staff Role Enum
 * Defines the different roles a staff member can have
 */
enum class StaffRole {
    /** Owner - Full access to all features and branches */
    OWNER,
    
    /** Admin - Can manage staff and view all branch data */
    ADMIN,
    
    /** Staff - Basic operations (login, consume, guests) */
    STAFF;
    
    /**
     * Get display name for UI
     */
    fun getDisplayName(isArabic: Boolean): String {
        return when (this) {
            OWNER -> if (isArabic) "مالك" else "Owner"
            ADMIN -> if (isArabic) "مدير" else "Admin"
            STAFF -> if (isArabic) "موظف" else "Staff"
        }
    }
    
    /**
     * Get description for UI
     */
    fun getDescription(isArabic: Boolean): String {
        return when (this) {
            OWNER -> if (isArabic) "صلاحيات كاملة لجميع الفروع" else "Full access to all branches"
            ADMIN -> if (isArabic) "إدارة الموظفين وعرض بيانات الفرع" else "Manage staff and view branch data"
            STAFF -> if (isArabic) "العمليات الأساسية فقط" else "Basic operations only"
        }
    }
    
    /**
     * Check if this role can manage other staff
     */
    fun canManageStaff(): Boolean {
        return this == OWNER || this == ADMIN
    }
    
    /**
     * Check if this role can view all branches
     */
    fun canViewAllBranches(): Boolean {
        return this == OWNER
    }
    
    /**
     * Check if this role can change settings
     */
    fun canChangeSettings(): Boolean {
        return this == OWNER || this == ADMIN
    }
}

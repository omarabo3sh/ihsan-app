package com.darmasr.charity.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Branch entity representing a distribution location.
 *
 * PREFIX CODE SYSTEM:
 * - Each branch has a unique prefix (e.g., DMQ, ALEX, HW)
 * - Full code format: {PREFIX}{NUMBER} (e.g., DMQ260001)
 * - nextCode tracks the next available number for this branch
 * - No range limits - numbers can be any value
 *
 * Examples:
 *   - دار مصر: prefix="DMQ", nextCode=260001 → "DMQ260001"
 *   - الإسكندرية: prefix="ALEX", nextCode=10001 → "ALEX10001"
 */
@Entity(tableName = "branches")
data class BranchEntity(
    @PrimaryKey
    val branchId: String,
    val name: String,
    val nameAr: String? = null,
    val prefix: String = "",          // e.g., "DMQ", "SEC", "ALEX"
    val address: String? = null,
    val addressAr: String? = null,
    val logoUrl: String? = null,      // Branch-specific logo URL from Firebase Storage
    val codeRangeStart: Int = 0,      // e.g., 260001
    val codeRangeEnd: Int = 0,        // e.g., 269999
    val nextCode: Int = 0,            // Next available code
    val isActive: Boolean = true,
    val sortOrder: Int = 0,
    val createdAt: Long? = null,      // FIX: Made nullable
    val createdBy: String? = null,
    val createdByName: String? = null,
    val updatedAt: Long? = null
) {

    // ==================== PREFIX CODE METHODS ====================
    /**
     * Check if a code falls within this branch's range
     */
    fun containsCode(code: Int): Boolean {
        return code in codeRangeStart..codeRangeEnd
    }

    /**
     * Get display name (prefer Arabic if available)
     */
    fun getDisplayName(preferArabic: Boolean = false): String {
        return if (preferArabic && !nameAr.isNullOrBlank()) {
            nameAr
        } else {
            name
        }
    }

    /**
     * Get localized name
     */
    fun getLocalizedName(): String {
        return nameAr ?: name
    }
    /**
     * Generate the next full code for this branch.
     * Example: prefix="DMQ", nextCode=260001 → "DMQ260001"
     */
    fun generateNextFullCode(): String {
        return "$prefix$nextCode"
    }

    /**
     * Generate a full code with a specific number.
     */
    fun generateFullCode(number: Int): String {
        return "$prefix$number"
    }

    /**
     * Check if a code belongs to this branch (by prefix).
     */
    fun ownsCode(fullCode: String?): Boolean {
        if (fullCode.isNullOrBlank() || prefix.isBlank()) return false
        return fullCode.uppercase().startsWith(prefix.uppercase())
    }

    /**
     * Extract the number from a code that belongs to this branch.
     */
    fun extractNumber(fullCode: String): Int? {
        if (!ownsCode(fullCode)) return null
        val numberPart = fullCode.uppercase().removePrefix(prefix.uppercase())
        return numberPart.toIntOrNull()
    }

    /**
     * Get a copy with nextCode incremented.
     */
    fun withIncrementedCode(): BranchEntity {
        return copy(nextCode = nextCode + 1)
    }

    /**
     * Check if prefix is configured.
     */
    fun hasPrefix(): Boolean = prefix.isNotBlank()

    // ==================== LOCALIZATION ====================

    /**
     * Get localized name based on language.
     */
    fun getLocalizedName(isArabic: Boolean): String {
        return if (isArabic && !nameAr.isNullOrBlank()) nameAr else name
    }

    /**
     * Get display name with prefix.
     * Example: "دار مصر (DMQ)"
     */
    fun getDisplayWithPrefix(isArabic: Boolean): String {
        val localName = getLocalizedName(isArabic)
        return if (prefix.isNotBlank()) "$localName ($prefix)" else localName
    }

    /**
     * Get localized address.
     */
    fun getLocalizedAddress(isArabic: Boolean): String? {
        return if (isArabic && !addressAr.isNullOrBlank()) addressAr else address
    }

    // ==================== LEGACY METHODS (backward compatibility) ====================

    /**
     * Check if a numeric code is within legacy range.
     */
    fun containsLegacyCode(code: Int): Boolean {
        return code in codeRangeStart..codeRangeEnd
    }

    /**
     * Get legacy code range as display string.
     */
    fun getLegacyCodeRangeDisplay(): String {
        return "$codeRangeStart - $codeRangeEnd"
    }
}

/**
 * Summary for dropdowns and selection UI.
 */
data class BranchSummary(
    val branchId: String,
    val name: String,
    val nameAr: String?,
    val prefix: String,
    val nextCode: Int
) {
    fun getLocalizedName(isArabic: Boolean): String {
        return if (isArabic && !nameAr.isNullOrBlank()) nameAr else name
    }

    fun getDisplayWithPrefix(isArabic: Boolean): String {
        val localName = getLocalizedName(isArabic)
        return if (prefix.isNotBlank()) "$localName ($prefix)" else localName
    }

    /**
     * Preview what the next code will look like.
     */
    fun previewNextCode(): String = "$prefix$nextCode"

    companion object {
        fun fromEntity(entity: BranchEntity): BranchSummary {
            return BranchSummary(
                branchId = entity.branchId,
                name = entity.name,
                nameAr = entity.nameAr,
                prefix = entity.prefix,
                nextCode = entity.nextCode
            )
        }
    }
}

/**
 * Selected branch state (for storing current selection).
 *
 * FIXED: Added codeRangeStart/codeRangeEnd for backward compatibility with HomeScreen
 */
data class SelectedBranch(
    val branchId: String,
    val name: String,
    val nameAr: String? = null,
    val prefix: String = "",
    val logoUrl: String? = null,          // SPRINT 16: Branch logo
    val codeRangeStart: Int = 1,      // ← ADDED for backward compatibility
    val codeRangeEnd: Int = 999999    // ← ADDED for backward compatibility
) {
    fun getLocalizedName(isArabic: Boolean): String {
        return if (isArabic && !nameAr.isNullOrBlank()) nameAr else name
    }

    fun getDisplayWithPrefix(isArabic: Boolean): String {
        val localName = getLocalizedName(isArabic)
        return if (prefix.isNotBlank()) "$localName ($prefix)" else localName
    }

    /**
     * Get code range display string
     */
    fun getCodeRangeDisplay(): String {
        return if (prefix.isNotBlank()) {
            "$prefix ($codeRangeStart-$codeRangeEnd)"
        } else {
            "$codeRangeStart - $codeRangeEnd"
        }
    }

    companion object {
        fun fromEntity(entity: BranchEntity): SelectedBranch {
            return SelectedBranch(
                branchId = entity.branchId,
                name = entity.name,
                nameAr = entity.nameAr,
                prefix = entity.prefix,
                logoUrl = entity.logoUrl,  // SPRINT 16: Branch logo
                codeRangeStart = entity.codeRangeStart,
                codeRangeEnd = entity.codeRangeEnd
            )
        }
    }
}

/**
 * Request to create a new branch.
 */
data class CreateBranchRequest(
    val branchId: String = "",        // Empty = auto-generate
    val name: String,
    val nameAr: String? = null,
    val prefix: String,               // e.g., "DMQ", "SEC"
    val startingCode: Int,            // First code number
    val address: String? = null,
    val addressAr: String? = null,
    val logoUrl: String? = null,      // Branch-specific logo URL
    val codeRangeStart: Int = 0,      // e.g., 260001
    val codeRangeEnd: Int = 0         // e.g., 269999
)
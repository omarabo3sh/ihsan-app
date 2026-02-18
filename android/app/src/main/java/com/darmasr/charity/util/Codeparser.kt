package com.darmasr.charity.util

import com.darmasr.charity.model.UserModel

/**
 * Utility for parsing, validating, and generating beneficiary codes with branch prefixes.
 *
 * Code Format: {PREFIX}{NUMBER}
 * Examples:
 *   - DMQ260001 (دار مصر)
 *   - ALEX10001 (الإسكندرية)
 *   - HW5001 (حلوان)
 *
 * Features:
 *   - Parse full code into prefix and number
 *   - Generate full code from prefix and number
 *   - Validate code format
 *   - Backward compatibility with numeric-only codes
 *
 * SPRINT 15-17 UPDATE:
 *   - Added generateUniqueFullCode() to prevent overwrites between branches
 */
object CodeParser {

    // Default prefix for legacy records without branch info
    const val DEFAULT_PREFIX = "DMQ26"

    /**
     * Parse a full code into its components.
     *
     * @param fullCode The complete code string (e.g., "DMQ260001" or "1501")
     * @return CodeParts if valid, null if invalid
     *
     * Examples:
     *   "DMQ260001" → CodeParts(prefix="DMQ", number=260001, fullCode="DMQ260001", isLegacy=false)
     *   "ALEX10001" → CodeParts(prefix="ALEX", number=10001, fullCode="ALEX10001", isLegacy=false)
     *   "1501" → CodeParts(prefix=null, number=1501, fullCode="1501", isLegacy=true)
     */
    fun parse(fullCode: String?): CodeParts? {
        if (fullCode.isNullOrBlank()) return null

        val trimmed = fullCode.trim().uppercase()

        // Check if it's a legacy numeric-only code
        val numericOnly = trimmed.toIntOrNull()
        if (numericOnly != null) {
            return CodeParts(
                prefix = null,
                number = numericOnly,
                fullCode = trimmed,
                isLegacy = true
            )
        }

        // Find where the numeric part starts
        val numericStart = trimmed.indexOfFirst { it.isDigit() }
        if (numericStart <= 0) return null // Must have at least 1 letter prefix

        val prefix = trimmed.substring(0, numericStart)
        val numberStr = trimmed.substring(numericStart)

        // Validate prefix (letters only)
        if (!prefix.all { it.isLetter() }) return null

        // Validate number
        val number = numberStr.toIntOrNull() ?: return null
        if (number <= 0) return null

        return CodeParts(
            prefix = prefix,
            number = number,
            fullCode = trimmed,
            isLegacy = false
        )
    }

    /**
     * Generate a full code from prefix and number.
     *
     * @param prefix Branch prefix (e.g., "DMQ", "ALEX")
     * @param number Numeric part (e.g., 260001)
     * @return Full code string (e.g., "DMQ260001")
     */
    fun generate(prefix: String, number: Int): String {
        return "${prefix.uppercase().trim()}$number"
    }

    /**
     * Validate if a string is a valid code format.
     * Accepts both prefix codes and legacy numeric codes.
     *
     * @param code Code string to validate
     * @return true if valid
     */
    fun isValid(code: String?): Boolean {
        return parse(code) != null
    }

    /**
     * Validate if a string is a valid prefix code (not legacy numeric).
     *
     * @param code Code string to validate
     * @return true if valid prefix code
     */
    fun isValidPrefixCode(code: String?): Boolean {
        val parsed = parse(code) ?: return false
        return !parsed.isLegacy && !parsed.prefix.isNullOrBlank()
    }

    /**
     * Validate if a string is a legacy numeric-only code.
     *
     * @param code Code string to validate
     * @return true if legacy numeric code
     */
    fun isLegacyCode(code: String?): Boolean {
        val parsed = parse(code) ?: return false
        return parsed.isLegacy
    }

    /**
     * Extract the prefix from a code.
     *
     * @param code Full code string
     * @return Prefix or null if legacy/invalid
     */
    fun extractPrefix(code: String?): String? {
        return parse(code)?.prefix
    }

    /**
     * Extract the numeric part from a code.
     *
     * @param code Full code string
     * @return Number or null if invalid
     */
    fun extractNumber(code: String?): Int? {
        return parse(code)?.number
    }

    /**
     * Check if a code belongs to a specific branch (by prefix).
     *
     * @param code Full code string
     * @param prefix Branch prefix to check
     * @return true if code belongs to that branch
     */
    fun belongsToBranch(code: String?, prefix: String?): Boolean {
        if (code.isNullOrBlank() || prefix.isNullOrBlank()) return false
        val parsed = parse(code) ?: return false
        return parsed.prefix?.equals(prefix, ignoreCase = true) == true
    }

    /**
     * Validate prefix format (letters only, 2-10 characters).
     *
     * @param prefix Prefix to validate
     * @return true if valid prefix format
     */
    fun isValidPrefix(prefix: String?): Boolean {
        if (prefix.isNullOrBlank()) return false
        val trimmed = prefix.trim()
        return trimmed.length in 2..10 && trimmed.all { it.isLetter() }
    }

    /**
     * Convert a legacy numeric code to a prefix code.
     *
     * @param legacyCode Numeric-only code
     * @param prefix Branch prefix to use
     * @return New full code with prefix
     */
    fun convertToPrefix(legacyCode: Int, prefix: String): String {
        return generate(prefix, legacyCode)
    }

    /**
     * Normalize a code (trim, uppercase).
     *
     * @param code Code to normalize
     * @return Normalized code or null if invalid
     */
    fun normalize(code: String?): String? {
        if (code.isNullOrBlank()) return null
        val trimmed = code.trim().uppercase()
        return if (isValid(trimmed)) trimmed else null
    }

    // ==================== SPRINT 15-17: UNIQUE FULLCODE GENERATION ====================

    /**
     * Generate a unique fullCode for a user.
     *
     * CRITICAL: This prevents overwrites when two branches have the same numeric ID.
     *
     * Priority:
     * 1. Use existing fullCode from user (if valid)
     * 2. Use branchPrefix + numeric id (if branchPrefix provided)
     * 3. Construct from branchId + numeric id (makes it unique per branch)
     * 4. Use default prefix + id (last resort for legacy data)
     *
     * Examples:
     *   - User with fullCode "DMQ261170" → returns "DMQ261170"
     *   - User without fullCode, branchPrefix="SECC", id=261170 → returns "SECC261170"
     *   - User without fullCode, branchId="secc_branch", id=261170 → returns "SECC_BRANCH_261170"
     *   - User without fullCode, no branch info, id=261170 → returns "DMQ26261170"
     *
     * @param existingFullCode User's current fullCode (may be null/blank)
     * @param numericId The numeric user ID (odooId)
     * @param branchPrefix The branch prefix (e.g., "DMQ", "SECC") - preferred
     * @param branchId The branch ID (e.g., "darmasr", "secc_branch") - fallback
     * @return A unique fullCode string, or empty string if invalid input
     */
    fun generateUniqueFullCode(
        existingFullCode: String?,
        numericId: Int,
        branchPrefix: String? = null,
        branchId: String? = null
    ): String {
        // Option 1: Use existing fullCode if it's valid
        if (!existingFullCode.isNullOrBlank()) {
            val trimmed = existingFullCode.trim().uppercase()
            if (trimmed.isNotEmpty()) {
                return trimmed
            }
        }

        // Need to generate fullCode from available data
        if (numericId <= 0) {
            return ""  // Invalid user ID
        }

        // Option 2: Use branchPrefix if provided (best option)
        if (!branchPrefix.isNullOrBlank()) {
            val cleanPrefix = branchPrefix.uppercase().trim()
            if (cleanPrefix.isNotEmpty()) {
                return "$cleanPrefix$numericId"
            }
        }

        // Option 3: Use branchId to create unique fullCode
        if (!branchId.isNullOrBlank()) {
            // Create safe branch identifier from branchId
            val safeBranchId = branchId.uppercase().replace(Regex("[^A-Z0-9]"), "_").trim('_')
            if (safeBranchId.isNotEmpty()) {
                // Format: BRANCHID_NUMERICID (e.g., "DARMASR_261170", "SECC_261170")
                return "${safeBranchId}_$numericId"
            }
        }

        // Option 4: Last resort - use default prefix for legacy data
        return "$DEFAULT_PREFIX$numericId"
    }

    /**
     * Convenience overload for UserModel.
     *
     * @param user The UserModel from API/Sheets
     * @param branchPrefix Optional branch prefix to use
     * @return A unique fullCode string
     */
    fun generateUniqueFullCode(user: UserModel, branchPrefix: String? = null): String {
        return generateUniqueFullCode(
            existingFullCode = user.fullCode,
            numericId = user.id,
            branchPrefix = branchPrefix,
            branchId = user.branchId
        )
    }
}

/**
 * Data class representing parsed code components.
 */
data class CodeParts(
    val prefix: String?,      // Branch prefix (null for legacy codes)
    val number: Int,          // Numeric part
    val fullCode: String,     // Complete code string
    val isLegacy: Boolean     // true if numeric-only (backward compatible)
) {
    /**
     * Get display string for the code.
     */
    fun getDisplayCode(): String = fullCode

    /**
     * Check if this code has a prefix.
     */
    fun hasPrefix(): Boolean = !prefix.isNullOrBlank()
}
package com.darmasr.charity.util

import android.util.Log

/**
 * Helper for parsing QR codes with support for:
 * - Prefix codes (e.g., "DMQ260001")
 * - Legacy numeric codes (e.g., "260001")
 * - National IDs (14 digits)
 * - Phone numbers (11 digits)
 */
object QRScannerHelper {

    private const val TAG = "QRScannerHelper"

    /**
     * Scan result types
     */
    enum class ScanResultType {
        PREFIX_CODE,      // e.g., "DMQ260001"
        LEGACY_CODE,      // e.g., "260001"
        NATIONAL_ID,      // 14 digits
        PHONE_NUMBER,     // 11 digits
        UNKNOWN
    }

    /**
     * Parsed scan result
     */
    data class ScanResult(
        val type: ScanResultType,
        val originalValue: String,
        val prefix: String? = null,
        val numericPart: Int? = null,
        val fullCode: String? = null
    ) {
        /**
         * Get the code to use for lookup
         */
        fun getSearchCode(): String {
            return fullCode ?: originalValue
        }

        /**
         * Get numeric ID for database lookup
         */
        fun getNumericId(): Int? {
            return numericPart ?: originalValue.toIntOrNull()
        }
    }

    /**
     * Parse a scanned QR code value
     *
     * @param scannedValue The raw value from QR scanner
     * @return ScanResult with parsed information
     */
    fun parse(scannedValue: String): ScanResult {
        val trimmed = scannedValue.trim().uppercase()

        if (trimmed.isEmpty()) {
            return ScanResult(ScanResultType.UNKNOWN, scannedValue)
        }

        Log.d(TAG, "Parsing QR value: $trimmed")

        // Try to parse as prefix code first (e.g., "DMQ260001")
        val codeParts = CodeParser.parse(trimmed)
        if (codeParts != null) {
            Log.d(TAG, "Parsed as prefix code: prefix=${codeParts.prefix}, number=${codeParts.number}")
            return ScanResult(
                type = ScanResultType.PREFIX_CODE,
                originalValue = scannedValue,
                prefix = codeParts.prefix,
                numericPart = codeParts.number,
                fullCode = codeParts.fullCode
            )
        }

        // Check if it's all digits
        if (trimmed.all { it.isDigit() }) {
            return when (trimmed.length) {
                14 -> {
                    // National ID
                    Log.d(TAG, "Parsed as National ID")
                    ScanResult(
                        type = ScanResultType.NATIONAL_ID,
                        originalValue = scannedValue
                    )
                }
                11 -> {
                    // Phone number
                    Log.d(TAG, "Parsed as Phone Number")
                    ScanResult(
                        type = ScanResultType.PHONE_NUMBER,
                        originalValue = scannedValue
                    )
                }
                else -> {
                    // Legacy numeric code
                    val numericId = trimmed.toIntOrNull()
                    Log.d(TAG, "Parsed as Legacy Code: $numericId")
                    ScanResult(
                        type = ScanResultType.LEGACY_CODE,
                        originalValue = scannedValue,
                        numericPart = numericId
                    )
                }
            }
        }

        // Unknown format
        Log.w(TAG, "Unknown QR format: $trimmed")
        return ScanResult(
            type = ScanResultType.UNKNOWN,
            originalValue = scannedValue
        )
    }

    /**
     * Check if a scanned value is a valid beneficiary code
     */
    fun isValidBeneficiaryCode(scannedValue: String): Boolean {
        val result = parse(scannedValue)
        return result.type in listOf(
            ScanResultType.PREFIX_CODE,
            ScanResultType.LEGACY_CODE
        )
    }

    /**
     * Extract branch prefix from a scanned code
     */
    fun extractPrefix(scannedValue: String): String? {
        val result = parse(scannedValue)
        return if (result.type == ScanResultType.PREFIX_CODE) {
            result.prefix
        } else {
            null
        }
    }

    /**
     * Normalize a scanned code for comparison
     * - Converts to uppercase
     * - Trims whitespace
     * - Removes any special characters
     */
    fun normalize(scannedValue: String): String {
        return scannedValue
            .trim()
            .uppercase()
            .filter { it.isLetterOrDigit() }
    }

    /**
     * Compare two codes for equality (case insensitive)
     */
    fun codesMatch(code1: String, code2: String): Boolean {
        return normalize(code1) == normalize(code2)
    }
}
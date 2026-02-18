package com.darmasr.charity.ui.theme

import androidx.compose.ui.graphics.Color

// ==================== LIGHT THEME ====================
val CharityGreen = Color(0xFF2E7D32)        // Primary
val CharityGreenDark = Color(0xFF1B5E20)    // Primary variant
val CharityGreenLight = Color(0xFF81C784)   // Light accent
val CharityOrange = Color(0xFFE65100)       // Secondary/accent
val CharityBlue = Color(0xFF1565C0)         // Info/links
val CharitySurface = Color(0xFFFAFAFA)      // Background
val CharitySurfaceVariant = Color(0xFFF0F0F0)

// ==================== LEGACY (default dark theme) ====================
val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

// ==================== SEMANTIC COLORS ====================
// Status indicator colors — for icons, badges, text accents
// For backgrounds/surfaces, always use MaterialTheme.colorScheme

object AppColors {
    // Status
    val success = Color(0xFF4CAF50)       // Green — served, active, confirmed
    val warning = Color(0xFFFF9800)       // Orange — pending, caution
    val error = Color(0xFFE53935)         // Red — error, delete, danger
    val info = Color(0xFF2196F3)          // Blue — info, links

    // Accents
    val accent = Color(0xFF9C27B0)        // Purple — roles, special
    val gold = Color(0xFFFFD700)          // Gold — stars, ranking
    val deepOrange = Color(0xFFFF5722)    // Deep orange — urgent

    // Darker variants (for text on light backgrounds)
    val successDark = Color(0xFF2E7D32)
    val warningDark = Color(0xFFE65100)
    val infoDark = Color(0xFF1565C0)
    val errorBright = Color(0xFFD32F2F)

    // Backgrounds (light only — use MaterialTheme.colorScheme.surfaceVariant in dark)
    val successBg = Color(0xFFE8F5E9)
    val warningBg = Color(0xFFFFF3E0)
    val errorBg = Color(0xFFFFEBEE)
    val infoBg = Color(0xFFE3F2FD)

    // Neutral
    val textSecondary = Color.Gray
    val cardSurface = Color(0xFFF5F5F5)

    // On-color (text/icon on colored button)
    val onSuccess = Color.White
    val onWarning = Color.White
    val onError = Color.White
    val onInfo = Color.White
    val divider = Color(0xFFE0E0E0)
}
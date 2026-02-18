package com.darmasr.charity.model

sealed class AppIntent {
    data class Login(val fullCode: String) : AppIntent()
    data class Consume(val fullCode: String) : AppIntent()
    data object RefreshDataBase : AppIntent()
    data object UploadAttendance: AppIntent()
    data object LoadDataBase: AppIntent()

    // Sprint C1: Sync buttons for all users
    data object SyncBeneficiaries : AppIntent()
    data object SyncEndOfDay : AppIntent()
    data object ForceResyncAll : AppIntent()

    // Architecture update: Import beneficiaries from Sheets → Firebase (Owner only)
    data object ImportFromSheets : AppIntent()

    // Task 1: Combined sync (Sync Beneficiaries + Upload Attendance in one tap)
    data object SyncAll : AppIntent()
}
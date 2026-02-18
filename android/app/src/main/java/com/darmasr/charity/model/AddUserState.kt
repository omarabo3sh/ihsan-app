package com.darmasr.charity.model

import com.darmasr.charity.ui.usecases.ExtractedIdData

sealed class AddUserState {
    data object Ideal : AddUserState()
    object Loading : AddUserState()
    data class Error(val message: String? = null) : AddUserState()
    data class Success(val imageUrl: String = "") : AddUserState()

    // Existing - for backward compatibility
    data class ImageUploadedtoFireStore(val imageUrl: String): AddUserState()

    // NEW: Separate states for profile and ID card images
    data class ProfileImageUploaded(val imageUrl: String): AddUserState()
    data class IdCardImageUploaded(val imageUrl: String): AddUserState()

    // OCR extraction result
    data class IdDataExtracted(val data: ExtractedIdData): AddUserState()
    data object OcrProcessing : AddUserState()
    data class OcrFailed(val message: String? = null) : AddUserState()
}
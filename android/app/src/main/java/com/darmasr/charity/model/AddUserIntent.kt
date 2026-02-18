package com.darmasr.charity.model

import android.net.Uri

sealed class AddUserIntent {
    // Existing intents
    data class UploadImage(val imageUrl: Uri) : AddUserIntent()
    data class UploadUSer(val user: BeneficiaryEntity, val groupId: Int? = null) : AddUserIntent()
    data class UpdateUserData(val user: BeneficiaryEntity) : AddUserIntent()
    data object SetStatusIdeal : AddUserIntent()

    // Separate intents for profile and ID card images (legacy - sequential)
    data class UploadProfileImage(val imageUri: Uri) : AddUserIntent()
    data class UploadIdCardImage(val imageUri: Uri) : AddUserIntent()

    /**
     * OPTIMIZED: Upload both images in PARALLEL, then save user
     * This replaces the sequential upload flow for much faster performance
     */
    data class UploadAllAndSave(
        val user: BeneficiaryEntity,
        val profileImageUri: Uri?,
        val idCardImageUri: Uri?,
        val groupId: Int? = null
    ) : AddUserIntent()

    /**
     * OCR: Extract data from National ID card photo
     * Extracts: National ID number, Name (Arabic)
     */
    data class ExtractIdData(val imageUri: Uri) : AddUserIntent()
}
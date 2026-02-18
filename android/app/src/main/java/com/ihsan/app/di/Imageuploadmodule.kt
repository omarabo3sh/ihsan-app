package com.ihsan.app.di

import android.content.Context
import com.ihsan.app.data.local.dao.BeneficiariesListDao
import com.ihsan.app.data.repository.UpdateDataSourceRepository
import com.ihsan.app.data.sync.ImageUploadManager
import com.ihsan.app.ui.usecases.UploadImageUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ImageUploadModule {

    @Provides
    @Singleton
    fun provideImageUploadManager(
        @ApplicationContext context: Context,
        uploadImageUseCase: UploadImageUseCase,
        beneficiariesDao: BeneficiariesListDao,
        updateData: UpdateDataSourceRepository
    ): ImageUploadManager {
        return ImageUploadManager(
            context = context,
            uploadImageUseCase = uploadImageUseCase,
            beneficiariesDao = beneficiariesDao,
            updateData = updateData
        )
    }
}
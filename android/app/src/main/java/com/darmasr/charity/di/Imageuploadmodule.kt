package com.darmasr.charity.di

import android.content.Context
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.repository.UpdateDataSourceRepository
import com.darmasr.charity.data.sync.ImageUploadManager
import com.darmasr.charity.ui.usecases.UploadImageUseCase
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
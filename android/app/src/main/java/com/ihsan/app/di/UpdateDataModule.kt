package com.ihsan.app.di

import com.ihsan.app.data.local.SharedPreferencesHandler
import com.ihsan.app.data.local.dao.AttendanceLogDao
import com.ihsan.app.data.local.dao.BeneficiariesListDao
import com.ihsan.app.data.remote.RemoteConnectionAPI
import com.ihsan.app.data.repository.RemoteDataSource
import com.ihsan.app.data.repository.UpdateDataSourceRepository
import com.ihsan.app.repository.UploadDataSourceRepositoryImpl
import com.ihsan.app.ui.usecases.UploadImageUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class UpdateDataModule {

    @Provides
    @Singleton
    fun getUpdateDataSourceRepository(
        api: RemoteConnectionAPI,
        remoteDataSource: RemoteDataSource,
        attendanceLogDao: AttendanceLogDao,
        beneficiaryDao: BeneficiariesListDao,
        sharedPreferencesHandler: SharedPreferencesHandler
    ): UpdateDataSourceRepository =
        UploadDataSourceRepositoryImpl(
            api,
            remoteDataSource,
            attendanceLogDao,
            beneficiaryDao,
            sharedPreferencesHandler
        )

    @Provides
    @Singleton
    fun getUploadImageUseCase(): UploadImageUseCase = UploadImageUseCase()
}
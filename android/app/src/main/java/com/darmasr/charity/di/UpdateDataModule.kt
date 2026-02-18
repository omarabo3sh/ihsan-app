package com.darmasr.charity.di

import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.local.dao.AttendanceLogDao
import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.remote.RemoteConnectionAPI
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.data.repository.UpdateDataSourceRepository
import com.darmasr.charity.repository.UploadDataSourceRepositoryImpl
import com.darmasr.charity.ui.usecases.UploadImageUseCase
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
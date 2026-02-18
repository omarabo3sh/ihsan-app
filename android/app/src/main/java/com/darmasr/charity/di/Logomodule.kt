package com.darmasr.charity.di

import com.darmasr.charity.data.repository.LogoRepository
import com.darmasr.charity.repository.LogoRepositoryImpl
import com.google.firebase.database.FirebaseDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LogoModule {

    @Provides
    @Singleton
    fun provideLogoRepository(
        firebaseDatabase: FirebaseDatabase
    ): LogoRepository {
        return LogoRepositoryImpl(firebaseDatabase)
    }
}
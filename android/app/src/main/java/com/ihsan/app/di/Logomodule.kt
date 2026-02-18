package com.ihsan.app.di

import com.ihsan.app.data.repository.LogoRepository
import com.ihsan.app.repository.LogoRepositoryImpl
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
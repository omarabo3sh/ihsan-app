package com.darmasr.charity.di

import com.darmasr.charity.data.firebase.repository.FirebaseStaffRepository
import com.darmasr.charity.data.local.dao.StaffDao
import com.darmasr.charity.data.repository.AuthRepository
import com.darmasr.charity.data.repository.StaffRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for Staff management dependencies
 * Sprint 14: Branch & Role Enforcement
 */
@Module
@InstallIn(SingletonComponent::class)
object StaffModule {

    @Provides
    @Singleton
    fun provideStaffRepository(
        firebaseAuth: FirebaseAuth,
        firebaseDatabase: FirebaseDatabase,
        staffDao: StaffDao,
        authRepository: AuthRepository
    ): StaffRepository {
        return FirebaseStaffRepository(
            firebaseAuth = firebaseAuth,
            firebaseDatabase = firebaseDatabase,
            staffDao = staffDao,
            authRepository = authRepository
        )
    }
}
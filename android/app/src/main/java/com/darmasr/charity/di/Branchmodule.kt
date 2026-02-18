package com.darmasr.charity.di

import com.darmasr.charity.data.local.dao.BeneficiariesListDao
import com.darmasr.charity.data.local.dao.BranchDao
import com.darmasr.charity.data.repository.BranchRepository
import com.darmasr.charity.repository.BranchRepositoryImpl
import com.google.firebase.database.FirebaseDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for Branch-related dependencies.
 */
@Module
@InstallIn(SingletonComponent::class)
object BranchModule {

    @Provides
    @Singleton
    fun provideBranchRepository(
        branchDao: BranchDao,
        beneficiariesListDao: BeneficiariesListDao,
        firebaseDatabase: FirebaseDatabase
    ): BranchRepository {
        return BranchRepositoryImpl(
            branchDao = branchDao,
            beneficiariesListDao = beneficiariesListDao,
            firebaseDatabase = firebaseDatabase
        )
    }
}
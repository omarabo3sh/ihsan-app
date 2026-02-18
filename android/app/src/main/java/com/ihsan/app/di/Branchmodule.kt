package com.ihsan.app.di

import com.ihsan.app.data.local.dao.BeneficiariesListDao
import com.ihsan.app.data.local.dao.BranchDao
import com.ihsan.app.data.repository.BranchRepository
import com.ihsan.app.repository.BranchRepositoryImpl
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
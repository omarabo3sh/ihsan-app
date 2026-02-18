package com.ihsan.app.di

import com.ihsan.app.data.local.SharedPreferencesHandler
import com.ihsan.app.data.local.dao.BranchDao
import com.ihsan.app.data.local.dao.StaffDao
import com.ihsan.app.data.repository.AuthRepository
import com.ihsan.app.repository.AuthRepositoryImpl
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for authentication dependencies
 */
@Module
@InstallIn(SingletonComponent::class)
object AuthModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth {
        return FirebaseAuth.getInstance()
    }

    @Provides
    @Singleton
    fun provideFirebaseDatabase(): FirebaseDatabase {
        // Use your specific database URL (europe-west1)
        val database = FirebaseDatabase.getInstance("https://charity-darmasr-default-rtdb.europe-west1.firebasedatabase.app")
        // Enable offline persistence
        try {
            database.setPersistenceEnabled(true)
        } catch (e: Exception) {
            // Already enabled, ignore
        }
        return database
    }

    @Provides
    @Singleton
    fun provideAuthRepository(
        firebaseAuth: FirebaseAuth,
        firebaseDatabase: FirebaseDatabase,
        staffDao: StaffDao,
        branchDao: BranchDao,
        sharedPreferencesHandler: SharedPreferencesHandler
    ): AuthRepository {
        return AuthRepositoryImpl(
            firebaseAuth = firebaseAuth,
            firebaseDatabase = firebaseDatabase,
            staffDao = staffDao,
            branchDao = branchDao,
            sharedPreferencesHandler = sharedPreferencesHandler
        )
    }
}
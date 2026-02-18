package com.darmasr.charity.di

import com.darmasr.charity.data.remote.RemoteConnectionAPI
import com.darmasr.charity.data.repository.RemoteDataSource
import com.darmasr.charity.repository.GoogleSheetCallsImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class RemoteApiModule {

    @Provides
    @Singleton
    fun provideArticlesCall(retrofit: Retrofit): RemoteConnectionAPI =
        retrofit.create(RemoteConnectionAPI::class.java)


    @Provides
    @Singleton
    fun provideGoogleSheetCalls(remoteConnectionAPI: RemoteConnectionAPI):RemoteDataSource =
        GoogleSheetCallsImpl(remoteConnectionAPI)


}
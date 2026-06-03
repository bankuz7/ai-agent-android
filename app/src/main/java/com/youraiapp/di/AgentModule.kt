package com.youraiapp.di

import android.content.Context
import com.youraiapp.agent.llm.ConfigRepository
import com.youraiapp.bridge.ProotManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AgentModule {

    @Provides
    @Singleton
    fun provideConfigRepository(
        @ApplicationContext context: Context
    ): ConfigRepository = ConfigRepository(context)

    @Provides
    @Singleton
    fun provideProotManager(
        @ApplicationContext context: Context
    ): ProotManager = ProotManager(context)
}

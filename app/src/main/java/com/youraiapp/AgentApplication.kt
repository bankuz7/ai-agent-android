package com.youraiapp

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager
import com.youraiapp.bridge.RootfsUpdateWorker
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AgentApplication : Application(), Configuration.Provider {

    override fun onCreate() {
        super.onCreate()
        WorkManager.initialize(this, workManagerConfiguration)
        RootfsUpdateWorker.schedule(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()
}

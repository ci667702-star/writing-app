package com.writingstudio

import android.app.Application

class WritingStudioApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.runStartupMaintenance()
    }
}

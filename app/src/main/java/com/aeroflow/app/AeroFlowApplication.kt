package com.aeroflow.app

import android.app.Application

/**
 * Application entry point owning the single process-wide [AeroFlowContainer].
 */
class AeroFlowApplication : Application() {
    lateinit var container: AeroFlowContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AeroFlowContainer(this)
    }
}

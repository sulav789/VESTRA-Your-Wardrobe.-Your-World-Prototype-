package com.vestra.app

import android.app.Application
import com.vestra.app.di.AppContainer

class VestraApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

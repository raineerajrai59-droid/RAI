package com.rai.app

import android.app.Application
import com.rai.app.di.RaiAppContainer

class RaiApplication : Application() {

    lateinit var container: RaiAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = RaiAppContainer(this)
    }
}

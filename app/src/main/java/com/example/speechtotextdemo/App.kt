package com.example.speechtotextdemo

import android.app.Application
import timber.log.Timber.DebugTree
import timber.log.Timber.Forest.plant


class App : Application() {
    override fun onCreate() {
        super.onCreate()
        plant(DebugTree())
    }
}
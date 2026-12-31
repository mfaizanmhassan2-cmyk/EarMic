package com.example.earmic

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            Diag.add(this, "CRASH: " + e + " at " + e.stackTrace.firstOrNull())
            old?.uncaughtException(t, e)
        }
    }
}

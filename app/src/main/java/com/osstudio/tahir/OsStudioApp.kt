package com.osstudio.tahir

import android.app.Application
import android.util.Log

class OsStudioApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("OsStudioCrashGuard", "Uncaught on ${thread.name}: ${throwable.message}", throwable)
            if (thread.name != "main") {
                // Absorb background thread exceptions so app never crashes randomly
                return@setDefaultUncaughtExceptionHandler
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}

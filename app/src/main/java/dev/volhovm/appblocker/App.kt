package dev.volhovm.appblocker

import android.app.ActivityManager
import android.app.Application

/** Logs each process start, the reason why the previous process stopped, and each crash. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(packageName, 0, 1)
        EventLog.log(this, "Process start. Previous exit: ${previous.firstOrNull() ?: "unknown"}")
        val handler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            EventLog.log(this, "Crash in thread ${thread.name}", error)
            handler?.uncaughtException(thread, error)
        }
    }
}

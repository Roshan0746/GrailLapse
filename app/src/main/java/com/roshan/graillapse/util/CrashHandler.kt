package com.roshan.graillapse.util

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight, zero-permission crash catcher so device-specific crashes can be
 * inspected and copied directly inside the app without Shizuku or ADB.
 */
object CrashHandler {
    private const val CRASH_FILE = "last_crash.txt"

    @Volatile
    var currentRoute: String = "Init"

    private var installed = false
    private var defaultHandler: Thread.UncaughtExceptionHandler? = null

    fun install(context: Context) {
        if (installed) return
        val appContext = context.applicationContext
        defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { saveCrash(appContext, thread.name, throwable) }
            defaultHandler?.uncaughtException(thread, throwable)
        }
        installed = true
    }

    private fun saveCrash(context: Context, threadName: String, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val report = buildString {
            appendLine("GrailLapse Crash Report")
            appendLine("Time: $ts")
            appendLine("Route: $currentRoute")
            appendLine("Thread: $threadName")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT})")
            appendLine("Error: ${throwable::class.java.simpleName}: ${throwable.message}")
            appendLine()
            append(sw.toString().take(6000))
        }
        File(context.filesDir, CRASH_FILE).writeText(report)
    }

    fun readLastCrash(context: Context): String? {
        return runCatching {
            val f = File(context.filesDir, CRASH_FILE)
            if (f.exists() && f.length() > 0L) f.readText() else null
        }.getOrNull()
    }

    fun clearLastCrash(context: Context) {
        runCatching {
            File(context.filesDir, CRASH_FILE).delete()
        }
    }
}

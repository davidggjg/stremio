package com.stremio.lite

import android.content.Context
import android.os.Build
import java.io.File

/** Keeps the last crash on the phone, so its cause can be read after reopening the app. */
object CrashLog {

    private fun file(context: Context) = File(context.filesDir, "last_crash.txt")

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
                file(context).writeText(
                    "Stremio Lite $version · ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n" +
                        error.stackTraceToString().take(MAX_LENGTH)
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Returns the stored report once. */
    fun take(context: Context): String? = runCatching {
        file(context).takeIf { it.exists() }?.let { report -> report.readText().also { report.delete() } }
    }.getOrNull()

    private const val MAX_LENGTH = 6_000
}

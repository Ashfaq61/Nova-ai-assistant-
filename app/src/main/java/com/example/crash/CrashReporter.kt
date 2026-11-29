package com.example.crash

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashReporter {

    private const val TAG = "CrashReporter"
    private const val CRASH_LOG_FILE_NAME = "crash_log.txt"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        try {
            val appContext = context.applicationContext ?: context
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            if (previousHandler is NovaUncaughtExceptionHandler) {
                installed = true
                return
            }
            Thread.setDefaultUncaughtExceptionHandler(
                NovaUncaughtExceptionHandler(appContext, previousHandler),
            )
            installed = true
        } catch (t: Throwable) {
            try {
                Log.e(TAG, "Failed to install uncaught exception handler", t)
            } catch (_: Throwable) {
            }
        }
    }

    fun readCrashLog(context: Context): String? {
        return try {
            val candidates = listOfNotNull(
                runCatching { context.getExternalFilesDir(null)?.let { File(it, CRASH_LOG_FILE_NAME) } }.getOrNull(),
                runCatching { File(context.filesDir, CRASH_LOG_FILE_NAME) }.getOrNull(),
            )
            for (file in candidates) {
                if (file.exists() && file.isFile && file.length() > 0L) {
                    val text = file.readText()
                    if (text.isNotBlank()) return text
                }
            }
            null
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to read crash log", t)
            null
        }
    }

    fun clearCrashLog(context: Context): Boolean {
        return try {
            var cleared = true
            runCatching {
                context.getExternalFilesDir(null)?.let { extDir ->
                    val extFile = File(extDir, CRASH_LOG_FILE_NAME)
                    if (extFile.exists() && !extFile.delete()) {
                        cleared = false
                    }
                }
            }
            runCatching {
                val internalFile = File(context.filesDir, CRASH_LOG_FILE_NAME)
                if (internalFile.exists() && !internalFile.delete()) {
                    cleared = false
                }
            }
            cleared
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to clear crash log", t)
            false
        }
    }

    fun shareCrashLog(context: Context, crashLog: String): Boolean {
        return try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "NOVA EARNING AI Crash Report")
                putExtra(Intent.EXTRA_TEXT, crashLog)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Crash Report").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to share crash log", t)
            false
        }
    }

    internal fun writeCrashReport(context: Context, thread: Thread, throwable: Throwable) {
        try {
            val targetDir = resolveWritableDir(context) ?: return
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }
            val file = File(targetDir, CRASH_LOG_FILE_NAME)
            val report = buildCrashReport(context, thread, throwable)
            file.writeText(report)
            Log.e(TAG, "Saved crash report to ${file.absolutePath}", throwable)
        } catch (t: Throwable) {
            try {
                Log.e(TAG, "Failed writing crash_log.txt", t)
            } catch (_: Throwable) {
            }
        }
    }

    private fun resolveWritableDir(context: Context): File? {
        val extDir = runCatching { context.getExternalFilesDir(null) }.getOrNull()
        if (extDir != null) return extDir
        return runCatching { context.filesDir }.getOrNull()
    }

    private fun buildCrashReport(
        context: Context,
        thread: Thread,
        throwable: Throwable,
    ): String {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
        val (versionName, versionCode) = resolveAppVersion(context)
        val stackTraceWriter = StringWriter()
        throwable.printStackTrace(PrintWriter(stackTraceWriter))

        return buildString {
            appendLine("=== NOVA EARNING AI CRASH REPORT ===")
            appendLine("Time: $timestamp")
            appendLine("App Version: $versionName (code $versionCode)")
            appendLine("Package: ${context.packageName}")
            appendLine("Device Model: ${Build.MANUFACTURER} ${Build.MODEL} (device=${Build.DEVICE}, brand=${Build.BRAND})")
            appendLine("Android Version: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}, build=${Build.DISPLAY})")
            appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("Thread: ${thread.name} (id=${thread.id})")
            appendLine()
            appendLine("--- STACK TRACE ---")
            append(stackTraceWriter.toString())
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveAppVersion(context: Context): Pair<String, Long> {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val name = pkgInfo.versionName ?: BuildConfig.VERSION_NAME
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                pkgInfo.versionCode.toLong()
            }
            name to code
        } catch (_: Throwable) {
            BuildConfig.VERSION_NAME to BuildConfig.VERSION_CODE.toLong()
        }
    }

    private class NovaUncaughtExceptionHandler(
        private val context: Context,
        private val previousHandler: Thread.UncaughtExceptionHandler?,
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            writeCrashReport(context, thread, throwable)
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }
}

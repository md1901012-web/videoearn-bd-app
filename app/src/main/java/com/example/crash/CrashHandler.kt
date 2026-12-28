package com.example.crash

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import com.example.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Real startup breadcrumb tracer and uncaught-exception reporter for devices without USB/ADB logcat.
 *
 * Guarantees the real exception and stack trace are visible on Android 16 even if:
 *  - Background Activity Launch (BAL) blocks launching CrashDiagnosticActivity from the crashing process
 *  - Application.onCreate() throws before MainActivity starts
 *  - A crash occurs immediately before the process finishes starting
 *
 * Uses synchronous SharedPreferences.commit() and direct FileOutputStream writes so nothing is lost
 * before process termination. Never displays a fake login or demo screen.
 */
object CrashHandler {

    const val EXTRA_CRASH_REPORT = "extra_crash_report"
    private const val PREFS_NAME = "videoearn_crash_state"
    private const val KEY_HAS_PENDING_REPORT = "has_pending_report"
    private const val KEY_STARTUP_IN_PROGRESS = "startup_in_progress"
    private const val KEY_LAST_LAUNCH_TS = "last_diagnostic_launch_ts"
    private const val CRASH_FILE_NAME = "last_crash_log.txt"
    private const val BREADCRUMB_FILE_NAME = "startup_breadcrumbs.txt"
    private const val PREV_INCOMPLETE_FILE_NAME = "prev_incomplete_breadcrumbs.txt"
    private const val MAX_REPORT_CHARS = 14000
    private const val BAL_IPC_GRACE_MS = 300L
    private const val DIAG_LAUNCH_COOLDOWN_MS = 3000L
    private const val TAG = "VideoEarnCrash"

    @Volatile
    private var installed = false

    @Volatile
    var inMemoryStartupFailure: String? = null
        private set

    fun install(context: Context) {
        if (installed) return
        if (isCrashProcess(context)) return
        installed = true
        val appContext = context.applicationContext ?: context
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val handled = handleUncaught(appContext, thread, throwable)
            if (!handled) {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun beginStartupSession(context: Context) {
        if (isCrashProcess(context)) return
        try {
            val appCtx = context.applicationContext ?: context
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val prevIncomplete = prefs.getBoolean(KEY_STARTUP_IN_PROGRESS, false)
            val currentBreadcrumbs = File(appCtx.filesDir, BREADCRUMB_FILE_NAME)
            if (prevIncomplete && currentBreadcrumbs.exists()) {
                // Save previous run's incomplete breadcrumb log in case it died via native signal/BAL
                val prevText = currentBreadcrumbs.readText().trim()
                if (prevText.isNotEmpty()) {
                    writeFileSync(appCtx, PREV_INCOMPLETE_FILE_NAME, prevText.take(MAX_REPORT_CHARS))
                }
            }
            val header = "=== Startup Session ${nowIso()} | API ${Build.VERSION.SDK_INT} (${Build.MANUFACTURER} ${Build.MODEL}) ===\n"
            writeFileSync(appCtx, BREADCRUMB_FILE_NAME, header)
            prefs.edit().putBoolean(KEY_STARTUP_IN_PROGRESS, true).commit()
        } catch (_: Throwable) {
            // Never crash inside breadcrumb init
        }
    }

    fun recordStep(context: Context, step: String) {
        if (isCrashProcess(context)) return
        try {
            val appCtx = context.applicationContext ?: context
            val line = "[${nowTimeOnly()}] $step\n"
            val file = File(appCtx.filesDir, BREADCRUMB_FILE_NAME)
            FileOutputStream(file, true).use { fos ->
                fos.write(line.toByteArray(Charsets.UTF_8))
                fos.flush()
            }
            Log.i(TAG, "STEP: $step")
        } catch (_: Throwable) {
            // Never crash inside step logger
        }
    }

    fun markStartupComplete(context: Context) {
        if (isCrashProcess(context)) return
        try {
            val appCtx = context.applicationContext ?: context
            recordStep(appCtx, "STARTUP_COMPLETE_FIRST_FRAME")
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_STARTUP_IN_PROGRESS, false)
                .commit()
        } catch (_: Throwable) {
            // ignore
        }
    }

    fun recordStartupFailure(context: Context, stage: String, throwable: Throwable): String {
        val report = buildReport(context, stage, Thread.currentThread(), throwable)
        inMemoryStartupFailure = report
        Log.e(TAG, report)
        try {
            val appCtx = context.applicationContext ?: context
            recordStep(appCtx, "STARTUP_FAILURE at $stage: ${throwable.javaClass.simpleName}: ${throwable.message}")
            writeFileSync(appCtx, CRASH_FILE_NAME, report.take(MAX_REPORT_CHARS))
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_HAS_PENDING_REPORT, true)
                .putBoolean(KEY_STARTUP_IN_PROGRESS, false)
                .commit()
        } catch (_: Throwable) {
            // ignore
        }
        return report
    }

    /**
     * Returns a pending crash report for MainActivity to display directly in the foreground
     * (cannot be blocked by Android 16 Background Activity Launch restrictions).
     */
    fun getPendingReportIfAny(context: Context): String? {
        inMemoryStartupFailure?.let { return it }
        return try {
            val appCtx = context.applicationContext ?: context
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getBoolean(KEY_HAS_PENDING_REPORT, false)) {
                val saved = readFileSafe(appCtx, CRASH_FILE_NAME)
                if (!saved.isNullOrBlank()) return saved
            }
            // If no Java stack trace was caught, check if previous session died mid-startup (e.g. native crash)
            val prevIncomplete = readFileSafe(appCtx, PREV_INCOMPLETE_FILE_NAME)
            if (!prevIncomplete.isNullOrBlank()) {
                return buildString {
                    appendLine("=== VideoEarn BD Incomplete Startup Report ===")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                    appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("Version: ${safeVersionLabel()}")
                    appendLine()
                    appendLine("Note: Previous app launch terminated before completing startup without a Java exception callback (or diagnostic activity launch was blocked by the OS).")
                    appendLine()
                    appendLine("--- Last Completed Startup Steps ---")
                    append(prevIncomplete)
                }.take(MAX_REPORT_CHARS)
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun clearPendingReport(context: Context) {
        inMemoryStartupFailure = null
        try {
            val appCtx = context.applicationContext ?: context
            File(appCtx.filesDir, CRASH_FILE_NAME).delete()
            File(appCtx.filesDir, PREV_INCOMPLETE_FILE_NAME).delete()
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_HAS_PENDING_REPORT, false)
                .putBoolean(KEY_STARTUP_IN_PROGRESS, false)
                .commit()
        } catch (_: Throwable) {
            // ignore
        }
    }

    fun readSavedReport(context: Context): String? {
        return readFileSafe(context.applicationContext ?: context, CRASH_FILE_NAME)
            ?: readFileSafe(context.applicationContext ?: context, PREV_INCOMPLETE_FILE_NAME)
    }

    private fun handleUncaught(context: Context, thread: Thread, throwable: Throwable): Boolean {
        return try {
            val report = buildReport(context, "UNCAUGHT_EXCEPTION", thread, throwable)
            Log.e(TAG, report)
            recordStep(context, "UNCAUGHT: ${throwable.javaClass.name}: ${throwable.message}")
            writeFileSync(context, CRASH_FILE_NAME, report.take(MAX_REPORT_CHARS))

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastLaunch = prefs.getLong(KEY_LAST_LAUNCH_TS, 0L)
            prefs.edit()
                .putBoolean(KEY_HAS_PENDING_REPORT, true)
                .putBoolean(KEY_STARTUP_IN_PROGRESS, false)
                .putLong(KEY_LAST_LAUNCH_TS, now)
                .commit()

            // Try immediate diagnostic launch if not looping. Even if Android 16 BAL blocks this,
            // has_pending_report=true guarantees MainActivity shows the report on the very next tap.
            if (now - lastLaunch >= DIAG_LAUNCH_COOLDOWN_MS) {
                try {
                    val intent = Intent(context, CrashDiagnosticActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        putExtra(EXTRA_CRASH_REPORT, report.take(MAX_REPORT_CHARS))
                    }
                    context.startActivity(intent)
                    try {
                        Thread.sleep(BAL_IPC_GRACE_MS)
                    } catch (_: InterruptedException) {
                        // ignore
                    }
                } catch (e: Throwable) {
                    Log.e(TAG, "Immediate CrashDiagnosticActivity launch failed; MainActivity will show saved report next launch.", e)
                }
            }

            Process.killProcess(Process.myPid())
            exitProcess(10)
        } catch (e: Throwable) {
            Log.e(TAG, "Failed inside CrashHandler", e)
            false
        }
    }

    private fun isCrashProcess(context: Context): Boolean {
        return try {
            val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Application.getProcessName()
            } else {
                ""
            }
            processName.endsWith(":crash")
        } catch (_: Throwable) {
            false
        }
    }

    private fun buildReport(context: Context, stage: String, thread: Thread, throwable: Throwable): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val breadcrumbs = readFileSafe(context.applicationContext ?: context, BREADCRUMB_FILE_NAME).orEmpty()
        return buildString {
            appendLine("=== VideoEarn BD Crash Report ===")
            appendLine("Time: ${nowIso()}")
            appendLine("Stage: $stage")
            appendLine("Version: ${safeVersionLabel()}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine("Exception: ${throwable.javaClass.name}")
            appendLine("Message: ${throwable.message ?: "(none)"}")
            if (breadcrumbs.isNotBlank()) {
                appendLine()
                appendLine("--- Startup Steps ---")
                appendLine(breadcrumbs.trim())
            }
            appendLine()
            appendLine("--- Stack Trace ---")
            append(sw.toString())
        }.take(MAX_REPORT_CHARS)
    }

    private fun safeVersionLabel(): String = try {
        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) [${BuildConfig.BUILD_TYPE}]"
    } catch (_: Throwable) {
        "unknown"
    }

    private fun writeFileSync(context: Context, name: String, content: String) {
        val file = File(context.filesDir, name)
        FileOutputStream(file, false).use { fos ->
            fos.write(content.toByteArray(Charsets.UTF_8))
            fos.flush()
        }
    }

    private fun readFileSafe(context: Context, name: String): String? {
        return try {
            val file = File(context.filesDir, name)
            if (file.exists()) file.readText().take(MAX_REPORT_CHARS) else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun nowIso(): String = try {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
    } catch (_: Throwable) {
        System.currentTimeMillis().toString()
    }

    private fun nowTimeOnly(): String = try {
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
    } catch (_: Throwable) {
        System.currentTimeMillis().toString()
    }
}

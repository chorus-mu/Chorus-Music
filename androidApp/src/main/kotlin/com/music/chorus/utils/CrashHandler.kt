package pushkar.chorus.music.utils

import android.content.Context
import android.content.Intent
import android.os.Build
import pushkar.chorus.music.BuildConfig
import pushkar.chorus.music.ui.screens.CrashActivity
import timber.log.Timber
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

class CrashHandler private constructor(
    private val applicationContext: Context
) : Thread.UncaughtExceptionHandler {

    private val defaultHandler: Thread.UncaughtExceptionHandler? =
        Thread.getDefaultUncaughtExceptionHandler()
    private val handlingCrash = AtomicBoolean(false)

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        if (!handlingCrash.compareAndSet(false, true)) {
            defaultHandler?.uncaughtException(thread, throwable)
            return
        }
        try {
            val crashLog = buildCrashLog(thread, throwable)
            Timber.e(throwable, "App crashed on thread ${thread.name}")
            persistCrashLog(applicationContext, crashLog)

            val intent = Intent(applicationContext, CrashActivity::class.java).apply {
                putExtra(EXTRA_CRASH_PATH, crashFile(applicationContext).absolutePath)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            val _ = runCatching { applicationContext.startActivity(intent) }

            android.os.Process.killProcess(android.os.Process.myPid())
            exitProcess(1)
        } catch (e: Throwable) {
            Timber.e(e, "Error handling crash")
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun buildCrashLog(thread: Thread, throwable: Throwable): String {
        val stackTrace = StringWriter().apply {
            throwable.printStackTrace(PrintWriter(this))
        }.toString()
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())

        return buildString {
            appendLine("Chorus-Music Crash Report")
            appendLine("=".repeat(50))
            appendLine()
            appendLine("Timestamp: $timestamp")
            appendLine("Exception: ${throwable::class.java.name}")
            appendLine("Message: ${throwable.message ?: "(none)"}")
            appendLine("Thread: ${thread.name}")
            appendLine("Manufacturer: ${Build.MANUFACTURER}")
            appendLine("Device: ${Build.MODEL}")
            appendLine("Android version: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine()
            appendLine("=".repeat(50))
            appendLine("Stacktrace:")
            appendLine("=".repeat(50))
            appendLine()
            append(stackTrace)
        }
    }

    companion object {
        const val EXTRA_CRASH_LOG = "crash_log"
        const val EXTRA_CRASH_PATH = "crash_path"
        private const val CRASH_LOG_FILE = "pending_crash_report.txt"

        private fun crashFile(context: Context): File =
            File(context.filesDir, CRASH_LOG_FILE)

        private fun persistCrashLog(context: Context, crashLog: String) {
            val _ = runCatching {
                val target = crashFile(context)
                val tmp = File(context.filesDir, "$CRASH_LOG_FILE.tmp")
                tmp.writeText(crashLog)
                if (!tmp.renameTo(target)) {
                    target.writeText(crashLog)
                    tmp.delete()
                }
            }
        }

        fun hasPendingCrashReport(context: Context): Boolean =
            runCatching {
                val file = crashFile(context)
                file.exists() && file.length() > 0L
            }.getOrDefault(false)

        fun readCrashLog(context: Context, intent: Intent?): String? {
            val fromPath = intent?.getStringExtra(EXTRA_CRASH_PATH)?.let { path ->
                runCatching { File(path).takeIf { it.exists() }?.readText() }.getOrNull()
            }
            if (!fromPath.isNullOrBlank()) return fromPath

            val fromPending = runCatching {
                crashFile(context).takeIf { it.exists() }?.readText()
            }.getOrNull()
            if (!fromPending.isNullOrBlank()) return fromPending

            return intent?.getStringExtra(EXTRA_CRASH_LOG)?.takeIf { it.isNotBlank() }
        }

        fun clearPendingCrashReport(context: Context) {
            val _ = runCatching { crashFile(context).delete() }
        }

        fun install(context: Context) {
            val handler = CrashHandler(context.applicationContext)
            Thread.setDefaultUncaughtExceptionHandler(handler)
            Timber.d("CrashHandler installed")
        }
    }
}

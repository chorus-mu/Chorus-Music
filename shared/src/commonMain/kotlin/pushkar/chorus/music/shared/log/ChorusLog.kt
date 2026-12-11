package pushkar.chorus.music.shared.log

/**
 * Logging for code in :shared. Use it like Timber with an explicit tag:
 * `ChorusLog.tag(TAG).d("message")`.
 *
 * Android forwards every call to `Timber.tag(tag)`, so logcat output is the same as
 * calling Timber directly (and, as before, only debug builds plant a tree).
 * Desktop prints to stderr.
 */
interface ChorusLogger {
    fun v(message: String)
    fun d(message: String)
    fun i(message: String)
    fun w(message: String)
    fun w(t: Throwable?, message: String)
    fun e(message: String)
    fun e(t: Throwable?, message: String)
}

object ChorusLog {
    fun tag(tag: String): ChorusLogger = platformLogger(tag)
}

internal expect fun platformLogger(tag: String): ChorusLogger

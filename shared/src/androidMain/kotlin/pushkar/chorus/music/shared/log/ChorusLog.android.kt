package pushkar.chorus.music.shared.log

import timber.log.Timber

internal actual fun platformLogger(tag: String): ChorusLogger = TimberLogger(tag)

/** Same calls the moved code made before: `Timber.tag(tag).x(message)`, no format args. */
private class TimberLogger(private val tag: String) : ChorusLogger {
    override fun v(message: String) = Timber.tag(tag).v(message)
    override fun d(message: String) = Timber.tag(tag).d(message)
    override fun i(message: String) = Timber.tag(tag).i(message)
    override fun w(message: String) = Timber.tag(tag).w(message)
    override fun w(t: Throwable?, message: String) = Timber.tag(tag).w(t, message)
    override fun e(message: String) = Timber.tag(tag).e(message)
    override fun e(t: Throwable?, message: String) = Timber.tag(tag).e(t, message)
}

package pushkar.chorus.music.shared.log

internal actual fun platformLogger(tag: String): ChorusLogger = StderrLogger(tag)

private class StderrLogger(private val tag: String) : ChorusLogger {
    private fun log(level: Char, message: String, t: Throwable? = null) {
        System.err.println("$level/$tag: $message")
        t?.printStackTrace()
    }

    override fun v(message: String) = log('V', message)
    override fun d(message: String) = log('D', message)
    override fun i(message: String) = log('I', message)
    override fun w(message: String) = log('W', message)
    override fun w(t: Throwable?, message: String) = log('W', message, t)
    override fun e(message: String) = log('E', message)
    override fun e(t: Throwable?, message: String) = log('E', message, t)
}

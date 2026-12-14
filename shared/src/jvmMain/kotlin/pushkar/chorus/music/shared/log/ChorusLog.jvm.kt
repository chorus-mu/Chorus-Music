package pushkar.chorus.music.shared.log

internal actual fun platformLogger(tag: String): ChorusLogger = object : ChorusLogger {
    override fun v(message: String) {}
    override fun d(message: String) {}
    override fun i(message: String) {}
    override fun w(message: String) {}
    override fun w(t: Throwable?, message: String) {}
    override fun e(message: String) {
        System.err.println("[$tag] $message")
    }
    override fun e(t: Throwable?, message: String) {
        System.err.println("[$tag] $message")
        t?.printStackTrace(System.err)
    }
}

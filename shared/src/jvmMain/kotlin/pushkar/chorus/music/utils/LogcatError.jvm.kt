package pushkar.chorus.music.utils

actual fun logcatError(tag: String, message: String, throwable: Throwable) {
    System.err.println("[$tag] $message")
    throwable.printStackTrace(System.err)
}

package pushkar.chorus.music.utils

actual fun logcatError(tag: String, message: String, throwable: Throwable) {
    System.err.println("E/$tag: $message")
    throwable.printStackTrace()
}

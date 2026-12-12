package pushkar.chorus.music.utils

actual fun logcatError(tag: String, message: String, throwable: Throwable) {
    android.util.Log.e(tag, message, throwable)
}

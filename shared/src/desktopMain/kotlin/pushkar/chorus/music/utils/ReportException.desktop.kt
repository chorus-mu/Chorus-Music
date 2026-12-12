package pushkar.chorus.music.utils

// No Timber on desktop; the stack trace goes to stderr, as on Android.
actual fun reportException(throwable: Throwable) {
    throwable.printStackTrace()
}

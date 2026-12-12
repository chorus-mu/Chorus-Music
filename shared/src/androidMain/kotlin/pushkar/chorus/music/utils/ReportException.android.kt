package pushkar.chorus.music.utils

// The same two lines app's utils/Utils.kt had before D6a.
actual fun reportException(throwable: Throwable) {
    timber.log.Timber.e(throwable)
    throwable.printStackTrace()
}

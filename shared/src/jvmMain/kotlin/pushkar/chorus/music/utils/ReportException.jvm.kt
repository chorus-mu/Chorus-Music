package pushkar.chorus.music.utils

actual fun reportException(throwable: Throwable) {
    throwable.printStackTrace(System.err)
}

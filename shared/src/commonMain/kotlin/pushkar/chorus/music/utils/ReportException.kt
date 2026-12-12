package pushkar.chorus.music.utils

/**
 * Logs an exception that was caught and handled. Moved from app's `utils/Utils.kt` (D6a);
 * same package, so callers' imports are unchanged.
 */
expect fun reportException(throwable: Throwable)

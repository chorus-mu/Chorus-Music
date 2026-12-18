package pushkar.chorus.music.chorusmusic.updater

import android.content.Context
import android.os.Environment
import pushkar.chorus.music.BuildConfig
import java.io.File

private const val UPDATER_PREFS = "chorus_updater_prefs"
private const val KEY_LAST_VERSION_CODE = "last_launched_version_code"

fun getDownloadedApksDir(context: Context): File {
    return File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "chorus_updates")
}

private fun isUpdatePackageFile(file: File): Boolean {
    return file.isFile && (file.name.endsWith(".apk", ignoreCase = true) || file.name.equals("chorus_temp.zip", ignoreCase = true))
}

fun getDownloadedApkCount(context: Context): Int {
    val dir = getDownloadedApksDir(context)
    if (!dir.exists() || !dir.isDirectory) return 0
    return dir.listFiles { file ->
        file.isFile && file.name.endsWith(".apk", ignoreCase = true)
    }?.size ?: 0
}

fun clearDownloadedApks(context: Context): Boolean {
    val dir = getDownloadedApksDir(context)
    if (!dir.exists() || !dir.isDirectory) return true
    var allDeleted = true
    dir.listFiles { file -> isUpdatePackageFile(file) }?.forEach { file ->
        if (!file.delete()) {
            allDeleted = false
        }
    }
    return allDeleted
}

fun autoClearOldApks(context: Context) {
    val dir = getDownloadedApksDir(context)
    if (!dir.exists() || !dir.isDirectory) return
    val oneDayAgo = System.currentTimeMillis() - (24 * 60 * 60 * 1000)
    dir.listFiles { file ->
        isUpdatePackageFile(file) && file.lastModified() < oneDayAgo
    }?.forEach { it.delete() }
}

/**
 * Automatically clears previously downloaded update APKs when the app version changes
 * (for example, immediately after installing an update, even if launched offline).
 */
fun autoClearApksOnAppUpdate(context: Context) {
    val prefs = context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
    val lastVersionCode = prefs.getInt(KEY_LAST_VERSION_CODE, -1)
    val currentVersionCode = BuildConfig.VERSION_CODE
    if (lastVersionCode != -1 && lastVersionCode != currentVersionCode) {
        clearDownloadedApks(context)
    }
    if (lastVersionCode != currentVersionCode) {
        prefs.edit().putInt(KEY_LAST_VERSION_CODE, currentVersionCode).apply()
    }
}

package pushkar.chorus.music.chorusmusic.updater.downloadmanager

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import pushkar.chorus.music.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.ForegroundInfo
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.zip.ZipInputStream
class UpdateDownloadWorker(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private fun openConnectionWithRedirects(rawUrl: String, acceptHeader: String? = null): HttpURLConnection {
        var currentUrl = rawUrl
        var redirects = 0
        while (redirects < 8) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Chorus-Music-Android")
                if (!acceptHeader.isNullOrBlank()) {
                    setRequestProperty("Accept", acceptHeader)
                }
            }
            conn.connect()
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308,
                )
            ) {
                val nextLocation = conn.getHeaderField("Location")
                conn.disconnect()
                if (nextLocation.isNullOrBlank()) {
                    throw IOException("Redirect ($code) missing Location header")
                }
                currentUrl = URL(URL(currentUrl), nextLocation).toString()
                redirects++
                continue
            }
            return conn
        }
        throw IOException("Too many redirects while downloading update")
    }

    private fun resolveLatestReleaseApkUrl(): String? {
        val conn = openConnectionWithRedirects(
            "https://api.github.com/repos/chorus-mu/Chorus-Music/releases/latest",
            acceptHeader = "application/vnd.github+json",
        )
        return try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("GitHub API HTTP ${conn.responseCode}")
            }
            val releaseJson = conn.inputStream.bufferedReader().use { it.readText() }
            val assets = JSONObject(releaseJson).getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val assetName = asset.getString("name")
                if (assetName.endsWith(".apk", ignoreCase = true) && !assetName.lowercase().contains("debug")) {
                    return asset.getString("browser_download_url")
                }
            }
            null
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val version = inputData.getString("version") ?: "unknown"
        val fileSize = inputData.getString("file_size") ?: ""
        val rawApkUrl = inputData.getString("apk_url")?.takeIf { it.isNotBlank() }
        val apkUrl = rawApkUrl ?: try {
            resolveLatestReleaseApkUrl()
        } catch (e: Exception) {
            timber.log.Timber.w(e, "Failed to resolve latest release APK URL")
            DownloadNotificationManager.showDownloadFailed(
                version,
                e.message ?: context.getString(R.string.download_failed),
            )
            return@withContext Result.failure()
        } ?: run {
            DownloadNotificationManager.showDownloadFailed(
                version,
                "No APK asset found in latest release",
            )
            return@withContext Result.failure()
        }

        try {
            val startingNotification = DownloadNotificationManager.getDownloadStartingNotification(version, fileSize)
            val foregroundInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ForegroundInfo(
                    DownloadNotificationManager.NOTIFICATION_ID,
                    startingNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                ForegroundInfo(DownloadNotificationManager.NOTIFICATION_ID, startingNotification)
            }
            setForeground(foregroundInfo)
        } catch (e: Exception) {
            timber.log.Timber.w(e, "Unable to promote UpdateDownloadWorker to foreground")
        }

        try {
            val connection = openConnectionWithRedirects(apkUrl)

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                DownloadNotificationManager.showDownloadFailed(
                    version,
                    context.getString(R.string.server_error, connection.responseCode)
                )
                if (connection.responseCode >= 500) {
                    return@withContext Result.retry()
                }
                return@withContext Result.failure()
            }

            val fileLength = connection.contentLength
            val inputStream = connection.inputStream

            val downloadDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                "chorus_updates"
            )
            if (!downloadDir.exists()) {
                downloadDir.mkdirs()
            } else {
                // Remove any previous or partial update packages before downloading a new one
                downloadDir.listFiles { file ->
                    file.isFile && (file.name.endsWith(".apk", ignoreCase = true) || file.name.equals("chorus_temp.zip", ignoreCase = true))
                }?.forEach { it.delete() }
            }

            val isZip = apkUrl.contains("nightly.link") || apkUrl.endsWith(".zip")
            val apkFileName = Uri.parse(apkUrl).lastPathSegment
                ?.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?: "chorus_update.apk"
            val downloadFile = if (isZip) File(downloadDir, "chorus_temp.zip") else File(downloadDir, apkFileName)
            val outputStream = FileOutputStream(downloadFile)

            val buffer = ByteArray(8192)
            var bytesRead: Int
            var totalBytesRead: Long = 0
            var lastProgress = -1
            var lastNotificationTime = 0L

            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                if (isStopped) {
                    outputStream.close()
                    inputStream.close()
                    connection.disconnect()
                    if (downloadFile.exists()) {
                        downloadFile.delete()
                    }
                    return@withContext Result.retry()
                }

                outputStream.write(buffer, 0, bytesRead)
                totalBytesRead += bytesRead

                if (fileLength > 0) {
                    val progress = (totalBytesRead.toFloat() / fileLength.toFloat() * 100).toInt()
                    val currentTime = System.currentTimeMillis()

                    if (progress > lastProgress && currentTime - lastNotificationTime >= 1000) {
                        lastProgress = progress
                        lastNotificationTime = currentTime

                        val progressNotification = DownloadNotificationManager.getDownloadProgressNotification(progress, version)
                        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                        notificationManager.notify(DownloadNotificationManager.NOTIFICATION_ID, progressNotification)

                        setProgress(workDataOf("progress" to progress.toFloat() / 100f))
                    }
                }
            }

            outputStream.flush()
            outputStream.close()
            inputStream.close()
            connection.disconnect()

            val finalFile = if (isZip) {
                var targetApkFile = File(downloadDir, "chorus_update.apk")
                var extracted = false
                try {
                    ZipInputStream(downloadFile.inputStream()).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                                val entryName = File(entry.name).name.takeIf { it.endsWith(".apk", ignoreCase = true) }
                                if (entryName != null) {
                                    targetApkFile = File(downloadDir, entryName)
                                }
                                FileOutputStream(targetApkFile).use { fos ->
                                    zis.copyTo(fos)
                                }
                                extracted = true
                                break
                            }
                            entry = zis.nextEntry
                        }
                    }
                } catch (e: Exception) {
                    if (downloadFile.exists()) downloadFile.delete()
                    DownloadNotificationManager.showDownloadFailed(
                        version,
                        e.message ?: "Failed to extract zip file"
                    )
                    return@withContext Result.failure()
                } finally {
                    if (downloadFile.exists()) {
                        downloadFile.delete()
                    }
                }
                if (!extracted) {
                    DownloadNotificationManager.showDownloadFailed(
                        version,
                        "Could not find APK in zip"
                    )
                    return@withContext Result.failure()
                }
                targetApkFile
            } else {
                downloadFile
            }

            if (version.startsWith("nightly-r")) {
                val runNumberString = version.removePrefix("nightly-r")
                val runNumber = runNumberString.toIntOrNull()
                if (runNumber != null) {
                    val sharedPreferences = context.getSharedPreferences("update_settings", Context.MODE_PRIVATE)
                    sharedPreferences.edit().putInt("last_installed_nightly_run", runNumber).apply()
                }
            }

            DownloadNotificationManager.showDownloadComplete(version, finalFile.absolutePath)

            Result.success(workDataOf("file_path" to finalFile.absolutePath))
        } catch (e: IOException) {
            DownloadNotificationManager.showDownloadFailed(
                version,
                e.message ?: context.getString(R.string.download_failed)
            )
            return@withContext Result.retry()
        } catch (e: Exception) {
            DownloadNotificationManager.showDownloadFailed(
                version,
                e.message ?: context.getString(R.string.download_failed)
            )
            Result.failure()
        }
    }
}

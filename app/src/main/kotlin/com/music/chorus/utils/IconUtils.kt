package pushkar.chorus.music.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import java.net.HttpURLConnection
import java.net.URL
import java.time.MonthDay
import java.util.concurrent.TimeUnit

enum class SeasonalIcon(val aliasClassName: String) {
    CHRISTMAS("pushkar.chorus.music.MainActivityChristmas"),
}

object IconUtils {
    private const val ALIAS_DYNAMIC = "pushkar.chorus.music.MainActivityAlias"
    private const val ALIAS_STATIC = "pushkar.chorus.music.MainActivityStatic"
    private const val ALIAS_LEGACY = "pushkar.chorus.music.MainActivityLegacy"

    private const val REMOTE_CONFIG_URL =
        "https://raw.githubusercontent.com/chorus-mu/Chorus-Music/main/seasonal/config.json"

    private const val PREFS_NAME = "chorus_seasonal_icon"
    private const val KEY_LAST_FETCH_MS = "last_fetch_ms"
    private const val KEY_CACHED_MODE = "cached_mode"
    private const val KEY_CACHED_START = "cached_start"
    private const val KEY_CACHED_END = "cached_end"
    private const val KEY_LAST_APPLIED_ALIAS = "last_applied_alias"

    private val FETCH_INTERVAL_MS = TimeUnit.HOURS.toMillis(6)
    private val DEFAULT_START = MonthDay.of(12, 20)
    private val DEFAULT_END = MonthDay.of(1, 2)

    fun setIcon(context: Context, isDynamic: Boolean, isLegacy: Boolean) {
        val activeAlias = resolveStandardAlias(isDynamic, isLegacy)
        applyAlias(context.packageManager, context, activeAlias)
    }

    fun setSeasonalIcon(context: Context, season: SeasonalIcon) {
        applyAlias(context.packageManager, context, season.aliasClassName)
    }

    /**
     * Fetches remote seasonal config at most once every 6 hours.
     * Failures are ignored silently so offline users fall back to cached config + date window.
     */
    suspend fun refreshSeasonalConfig(context: Context) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastFetch = prefs.getLong(KEY_LAST_FETCH_MS, 0L)
        if (now - lastFetch < FETCH_INTERVAL_MS) return@withContext

        try {
            val conn = (URL(REMOTE_CONFIG_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "GET"
            }
            conn.useDisconnect {
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val mode = json.optString("active_icon", "auto").lowercase()
                    val start = json.optString("christmas_start", "12-20")
                    val end = json.optString("christmas_end", "01-02")

                    prefs.edit()
                        .putLong(KEY_LAST_FETCH_MS, now)
                        .putString(KEY_CACHED_MODE, mode)
                        .putString(KEY_CACHED_START, start)
                        .putString(KEY_CACHED_END, end)
                        .apply()
                }
            }
        } catch (e: Exception) {
            Timber.d(e, "Seasonal icon config fetch skipped/failed; using cached/date fallback")
        }
    }

    /**
     * Applies the seasonal or standard icon only if the target alias changed.
     * Call from MainActivity.onStop() so launcher refresh doesn't interrupt active playback UI.
     */
    fun syncSeasonalIconIfNeeded(context: Context, isDynamic: Boolean, isLegacy: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = prefs.getString(KEY_CACHED_MODE, "auto") ?: "auto"
        val startStr = prefs.getString(KEY_CACHED_START, "12-20") ?: "12-20"
        val endStr = prefs.getString(KEY_CACHED_END, "01-02") ?: "01-02"

        val useChristmas = when (mode) {
            "christmas" -> true
            "default" -> false
            else -> isWithinDateWindow(parseMonthDay(startStr, DEFAULT_START), parseMonthDay(endStr, DEFAULT_END))
        }

        val targetAlias = if (useChristmas) {
            SeasonalIcon.CHRISTMAS.aliasClassName
        } else {
            resolveStandardAlias(isDynamic, isLegacy)
        }

        val lastApplied = prefs.getString(KEY_LAST_APPLIED_ALIAS, null)
        if (lastApplied == targetAlias) return

        applyAlias(context.packageManager, context, targetAlias)
    }

    private fun resolveStandardAlias(isDynamic: Boolean, isLegacy: Boolean): String = when {
        isLegacy -> ALIAS_LEGACY
        isDynamic -> ALIAS_DYNAMIC
        else -> ALIAS_STATIC
    }

    private fun isWithinDateWindow(start: MonthDay, end: MonthDay): Boolean {
        val today = MonthDay.now()
        return if (!start.isAfter(end)) {
            !today.isBefore(start) && !today.isAfter(end)
        } else {
            !today.isBefore(start) || !today.isAfter(end)
        }
    }

    private fun parseMonthDay(value: String, fallback: MonthDay): MonthDay = try {
        val parts = value.split("-")
        MonthDay.of(parts[0].toInt(), parts[1].toInt())
    } catch (_: Exception) {
        fallback
    }

    private fun applyAlias(pm: PackageManager, context: Context, activeAlias: String) {
        val allAliases = listOf(ALIAS_DYNAMIC, ALIAS_STATIC, ALIAS_LEGACY) +
            SeasonalIcon.entries.map { it.aliasClassName }

        for (alias in allAliases) {
            val state = if (alias == activeAlias) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(
                ComponentName(context, alias),
                state,
                PackageManager.DONT_KILL_APP
            )
        }

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_APPLIED_ALIAS, activeAlias)
            .apply()
    }

    private inline fun HttpURLConnection.useDisconnect(block: () -> Unit) {
        try {
            block()
        } finally {
            disconnect()
        }
    }
}

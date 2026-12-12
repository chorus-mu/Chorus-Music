package pushkar.chorus.music.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import pushkar.chorus.music.constants.EnableLucentIconKey
import java.net.HttpURLConnection
import java.net.URL
import java.time.MonthDay
import java.util.concurrent.TimeUnit

enum class SeasonalIcon(val aliasClassName: String) {
    CHRISTMAS("pushkar.chorus.music.MainActivityChristmas"),
    NEW_YEAR("pushkar.chorus.music.MainActivityNewYear"),
}

object IconUtils {
    private const val ALIAS_DYNAMIC = "pushkar.chorus.music.MainActivityAlias"
    private const val ALIAS_STATIC = "pushkar.chorus.music.MainActivityStatic"
    private const val ALIAS_LEGACY = "pushkar.chorus.music.MainActivityLegacy"
    private const val ALIAS_LUCENT = "pushkar.chorus.music.MainActivityLucent"

    private const val REMOTE_CONFIG_URL =
        "https://raw.githubusercontent.com/chorus-mu/Chorus-Music/main/seasonal/config.json"

    private const val PREFS_NAME = "chorus_seasonal_icon"
    private const val KEY_LAST_FETCH_MS = "last_fetch_ms"
    private const val KEY_CACHED_MODE = "cached_mode"
    private const val KEY_CACHED_CHRISTMAS_START = "cached_start"
    private const val KEY_CACHED_CHRISTMAS_END = "cached_end"
    private const val KEY_CACHED_NEW_YEAR_START = "cached_new_year_start"
    private const val KEY_CACHED_NEW_YEAR_END = "cached_new_year_end"
    private const val KEY_LAST_APPLIED_ALIAS = "last_applied_alias"

    private val FETCH_INTERVAL_MS = TimeUnit.HOURS.toMillis(6)
    private val DEFAULT_CHRISTMAS_START = MonthDay.of(12, 20)
    private val DEFAULT_CHRISTMAS_END = MonthDay.of(12, 30)
    private val DEFAULT_NEW_YEAR_START = MonthDay.of(12, 31)
    private val DEFAULT_NEW_YEAR_END = MonthDay.of(1, 5)

    private val fetchMutex = Mutex()
    private val aliasLock = Any()

    fun setIcon(context: Context, isDynamic: Boolean, isLegacy: Boolean, isLucent: Boolean = false) {
        val activeAlias = resolveStandardAlias(isDynamic, isLegacy, isLucent)
        applyAlias(context.packageManager, context, activeAlias)
    }

    suspend fun setLucentIconEnabled(context: Context, enabled: Boolean) {
        // Defer alias switching until MainActivity.onStop so changing the launcher component
        // doesn't close the task while the settings screen is active.
        context.dataStore.edit {
            it[EnableLucentIconKey] = enabled
        }
    }

    fun setSeasonalIcon(context: Context, season: SeasonalIcon) {
        applyAlias(context.packageManager, context, season.aliasClassName)
    }

    /**
     * Fetches remote seasonal config at most once every 6 hours.
     * Failures are ignored silently so offline users fall back to cached config + date window.
     */
    suspend fun refreshSeasonalConfig(context: Context, force: Boolean = false) = withContext(Dispatchers.IO) {
        fetchMutex.withLock {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastFetch = prefs.getLong(KEY_LAST_FETCH_MS, 0L)
            if (!force && now >= lastFetch && now - lastFetch < FETCH_INTERVAL_MS) {
                return@withLock
            }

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
                        val mode = normalizeMode(json.optString("active_icon", "auto"))
                        val christmasStart = json.optString("christmas_start", "12-20")
                        val christmasEnd = json.optString("christmas_end", "12-30")
                        val newYearStart = json.optString("new_year_start", "12-31")
                        val newYearEnd = json.optString("new_year_end", "01-05")

                        prefs.edit()
                            .putLong(KEY_LAST_FETCH_MS, now)
                            .putString(KEY_CACHED_MODE, mode)
                            .putString(KEY_CACHED_CHRISTMAS_START, christmasStart)
                            .putString(KEY_CACHED_CHRISTMAS_END, christmasEnd)
                            .putString(KEY_CACHED_NEW_YEAR_START, newYearStart)
                            .putString(KEY_CACHED_NEW_YEAR_END, newYearEnd)
                            .apply()
                    }
                }
            } catch (e: Exception) {
                Timber.d(e, "Seasonal icon config fetch skipped/failed; using cached/date fallback")
            }
        }
    }

    /**
     * Returns the currently active [SeasonalIcon] based on cached remote config and date windows,
     * or null when the standard icon should be shown.
     */
    fun resolveActiveSeason(context: Context): SeasonalIcon? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = normalizeMode(prefs.getString(KEY_CACHED_MODE, "auto") ?: "auto")
        val christmasStartStr = prefs.getString(KEY_CACHED_CHRISTMAS_START, "12-20") ?: "12-20"
        val christmasEndStr = prefs.getString(KEY_CACHED_CHRISTMAS_END, "12-30") ?: "12-30"
        val newYearStartStr = prefs.getString(KEY_CACHED_NEW_YEAR_START, "12-31") ?: "12-31"
        val newYearEndStr = prefs.getString(KEY_CACHED_NEW_YEAR_END, "01-05") ?: "01-05"

        return when (mode) {
            "new_year" -> SeasonalIcon.NEW_YEAR
            "christmas" -> SeasonalIcon.CHRISTMAS
            "default" -> null
            else -> {
                val today = MonthDay.now()
                val newYearStart = parseMonthDay(newYearStartStr, DEFAULT_NEW_YEAR_START)
                val newYearEnd = parseMonthDay(newYearEndStr, DEFAULT_NEW_YEAR_END)
                if (isWithinDateWindow(today, newYearStart, newYearEnd)) {
                    SeasonalIcon.NEW_YEAR
                } else {
                    val christmasStart = parseMonthDay(christmasStartStr, DEFAULT_CHRISTMAS_START)
                    val christmasEnd = parseMonthDay(christmasEndStr, DEFAULT_CHRISTMAS_END)
                    if (isWithinDateWindow(today, christmasStart, christmasEnd)) {
                        SeasonalIcon.CHRISTMAS
                    } else {
                        null
                    }
                }
            }
        }
    }

    /**
     * Applies the seasonal or standard icon only if the target alias is not already active.
     * Safe to call from MainActivity.onStop() or SeasonalIconWorker.
     */
    fun syncSeasonalIconIfNeeded(
        context: Context,
        isDynamic: Boolean,
        isLegacy: Boolean,
        isLucent: Boolean = false,
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = normalizeMode(prefs.getString(KEY_CACHED_MODE, "auto") ?: "auto")
        val christmasStartStr = prefs.getString(KEY_CACHED_CHRISTMAS_START, "12-20") ?: "12-20"
        val christmasEndStr = prefs.getString(KEY_CACHED_CHRISTMAS_END, "12-30") ?: "12-30"
        val newYearStartStr = prefs.getString(KEY_CACHED_NEW_YEAR_START, "12-31") ?: "12-31"
        val newYearEndStr = prefs.getString(KEY_CACHED_NEW_YEAR_END, "01-05") ?: "01-05"

        val targetAlias = when (mode) {
            "new_year" -> SeasonalIcon.NEW_YEAR.aliasClassName
            "christmas" -> SeasonalIcon.CHRISTMAS.aliasClassName
            "default" -> resolveStandardAlias(isDynamic, isLegacy, isLucent)
            else -> resolveAutoAlias(
                christmasStartStr = christmasStartStr,
                christmasEndStr = christmasEndStr,
                newYearStartStr = newYearStartStr,
                newYearEndStr = newYearEndStr,
                isDynamic = isDynamic,
                isLegacy = isLegacy,
                isLucent = isLucent,
            )
        }

        val pm = context.packageManager
        val lastApplied = prefs.getString(KEY_LAST_APPLIED_ALIAS, null)
        if (lastApplied == targetAlias && isAliasExclusivelyEnabled(pm, context, targetAlias)) {
            return
        }

        applyAlias(pm, context, targetAlias)
    }

    private fun resolveAutoAlias(
        christmasStartStr: String,
        christmasEndStr: String,
        newYearStartStr: String,
        newYearEndStr: String,
        isDynamic: Boolean,
        isLegacy: Boolean,
        isLucent: Boolean = false,
    ): String {
        val today = MonthDay.now()
        val newYearStart = parseMonthDay(newYearStartStr, DEFAULT_NEW_YEAR_START)
        val newYearEnd = parseMonthDay(newYearEndStr, DEFAULT_NEW_YEAR_END)
        if (isWithinDateWindow(today, newYearStart, newYearEnd)) {
            return SeasonalIcon.NEW_YEAR.aliasClassName
        }

        val christmasStart = parseMonthDay(christmasStartStr, DEFAULT_CHRISTMAS_START)
        val christmasEnd = parseMonthDay(christmasEndStr, DEFAULT_CHRISTMAS_END)
        if (isWithinDateWindow(today, christmasStart, christmasEnd)) {
            return SeasonalIcon.CHRISTMAS.aliasClassName
        }

        return resolveStandardAlias(isDynamic, isLegacy, isLucent)
    }

    private fun normalizeMode(raw: String): String = when (raw.trim().lowercase().replace("-", "_")) {
        "new_year", "newyear" -> "new_year"
        "christmas", "xmas" -> "christmas"
        "default", "none", "off" -> "default"
        else -> "auto"
    }

    private fun resolveStandardAlias(
        isDynamic: Boolean,
        isLegacy: Boolean,
        isLucent: Boolean = false,
    ): String = when {
        isLucent -> ALIAS_LUCENT
        isLegacy -> ALIAS_LEGACY
        isDynamic -> ALIAS_DYNAMIC
        else -> ALIAS_STATIC
    }

    private fun isWithinDateWindow(today: MonthDay, start: MonthDay, end: MonthDay): Boolean {
        return if (!start.isAfter(end)) {
            !today.isBefore(start) && !today.isAfter(end)
        } else {
            !today.isBefore(start) || !today.isAfter(end)
        }
    }

    private fun parseMonthDay(value: String, fallback: MonthDay): MonthDay = try {
        val parts = value.trim().split("-")
        MonthDay.of(parts[0].toInt(), parts[1].toInt())
    } catch (_: Exception) {
        fallback
    }

    private fun allAliases(): List<String> =
        listOf(ALIAS_DYNAMIC, ALIAS_STATIC, ALIAS_LEGACY, ALIAS_LUCENT) +
            SeasonalIcon.entries.map { it.aliasClassName }

    private fun isAliasExclusivelyEnabled(
        pm: PackageManager,
        context: Context,
        targetAlias: String,
    ): Boolean {
        return allAliases().all { alias ->
            val state = pm.getComponentEnabledSetting(ComponentName(context, alias))
            val isEnabled = when (state) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> alias == ALIAS_DYNAMIC
                else -> false
            }
            isEnabled == (alias == targetAlias)
        }
    }

    private fun applyAlias(pm: PackageManager, context: Context, activeAlias: String) {
        synchronized(aliasLock) {
            val aliases = allAliases()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.setComponentEnabledSettings(
                    aliases.map { alias ->
                        PackageManager.ComponentEnabledSetting(
                            ComponentName(context, alias),
                            if (alias == activeAlias) {
                                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            } else {
                                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                            },
                            PackageManager.DONT_KILL_APP,
                        )
                    },
                )
            } else {
                pm.setComponentEnabledSetting(
                    ComponentName(context, activeAlias),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )

                for (alias in aliases) {
                    if (alias == activeAlias) continue
                    pm.setComponentEnabledSetting(
                        ComponentName(context, alias),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }

            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_APPLIED_ALIAS, activeAlias)
                .apply()
        }
    }

    private inline fun HttpURLConnection.useDisconnect(block: () -> Unit) {
        try {
            block()
        } finally {
            disconnect()
        }
    }
}

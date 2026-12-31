package pushkar.chorus.music.utils

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import pushkar.chorus.music.extensions.toEnum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.properties.ReadOnlyProperty

private val LegacyMotionArtKeyMigrations = object : DataMigration<Preferences> {
    private val legacyAlbumCanvas = booleanPreferencesKey("albumCanvasEnabled")
    private val newAlbumMotionArt = booleanPreferencesKey("albumMotionArtEnabled")
    private val legacyCanvasEnabled = booleanPreferencesKey("canvasThumbnailAnimation")
    private val newMotionArtEnabled = booleanPreferencesKey("motionArtEnabled")
    private val legacyCanvasSource = stringPreferencesKey("canvasSource")
    private val newMotionArtSource = stringPreferencesKey("motionArtSource")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        currentData.contains(legacyAlbumCanvas) ||
            currentData.contains(legacyCanvasEnabled) ||
            currentData.contains(legacyCanvasSource)

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        prefs[legacyAlbumCanvas]?.let { oldVal ->
            if (!prefs.contains(newAlbumMotionArt)) prefs[newAlbumMotionArt] = oldVal
            prefs.remove(legacyAlbumCanvas)
        }
        prefs[legacyCanvasEnabled]?.let { oldVal ->
            if (!prefs.contains(newMotionArtEnabled)) prefs[newMotionArtEnabled] = oldVal
            prefs.remove(legacyCanvasEnabled)
        }
        prefs[legacyCanvasSource]?.let { oldVal ->
            if (!prefs.contains(newMotionArtSource)) prefs[newMotionArtSource] = oldVal
            prefs.remove(legacyCanvasSource)
        }
        return prefs.toPreferences()
    }

    override suspend fun cleanUp() {}
}

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    produceMigrations = { listOf(LegacyMotionArtKeyMigrations) },
)

fun <T> preference(
    context: Context,
    key: Preferences.Key<T>,
    defaultValue: T,
) = ReadOnlyProperty<Any?, T> { _, _ -> context.dataStore[key] ?: defaultValue }

inline fun <reified T : Enum<T>> enumPreference(
    context: Context,
    key: Preferences.Key<String>,
    defaultValue: T,
) = ReadOnlyProperty<Any?, T> { _, _ -> context.dataStore[key].toEnum(defaultValue) }

@Volatile
@PublishedApi
internal var cachedPreferences: Preferences? = null

@Composable
fun <T> rememberPreference(
    key: Preferences.Key<T>,
    defaultValue: T,
): MutableState<T> {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val initialValue = remember(key) {
        val prefs = cachedPreferences
        if (prefs != null) prefs[key] ?: defaultValue else context.dataStore[key] ?: defaultValue
    }
    val state =
        remember(key) {
            context.dataStore.data
                .map { prefs ->
                    cachedPreferences = prefs
                    prefs[key] ?: defaultValue
                }
                .distinctUntilChanged()
        }.collectAsState(initialValue)

    return remember {
        object : MutableState<T> {
            override var value: T
                get() = state.value
                set(value) {
                    coroutineScope.launch {
                        context.dataStore.edit {
                            it[key] = value
                        }
                    }
                }

            override fun component1() = value

            override fun component2(): (T) -> Unit = { value = it }
        }
    }
}

@Composable
inline fun <reified T : Enum<T>> rememberEnumPreference(
    key: Preferences.Key<String>,
    defaultValue: T,
): MutableState<T> {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val initialValue = remember(key) {
        val prefs = cachedPreferences
        if (prefs != null) prefs[key].toEnum(defaultValue = defaultValue)
        else context.dataStore[key].toEnum(defaultValue = defaultValue)
    }
    val state =
        remember(key) {
            context.dataStore.data
                .map { prefs ->
                    cachedPreferences = prefs
                    prefs[key].toEnum(defaultValue = defaultValue)
                }
                .distinctUntilChanged()
        }.collectAsState(initialValue)

    return remember {
        object : MutableState<T> {
            override var value: T
                get() = state.value
                set(value) {
                    coroutineScope.launch {
                        context.dataStore.edit {
                            it[key] = value.name
                        }
                    }
                }

            override fun component1() = value

            override fun component2(): (T) -> Unit = { value = it }
        }
    }
}

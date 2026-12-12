package pushkar.chorus.music.utils

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * `~/.chorus/settings.preferences_pb`: the same file name and the same format as Android's
 * `files/datastore/settings.preferences_pb`, but a separate file.
 */
fun defaultDesktopSettingsFile(): File =
    File(System.getProperty("user.home"), ".chorus/settings.preferences_pb")

/**
 * Opens a settings store on [file]. DataStore allows only one active store per file in a
 * process, so production code uses [desktopSettings] instead of calling this directly.
 * [scope] is a parameter so tests can close the store and reopen the same file.
 */
fun createDesktopSettings(
    file: File = defaultDesktopSettingsFile(),
    scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
): DataStore<Preferences> {
    file.parentFile?.mkdirs()
    return PreferenceDataStoreFactory.create(scope = scope) { file }
}

/** The desktop app's single settings store (desktop counterpart of Android's `Context.dataStore`). */
val desktopSettings: DataStore<Preferences> by lazy { createDesktopSettings() }

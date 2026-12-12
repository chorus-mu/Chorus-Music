package pushkar.chorus.music.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import org.koin.core.module.dsl.onClose
import org.koin.core.module.dsl.withOptions
import org.koin.dsl.module
import pushkar.chorus.music.db.CommonDao
import pushkar.chorus.music.db.DesktopDatabase
import pushkar.chorus.music.db.createDesktopDatabase
import pushkar.chorus.music.db.daos.SpeedDialDao
import pushkar.chorus.music.db.defaultDesktopDatabaseFile
import pushkar.chorus.music.utils.desktopSettings
import java.io.File

/**
 * Desktop dependency graph (D5). Android does not use this: it keeps its Hilt modules in :app.
 *
 * Everything is a `single`, so the app has exactly one database and one settings store,
 * matching Android's @Singleton providers. Singles are created on first use, not at startup.
 *
 * [databaseFile] and [settings] are parameters so tests can point at temporary files.
 * Production keeps the defaults: `~/.chorus/song.db` and the one [desktopSettings] store
 * (DataStore allows only one active store per file).
 */
fun desktopModule(
    databaseFile: File = defaultDesktopDatabaseFile(),
    settings: () -> DataStore<Preferences> = { desktopSettings },
) = module {
    // closed by stopKoin() when the window closes
    single<DesktopDatabase> { createDesktopDatabase(databaseFile) } withOptions {
        onClose { it?.close() }
    }
    single<CommonDao> { get<DesktopDatabase>().commonDao() }
    single<SpeedDialDao> { get<DesktopDatabase>().speedDialDao() }
    single<DataStore<Preferences>> { settings() }
}

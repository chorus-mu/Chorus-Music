package pushkar.chorus.music.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.dsl.koinApplication
import pushkar.chorus.music.constants.ThumbnailCornerRadiusKey
import pushkar.chorus.music.db.CommonDao
import pushkar.chorus.music.db.DesktopDatabase
import pushkar.chorus.music.db.daos.SpeedDialDao
import pushkar.chorus.music.utils.createDesktopSettings
import pushkar.chorus.music.utils.get
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * D5a check: the desktop Koin graph builds, gives one shared instance of the database and
 * settings, opens a real database file, and closes it on shutdown.
 */
class DesktopModuleTest {
    private val dir: File = Files.createTempDirectory("chorus-koin-test").toFile()
    private val dbFile = File(dir, "song.db")
    private val settingsFile = File(dir, "settings.preferences_pb")
    private val settingsJob = Job()

    @AfterTest
    fun cleanup() {
        runBlocking { settingsJob.cancelAndJoin() }
        dir.deleteRecursively()
    }

    @Test
    fun graphResolvesSingletonsAndUsesRealFiles() = runBlocking {
        val app = koinApplication {
            modules(
                desktopModule(
                    databaseFile = dbFile,
                    settings = { createDesktopSettings(settingsFile, CoroutineScope(Dispatchers.IO + settingsJob)) },
                ),
            )
        }
        val koin = app.koin

        // One instance each, like Android's @Singleton providers.
        val db = koin.get<DesktopDatabase>()
        assertSame(db, koin.get<DesktopDatabase>())
        assertSame(koin.get<CommonDao>(), koin.get<CommonDao>())
        assertSame(koin.get<SpeedDialDao>(), koin.get<SpeedDialDao>())
        assertSame(koin.get<DataStore<Preferences>>(), koin.get<DataStore<Preferences>>())

        // The database really opens: a query runs against the new file.
        assertEquals(emptyList(), koin.get<SpeedDialDao>().getAll().first())
        assertTrue(dbFile.exists(), "database file created at the given path")

        // Settings go through the injected store.
        val settings = koin.get<DataStore<Preferences>>()
        settings.edit { it[ThumbnailCornerRadiusKey] = 8f }
        assertEquals(8f, settings[ThumbnailCornerRadiusKey])

        // Shutdown runs onClose (closes the database) without throwing.
        app.close()
    }
}

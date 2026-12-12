package pushkar.chorus.music.utils

import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import pushkar.chorus.music.constants.AlbumSortDescendingKey
import pushkar.chorus.music.constants.AlbumSortType
import pushkar.chorus.music.constants.AlbumSortTypeKey
import pushkar.chorus.music.constants.CipherLastUpdatedKey
import pushkar.chorus.music.constants.LastOpenedVersionCodeKey
import pushkar.chorus.music.constants.LocalSongsExcludedFoldersKey
import pushkar.chorus.music.constants.MixSortDescendingKey
import pushkar.chorus.music.constants.ThumbnailCornerRadiusKey
import pushkar.chorus.music.extensions.toEnum
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * D4c check: the desktop settings store writes Chorus's real keys to disk and reads them
 * back after the store is closed and the same file is opened again.
 */
class DesktopSettingsTest {
    private val dir: File = Files.createTempDirectory("chorus-settings-test").toFile()
    private val file = File(dir, "settings.preferences_pb")

    @AfterTest
    fun cleanup() {
        dir.deleteRecursively()
    }

    @Test
    fun valuesSurviveClosingAndReopeningTheFile() = runBlocking {
        // First session: write one key of every type.
        val firstJob = Job()
        val first = createDesktopSettings(file, CoroutineScope(Dispatchers.IO + firstJob))
        assertNull(first[ThumbnailCornerRadiusKey], "a new file has no values")
        first.edit {
            it[ThumbnailCornerRadiusKey] = 12.5f
            it[AlbumSortDescendingKey] = true
            it[AlbumSortTypeKey] = AlbumSortType.NAME.name
            it[LastOpenedVersionCodeKey] = 9
            it[CipherLastUpdatedKey] = 1_765_500_000_000L
            it[LocalSongsExcludedFoldersKey] = setOf("/music/a", "/music/b")
        }
        firstJob.cancelAndJoin() // closes the store, so the file can be opened again

        assertTrue(file.length() > 0, "settings were written to disk")

        // Second session on the same file: everything must still be there.
        val secondJob = Job()
        val second = createDesktopSettings(file, CoroutineScope(Dispatchers.IO + secondJob))
        assertEquals(12.5f, second[ThumbnailCornerRadiusKey])
        assertEquals(true, second[AlbumSortDescendingKey])
        assertEquals(AlbumSortType.NAME, second[AlbumSortTypeKey].toEnum(AlbumSortType.CREATE_DATE))
        assertEquals(9, second[LastOpenedVersionCodeKey])
        assertEquals(1_765_500_000_000L, second[CipherLastUpdatedKey])
        assertEquals(setOf("/music/a", "/music/b"), second[LocalSongsExcludedFoldersKey])
        secondJob.cancelAndJoin()
    }

    @Test
    fun mixAndAlbumSortDescendingShareOneStoredValue() = runBlocking {
        // Pins existing behavior (pre-existing bug, kept on purpose; see PROGRESS.md D4):
        // MixSortDescendingKey is stored under "albumSortDescending".
        assertEquals(AlbumSortDescendingKey.name, MixSortDescendingKey.name)
        val job = Job()
        val store = createDesktopSettings(file, CoroutineScope(Dispatchers.IO + job))
        store.edit { it[AlbumSortDescendingKey] = true }
        assertEquals(true, store[MixSortDescendingKey])
        job.cancelAndJoin()
    }
}

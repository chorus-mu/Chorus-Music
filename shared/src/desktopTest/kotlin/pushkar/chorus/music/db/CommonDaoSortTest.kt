package pushkar.chorus.music.db

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import pushkar.chorus.music.constants.AlbumSortType
import pushkar.chorus.music.constants.ArtistSongSortType
import pushkar.chorus.music.constants.ArtistSortType
import pushkar.chorus.music.constants.PlaylistSortType
import pushkar.chorus.music.constants.SongSortType
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * D6c2a check: the sort dispatchers moved into CommonDao run on the desktop database.
 * Every sort type and both directions: each picks a Flow query, which must run against the
 * desktop schema and return (an empty list on a new database).
 */
class CommonDaoSortTest {
    private val dir: File = Files.createTempDirectory("chorus-dao-test").toFile()
    private val db = createDesktopDatabase(File(dir, "song.db"))
    private val dao = db.commonDao()

    @AfterTest
    fun cleanup() {
        db.close()
        dir.deleteRecursively()
    }

    @Test
    fun everySortDispatcherRunsOnDesktop() = runBlocking {
        var runs = 0
        for (descending in listOf(false, true)) {
            for (type in SongSortType.entries) {
                assertTrue(dao.songs(type, descending).first().isEmpty(), "songs $type")
                assertTrue(dao.likedSongs(type, descending).first().isEmpty(), "likedSongs $type")
                assertTrue(dao.downloadedSongs(type, descending).first().isEmpty(), "downloadedSongs $type")
                assertTrue(dao.uploadedSongs(type, descending).first().isEmpty(), "uploadedSongs $type")
                runs += 4
            }
            for (type in ArtistSongSortType.entries) {
                assertTrue(dao.artistSongs("artist-id", type, descending).first().isEmpty(), "artistSongs $type")
                runs++
            }
            for (type in AlbumSortType.entries) {
                assertTrue(dao.albums(type, descending).first().isEmpty(), "albums $type")
                assertTrue(dao.albumsLiked(type, descending).first().isEmpty(), "albumsLiked $type")
                assertTrue(dao.albumsUploaded(type, descending).first().isEmpty(), "albumsUploaded $type")
                runs += 3
            }
            for (type in ArtistSortType.entries) {
                assertTrue(dao.artists(type, descending).first().isEmpty(), "artists $type")
                assertTrue(dao.artistsBookmarked(type, descending).first().isEmpty(), "artistsBookmarked $type")
                runs += 2
            }
            for (type in PlaylistSortType.entries) {
                assertTrue(dao.playlists(type, descending).first().isEmpty(), "playlists $type")
                runs++
            }
        }
        assertTrue(runs > 22, "all dispatchers called ($runs runs)")
    }
}

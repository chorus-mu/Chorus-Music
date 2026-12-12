package pushkar.chorus.music.db

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import pushkar.chorus.music.db.daos.SpeedDialDao
import kotlinx.coroutines.Dispatchers
import pushkar.chorus.music.db.entities.AlbumArtistMap
import pushkar.chorus.music.db.entities.AlbumEntity
import pushkar.chorus.music.db.entities.ArtistEntity
import pushkar.chorus.music.db.entities.BeatInfoEntity
import pushkar.chorus.music.db.entities.Event
import pushkar.chorus.music.db.entities.FormatEntity
import pushkar.chorus.music.db.entities.LyricsEntity
import pushkar.chorus.music.db.entities.PlayCountEntity
import pushkar.chorus.music.db.entities.PlaylistEntity
import pushkar.chorus.music.db.entities.PlaylistSongMap
import pushkar.chorus.music.db.entities.PlaylistSongMapPreview
import pushkar.chorus.music.db.entities.RelatedSongMap
import pushkar.chorus.music.db.entities.SearchHistory
import pushkar.chorus.music.db.entities.SetVideoIdEntity
import pushkar.chorus.music.db.entities.SongAlbumMap
import pushkar.chorus.music.db.entities.SongArtistMap
import pushkar.chorus.music.db.entities.SongEntity
import pushkar.chorus.music.db.entities.SortedSongAlbumMap
import pushkar.chorus.music.db.entities.SortedSongArtistMap
import pushkar.chorus.music.db.entities.SpeedDialItem
import java.io.File

/**
 * Desktop library database. Same tables and views as Android's InternalDatabase
 * (keep both lists in sync), but its own file and its own schema history starting at 1:
 * a new desktop install has no old data, so none of Android's 46 migrations apply.
 */
@Database(
    entities = [
        SongEntity::class,
        ArtistEntity::class,
        AlbumEntity::class,
        PlaylistEntity::class,
        SongArtistMap::class,
        SongAlbumMap::class,
        AlbumArtistMap::class,
        PlaylistSongMap::class,
        SearchHistory::class,
        FormatEntity::class,
        LyricsEntity::class,
        Event::class,
        RelatedSongMap::class,
        SetVideoIdEntity::class,
        PlayCountEntity::class,
        SpeedDialItem::class,
        BeatInfoEntity::class,
    ],
    views = [
        SortedSongArtistMap::class,
        SortedSongAlbumMap::class,
        PlaylistSongMapPreview::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class DesktopDatabase : RoomDatabase() {
    abstract fun commonDao(): CommonDao
    abstract fun speedDialDao(): SpeedDialDao
}

/** `~/.chorus/song.db`, separate from any Android data. */
fun defaultDesktopDatabaseFile(): File = File(System.getProperty("user.home"), ".chorus/song.db")

fun createDesktopDatabase(file: File = defaultDesktopDatabaseFile()): DesktopDatabase {
    file.parentFile?.mkdirs()
    return Room.databaseBuilder<DesktopDatabase>(name = file.absolutePath)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}

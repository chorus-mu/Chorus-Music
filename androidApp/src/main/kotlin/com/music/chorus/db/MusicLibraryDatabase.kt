package pushkar.chorus.music.db

import com.music.innertube.pages.AlbumPage
import com.music.innertube.pages.ArtistPage
import pushkar.chorus.music.db.entities.AlbumEntity
import pushkar.chorus.music.db.entities.ArtistEntity
import pushkar.chorus.music.db.entities.SongEntity


class MusicLibraryDatabase(
    private val database: MusicDatabase,
) : LibraryDatabase, CommonDao by database {
    override fun query(block: LibraryDatabase.() -> Unit) =
        database.query { block(this@MusicLibraryDatabase) }

    override fun transaction(block: LibraryDatabase.() -> Unit) =
        database.transaction { block(this@MusicLibraryDatabase) }

    override fun getArtistById(id: String): ArtistEntity? = database.getArtistById(id)

    override fun insert(albumPage: AlbumPage) = database.insert(albumPage)

    override fun update(album: AlbumEntity) = database.update(album)

    override fun update(
        artist: ArtistEntity,
        artistPage: ArtistPage,
    ) = database.update(artist, artistPage)

    override fun update(
        album: AlbumEntity,
        albumPage: AlbumPage,
        artists: List<ArtistEntity>?,
    ) = database.update(album, albumPage, artists)

    override fun delete(album: AlbumEntity) = database.delete(album)

    override fun update(artist: ArtistEntity) = database.update(artist)

    override fun update(song: SongEntity) = database.update(song)

    override fun insert(album: AlbumEntity): Long = database.insert(album)
}

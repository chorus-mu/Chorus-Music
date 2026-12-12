package pushkar.chorus.music.db

import com.music.innertube.pages.AlbumPage
import com.music.innertube.pages.ArtistPage
import pushkar.chorus.music.db.entities.AlbumEntity
import pushkar.chorus.music.db.entities.ArtistEntity
import pushkar.chorus.music.db.entities.SongEntity


interface LibraryDatabase : CommonDao {
    fun query(block: LibraryDatabase.() -> Unit)

    fun transaction(block: LibraryDatabase.() -> Unit)

    fun getArtistById(id: String): ArtistEntity?

    fun insert(albumPage: AlbumPage)

    fun update(album: AlbumEntity)

    fun update(
        artist: ArtistEntity,
        artistPage: ArtistPage,
    )

    fun update(
        album: AlbumEntity,
        albumPage: AlbumPage,
        artists: List<ArtistEntity>? = emptyList(),
    )

    fun delete(album: AlbumEntity)

    fun update(artist: ArtistEntity)

    fun update(song: SongEntity)

    fun insert(album: AlbumEntity): Long
}

package pushkar.chorus.music.db

import com.music.innertube.pages.AlbumPage
import com.music.innertube.pages.ArtistPage
import pushkar.chorus.music.db.entities.AlbumEntity
import pushkar.chorus.music.db.entities.ArtistEntity


interface LibraryDatabase : CommonDao {
    /** Runs [block] on the database's query executor. Errors are logged, not thrown. */
    fun query(block: LibraryDatabase.() -> Unit)

    /** Runs [block] in one transaction on the database's transaction executor. Errors are logged, not thrown. */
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
}

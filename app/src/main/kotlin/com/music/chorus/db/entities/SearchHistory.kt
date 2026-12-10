package pushkar.chorus.music.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem

@Entity(
    tableName = "search_history",
    indices = [
        Index(
            value = ["query"],
            unique = true,
        ),
    ],
)
data class SearchHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val query: String,
    @ColumnInfo(defaultValue = "NULL") val entityId: String? = null,
    @ColumnInfo(defaultValue = "NULL") val entityType: String? = null,
    @ColumnInfo(defaultValue = "NULL") val title: String? = null,
    @ColumnInfo(defaultValue = "NULL") val subtitle: String? = null,
    @ColumnInfo(defaultValue = "NULL") val thumbnailUrl: String? = null,
)

fun YTItem.toSearchHistory(): SearchHistory {
    val (type, sub) = when (this) {
        is SongItem -> "SONG" to artists.joinToString { it.name }
        is AlbumItem -> "ALBUM" to artists?.joinToString { it.name }.orEmpty()
        is ArtistItem -> "ARTIST" to ""
        is PlaylistItem -> "PLAYLIST" to (author?.name ?: "")
    }
    return SearchHistory(
        query = "entity:$type:$id",
        entityId = id,
        entityType = type,
        title = title,
        subtitle = sub,
        thumbnailUrl = thumbnail,
    )
}

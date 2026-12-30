package pushkar.chorus.music.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Cross-platform Chorus Portable Backup v2 schema shared across Android, Desktop
 * (Windows/macOS/Linux), and future iOS clients.
 * Intentionally excludes login cookies, tokens, and device-specific link secrets.
 */
object PortableBackupCodec {
    const val FORMAT = "chorus-backup"
    const val VERSION = 2
    const val ARCHIVE_ENTRY_JSON = "backup.json"
    const val THUMBNAILS_DIR = "playlist_thumbnails"

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        prettyPrint = true
    }
}

@Serializable
data class PortableTrack(
    val id: String,
    val title: String = "",
    val artists: List<String> = emptyList(),
    val duration: Long = 0L,
    val thumbnailUrl: String? = null,
)

@Serializable
data class PortableSpeedDialItem(
    val id: String,
    val kind: String = "song",
    val title: String = "",
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
)

@Serializable
data class PortablePlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val createdAt: Long = 0L,
    val thumbnailUrl: String? = null,
    val tracks: List<PortableTrack> = emptyList(),
)

@Serializable
data class PortableHistoryEntry(
    val videoId: String,
    val title: String = "",
    val artists: List<String> = emptyList(),
    val thumbnailUrl: String? = null,
    val playedAt: Long,
    val duration: Long = 0L,
)

@Serializable
data class PortableSettings(
    val autoplay: Boolean = true,
    val hideExplicit: Boolean = false,
    val hideVideoSongs: Boolean = false,
    val hideYoutubeShorts: Boolean = false,
    val syncDisplayName: String? = null,
    val syncServerUrl: String? = null,
    val immersiveMotionMorph: Boolean = false,
    val jammingVoiceNoiseCancel: Boolean = true,
    val jammingVoiceDuckMusic: Boolean = true,
    val jammingVoiceStartMuted: Boolean = false,
    val jammingVoiceAllowMembersSpeak: Boolean = true,
)

@Serializable
data class PortableBackup(
    val format: String = PortableBackupCodec.FORMAT,
    val version: Int = PortableBackupCodec.VERSION,
    val exportedAt: Long,
    val source: String,
    val settings: PortableSettings? = null,
    val likedSongs: List<PortableTrack> = emptyList(),
    val speedDial: List<PortableSpeedDialItem> = emptyList(),
    val playlists: List<PortablePlaylist> = emptyList(),
    val history: List<PortableHistoryEntry> = emptyList(),
)

@Serializable
data class ImportBackupStats(
    val likedSongsAdded: Int = 0,
    val playlistsAdded: Int = 0,
    val tracksAdded: Int = 0,
    val historyAdded: Int = 0,
    val speedDialAdded: Int = 0,
)

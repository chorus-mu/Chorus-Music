package pushkar.chorus.music.sync

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonElement
import kotlin.math.abs

object SyncJson {
    val codec: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        classDiscriminator = "type"
    }
}

@Serializable
data class SyncTrack(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnail: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("queued_by") val queuedBy: String? = null,
)

@Serializable
data class SyncUser(
    @SerialName("user_id") val userId: String,
    val username: String,
    @SerialName("is_host") val isHost: Boolean = false,
    @SerialName("is_connected") val isConnected: Boolean = true,
    val avatar: String? = null,
)

@Serializable
data class SyncRoomState(
    @SerialName("room_code") val roomCode: String = "",
    @SerialName("host_id") val hostId: String = "",
    val users: List<SyncUser> = emptyList(),
    @SerialName("current_track") val currentTrack: SyncTrack? = null,
    @SerialName("is_playing") val isPlaying: Boolean = false,
    @SerialName("position_ms") val positionMs: Long = 0L,
    @SerialName("last_update_ms") val lastUpdateMs: Long = 0L,
    val volume: Double = 1.0,
    val queue: List<SyncTrack> = emptyList(),
    @SerialName("require_approval") val requireApproval: Boolean = true,
) {
    fun livePositionMs(nowMs: Long): Long {
        var p = positionMs
        if (isPlaying && lastUpdateMs > 0L) {
            val elapsed = nowMs - lastUpdateMs
            if (elapsed > 0L) p += elapsed
        }
        return p.coerceAtLeast(0L)
    }
}

@Serializable
data class SyncSuggestion(
    val id: String,
    @SerialName("from_user_id") val fromUserId: String,
    @SerialName("from_username") val fromUsername: String,
    val track: SyncTrack,
)

@Serializable
enum class PlaybackKind {
    @SerialName("play") PLAY,
    @SerialName("pause") PAUSE,
    @SerialName("seek") SEEK,
    @SerialName("change_track") CHANGE_TRACK,
    @SerialName("sync_queue") SYNC_QUEUE,
    @SerialName("set_volume") SET_VOLUME,
}

@Serializable
data class LinkItem(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnail: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("queued_by") val queuedBy: String? = null,
    val queued: Boolean = false,
    @SerialName("queued_end") val queuedEnd: Boolean = false,
    @SerialName("queued_from") val queuedFrom: String? = null,
    val autoplay: Boolean = false,
)

@Serializable
data class LinkStatusPayload(
    val items: List<LinkItem> = emptyList(),
    val offset: Int = 0,
    val current: Int = 0,
    val shuffle: Boolean = false,
    val repeat: String = "off",
    val source: String? = null,
    val autoplay: Boolean? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@JsonClassDiscriminator("kind")
@Serializable
sealed interface RemoteAction {
    @Serializable @SerialName("play") data object Play : RemoteAction
    @Serializable @SerialName("pause") data object Pause : RemoteAction
    @Serializable @SerialName("next") data object Next : RemoteAction
    @Serializable @SerialName("previous") data object Previous : RemoteAction
    @Serializable @SerialName("seek") data class Seek(@SerialName("position_ms") val positionMs: Long) : RemoteAction
    @Serializable @SerialName("set_volume") data class SetVolume(val volume: Double) : RemoteAction
    @Serializable @SerialName("play_track") data class PlayTrack(val track: SyncTrack) : RemoteAction
    @Serializable @SerialName("play_tracks") data class PlayTracks(
        val tracks: List<SyncTrack>,
        val start: Int? = null,
        @SerialName("source_id") val sourceId: String? = null,
        @SerialName("source_name") val sourceName: String? = null,
        val shuffle: Boolean = false,
    ) : RemoteAction
    @Serializable @SerialName("play_index") data class PlayIndex(val index: Int, val id: String) : RemoteAction
    @Serializable @SerialName("remove") data class Remove(val index: Int, val id: String) : RemoteAction
    @Serializable @SerialName("move") data class Move(val from: Int, val to: Int) : RemoteAction
    @Serializable @SerialName("play_next") data class PlayNext(
        val tracks: List<SyncTrack>,
        val from: String? = null,
    ) : RemoteAction
    @Serializable @SerialName("add_to_queue") data class AddToQueue(
        val tracks: List<SyncTrack>,
        val from: String? = null,
    ) : RemoteAction
    @Serializable @SerialName("clear_queued") data object ClearQueued : RemoteAction
    @Serializable @SerialName("set_shuffle") data class SetShuffle(val on: Boolean) : RemoteAction
    @Serializable @SerialName("set_repeat") data class SetRepeat(val mode: String) : RemoteAction
    @Serializable @SerialName("set_autoplay") data class SetAutoplay(val on: Boolean) : RemoteAction
    @Serializable @SerialName("take_over") data object TakeOver : RemoteAction
}

@Serializable
sealed interface ClientMessage {
    @Serializable @SerialName("create_room")
    data class CreateRoom(
        val username: String,
        val avatar: String? = null,
        @SerialName("require_approval") val requireApproval: Boolean = true,
    ) : ClientMessage

    @Serializable @SerialName("join_room")
    data class JoinRoom(
        @SerialName("room_code") val roomCode: String,
        val username: String,
        val avatar: String? = null,
    ) : ClientMessage

    @Serializable @SerialName("set_require_approval")
    data class SetRequireApproval(
        @SerialName("require_approval") val requireApproval: Boolean,
    ) : ClientMessage

    @Serializable @SerialName("reconnect")
    data class Reconnect(@SerialName("session_token") val sessionToken: String) : ClientMessage

    @Serializable @SerialName("leave_room") data object LeaveRoom : ClientMessage
    @Serializable @SerialName("approve_join") data class ApproveJoin(@SerialName("user_id") val userId: String) : ClientMessage
    @Serializable @SerialName("reject_join") data class RejectJoin(@SerialName("user_id") val userId: String) : ClientMessage
    @Serializable @SerialName("kick_user") data class KickUser(@SerialName("user_id") val userId: String) : ClientMessage
    @Serializable @SerialName("transfer_host") data class TransferHost(@SerialName("user_id") val userId: String) : ClientMessage

    @Serializable @SerialName("playback")
    data class Playback(
        val kind: PlaybackKind,
        @SerialName("position_ms") val positionMs: Long = 0L,
        @SerialName("server_time_ms") val serverTimeMs: Long = 0L,
        @SerialName("play_at_ms") val playAtMs: Long = 0L,
        val track: SyncTrack? = null,
        val queue: List<SyncTrack>? = null,
        val playing: Boolean = false,
        val volume: Double = 0.0,
    ) : ClientMessage

    @Serializable @SerialName("suggest") data class Suggest(val track: SyncTrack) : ClientMessage
    @Serializable @SerialName("approve_suggestion") data class ApproveSuggestion(val id: String) : ClientMessage
    @Serializable @SerialName("reject_suggestion") data class RejectSuggestion(val id: String) : ClientMessage
    @Serializable @SerialName("chat") data class Chat(val text: String) : ClientMessage
    @Serializable @SerialName("request_sync") data object RequestSync : ClientMessage
    @Serializable @SerialName("ping") data object Ping : ClientMessage

    @Serializable @SerialName("join_link")
    data class JoinLink(
        val secret: String,
        @SerialName("device_id") val deviceId: String,
        val name: String,
    ) : ClientMessage

    @Serializable @SerialName("pair_start") data object PairStart : ClientMessage
    @Serializable @SerialName("pair_claim") data class PairClaim(val code: String) : ClientMessage

    @Serializable @SerialName("remote")
    data class Remote(
        val action: JsonElement,
        val to: String? = null,
    ) : ClientMessage

    @Serializable @SerialName("link_status")
    data class LinkStatus(val status: JsonElement) : ClientMessage
}

@Serializable
sealed interface ServerMessage {
    @Serializable @SerialName("room_created")
    data class RoomCreated(
        @SerialName("room_code") val roomCode: String,
        @SerialName("user_id") val userId: String,
        @SerialName("session_token") val sessionToken: String,
        val state: SyncRoomState,
    ) : ServerMessage

    @Serializable @SerialName("join_request")
    data class JoinRequest(
        @SerialName("user_id") val userId: String,
        val username: String,
        val avatar: String? = null,
    ) : ServerMessage

    @Serializable @SerialName("join_approved")
    data class JoinApproved(
        @SerialName("user_id") val userId: String,
        @SerialName("session_token") val sessionToken: String,
        val state: SyncRoomState,
    ) : ServerMessage

    @Serializable @SerialName("join_rejected") data class JoinRejected(val reason: String) : ServerMessage

    @Serializable @SerialName("reconnected")
    data class Reconnected(
        @SerialName("user_id") val userId: String,
        @SerialName("is_host") val isHost: Boolean,
        val state: SyncRoomState,
    ) : ServerMessage

    @Serializable @SerialName("user_joined") data class UserJoined(val user: SyncUser) : ServerMessage
    @Serializable @SerialName("user_left") data class UserLeft(@SerialName("user_id") val userId: String) : ServerMessage
    @Serializable @SerialName("user_disconnected") data class UserDisconnected(@SerialName("user_id") val userId: String) : ServerMessage
    @Serializable @SerialName("user_reconnected") data class UserReconnected(@SerialName("user_id") val userId: String) : ServerMessage
    @Serializable @SerialName("host_changed") data class HostChanged(@SerialName("host_id") val hostId: String) : ServerMessage

    @Serializable @SerialName("sync_playback")
    data class SyncPlayback(
        val kind: PlaybackKind,
        @SerialName("position_ms") val positionMs: Long = 0L,
        @SerialName("server_time_ms") val serverTimeMs: Long = 0L,
        @SerialName("play_at_ms") val playAtMs: Long = 0L,
        val track: SyncTrack? = null,
        val queue: List<SyncTrack>? = null,
        val playing: Boolean = false,
        val volume: Double = 0.0,
    ) : ServerMessage

    @Serializable @SerialName("sync_state") data class SyncState(val state: SyncRoomState) : ServerMessage
    @Serializable @SerialName("suggestion_received") data class SuggestionReceived(val suggestion: SyncSuggestion) : ServerMessage
    @Serializable @SerialName("suggestion_approved") data class SuggestionApproved(val id: String) : ServerMessage
    @Serializable @SerialName("suggestion_rejected") data class SuggestionRejected(val id: String, val reason: String = "") : ServerMessage
    @Serializable @SerialName("chat_message")
    data class ChatMessage(
        val id: String,
        @SerialName("user_id") val userId: String,
        val username: String,
        val avatar: String? = null,
        val text: String,
        @SerialName("sent_at_ms") val sentAtMs: Long = 0L,
    ) : ServerMessage
    @Serializable @SerialName("kicked") data class Kicked(val reason: String) : ServerMessage
    @Serializable @SerialName("error") data class Error(val code: String, val message: String) : ServerMessage
    @Serializable @SerialName("pong") data object Pong : ServerMessage

    @Serializable @SerialName("link_joined")
    data class LinkJoined(
        val state: SyncRoomState,
        val status: JsonElement? = null,
    ) : ServerMessage

    @Serializable @SerialName("pair_code")
    data class PairCode(
        val code: String,
        @SerialName("expires_in_s") val expiresInS: Int,
    ) : ServerMessage

    @Serializable @SerialName("paired") data class Paired(val secret: String) : ServerMessage

    @Serializable @SerialName("remote")
    data class Remote(
        val from: String,
        val action: JsonElement,
    ) : ServerMessage

    @Serializable @SerialName("link_status")
    data class LinkStatus(val status: JsonElement) : ServerMessage
}

/** Deterministic avatar fallback badge (initials + ARGB hex color) for users without a PFP URL. */
data class AvatarBadge(val initials: String, val colorArgb: Long)

private val AVATAR_PALETTE = longArrayOf(
    0xFF6366F1L, // indigo
    0xFFEC4899L, // pink
    0xFF14B8A6L, // teal
    0xFFF59E0BL, // amber
    0xFF8B5CF6L, // violet
    0xFF0EA5E9L, // sky
    0xFF10B981L, // emerald
    0xFFEF4444L, // rose
)

fun initialsAndColorFor(name: String, seed: String = name): AvatarBadge {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val initials = when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
    val idx = abs(seed.hashCode()) % AVATAR_PALETTE.size
    return AvatarBadge(initials = initials, colorArgb = AVATAR_PALETTE[idx])
}

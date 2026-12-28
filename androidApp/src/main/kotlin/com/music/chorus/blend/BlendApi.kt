package pushkar.chorus.music.blend

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.ArtistEntity
import pushkar.chorus.music.db.entities.PlaylistEntity
import pushkar.chorus.music.db.entities.PlaylistSongMap
import pushkar.chorus.music.db.entities.SongArtistMap
import pushkar.chorus.music.db.entities.SongEntity
import pushkar.chorus.music.sync.DEFAULT_SYNC_SERVER_URL
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Global event bus for incoming `chorus://blend/<token>` and verified App Link intents.
 */
object BlendEventBus {
    val pendingInviteToken = MutableStateFlow<String?>(null)
}

/**
 * Atomic file-per-Blend local store + lightweight identity/seen-state prefs.
 * Replaces the old single flat SharedPreferences JSON blob.
 */
object BlendStore {
    private const val PREFS = "chorus_blend"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_AVATAR_URL = "avatar_url"
    private const val KEY_ACTIVE_TOKEN = "active_token"
    private const val KEY_MEMBER_TOKENS = "member_tokens_map"
    private const val KEY_SEEN_REFRESH = "seen_refresh_map"
    private const val KEY_PALETTE_MAP = "blend_palette_map"
    private const val BLEND_DIR = "chorus_blends"
    const val PALETTE_COUNT = 10

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun blendDir(context: Context): File = File(context.filesDir, BLEND_DIR).apply { mkdirs() }

    private fun blendFile(context: Context, token: String): File =
        File(blendDir(context), "${token.trim().lowercase().replace(Regex("[^a-f0-9]"), "")}.json")

    fun getOrAssignPaletteIndex(context: Context, token: String): Int {
        val clean = token.trim().lowercase()
        val p = prefs(context)
        val map = runCatching { JSONObject(p.getString(KEY_PALETTE_MAP, "{}") ?: "{}") }.getOrDefault(JSONObject())
        if (map.has(clean)) return map.optInt(clean, 0).mod(PALETTE_COUNT)
        val usedCounts = IntArray(PALETTE_COUNT)
        val keys = map.keys()
        while (keys.hasNext()) {
            val idx = map.optInt(keys.next(), -1)
            if (idx in 0 until PALETTE_COUNT) usedCounts[idx]++
        }
        val seed = abs(clean.hashCode())
        var chosen = (0 until PALETTE_COUNT).firstOrNull { usedCounts[(seed + it) % PALETTE_COUNT] == 0 }
            ?.let { (seed + it) % PALETTE_COUNT }
        if (chosen == null) {
            chosen = (0 until PALETTE_COUNT).minByOrNull { usedCounts[(seed + it) % PALETTE_COUNT] }
                ?.let { (seed + it) % PALETTE_COUNT } ?: 0
        }
        map.put(clean, chosen)
        p.edit().putString(KEY_PALETTE_MAP, map.toString()).apply()
        return chosen
    }

    fun getOrCreateUserId(context: Context): String {
        val p = prefs(context)
        val existing = p.getString(KEY_USER_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val id = "u_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        p.edit().putString(KEY_USER_ID, id).apply()
        return id
    }

    fun getDisplayName(context: Context): String = prefs(context).getString(KEY_DISPLAY_NAME, "") ?: ""

    fun setDisplayName(context: Context, name: String) {
        prefs(context).edit().putString(KEY_DISPLAY_NAME, name.trim().take(48)).apply()
    }

    fun getAvatarUrl(context: Context): String? =
        prefs(context).getString(KEY_AVATAR_URL, null)?.takeIf { it.isNotBlank() }

    fun setAvatarUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_AVATAR_URL, url.trim()).apply()
    }

    fun getActiveToken(context: Context): String? =
        prefs(context).getString(KEY_ACTIVE_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun setActiveToken(context: Context, token: String?) {
        prefs(context).edit().putString(KEY_ACTIVE_TOKEN, token?.trim()).apply()
    }

    fun getMemberToken(context: Context, token: String): String? {
        val map = runCatching { JSONObject(prefs(context).getString(KEY_MEMBER_TOKENS, "{}") ?: "{}") }.getOrNull()
        return map?.optString(token.trim().lowercase())?.takeIf { it.isNotBlank() }
    }

    fun saveMemberToken(context: Context, token: String, memberToken: String) {
        if (memberToken.isBlank()) return
        val p = prefs(context)
        val map = runCatching { JSONObject(p.getString(KEY_MEMBER_TOKENS, "{}") ?: "{}") }.getOrDefault(JSONObject())
        map.put(token.trim().lowercase(), memberToken.trim())
        p.edit().putString(KEY_MEMBER_TOKENS, map.toString()).apply()
    }

    fun hasUnseenStory(context: Context, blend: BlendResult): Boolean {
        val map = runCatching { JSONObject(prefs(context).getString(KEY_SEEN_REFRESH, "{}") ?: "{}") }.getOrNull()
        val seen = map?.optInt(blend.token.trim().lowercase(), 0) ?: 0
        return blend.isReady && blend.refreshCount > seen
    }

    fun markStorySeen(context: Context, token: String, refreshCount: Int) {
        val p = prefs(context)
        val map = runCatching { JSONObject(p.getString(KEY_SEEN_REFRESH, "{}") ?: "{}") }.getOrDefault(JSONObject())
        map.put(token.trim().lowercase(), refreshCount)
        p.edit().putString(KEY_SEEN_REFRESH, map.toString()).apply()
        _version.value += 1
    }

    fun saveCachedBlend(context: Context, rawJson: String, token: String, memberToken: String? = null) {
        val clean = token.trim().lowercase()
        val file = blendFile(context, clean)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        val _ = runCatching {
            tmp.writeText(rawJson)
            if (!tmp.renameTo(file)) {
                file.writeText(rawJson)
                tmp.delete()
            }
        }
        if (!memberToken.isNullOrBlank()) {
            saveMemberToken(context, clean, memberToken)
        }
        prefs(context).edit().putString(KEY_ACTIVE_TOKEN, clean).apply()
        getOrAssignPaletteIndex(context, clean)
        _version.value += 1
    }

    fun loadCachedBlend(context: Context, token: String? = null): BlendResult? {
        val target = token?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: getActiveToken(context) ?: return null
        val file = blendFile(context, target)
        if (file.exists()) {
            return runCatching { BlendApi.parseBlendResponse(JSONObject(file.readText())) }.getOrNull()
        }
        return null
    }

    fun listCachedBlends(context: Context): List<BlendResult> {
        val files = blendDir(context).listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching { BlendApi.parseBlendResponse(JSONObject(file.readText())) }.getOrNull()
        }.sortedByDescending { it.story.lastUpdatedAt }
    }

    fun deleteCachedBlend(context: Context, token: String) {
        val clean = token.trim().lowercase()
        val _ = runCatching { blendFile(context, clean).delete() }
        val p = prefs(context)
        val mtMap = runCatching { JSONObject(p.getString(KEY_MEMBER_TOKENS, "{}") ?: "{}") }.getOrDefault(JSONObject())
        mtMap.remove(clean)
        val seenMap = runCatching { JSONObject(p.getString(KEY_SEEN_REFRESH, "{}") ?: "{}") }.getOrDefault(JSONObject())
        seenMap.remove(clean)
        val edit = p.edit()
            .putString(KEY_MEMBER_TOKENS, mtMap.toString())
            .putString(KEY_SEEN_REFRESH, seenMap.toString())
        if (getActiveToken(context)?.equals(clean, ignoreCase = true) == true) {
            edit.remove(KEY_ACTIVE_TOKEN)
        }
        edit.apply()
        _version.value += 1
    }

    fun clearActiveBlend(context: Context) {
        getActiveToken(context)?.let { deleteCachedBlend(context, it) }
    }
}

/**
 * Authenticated HTTP client for the upgraded Chorus Blend REST endpoints backed by `BlendDO`.
 */
object BlendApi {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val baseUrl: String by lazy {
        DEFAULT_SYNC_SERVER_URL
            .replaceFirst("^wss://".toRegex(), "https://")
            .replaceFirst("^ws://".toRegex(), "http://")
            .replaceFirst("/ws$".toRegex(), "")
            .trimEnd('/')
    }

    private fun Request.Builder.withMemberAuth(context: Context, token: String?): Request.Builder {
        if (!token.isNullOrBlank()) {
            BlendStore.getMemberToken(context, token)?.let { bearer ->
                header("Authorization", "Bearer $bearer")
            }
        }
        return this
    }

    suspend fun createBlend(context: Context, snapshot: TasteSnapshot): Result<BlendResult> {
        val account = com.music.chorus.auth.ChorusAccountManager.observeActiveAccount(context).firstOrNull()
        if (account == null || account.username.isBlank()) {
            return Result.failure(IllegalStateException("A Chorus account is required to create a Blend."))
        }
        return postBlend(context, "$baseUrl/blend/create?viewerId=${snapshot.userId}", snapshot, token = null, useSessionAuth = true)
    }

    suspend fun joinBlend(context: Context, inviteCodeOrToken: String, snapshot: TasteSnapshot): Result<BlendResult> {
        val account = com.music.chorus.auth.ChorusAccountManager.observeActiveAccount(context).firstOrNull()
        if (account == null || account.username.isBlank()) {
            return Result.failure(IllegalStateException("A Chorus account is required to join a Blend."))
        }
        return postBlend(context, "$baseUrl/blend/${inviteCodeOrToken.trim().lowercase()}/join?viewerId=${snapshot.userId}", snapshot, token = null, useSessionAuth = true)
    }

    suspend fun syncBlend(context: Context, token: String, snapshot: TasteSnapshot, force: Boolean = false): Result<BlendResult> {
        val qs = if (force) "viewerId=${snapshot.userId}&force=1" else "viewerId=${snapshot.userId}"
        return postBlend(context, "$baseUrl/blend/${token.trim().lowercase()}/sync?$qs", snapshot, token = token)
    }

    suspend fun rotateInviteLink(context: Context, token: String): Result<BlendResult> = withContext(Dispatchers.IO) {
        runCatching {
            val viewerId = currentUserId(context)
            val req = Request.Builder()
                .url("$baseUrl/blend/${token.trim().lowercase()}/invite/rotate?viewerId=$viewerId")
                .withMemberAuth(context, token)
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) error(friendlyHttpError(resp.code, body))
                val parsed = parseBlendResponse(JSONObject(body))
                BlendStore.saveCachedBlend(context, body, parsed.token, parsed.memberToken)
                parsed
            }
        }
    }

    suspend fun renameBlend(context: Context, token: String, title: String): Result<BlendResult> = withContext(Dispatchers.IO) {
        runCatching {
            val viewerId = currentUserId(context)
            val payload = JSONObject().put("title", title.trim().take(60)).toString()
            val req = Request.Builder()
                .url("$baseUrl/blend/${token.trim().lowercase()}/rename?viewerId=$viewerId")
                .withMemberAuth(context, token)
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) error(friendlyHttpError(resp.code, body))
                val parsed = parseBlendResponse(JSONObject(body))
                BlendStore.saveCachedBlend(context, body, parsed.token, parsed.memberToken)
                parsed
            }
        }
    }

    suspend fun syncIfStale(
        context: Context,
        database: MusicDatabase,
        token: String,
        maxAgeMs: Long = 12L * 60L * 60L * 1000L,
    ): BlendResult? {
        val cached = BlendStore.loadCachedBlend(context, token)
        if (cached != null && System.currentTimeMillis() - cached.story.lastUpdatedAt < maxAgeMs) {
            if (cached.isReady) { val _ = runCatching { ensureLocalPlaylist(database, cached) } }
            return cached
        }
        val snapshot = buildLocalSnapshot(context, database)
        return syncBlend(context, token, snapshot).onSuccess { fresh ->
            if (fresh.isReady) { val _ = runCatching { ensureLocalPlaylist(database, fresh) } }
        }.getOrNull() ?: cached
    }

    /** Silently keeps every cached Blend playlist fresh based on recent listening activity. */
    suspend fun syncAllStaleBlends(
        context: Context,
        database: MusicDatabase,
        maxAgeMs: Long = 12L * 60L * 60L * 1000L,
    ) = withContext(Dispatchers.IO) {
        val tokens = buildSet {
            BlendStore.getActiveToken(context)?.let(::add)
            BlendStore.listCachedBlends(context).forEach { if (it.token.isNotBlank()) add(it.token) }
        }
        if (tokens.isEmpty()) return@withContext
        val snapshot = runCatching { buildLocalSnapshot(context, database) }.getOrNull()
        for (token in tokens) {
            val _ = runCatching {
                val cached = BlendStore.loadCachedBlend(context, token)
                if (cached != null && cached.isReady) {
                    ensureLocalPlaylist(database, cached)
                }
                val isStale = cached == null || System.currentTimeMillis() - cached.story.lastUpdatedAt >= maxAgeMs
                if (isStale && snapshot != null && snapshot.topTracks.isNotEmpty()) {
                    syncBlend(context, token, snapshot).onSuccess { fresh ->
                        if (fresh.isReady) ensureLocalPlaylist(database, fresh)
                    }
                }
            }
        }
    }

    fun extractInviteCode(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val pathMatch = Regex("""(?:https?://[^/\s]+/(?:b|blend(?:/invite)?)/|chorus://blend/)([a-f0-9]{16,32}(?:-[a-f0-9]{8})?)""", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (pathMatch != null) return pathMatch.groupValues[1].lowercase()
        val rawMatch = Regex("""^([a-f0-9]{16,32}(?:-[a-f0-9]{8})?)$""", RegexOption.IGNORE_CASE)
            .find(trimmed)
        return rawMatch?.groupValues?.get(1)?.lowercase()
    }

    private fun friendlyHttpError(code: Int, body: String): String {
        val errCode = runCatching { JSONObject(body).optString("error") }.getOrDefault("")
        return when {
            code == 410 || errCode == "invite_expired" -> "This Blend invite code has expired. Ask a member for a fresh code."
            code == 409 || errCode == "blend_full" -> "This Blend is full (10/10 members)."
            code == 401 || errCode == "unauthorized" -> "Unable to verify Blend membership. Please rejoin."
            code == 404 || errCode == "not_found" -> "This Blend code is invalid or was removed."
            else -> "Could not connect to Blend (HTTP $code)."
        }
    }

    suspend fun getBlend(codeOrToken: String, viewerId: String? = null): Result<BlendResult> = withContext(Dispatchers.IO) {
        runCatching {
            val qs = if (!viewerId.isNullOrBlank()) "?viewerId=$viewerId" else ""
            val req = Request.Builder()
                .url("$baseUrl/blend/${codeOrToken.trim().lowercase()}$qs")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) error(friendlyHttpError(resp.code, body))
                parseBlendResponse(JSONObject(body))
            }
        }
    }

    suspend fun leaveBlend(context: Context, token: String, database: MusicDatabase? = null): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = currentUserId(context)
            val req = Request.Builder()
                .url("$baseUrl/blend/${token.trim().lowercase()}/leave?userId=$uid")
                .withMemberAuth(context, token)
                .delete()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 404) {
                    error(friendlyHttpError(resp.code, resp.body.string()))
                }
            }
            BlendStore.deleteCachedBlend(context, token)
            if (database != null) {
                val playlistId = "chorus_blend_${token.trim().lowercase()}"
                database.transaction {
                    clearPlaylist(playlistId)
                    getPlaylistByIdBlocking(playlistId)?.playlist?.let { delete(it) }
                }
            }
        }
    }

    private suspend fun postBlend(
        context: Context,
        url: String,
        snapshot: TasteSnapshot,
        token: String?,
        useSessionAuth: Boolean = false,
    ): Result<BlendResult> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("snapshot", snapshotToJson(snapshot)).toString()
            val builder = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(jsonMediaType))
            if (useSessionAuth) {
                val sessionToken = com.music.chorus.auth.ChorusAccountManager.getSessionToken(context)
                    ?: error("Please sign in to your Chorus account to continue.")
                builder.header("Authorization", "Bearer $sessionToken")
            } else {
                builder.withMemberAuth(context, token)
            }
            val req = builder.build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) error(friendlyHttpError(resp.code, body))
                val parsed = parseBlendResponse(JSONObject(body))
                BlendStore.saveCachedBlend(context, body, parsed.token, parsed.memberToken)
                parsed
            }
        }
    }

    /** Copies selected tracks OUT of a Blend into a user's personal playlist (Blends themselves are strictly read-only). */
    suspend fun copyTracksToPlaylist(
        database: MusicDatabase,
        targetPlaylistId: String,
        tracks: List<BlendTrack>,
    ): Int = withContext(Dispatchers.IO) {
        var added = 0
        database.transaction {
            val existing = getPlaylistByIdBlocking(targetPlaylistId) ?: return@transaction
            val startPos = existing.songCount
            tracks.distinctBy { it.track.id }.forEachIndexed { idx, bt ->
                ensureSongAndArtist(bt.track)
                insert(
                    PlaylistSongMap(
                        playlistId = targetPlaylistId,
                        songId = bt.track.id,
                        position = startPos + idx,
                    )
                )
                added++
            }
            update(existing.playlist.copy(lastUpdateTime = LocalDateTime.now()))
        }
        added
    }

    /** Creates a brand-new personal playlist containing selected songs from a Blend. */
    suspend fun createPersonalPlaylistFromBlend(
        database: MusicDatabase,
        name: String,
        tracks: List<BlendTrack>,
    ): String = withContext(Dispatchers.IO) {
        val now = LocalDateTime.now()
        val newId = "LP_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        database.transaction {
            insert(
                PlaylistEntity(
                    id = newId,
                    name = name.trim().ifBlank { "From Blend" },
                    createdAt = now,
                    lastUpdateTime = now,
                    isEditable = true,
                    bookmarkedAt = now,
                    isLocal = true,
                    thumbnailUrl = tracks.firstOrNull()?.track?.thumbnail,
                )
            )
            tracks.distinctBy { it.track.id }.forEachIndexed { idx, bt ->
                ensureSongAndArtist(bt.track)
                insert(PlaylistSongMap(playlistId = newId, songId = bt.track.id, position = idx))
            }
        }
        newId
    }

    /** Upserts a ready (2+ member) Blend as a read-only bookmarked Room playlist so it appears in Library → Playlists. */
    suspend fun ensureLocalPlaylist(database: MusicDatabase, blend: BlendResult): String =
        withContext(Dispatchers.IO) {
            val playlistId = "chorus_blend_${blend.token}"
            if (!blend.isReady) return@withContext playlistId
            val uniqueTracks = blend.tracks.distinctBy { it.track.id }
            val coverThumb = uniqueTracks.firstOrNull()?.track?.thumbnail
            val now = LocalDateTime.now()
            database.transaction {
                val existing = getPlaylistByIdBlocking(playlistId)
                if (existing == null) {
                    insert(
                        PlaylistEntity(
                            id = playlistId,
                            name = blend.playlistTitle,
                            browseId = "BLEND:${blend.token}",
                            createdAt = now,
                            lastUpdateTime = now,
                            isEditable = false,
                            bookmarkedAt = now,
                            remoteSongCount = uniqueTracks.size,
                            thumbnailUrl = coverThumb,
                            isLocal = true,
                        )
                    )
                } else {
                    update(
                        existing.playlist.copy(
                            name = blend.playlistTitle,
                            browseId = "BLEND:${blend.token}",
                            lastUpdateTime = now,
                            bookmarkedAt = existing.playlist.bookmarkedAt ?: now,
                            remoteSongCount = uniqueTracks.size,
                            thumbnailUrl = coverThumb ?: existing.playlist.thumbnailUrl,
                            isEditable = false,
                            isLocal = true,
                        )
                    )
                }
                clearPlaylist(playlistId)
                uniqueTracks.forEachIndexed { idx, bt ->
                    ensureSongAndArtist(bt.track)
                    insert(PlaylistSongMap(playlistId = playlistId, songId = bt.track.id, position = idx))
                }
            }
            playlistId
        }

    private fun MusicDatabase.ensureSongAndArtist(t: TasteTrack) {
        if (getSongByIdBlocking(t.id) == null) {
            insert(
                SongEntity(
                    id = t.id,
                    title = t.title,
                    thumbnailUrl = t.thumbnail,
                    duration = ((t.durationMs ?: 0L) / 1000L).toInt(),
                )
            )
        }
        if (t.artist.isNotBlank()) {
            val artistId = t.artistId?.takeIf { it.isNotBlank() }
                ?: "BA_${abs(t.artist.trim().lowercase().hashCode()).toString(16)}"
            if (getArtistById(artistId) == null) {
                insert(ArtistEntity(id = artistId, name = t.artist.trim(), isLocal = true))
            }
            val _ = runCatching {
                insert(SongArtistMap(songId = t.id, artistId = artistId, position = 0))
            }
        }
    }

    private suspend fun currentUserId(context: Context): String {
        val chorusAcct = runCatching {
            com.music.chorus.auth.ChorusAccountManager.observeActiveAccount(context).first()
        }.getOrNull()
        if (chorusAcct != null && chorusAcct.userId.isNotBlank()) return chorusAcct.userId
        val syncCfg = runCatching { com.music.chorus.sync.SyncPreferences.getOrCreate(context) }.getOrNull()
        return syncCfg?.deviceId?.takeIf { it.isNotBlank() } ?: BlendStore.getOrCreateUserId(context)
    }

    suspend fun buildLocalSnapshot(
        context: Context,
        database: MusicDatabase,
        displayNameOverride: String? = null,
    ): TasteSnapshot = withContext(Dispatchers.IO) {
        val identity = runCatching {
            com.music.chorus.auth.ChorusAccountManager.observeIdentity(context).first()
        }.getOrNull()
        val syncCfg = runCatching { com.music.chorus.sync.SyncPreferences.getOrCreate(context) }.getOrNull()
        val userId = identity?.userId?.takeIf { it.isNotBlank() }
            ?: syncCfg?.deviceId?.takeIf { it.isNotBlank() }
            ?: BlendStore.getOrCreateUserId(context)
        val displayName = displayNameOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: identity?.displayName?.takeIf { it.isNotBlank() }
            ?: BlendStore.getDisplayName(context).ifBlank { syncCfg?.displayName ?: "You" }
        val avatar = identity?.avatarUrl?.takeIf { it.isNotBlank() }
            ?: BlendStore.getAvatarUrl(context)
            ?: syncCfg?.avatarUrl?.takeIf { it.isNotBlank() }

        val liked = runCatching { database.likedSongsByPlayTimeAsc().first() }.getOrDefault(emptyList()).asReversed()
        val likedIds = liked.mapTo(HashSet()) { it.id }

        // Primary source for signed-in Chorus accounts: real listening data from AccountStatsStore.
        val acctUserId = identity?.userId?.takeIf { it.isNotBlank() }
        val accountTopSongs = if (acctUserId != null) {
            runCatching {
                com.music.chorus.auth.AccountStatsStore.getTopSongs(context, acctUserId, limit = 50)
            }.getOrDefault(emptyList())
        } else emptyList()
        val accountTopArtists = if (acctUserId != null) {
            runCatching {
                com.music.chorus.auth.AccountStatsStore.getTopArtists(context, acctUserId, limit = 30)
            }.getOrDefault(emptyList())
        } else emptyList()

        val all = if (accountTopSongs.size + liked.size < 35) {
            runCatching { database.allSongs().first() }.getOrDefault(emptyList())
        } else emptyList()

        val maxAccountPlays = (accountTopSongs.maxOfOrNull { it.playCount } ?: 1).coerceAtLeast(1)
        val accountTracks = accountTopSongs.map { item ->
            TasteTrack(
                id = item.key,
                title = item.title,
                artist = item.subtitle.ifBlank { "Unknown" },
                artistId = null,
                thumbnail = item.thumbnailUrl,
                durationMs = null,
                weight = (0.4f + 0.6f * (item.playCount.toFloat() / maxAccountPlays)).coerceIn(0.4f, 1f),
                playCount7d = item.playCount,
                playCount30d = item.playCount,
                isLiked = item.key in likedIds,
                lastPlayedAt = null,
            )
        }
        val accountTrackIds = accountTracks.mapTo(HashSet()) { it.id }

        val mergedSongs = (liked + all).distinctBy { it.id }.filter { it.id !in accountTrackIds }
        val maxIdx = (mergedSongs.size - 1).coerceAtLeast(1)
        val fallbackTracks = mergedSongs.mapIndexed { idx, s ->
            val artist = s.artists.firstOrNull()
            val lastPlayedMs = s.song.dateModified?.toInstant(ZoneOffset.UTC)?.toEpochMilli()
            TasteTrack(
                id = s.id,
                title = s.song.title,
                artist = s.artists.joinToString(", ") { it.name }.ifBlank { "Unknown" },
                artistId = artist?.id,
                thumbnail = s.song.thumbnailUrl,
                durationMs = if (s.song.duration > 0) s.song.duration * 1000L else null,
                weight = (1f - (idx.toFloat() / maxIdx) * 0.65f).coerceIn(0.25f, 1f),
                playCount7d = if (idx < 10) 4 else if (idx < 25) 2 else 1,
                playCount30d = ((mergedSongs.size - idx) / 4).coerceAtLeast(1),
                isLiked = s.id in likedIds,
                lastPlayedAt = lastPlayedMs,
            )
        }
        val topTracks = (accountTracks + fallbackTracks).take(50)

        val topArtists = if (accountTopArtists.isNotEmpty()) {
            val maxPlays = (accountTopArtists.maxOfOrNull { it.playCount } ?: 1).coerceAtLeast(1)
            accountTopArtists.map { a ->
                TasteArtist(
                    id = a.key.lowercase(),
                    name = a.title,
                    thumbnail = a.thumbnailUrl,
                    weight = (0.35f + 0.65f * (a.playCount.toFloat() / maxPlays)).coerceIn(0.35f, 1f),
                )
            }
        } else {
            val dbArtists = runCatching { database.artistsByPlayTimeAsc().first() }.getOrDefault(emptyList()).asReversed()
            val artistMax = (dbArtists.size.coerceAtMost(30) - 1).coerceAtLeast(1)
            dbArtists.take(30).mapIndexed { idx, a ->
                TasteArtist(
                    id = a.id,
                    name = a.artist.name,
                    thumbnail = a.artist.thumbnailUrl,
                    weight = (1f - (idx.toFloat() / artistMax) * 0.6f).coerceIn(0.25f, 1f),
                )
            }.ifEmpty {
                topTracks
                    .groupBy { it.artist.lowercase() }
                    .entries
                    .sortedByDescending { it.value.size }
                    .take(20)
                    .map { (_, tracks) ->
                        val first = tracks.first()
                        TasteArtist(
                            id = first.artistId ?: first.artist.lowercase(),
                            name = first.artist,
                            thumbnail = first.thumbnail,
                            weight = (tracks.size.toFloat() / 4f).coerceIn(0.3f, 1f),
                        )
                    }
            }
        }

        TasteSnapshot(
            userId = userId,
            displayName = displayName,
            avatar = avatar,
            topTracks = topTracks,
            topArtists = topArtists,
        )
    }

    private fun snapshotToJson(s: TasteSnapshot): JSONObject {
        val tracks = JSONArray()
        s.topTracks.take(60).forEach { t ->
            tracks.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artist", t.artist)
                    t.artistId?.let { put("artistId", it) }
                    t.thumbnail?.let { put("thumbnail", it) }
                    t.durationMs?.let { put("durationMs", it) }
                    put("weight", t.weight.toDouble())
                    t.playCount7d?.let { put("playCount7d", it) }
                    t.playCount30d?.let { put("playCount30d", it) }
                    t.isLiked?.let { put("isLiked", it) }
                    t.lastPlayedAt?.let { put("lastPlayedAt", it) }
                    t.skipPenalty?.let { put("skipPenalty", it.toDouble()) }
                }
            )
        }
        val artists = JSONArray()
        s.topArtists.take(35).forEach { a ->
            artists.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("name", a.name)
                    a.thumbnail?.let { put("thumbnail", it) }
                    put("weight", a.weight.toDouble())
                }
            )
        }
        return JSONObject().apply {
            put("userId", s.userId)
            put("displayName", s.displayName)
            s.avatar?.let { put("avatar", it) }
            put("topTracks", tracks)
            put("topArtists", artists)
        }
    }

    internal fun parseBlendResponse(json: JSONObject): BlendResult {
        val token = json.optString("token")
        val inviteCode = json.optString("inviteCode").ifBlank { token }
        val deepLink = json.optString("deepLink").ifBlank { "chorus://blend/$inviteCode" }
        val inviteLink = json.optString("inviteLink").ifBlank { "$baseUrl/b/$inviteCode" }
        val inviteExpiresAt = json.optLong("inviteExpiresAt", 0L)
        val maxMembers = json.optInt("maxMembers", 10)
        val membersArr = json.optJSONArray("members") ?: JSONArray()
        val members = buildList {
            for (i in 0 until membersArr.length()) {
                val m = membersArr.optJSONObject(i) ?: continue
                add(
                    BlendMember(
                        userId = m.optString("userId"),
                        displayName = m.optString("displayName").ifBlank { "Listener" },
                        avatar = m.optString("avatar").takeIf { it.isNotBlank() },
                        updatedAt = m.optLong("updatedAt", 0L),
                        joinedAt = m.optLong("joinedAt", 0L),
                        matchToViewerPct = if (m.has("matchToViewerPct") && !m.isNull("matchToViewerPct")) m.optInt("matchToViewerPct") else null,
                    )
                )
            }
        }
        val playlistTitle = json.optString("playlistTitle")
            .ifBlank { ChorusBlendEngine.formatBlendTitle(members.map { it.displayName }) }

        val tracksArr = json.optJSONArray("tracks") ?: JSONArray()
        val tracks = buildList {
            for (i in 0 until tracksArr.length()) {
                val t = tracksArr.optJSONObject(i) ?: continue
                add(parseBlendTrack(t))
            }
        }

        val storyObj = json.optJSONObject("story") ?: JSONObject()
        val breakdownObj = storyObj.optJSONObject("breakdown")
        val breakdown = BlendBreakdown(
            artistPct = breakdownObj?.optInt("artistPct", 0) ?: 0,
            trackPct = breakdownObj?.optInt("trackPct", 0) ?: 0,
            synergyPct = breakdownObj?.optInt("synergyPct", 0) ?: 0,
        )
        val pairArr = storyObj.optJSONArray("pairwiseScores") ?: JSONArray()
        val pairwise = buildList {
            for (i in 0 until pairArr.length()) {
                val p = pairArr.optJSONObject(i) ?: continue
                add(
                    BlendPairScore(
                        aName = p.optString("aName"),
                        bName = p.optString("bName"),
                        score = p.optInt("score", 0),
                        aUserId = p.optString("aUserId"),
                        bUserId = p.optString("bUserId"),
                    )
                )
            }
        }
        val highestMatch = storyObj.optJSONObject("highestMatch")?.let { h ->
            BlendMatchHighlight(
                userId = h.optString("userId"),
                displayName = h.optString("displayName"),
                avatar = h.optString("avatar").takeIf { it.isNotBlank() },
                score = h.optInt("score", 0),
            )
        }
        val lowestMatch = storyObj.optJSONObject("lowestMatch")?.let { l ->
            BlendMatchHighlight(
                userId = l.optString("userId"),
                displayName = l.optString("displayName"),
                avatar = l.optString("avatar").takeIf { it.isNotBlank() },
                score = l.optInt("score", 0),
            )
        }
        val vibeObj = storyObj.optJSONObject("groupVibe")
        val groupVibe = BlendGroupVibe(
            headline = vibeObj?.optString("headline")?.ifBlank { "Built for late-night drives" } ?: "Built for late-night drives",
            subtitle = vibeObj?.optString("subtitle")?.ifBlank { storyObj.optString("energySummary") } ?: storyObj.optString("energySummary"),
        )
        val artistsArr = storyObj.optJSONArray("sharedArtists") ?: JSONArray()
        val sharedArtists = buildList {
            for (i in 0 until artistsArr.length()) {
                val a = artistsArr.optJSONObject(i) ?: continue
                add(
                    BlendSharedArtist(
                        id = a.optString("id"),
                        name = a.optString("name"),
                        thumbnail = a.optString("thumbnail").takeIf { it.isNotBlank() },
                        score = a.optDouble("score", 0.5).toFloat(),
                    )
                )
            }
        }
        val wildArr = storyObj.optJSONArray("wildCards") ?: JSONArray()
        val wildCards = buildList {
            for (i in 0 until wildArr.length()) {
                val w = wildArr.optJSONObject(i) ?: continue
                val tObj = w.optJSONObject("track") ?: continue
                add(
                    BlendWildCard(
                        displayName = w.optString("displayName"),
                        avatar = w.optString("avatar").takeIf { it.isNotBlank() },
                        track = parseTasteTrack(tObj),
                    )
                )
            }
        }
        val evoObj = storyObj.optJSONObject("evolution")
        val staleArr = evoObj?.optJSONArray("staleMembers") ?: JSONArray()
        val staleMembers = buildList {
            for (i in 0 until staleArr.length()) {
                val s = staleArr.optJSONObject(i) ?: continue
                add(
                    BlendStaleMember(
                        userId = s.optString("userId"),
                        displayName = s.optString("displayName"),
                        daysSinceSync = s.optInt("daysSinceSync", 0),
                    )
                )
            }
        }
        val evolution = BlendEvolution(
            scoreDelta = evoObj?.optInt("scoreDelta", storyObj.optInt("scoreDelta", 0)) ?: 0,
            newTracksCount = evoObj?.optInt("newTracksCount", 0) ?: 0,
            streakDays = evoObj?.optInt("streakDays", 1) ?: 1,
            lastRefreshedAt = evoObj?.optLong("lastRefreshedAt", storyObj.optLong("lastUpdatedAt", System.currentTimeMillis())) ?: 0L,
            refreshCount = evoObj?.optInt("refreshCount", json.optInt("refreshCount", 1)) ?: 1,
            staleMembers = staleMembers,
        )
        val cuesArr = storyObj.optJSONArray("storySoundtrack") ?: JSONArray()
        val storySoundtrack = buildList {
            for (i in 0 until cuesArr.length()) {
                val c = cuesArr.optJSONObject(i) ?: continue
                val tid = c.optString("trackId")
                if (tid.isNotBlank()) {
                    add(
                        BlendStoryCue(
                            slideKey = c.optString("slideKey"),
                            trackId = tid,
                            startOffsetMs = c.optLong("startOffsetMs", 22_000L),
                            reason = c.optString("reason", "anchor"),
                        )
                    )
                }
            }
        }
        val sigTrack = storyObj.optJSONObject("signatureSharedTrack")?.let(::parseBlendTrack)
            ?: tracks.firstOrNull()
        val matchScore = storyObj.optInt("matchScore", 50)
        val isReady = json.optBoolean("isReady", members.size >= 2)
        return BlendResult(
            token = token,
            inviteLink = inviteLink,
            playlistTitle = playlistTitle,
            members = members,
            tracks = tracks,
            inviteCode = inviteCode,
            inviteExpiresAt = inviteExpiresAt,
            deepLink = deepLink,
            isFull = json.optBoolean("isFull", members.size >= maxMembers),
            isReady = isReady,
            maxMembers = maxMembers,
            paletteId = json.optInt("paletteId", abs(token.hashCode()) % BlendStore.PALETTE_COUNT),
            refreshCount = json.optInt("refreshCount", evolution.refreshCount),
            memberToken = json.optString("memberToken").takeIf { it.isNotBlank() },
            story = BlendStoryData(
                matchScore = matchScore,
                scoreDelta = storyObj.optInt("scoreDelta", evolution.scoreDelta),
                tierLabel = storyObj.optString("tierLabel").ifBlank { ChorusBlendEngine.tierForScore(matchScore) },
                overlapRatio = storyObj.optDouble("overlapRatio", 0.5).toFloat(),
                breakdown = breakdown,
                pairwiseScores = pairwise,
                highestMatch = highestMatch,
                lowestMatch = lowestMatch,
                groupVibe = groupVibe,
                signatureSharedTrack = sigTrack,
                sharedArtists = sharedArtists,
                wildCards = wildCards,
                evolution = evolution,
                storySoundtrack = storySoundtrack,
                energySummary = storyObj.optString("energySummary", groupVibe.subtitle),
                lastUpdatedAt = storyObj.optLong("lastUpdatedAt", System.currentTimeMillis()),
            ),
        )
    }

    private fun parseTasteTrack(t: JSONObject): TasteTrack = TasteTrack(
        id = t.optString("id"),
        title = t.optString("title"),
        artist = t.optString("artist"),
        artistId = t.optString("artistId").takeIf { it.isNotBlank() },
        thumbnail = t.optString("thumbnail").takeIf { it.isNotBlank() },
        durationMs = if (t.has("durationMs")) t.optLong("durationMs") else null,
        weight = t.optDouble("weight", 0.6).toFloat(),
    )

    private fun parseBlendTrack(t: JSONObject): BlendTrack {
        val fromNamesArr = t.optJSONArray("fromNames") ?: JSONArray()
        val fromNames = buildList {
            for (i in 0 until fromNamesArr.length()) {
                val n = fromNamesArr.optString(i)
                if (n.isNotBlank()) add(n)
            }
        }
        val fromIdsArr = t.optJSONArray("fromUserIds") ?: JSONArray()
        val fromUserIds = buildList {
            for (i in 0 until fromIdsArr.length()) {
                val id = fromIdsArr.optString(i)
                if (id.isNotBlank()) add(id)
            }
        }
        val source = t.optString("source").ifBlank { if (fromUserIds.size >= 2) "both" else "member" }
        return BlendTrack(
            track = parseTasteTrack(t),
            isShared = source == "both",
            fromNames = fromNames,
            fromUserIds = fromUserIds,
            source = source,
            isNewToday = t.optBoolean("isNewToday", false),
        )
    }
}

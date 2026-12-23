package pushkar.chorus.music.blend

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.sync.DEFAULT_SYNC_SERVER_URL
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Global event bus for incoming `chorus://blend/<token>` deep link intents.
 */
object BlendEventBus {
    val pendingInviteToken = MutableStateFlow<String?>(null)
}

/**
 * Persistent local storage for Chorus Blend identity, active token, and last cached result.
 * Works identically for logged-in and non-login (guest) users.
 */
object BlendStore {
    private const val PREFS = "chorus_blend"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_AVATAR_URL = "avatar_url"
    private const val KEY_ACTIVE_TOKEN = "active_token"
    private const val KEY_CACHED_JSON = "cached_blend_json"
    private const val KEY_BLENDS_MAP = "cached_blends_map"
    private const val KEY_PALETTE_MAP = "blend_palette_map"
    const val PALETTE_COUNT = 10

    private val _version = MutableStateFlow(0)
    val version: kotlinx.coroutines.flow.StateFlow<Int> = _version

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Returns a persisted, collision-free palette index for [token].
     * Checks all palette indices already assigned to existing Blends and chooses an unused one first
     * so no two Blends in the Library share the same color combination.
     */
    fun getOrAssignPaletteIndex(context: Context, token: String): Int {
        val clean = token.trim().lowercase()
        val p = prefs(context)
        val map = runCatching { JSONObject(p.getString(KEY_PALETTE_MAP, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        if (map.has(clean)) {
            return map.optInt(clean, 0).mod(PALETTE_COUNT)
        }
        val usedCounts = IntArray(PALETTE_COUNT)
        val keys = map.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val idx = map.optInt(k, -1)
            if (idx in 0 until PALETTE_COUNT) usedCounts[idx]++
        }
        val seed = kotlin.math.abs(clean.hashCode())
        // Prefer an unused palette starting from the token's deterministic seed.
        var chosen = -1
        for (offset in 0 until PALETTE_COUNT) {
            val candidate = (seed + offset) % PALETTE_COUNT
            if (usedCounts[candidate] == 0) {
                chosen = candidate
                break
            }
        }
        // If all palettes are already in use, pick the least-used palette.
        if (chosen < 0) {
            var minCount = Int.MAX_VALUE
            for (offset in 0 until PALETTE_COUNT) {
                val candidate = (seed + offset) % PALETTE_COUNT
                if (usedCounts[candidate] < minCount) {
                    minCount = usedCounts[candidate]
                    chosen = candidate
                }
            }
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

    fun saveCachedBlend(context: Context, rawJson: String, token: String) {
        val map = runCatching {
            JSONObject(prefs(context).getString(KEY_BLENDS_MAP, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        map.put(token, rawJson)
        prefs(context).edit()
            .putString(KEY_ACTIVE_TOKEN, token)
            .putString(KEY_CACHED_JSON, rawJson)
            .putString(KEY_BLENDS_MAP, map.toString())
            .apply()
        // Reserve a collision-free color palette for this Blend immediately.
        getOrAssignPaletteIndex(context, token)
        _version.value += 1
    }

    fun loadCachedBlend(context: Context, token: String? = null): BlendResult? {
        val p = prefs(context)
        if (!token.isNullOrBlank()) {
            val map = runCatching { JSONObject(p.getString(KEY_BLENDS_MAP, "{}") ?: "{}") }.getOrNull()
            val entry = map?.optString(token)?.takeIf { it.isNotBlank() }
            if (entry != null) {
                return runCatching { BlendApi.parseBlendResponse(JSONObject(entry)) }.getOrNull()
            }
        }
        val raw = p.getString(KEY_CACHED_JSON, null) ?: return null
        return runCatching { BlendApi.parseBlendResponse(JSONObject(raw)) }.getOrNull()
    }

    fun listCachedBlends(context: Context): List<BlendResult> {
        val rawMap = prefs(context).getString(KEY_BLENDS_MAP, null) ?: return emptyList()
        return runCatching {
            val obj = JSONObject(rawMap)
            buildList {
                obj.keys().forEach { k ->
                    val entry = obj.optString(k)
                    if (entry.isNotBlank()) {
                        runCatching { BlendApi.parseBlendResponse(JSONObject(entry)) }.getOrNull()?.let(::add)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clearActiveBlend(context: Context) {
        prefs(context).edit()
            .remove(KEY_ACTIVE_TOKEN)
            .remove(KEY_CACHED_JSON)
            .apply()
        _version.value += 1
    }
}

/**
 * Real HTTP client for Chorus Blend REST endpoints backed by `BlendDO`.
 * Base URL is derived from `DEFAULT_SYNC_SERVER_URL` and kept strictly backend-only.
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

    private val baseUrl: String by lazy {
        DEFAULT_SYNC_SERVER_URL
            .replaceFirst("^wss://".toRegex(), "https://")
            .replaceFirst("^ws://".toRegex(), "http://")
            .replaceFirst("/ws$".toRegex(), "")
            .trimEnd('/')
    }

    suspend fun createBlend(context: Context, snapshot: TasteSnapshot): Result<BlendResult> =
        postBlend(context, "$baseUrl/blend/create", snapshot)

    suspend fun joinBlend(context: Context, inviteCodeOrToken: String, snapshot: TasteSnapshot): Result<BlendResult> =
        postBlend(context, "$baseUrl/blend/${inviteCodeOrToken.trim().lowercase()}/join", snapshot)

    suspend fun syncBlend(context: Context, token: String, snapshot: TasteSnapshot): Result<BlendResult> =
        postBlend(context, "$baseUrl/blend/${token.trim().lowercase()}/sync", snapshot)

    suspend fun rotateInviteLink(context: Context, token: String): Result<BlendResult> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/blend/${token.trim().lowercase()}/invite/rotate")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) error(friendlyHttpError(resp.code, body))
                val parsed = parseBlendResponse(JSONObject(body))
                BlendStore.saveCachedBlend(context, body, parsed.token)
                parsed
            }
        }
    }

    suspend fun renameBlend(context: Context, token: String, title: String): Result<BlendResult> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("title", title.trim().take(60)).toString()
            val req = Request.Builder()
                .url("$baseUrl/blend/${token.trim().lowercase()}/rename")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) error(friendlyHttpError(resp.code, body))
                val parsed = parseBlendResponse(JSONObject(body))
                BlendStore.saveCachedBlend(context, body, parsed.token)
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
            runCatching { ensureLocalPlaylist(database, cached) }
            return cached
        }
        val snapshot = buildLocalSnapshot(context, database)
        return syncBlend(context, token, snapshot).onSuccess {
            runCatching { ensureLocalPlaylist(database, it) }
        }.getOrNull() ?: cached
    }

    /** Silently keeps every cached Blend playlist populated and fresh based on listening activity. */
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
            runCatching {
                val cached = BlendStore.loadCachedBlend(context, token)
                if (cached != null) {
                    ensureLocalPlaylist(database, cached)
                }
                val isStale = cached == null || System.currentTimeMillis() - cached.story.lastUpdatedAt >= maxAgeMs
                if (isStale && snapshot != null && snapshot.topTracks.isNotEmpty()) {
                    syncBlend(context, token, snapshot).onSuccess { fresh ->
                        ensureLocalPlaylist(database, fresh)
                    }
                }
            }
        }
    }

    /** Extracts a Blend invite code (`token-nonce8` or raw `token`) from HTTPS URL, `chorus://`, or plain code. */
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
            code == 410 || errCode == "invite_expired" -> "This Blend invite link has expired. Ask a member for a fresh link."
            code == 409 || errCode == "blend_full" -> "This Blend is full (10/10 members)."
            code == 404 || errCode == "not_found" -> "This Blend link is invalid or was removed."
            else -> "Could not connect to Blend (HTTP $code)."
        }
    }

    suspend fun getBlend(codeOrToken: String): Result<BlendResult> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/blend/${codeOrToken.trim().lowercase()}")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) error(friendlyHttpError(resp.code, body))
                parseBlendResponse(JSONObject(body))
            }
        }
    }

    suspend fun leaveBlend(context: Context, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = BlendStore.getOrCreateUserId(context)
            val req = Request.Builder()
                .url("$baseUrl/blend/${token.trim().lowercase()}/leave?userId=$uid")
                .delete()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error(friendlyHttpError(resp.code, resp.body.string()))
            }
            BlendStore.clearActiveBlend(context)
        }
    }

    private suspend fun postBlend(
        context: Context,
        url: String,
        snapshot: TasteSnapshot,
    ): Result<BlendResult> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("snapshot", snapshotToJson(snapshot)).toString()
            val req = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) error(friendlyHttpError(resp.code, body))
                val parsed = parseBlendResponse(JSONObject(body))
                BlendStore.saveCachedBlend(context, body, parsed.token)
                parsed
            }
        }
    }

    /** Upserts the Blend as a real bookmarked Room playlist so it appears in Library → Playlists and opens in `MyPlaylistScreen`. */
    suspend fun ensureLocalPlaylist(database: MusicDatabase, blend: BlendResult): String =
        withContext(Dispatchers.IO) {
            val playlistId = "chorus_blend_${blend.token}"
            val uniqueTracks = blend.tracks.distinctBy { it.track.id }
            val coverThumb = uniqueTracks.firstOrNull()?.track?.thumbnail
            val now = LocalDateTime.now()
            database.transaction {
                val existing = getPlaylistByIdBlocking(playlistId)
                if (existing == null) {
                    insert(
                        pushkar.chorus.music.db.entities.PlaylistEntity(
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
                    val t = bt.track
                    if (getSongByIdBlocking(t.id) == null) {
                        insert(
                            pushkar.chorus.music.db.entities.SongEntity(
                                id = t.id,
                                title = t.title,
                                thumbnailUrl = t.thumbnail,
                                duration = ((t.durationMs ?: 0L) / 1000L).toInt(),
                            )
                        )
                    }
                    // Ensure artist metadata is linked so artist names render cleanly in playlist rows.
                    if (t.artist.isNotBlank()) {
                        val artistId = t.artistId?.takeIf { it.isNotBlank() }
                            ?: "BA_${kotlin.math.abs(t.artist.trim().lowercase().hashCode()).toString(16)}"
                        if (getArtistById(artistId) == null) {
                            insert(
                                pushkar.chorus.music.db.entities.ArtistEntity(
                                    id = artistId,
                                    name = t.artist.trim(),
                                    isLocal = true,
                                )
                            )
                        }
                        runCatching {
                            insert(
                                pushkar.chorus.music.db.entities.SongArtistMap(
                                    songId = t.id,
                                    artistId = artistId,
                                    position = 0,
                                )
                            )
                        }
                    }
                    insert(
                        pushkar.chorus.music.db.entities.PlaylistSongMap(
                            playlistId = playlistId,
                            songId = t.id,
                            position = idx,
                        )
                    )
                }
            }
            playlistId
        }

    suspend fun buildLocalSnapshot(
        context: Context,
        database: MusicDatabase,
        displayNameOverride: String? = null,
    ): TasteSnapshot = withContext(Dispatchers.IO) {
        val syncCfg = runCatching { com.music.chorus.sync.SyncPreferences.getOrCreate(context) }.getOrNull()
        val userId = syncCfg?.deviceId?.takeIf { it.isNotBlank() } ?: BlendStore.getOrCreateUserId(context)
        val displayName = displayNameOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: BlendStore.getDisplayName(context).ifBlank { syncCfg?.displayName ?: "You" }
        val avatar = BlendStore.getAvatarUrl(context)
            ?: syncCfg?.avatarUrl?.takeIf { it.isNotBlank() }

        val liked = runCatching { database.likedSongsByPlayTimeAsc().first() }.getOrDefault(emptyList()).asReversed()
        val all = if (liked.size < 25) {
            runCatching { database.allSongs().first() }.getOrDefault(emptyList())
        } else emptyList()

        val mergedSongs = (liked + all).distinctBy { it.id }.take(40)
        val maxIdx = (mergedSongs.size - 1).coerceAtLeast(1)
        val topTracks = mergedSongs.mapIndexed { idx, s ->
            val artist = s.artists.firstOrNull()
            TasteTrack(
                id = s.id,
                title = s.song.title,
                artist = s.artists.joinToString(", ") { it.name }.ifBlank { "Unknown" },
                artistId = artist?.id,
                thumbnail = s.song.thumbnailUrl,
                durationMs = if (s.song.duration > 0) s.song.duration * 1000L else null,
                weight = (1f - (idx.toFloat() / maxIdx) * 0.65f).coerceIn(0.25f, 1f),
            )
        }

        val dbArtists = runCatching { database.artistsByPlayTimeAsc().first() }.getOrDefault(emptyList()).asReversed()
        val artistMax = (dbArtists.size.coerceAtMost(25) - 1).coerceAtLeast(1)
        val topArtists = dbArtists.take(25).mapIndexed { idx, a ->
            TasteArtist(
                id = a.id,
                name = a.artist.name,
                thumbnail = a.artist.thumbnailUrl,
                weight = (1f - (idx.toFloat() / artistMax) * 0.6f).coerceIn(0.25f, 1f),
            )
        }.ifEmpty {
            // Fallback: derive artists from topTracks if artist table is empty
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
        s.topTracks.take(50).forEach { t ->
            tracks.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artist", t.artist)
                    t.artistId?.let { put("artistId", it) }
                    t.thumbnail?.let { put("thumbnail", it) }
                    t.durationMs?.let { put("durationMs", it) }
                    put("weight", t.weight.toDouble())
                }
            )
        }
        val artists = JSONArray()
        s.topArtists.take(30).forEach { a ->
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
                    )
                )
            }
        }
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
        val sigTrack = storyObj.optJSONObject("signatureSharedTrack")?.let(::parseBlendTrack)
            ?: tracks.firstOrNull()
        val matchScore = storyObj.optInt("matchScore", 50)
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
            maxMembers = maxMembers,
            story = BlendStoryData(
                matchScore = matchScore,
                scoreDelta = storyObj.optInt("scoreDelta", 0),
                tierLabel = storyObj.optString("tierLabel").ifBlank { ChorusBlendEngine.tierForScore(matchScore) },
                overlapRatio = storyObj.optDouble("overlapRatio", 0.5).toFloat(),
                breakdown = breakdown,
                pairwiseScores = pairwise,
                signatureSharedTrack = sigTrack,
                sharedArtists = sharedArtists,
                wildCards = wildCards,
                energySummary = storyObj.optString("energySummary"),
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
        return BlendTrack(
            track = parseTasteTrack(t),
            isShared = t.optString("source") == "both",
            fromNames = fromNames,
            fromUserIds = fromUserIds,
        )
    }
}

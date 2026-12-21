package pushkar.chorus.music.sync

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncProtocolTest {
    private val secret = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQ"
    private val device = "0b6e1f9a-3c2d-4e5f-8a7b-9c0d1e2f3a4b"

    @Test
    fun joinLinkMatchesRustWireFormat() {
        val msg: ClientMessage = ClientMessage.JoinLink(secret = secret, deviceId = device, name = "fedora")
        val json = SyncJson.codec.encodeToString(msg)
        assertTrue(json.contains("\"type\":\"join_link\""))
        assertTrue(json.contains("\"device_id\":\"$device\""))
        val back = SyncJson.codec.decodeFromString<ClientMessage>(json)
        assertEquals(msg, back)
    }

    @Test
    fun remoteActionMatchesRustWireFormat() {
        val action: RemoteAction = RemoteAction.Seek(positionMs = 61000)
        val json = SyncJson.codec.encodeToString(action)
        assertEquals("""{"kind":"seek","position_ms":61000}""", json)
        val msg: ClientMessage = ClientMessage.Remote(
            action = SyncJson.codec.parseToJsonElement(json),
            to = null,
        )
        val wire = SyncJson.codec.encodeToString(msg)
        assertTrue(wire.contains("\"type\":\"remote\""))
        assertFalse(wire.contains("\"to\":"))
    }

    @Test
    fun pairMessagesRoundtrip() {
        val codeMsg: ServerMessage = ServerMessage.PairCode(code = "K7QX2M", expiresInS = 120)
        val wire = SyncJson.codec.encodeToString(codeMsg)
        assertEquals("""{"type":"pair_code","code":"K7QX2M","expires_in_s":120}""", wire)
        assertEquals(codeMsg, SyncJson.codec.decodeFromString<ServerMessage>(wire))
    }

    @Test
    fun roomStateLivePositionExtrapolatesOnlyWhenPlaying() {
        val paused = SyncRoomState(positionMs = 1000, lastUpdateMs = 10_000, isPlaying = false)
        assertEquals(1000, paused.livePositionMs(15_000))
        val playing = paused.copy(isPlaying = true)
        assertEquals(6000, playing.livePositionMs(15_000))
    }

    @Test
    fun inviteFormatAndParseRoundtrip() {
        assertEquals("K7QX2M", makeSyncInvite("", "k7qx2m"))
        assertEquals("K7QX2M@chorus-sync.example.workers.dev", makeSyncInvite("wss://chorus-sync.example.workers.dev/ws", "K7QX2M"))
        val parsed = parseSyncInvite("k7qx2m@chorus-sync.example.workers.dev")
        assertEquals(ParsedInvite("wss://chorus-sync.example.workers.dev/ws", "K7QX2M"), parsed)
    }

    @Test
    fun avatarBadgeFallbackIsDeterministic() {
        val b1 = initialsAndColorFor("Pushkar Sharma", "user-1")
        val b2 = initialsAndColorFor("Pushkar Sharma", "user-1")
        assertEquals("PS", b1.initials)
        assertEquals(b1, b2)
    }
}

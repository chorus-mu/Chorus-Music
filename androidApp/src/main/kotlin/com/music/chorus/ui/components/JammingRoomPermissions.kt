package pushkar.chorus.music.ui.components

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import timber.log.Timber

/**
 * Lightweight Jamming room permissions & shared Host Audio FX controller.
 */
object JammingRoomPermissions {
    const val SIGNAL_PREFIX = "__RTC__:"

    private var myUserId: String? = null
    private var signalSender: ((String) -> Unit)? = null

    private val _allowMembersPlayPause = MutableStateFlow(false)
    val allowMembersPlayPause: StateFlow<Boolean> = _allowMembersPlayPause.asStateFlow()

    private val _allowMembersDj = MutableStateFlow(false)
    val allowMembersDj: StateFlow<Boolean> = _allowMembersDj.asStateFlow()

    private val _djPeerIds = MutableStateFlow<Set<String>>(emptySet())
    val djPeerIds: StateFlow<Set<String>> = _djPeerIds.asStateFlow()

    private val _iAmDj = MutableStateFlow(false)
    val iAmDj: StateFlow<Boolean> = _iAmDj.asStateFlow()

    private val _shareHostAudioFx = MutableStateFlow(false)
    val shareHostAudioFx: StateFlow<Boolean> = _shareHostAudioFx.asStateFlow()

    private val _followHostAudioFx = MutableStateFlow(true)
    val followHostAudioFx: StateFlow<Boolean> = _followHostAudioFx.asStateFlow()

    private val _roomName = MutableStateFlow("")
    val roomName: StateFlow<String> = _roomName.asStateFlow()

    private val _roomAvatar = MutableStateFlow("")
    val roomAvatar: StateFlow<String> = _roomAvatar.asStateFlow()

    @Volatile
    private var lastHostAudioFxJson: String? = null

    fun attachSignalContext(myUserId: String, sendSignal: (String) -> Unit) {
        this.myUserId = myUserId
        this.signalSender = sendSignal
    }

    fun resetRoomPermissions() {
        _iAmDj.value = false
        _djPeerIds.value = emptySet()
        _allowMembersPlayPause.value = false
        _allowMembersDj.value = false
        _shareHostAudioFx.value = false
        _followHostAudioFx.value = true
        _roomName.value = ""
        _roomAvatar.value = ""
        lastHostAudioFxJson = null
        pushkar.chorus.music.eq.AudioLabController.clearRoomOverride()
    }

    fun sendRoomMeta(name: String, avatar: String) {
        val cleanName = name.trim().take(40)
        val cleanAvatar = avatar.trim().take(6000)
        _roomName.value = cleanName
        _roomAvatar.value = cleanAvatar
        sendRawSignal(
            JSONObject()
                .put("type", "room_meta")
                .put("name", cleanName)
                .put("avatar", cleanAvatar),
        )
    }

    fun sendRoomPlaybackPermissions(allowDj: Boolean) {
        _allowMembersPlayPause.value = allowDj
        _allowMembersDj.value = allowDj
        sendRawSignal(
            JSONObject()
                .put("type", "room_perms")
                .put("allowDj", allowDj),
        )
    }

    fun sendHostAudioFx(enabled: Boolean, settingsJson: String? = null) {
        _shareHostAudioFx.value = enabled
        val json = settingsJson ?: pushkar.chorus.music.eq.AudioLabController.encodeSettingsJson()
        sendRawSignal(
            JSONObject()
                .put("type", "audio_fx")
                .put("enabled", enabled)
                .put("settings", if (enabled) json else ""),
        )
    }

    fun setFollowHostAudioFx(follow: Boolean) {
        _followHostAudioFx.value = follow
        if (follow) {
            lastHostAudioFxJson?.let { raw ->
                pushkar.chorus.music.eq.AudioLabController.setRoomOverride(
                    pushkar.chorus.music.eq.AudioLabController.decodeSettingsJson(raw),
                )
            }
        } else {
            pushkar.chorus.music.eq.AudioLabController.clearRoomOverride()
        }
    }

    fun sendHostDj(targetUserId: String, allowed: Boolean) {
        _djPeerIds.value = if (allowed) _djPeerIds.value + targetUserId else _djPeerIds.value - targetUserId
        sendRawSignal(
            JSONObject()
                .put("type", "host_dj")
                .put("to", targetUserId)
                .put("allowed", allowed),
        )
    }

    fun handleSignal(rawChatText: String) {
        val myId = myUserId ?: return
        if (!rawChatText.startsWith(SIGNAL_PREFIX)) return
        runCatching {
            val json = JSONObject(rawChatText.removePrefix(SIGNAL_PREFIX))
            val target = json.optString("to", "")
            if (target.isNotEmpty() && target != myId) return

            when (json.optString("type")) {
                "room_perms" -> {
                    val allow = json.optBoolean("allowDj", false)
                    _allowMembersPlayPause.value = allow
                    _allowMembersDj.value = allow
                }
                "host_dj" -> {
                    if (json.optString("to") != myId) return@runCatching
                    _iAmDj.value = json.optBoolean("allowed", false)
                }
                "room_meta" -> {
                    _roomName.value = json.optString("name", "").trim().take(40)
                    _roomAvatar.value = json.optString("avatar", "").trim().take(6000)
                }
                "audio_fx" -> {
                    val enabled = json.optBoolean("enabled", false)
                    val raw = json.optString("settings").takeIf { it.isNotBlank() }
                    if (enabled && raw != null) {
                        lastHostAudioFxJson = raw
                        if (_followHostAudioFx.value) {
                            pushkar.chorus.music.eq.AudioLabController.setRoomOverride(
                                pushkar.chorus.music.eq.AudioLabController.decodeSettingsJson(raw),
                            )
                        }
                    } else {
                        lastHostAudioFxJson = null
                        pushkar.chorus.music.eq.AudioLabController.clearRoomOverride()
                    }
                }
            }
        }.onFailure {
            Timber.w(it, "JammingRoomPermissions: failed to handle control signal")
        }
    }

    private fun sendRawSignal(json: JSONObject) {
        signalSender?.invoke(SIGNAL_PREFIX + json.toString())
    }
}

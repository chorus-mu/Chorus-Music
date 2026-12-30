@file:Suppress("IGNORED_RETURN_VALUE", "RETURN_VALUE_NOT_USED", "UNUSED_RESULT")

package pushkar.chorus.music.ui.components

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

enum class VoiceOutputKind { SPEAKER, EARPIECE, BLUETOOTH, WIRED }

data class VoiceAudioOutput(
    val id: String,
    val label: String,
    val subtitle: String,
    val kind: VoiceOutputKind,
    val deviceId: Int? = null,
)

/**
 * Lightweight WebRTC P2P Voice Chat engine for Jamming rooms.
 * - Zero audio load on sync-server (only tiny "__RTC__:" JSON SDP/ICE signals).
 * - Free Android hardware NoiseSuppressor + AcousticEchoCanceler + AutomaticGainControl.
 * - Discord-style Audio Output routing (Speaker, Phone Earpiece, Bluetooth/Wired headsets)
 *   plus optional "Use Phone Mic" override when earphones are connected.
 */
object JammingVoiceEngine {
    const val SIGNAL_PREFIX = "__RTC__:"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var appContext: Context? = null
    private var audioManager: AudioManager? = null
    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private val peerConnections = ConcurrentHashMap<String, PeerConnection>()
    private val remoteTracks = ConcurrentHashMap<String, AudioTrack>()
    private val pendingIce = ConcurrentHashMap<String, MutableList<IceCandidate>>()
    private var myUserId: String? = null
    private var signalSender: ((String) -> Unit)? = null
    private var prevAudioMode: Int = AudioManager.MODE_NORMAL
    private var prevMutedBeforeDeafen: Boolean = false
    private var deviceCallback: AudioDeviceCallback? = null
    private var statsJob: Job? = null
    private var lastRemoteSpeakingAtMs: Long = 0L

    private val _isVoiceConnected = MutableStateFlow(false)
    val isVoiceConnected: StateFlow<Boolean> = _isVoiceConnected.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isDeafened = MutableStateFlow(false)
    val isDeafened: StateFlow<Boolean> = _isDeafened.asStateFlow()

    private val _noiseCancelEnabled = MutableStateFlow(true)
    val noiseCancelEnabled: StateFlow<Boolean> = _noiseCancelEnabled.asStateFlow()

    private val _usePhoneMic = MutableStateFlow(false)
    val usePhoneMic: StateFlow<Boolean> = _usePhoneMic.asStateFlow()

    private val _speakingUserIds = MutableStateFlow<Set<String>>(emptySet())
    val speakingUserIds: StateFlow<Set<String>> = _speakingUserIds.asStateFlow()

    private val _anyRemoteSpeaking = MutableStateFlow(false)
    val anyRemoteSpeaking: StateFlow<Boolean> = _anyRemoteSpeaking.asStateFlow()

    private val _availableOutputs = MutableStateFlow<List<VoiceAudioOutput>>(emptyList())
    val availableOutputs: StateFlow<List<VoiceAudioOutput>> = _availableOutputs.asStateFlow()

    private val _activeOutput = MutableStateFlow(
        VoiceAudioOutput("speaker", "Speaker", "Phone loudspeaker", VoiceOutputKind.SPEAKER),
    )
    val activeOutput: StateFlow<VoiceAudioOutput> = _activeOutput.asStateFlow()

    private val _hostMutedMe = MutableStateFlow(false)
    val hostMutedMe: StateFlow<Boolean> = _hostMutedMe.asStateFlow()

    private val _hostDeafenedMe = MutableStateFlow(false)
    val hostDeafenedMe: StateFlow<Boolean> = _hostDeafenedMe.asStateFlow()

    private val _allowMembersToSpeak = MutableStateFlow(true)
    val allowMembersToSpeak: StateFlow<Boolean> = _allowMembersToSpeak.asStateFlow()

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

    @Volatile
    private var lastHostAudioFxJson: String? = null

    fun canCurrentMemberPlayPause(): Boolean =
        _allowMembersDj.value || _iAmDj.value

    fun canCurrentMemberDj(): Boolean =
        _allowMembersDj.value || _iAmDj.value

    fun resetRoomPermissions() {
        _iAmDj.value = false
        _djPeerIds.value = emptySet()
        _allowMembersPlayPause.value = false
        _allowMembersDj.value = false
        _hostMutedMe.value = false
        _hostDeafenedMe.value = false
        _hostMutedPeerIds.value = emptySet()
        _hostDeafenedPeerIds.value = emptySet()
        _shareHostAudioFx.value = false
        _followHostAudioFx.value = true
        lastHostAudioFxJson = null
        pushkar.chorus.music.eq.AudioLabController.clearRoomOverride()
    }

    private val _hostMutedPeerIds = MutableStateFlow<Set<String>>(emptySet())
    val hostMutedPeerIds: StateFlow<Set<String>> = _hostMutedPeerIds.asStateFlow()

    private val _hostDeafenedPeerIds = MutableStateFlow<Set<String>>(emptySet())
    val hostDeafenedPeerIds: StateFlow<Set<String>> = _hostDeafenedPeerIds.asStateFlow()

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
    )

    fun refreshAudioOutputs(context: Context) {
        val am = (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager) ?: return
        val outputs = mutableListOf<VoiceAudioOutput>()
        val seenIds = mutableSetOf<Int>()

        val devices = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
        for (d in devices) {
            if (!seenIds.add(d.id)) continue
            when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                -> {
                    val label = runCatching { d.productName?.toString()?.trim() }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: "Bluetooth Audio"
                    if (outputs.none { it.kind == VoiceOutputKind.BLUETOOTH && it.label == label }) {
                        outputs += VoiceAudioOutput(
                            id = "bt_${d.id}",
                            label = label,
                            subtitle = "Bluetooth · Connected",
                            kind = VoiceOutputKind.BLUETOOTH,
                            deviceId = d.id,
                        )
                    }
                }
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                -> {
                    val label = runCatching { d.productName?.toString()?.trim() }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: "Wired Earphones"
                    outputs += VoiceAudioOutput(
                        id = "wired_${d.id}",
                        label = label,
                        subtitle = "Wired · Connected",
                        kind = VoiceOutputKind.WIRED,
                        deviceId = d.id,
                    )
                }
            }
        }

        val speakerDev = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        outputs += VoiceAudioOutput(
            id = "speaker",
            label = "Speaker",
            subtitle = "Phone loudspeaker",
            kind = VoiceOutputKind.SPEAKER,
            deviceId = speakerDev?.id,
        )

        val earpieceDev = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        outputs += VoiceAudioOutput(
            id = "earpiece",
            label = "Phone",
            subtitle = "Earpiece / Handset",
            kind = VoiceOutputKind.EARPIECE,
            deviceId = earpieceDev?.id,
        )

        _availableOutputs.value = outputs
        val current = _activeOutput.value
        val stillPresent = outputs.firstOrNull { it.id == current.id || (it.kind == current.kind && current.kind == VoiceOutputKind.SPEAKER) }
        if (stillPresent == null) {
            _activeOutput.value = outputs.firstOrNull { it.kind == VoiceOutputKind.BLUETOOTH || it.kind == VoiceOutputKind.WIRED }
                ?: outputs.first { it.kind == VoiceOutputKind.SPEAKER }
        }
    }

    fun join(
        context: Context,
        myUserId: String,
        peerIds: List<String>,
        noiseCancel: Boolean,
        startMuted: Boolean = true,
        sendSignal: (String) -> Unit,
    ) {
        if (_isVoiceConnected.value) return
        val ctx = context.applicationContext
        appContext = ctx
        this.myUserId = myUserId
        this.signalSender = sendSignal
        _noiseCancelEnabled.value = noiseCancel
        _isMuted.value = startMuted
        _isDeafened.value = false

        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager = am
        if (am != null) {
            prevAudioMode = am.mode
            refreshAudioOutputs(ctx)
            // Keep MODE_NORMAL while muted / listening so Android never suppresses ExoPlayer music.
            // Switch to MODE_IN_COMMUNICATION only when mic is actually unmuted or remote voice is active.
            updateAudioModeForVoice(am)

            val cb = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    refreshAudioOutputs(ctx)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    refreshAudioOutputs(ctx)
                }
            }
            deviceCallback = cb
            runCatching { am.registerAudioDeviceCallback(cb, null) }
        }

        ensureFactory(ctx, noiseCancel)
        _isVoiceConnected.value = true
        sendRawSignal(JSONObject().put("type", "join").put("from", myUserId))

        peerIds.filter { it != myUserId }.forEach { peerId ->
            if (myUserId < peerId) {
                createOfferFor(peerId)
            }
        }
        startStatsPolling()
    }

    fun leave() {
        val myId = myUserId
        if (_isVoiceConnected.value && myId != null) {
            runCatching { sendRawSignal(JSONObject().put("type", "leave").put("from", myId)) }
        }
        statsJob?.cancel()
        statsJob = null

        peerConnections.values.forEach { pc ->
            try {
                pc.close()
                pc.dispose()
            } catch (_: Throwable) {}
        }
        peerConnections.clear()
        remoteTracks.clear()
        pendingIce.clear()

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { localAudioSource?.dispose() }
        localAudioSource = null

        audioManager?.let { am ->
            deviceCallback?.let { runCatching { am.unregisterAudioDeviceCallback(it) } }
            deviceCallback = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { am.clearCommunicationDevice() }
            }
            @Suppress("DEPRECATION")
            runCatching { am.isSpeakerphoneOn = false }
            runCatching { am.mode = prevAudioMode }
        }

        _isVoiceConnected.value = false
        _isMuted.value = false
        _isDeafened.value = false
        _hostMutedMe.value = false
        _hostDeafenedMe.value = false
        _hostMutedPeerIds.value = emptySet()
        _hostDeafenedPeerIds.value = emptySet()
        _speakingUserIds.value = emptySet()
        _anyRemoteSpeaking.value = false
        signalSender = null
    }

    fun syncPeers(peerIds: List<String>) {
        if (!_isVoiceConnected.value) return
        val myId = myUserId ?: return
        val activeSet = peerIds.filter { it != myId }.toSet()

        val stale = peerConnections.keys.filter { it !in activeSet }
        stale.forEach { peerId ->
            peerConnections.remove(peerId)?.let { runCatching { it.close(); it.dispose() } }
            remoteTracks.remove(peerId)
            pendingIce.remove(peerId)
        }
    }

    fun toggleMute(context: Context, playSounds: Boolean, isHost: Boolean = false): Boolean {
        if (!isHost && (_hostMutedMe.value || _hostDeafenedMe.value || !_allowMembersToSpeak.value)) {
            return false
        }
        if (_isDeafened.value) {
            _isDeafened.value = false
            _isMuted.value = false
            localAudioTrack?.setEnabled(true)
            remoteTracks.values.forEach { it.setEnabled(true) }
            audioManager?.let(::updateAudioModeForVoice)
            JammingSoundEngine.play(context, JammingSoundEngine.Cue.DEAFEN_OFF, playSounds)
            return true
        }
        val next = !_isMuted.value
        _isMuted.value = next
        localAudioTrack?.setEnabled(!next)
        audioManager?.let(::updateAudioModeForVoice)
        JammingSoundEngine.play(
            context,
            if (next) JammingSoundEngine.Cue.MIC_OFF else JammingSoundEngine.Cue.MIC_ON,
            playSounds,
        )
        return true
    }

    fun toggleDeafen(context: Context, playSounds: Boolean, isHost: Boolean = false): Boolean {
        if (!isHost && _hostDeafenedMe.value) {
            return false
        }
        val next = !_isDeafened.value
        _isDeafened.value = next
        if (next) {
            prevMutedBeforeDeafen = _isMuted.value
            _isMuted.value = true
            localAudioTrack?.setEnabled(false)
            remoteTracks.values.forEach { it.setEnabled(false) }
            audioManager?.let(::updateAudioModeForVoice)
            JammingSoundEngine.play(context, JammingSoundEngine.Cue.DEAFEN_ON, playSounds)
        } else {
            _isMuted.value = prevMutedBeforeDeafen
            localAudioTrack?.setEnabled(!prevMutedBeforeDeafen)
            remoteTracks.values.forEach { it.setEnabled(true) }
            audioManager?.let(::updateAudioModeForVoice)
            JammingSoundEngine.play(context, JammingSoundEngine.Cue.DEAFEN_OFF, playSounds)
        }
        return true
    }

    fun sendHostMute(targetUserId: String, muted: Boolean) {
        val next = _hostMutedPeerIds.value.toMutableSet()
        if (muted) next.add(targetUserId) else next.remove(targetUserId)
        _hostMutedPeerIds.value = next
        sendRawSignal(
            JSONObject()
                .put("type", "host_mute")
                .put("to", targetUserId)
                .put("muted", muted),
        )
    }

    private fun updateAudioModeForVoice(am: AudioManager) {
        // Keep MODE_NORMAL for Speaker / Bluetooth A2DP / Wired (just like Discord) so Android
        // never downgrades stereo music quality or suppresses ExoPlayer playback.
        // Only switch to MODE_IN_COMMUNICATION when the user explicitly selects Earpiece/Handset.
        val needsCommMode = _activeOutput.value.kind == VoiceOutputKind.EARPIECE &&
            (!_isMuted.value || (!_isDeafened.value && remoteTracks.isNotEmpty()))
        try {
            if (needsCommMode) {
                if (am.mode != AudioManager.MODE_IN_COMMUNICATION) {
                    am.mode = AudioManager.MODE_IN_COMMUNICATION
                }
                applyAudioOutput(am, _activeOutput.value)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                }
                if (am.mode == AudioManager.MODE_IN_COMMUNICATION) {
                    am.mode = AudioManager.MODE_NORMAL
                }
            }
        } catch (_: Throwable) {}
    }

    fun sendHostDeafen(targetUserId: String, deafened: Boolean) {
        val next = _hostDeafenedPeerIds.value.toMutableSet()
        if (deafened) next.add(targetUserId) else next.remove(targetUserId)
        _hostDeafenedPeerIds.value = next
        if (deafened) {
            _hostMutedPeerIds.value = _hostMutedPeerIds.value + targetUserId
        }
        sendRawSignal(
            JSONObject()
                .put("type", "host_deafen")
                .put("to", targetUserId)
                .put("deafened", deafened),
        )
    }

    fun sendStageMode(allowSpeak: Boolean) {
        _allowMembersToSpeak.value = allowSpeak
        sendRawSignal(
            JSONObject()
                .put("type", "stage_mode")
                .put("allowSpeak", allowSpeak),
        )
    }

    fun sendRoomPlaybackPermissions(allowDj: Boolean) {
        _allowMembersPlayPause.value = allowDj
        _allowMembersDj.value = allowDj
        sendRawSignal(
            JSONObject()
                .put("type", "room_perms")
                .put("allowPlayPause", allowDj)
                .put("allowDj", allowDj),
        )
    }

    fun sendHostAudioFx(enabled: Boolean, settingsJson: String? = null) {
        _shareHostAudioFx.value = enabled
        val payload = settingsJson ?: pushkar.chorus.music.eq.AudioLabController.encodeSettingsJson()
        sendRawSignal(
            JSONObject()
                .put("type", "audio_fx")
                .put("enabled", enabled)
                .put("settings", payload),
        )
    }

    fun setFollowHostAudioFx(follow: Boolean) {
        _followHostAudioFx.value = follow
        if (!follow) {
            pushkar.chorus.music.eq.AudioLabController.clearRoomOverride()
        } else {
            lastHostAudioFxJson?.let { raw ->
                pushkar.chorus.music.eq.AudioLabController.setRoomOverride(
                    pushkar.chorus.music.eq.AudioLabController.decodeSettingsJson(raw),
                )
            }
        }
    }

    fun sendHostDj(targetUserId: String, allowed: Boolean) {
        val next = _djPeerIds.value.toMutableSet()
        if (allowed) next.add(targetUserId) else next.remove(targetUserId)
        _djPeerIds.value = next
        sendRawSignal(
            JSONObject()
                .put("type", "host_dj")
                .put("to", targetUserId)
                .put("allowed", allowed),
        )
    }

    fun setNoiseCancelEnabled(enabled: Boolean) {
        _noiseCancelEnabled.value = enabled
        audioDeviceModule?.setNoiseSuppressorEnabled(enabled)
    }

    fun setAudioOutput(output: VoiceAudioOutput) {
        val am = audioManager ?: appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        _activeOutput.value = output
        updateAudioModeForVoice(am)
        if (output.kind != VoiceOutputKind.EARPIECE) {
            applyAudioOutput(am, output)
        }
    }

    fun toggleUsePhoneMic() {
        val next = !_usePhoneMic.value
        _usePhoneMic.value = next
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = audioManager ?: return
            if (next) {
                val builtIn = runCatching { am.getDevices(AudioManager.GET_DEVICES_INPUTS) }.getOrNull()
                    ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
                if (builtIn != null && _activeOutput.value.kind != VoiceOutputKind.SPEAKER) {
                    runCatching { am.setCommunicationDevice(builtIn) }
                }
            } else {
                applyAudioOutput(am, _activeOutput.value)
            }
        }
    }

    private fun applyAudioOutput(am: AudioManager, output: VoiceAudioOutput) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val available = runCatching { am.availableCommunicationDevices }.getOrNull().orEmpty()
            val match = when (output.kind) {
                VoiceOutputKind.BLUETOOTH -> available.firstOrNull {
                    it.id == output.deviceId ||
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                VoiceOutputKind.WIRED -> available.firstOrNull {
                    it.id == output.deviceId ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                }
                VoiceOutputKind.SPEAKER -> available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                VoiceOutputKind.EARPIECE -> available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
            }
            if (match != null) {
                runCatching { am.setCommunicationDevice(match) }
                return
            }
        }
        @Suppress("DEPRECATION")
        runCatching {
            am.isSpeakerphoneOn = output.kind == VoiceOutputKind.SPEAKER
        }
    }

    fun handleSignal(senderUserId: String, rawChatText: String) {
        if (!_isVoiceConnected.value || !rawChatText.startsWith(SIGNAL_PREFIX)) return
        val myId = myUserId ?: return
        if (senderUserId == myId) return

        runCatching {
            val json = JSONObject(rawChatText.removePrefix(SIGNAL_PREFIX))
            val target = json.optString("to", "")
            if (target.isNotEmpty() && target != myId) return

            when (json.optString("type")) {
                "join" -> {
                    if (!peerConnections.containsKey(senderUserId)) {
                        createOfferFor(senderUserId)
                    }
                }
                "leave" -> {
                    peerConnections.remove(senderUserId)?.let { runCatching { it.close(); it.dispose() } }
                    remoteTracks.remove(senderUserId)
                    pendingIce.remove(senderUserId)
                }
                "offer" -> {
                    val sdp = json.optString("sdp")
                    if (sdp.isBlank()) return
                    val pc = getOrCreatePeer(senderUserId)
                    pc.setRemoteDescription(
                        SimpleSdpObserver(),
                        SessionDescription(SessionDescription.Type.OFFER, sdp),
                    )
                    drainPendingIce(senderUserId, pc)
                    pc.createAnswer(object : SimpleSdpObserver() {
                        override fun onCreateSuccess(desc: SessionDescription?) {
                            if (desc == null) return
                            pc.setLocalDescription(SimpleSdpObserver(), desc)
                            sendRawSignal(
                                JSONObject()
                                    .put("type", "answer")
                                    .put("to", senderUserId)
                                    .put("sdp", desc.description),
                            )
                        }
                    }, MediaConstraints())
                }
                "answer" -> {
                    val sdp = json.optString("sdp")
                    val pc = peerConnections[senderUserId] ?: return
                    if (sdp.isBlank()) return
                    pc.setRemoteDescription(
                        SimpleSdpObserver(),
                        SessionDescription(SessionDescription.Type.ANSWER, sdp),
                    )
                    drainPendingIce(senderUserId, pc)
                }
                "ice" -> {
                    val candidate = IceCandidate(
                        json.optString("sdpMid"),
                        json.optInt("sdpMLineIndex"),
                        json.optString("candidate"),
                    )
                    val pc = peerConnections[senderUserId]
                    if (pc != null && pc.remoteDescription != null) {
                        pc.addIceCandidate(candidate)
                    } else {
                        pendingIce.getOrPut(senderUserId) { mutableListOf() }.add(candidate)
                    }
                }
                "host_mute" -> {
                    val muted = json.optBoolean("muted", false)
                    _hostMutedMe.value = muted
                    if (muted) {
                        _isMuted.value = true
                        localAudioTrack?.setEnabled(false)
                    }
                }
                "host_deafen" -> {
                    val deafened = json.optBoolean("deafened", false)
                    _hostDeafenedMe.value = deafened
                    if (deafened) {
                        _isDeafened.value = true
                        _isMuted.value = true
                        localAudioTrack?.setEnabled(false)
                        remoteTracks.values.forEach { it.setEnabled(false) }
                    } else {
                        _isDeafened.value = false
                        remoteTracks.values.forEach { it.setEnabled(true) }
                    }
                }
                "stage_mode" -> {
                    val allow = json.optBoolean("allowSpeak", true)
                    _allowMembersToSpeak.value = allow
                    if (!allow) {
                        _isMuted.value = true
                        localAudioTrack?.setEnabled(false)
                    }
                }
                "room_perms" -> {
                    val allow = json.optBoolean("allowDj", false)
                    _allowMembersPlayPause.value = allow
                    _allowMembersDj.value = allow
                }
                "host_dj" -> {
                    if (json.optString("to") != myId) return@runCatching
                    _iAmDj.value = json.optBoolean("allowed", false)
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
            Timber.w(it, "JammingVoiceEngine: failed to handle signal")
        }
    }

    private fun ensureFactory(ctx: Context, noiseCancel: Boolean) {
        if (factory == null) {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(ctx)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions(),
            )
            val adm = JavaAudioDeviceModule.builder(ctx)
                .setUseHardwareAcousticEchoCanceler(noiseCancel)
                .setUseHardwareNoiseSuppressor(noiseCancel)
                .createAudioDeviceModule()
            audioDeviceModule = adm
            factory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .createPeerConnectionFactory()
        }
        if (localAudioTrack == null) {
            val f = factory ?: return
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", noiseCancel.toString()))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", noiseCancel.toString()))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val src = f.createAudioSource(constraints)
            val track = f.createAudioTrack("chorus_mic_${myUserId ?: "me"}", src)
            track.setEnabled(!_isMuted.value)
            localAudioSource = src
            localAudioTrack = track
        }
    }

    private fun createOfferFor(peerId: String) {
        val pc = getOrCreatePeer(peerId)
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null) return
                pc.setLocalDescription(SimpleSdpObserver(), desc)
                sendRawSignal(
                    JSONObject()
                        .put("type", "offer")
                        .put("to", peerId)
                        .put("sdp", desc.description),
                )
            }
        }, constraints)
    }

    private fun getOrCreatePeer(peerId: String): PeerConnection {
        peerConnections[peerId]?.let { return it }
        val f = factory ?: error("PeerConnectionFactory not initialized")
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = f.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                sendRawSignal(
                    JSONObject()
                        .put("type", "ice")
                        .put("to", peerId)
                        .put("sdpMid", candidate.sdpMid ?: "")
                        .put("sdpMLineIndex", candidate.sdpMLineIndex)
                        .put("candidate", candidate.sdp),
                )
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track() as? AudioTrack ?: return
                track.setEnabled(!_isDeafened.value)
                remoteTracks[peerId] = track
            }

            override fun onSignalingChange(s: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) = Unit
            override fun onIceConnectionReceivingChange(b: Boolean) = Unit
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) = Unit
            override fun onAddStream(s: MediaStream?) = Unit
            override fun onRemoveStream(s: MediaStream?) = Unit
            override fun onDataChannel(d: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
        }) ?: error("Failed to create PeerConnection")

        localAudioTrack?.let { track ->
            pc.addTrack(track, listOf("chorus_voice"))
        }
        peerConnections[peerId] = pc
        return pc
    }

    private fun drainPendingIce(peerId: String, pc: PeerConnection) {
        pendingIce.remove(peerId)?.forEach {
            try {
                pc.addIceCandidate(it)
            } catch (_: Throwable) {}
        }
    }

    private fun sendRawSignal(json: JSONObject) {
        signalSender?.invoke(SIGNAL_PREFIX + json.toString())
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && _isVoiceConnected.value) {
                val speakers = mutableSetOf<String>()
                var anySpeaking = false
                peerConnections.forEach { (peerId, pc) ->
                    try {
                        pc.getStats { report ->
                            for (stat in report.statsMap.values) {
                                if (stat.type == "inbound-rtp" && stat.members["kind"] == "audio") {
                                    val level = (stat.members["audioLevel"] as? Number)?.toDouble() ?: 0.0
                                    if (level > 0.030 && !_isDeafened.value) {
                                        speakers += peerId
                                        anySpeaking = true
                                    }
                                } else if (stat.type == "media-source" && stat.members["kind"] == "audio") {
                                    val level = (stat.members["audioLevel"] as? Number)?.toDouble() ?: 0.0
                                    val myId = myUserId
                                    if (level > 0.030 && !_isMuted.value && myId != null) {
                                        speakers += myId
                                        anySpeaking = true
                                    }
                                }
                            }
                            if (anySpeaking) lastRemoteSpeakingAtMs = System.currentTimeMillis()
                            val holdDuck = anySpeaking || (System.currentTimeMillis() - lastRemoteSpeakingAtMs < 550L)
                            _speakingUserIds.value = speakers
                            _anyRemoteSpeaking.value = holdDuck && !_isDeafened.value
                        }
                    } catch (_: Throwable) {}
                }
                delay(60L)
            }
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) {
            Timber.w("JammingVoiceEngine SDP create fail: $error")
        }
        override fun onSetFailure(error: String?) {
            Timber.w("JammingVoiceEngine SDP set fail: $error")
        }
    }
}

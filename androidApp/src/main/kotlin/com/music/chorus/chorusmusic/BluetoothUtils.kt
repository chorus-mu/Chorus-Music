package pushkar.chorus.music.chorusmusic

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Earbuds
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import pushkar.chorus.music.R

enum class AudioOutputKind {
    PHONE_SPEAKER,
    EARBUDS,
    EARPODS,
    HEADPHONES,
    HEADSET,
    EXTERNAL_SPEAKER,
    SOUNDBAR,
    CAR,
    USB,
    HDMI_TV,
    HEARING_AID,
    CAST,
}

data class ActiveAudioOutput(
    val name: String,
    val kind: AudioOutputKind,
    val isExternal: Boolean,
)

private val EARPOD_KEYWORDS = listOf("airpods", "earpods", "airpod", "earpod")
private val EARBUD_KEYWORDS = listOf(
    "buds", "freebuds", "soundcore", "nothing ear", "ear (", "ear1", "ear2",
    "earbud", "in-ear", "tws", "wf-", "pods", "encok", "airdopes", "enco",
)
private val HEADSET_KEYWORDS = listOf("neckband", "bullets", "rockerz", "headset", "with mic")
private val HEADPHONE_KEYWORDS = listOf(
    "headphone", "wh-", "xm3", "xm4", "xm5", "xm6", "qc35", "qc45", "quietcomfort",
    "momentum", "studio", "hd ", "beats solo", "beats studio", "major ", "crusher",
)
private val SOUNDBAR_KEYWORDS = listOf("soundbar", "sound bar", "homepod", "theater", "theatre", "atmos")
private val SPEAKER_KEYWORDS = listOf(
    "speaker", "boombox", "jbl", "bose", "marshall", "echo", "stereo", "box",
    "party", "waves", "audio system", "sound", "music", "audio", "harman", "sony srs",
)
private val CAR_KEYWORDS = listOf(
    "android auto", "carplay", "handsfree", "hands-free", "car ", "mycar",
    "bmw", "audi", "mercedes", "toyota", "honda", "kia", "hyundai", "tata",
    "mahindra", "maruti", "suzuki", "volkswagen", "ford", "chevy", "sync",
)

fun resolveAudioOutputKind(deviceType: Int, name: String?): AudioOutputKind {
    val lower = name.orEmpty().lowercase()
    return when {
        CAR_KEYWORDS.any { it in lower } -> AudioOutputKind.CAR
        EARPOD_KEYWORDS.any { it in lower } -> AudioOutputKind.EARPODS
        EARBUD_KEYWORDS.any { it in lower } -> AudioOutputKind.EARBUDS
        SOUNDBAR_KEYWORDS.any { it in lower } -> AudioOutputKind.SOUNDBAR
        SPEAKER_KEYWORDS.any { it in lower } -> AudioOutputKind.EXTERNAL_SPEAKER
        HEADSET_KEYWORDS.any { it in lower } -> AudioOutputKind.HEADSET
        HEADPHONE_KEYWORDS.any { it in lower } -> AudioOutputKind.HEADPHONES
        deviceType == AudioDeviceInfo.TYPE_HEARING_AID -> AudioOutputKind.HEARING_AID
        deviceType == AudioDeviceInfo.TYPE_HDMI ||
            deviceType == AudioDeviceInfo.TYPE_HDMI_ARC ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && deviceType == AudioDeviceInfo.TYPE_HDMI_EARC) ||
            deviceType == AudioDeviceInfo.TYPE_DOCK -> AudioOutputKind.HDMI_TV
        deviceType == AudioDeviceInfo.TYPE_USB_HEADSET ||
            deviceType == AudioDeviceInfo.TYPE_USB_DEVICE ||
            deviceType == AudioDeviceInfo.TYPE_USB_ACCESSORY -> AudioOutputKind.USB
        deviceType == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
            deviceType == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            deviceType == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
            deviceType == AudioDeviceInfo.TYPE_AUX_LINE -> AudioOutputKind.EXTERNAL_SPEAKER
        deviceType == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> AudioOutputKind.HEADSET
        deviceType == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            deviceType == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && deviceType == AudioDeviceInfo.TYPE_BLE_HEADSET) ->
            AudioOutputKind.HEADPHONES
        else -> AudioOutputKind.PHONE_SPEAKER
    }
}

fun getActiveAudioOutput(
    context: Context,
    isCasting: Boolean = false,
    castName: String? = null,
): ActiveAudioOutput {
    if (isCasting) {
        return ActiveAudioOutput(
            name = castName?.takeIf { it.isNotBlank() } ?: "Cast device",
            kind = AudioOutputKind.CAST,
            isExternal = true,
        )
    }
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()

    val priorityOrder = buildList {
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(AudioDeviceInfo.TYPE_BLE_HEADSET)
            add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
        }
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        add(AudioDeviceInfo.TYPE_HEARING_AID)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        add(AudioDeviceInfo.TYPE_USB_DEVICE)
        add(AudioDeviceInfo.TYPE_HDMI)
        add(AudioDeviceInfo.TYPE_HDMI_ARC)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(AudioDeviceInfo.TYPE_HDMI_EARC)
        }
        add(AudioDeviceInfo.TYPE_LINE_DIGITAL)
        add(AudioDeviceInfo.TYPE_LINE_ANALOG)
        add(AudioDeviceInfo.TYPE_AUX_LINE)
    }

    for (type in priorityOrder) {
        val match = devices.firstOrNull { it.type == type } ?: continue
        val label = match.productName?.toString()?.takeIf { it.isNotBlank() }
        val kind = resolveAudioOutputKind(type, label)
        val fallbackLabel = when (kind) {
            AudioOutputKind.EARPODS -> "EarPods"
            AudioOutputKind.EARBUDS -> "Earbuds"
            AudioOutputKind.HEADPHONES -> "Headphones"
            AudioOutputKind.HEADSET -> "Headset"
            AudioOutputKind.SOUNDBAR -> "Soundbar"
            AudioOutputKind.EXTERNAL_SPEAKER -> "Speaker"
            AudioOutputKind.CAR -> "Car audio"
            AudioOutputKind.USB -> "USB audio"
            AudioOutputKind.HDMI_TV -> "TV / HDMI"
            AudioOutputKind.HEARING_AID -> "Hearing aid"
            AudioOutputKind.CAST -> "Cast device"
            AudioOutputKind.PHONE_SPEAKER -> "This phone"
        }
        return ActiveAudioOutput(
            name = label ?: fallbackLabel,
            kind = kind,
            isExternal = kind != AudioOutputKind.PHONE_SPEAKER,
        )
    }

    return ActiveAudioOutput(
        name = "This phone",
        kind = AudioOutputKind.PHONE_SPEAKER,
        isExternal = false,
    )
}

@Composable
fun rememberActiveAudioOutput(
    isCasting: Boolean = false,
    castName: String? = null,
): ActiveAudioOutput {
    val context = LocalContext.current
    var activeOutput by remember(context, isCasting, castName) {
        mutableStateOf(getActiveAudioOutput(context, isCasting, castName))
    }

    DisposableEffect(context, isCasting, castName) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                activeOutput = getActiveAudioOutput(context, isCasting, castName)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                activeOutput = getActiveAudioOutput(context, isCasting, castName)
            }
        }
        audioManager?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose {
            audioManager?.unregisterAudioDeviceCallback(callback)
        }
    }

    return activeOutput
}

@Composable
fun AudioOutputIcon(
    kind: AudioOutputKind,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    when (kind) {
        AudioOutputKind.EARPODS -> {
            Icon(
                painter = painterResource(R.drawable.ic_audio_earpods),
                contentDescription = contentDescription,
                tint = tint,
                modifier = modifier,
            )
        }
        AudioOutputKind.PHONE_SPEAKER -> Icon(
            painter = painterResource(R.drawable.ic_audio_airplay),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier,
        )
        AudioOutputKind.EARBUDS -> Icon(
            painter = painterResource(R.drawable.ic_audio_buds),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier,
        )
        AudioOutputKind.HEADPHONES -> Icon(Icons.Rounded.Headphones, contentDescription, modifier, tint)
        AudioOutputKind.HEADSET -> Icon(Icons.Rounded.HeadsetMic, contentDescription, modifier, tint)
        AudioOutputKind.EXTERNAL_SPEAKER -> Icon(
            painter = painterResource(R.drawable.ic_audio_speaker),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier,
        )
        AudioOutputKind.SOUNDBAR -> Icon(Icons.Rounded.SpeakerGroup, contentDescription, modifier, tint)
        AudioOutputKind.CAR -> Icon(Icons.Rounded.DirectionsCar, contentDescription, modifier, tint)
        AudioOutputKind.USB -> Icon(Icons.Rounded.Usb, contentDescription, modifier, tint)
        AudioOutputKind.HDMI_TV -> Icon(Icons.Rounded.Tv, contentDescription, modifier, tint)
        AudioOutputKind.HEARING_AID -> Icon(Icons.Rounded.Hearing, contentDescription, modifier, tint)
        AudioOutputKind.CAST -> Icon(Icons.Rounded.CastConnected, contentDescription, modifier, tint)
    }
}

fun isBluetoothHeadphoneConnected(context: Context): Boolean {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val audioDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    return audioDevices.any { device ->
        device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
    }
}

fun getConnectedBluetoothDeviceName(context: Context): String? {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val audioDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

    val activeBluetoothDevice = audioDevices.find { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        ?: audioDevices.find { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }

    return activeBluetoothDevice?.productName?.toString()
}

fun isBuds(name: String?): Boolean {
    val kind = resolveAudioOutputKind(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, name)
    return kind == AudioOutputKind.EARBUDS || kind == AudioOutputKind.EARPODS
}

fun isSpeaker(name: String?): Boolean {
    val kind = resolveAudioOutputKind(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, name)
    return kind == AudioOutputKind.EXTERNAL_SPEAKER || kind == AudioOutputKind.SOUNDBAR
}

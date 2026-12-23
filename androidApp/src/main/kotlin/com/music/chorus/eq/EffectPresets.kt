package pushkar.chorus.music.eq

import kotlinx.serialization.Serializable

/**
 * Full Audio Effects & Reverb preset schema matching Desktop's `effect-presets.ts`
 * so Android and Desktop share identical presets, room definitions, and controls.
 */
@Serializable
data class ReverbSettings(
    val enabled: Boolean = false,
    val preset: Int = 3, // 1..6 matching Desktop ROOMS order
    val dry: Int = 100, // 0..100 %
    val wet: Int = 25, // 0..100 %
    val decay: Float = 1.1f, // 0.1..10.0 s
    val preDelay: Int = 0, // 0..200 ms
    val damping: Int = 8000, // 500..20000 Hz
    val reflections: Int = 100, // 0..100 %
)

@Serializable
data class AudioEffectSettings(
    val speed: Float = 1.0f, // 0.5..2.0 (step 0.05)
    val semitones: Int = 0, // -12..+12
    val reverb: ReverbSettings = ReverbSettings(),
    val spatial8dEnabled: Boolean = false,
    val spatial8dSpeed: Float = 0.14f,
    val spatial8dDepth: Float = 0.75f,
    val stereoWidener: Boolean = false,
)

@Serializable
data class SavedEffectPreset(
    val name: String,
    val settings: AudioEffectSettings,
)

object EffectPresets {
    data class RoomPreset(
        val id: Int,
        val key: String,
        val label: String,
        val naturalDecaySec: Float,
    )

    val ROOMS = listOf(
        RoomPreset(1, "small_room", "Small Room", 0.4f),
        RoomPreset(2, "medium_room", "Medium Room", 0.7f),
        RoomPreset(3, "large_room", "Large Room", 1.1f),
        RoomPreset(4, "medium_hall", "Medium Hall", 1.8f),
        RoomPreset(5, "large_hall", "Large Hall", 3.2f),
        RoomPreset(6, "plate", "Plate", 1.8f),
    )

    val DEFAULT_REVERB = ReverbSettings()

    fun withRoom(reverb: ReverbSettings, roomId: Int): ReverbSettings {
        val room = ROOMS.firstOrNull { it.id == roomId } ?: ROOMS[2]
        return reverb.copy(enabled = true, preset = room.id, decay = room.naturalDecaySec)
    }

    val BUILTIN = listOf(
        "original" to AudioEffectSettings(speed = 1.0f, semitones = 0, reverb = DEFAULT_REVERB),
        "slowed" to AudioEffectSettings(
            speed = 0.85f,
            semitones = -3,
            reverb = withRoom(DEFAULT_REVERB, 4).copy(wet = 40),
        ),
        "nightcore" to AudioEffectSettings(
            speed = 1.2f,
            semitones = 3,
            reverb = withRoom(DEFAULT_REVERB, 6).copy(wet = 15, decay = 1.2f, preDelay = 20),
        ),
        "practice" to AudioEffectSettings(speed = 0.75f, semitones = 0, reverb = DEFAULT_REVERB),
        "hall" to AudioEffectSettings(speed = 1.0f, semitones = 0, reverb = withRoom(DEFAULT_REVERB, 5)),
    )

    fun labelFor(id: String): String = when (id) {
        "original" -> "Original"
        "slowed" -> "Slowed + Reverb"
        "nightcore" -> "Nightcore"
        "practice" -> "Practice"
        "hall" -> "Hall"
        else -> id.replaceFirstChar { it.uppercase() }
    }
}

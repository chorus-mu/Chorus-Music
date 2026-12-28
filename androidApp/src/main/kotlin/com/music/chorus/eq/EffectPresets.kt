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
data class Spatial360Settings(
    val enabled: Boolean = false,
    val mode: String = "studio_sphere", // studio_sphere, live_arena, intimate_dome, cinema_360
    val width: Float = 0.72f, // 0..1
    val elevation: Float = 0.55f, // 0..1
    val vocalFocus: Float = 0.65f, // 0..1
    val earProfile: String = "standard", // small, standard, wide
    val headDrift: Boolean = false,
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
    val stereoWidth: Float = 1.35f,
    val spatial360: Spatial360Settings = Spatial360Settings(),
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

    data class Spatial360Mode(
        val id: String,
        val label: String,
        val subtitle: String,
        val width: Float,
        val elevation: Float,
        val vocalFocus: Float,
    )

    val SPATIAL_360_MODES = listOf(
        Spatial360Mode(
            id = "studio_sphere",
            label = "Studio Sphere",
            subtitle = "Balanced 360° reference stage",
            width = 0.72f,
            elevation = 0.55f,
            vocalFocus = 0.65f,
        ),
        Spatial360Mode(
            id = "live_arena",
            label = "Live Arena",
            subtitle = "Wide venue wrap with tall air",
            width = 0.94f,
            elevation = 0.78f,
            vocalFocus = 0.50f,
        ),
        Spatial360Mode(
            id = "intimate_dome",
            label = "Intimate Dome",
            subtitle = "Forward vocals with soft wrap",
            width = 0.52f,
            elevation = 0.42f,
            vocalFocus = 0.85f,
        ),
        Spatial360Mode(
            id = "cinema_360",
            label = "Cinema 360",
            subtitle = "Deep side & rear separation",
            width = 1.00f,
            elevation = 0.68f,
            vocalFocus = 0.58f,
        ),
    )

    val EAR_PROFILES = listOf(
        "small" to "Small",
        "standard" to "Standard",
        "wide" to "Wide",
    )

    fun withSpatial360Mode(current: Spatial360Settings, modeId: String): Spatial360Settings {
        val m = SPATIAL_360_MODES.firstOrNull { it.id == modeId } ?: SPATIAL_360_MODES.first()
        return current.copy(
            enabled = true,
            mode = m.id,
            width = m.width,
            elevation = m.elevation,
            vocalFocus = m.vocalFocus,
        )
    }

    fun spatial360Label(modeId: String): String =
        SPATIAL_360_MODES.firstOrNull { it.id == modeId }?.label ?: "Studio Sphere"

    fun earProfileLabel(id: String): String =
        EAR_PROFILES.firstOrNull { it.first == id }?.second ?: "Standard"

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

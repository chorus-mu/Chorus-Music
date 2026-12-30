package pushkar.chorus.music.chorusmotionart

import pushkar.chorus.music.motionart.MotionArt
import kotlinx.serialization.Serializable

@Serializable
data class ChorusMotionArtManifest(
    val items: List<ChorusMotionArtItem> = emptyList()
)

@Serializable
data class ChorusMotionArtItem(
    val song: String,
    val artist: String,
    val url: String
)

object ChorusMotionArtProvider {
    suspend fun fetchCanvases(): List<ChorusMotionArtItem> {
        return emptyList()
    }

    suspend fun getBySongArtist(
        song: String,
        artist: String,
    ): MotionArt? {
        return null
    }
}

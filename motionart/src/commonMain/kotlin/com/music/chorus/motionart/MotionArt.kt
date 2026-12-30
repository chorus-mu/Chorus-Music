package pushkar.chorus.music.motionart

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MotionArt(
    val name: String? = null,
    val artist: String? = null,
    @SerialName("albumId")
    val albumId: String? = null,
    val albumName: String? = null,
    val static: String? = null,
    val animated: String? = null,
    val videoUrl: String? = null,
) {
    val preferredAnimationUrl: String?
        get() = animated ?: videoUrl
}

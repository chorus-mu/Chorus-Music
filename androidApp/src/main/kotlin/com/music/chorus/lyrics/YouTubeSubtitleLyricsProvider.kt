package pushkar.chorus.music.lyrics

import android.content.Context
import com.music.innertube.YouTube

object YouTubeSubtitleLyricsProvider : LyricsProvider {
    override val name = "YouTube Subtitle"

    override fun isEnabled(context: Context) = true

    private val YOUTUBE_ID = Regex("""[A-Za-z0-9_-]{11}""")

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = if (!YOUTUBE_ID.matches(id)) {
        Result.failure(IllegalArgumentException("Not a YouTube video ID"))
    } else {
        YouTube.transcript(id)
    }
}

package pushkar.chorus.music.lyrics

import android.content.Context
import kotlinx.coroutines.CancellationException
import pushkar.chorus.music.constants.EnableJioSaavnLyricsKey
import pushkar.chorus.music.lyrics.synced.JioSaavnLyrics
import pushkar.chorus.music.lyrics.synced.artistForLyricsSearch
import pushkar.chorus.music.lyrics.synced.forLyricsSearch
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.get

object JioSaavnLyricsProvider : LyricsProvider {
    override val name: String = "JioSaavn"

    override fun isEnabled(context: Context): Boolean = context.dataStore[EnableJioSaavnLyricsKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = try {
        val lyrics = JioSaavnLyrics.lyrics(
            title = title.forLyricsSearch(),
            artist = artist.artistForLyricsSearch(),
        )
        if (lyrics.isNullOrBlank()) Result.failure(NoSuchElementException("No lyrics found on JioSaavn"))
        else Result.success(lyrics)
    } catch (c: CancellationException) {
        throw c
    } catch (e: Exception) {
        Result.failure(e)
    }
}

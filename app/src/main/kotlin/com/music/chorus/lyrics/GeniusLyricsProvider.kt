package pushkar.chorus.music.lyrics

import android.content.Context
import kotlinx.coroutines.CancellationException
import pushkar.chorus.music.constants.EnableGeniusKey
import pushkar.chorus.music.lyrics.synced.Genius
import pushkar.chorus.music.lyrics.synced.artistForLyricsSearch
import pushkar.chorus.music.lyrics.synced.forLyricsSearch
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.get

object GeniusLyricsProvider : LyricsProvider {
    override val name: String = "Genius"

    override fun isEnabled(context: Context): Boolean = context.dataStore[EnableGeniusKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = try {
        val lines = Genius.lyrics(
            title = title.forLyricsSearch(),
            artist = artist.artistForLyricsSearch(),
        )
        if (lines.isNullOrEmpty()) Result.failure(NoSuchElementException("No lyrics found on Genius"))
        else Result.success(lines.joinToString("\n") { it.text })
    } catch (c: CancellationException) {
        throw c
    } catch (e: Exception) {
        Result.failure(e)
    }
}

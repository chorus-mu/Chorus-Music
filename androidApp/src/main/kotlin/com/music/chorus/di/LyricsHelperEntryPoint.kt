package pushkar.chorus.music.di

import androidx.media3.datasource.cache.SimpleCache
import pushkar.chorus.music.lyrics.LyricsHelper
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LyricsHelperEntryPoint {
    fun lyricsHelper(): LyricsHelper

    @PlayerCache
    fun playerCache(): SimpleCache

    @DownloadCache
    fun downloadCache(): SimpleCache
}

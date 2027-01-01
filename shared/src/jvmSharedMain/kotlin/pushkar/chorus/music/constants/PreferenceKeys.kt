package pushkar.chorus.music.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.LocalDateTime
import java.time.ZoneOffset

import com.music.innertube.models.IpVersion

val IsFirstRunKey = booleanPreferencesKey("isFirstRun")
val DataSaverEnabledKey = booleanPreferencesKey("dataSaverEnabled")
val SpotifySpDcKey = stringPreferencesKey("spotify_sp_dc")
val SpotifySpKeyKey = stringPreferencesKey("spotify_sp_key")
val SpotifyAccountNameKey = stringPreferencesKey("spotify_account_name")
val SpotifyAccountAvatarUrlKey = stringPreferencesKey("spotify_account_avatar_url")
val SpotifyAccessTokenKey = stringPreferencesKey("spotify_access_token")
val SpotifyAccessTokenExpiresAtKey = longPreferencesKey("spotify_access_token_expires_at")
val EnableDynamicIconKey = booleanPreferencesKey("enableDynamicIcon")

val EnableHighRefreshRateKey = booleanPreferencesKey("enableHighRefreshRate")
val EnableHapticsKey = booleanPreferencesKey("enableHaptics")

val DynamicThemeKey = booleanPreferencesKey("dynamicTheme")
val SelectedThemeColorKey = intPreferencesKey("selectedThemeColor")
val DarkModeKey = stringPreferencesKey("darkMode")
val PureBlackKey = booleanPreferencesKey("pureBlack")
val MonochromeModeKey = booleanPreferencesKey("monochromeMode")
val NothingThemeKey = booleanPreferencesKey("nothingTheme")
val MultiColorThemeEnabledKey = booleanPreferencesKey("multiColorThemeEnabled")
val MultiColorPresetIdKey = stringPreferencesKey("multiColorPresetId")
val MultiColorBlendIntensityKey = floatPreferencesKey("multiColorBlendIntensity")
val GradientWashEnabledKey = booleanPreferencesKey("gradientWashEnabled")
val CustomSecondaryColorKey = intPreferencesKey("customSecondaryColor")
val CustomTertiaryColorKey = intPreferencesKey("customTertiaryColor")
val DynamicSingleColorKey = booleanPreferencesKey("dynamicSingleColor")
val DynamicColorModeKey = stringPreferencesKey("dynamicColorMode")
val CollapseNavBarOnScrollKey = booleanPreferencesKey("collapseNavBarOnScroll")
val LastPlayerScreenKey = stringPreferencesKey("lastPlayerScreen")
val ListenTogetherInTopBarKey = booleanPreferencesKey("listenTogetherInTopBar")
val DjMixEnabledKey = booleanPreferencesKey("djMixEnabled")
val DjMixPickBestKey = booleanPreferencesKey("djMixPickBest")
val DjMixDualDeckKey = booleanPreferencesKey("djMixDualDeck")
val DjMixStyleKey = stringPreferencesKey("djMixStyle")
val DjMixLengthKey = stringPreferencesKey("djMixLength")
val DjMixStuntsKey = booleanPreferencesKey("djMixStunts")
val ChorusCuesEnabledKey = booleanPreferencesKey("ChorusCuesEnabled")
val ChorusCuesAutoplayKey = booleanPreferencesKey("ChorusCuesAutoplay")
val ChorusCuesAutoNextKey = booleanPreferencesKey("ChorusCuesAutoNext")
val ChorusCuesHideRecentKey = booleanPreferencesKey("ChorusCuesHideRecent")
val ChorusCuesAnimatedBackgroundKey = booleanPreferencesKey("ChorusCuesAnimatedBackground")
val ChorusCuesLyricsKey = booleanPreferencesKey("ChorusCuesLyrics")
val ChorusCuesCellularPrefetchKey = booleanPreferencesKey("ChorusCuesCellularPrefetch")
val ShowBestPartKey = booleanPreferencesKey("showBestPart")
val AudioReverbPresetKey = stringPreferencesKey("audioReverbPreset")
val AudioReverbRoomSizeKey = floatPreferencesKey("audioReverbRoomSize")
val AudioReverbWetKey = floatPreferencesKey("audioReverbWet")
val AudioSpatial8dEnabledKey = booleanPreferencesKey("audioSpatial8dEnabled")
val AudioSpatial8dSpeedKey = floatPreferencesKey("audioSpatial8dSpeed")
val AudioSpatial8dDepthKey = floatPreferencesKey("audioSpatial8dDepth")
val AudioStereoWidenerKey = booleanPreferencesKey("audioStereoWidener")
val PureBlackMiniPlayerKey = booleanPreferencesKey("pureBlackMiniPlayer")
val MiniPlayerOutlineKey = booleanPreferencesKey("miniPlayerOutline")
val DensityScaleKey = floatPreferencesKey("density_scale_factor")
val CustomDensityScaleKey = floatPreferencesKey("custom_density_scale_value")

enum class DensityScale(val value: Float, val label: String) {
    NATIVE(1.0f, "Native (100%)"),
    SLIGHTLY_COMPACT(0.85f, "Slightly Compact (85%)"),
    COMPACT(0.75f, "Compact (75%)"),
    VERY_COMPACT(0.65f, "Very Compact (65%)"),
    ULTRA_COMPACT(0.55f, "Ultra Compact (55%)");

    companion object {
        fun fromValue(value: Float): DensityScale = entries.find { it.value == value } ?: NATIVE
    }
}

val DefaultOpenTabKey = stringPreferencesKey("defaultOpenTab")
val SlimNavBarKey = booleanPreferencesKey("slimNavBar")
val GridItemsSizeKey = stringPreferencesKey("gridItemSize")
val SliderStyleKey = stringPreferencesKey("sliderStyle")
val SquigglySliderKey = booleanPreferencesKey("squigglySlider")
val SwipeToSongKey = booleanPreferencesKey("SwipeToSong")
val SwipeToRemoveSongKey = booleanPreferencesKey("SwipeToRemoveSong")
val UseNewMiniPlayerDesignKey = booleanPreferencesKey("useNewMiniPlayerDesign")
val ShowCodecOnPlayerKey = booleanPreferencesKey("showCodecOnPlayer")
val HidePlayerSliderKey = booleanPreferencesKey("hidePlayerSlider")
val HidePlayerThumbnailKey = booleanPreferencesKey("hidePlayerThumbnail")
val ThumbnailCornerRadiusKey = floatPreferencesKey("thumbnailCornerRadius")
val CropAlbumArtKey = booleanPreferencesKey("cropAlbumArt")
val PauseOnMute = booleanPreferencesKey("pauseOnMute")
val ResumeOnBluetoothConnectKey = booleanPreferencesKey("resumeOnBluetoothConnect")
val DeveloperModeKey = booleanPreferencesKey("developerMode")

enum class SliderStyle {
    DEFAULT,
    WAVY,
    SLIM,
    CAPSULE,
    WAVEFORM,
    DOT_MATRIX,
    MINIMAL,
}

const val SYSTEM_DEFAULT = "SYSTEM_DEFAULT"
val AppLanguageKey = stringPreferencesKey("appLanguage")
val ContentLanguageKey = stringPreferencesKey("contentLanguage")
val ContentCountryKey = stringPreferencesKey("contentCountry")
val SuggestionRegionKey = stringPreferencesKey("suggestionRegion")
val EnableKugouKey = booleanPreferencesKey("enableKugou")
val EnableLrcLibKey = booleanPreferencesKey("enableLrclib")
val EnableBetterLyricsKey = booleanPreferencesKey("enableBetterLyrics")
val EnableSimpMusicKey = booleanPreferencesKey("enableSimpMusic")
val EnableYouLyPlusKey = booleanPreferencesKey("enableYouLyPlus")
val EnablePaxsenixKey = booleanPreferencesKey("enablePaxsenix")
val EnableGeniusKey = booleanPreferencesKey("enableGenius")
val EnablePetitLyricsKey = booleanPreferencesKey("enablePetitLyrics")
val EnableJioSaavnLyricsKey = booleanPreferencesKey("enableJioSaavnLyrics")
val HideExplicitKey = booleanPreferencesKey("hideExplicit")
val SponsorBlockEnabledKey = booleanPreferencesKey("sponsor_block_enabled")
val HideVideoSongsKey = booleanPreferencesKey("hideVideoSongs")
val HideYoutubeShortsKey = booleanPreferencesKey("hideYoutubeShorts")
val ShowArtistDescriptionKey = booleanPreferencesKey("showArtistDescription")
val ShowArtistSubscriberCountKey = booleanPreferencesKey("showArtistSubscriberCount")
val ShowMonthlyListenersKey = booleanPreferencesKey("showMonthlyListeners")
val ShowArtistVideoKey = booleanPreferencesKey("showArtistVideo")
val ShowArtistBackgroundVideoKey = booleanPreferencesKey("showArtistBackgroundVideo")
val ProxyEnabledKey = booleanPreferencesKey("proxyEnabled")
val ProxyUrlKey = stringPreferencesKey("proxyUrl")
val ProxyTypeKey = stringPreferencesKey("proxyType")
val ProxyUsernameKey = stringPreferencesKey("proxyUsername")
val ProxyPasswordKey = stringPreferencesKey("proxyPassword")
val YtmSyncKey = booleanPreferencesKey("ytmSync")
val SelectedYtmPlaylistsKey = stringPreferencesKey("selectedYtmPlaylists")

val ShowAudioFallbackToastKey = booleanPreferencesKey("show_audio_fallback_toast")
val AudioQualityKey = stringPreferencesKey("audioQuality")
val IpVersionKey = stringPreferencesKey("ipVersion")

enum class AudioQuality {
    AUTO,
    HIGH,
    LOW,
}

val DownloadQualityKey = stringPreferencesKey("downloadQuality")

enum class DownloadQuality {
    AUTO,
    HIGH,
    LOW,
}

val AudioOffload = booleanPreferencesKey("enableOffload")

val PersistentQueueKey = booleanPreferencesKey("persistentQueue")
val PersistentShuffleAcrossQueuesKey = booleanPreferencesKey("persistentShuffleAcrossQueues")
val RememberShuffleAndRepeatKey = booleanPreferencesKey("rememberShuffleAndRepeat")
val ShuffleModeKey = booleanPreferencesKey("shuffleMode")
val SkipSilenceKey = booleanPreferencesKey("skipSilence")
val SkipSilenceInstantKey = booleanPreferencesKey("skipSilenceInstant")
val AudioNormalizationKey = booleanPreferencesKey("audioNormalization")
val AutoLoadMoreKey = booleanPreferencesKey("autoLoadMore")
val SimilarContent = booleanPreferencesKey("similarContent")
val AutoSkipNextOnErrorKey = booleanPreferencesKey("autoSkipNextOnError")
val StopMusicOnTaskClearKey = booleanPreferencesKey("stopMusicOnTaskClear")
val ShufflePlaylistFirstKey = booleanPreferencesKey("shufflePlaylistFirst")

val MaxImageCacheSizeKey = intPreferencesKey("maxImageCacheSize")
val MaxSongCacheSizeKey = intPreferencesKey("maxSongCacheSize")
val ExportDirectoryUriKey = stringPreferencesKey("exportDirectoryUri")
val ExportingSongIdsKey = stringPreferencesKey("exportingSongIds")
val ExportedSongIdsKey = stringPreferencesKey("exportedSongIds")
val EnableExportAsMp3Key = booleanPreferencesKey("enableExportAsMp3")

val PauseListenHistoryKey = booleanPreferencesKey("pauseListenHistory")
val PauseSearchHistoryKey = booleanPreferencesKey("pauseSearchHistory")
val DisableScreenshotKey = booleanPreferencesKey("disableScreenshot")

val EnableGoogleCastKey = booleanPreferencesKey("enableGoogleCast")

val LastFMSessionKey = stringPreferencesKey("lastfmSession")
val LastFMUsernameKey = stringPreferencesKey("lastfmUsername")
val EnableLastFMScrobblingKey = booleanPreferencesKey("lastfmScrobblingEnable")
val LastFMUseNowPlaying = booleanPreferencesKey("lastfmUseNowPlaying")

val LastFMUseSendLikes = booleanPreferencesKey("lastfmUseSendLikes")

val ScrobbleDelayPercentKey = floatPreferencesKey("scrobbleDelayPercent")
val ScrobbleMinSongDurationKey = intPreferencesKey("scrobbleMinSongDuration")
val ScrobbleDelaySecondsKey = intPreferencesKey("scrobbleDelaySeconds")

val ChipSortTypeKey = stringPreferencesKey("chipSortType")
val SongSortTypeKey = stringPreferencesKey("songSortType")
val SongSortDescendingKey = booleanPreferencesKey("songSortDescending")
val PlaylistSongSortTypeKey = stringPreferencesKey("playlistSongSortType")
val PlaylistSongSortDescendingKey = booleanPreferencesKey("playlistSongSortDescending")
val AutoPlaylistSongSortTypeKey = stringPreferencesKey("autoPlaylistSongSortType")
val AutoPlaylistSongSortDescendingKey = booleanPreferencesKey("autoPlaylistSongSortDescending")
val ArtistSortTypeKey = stringPreferencesKey("artistSortType")
val ArtistSortDescendingKey = booleanPreferencesKey("artistSortDescending")
val AlbumSortTypeKey = stringPreferencesKey("albumSortType")
val AlbumSortDescendingKey = booleanPreferencesKey("albumSortDescending")
val PlaylistSortTypeKey = stringPreferencesKey("playlistSortType")
val PlaylistSortDescendingKey = booleanPreferencesKey("playlistSortDescending")
val AddToPlaylistSortTypeKey = stringPreferencesKey("addToPlaylistSortType")
val AddToPlaylistSortDescendingKey = booleanPreferencesKey("addToPlaylistSortDescending")
val ArtistSongSortTypeKey = stringPreferencesKey("artistSongSortType")
val ArtistSongSortDescendingKey = booleanPreferencesKey("artistSongSortDescending")
val MixSortTypeKey = stringPreferencesKey("mixSortType")
val MixSortDescendingKey = booleanPreferencesKey("albumSortDescending")

val LocalSongsMinDurationSecondsKey = intPreferencesKey("local_songs_min_duration_seconds")
val LocalSongsExcludedFoldersKey = stringSetPreferencesKey("local_songs_excluded_folders")
val LocalStorageDirsKey = stringSetPreferencesKey("local_storage_dirs")
val DiscordTokenKey = stringPreferencesKey("discord_token")
val DiscordRefreshTokenKey = stringPreferencesKey("discord_refresh_token")
val DiscordTokenExpiresAtKey = longPreferencesKey("discord_token_expires_at")
val DiscordNameKey = stringPreferencesKey("discord_name")
val DiscordUsernameKey = stringPreferencesKey("discord_username")
val DiscordAvatarUrlKey = stringPreferencesKey("discord_avatar_url")
val EnableDiscordRPCKey = booleanPreferencesKey("enable_discord_rpc")
val DiscordShowWhenPausedKey = booleanPreferencesKey("discord_show_when_paused")
val DiscordPresenceStatusKey = stringPreferencesKey("discord_presence_status")
val DiscordActivityTypeKey = stringPreferencesKey("discord_activity_type")
val DiscordActivityNameKey = stringPreferencesKey("discord_activity_name")
val DiscordActivityDetailsKey = stringPreferencesKey("discord_activity_details")
val DiscordActivityStateKey = stringPreferencesKey("discord_activity_state")
val DiscordActivityPlatformKey = stringPreferencesKey("discord_activity_platform")
val DiscordLargeImageTypeKey = stringPreferencesKey("discord_large_image_type")
val DiscordLargeImageCustomUrlKey = stringPreferencesKey("discord_large_image_custom_url")

val DiscordSmallImageTypeKey = stringPreferencesKey("discord_small_image_type")
val DiscordSmallImageCustomUrlKey = stringPreferencesKey("discord_small_image_custom_url")
val DiscordActivityButton1EnabledKey = booleanPreferencesKey("discord_activity_button1_enabled")
val DiscordActivityButton1LabelKey = stringPreferencesKey("discord_activity_button1_label")
val DiscordActivityButton1UrlSourceKey = stringPreferencesKey("discord_activity_button1_url_source")
val DiscordActivityButton1CustomUrlKey = stringPreferencesKey("discord_activity_button1_custom_url")
val DiscordActivityButton2EnabledKey = booleanPreferencesKey("discord_activity_button2_enabled")
val DiscordActivityButton2LabelKey = stringPreferencesKey("discord_activity_button2_label")
val DiscordActivityButton2UrlSourceKey = stringPreferencesKey("discord_activity_button2_url_source")
val DiscordActivityButton2CustomUrlKey = stringPreferencesKey("discord_activity_button2_custom_url")
val LocalSongsSortTypeKey = stringPreferencesKey("local_songs_sort_type")
val LocalSongsSortDescendingKey = booleanPreferencesKey("local_songs_sort_descending")

val SongFilterKey = stringPreferencesKey("songFilter")
val ArtistFilterKey = stringPreferencesKey("artistFilter")
val AlbumFilterKey = stringPreferencesKey("albumFilter")

val LastLikeSongSyncKey = longPreferencesKey("last_like_song_sync")
val LastLibSongSyncKey = longPreferencesKey("last_library_song_sync")
val LastAlbumSyncKey = longPreferencesKey("last_album_sync")
val LastArtistSyncKey = longPreferencesKey("last_artist_sync")
val LastPlaylistSyncKey = longPreferencesKey("last_playlist_sync")
val LastFullSyncKey = longPreferencesKey("last_full_sync")

const val SYNC_COOLDOWN = 30 * 60L

val ArtistViewTypeKey = stringPreferencesKey("artistViewType")
val AlbumViewTypeKey = stringPreferencesKey("albumViewType")
val PlaylistViewTypeKey = stringPreferencesKey("playlistViewType")

val PlaylistEditLockKey = booleanPreferencesKey("playlistEditLock")
val QuickPicksKey = stringPreferencesKey("discover")
val AutoSlideQuickPicksKey = booleanPreferencesKey("autoSlideQuickPicks")
val PreferredLyricsProviderKey = stringPreferencesKey("lyricsProvider")
val LyricsProviderOrderKey = stringPreferencesKey("lyricsProviderOrder")
val QueueEditLockKey = booleanPreferencesKey("queueEditLockV2")
val RandomizeHomeOrderKey = booleanPreferencesKey("randomizeHomeOrder")
val AlbumMotionArtEnabledKey = booleanPreferencesKey("albumMotionArtEnabled")

val ShowLikedPlaylistKey = booleanPreferencesKey("show_liked_playlist")
val ShowDownloadedPlaylistKey = booleanPreferencesKey("show_downloaded_playlist")
val ShowExportedPlaylistKey = booleanPreferencesKey("show_exported_playlist")
val ShowTopPlaylistKey = booleanPreferencesKey("show_top_playlist")
val ShowCachedPlaylistKey = booleanPreferencesKey("show_cached_playlist")
val ShowUploadedPlaylistKey = booleanPreferencesKey("show_uploaded_playlist")
val EnablePlayerSwipeKey = booleanPreferencesKey("enable_player_swipe")
val ShowSpeedDialKey = booleanPreferencesKey("showSpeedDial")

enum class LibraryViewType {
    LIST,
    GRID,
    ;

    fun toggle() =
        when (this) {
            LIST -> GRID
            GRID -> LIST
        }
}

enum class SongFilter {
    LIBRARY,
    LIKED,
    DOWNLOADED,
    UPLOADED,
    EXPORTED
}

enum class ArtistFilter {
    LIBRARY,
    LIKED
}

enum class AlbumFilter {
    LIBRARY,
    LIKED,
    UPLOADED
}

enum class SongSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class PlaylistSongSortType {
    CUSTOM,
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class AutoPlaylistSongSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class ArtistSortType {
    CREATE_DATE,
    NAME,
    SONG_COUNT,
    PLAY_TIME,
}

enum class ArtistSongSortType {
    CREATE_DATE,
    NAME,
    PLAY_TIME,
}

enum class AlbumSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    YEAR,
    SONG_COUNT,
    LENGTH,
    PLAY_TIME,
}

enum class PlaylistSortType {
    CREATE_DATE,
    NAME,
    SONG_COUNT,
    LAST_UPDATED,
}

enum class MixSortType {
    CREATE_DATE,
    NAME,
    LAST_UPDATED,
}

enum class GridItemSize {
    BIG,
    SMALL,
}

enum class MyTopFilter {
    ALL_TIME,
    DAY,
    WEEK,
    MONTH,
    YEAR,
    ;

    fun toTimeMillis(): Long =
        when (this) {
            DAY ->
                LocalDateTime
                    .now()
                    .minusDays(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            WEEK ->
                LocalDateTime
                    .now()
                    .minusWeeks(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            MONTH ->
                LocalDateTime
                    .now()
                    .minusMonths(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            YEAR ->
                LocalDateTime
                    .now()
                    .minusMonths(12)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()

            ALL_TIME -> 0
        }
}

enum class QuickPicks {
    QUICK_PICKS,
    LAST_LISTEN,
}

enum class PreferredLyricsProvider {
    LRCLIB,
    KUGOU,
    BETTER_LYRICS,
    SIMPMUSIC,
    YOULYPLUS,
    PAXSENIX,
    UNISON,
    MUSIXMATCH,
    LRC_RED,
    BINI_LYRICS,
    YOUTUBE_MUSIC,
    YOUTUBE_SUBTITLE,
    GENIUS,
    MEGALOBIZ
}

enum class PlayerStyle {
    DEFAULT,
    CLASSIC
}

enum class DefaultPlayerTheme {
    MESH,
    LIVING_MESH,
    LEGACY,
    SIMPLE,
}

enum class SurfaceBackdropTheme {
    MATCH_PLAYER,
    MESH,
    LIVING_MESH,
    LEGACY,
    SIMPLE;

    fun resolve(defaultTheme: DefaultPlayerTheme): DefaultPlayerTheme = when (this) {
        MATCH_PLAYER -> defaultTheme
        MESH -> DefaultPlayerTheme.MESH
        LIVING_MESH -> DefaultPlayerTheme.LIVING_MESH
        LEGACY -> DefaultPlayerTheme.LEGACY
        SIMPLE -> DefaultPlayerTheme.SIMPLE
    }
}

val LockscreenPlayerThemeKey = stringPreferencesKey("lockscreenPlayerTheme")
val AmbientPlayerThemeKey = stringPreferencesKey("ambientPlayerTheme")

enum class AmbientLayoutStyle {
    CARD,
    IMMERSIVE,
}

val AmbientLayoutStyleKey = stringPreferencesKey("ambientLayoutStyle")

enum class AmbientOrientationMode {
    LANDSCAPE,
    AUTO_ROTATE,
    PORTRAIT,
}

val AmbientOrientationModeKey = stringPreferencesKey("ambientOrientationMode")

enum class PlayerButtonsStyle {
    DEFAULT,
    PRIMARY,
    TERTIARY
}

enum class PlayerBackgroundStyle {
    DEFAULT,
    GRADIENT,
    BLUR,
    GLOW_ANIMATED,
    LIVE_MESH,
    STATIC,
    CUSTOM_GRADIENT,
}

enum class PlayerArtworkStyle {
    CARD,
    FULL_BLEED,
    VINYL,
    VINYL_SLEEVE,
    CLOVER,
}

val PlayerArtworkStyleKey = stringPreferencesKey("playerArtworkStyle")
val VinylTonearmKey = booleanPreferencesKey("vinylTonearm")
val PlayerLayoutOrderKey = stringPreferencesKey("playerLayoutOrder")
val PlayerLayoutHiddenSlotsKey = stringPreferencesKey("playerLayoutHiddenSlots")

val PlayerStaticColorKey = intPreferencesKey("playerStaticColor")
val PlayerGradientStopsKey = stringPreferencesKey("playerGradientStops")
val PlayerGradientAngleKey = floatPreferencesKey("playerGradientAngle")

val TopSize = stringPreferencesKey("topSize")

val PlayerStyleKey = stringPreferencesKey("player_style")
val DefaultPlayerThemeKey = stringPreferencesKey("default_player_theme")
val DefaultFullBleedArtKey = booleanPreferencesKey("default_full_bleed_art")
val ClassicFullBleedArtKey = booleanPreferencesKey("classic_full_bleed_art")
val DefaultMeshIntensityKey = floatPreferencesKey("default_mesh_intensity")
val DefaultLyricsQueueBlurKey = booleanPreferencesKey("default_lyrics_queue_blur")
val DefaultBackdropCrossfadeMsKey = intPreferencesKey("default_backdrop_crossfade_ms")
val ArtworkMorphEnabledKey = booleanPreferencesKey("artworkMorphEnabled")
val YtmLinkedToChorusKey = booleanPreferencesKey("ytmLinkedToChorus")
val YtmLinkLastSyncAtKey = longPreferencesKey("ytmLinkLastSyncAt")
val PlayerButtonsStyleKey = stringPreferencesKey("player_buttons_style")
val PlayerBackgroundStyleKey = stringPreferencesKey("playerBackgroundStyle")
val MiniPlayerBackgroundStyleKey = stringPreferencesKey("miniPlayerBackgroundStyle")
val ShowLyricsKey = booleanPreferencesKey("showLyrics")
val LyricsConvertedSyllableKey = booleanPreferencesKey("lyricsConvertedSyllable")
val LyricsConvertedSyncedKey = booleanPreferencesKey("lyricsConvertedSynced")
val NeuralForcedAlignmentKey = booleanPreferencesKey("neuralForcedAlignment")
val MmsForcedAlignmentEnabledKey = booleanPreferencesKey("mmsForcedAlignmentEnabled")
val VocalSeparationModelEnabledKey = booleanPreferencesKey("vocalSeparationModelEnabled")
val BeatTrackerModelEnabledKey = booleanPreferencesKey("beatTrackerModelEnabled")
val FullScreenLyricsKey = booleanPreferencesKey("fullScreenLyrics")
val SwipeLyricsKey = booleanPreferencesKey("swipeLyrics")
val EnableLyricsThumbnailPlayPauseKey = booleanPreferencesKey("enableLyricsThumbnailPlayPause")
val LyricsTextPositionKey = stringPreferencesKey("lyricsTextPosition")
val LyricsClickKey = booleanPreferencesKey("lyricsClick")
val LyricsScrollKey = booleanPreferencesKey("lyricsScrollKey")
val LyricsRomanizeEnabledKey = booleanPreferencesKey("lyricsRomanizeEnabled")
val LyricsRomanizeJapaneseKey = booleanPreferencesKey("lyricsRomanizeJapanese")
val LyricsRomanizeKoreanKey = booleanPreferencesKey("lyricsRomanizeKorean")
val LyricsRomanizeChineseKey = booleanPreferencesKey("lyricsRomanizeChinese")
val LyricsRomanizeRussianKey = booleanPreferencesKey("lyricsRomanizeRussian")
val LyricsRomanizeUkrainianKey = booleanPreferencesKey("lyricsRomanizeUkrainian")
val LyricsRomanizeSerbianKey = booleanPreferencesKey("lyricsRomanizeSerbian")
val LyricsRomanizeBulgarianKey = booleanPreferencesKey("lyricsRomanizeBulgarian")
val LyricsRomanizeBelarusianKey = booleanPreferencesKey("lyricsRomanizeBelarusian")
val LyricsRomanizeKyrgyzKey = booleanPreferencesKey("lyricsRomanizeKyrgyz")
val LyricsRomanizeMacedonianKey = booleanPreferencesKey("lyricsRomanizeMacedonian")
val LyricsRomanizeHindiKey = booleanPreferencesKey("lyricsRomanizeHindi")
val LyricsRomanizePunjabiKey = booleanPreferencesKey("lyricsRomanizePunjabi")
val LyricsRomanizeAsMainKey = booleanPreferencesKey("lyricsRomanizeAsMain")
val LyricsRomanizeCyrillicByLineKey = booleanPreferencesKey("lyricsRomanizeCyrillicByLine")
val TranslateLyricsKey = booleanPreferencesKey("translateLyrics")
val OpenRouterApiKey = stringPreferencesKey("openRouterApiKey")
val AiProviderKey = stringPreferencesKey("aiProvider")
val OpenRouterBaseUrlKey = stringPreferencesKey("openRouterBaseUrl")
val OpenRouterModelKey = stringPreferencesKey("openRouterModel")
val TranslateModeKey = stringPreferencesKey("translateMode")
val TranslateLanguageKey = stringPreferencesKey("translateLanguage")
val AutoTranslateKey = booleanPreferencesKey("autoTranslate")
val AiRecommendationsKey = booleanPreferencesKey("aiRecommendations")
val DeeplApiKey = stringPreferencesKey("deeplApiKey")
val DeeplFormalityKey = stringPreferencesKey("deeplFormality")
val AppleMusicLyricsBlurKey = booleanPreferencesKey("appleMusicLyricsBlur")
val LyricsStandardBlurKey = booleanPreferencesKey("lyricsStandardBlur")
val HideStatusBarOnFullscreenKey = booleanPreferencesKey("hideStatusBarOnFullscreen")

val LyricsAnimationStyleKey = stringPreferencesKey("lyricsAnimationStyle")

enum class LyricsAnimationStyle {
    NONE,
    FADE,
    GLOW,
    SLIDE,
    KARAOKE,
    APPLE,
    APPLE_V2,
    chorusmusic_1,
    LYRICS_V2,
    METRO_LYRICS,
}

val LyricsTextSizeKey = floatPreferencesKey("lyricsTextSize")
val LyricsLineSpacingKey = floatPreferencesKey("lyricsLineSpacing")

val PlayerVolumeKey = floatPreferencesKey("playerVolume")
val RepeatModeKey = intPreferencesKey("repeatMode")

val SearchSourceKey = stringPreferencesKey("searchSource")
val SwipeThumbnailKey = booleanPreferencesKey("swipeThumbnail")
val RotatingThumbnailKey = booleanPreferencesKey("rotatingThumbnail")
val MotionArtEnabledKey = booleanPreferencesKey("motionArtEnabled")
val MotionArtSourceKey = stringPreferencesKey("motionArtSource")

enum class MotionArtSource {
    AUTO,
    APPLE_MUSIC,
    CHORUSMUSIC,
    TIDAL,
    SPOTIFY,
}

val LockscreenPlayerEnabledKey = booleanPreferencesKey("lockscreen_player_enabled")
val LockscreenPlayerStyleKey = stringPreferencesKey("lockscreen_player_style")

// Jamming Experience preferences
val JammingRoomSoundsKey = booleanPreferencesKey("jamming_room_sounds")
val JammingNotificationModeKey = stringPreferencesKey("jamming_notification_mode")
val JammingFloatingBubbleEnabledKey = booleanPreferencesKey("jamming_floating_bubble_enabled")
val JammingVoiceNoiseCancelKey = booleanPreferencesKey("jamming_voice_noise_cancel")
val JammingVoiceDuckMusicKey = booleanPreferencesKey("jamming_voice_duck_music")
val JammingVoiceStartMutedKey = booleanPreferencesKey("jamming_voice_start_muted")
val JammingVoiceAllowMembersSpeakKey = booleanPreferencesKey("jamming_voice_allow_members_speak")

enum class JammingNotificationMode {
    ALL,
    MENTIONS,
    OFF,
}

enum class LockscreenPlayerStyle(val displayName: String) {
    CARD("Classic Card"),
    IMMERSIVE("Immersive"),
    IOS("Dark"),
    ONE_UI("Tinted"),
    NOTHING_OS("Nothing OS"),
    FULL_ART("Classic Full-Art");

    fun normalizedTemplate(): LockscreenPlayerStyle = when (this) {
        CARD -> ONE_UI
        IMMERSIVE, FULL_ART, NOTHING_OS -> IOS
        else -> this
    }

    companion object {
        val selectableTemplates: List<LockscreenPlayerStyle> = listOf(
            ONE_UI,
            IOS,
        )
    }
}

val LockscreenClockStyleKey = stringPreferencesKey("lockscreen_clock_style")

enum class LockscreenClockStyle(val displayName: String) {
    IOS("iOS Style"),
    ONE_UI("One UI Style"),
    NOTHING_OS("Nothing OS Style"),
    PIXEL("Pixel / Material Expressive"),
    CUSTOM("Customised");
}

val LockscreenClockFaceEnabledKey = booleanPreferencesKey("lockscreen_clock_face_enabled")
val ClockFaceStyleKey = stringPreferencesKey("lockscreen_clock_face_style")

/**
 * Modular clock face styles shared across the Lock Screen and Always-On Display (AOD).
 * Append new entries here and register a matching [ClockFaceSpec] in ChorusClockFaceRegistry.
 */
enum class ClockFaceStyle(val displayName: String) {
    CLASSIC_CENTER("Classic Center"),
    SERIF_SPACED_INLINE("Serif Spaced"),
    STACKED_DATE_SPLIT("Stacked Split"),
    TALL_OUTLINE("Tall Outline"),
    TALL_SOLID("Tall Solid"),
    VERTICAL_STACK_CONDENSED("Vertical Stack"),
    SPLIT_HALF_FILL("Split Half Fill"),
    DUAL_TONE_SOLID("Dual Tone"),
    GIANT_STACK_OUTLINE_SPLIT("Giant Outline Split"),
    ULTRA_TALL_MONO("Ultra Tall Mono"),
    GIANT_STACK_SOLID_SPLIT("Giant Solid Split"),
    GIANT_STACK_HYBRID_SPLIT("Giant Hybrid Split"),
    COMPACT_LEFT_STACK("Compact Left Stack"),
    STACKED_SIMPLE_CENTER("Stacked Simple"),
    CLASSIC_CLEAN_INLINE("Classic Clean"),
    EDITORIAL_STAGGERED_SERIF("Editorial Serif"),
    NOTHING_SERIF_INLINE("Nothing Serif"),
    NOTHING_DOT_TWO_TONE("Nothing Dot Two-Tone"),
    NOTHING_RADIAL_ANALOG("Nothing Radial Analog"),
    NOTHING_THIN_SANS_META("Nothing Thin Sans"),
    NOTHING_SEGMENT_GRID("Nothing Segment Grid"),
    NOTHING_NDOT_META("Nothing NDot"),
    NOTHING_WIDE_CYBER("Nothing Wide Cyber"),
    NOTHING_ANGULAR_WIREFRAME("Nothing Wireframe"),
    NOTHING_PIXEL_ROUNDED("Nothing Pixel Rounded"),
    PIXEL_SQUIRCLE_DUAL("Pixel Squircle Dual"),
    PIXEL_STICKER_LIME("Pixel Sticker"),
    PIXEL_STACKED_CONDENSED_DAY("Pixel Condensed Day"),
    PIXEL_FRAMED_AMPM("Pixel Framed AM/PM"),
    PIXEL_CAPSULE_PILL("Pixel Capsule"),
    PIXEL_TELEMETRY_PILL("Pixel Telemetry Pill"),
    PIXEL_SCALLOPED_CHECK("Pixel Scalloped Dial"),
    PIXEL_BUBBLE_OVERLAP("Pixel Bubble Overlap"),
    ONEUI_CONDENSED_VERTICAL("One UI Vertical"),
    ONEUI_OUTLINE_GRADIENT_STACK("One UI Outline Stack"),
    ONEUI_OUTLINE_GRADIENT_INLINE("One UI Outline Inline"),
    ONEUI_THIN_GEOMETRIC_STACK("One UI Thin Geometric"),
    ONEUI_DOT_CENTER_STACK("One UI Dot Center"),
    ONEUI_THIN_CLEAN_STACK("One UI Thin Clean"),
    ONEUI_MEDIUM_CLEAN_STACK("One UI Medium Clean"),
    ONEUI_FRAMED_SPLIT("One UI Framed Split"),
    ONEUI_WORD_CLOCK("One UI Word Clock"),
    ONEUI_ROTATED_SIDE_RAIL("One UI Side Rail"),
    ONEUI_DUAL_ANALOG_CARDS("One UI Dual Analog"),
    EXP_TICK_DIAL_LIME("Tick Dial"),
    EXP_RADIAL_MINUTE_ARC("Radial Minute Arc"),
    EXP_RADIAL_CONCENTRIC("Radial Concentric"),
    EXP_RADIAL_SPIRAL("Radial Spiral"),
    EXP_ORBITAL_RINGS("Orbital Rings"),
    EXP_ECLIPSE_RING("Eclipse Ring"),
    EXP_MOON_DOT("Moon Dot"),
    EXP_SCRAMBLED_ANALOG("Scrambled Analog"),
    EXP_LINE_AXIS_DATE("Vertical Axis"),
    EXP_ARC_TICK_RING("Arc Tick Ring"),
    EXP_ACCENT_TWO_TONE("Two-Tone Minimal"),
    EXP_HORIZON_HANDS("Horizon Hands"),
    EXP_HEART_SEPARATOR("Heart Separator"),
    EXP_FLIP_OUTLINE("Flip Outline");
}

val LockscreenClockFontStyleKey = stringPreferencesKey("lockscreen_clock_font_style")

enum class LockscreenClockFontStyle(val displayName: String) {
    THIN("Thin"),
    REGULAR("Regular"),
    BOLD("Bold"),
    CONDENSED("Condensed"),
    DOTTED("Dotted / Geometric");
}

val LockscreenClockFontFamilyKey = stringPreferencesKey("lockscreen_clock_font_family")

enum class LockscreenClockFontFamily(val displayName: String, val category: String) {
    SYSTEM("System Default", "Default"),
    INTER("Inter", "Sans"),
    SPACE_GROTESK("Space Grotesk", "Geometric"),
    PLUS_JAKARTA_SANS("Plus Jakarta Sans", "Sans"),
    OUTFIT("Outfit", "Geometric"),
    SYNE("Syne", "Display"),
    JETBRAINS_MONO("JetBrains Mono", "Mono"),
    SPACE_MONO("Space Mono", "Mono"),
    SILKSCREEN("Silkscreen", "Pixel"),
    PRESS_START_2P("Press Start 2P", "Pixel"),
    BEBAS_NEUE("Bebas Neue", "Condensed"),
    OSWALD("Oswald", "Condensed"),
    ANTON("Anton", "Display"),
    PLAYFAIR_DISPLAY("Playfair Display", "Serif"),
    MERRIWEATHER("Merriweather", "Serif"),
    CINZEL("Cinzel", "Serif"),
    DANCING_SCRIPT("Dancing Script", "Script"),
    PACIFICO("Pacifico", "Script"),
    RUBIK_BUBBLES("Rubik Bubbles", "Playful"),
    CODYSTAR("Codystar", "Dotted"),
    DOTGOTHIC16("DotGothic16", "Dot-Matrix");
}

val LockscreenClockScaleKey = floatPreferencesKey("lockscreen_clock_scale")
val LockscreenClockHeightScaleKey = floatPreferencesKey("lockscreen_clock_height_scale")
val LockscreenClockWidthScaleKey = floatPreferencesKey("lockscreen_clock_width_scale")
val LockscreenClockLetterSpacingKey = floatPreferencesKey("lockscreen_clock_letter_spacing")
val LockscreenClockNumberWidthKey = floatPreferencesKey("lockscreen_clock_number_width")
val LockscreenClockIosLiquidGlassKey = booleanPreferencesKey("lockscreen_clock_ios_liquid_glass")
val LockscreenIosClockLiquidGlassKey = LockscreenClockIosLiquidGlassKey
val LockscreenIosClockHeightScaleKey = floatPreferencesKey("lockscreen_ios_clock_height_scale")
val LockscreenIosClockWidthScaleKey = floatPreferencesKey("lockscreen_ios_clock_width_scale")
val LockscreenIosClockSpacingKey = floatPreferencesKey("lockscreen_ios_clock_spacing")
val LockscreenIosClockScaleKey = floatPreferencesKey("lockscreen_ios_clock_scale")
val LockscreenIosClockNumberWidthKey = floatPreferencesKey("lockscreen_ios_clock_number_width")
val LockscreenClockColorModeKey = stringPreferencesKey("lockscreen_clock_color_mode")

enum class LockscreenClockColorMode(val displayName: String) {
    ALBUM_ART_DYNAMIC("Album Art Dynamic"),
    WHITE("Pure White"),
    CUSTOM("Custom Accent");

    companion object {
        val DEFAULT: LockscreenClockColorMode = ALBUM_ART_DYNAMIC

        fun fromPreferenceValue(raw: String?): LockscreenClockColorMode = when (raw) {
            null, "", "ALBUM_ADAPTIVE", "ALBUM_ART_DYNAMIC" -> ALBUM_ART_DYNAMIC
            "WHITE" -> WHITE
            "CUSTOM" -> CUSTOM
            else -> entries.firstOrNull { it.name == raw } ?: DEFAULT
        }
    }
}

val LockscreenClockCustomColorKey = intPreferencesKey("lockscreen_clock_custom_color")
val LockscreenClockAlignmentKey = stringPreferencesKey("lockscreen_clock_alignment")

enum class LockscreenClockAlignment(val displayName: String) {
    START("Left"),
    CENTER("Center"),
    END("Right");
}

val LockscreenClockVerticalOffsetKey = floatPreferencesKey("lockscreen_clock_vertical_offset")
val LockscreenClockShowDateKey = booleanPreferencesKey("lockscreen_clock_show_date")
val LockscreenClockShowSecondsKey = booleanPreferencesKey("lockscreen_clock_show_seconds")

val LockscreenArtworkBlurKey = floatPreferencesKey("lockscreen_artwork_blur")
val LockscreenArtworkDimKey = floatPreferencesKey("lockscreen_artwork_dim")

val LockscreenAodEnabledKey = booleanPreferencesKey("lockscreen_aod_enabled")
val LockscreenAodTimeoutSecondsKey = intPreferencesKey("lockscreen_aod_timeout_seconds")
val LockscreenAodStyleKey = stringPreferencesKey("lockscreen_aod_style")
val LockscreenPocketModeKey = booleanPreferencesKey("lockscreen_pocket_mode")

enum class LockscreenAodStyle(val displayName: String) {
    IOS_DIMMED("iOS-Style Dimmed Wallpaper"),
    AMOLED_BLACK("Pure AMOLED Black");
}

val LockscreenIosAodDimIntensityKey = floatPreferencesKey("lockscreen_ios_aod_dim_intensity")
val LockscreenImportedFontsJsonKey = stringPreferencesKey("lockscreen_imported_fonts_json")
val LockscreenClockSelectedCustomFontIdKey = stringPreferencesKey("lockscreen_clock_selected_custom_font_id")

val LockscreenAodColorModeKey = stringPreferencesKey("lockscreen_aod_color_mode")

enum class LockscreenAodColorMode(val displayName: String) {
    ALBUM_COLORED("Album Colored Elements"),
    WHITE("Pure White");
}

val SwipeSensitivityKey = floatPreferencesKey("swipeSensitivity")

enum class SearchSource {
    LOCAL,
    ONLINE,
    ;

    fun toggle() =
        when (this) {
            LOCAL -> ONLINE
            ONLINE -> LOCAL
        }
}

val VisitorDataKey = stringPreferencesKey("visitorData")
val DataSyncIdKey = stringPreferencesKey("dataSyncId")
val InnerTubeCookieKey = stringPreferencesKey("innerTubeCookie")
val AccountNameKey = stringPreferencesKey("accountName")
val AccountEmailKey = stringPreferencesKey("accountEmail")
val AccountChannelHandleKey = stringPreferencesKey("accountChannelHandle")
val UseLoginForBrowse = booleanPreferencesKey("useLoginForBrowse")
val LastOpenedVersionCodeKey = intPreferencesKey("lastOpenedVersionCode")

val LanguageCodeToName =
    mapOf(
        "af" to "Afrikaans",
        "az" to "Azərbaycan",
        "id" to "Bahasa Indonesia",
        "ms" to "Bahasa Malaysia",
        "ca" to "Català",
        "cs" to "Čeština",
        "da" to "Dansk",
        "de" to "Deutsch",
        "et" to "Eesti",
        "en-GB" to "English (UK)",
        "en" to "English (US)",
        "es" to "Español (España)",
        "es-419" to "Español (Latinoamérica)",
        "eu" to "Euskara",
        "fil" to "Filipino",
        "fr" to "Français",
        "fr-CA" to "Français (Canada)",
        "gl" to "Galego",
        "hr" to "Hrvatski",
        "zu" to "IsiZulu",
        "is" to "Íslenska",
        "it" to "Italiano",
        "sw" to "Kiswahili",
        "lt" to "Lietuvių",
        "hu" to "Magyar",
        "nl" to "Nederlands",
        "no" to "Norsk",
        "or" to "Odia",
        "uz" to "O‘zbe",
        "pl" to "Polski",
        "pt-PT" to "Português",
        "pt" to "Português (Brasil)",
        "ro" to "Română",
        "sq" to "Shqip",
        "sk" to "Slovenčina",
        "sl" to "Slovenščina",
        "fi" to "Suomi",
        "sv" to "Svenska",
        "bo" to "Tibetan བོད་སྐད།",
        "vi" to "Tiếng Việt",
        "tr" to "Türkçe",
        "bg" to "Български",
        "ky" to "Кыргызча",
        "kk" to "Қазақ Тілі",
        "mk" to "Македонски",
        "mn" to "Монгол",
        "ru" to "Русский",
        "sr" to "Српски",
        "uk" to "Українська",
        "el" to "Ελληνικά",
        "hy" to "Հայերեն",
        "iw" to "עברית",
        "ur" to "اردو",
        "ar" to "العربية",
        "fa" to "فارسی",
        "ne" to "नेपाली",
        "mr" to "मराठी",
        "hi" to "हिन्दी",
        "bn" to "বাংলা",
        "pa" to "ਪੰਜਾਬੀ",
        "gu" to "ગુજરાતી",
        "ta" to "தமிழ்",
        "te" to "తెలుగు",
        "kn" to "ಕನ್ನಡ",
        "ml" to "മലയാളം",
        "si" to "සිංහල",
        "th" to "ภาษาไทย",
        "lo" to "ລາວ",
        "my" to "ဗမာ",
        "ka" to "ქართული",
        "am" to "አማርኛ",
        "km" to "ខ្មែរ",
        "zh-CN" to "中文 (简体)",
        "zh-TW" to "中文 (繁體)",
        "zh-HK" to "中文 (香港)",
        "ja" to "日本語",
        "ko" to "한국어",
    )

val CountryCodeToName =
    mapOf(
        "DZ" to "Algeria",
        "AR" to "Argentina",
        "AU" to "Australia",
        "AT" to "Austria",
        "AZ" to "Azerbaijan",
        "BH" to "Bahrain",
        "BD" to "Bangladesh",
        "BY" to "Belarus",
        "BE" to "Belgium",
        "BO" to "Bolivia",
        "BA" to "Bosnia and Herzegovina",
        "BR" to "Brazil",
        "BG" to "Bulgaria",
        "KH" to "Cambodia",
        "CA" to "Canada",
        "CL" to "Chile",
        "HK" to "Hong Kong",
        "CO" to "Colombia",
        "CR" to "Costa Rica",
        "HR" to "Croatia",
        "CY" to "Cyprus",
        "CZ" to "Czech Republic",
        "DK" to "Denmark",
        "DO" to "Dominican Republic",
        "EC" to "Ecuador",
        "EG" to "Egypt",
        "SV" to "El Salvador",
        "EE" to "Estonia",
        "FI" to "Finland",
        "FR" to "France",
        "GE" to "Georgia",
        "DE" to "Germany",
        "GH" to "Ghana",
        "GR" to "Greece",
        "GT" to "Guatemala",
        "HN" to "Honduras",
        "HU" to "Hungary",
        "IS" to "Iceland",
        "IN" to "India",
        "ID" to "Indonesia",
        "IQ" to "Iraq",
        "IE" to "Ireland",
        "IL" to "Israel",
        "IT" to "Italy",
        "JM" to "Jamaica",
        "JP" to "Japan",
        "JO" to "Jordan",
        "KZ" to "Kazakhstan",
        "KE" to "Kenya",
        "KR" to "South Korea",
        "KW" to "Kuwait",
        "LA" to "Lao",
        "LV" to "Latvia",
        "LB" to "Lebanon",
        "LY" to "Libya",
        "LI" to "Liechtenstein",
        "LT" to "Lithuania",
        "LU" to "Luxembourg",
        "MK" to "Macedonia",
        "MY" to "Malaysia",
        "MT" to "Malta",
        "MX" to "Mexico",
        "ME" to "Montenegro",
        "MA" to "Morocco",
        "NP" to "Nepal",
        "NL" to "Netherlands",
        "NZ" to "New Zealand",
        "NI" to "Nicaragua",
        "NG" to "Nigeria",
        "NO" to "Norway",
        "OM" to "Oman",
        "PK" to "Pakistan",
        "PA" to "Panama",
        "PG" to "Papua New Guinea",
        "PY" to "Paraguay",
        "PE" to "Peru",
        "PH" to "Philippines",
        "PL" to "Poland",
        "PT" to "Portugal",
        "PR" to "Puerto Rico",
        "QA" to "Qatar",
        "RO" to "Romania",
        "RU" to "Russian Federation",
        "SA" to "Saudi Arabia",
        "SN" to "Senegal",
        "RS" to "Serbia",
        "SG" to "Singapore",
        "SK" to "Slovakia",
        "SI" to "Slovenia",
        "ZA" to "South Africa",
        "ES" to "Spain",
        "LK" to "Sri Lanka",
        "SE" to "Sweden",
        "CH" to "Switzerland",
        "TW" to "Taiwan",
        "TZ" to "Tanzania",
        "TH" to "Thailand",
        "TN" to "Tunisia",
        "TR" to "Turkey",
        "UG" to "Uganda",
        "UA" to "Ukraine",
        "AE" to "United Arab Emirates",
        "GB" to "United Kingdom",
        "US" to "United States",
        "UY" to "Uruguay",
        "VE" to "Venezuela (Bolivarian Republic)",
        "VN" to "Vietnam",
        "YE" to "Yemen",
        "ZW" to "Zimbabwe",
    )

val SuggestionRegionSlugToName =
    mapOf(
        "system" to "System Default",
        "us" to "Global (USA)",
        "in" to "India",
        "gb" to "United Kingdom",
        "ca" to "Canada",
        "au" to "Australia",
        "jp" to "Japan",
        "kr" to "South Korea",
        "de" to "Germany",
        "fr" to "France",
        "br" to "Brazil",
        "mx" to "Mexico",
        "ru" to "Russia",
        "it" to "Italy",
        "es" to "Spain",
        "nl" to "Netherlands",
        "se" to "Sweden",
        "no" to "Norway",
        "dk" to "Denmark",
        "fi" to "Finland",
        "pl" to "Poland",
        "tr" to "Turkey",
        "za" to "South Africa",
        "ng" to "Nigeria",
        "id" to "Indonesia",
        "my" to "Malaysia",
        "ph" to "Philippines",
        "th" to "Thailand",
        "vn" to "Vietnam",
        "tw" to "Taiwan",
        "hk" to "Hong Kong",
        "sg" to "Singapore",
        "ar" to "Argentina",
        "co" to "Colombia",
        "cl" to "Chile",
        "pe" to "Peru",
        "eg" to "Egypt",
        "sa" to "Saudi Arabia",
        "ae" to "United Arab Emirates",
        "il" to "Israel"
    )

val SpatialAudioEnabledKey = booleanPreferencesKey("spatial_audio_enabled")
val SpatialAudioStrengthKey = floatPreferencesKey("spatial_audio_strength")
val CrossfeedEnabledKey = booleanPreferencesKey("crossfeed_enabled")
val BassBoostKey = floatPreferencesKey("bass_boost")
val VirtualizerKey = floatPreferencesKey("virtualizer")
val ListenBrainzEnabledKey = booleanPreferencesKey("listenbrainz_enabled")
val ListenBrainzTokenKey = stringPreferencesKey("listenbrainz_token")
val LrcLibLyricsEnabledKey = booleanPreferencesKey("lrclib_lyrics_enabled")
val KuGouLyricsEnabledKey = booleanPreferencesKey("kugou_lyrics_enabled")
val UnisonLyricsEnabledKey = booleanPreferencesKey("unison_lyrics_enabled")
val YouTubeSubtitleLyricsEnabledKey = booleanPreferencesKey("youtube_subtitle_lyrics_enabled")
val PreloadLyricsEnabledKey = booleanPreferencesKey("preload_lyrics_enabled")
val PreloadQueueDepthKey = intPreferencesKey("preload_queue_depth")
val PrioritizeSyllableSyncKey = booleanPreferencesKey("prioritize_syllable_sync")
val EnableMusicVideoKey = booleanPreferencesKey("enable_music_video")
val MusicVideoQualityKey = intPreferencesKey("music_video_quality")

val CipherLastUpdatedKey = longPreferencesKey("CipherLastUpdatedKey")
val CipherManualUpdate1Key = longPreferencesKey("CipherManualUpdate1Key")
val CipherManualUpdate2Key = longPreferencesKey("CipherManualUpdate2Key")
val CipherManualUpdate3Key = longPreferencesKey("CipherManualUpdate3Key")

enum class EqBandMode(val displayName: String, val bandCount: Int) {
    THREE_BAND("3-Band", 3),
    FIVE_BAND("5-Band", 5),
}

enum class EqSource(val displayName: String) {
    APP("App EQ"),
    SYSTEM("System EQ"),
}

val EqEnabledKey = booleanPreferencesKey("eq_enabled")
val EqBandModeKey = stringPreferencesKey("eq_band_mode")
val EqSourceKey = stringPreferencesKey("eq_source")
val EqAutoPreampKey = booleanPreferencesKey("eq_auto_preamp")
val EqPreampDbKey = floatPreferencesKey("eq_preamp_db")
val EqPresetIdKey = stringPreferencesKey("eq_preset_id")
val EqThreeBandGainsKey = stringPreferencesKey("eq_three_band_gains")
val EqFiveBandGainsKey = stringPreferencesKey("eq_five_band_gains")

enum class MoodCardStyle(val displayName: String, val subtitle: String) {
    DIAGONAL_SILK("Diagonal Silk", "Angled melt"),
    ATMOSPHERIC("Atmospheric", "Soft blur"),
    FULL_BLEED("Full-Bleed", "Sharp art"),
    COLOR_VEIL("Color Veil", "Tinted wash"),
}

val MoodCardStyleKey = stringPreferencesKey("mood_card_style")

enum class BurstLikeStyle(val displayName: String) {
    X_BURST("X-Burst"),
    MINIMAL("Minimal"),
    OFF("Off"),
}

val BurstLikeStyleKey = stringPreferencesKey("burst_like_style")

enum class ChorusCuesFreshnessBias(val displayName: String) {
    LATEST_FIRST("Latest First"),
    BALANCED("Balanced"),
    TASTE_FIRST("Taste First"),
}

val ChorusCuesFreshnessBiasKey = stringPreferencesKey("music_flow_freshness_bias")
val ChorusCuesLyricTeaserKey = booleanPreferencesKey("music_flow_lyric_teaser")
val ChorusCuesHapticPopKey = booleanPreferencesKey("music_flow_haptic_pop")


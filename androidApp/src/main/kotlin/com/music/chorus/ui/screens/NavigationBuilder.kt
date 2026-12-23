package pushkar.chorus.music.ui.screens

import android.app.Activity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import pushkar.chorus.music.models.toMediaMetadata
import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.navArgument
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.constants.PureBlackKey
import pushkar.chorus.music.ui.screens.artist.ArtistAlbumsScreen
import pushkar.chorus.music.ui.screens.artist.ArtistItemsScreen
import pushkar.chorus.music.ui.screens.artist.ArtistScreen
import pushkar.chorus.music.ui.screens.artist.ArtistSongsScreen
import pushkar.chorus.music.ui.screens.equalizer.EqScreen
import pushkar.chorus.music.ui.screens.library.LibraryScreen
import pushkar.chorus.music.ui.screens.library.LocalSongScreen
import pushkar.chorus.music.ui.screens.playlist.AutoPlaylistScreen
import pushkar.chorus.music.ui.screens.playlist.CachePlaylistScreen
import pushkar.chorus.music.ui.screens.playlist.MyPlaylistScreen
import pushkar.chorus.music.ui.screens.playlist.OnlinePlaylistScreen
import pushkar.chorus.music.ui.screens.playlist.TopPlaylistScreen
import pushkar.chorus.music.ui.screens.search.OnlineSearchResult
import pushkar.chorus.music.ui.screens.search.SearchScreen
import pushkar.chorus.music.ui.screens.settings.AboutScreen
import pushkar.chorus.music.ui.screens.settings.AppearanceSettings
import pushkar.chorus.music.ui.screens.settings.LockscreenSettings
import pushkar.chorus.music.ui.screens.settings.BackupAndRestore
import pushkar.chorus.music.ui.screens.settings.ContentSettings
import pushkar.chorus.music.ui.screens.settings.UptimeScreen
import pushkar.chorus.music.ui.screens.settings.DarkMode
import pushkar.chorus.music.ui.screens.settings.PlayerAppearanceSettings
import pushkar.chorus.music.ui.screens.settings.PlayerSettings
import pushkar.chorus.music.ui.screens.settings.PrivacySettings
import pushkar.chorus.music.ui.screens.settings.RomanizationSettings
import pushkar.chorus.music.ui.screens.settings.SettingsScreen
import pushkar.chorus.music.ui.screens.settings.ChorusExtractorSettings
import pushkar.chorus.music.ui.screens.settings.AccountSettingsScreen
import pushkar.chorus.music.ui.screens.settings.StorageSettings
import pushkar.chorus.music.ui.screens.settings.ThemeScreen
import pushkar.chorus.music.ui.screens.settings.UpdateSettings
import pushkar.chorus.music.chorusmusic.updater.UpdateScreen
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.chorusmusic.changelog.ChangelogScreen
import pushkar.chorus.music.chorusmusic.commitscreen.CommitScreen
import pushkar.chorus.music.ui.screens.equalizer.axion.AxionEqScreen
import pushkar.chorus.music.ui.screens.ambient.AmbientModeScreen

fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    activity: Activity,
    snackbarHostState: SnackbarHostState
) {
    composable(Screens.Home.route) {
        HomeScreen(navController = navController, snackbarHostState = snackbarHostState)
    }

    composable(Screens.Explore.route) {
        ExploreScreen(navController = navController)
    }

    composable("settings/chorus_extractor") {
        ChorusExtractorSettings(navController, scrollBehavior)
    }

    composable(Screens.Search.route) {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = true)
        val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
        val isSystemInDarkTheme = isSystemInDarkTheme()
        val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
            if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        }
        val pureBlack = remember(useDarkTheme) {
            useDarkTheme
        }
        SearchScreen(
            navController = navController,
            pureBlack = pureBlack
        )
    }

    composable(Screens.Library.route) {
        LibraryScreen(navController)
    }

    composable("history") {
        HistoryScreen(navController)
    }

    composable("ambient_mode") {
        AmbientModeScreen(navController)
    }

    composable("create_blend") {
        val context = androidx.compose.ui.platform.LocalContext.current
        val database = pushkar.chorus.music.LocalDatabase.current
        CreateBlendScreen(
            onBack = { navController.popBackStack() },
            onCreateInviteLink = { enteredName ->
                val snapshot = pushkar.chorus.music.blend.BlendApi.buildLocalSnapshot(context, database, enteredName)
                pushkar.chorus.music.blend.BlendApi.createBlend(context, snapshot).getOrNull()?.inviteLink
            },
        )
    }

    composable(
        route = "blend_story/{token}",
        arguments = listOf(navArgument("token") { type = NavType.StringType }),
        enterTransition = { fadeIn(tween(260)) + scaleIn(initialScale = 0.96f, animationSpec = tween(260)) },
        exitTransition = { fadeOut(tween(220)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { fadeOut(tween(220)) },
    ) { backStackEntry ->
        val token = backStackEntry.arguments?.getString("token").orEmpty()
        val context = androidx.compose.ui.platform.LocalContext.current
        val playerConnection = pushkar.chorus.music.LocalPlayerConnection.current
        val blend = remember(token) {
            pushkar.chorus.music.blend.BlendStore.loadCachedBlend(context, token)
        }
        if (blend != null) {
            BlendStoryViewer(
                blend = blend,
                onPlayBlend = {
                    val first = blend.tracks.firstOrNull()?.track
                    if (first != null && playerConnection != null) {
                        playerConnection.playQueue(
                            pushkar.chorus.music.playback.queues.YouTubeQueue(
                                endpoint = com.music.innertube.models.WatchEndpoint(videoId = first.id)
                            )
                        )
                    }
                },
                onClose = { navController.popBackStack() },
            )
        } else {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable("local_songs") {
        LocalSongScreen(navController)
    }

    composable("followed_artists") {
        pushkar.chorus.music.ui.screens.library.FollowedArtistsScreen(navController)
    }

    composable("stats") {
        StatsScreen(navController)
    }

    composable("mood_and_genres") {
        MoodAndGenresScreen(
            navigator = pushkar.chorus.music.ui.utils.NavControllerNavigator(navController),
            scrollBehavior = scrollBehavior,
            viewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<pushkar.chorus.music.viewmodels.HiltMoodAndGenresViewModel>(),
        )
    }

    composable("account") {
        val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
        val gridItemSize by pushkar.chorus.music.utils.rememberEnumPreference(
            pushkar.chorus.music.constants.GridItemsSizeKey,
            pushkar.chorus.music.constants.GridItemSize.BIG,
        )
        AccountScreen(
            navigator = pushkar.chorus.music.ui.utils.NavControllerNavigator(navController),
            scrollBehavior = scrollBehavior,
            viewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<pushkar.chorus.music.viewmodels.HiltAccountViewModel>(),
            gridItemSize = gridItemSize,
            chipsRowContent = { selectedType, onSelect ->
                pushkar.chorus.music.ui.component.ChipsRow(
                    chips = listOf(
                        pushkar.chorus.music.viewmodels.AccountContentType.PLAYLISTS to androidx.compose.ui.res.stringResource(pushkar.chorus.music.R.string.filter_playlists),
                        pushkar.chorus.music.viewmodels.AccountContentType.ALBUMS to androidx.compose.ui.res.stringResource(pushkar.chorus.music.R.string.filter_albums),
                        pushkar.chorus.music.viewmodels.AccountContentType.ARTISTS to androidx.compose.ui.res.stringResource(pushkar.chorus.music.R.string.filter_artists),
                    ),
                    currentValue = selectedType,
                    onValueUpdate = onSelect,
                )
            },
            itemContent = { item, itemModifier ->
                pushkar.chorus.music.ui.component.YouTubeGridItem(
                    item = item,
                    fillMaxWidth = true,
                    modifier = itemModifier,
                )
            },
            itemMenuContent = { item, onDismiss ->
                when (item) {
                    is com.music.innertube.models.PlaylistItem ->
                        pushkar.chorus.music.ui.menu.YouTubePlaylistMenu(
                            playlist = item,
                            coroutineScope = coroutineScope,
                            onDismiss = onDismiss,
                        )
                    is com.music.innertube.models.AlbumItem ->
                        pushkar.chorus.music.ui.menu.YouTubeAlbumMenu(
                            albumItem = item,
                            navController = navController,
                            onDismiss = onDismiss,
                        )
                    is com.music.innertube.models.ArtistItem ->
                        pushkar.chorus.music.ui.menu.YouTubeArtistMenu(
                            artist = item,
                            onDismiss = onDismiss,
                        )
                    else -> {}
                }
            },
        )
    }

    composable("new_release") {
        val playerConnection = pushkar.chorus.music.LocalPlayerConnection.current
        val isPlaying by (playerConnection?.isEffectivelyPlaying?.collectAsState() ?: remember { androidx.compose.runtime.mutableStateOf(false) })
        val mediaMetadata by (playerConnection?.mediaMetadata?.collectAsState() ?: remember { androidx.compose.runtime.mutableStateOf(null) })
        val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
        NewReleaseScreen(
            navigator = pushkar.chorus.music.ui.utils.NavControllerNavigator(navController),
            scrollBehavior = scrollBehavior,
            viewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<pushkar.chorus.music.viewmodels.HiltNewReleaseViewModel>(),
            activeAlbumId = mediaMetadata?.album?.id,
            isPlaying = isPlaying,
            albumItemContent = { album, active, playing, itemModifier ->
                pushkar.chorus.music.ui.component.YouTubeGridItem(
                    item = album,
                    isActive = active,
                    isPlaying = playing,
                    fillMaxWidth = true,
                    coroutineScope = coroutineScope,
                    modifier = itemModifier,
                )
            },
            albumMenuContent = { album, onDismiss ->
                pushkar.chorus.music.ui.menu.YouTubeAlbumMenu(
                    albumItem = album,
                    navController = navController,
                    onDismiss = onDismiss,
                )
            },
        )
    }

    composable("charts_screen") {
        ChartsScreen(navController)
    }

    composable(
        route = "browse/{browseId}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
            }
        )
    ) {
        val playerConnection = pushkar.chorus.music.LocalPlayerConnection.current
        val isPlaying by (playerConnection?.isEffectivelyPlaying?.collectAsState() ?: remember { androidx.compose.runtime.mutableStateOf(false) })
        val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
        val gridItemSize by pushkar.chorus.music.utils.rememberEnumPreference(
            pushkar.chorus.music.constants.GridItemsSizeKey,
            pushkar.chorus.music.constants.GridItemSize.BIG,
        )
        BrowseScreen(
            navigator = pushkar.chorus.music.ui.utils.NavControllerNavigator(navController),
            scrollBehavior = scrollBehavior,
            viewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<pushkar.chorus.music.viewmodels.HiltBrowseViewModel>(),
            gridItemSize = gridItemSize,
            isPlaying = isPlaying,
            itemContent = { item, playing, itemModifier ->
                pushkar.chorus.music.ui.component.YouTubeGridItem(
                    item = item,
                    isPlaying = playing,
                    fillMaxWidth = true,
                    coroutineScope = coroutineScope,
                    modifier = itemModifier,
                )
            },
            itemMenuContent = { item, onDismiss ->
                when (item) {
                    is com.music.innertube.models.AlbumItem ->
                        pushkar.chorus.music.ui.menu.YouTubeAlbumMenu(
                            albumItem = item,
                            navController = navController,
                            onDismiss = onDismiss,
                        )

                    is com.music.innertube.models.PlaylistItem ->
                        pushkar.chorus.music.ui.menu.YouTubePlaylistMenu(
                            playlist = item,
                            coroutineScope = coroutineScope,
                            onDismiss = onDismiss,
                        )

                    is com.music.innertube.models.ArtistItem ->
                        pushkar.chorus.music.ui.menu.YouTubeArtistMenu(
                            artist = item,
                            onDismiss = onDismiss,
                        )

                    else -> {}
                }
            },
        )
    }

    composable(
        route = "search/{query}",
        arguments = listOf(
            navArgument("query") {
                type = NavType.StringType
            },
        ),
        enterTransition = {
            fadeIn(tween(250))
        },
        exitTransition = {
            if (targetState.destination.route?.startsWith("search/") == true) {
                fadeOut(tween(200))
            } else {
                fadeOut(tween(200)) + slideOutHorizontally { -it / 2 }
            }
        },
        popEnterTransition = {
            if (initialState.destination.route?.startsWith("search/") == true) {
                fadeIn(tween(250))
            } else {
                fadeIn(tween(250)) + slideInHorizontally { -it / 2 }
            }
        },
        popExitTransition = {
            fadeOut(tween(200))
        },
    ) {
        OnlineSearchResult(navController)
    }

    composable(
        route = "album/{albumId}",
        arguments = listOf(
            navArgument("albumId") {
                type = NavType.StringType
            },
        ),
        enterTransition = {
            fadeIn(tween(340, easing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
        },
        exitTransition = { fadeOut(tween(220)) },
        popEnterTransition = { fadeIn(tween(260, easing = FastOutSlowInEasing)) },
        popExitTransition = { fadeOut(tween(200)) },
    ) {
        AlbumScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
        enterTransition = {
            fadeIn(tween(340, easing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
        },
        exitTransition = { fadeOut(tween(220)) },
        popEnterTransition = { fadeIn(tween(260, easing = FastOutSlowInEasing)) },
        popExitTransition = { fadeOut(tween(200)) },
    ) {
        ArtistScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/songs",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
        enterTransition = { fadeIn(tween(240, easing = FastOutSlowInEasing)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(220, easing = FastOutSlowInEasing)) },
        popExitTransition = { fadeOut(tween(180)) },
    ) {
        ArtistSongsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/albums",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            }
        ),
        enterTransition = { fadeIn(tween(240, easing = FastOutSlowInEasing)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(220, easing = FastOutSlowInEasing)) },
        popExitTransition = { fadeOut(tween(180)) },
    ) {
        ArtistAlbumsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/items?browseId={browseId}?params={params}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        ArtistItemsScreen(navController, scrollBehavior)
    }

    composable(
        route = "online_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        OnlinePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "my_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        MyPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "auto_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        AutoPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "cache_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        CachePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "top_playlist/{top}",
        arguments = listOf(
            navArgument("top") {
                type = NavType.StringType
            },
        ),
    ) {
        TopPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "youtube_browse/{browseId}?params={params}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        val playerConnection = pushkar.chorus.music.LocalPlayerConnection.current
        val isPlaying by (playerConnection?.isEffectivelyPlaying?.collectAsState() ?: remember { androidx.compose.runtime.mutableStateOf(false) })
        val mediaMetadata by (playerConnection?.mediaMetadata?.collectAsState() ?: remember { androidx.compose.runtime.mutableStateOf(null) })
        val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
        val gridItemSize by pushkar.chorus.music.utils.rememberEnumPreference(
            pushkar.chorus.music.constants.GridItemsSizeKey,
            pushkar.chorus.music.constants.GridItemSize.BIG,
        )
        YouTubeBrowseScreen(
            navigator = pushkar.chorus.music.ui.utils.NavControllerNavigator(navController),
            viewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel<pushkar.chorus.music.viewmodels.HiltYouTubeBrowseViewModel>(),
            gridItemSize = gridItemSize,
            activeMediaId = mediaMetadata?.id,
            activeAlbumId = mediaMetadata?.album?.id,
            isPlaying = isPlaying,
            onSongClick = { item ->
                if (item.id == mediaMetadata?.id) {
                    playerConnection?.togglePlayPause()
                } else {
                    playerConnection?.playQueue(
                        pushkar.chorus.music.playback.queues.YouTubeQueue.radio(
                            item.toMediaMetadata()
                        )
                    )
                }
            },
            itemContent = { item, active, playing, itemModifier ->
                pushkar.chorus.music.ui.component.YouTubeGridItem(
                    item = item,
                    isActive = active,
                    isPlaying = playing,
                    fillMaxWidth = true,
                    coroutineScope = coroutineScope,
                    modifier = itemModifier,
                )
            },
            itemMenuContent = { item, onDismiss ->
                when (item) {
                    is com.music.innertube.models.SongItem ->
                        pushkar.chorus.music.ui.menu.YouTubeSongMenu(
                            song = item,
                            navController = navController,
                            onDismiss = onDismiss,
                        )
                    is com.music.innertube.models.AlbumItem ->
                        pushkar.chorus.music.ui.menu.YouTubeAlbumMenu(
                            albumItem = item,
                            navController = navController,
                            onDismiss = onDismiss,
                        )
                    is com.music.innertube.models.ArtistItem ->
                        pushkar.chorus.music.ui.menu.YouTubeArtistMenu(
                            artist = item,
                            onDismiss = onDismiss,
                        )
                    is com.music.innertube.models.PlaylistItem ->
                        pushkar.chorus.music.ui.menu.YouTubePlaylistMenu(
                            playlist = item,
                            coroutineScope = coroutineScope,
                            onDismiss = onDismiss,
                        )
                }
            },
        )
    }

    composable("settings") {
        SettingsScreen(navController, scrollBehavior)
    }

    composable(
        route = "settings/update?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        UpdateSettings(
            navController,
            scrollBehavior,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable(
        route = "settings/account?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        AccountSettingsScreen(
            navController,
            scrollBehavior,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable(
        route = "settings/appearance?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        AppearanceSettings(
            navController,
            scrollBehavior,
            activity,
            snackbarHostState,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable("settings/appearance/theme") {
        ThemeScreen(navController)
    }

    composable(
        route = "settings/appearance/player?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        PlayerAppearanceSettings(
            navController = navController,
            scrollBehavior = scrollBehavior,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable(
        route = "settings/lockscreen?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        LockscreenSettings(
            navController = navController,
            scrollBehavior = scrollBehavior,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable(
        route = "settings/content?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        ContentSettings(
            navController,
            scrollBehavior,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable("uptime") {
        UptimeScreen(navController, scrollBehavior)
    }

    composable("settings/content/romanization") {
        RomanizationSettings(navController, scrollBehavior)
    }

    composable(
        route = "settings/player?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        PlayerSettings(
            navController,
            scrollBehavior,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable(
        route = "settings/storage?autoOpenExportPicker={autoOpenExportPicker}&highlightKey={highlightKey}",
        arguments = listOf(
            navArgument("autoOpenExportPicker") {
                type = NavType.BoolType
                defaultValue = false
            },
            navArgument("highlightKey") { type = NavType.StringType; nullable = true }
        )
    ) { backStackEntry ->
        val autoOpenExportPicker =
            backStackEntry.arguments?.getBoolean("autoOpenExportPicker") ?: false
        StorageSettings(
            navController = navController,
            scrollBehavior = scrollBehavior,
            autoOpenExportPicker = autoOpenExportPicker,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable("settings/equalizer") {
        AxionEqScreen(onBackClick = { navController.navigateUp() })
    }

    composable("settings/audio_lab") {
        pushkar.chorus.music.ui.screens.settings.AudioLabScreen(navController)
    }

    composable("settings/music_flow") {
        pushkar.chorus.music.ui.screens.settings.MusicFlowSettings(navController)
    }

    composable("settings/transitions") {
        pushkar.chorus.music.ui.screens.settings.TransitionsSettings(navController)
    }

    composable("music_flow") {
        pushkar.chorus.music.ui.screens.MusicFlowScreen(navController)
    }

    composable(
        route = "settings/privacy?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        PrivacySettings(
            navController,
            scrollBehavior,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable(
        route = "settings/backup_restore?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        BackupAndRestore(
            navController,
            scrollBehavior,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    composable("settings/discord") {
        pushkar.chorus.music.ui.screens.settings.DiscordSettings(navController, scrollBehavior)
    }

    composable("settings/devices") {
        com.music.chorus.ui.screens.settings.DevicesSettingsScreen(navController)
    }

    composable("listen_together") {
        pushkar.chorus.music.ui.screens.ListenTogetherScreen(navController)
    }

    composable("settings/lastfm") {
        com.music.chorus.ui.screens.settings.LastFMSettingsScreen(navController)
    }

    composable("settings/discord/buttons") {
        com.music.chorus.ui.screens.settings.DiscordButtonSettings(navController)
    }

    composable("settings/spotify_import") {
        SpotifyImportScreen(navController)
    }

    composable(
        route = "settings/about?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        AboutScreen(navController, scrollBehavior, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
    }

    composable("update") {
        UpdateScreen(navController)
    }

    composable("login") {
        LoginScreen(navController)
    }

    dialog("equalizer") {
        EqScreen(navController = navController)
    }

    composable("settings/changelog") {
        ChangelogScreen(navController, scrollBehavior)
    }
    composable("settings/commits") {
        CommitScreen(navController, scrollBehavior)
    }
}

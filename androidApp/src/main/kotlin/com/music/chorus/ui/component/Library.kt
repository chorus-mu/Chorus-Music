package pushkar.chorus.music.ui.component
import pushkar.chorus.music.ui.utils.navigateToArtist
import pushkar.chorus.music.ui.utils.navigateToAlbum

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.WatchEndpoint
import pushkar.chorus.music.R
import pushkar.chorus.music.db.entities.Album
import pushkar.chorus.music.db.entities.Artist
import pushkar.chorus.music.db.entities.Playlist
import pushkar.chorus.music.ui.menu.AlbumMenu
import pushkar.chorus.music.ui.menu.ArtistMenu
import pushkar.chorus.music.ui.menu.PlaylistMenu
import pushkar.chorus.music.ui.menu.YouTubePlaylistMenu
import kotlinx.coroutines.CoroutineScope

@Composable
private fun LibraryGridOverflowButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)),
    ) {
        Icon(
            painter = painterResource(R.drawable.more_vert),
            contentDescription = stringResource(R.string.more_options),
        )
    }
}

@Composable
fun LibraryArtistListItem(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    artist: Artist,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
) = ArtistListItem(
    artist = artist,
    shape = shape,
    trailingContent = {
        androidx.compose.material3.IconButton(
            onClick = {
                menuState.show {
                    ArtistMenu(
                        originalArtist = artist,
                        coroutineScope = coroutineScope,
                        onDismiss = menuState::dismiss
                    )
                }
            }
        ) {
            Icon(
                painter = painterResource(R.drawable.more_vert),
                contentDescription = null
            )
        }
    },
    modifier = modifier
        .fillMaxWidth()
        .clickable {
            navController.navigateToArtist(
                artistId = artist.id,
                title = artist.artist.name,
                thumbnailUrl = artist.artist.thumbnailUrl,
            )
        }
)

@Composable
fun LibraryArtistGridItem(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    artist: Artist,
    modifier: Modifier = Modifier
) {
    val showMenu = {
        menuState.show {
            ArtistMenu(
                originalArtist = artist,
                coroutineScope = coroutineScope,
                onDismiss = menuState::dismiss
            )
        }
    }

    ArtistGridItem(
        artist = artist,
        fillMaxWidth = true,
        trailingContent = {
            LibraryGridOverflowButton(
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                onClick = showMenu,
            )
        },
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    navController.navigateToArtist(
                        artistId = artist.id,
                        title = artist.artist.name,
                        thumbnailUrl = artist.artist.thumbnailUrl,
                    )
                },
                onLongClick = showMenu,
            )
    )
}

@Composable
fun LibraryAlbumListItem(
    modifier: Modifier = Modifier,
    navController: NavController,
    menuState: MenuState,
    album: Album,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    shape: Shape = RectangleShape,
) = AlbumListItem(
    album = album,
    isActive = isActive,
    isPlaying = isPlaying,
    shape = shape,
    trailingContent = {
        androidx.compose.material3.IconButton(
            onClick = {
                menuState.show {
                    AlbumMenu(
                        originalAlbum = album,
                        navController = navController,
                        onDismiss = menuState::dismiss
                    )
                }
            }
        ) {
            Icon(
                painter = painterResource(R.drawable.more_vert),
                contentDescription = null
            )
        }
    },
    modifier = modifier
        .fillMaxWidth()
        .clickable {
            navController.navigateToAlbum(
                albumId = album.id,
                title = album.album.title,
                subtitle = album.artists.joinToString(", ") { it.name },
                thumbnailUrl = album.album.thumbnailUrl,
            )
        }
)

@Composable
fun LibraryAlbumGridItem(
    modifier: Modifier = Modifier,
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    album: Album,
    isActive: Boolean = false,
    isPlaying: Boolean = false
) {
    val showMenu = {
        menuState.show {
            AlbumMenu(
                originalAlbum = album,
                navController = navController,
                onDismiss = menuState::dismiss
            )
        }
    }

    AlbumGridItem(
        album = album,
        isActive = isActive,
        isPlaying = isPlaying,
        coroutineScope = coroutineScope,
        fillMaxWidth = true,
        trailingContent = {
            LibraryGridOverflowButton(
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                onClick = showMenu,
            )
        },
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    navController.navigateToAlbum(
                        albumId = album.id,
                        title = album.album.title,
                        subtitle = album.artists.joinToString(", ") { it.name },
                        thumbnailUrl = album.album.thumbnailUrl,
                    )
                },
                onLongClick = showMenu,
            )
    )
}

@Composable
fun LibraryPlaylistListItem(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    playlist: Playlist,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
) = PlaylistListItem(
    playlist = playlist,
    shape = shape,
    trailingContent = {
        androidx.compose.material3.IconButton(
            onClick = {
                menuState.show {
                    if (playlist.playlist.isEditable || playlist.songCount != 0) {
                        PlaylistMenu(
                            playlist = playlist,
                            coroutineScope = coroutineScope,
                            onDismiss = menuState::dismiss
                        )
                    } else {
                        playlist.playlist.browseId?.let { browseId ->
                            YouTubePlaylistMenu(
                                playlist = PlaylistItem(
                                    id = browseId,
                                    title = playlist.playlist.name,
                                    author = null,
                                    songCountText = null,
                                    thumbnail = playlist.thumbnails.getOrNull(0) ?: "",
                                    playEndpoint = WatchEndpoint(
                                        playlistId = browseId,
                                        params = playlist.playlist.playEndpointParams
                                    ),
                                    shuffleEndpoint = WatchEndpoint(
                                        playlistId = browseId,
                                        params = playlist.playlist.shuffleEndpointParams
                                    ),
                                    radioEndpoint = WatchEndpoint(
                                        playlistId = "RDAMPL$browseId",
                                        params = playlist.playlist.radioEndpointParams
                                    ),
                                    isEditable = false
                                ),
                                coroutineScope = coroutineScope,
                                onDismiss = menuState::dismiss
                            )
                        }
                    }
                }
            }
        ) {
            Icon(
                painter = painterResource(R.drawable.more_vert),
                contentDescription = null
            )
        }
    },
    modifier = modifier
        .fillMaxWidth()
        .clickable {
            if (!playlist.id.startsWith("chorus_blend_") &&
                !playlist.playlist.isEditable &&
                playlist.songCount == 0 &&
                playlist.playlist.remoteSongCount != 0
            ) {
                playlist.playlist.browseId?.let { browseId ->
                    pushkar.chorus.music.ui.utils.PageHeroSeedStore.record(
                        id = browseId,
                        title = playlist.playlist.name,
                        thumbnailUrl = playlist.thumbnails.firstOrNull(),
                    )
                }
                navController.navigate("online_playlist/${playlist.playlist.browseId}")
            } else
                navController.navigate("my_playlist/${playlist.id}")
        }
)

@Composable
fun LibraryPlaylistGridItem(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    playlist: Playlist,
    modifier: Modifier = Modifier
) {
    val showMenu = {
        menuState.show {
            if (playlist.playlist.isEditable || playlist.songCount != 0) {
                PlaylistMenu(
                    playlist = playlist,
                    coroutineScope = coroutineScope,
                    onDismiss = menuState::dismiss
                )
            } else {
                playlist.playlist.browseId?.let { browseId ->
                    YouTubePlaylistMenu(
                        playlist = PlaylistItem(
                            id = browseId,
                            title = playlist.playlist.name,
                            author = null,
                            songCountText = null,
                            thumbnail = playlist.thumbnails.getOrNull(0) ?: "",
                            playEndpoint = WatchEndpoint(
                                playlistId = browseId,
                                params = playlist.playlist.playEndpointParams
                            ),
                            shuffleEndpoint = WatchEndpoint(
                                playlistId = browseId,
                                params = playlist.playlist.shuffleEndpointParams
                            ),
                            radioEndpoint = WatchEndpoint(
                                playlistId = "RDAMPL$browseId",
                                params = playlist.playlist.radioEndpointParams
                            ),
                            isEditable = false
                        ),
                        coroutineScope = coroutineScope,
                        onDismiss = menuState::dismiss
                    )
                }
            }
        }
    }

    PlaylistGridItem(
        playlist = playlist,
        fillMaxWidth = true,
        trailingContent = {
            LibraryGridOverflowButton(
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                onClick = showMenu,
            )
        },
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (!playlist.playlist.isEditable && playlist.songCount == 0 && playlist.playlist.remoteSongCount != 0) {
                        playlist.playlist.browseId?.let { browseId ->
                            pushkar.chorus.music.ui.utils.PageHeroSeedStore.record(
                                id = browseId,
                                title = playlist.playlist.name,
                                thumbnailUrl = playlist.thumbnails.firstOrNull(),
                            )
                        }
                        navController.navigate("online_playlist/${playlist.playlist.browseId}")
                    } else
                        navController.navigate("my_playlist/${playlist.id}")
                },
                onLongClick = showMenu,
            )
    )
}

package pushkar.chorus.music.ui.component.artist

import androidx.compose.foundation.BorderStroke
import pushkar.chorus.music.ui.utils.fadingEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import pushkar.chorus.music.ui.theme.LocalGradientWashPreset
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.subtleButtonWash
import pushkar.chorus.music.R
import pushkar.chorus.music.artistvideo.ArtistVideo
import pushkar.chorus.music.ui.utils.resize

@Composable
fun ArtistHero(
    thumbnail: String?,
    artistName: String?,
    backgroundVideoUrl: String?,
    showArtistBackgroundVideo: Boolean,
    showArtistVideo: Boolean,
    artistVideoUrl: String?,
    isFollowed: Boolean,
    canShuffle: Boolean,
    isPlaying: Boolean,
    onPlayClick: () -> Unit,
    onShuffle: () -> Unit,
    onToggleFollow: () -> Unit,
    onPlayVideo: () -> Unit,
    onStartRadio: (() -> Unit)? = null,
    monthlyListenerCount: String? = null,
    showMonthlyListeners: Boolean = true,
    modifier: Modifier = Modifier
) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isLandscapePhone = configuration.screenWidthDp > configuration.screenHeightDp && configuration.screenHeightDp < 600
    val isTablet = configuration.screenWidthDp > 600
    val artSizeDp = when {
        isLandscapePhone -> 190.dp
        isTablet -> 300.dp
        else -> configuration.screenWidthDp.dp
    }

    val visibleMonthlyListeners = monthlyListenerCount?.takeIf { showMonthlyListeners && it.isNotBlank() }
    val bgColor = MaterialTheme.colorScheme.background

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(artSizeDp)
        ) {
            val hasWashHero = LocalGradientWashPreset.current != null && !MaterialTheme.isNothingTheme
            if (backgroundVideoUrl != null && showArtistBackgroundVideo) {
                Box(modifier = Modifier.fillMaxSize().then(if (hasWashHero) Modifier.fadingEdge(top = 0.dp, bottom = 180.dp) else Modifier)) {
                    ArtistVideo(
                        videoUrl = backgroundVideoUrl,
                        modifier = Modifier.fillMaxSize(),
                        onClick = { }
                    )
                }
            } else if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail.resize(1200, 1200),
                    contentDescription = artistName,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (hasWashHero) Modifier.fadingEdge(top = 0.dp, bottom = 180.dp) else Modifier),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center
                )
            }

            if (!hasWashHero) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.38f to bgColor.copy(alpha = 0.35f),
                                0.72f to bgColor.copy(alpha = 0.85f),
                                1f to bgColor,
                            )
                        )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (showArtistVideo && !(showArtistBackgroundVideo && backgroundVideoUrl != null)) {
                        artistVideoUrl?.let { videoUrl ->
                            ArtistVideo(
                                videoUrl = videoUrl,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                onClick = onPlayVideo
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                    }

                    Text(
                        text = artistName ?: "Unknown Artist",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 32.sp
                    )
                }

                visibleMonthlyListeners?.let { count ->
                    Spacer(modifier = Modifier.height(8.dp))
                    ArtistStatPill(
                        text = stringResource(R.string.monthly_listeners_count, count)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 12.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hasWash = LocalGradientWashPreset.current != null && !MaterialTheme.isNothingTheme
                androidx.compose.material3.Surface(
                    onClick = onToggleFollow,
                    shape = CircleShape,
                    color = if (hasWash) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .size(48.dp)
                        .subtleButtonWash(
                            baseColor = MaterialTheme.colorScheme.secondaryContainer,
                            shape = CircleShape,
                            isPrimary = false,
                        )
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                            liked = isFollowed,
                            iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.HEART,
                            iconSize = 22.dp,
                            likedTint = if (MaterialTheme.isNothingTheme) pushkar.chorus.music.ui.theme.NothingRed else null,
                            unlikedTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }

                if (onStartRadio != null) {
                    androidx.compose.material3.Surface(
                        onClick = onStartRadio,
                        shape = CircleShape,
                        color = if (hasWash) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .size(48.dp)
                            .subtleButtonWash(
                                baseColor = MaterialTheme.colorScheme.secondaryContainer,
                                shape = CircleShape,
                                isPrimary = false,
                            )
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.radio),
                                contentDescription = stringResource(R.string.start_an_radio),
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }

                Button(
                    onClick = onPlayClick,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasWash) Color.Transparent else MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(
                        vertical = 12.dp,
                        horizontal = 16.dp
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .weight(1.5f)
                        .subtleButtonWash(
                            baseColor = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            isPrimary = true,
                        )
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isPlaying) R.drawable.pause else R.drawable.play
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isPlaying) {
                                stringResource(R.string.pause)
                            } else {
                                stringResource(R.string.play)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                androidx.compose.material3.Surface(
                    onClick = onShuffle,
                    enabled = canShuffle,
                    shape = CircleShape,
                    color = if (hasWash) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .size(48.dp)
                        .subtleButtonWash(
                            baseColor = MaterialTheme.colorScheme.secondaryContainer,
                            shape = CircleShape,
                            isPrimary = false,
                        )
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.shuffle),
                            contentDescription = stringResource(R.string.shuffle),
                            modifier = Modifier.size(20.dp),
                            tint = if (canShuffle) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.38f)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistStatPill(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.18f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.db.entities.LyricsEntity
import pushkar.chorus.music.di.LyricsHelperEntryPoint
import pushkar.chorus.music.lyrics.LyricsWithProvider
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.ui.component.SyncedLyricsView
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.ui.component.shimmer.TextPlaceholder
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

@Composable
fun InlineLyricsView(
    mediaMetadata: MediaMetadata?,
    showLyrics: Boolean,
    positionProvider: () -> Long,
    onRevealControls: () -> Unit = {},
    onHideControls: () -> Unit = {},
    controlsOpen: Boolean = true,
    onSetControlsOpen: ((Boolean) -> Unit)? = null,
    showActionButtons: Boolean = true,
    showFullscreenButton: Boolean = true,
    allowSeekOnTap: Boolean = true,
    lyricColorOverride: Color? = null,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val lyrics = remember(currentLyrics) { currentLyrics?.lyrics?.trim() }
    val context = LocalContext.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(mediaMetadata?.id, currentLyrics) {
        val targetMetadata = mediaMetadata
        if (targetMetadata != null && currentLyrics == null) {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val existing = database.lyrics(targetMetadata.id).firstOrNull()
                    if (existing != null) return@launch
                    val audioCounterpart = playerConnection.audioCounterpartOf(targetMetadata.id)
                    if (audioCounterpart != null) {
                        val counterpartExisting = database.lyrics(audioCounterpart.id).firstOrNull()
                        if (counterpartExisting != null && counterpartExisting.lyrics != LyricsEntity.LYRICS_NOT_FOUND) {
                            if (playerConnection.mediaMetadata.value?.id == targetMetadata.id) {
                                database.query {
                                    upsert(
                                        LyricsEntity(
                                            targetMetadata.id,
                                            counterpartExisting.lyrics,
                                            counterpartExisting.provider
                                        )
                                    )
                                }
                            }
                            return@launch
                        }
                    }
                    val entryPoint = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        LyricsHelperEntryPoint::class.java
                    )
                    val lyricsHelper = entryPoint.lyricsHelper()
                    val persist: (LyricsWithProvider) -> Unit = { fetched ->
                        if (playerConnection.mediaMetadata.value?.id == targetMetadata.id) {
                            database.query {
                                upsert(
                                    LyricsEntity(
                                        targetMetadata.id,
                                        fetched.lyrics,
                                        fetched.provider
                                    )
                                )
                            }
                        }
                    }
                    val fetchedLyricsWithProvider = lyricsHelper.getLyrics(
                        audioCounterpart ?: targetMetadata,
                        onUpgrade = { upgraded -> persist(upgraded) }
                    )
                    persist(fetchedLyricsWithProvider)
                } catch (_: Exception) {
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        val lyricsPhase = when {
            lyrics == null -> 0
            lyrics == LyricsEntity.LYRICS_NOT_FOUND -> 1
            else -> 2
        }
        AnimatedContent(
            targetState = lyricsPhase,
            transitionSpec = {
                (fadeIn(
                    animationSpec = tween(
                        durationMillis = 360,
                        easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide,
                    )
                ) + androidx.compose.animation.slideInVertically(
                    animationSpec = tween(
                        durationMillis = 380,
                        easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide,
                    ),
                    initialOffsetY = { it / 18 },
                )) togetherWith fadeOut(
                    animationSpec = tween(
                        durationMillis = pushkar.chorus.music.ui.theme.ChorusMotion.TAB_DURATION_MS,
                        easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide,
                    )
                )
            },
            label = "inlineLyricsState",
            modifier = Modifier.fillMaxSize(),
        ) { phase ->
            when (phase) {
                0 -> {
                    ShimmerHost {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 24.dp, end = 24.dp, top = 50.dp, bottom = 32.dp),
                        ) {
                            val lineFractions = listOf(0.72f, 0.54f, 0.86f, 0.62f, 0.78f, 0.48f, 0.82f)
                            lineFractions.forEach { fraction ->
                                TextPlaceholder(
                                    height = 22.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth(fraction),
                                )
                            }
                        }
                    }
                }

                1 -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_not_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (MaterialTheme.isNothingTheme) {
                                MaterialTheme.nothing.textSecondary
                            } else {
                                Color.White.copy(alpha = 0.78f)
                            },
                            textAlign = TextAlign.Center
                        )
                    }
                }

                else -> {
                    val expectedVideoExtraMs = remember(mediaMetadata?.id, mediaMetadata?.duration) {
                        val meta = mediaMetadata
                        val audioCounterpart = meta?.let { playerConnection.audioCounterpartOf(it.id) }
                        if (meta != null && audioCounterpart != null && meta.duration > 0 && audioCounterpart.duration > 0) {
                            ((meta.duration - audioCounterpart.duration).toLong() * 1_000L).coerceIn(0L, 120_000L)
                        } else {
                            0L
                        }
                    }
                    SyncedLyricsView(
                        rawLyrics = lyrics ?: "",
                        positionProvider = positionProvider,
                        showLyrics = showLyrics,
                        onRevealControls = onRevealControls,
                        onHideControls = onHideControls,
                        controlsOpen = controlsOpen,
                        onSetControlsOpen = onSetControlsOpen,
                        expectedVideoExtraMs = expectedVideoExtraMs,
                        showActionButtons = showActionButtons,
                        showFullscreenButton = showFullscreenButton,
                        allowSeekOnTap = allowSeekOnTap,
                        lyricColorOverride = lyricColorOverride,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

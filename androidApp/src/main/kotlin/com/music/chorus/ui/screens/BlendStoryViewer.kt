package pushkar.chorus.music.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.blend.BlendResult
import pushkar.chorus.music.blend.BlendStoryPreviewPlayer
import pushkar.chorus.music.blend.TasteTrack
import pushkar.chorus.music.ui.component.BlendCoverArtwork
import pushkar.chorus.music.ui.component.BlendMemberAvatar
import pushkar.chorus.music.ui.component.rememberBlendPalette
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TOTAL_SCENES = 6
private const val SCENE_DURATION_MS = 6_000L

/**
 * Full-screen Chorus Blend Story page.
 * Features a colliding/merging orb blending animation and isolated background audio previews
 * that NEVER hijack the main queue or activate the MiniPlayer.
 */
@Composable
fun BlendStoryViewer(
    blend: BlendResult,
    onPreviewTrack: ((TasteTrack) -> Unit)? = null,
    onPlayBlend: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val palette = rememberBlendPalette(blend.token)

    val previewPlayer = remember(context) { BlendStoryPreviewPlayer(context) }
    val isMuted by previewPlayer.isMuted.collectAsState()
    val previewPlaying by previewPlayer.isPlaying.collectAsState()
    val activePreviewTrackId by previewPlayer.activeTrackId.collectAsState()

    var sceneIndex by remember { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }

    // Quietly pause main playback only while the story page is active, and restore it on exit.
    DisposableEffect(Unit) {
        val wasMainPlaying = playerConnection?.player?.isPlaying == true
        if (wasMainPlaying) {
            playerConnection?.player?.pause()
        }
        onDispose {
            previewPlayer.release()
            if (wasMainPlaying) {
                playerConnection?.player?.play()
            }
        }
    }

    val shareStory = remember(blend, context) {
        {
            val names = blend.members.joinToString(" + ") { it.displayName }
            val sig = blend.story.signatureSharedTrack?.track?.let { " · Song: ${it.title}" }.orEmpty()
            val text = "Our Chorus Blend ($names) is a ${blend.story.matchScore}% ${blend.story.tierLabel} match$sig! Join: ${blend.inviteLink}"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, "Share Chorus Blend Story"))
        }
    }

    BackHandler(onBack = onClose)

    // Auto-preview isolated background audio when entering song / wild-card slides.
    LaunchedEffect(sceneIndex) {
        progress.snapTo(0f)
        when (sceneIndex) {
            2 -> blend.story.signatureSharedTrack?.track?.id?.let { previewPlayer.playPreview(it) }
            4 -> blend.story.wildCards.firstOrNull()?.track?.id?.let { previewPlayer.playPreview(it) }
            else -> if (sceneIndex == 0 || sceneIndex == 1 || sceneIndex == 3 || sceneIndex == 5) {
                // Keep subtle background preview playing softly if already active, or start signature song on cover.
                if (sceneIndex == 0 && activePreviewTrackId == null) {
                    blend.story.signatureSharedTrack?.track?.id?.let { previewPlayer.playPreview(it) }
                }
            }
        }
        while (progress.value < 1f) {
            if (!isPaused) {
                progress.animateTo(
                    targetValue = (progress.value + 0.02f).coerceAtMost(1f),
                    animationSpec = tween(durationMillis = (SCENE_DURATION_MS * 0.02f).toInt()),
                )
            } else {
                delay(80L)
            }
        }
        if (sceneIndex < TOTAL_SCENES - 1) {
            sceneIndex++
        }
    }

    LaunchedEffect(isPaused) {
        if (isPaused) previewPlayer.pause() else previewPlayer.resume()
    }

    val accent = if (isNothing) tokens.accentRed else palette.colors[0]
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            palette.base,
            palette.colors[0].copy(alpha = 0.22f),
            palette.colors[2].copy(alpha = 0.20f),
            palette.base,
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .pointerInput(sceneIndex) {
                detectTapGestures(
                    onPress = {
                        isPaused = true
                        tryAwaitRelease()
                        isPaused = false
                    },
                    onTap = { offset ->
                        if (offset.x < size.width * 0.33f) {
                            if (sceneIndex > 0) sceneIndex--
                        } else if (sceneIndex < TOTAL_SCENES - 1) {
                            sceneIndex++
                        } else {
                            onClose()
                        }
                    },
                )
            },
    ) {
        // Subtle blurred album-art backdrop on the signature song slide
        val sigThumb = blend.story.signatureSharedTrack?.track?.thumbnail
        if (sceneIndex == 2 && !sigThumb.isNullOrBlank()) {
            AsyncImage(
                model = sigThumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(48.dp)
                    .graphicsLayer { alpha = 0.32f },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f)),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            // Segmented story progress bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(TOTAL_SCENES) { idx ->
                    val fill = when {
                        idx < sceneIndex -> 1f
                        idx == sceneIndex -> progress.value
                        else -> 0f
                    }
                    pushkar.chorus.music.ui.component.ChorusProgressBar(
                        progress = fill,
                        activeColor = Color.White,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        height = 3.dp,
                        dotCount = 12,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Story header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "CHORUS BLEND",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                    if (previewPlaying && !isMuted) {
                        PreviewPulseBadge()
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { previewPlayer.setMuted(!isMuted) }) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Unmute preview" else "Mute preview",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = shareStory) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share Story",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                        )
                    }
                }
            }

            // Scene Deck
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = sceneIndex,
                    transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(220)) },
                    label = "blendStoryScene",
                ) { scene ->
                    when (scene) {
                        0 -> BlendCollisionIntroSlide(blend = blend, paletteColors = palette.colors)
                        1 -> BlendMatchScoreSlide(blend = blend, accent = accent)
                        2 -> BlendSignatureSongSlide(blend = blend, accent = accent)
                        3 -> BlendSharedArtistsSlide(blend = blend, accent = accent)
                        4 -> BlendWildCardsSlide(
                            blend = blend,
                            accent = accent,
                            activeTrackId = activePreviewTrackId,
                            isPlaying = previewPlaying,
                            onSelectTrack = { track ->
                                if (activePreviewTrackId == track.id && previewPlaying) {
                                    previewPlayer.pause()
                                } else {
                                    previewPlayer.playPreview(track.id)
                                }
                                onPreviewTrack?.invoke(track)
                            },
                        )
                        else -> BlendSummarySlide(
                            blend = blend,
                            accent = accent,
                            onShare = shareStory,
                            onListen = {
                                previewPlayer.stop()
                                onPlayBlend()
                                onClose()
                            },
                        )
                    }
                }
            }

            // Bottom hint
            Text(
                text = if (isPaused) "Paused" else "Tap sides to navigate · Hold to pause",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
            )
        }
    }
}

@Composable
private fun PreviewPulseBadge() {
    val inf = rememberInfiniteTransition(label = "previewPulse")
    val pulse by inf.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulseAlpha",
    )
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.16f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = pulse)),
            )
            Text(
                text = "PREVIEW",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
    }
}

@Composable
private fun BlendCollisionIntroSlide(
    blend: BlendResult,
    paletteColors: List<Color>,
) {
    val mergeProgress = remember { Animatable(0f) }
    LaunchedEffect(blend.token) {
        mergeProgress.snapTo(0f)
        mergeProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1_450, easing = FastOutSlowInEasing),
        )
    }
    val inf = rememberInfiniteTransition(label = "orbOrbit")
    val breathe by inf.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(2_400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orbBreathe",
    )
    val count = blend.members.size.coerceIn(2, 4)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .size(240.dp)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                val t = mergeProgress.value
                val startDist = w * 0.40f
                val endDist = w * (if (count == 2) 0.14f else 0.16f)
                val dist = androidx.compose.ui.util.lerp(startDist, endDist, t) * breathe
                val swirlAngle = (1f - t) * 0.55f
                val baseR = w * (if (count == 2) 0.30f else 0.24f)

                for (i in 0 until count) {
                    val angle = (2.0 * PI * i / count) + swirlAngle - (if (count == 2) 0.0 else PI / 2.0)
                    val ox = cx + (cos(angle) * dist).toFloat()
                    val oy = cy + (sin(angle) * dist).toFloat()
                    val cA = paletteColors[i % paletteColors.size]
                    val cB = paletteColors[(i + 1) % paletteColors.size]
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(cA.copy(alpha = 0.96f), cB.copy(alpha = 0.85f), Color.Transparent),
                            center = Offset(ox, oy),
                            radius = baseR * 1.15f,
                        ),
                        radius = baseR * 1.15f,
                        center = Offset(ox, oy),
                        blendMode = BlendMode.Screen,
                    )
                }

                // Luminous fusion core once the orbs collide
                if (t > 0.35f) {
                    val coreAlpha = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f) * 0.42f * breathe
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = coreAlpha), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = w * 0.26f,
                        ),
                        radius = w * 0.26f,
                        center = Offset(cx, cy),
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (blend.members.size <= 2) "Two tastes collide" else "${blend.members.size} tastes collide",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.72f),
                letterSpacing = 1.sp,
            )
            Text(
                text = blend.playlistTitle,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Updated daily from your listening",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun BlendMatchScoreSlide(
    blend: BlendResult,
    accent: Color,
) {
    val scoreAnim by animateFloatAsState(
        targetValue = blend.story.matchScore.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessVeryLow),
        label = "matchScoreAnim",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "TASTE MATCH",
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.6.sp,
            color = Color.White.copy(alpha = 0.72f),
        )
        Text(
            text = "${scoreAnim.toInt()}%",
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 84.sp, lineHeight = 84.sp),
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = accent.copy(alpha = 0.28f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
        ) {
            Text(
                text = blend.story.tierLabel.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp),
            )
        }
        if (blend.story.scoreDelta != 0) {
            val prefix = if (blend.story.scoreDelta > 0) "↑ +" else "↓ "
            Text(
                text = "$prefix${blend.story.scoreDelta}% since last sync",
                style = MaterialTheme.typography.labelMedium,
                color = accent,
            )
        }
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(
                "Artists" to blend.story.breakdown.artistPct,
                "Tracks" to blend.story.breakdown.trackPct,
                "Synergy" to blend.story.breakdown.synergyPct,
            ).forEach { (label, pct) ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
                        Text("$pct%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth((pct / 100f).coerceIn(0.05f, 1f))
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent),
                        )
                    }
                }
            }
        }
        if (blend.story.pairwiseScores.size > 1) {
            Spacer(Modifier.height(4.dp))
            blend.story.pairwiseScores.take(4).forEach { pair ->
                Text(
                    text = "${pair.aName} ↔ ${pair.bName} · ${pair.score}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }
        Text(
            text = blend.story.energySummary,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.76f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun BlendSignatureSongSlide(
    blend: BlendResult,
    accent: Color,
) {
    val song = blend.story.signatureSharedTrack?.track
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "THE SONG THAT UNITES YOU",
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.4.sp,
            color = Color.White.copy(alpha = 0.78f),
        )
        AsyncImage(
            model = song?.thumbnail,
            contentDescription = song?.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(240.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White.copy(alpha = 0.12f)),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = song?.title ?: "Shared Favorite",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song?.artist.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = accent.copy(alpha = 0.24f),
        ) {
            Text(
                text = "Playing preview in background",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun BlendSharedArtistsSlide(
    blend: BlendResult,
    accent: Color,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "TOP SHARED ARTISTS",
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.4.sp,
            color = Color.White.copy(alpha = 0.75f),
        )
        if (blend.story.sharedArtists.isEmpty()) {
            Text(
                text = "Keep listening to unlock shared artists.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
            )
        } else {
            blend.story.sharedArtists.take(5).forEachIndexed { idx, artist ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.width(20.dp),
                    )
                    AsyncImage(
                        model = artist.thumbnail,
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f)),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.16f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(artist.score.coerceIn(0.12f, 1f))
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(accent),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlendWildCardsSlide(
    blend: BlendResult,
    accent: Color,
    activeTrackId: String?,
    isPlaying: Boolean,
    onSelectTrack: (TasteTrack) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "SIGNATURE PICKS",
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.4.sp,
            color = Color.White.copy(alpha = 0.75f),
        )
        Text(
            text = "Tap any pick to preview in background",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.65f),
        )
        blend.story.wildCards.take(4).forEach { wc ->
            val active = activeTrackId == wc.track.id
            val member = blend.members.firstOrNull { it.displayName.equals(wc.displayName, ignoreCase = true) }
                ?: pushkar.chorus.music.blend.BlendMember("wc_${wc.displayName}", wc.displayName, wc.avatar)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (active) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, if (active) accent else Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTrack(wc.track) },
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BlendMemberAvatar(member = member, size = 38.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = wc.track.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${wc.displayName} · ${wc.track.artist}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.74f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = if (active && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Preview",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun BlendSummarySlide(
    blend: BlendResult,
    accent: Color,
    onShare: () -> Unit,
    onListen: () -> Unit,
) {
    val memberSubtitle = remember(blend.members) {
        blend.members.joinToString(" + ") { it.displayName.substringBefore(' ') }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BlendCoverArtwork(
            token = blend.token,
            memberCount = blend.members.size,
            subtitle = memberSubtitle,
            cornerRadius = 24.dp,
            modifier = Modifier.size(210.dp),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "${blend.story.matchScore}% Match · ${blend.story.tierLabel}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "${blend.tracks.size} songs blended · Updates daily",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.74f),
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(0.86f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onListen,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Listen to Blend", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onShare,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Story Card", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

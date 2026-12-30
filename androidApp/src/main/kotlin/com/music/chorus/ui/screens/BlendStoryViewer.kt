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
import pushkar.chorus.music.ui.theme.ChorusMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Replay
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
import pushkar.chorus.music.blend.BlendStore
import pushkar.chorus.music.blend.BlendStoryAudioEngine
import pushkar.chorus.music.blend.BlendStoryCue
import pushkar.chorus.music.blend.TasteTrack
import pushkar.chorus.music.ui.component.BlendCoverArtwork
import pushkar.chorus.music.ui.component.BlendMemberAvatar
import pushkar.chorus.music.ui.component.rememberBlendPalette
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TOTAL_SCENES = 7
private const val SCENE_DURATION_MS = 6_500L

/**
 * Upgraded 7-card Chorus Blend Story viewer powered by `BlendStoryAudioEngine`
 * (dual-deck 1000ms equal-power crossfade across per-slide `storySoundtrack` cues).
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
    val palette = rememberBlendPalette(blend.token)

    val audioEngine = remember(context) { BlendStoryAudioEngine(context) }
    val isMuted by audioEngine.isMuted.collectAsState()
    val previewPlaying by audioEngine.isPlaying.collectAsState()
    val activePreviewTrackId by audioEngine.activeTrackId.collectAsState()

    var sceneIndex by remember { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }

    // Build ordered cues aligned to the 7 story slides
    val slideCues = remember(blend) {
        val fromServer = blend.story.storySoundtrack
        val fallbackTracks = blend.tracks.map { it.track.id }.ifEmpty {
            listOfNotNull(blend.story.signatureSharedTrack?.track?.id)
        }
        val keys = listOf("intro", "match", "uniting", "artists", "discovery", "evolution", "outro")
        keys.mapIndexed { idx, key ->
            fromServer.firstOrNull { it.slideKey == key }
                ?: BlendStoryCue(
                    slideKey = key,
                    trackId = fallbackTracks.getOrElse(idx % fallbackTracks.size.coerceAtLeast(1)) { "" },
                    startOffsetMs = 22_000L,
                    reason = "fallback",
                )
        }
    }

    // Quietly pause main playback only while the story page is active & mark story seen.
    DisposableEffect(Unit) {
        BlendStore.markStorySeen(context, blend.token, blend.refreshCount)
        val wasMainPlaying = playerConnection?.player?.isPlaying == true
        if (wasMainPlaying) playerConnection.player.pause()
        onDispose {
            audioEngine.release()
            if (wasMainPlaying) playerConnection.player.play()
        }
    }

    val shareStory = remember(blend, context) {
        {
            val names = blend.members.joinToString(" + ") { it.displayName }
            val sig = blend.story.signatureSharedTrack?.track?.let { " · Song: ${it.title}" }.orEmpty()
            val text = "Our Chorus Blend ($names) is a ${blend.story.matchScore}% match$sig! Join with code: ${blend.inviteCode}"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, "Share Chorus Blend Story"))
        }
    }

    BackHandler(onBack = onClose)

    // Crossfade smoothly to the mapped cue for each slide and preload the next slide's cue.
    LaunchedEffect(sceneIndex) {
        progress.snapTo(0f)
        val currentCue = slideCues.getOrNull(sceneIndex)
        val nextCue = slideCues.getOrNull(sceneIndex + 1)
        if (currentCue != null && currentCue.trackId.isNotBlank()) {
            audioEngine.playCue(currentCue, nextCue)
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
        if (isPaused) audioEngine.pause() else audioEngine.resume()
    }

    val accent = if (isNothing) tokens.accentRed else palette.colors[0]
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            palette.base,
            palette.colors[sceneIndex % palette.colors.size].copy(alpha = 0.28f),
            palette.colors[(sceneIndex + 2) % palette.colors.size].copy(alpha = 0.22f),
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
        val sigThumb = blend.story.signatureSharedTrack?.track?.thumbnail
        if (sceneIndex == 2 && !sigThumb.isNullOrBlank()) {
            AsyncImage(
                model = sigThumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (!ChorusMotion.isThermalSafe) Modifier.blur(24.dp) else Modifier)
                    .graphicsLayer { alpha = if (ChorusMotion.isThermalSafe) 0.22f else 0.35f },
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            // Segmented progress bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                        trackColor = Color.White.copy(alpha = 0.24f),
                        height = 3.dp,
                        dotCount = 10,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Header controls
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
                        color = Color.White.copy(alpha = 0.92f),
                    )
                    if (previewPlaying && !isMuted) {
                        PreviewPulseBadge()
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { isPaused = !isPaused }) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (isPaused) "Resume story" else "Pause story",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = { audioEngine.setMuted(!isMuted) }) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }

            // 7-Card Deck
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
                        0 -> CollisionIntroCard(blend = blend, paletteColors = palette.colors)
                        1 -> TasteMatchCard(blend = blend, accent = accent)
                        2 -> UnitingSongCard(blend = blend, accent = accent)
                        3 -> SharedArtistsVibeCard(blend = blend, accent = accent)
                        4 -> WhoBroughtWhatCard(
                            blend = blend,
                            accent = accent,
                            activeTrackId = activePreviewTrackId,
                            isPlaying = previewPlaying,
                            onSelectTrack = { track ->
                                if (activePreviewTrackId == track.id && previewPlaying) {
                                    audioEngine.pause()
                                } else {
                                    audioEngine.playCue(BlendStoryCue("discovery", track.id, 25_000L, "tap"))
                                }
                                onPreviewTrack?.invoke(track)
                            },
                        )
                        5 -> EvolutionCard(blend = blend, accent = accent)
                        else -> PosterReadyCard(
                            blend = blend,
                            accent = accent,
                            onShare = shareStory,
                            onGoToBlend = {
                                audioEngine.stop()
                                onClose()
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = { sceneIndex = 0 }) {
                    Icon(Icons.Rounded.Replay, contentDescription = "Replay story", tint = Color.White.copy(alpha = 0.72f))
                }
                Text(
                    text = if (isPaused) "Paused" else "Tap sides · Hold to pause",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f),
                )
                IconButton(onClick = shareStory) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share Story", tint = Color.White.copy(alpha = 0.72f))
                }
            }
        }
    }
}

@Composable
private fun PreviewPulseBadge() {
    val inf = rememberInfiniteTransition(label = "previewPulse")
    val pulse by inf.animateFloat(0.45f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "a")
    Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.16f)) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = pulse)))
            Text("AUDIO", fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = Color.White)
        }
    }
}

@Composable
private fun CollisionIntroCard(blend: BlendResult, paletteColors: List<Color>) {
    val mergeProgress = remember { Animatable(0f) }
    LaunchedEffect(blend.token) {
        mergeProgress.snapTo(0f)
        mergeProgress.animateTo(
            1f,
            tween(if (ChorusMotion.isThermalSafe) 680 else 1_450, easing = ChorusMotion.EaseGlide),
        )
    }
    val inf = rememberInfiniteTransition(label = "orbOrbit")
    val breathe by inf.animateFloat(
        0.94f,
        1.06f,
        infiniteRepeatable(
            tween(if (ChorusMotion.isThermalSafe) 3_600 else 2_400, easing = ChorusMotion.EaseGlide),
            RepeatMode.Reverse,
        ),
        label = "b",
    )
    val count = blend.members.size.coerceIn(2, 4)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(230.dp)) {
            Canvas(Modifier.size(230.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val t = mergeProgress.value
                val dist = androidx.compose.ui.util.lerp(size.width * 0.40f, size.width * (if (count == 2) 0.14f else 0.16f), t) * breathe
                val swirl = (1f - t) * 0.55f
                val baseR = size.width * (if (count == 2) 0.30f else 0.24f)
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i / count) + swirl - (if (count == 2) 0.0 else PI / 2.0)
                    val ox = cx + (cos(angle) * dist).toFloat()
                    val oy = cy + (sin(angle) * dist).toFloat()
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(paletteColors[i % paletteColors.size].copy(alpha = 0.96f), paletteColors[(i + 1) % paletteColors.size].copy(alpha = 0.85f), Color.Transparent),
                            Offset(ox, oy),
                            baseR * 1.15f,
                        ),
                        radius = baseR * 1.15f,
                        center = Offset(ox, oy),
                        blendMode = BlendMode.Screen,
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = if (blend.members.size <= 2) "Get ready for a mix as unique\nas the two of you." else "Get ready for a mix as unique\nas all of you.",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = blend.playlistTitle,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun TasteMatchCard(blend: BlendResult, accent: Color) {
    val isGroup = blend.members.size >= 3
    val scoreAnim by animateFloatAsState(blend.story.matchScore.toFloat(), spring(stiffness = Spring.StiffnessVeryLow), label = "s")
    val highest = blend.story.highestMatch
    val lowest = blend.story.lowestMatch

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (isGroup && highest != null && lowest != null) {
            Text("YOUR TASTE MATCHES", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.6.sp, color = Color.White.copy(alpha = 0.72f))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("HIGHEST MATCH", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.2.sp, color = accent)
                    Text(highest.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text("${highest.score}% match", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f))
                }
            }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LOWEST MATCH", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.2.sp, color = Color.White.copy(alpha = 0.65f))
                    Text(lowest.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text("${lowest.score}% match", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.78f))
                }
            }
        } else {
            Text("YOUR TASTE MATCH IS", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.6.sp, color = Color.White.copy(alpha = 0.72f))
            Text(
                text = "${scoreAnim.toInt()}%",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 92.sp, lineHeight = 92.sp),
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accent.copy(alpha = 0.28f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
            ) {
                Text(
                    text = blend.story.tierLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun UnitingSongCard(blend: BlendResult, accent: Color) {
    val song = blend.story.signatureSharedTrack?.track
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = if (blend.members.size <= 2) "THE SONG THAT BRINGS\nYOU TWO TOGETHER" else "THE SONG THAT BRINGS\nYOU ALL TOGETHER",
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.4.sp,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
        Box(contentAlignment = Alignment.Center) {
            AsyncImage(
                model = song?.thumbnail,
                contentDescription = song?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(226.dp)
                    .clip(CircleShape)
                    .border(BorderStroke(3.dp, accent.copy(alpha = 0.85f)), CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
    }
}

@Composable
private fun SharedArtistsVibeCard(blend: BlendResult, accent: Color) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = blend.story.groupVibe.headline,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Text(
            text = blend.story.groupVibe.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.74f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        blend.story.sharedArtists.take(4).forEachIndexed { idx, artist ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("${idx + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent, modifier = Modifier.width(20.dp))
                AsyncImage(
                    model = artist.thumbnail,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(artist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.16f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(artist.score.coerceIn(0.15f, 1f)).clip(RoundedCornerShape(999.dp)).background(accent))
                    }
                }
            }
        }
    }
}

@Composable
private fun WhoBroughtWhatCard(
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
        Text("WHO BROUGHT WHAT", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.4.sp, color = Color.White.copy(alpha = 0.78f))
        Text("Tap any track to crossfade preview", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.62f))
        blend.story.wildCards.take(4).forEach { wc ->
            val active = activeTrackId == wc.track.id
            val member = blend.members.firstOrNull { it.displayName.equals(wc.displayName, ignoreCase = true) }
                ?: pushkar.chorus.music.blend.BlendMember("wc_${wc.displayName}", wc.displayName, wc.avatar)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (active) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, if (active) accent else Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth().clickable { onSelectTrack(wc.track) },
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AsyncImage(
                        model = wc.track.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.14f)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(wc.track.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${wc.displayName} · ${wc.track.artist}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.74f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BlendMemberAvatar(member = member, size = 28.dp)
                }
            }
        }
    }
}

@Composable
private fun EvolutionCard(blend: BlendResult, accent: Color) {
    val evo = blend.story.evolution
    val deltaLabel = when {
        evo.scoreDelta > 0 -> "↑ +${evo.scoreDelta}%"
        evo.scoreDelta < 0 -> "↓ ${evo.scoreDelta}%"
        else -> "Steady"
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("HOW YOUR BLEND EVOLVES", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.4.sp, color = Color.White.copy(alpha = 0.76f))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(22.dp), color = Color.White.copy(alpha = 0.10f), modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(deltaLabel, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = accent)
                    Text("Match shift", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                }
            }
            Surface(shape = RoundedCornerShape(22.dp), color = Color.White.copy(alpha = 0.10f), modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${evo.newTracksCount}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text("New today", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                }
            }
        }
        Surface(shape = RoundedCornerShape(22.dp), color = Color.White.copy(alpha = 0.10f), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${evo.streakDays} day${if (evo.streakDays == 1) "" else "s"} blended", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Updates automatically as everyone listens", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
            }
        }
        if (evo.staleMembers.isNotEmpty()) {
            val s = evo.staleMembers.first()
            Text(
                text = "Using ${s.displayName}'s last synced taste (${s.daysSinceSync}d ago)",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.58f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PosterReadyCard(
    blend: BlendResult,
    accent: Color,
    onShare: () -> Unit,
    onGoToBlend: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        BlendCoverArtwork(
            token = blend.token,
            memberCount = blend.members.size,
            subtitle = "${blend.story.matchScore}% taste match",
            cornerRadius = 24.dp,
            modifier = Modifier.size(210.dp),
        )
        Text(
            text = "Your mix is ready",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onGoToBlend,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Text("Go to your Blend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
            onClick = onShare,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Share Story", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
}

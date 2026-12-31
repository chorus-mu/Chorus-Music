package pushkar.chorus.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val JAM_LIVE_REACTION_EMOJIS = listOf("🔥", "❤️", "😂", "🎵", "👏", "😮")
const val MAX_ACTIVE_REACTION_PARTICLES = 45

data class FloatingReactionParticle(
    val id: Long,
    val emoji: String,
    val isBurst: Boolean,
    val startXFraction: Float,
    val swayAmplitudeDp: Float,
    val swayFrequency: Float,
    val rotationDeg: Float,
    val scaleMultiplier: Float,
    val durationMs: Int,
    // Radial burst trajectory (fraction of overlay width/height)
    val burstAngleRad: Float,
    val burstDistanceFraction: Float,
)

/**
 * Compact Zoom/Live-style reaction bar placed directly below the Jamming room player.
 * - Unlimited rapid taps: every tap floats an emoji immediately (0ms optimistic spawn).
 * - Rapidly tapping the same emoji within 1.5s builds a combo counter (x2, x3...).
 * - At 5+ rapid taps, triggers a full-screen radial MEGA BURST across every member's screen!
 */
@Composable
fun JammingReactionBar(
    onReact: (emoji: String, burstCount: Int, isBurst: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current

    var comboEmoji by remember { mutableStateOf<String?>(null) }
    var comboCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    // Auto-clear combo badge after 1.5s of inactivity.
    LaunchedEffect(lastTapMs, comboCount) {
        if (comboCount > 0) {
            delay(1_500L)
            if (System.currentTimeMillis() - lastTapMs >= 1_450L) {
                comboCount = 0
                comboEmoji = null
            }
        }
    }

    Card(
        shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isNothing) tokens.surface1 else colors.surfaceVariant.copy(alpha = 0.28f),
        ),
        border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            JAM_LIVE_REACTION_EMOJIS.forEach { emoji ->
                var pressedPulse by remember { mutableStateOf(false) }
                val pulseScale by animateFloatAsState(
                    targetValue = if (pressedPulse) 1.32f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "reactionTapPulse",
                )
                LaunchedEffect(pressedPulse) {
                    if (pressedPulse) {
                        delay(90L)
                        pressedPulse = false
                    }
                }
                val isActiveCombo = comboEmoji == emoji && comboCount >= 2

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActiveCombo) {
                                (if (isNothing) NothingRed else colors.primary).copy(alpha = 0.18f)
                            } else {
                                Color.Transparent
                            },
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            pressedPulse = true
                            val now = System.currentTimeMillis()
                            if (comboEmoji == emoji && now - lastTapMs <= 1_500L) {
                                comboCount += 1
                            } else {
                                comboEmoji = emoji
                                comboCount = 1
                            }
                            lastTapMs = now

                            val triggerBurst = comboCount >= 5 && (comboCount == 5 || comboCount % 4 == 0)
                            if (triggerBurst) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onReact(emoji, 14, true)
                            } else {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onReact(emoji, 1, false)
                            }
                        },
                ) {
                    Text(
                        text = emoji,
                        fontSize = 22.sp,
                        modifier = Modifier.graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        },
                    )
                    this@Row.AnimatedVisibility(
                        visible = isActiveCombo,
                        enter = scaleIn() + fadeIn(),
                        exit = scaleOut() + fadeOut(),
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isNothing) NothingRed else colors.primary,
                        ) {
                            Text(
                                text = "×$comboCount",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (isNothing) Color.White else colors.onPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen non-touch-blocking floating emoji overlay tuned for 120Hz AMOLED.
 * - Normal tap: Zoom-style floating rise with gentle sine-wave sway and pop-in scale.
 * - Burst tap: Radial explosion that fans emojis out across the entire screen.
 */
@Composable
fun JammingReactionOverlay(
    particles: List<FloatingReactionParticle>,
    onParticleFinished: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (particles.isEmpty()) return
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val maxBurstRadiusPx = minOf(widthPx, heightPx) * 0.82f

        particles.forEach { particle ->
            keyedParticle(
                particle = particle,
                widthPx = widthPx,
                heightPx = heightPx,
                maxBurstRadiusPx = maxBurstRadiusPx,
                onFinished = { onParticleFinished(particle.id) },
            )
        }
    }
}

@Composable
private fun keyedParticle(
    particle: FloatingReactionParticle,
    widthPx: Float,
    heightPx: Float,
    maxBurstRadiusPx: Float,
    onFinished: () -> Unit,
) {
    val density = LocalDensity.current
    val progress = remember(particle.id) { Animatable(0f) }

    LaunchedEffect(particle.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = particle.durationMs,
                easing = if (particle.isBurst) FastOutSlowInEasing else LinearEasing,
            ),
        )
        onFinished()
    }

    val p = progress.value
    val swayAmpPx = with(density) { particle.swayAmplitudeDp.dp.toPx() }

    val tx: Float
    val ty: Float
    val scale: Float
    val alpha: Float
    val rotation: Float

    if (particle.isBurst) {
        // Radial explosion from center-lower screen spreading everywhere.
        val originX = widthPx * 0.5f
        val originY = heightPx * 0.62f
        val dist = maxBurstRadiusPx * particle.burstDistanceFraction * p
        tx = originX + cos(particle.burstAngleRad) * dist
        ty = originY + sin(particle.burstAngleRad) * dist - (heightPx * 0.08f * p)
        val pop = if (p < 0.14f) (p / 0.14f) * 1.35f else 1.35f - (p - 0.14f) * 0.45f
        scale = (pop * particle.scaleMultiplier).coerceAtLeast(0.4f)
        alpha = when {
            p < 0.08f -> p / 0.08f
            p > 0.68f -> ((1f - p) / 0.32f).coerceIn(0f, 1f)
            else -> 1f
        }
        rotation = particle.rotationDeg * p
    } else {
        // Classic Zoom / Instagram-Live floating emoji with smooth sine sway.
        val startX = widthPx * particle.startXFraction
        val startY = heightPx * 0.86f
        val travelY = heightPx * 0.72f
        tx = startX + sin(p * PI.toFloat() * particle.swayFrequency) * swayAmpPx
        ty = startY - (travelY * p)
        val pop = when {
            p < 0.10f -> (p / 0.10f) * 1.2f
            p < 0.22f -> 1.2f - ((p - 0.10f) / 0.12f) * 0.2f
            else -> 1.0f - ((p - 0.22f) * 0.15f)
        }
        scale = (pop * particle.scaleMultiplier).coerceAtLeast(0.45f)
        alpha = when {
            p < 0.08f -> p / 0.08f
            p > 0.72f -> ((1f - p) / 0.28f).coerceIn(0f, 1f)
            else -> 1f
        }
        rotation = sin(p * PI.toFloat() * 2f) * particle.rotationDeg
    }

    androidx.compose.runtime.key(particle.id) {
        Text(
            text = particle.emoji,
            fontSize = 30.sp,
            modifier = Modifier.graphicsLayer {
                translationX = tx
                translationY = ty
                scaleX = scale
                scaleY = scale
                rotationZ = rotation
                this.alpha = alpha
            },
        )
    }
}

/** Spawns either a single floating reaction or a full-screen radial burst batch. */
fun spawnReactionParticles(
    nextId: () -> Long,
    emoji: String,
    isBurst: Boolean,
    count: Int,
): List<FloatingReactionParticle> {
    val safeCount = count.coerceIn(1, 18)
    return List(safeCount) { idx ->
        if (isBurst) {
            val spreadAngle = (-PI.toFloat() * 0.95f) + (idx.toFloat() / safeCount) * (PI.toFloat() * 1.9f) +
                (Random.nextFloat() - 0.5f) * 0.28f
            FloatingReactionParticle(
                id = nextId(),
                emoji = emoji,
                isBurst = true,
                startXFraction = 0.5f,
                swayAmplitudeDp = 0f,
                swayFrequency = 0f,
                rotationDeg = (Random.nextFloat() - 0.5f) * 70f,
                scaleMultiplier = 0.75f + Random.nextFloat() * 0.7f,
                durationMs = 1_150 + Random.nextInt(550),
                burstAngleRad = spreadAngle,
                burstDistanceFraction = 0.35f + Random.nextFloat() * 0.65f,
            )
        } else {
            FloatingReactionParticle(
                id = nextId(),
                emoji = emoji,
                isBurst = false,
                startXFraction = 0.14f + Random.nextFloat() * 0.72f,
                swayAmplitudeDp = 16f + Random.nextFloat() * 24f,
                swayFrequency = 1.6f + Random.nextFloat() * 1.4f,
                rotationDeg = 10f + Random.nextFloat() * 14f,
                scaleMultiplier = 0.9f + Random.nextFloat() * 0.32f,
                durationMs = 2_100 + Random.nextInt(700),
                burstAngleRad = 0f,
                burstDistanceFraction = 0f,
            )
        }
    }
}

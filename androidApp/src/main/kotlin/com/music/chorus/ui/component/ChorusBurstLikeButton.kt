package pushkar.chorus.music.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.BurstLikeStyle
import pushkar.chorus.music.constants.BurstLikeStyleKey
import pushkar.chorus.music.constants.ChorusCuesHapticPopKey
import pushkar.chorus.music.ui.theme.ChorusMotion
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class BurstLikeIcon { HEART, STAR }

private val XPink = Color(0xFFF91880)
private val XLavender = Color(0xFFCC8EF5)
private val StarGold = Color(0xFFFFB300)
private val StarPeach = Color(0xFFFF7043)

private data class BurstDotPair(val angleDeg: Float, val c1: Color, val c2: Color)

private val HeartDotPairs = listOf(
    BurstDotPair(-90f, Color(0xFF8CE8C3), Color(0xFF91D2FA)),
    BurstDotPair(-38f, Color(0xFFF48FB1), Color(0xFF9CD5F9)),
    BurstDotPair(12f, Color(0xFFCC8EF5), Color(0xFFFFAD1F)),
    BurstDotPair(64f, Color(0xFF8CE8C3), Color(0xFFF48FB1)),
    BurstDotPair(116f, Color(0xFF91D2FA), Color(0xFFCC8EF5)),
    BurstDotPair(168f, Color(0xFFFFAD1F), Color(0xFF8CE8C3)),
    BurstDotPair(220f, Color(0xFFF48FB1), Color(0xFF91D2FA)),
)

private val StarDotPairs = listOf(
    BurstDotPair(-90f, Color(0xFFFFE082), Color(0xFFFFAB91)),
    BurstDotPair(-38f, Color(0xFFFFD54F), Color.White),
    BurstDotPair(12f, Color(0xFFFF8A65), Color(0xFFFFE082)),
    BurstDotPair(64f, Color(0xFFFFD54F), Color(0xFF80CBC4)),
    BurstDotPair(116f, Color(0xFFFFAB91), Color(0xFFFFF59D)),
    BurstDotPair(168f, Color.White, Color(0xFFFFB300)),
    BurstDotPair(220f, Color(0xFFFFD54F), Color(0xFFFF8A65)),
)

private fun easeOutCubic(t: Float): Float = 1f - (1f - t).pow(3)

private fun elasticPopScale(t: Float): Float {
    if (t <= 0f) return 0f
    if (t >= 1f) return 1f
    val p = 0.42f
    return (2.0.pow(-9.0 * t) * sin((t - p / 4.0) * (2.0 * PI) / p) + 1.0).toFloat()
}

/**
 * Unclipped X/Twitter-style burst Like icon connected to [ChorusMotion] & [RenderQualityController].
 * Works for both Solid Player (Heart) and Fluid Player (Star), adapting cleanly to
 * Nothing OS, Monochrome, and Material 3 themes.
 */
@Composable
fun ChorusBurstLikeIcon(
    liked: Boolean,
    modifier: Modifier = Modifier,
    iconType: BurstLikeIcon = BurstLikeIcon.HEART,
    iconSize: Dp = 20.dp,
    likedTint: Color? = null,
    unlikedTint: Color = MaterialTheme.colorScheme.onSurface,
    filledResId: Int? = null,
    outlinedResId: Int? = null,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val (burstStyle) = rememberEnumPreference(BurstLikeStyleKey, defaultValue = BurstLikeStyle.X_BURST)
    val (hapticPop) = rememberPreference(ChorusCuesHapticPopKey, defaultValue = true)
    val haptic = LocalHapticFeedback.current

    val resolvedFilled = filledResId ?: if (iconType == BurstLikeIcon.STAR) R.drawable.star else R.drawable.favorite
    val resolvedOutlined = outlinedResId ?: R.drawable.favorite_border
    val useVectorOutlinedStar = outlinedResId == null && iconType == BurstLikeIcon.STAR

    val resolvedLikedTint = likedTint ?: when {
        isNothing -> NothingRed
        iconType == BurstLikeIcon.STAR -> StarGold
        else -> XPink
    }
    val ringEndColor = when {
        isNothing -> NothingRed.copy(alpha = 0.65f)
        iconType == BurstLikeIcon.STAR -> StarPeach
        else -> XLavender
    }
    val dotPairs = if (iconType == BurstLikeIcon.STAR) StarDotPairs else HeartDotPairs

    var wasLiked by remember { mutableStateOf(liked) }
    val progress = remember { Animatable(if (liked) 1f else 0f) }

    LaunchedEffect(liked, burstStyle) {
        val transitionedToLiked = liked && !wasLiked
        wasLiked = liked
        if (transitionedToLiked && burstStyle != BurstLikeStyle.OFF) {
            if (hapticPop) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            val durationMs = when {
                ChorusMotion.isThermalSafe -> 520
                burstStyle == BurstLikeStyle.MINIMAL -> 640
                else -> 920
            }
            progress.snapTo(0f)
            // Use LinearEasing because each phase inside Canvas already has its own
            // easeOutCubic / elasticPopScale curve — double-easing with EaseGlide made it snap too fast.
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
            )
        } else {
            progress.snapTo(if (liked) 1f else 0f)
        }
    }

    val t = progress.value
    val isAnimatingBurst = liked && burstStyle != BurstLikeStyle.OFF && t < 0.999f

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        // Unclipped burst overlay — expands gracefully outside a 40.dp circular button rim.
        if (isAnimatingBurst) {
            val canvasSize = iconSize * 3.1f
            Canvas(modifier = Modifier.size(canvasSize)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseR = iconSize.toPx() * 0.5f

                // Phase 2: Solid circle expands -> hollows into shrinking ring.
                if (t in 0.14f..0.56f) {
                    val ct = ((t - 0.14f) / 0.42f).coerceIn(0f, 1f)
                    val outerR = baseR * (0.3f + 1.85f * easeOutCubic(ct))
                    val innerR = if (t < 0.24f) 0f else outerR * ((t - 0.24f) / 0.30f).coerceIn(0f, 1f)
                    val strokeW = (outerR - innerR).coerceAtLeast(0f)
                    val midR = innerR + strokeW * 0.5f
                    val col = lerp(resolvedLikedTint, ringEndColor, ((t - 0.18f) / 0.28f).coerceIn(0f, 1f))
                    val alpha = if (t > 0.44f) (1f - (t - 0.44f) / 0.12f).coerceIn(0f, 1f) else 1f
                    if (strokeW > 0.3f && alpha > 0.01f) {
                        drawCircle(
                            color = col.copy(alpha = alpha),
                            radius = midR,
                            center = center,
                            style = Stroke(width = strokeW),
                        )
                    }
                }

                // Phase 3: 7 twin-dot pairs radiate outward (X_BURST only).
                if (burstStyle == BurstLikeStyle.X_BURST && t >= 0.34f) {
                    val dt = ((t - 0.34f) / 0.66f).coerceIn(0f, 1f)
                    val e = easeOutCubic(dt)
                    val alpha = (1f - dt.pow(2.2f)).coerceIn(0f, 1f)
                    val maxDist = baseR * 2.75f
                    val minDist = baseR * 1.05f
                    val d1 = minDist + (maxDist - minDist) * e
                    val d2 = (minDist * 0.85f) + ((maxDist - minDist) * 0.84f) * easeOutCubic((dt * 1.08f).coerceIn(0f, 1f))
                    val r1 = baseR * 0.22f * (1f - dt.pow(1.35f)).coerceAtLeast(0f)
                    val r2 = baseR * 0.15f * (1f - dt.pow(1.15f)).coerceAtLeast(0f)

                    dotPairs.forEach { pair ->
                        val rad1 = pair.angleDeg * (PI / 180.0)
                        val rad2 = (pair.angleDeg + 13f) * (PI / 180.0)
                        if (r1 > 0.4f) {
                            drawCircle(
                                color = (if (isNothing) NothingRed else pair.c1).copy(alpha = alpha),
                                radius = r1,
                                center = Offset(
                                    x = center.x + (cos(rad1) * d1).toFloat(),
                                    y = center.y + (sin(rad1) * d1).toFloat(),
                                ),
                            )
                        }
                        if (r2 > 0.4f) {
                            drawCircle(
                                color = (if (isNothing) Color.White else pair.c2).copy(alpha = alpha),
                                radius = r2,
                                center = Offset(
                                    x = center.x + (cos(rad2) * d2).toFloat(),
                                    y = center.y + (sin(rad2) * d2).toFloat(),
                                ),
                            )
                        }
                    }
                }
            }
        }

        val showOutlineShrink = isAnimatingBurst && t < 0.16f
        val showFilledPop = liked && (!isAnimatingBurst || t >= 0.38f)

        when {
            showOutlineShrink -> {
                val s = (1f - (t / 0.15f).coerceIn(0f, 1f)).coerceAtLeast(0f)
                val shrinkMod = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        scaleX = s
                        scaleY = s
                    }
                if (useVectorOutlinedStar) {
                    Icon(
                        imageVector = Icons.Rounded.StarOutline,
                        contentDescription = null,
                        tint = unlikedTint,
                        modifier = shrinkMod,
                    )
                } else {
                    Icon(
                        painter = painterResource(resolvedOutlined),
                        contentDescription = null,
                        tint = unlikedTint,
                        modifier = shrinkMod,
                    )
                }
            }
            showFilledPop -> {
                val ht = if (isAnimatingBurst) ((t - 0.38f) / 0.62f).coerceIn(0f, 1f) else 1f
                val s = if (isAnimatingBurst) elasticPopScale(ht) else 1f
                val rot = if (isAnimatingBurst && iconType == BurstLikeIcon.STAR) {
                    -28f * (1f - easeOutCubic(ht))
                } else {
                    0f
                }
                val popMod = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        scaleX = s
                        scaleY = s
                        rotationZ = rot
                    }
                if (filledResId == null) {
                    Icon(
                        imageVector = if (iconType == BurstLikeIcon.STAR) Icons.Rounded.Star else Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = resolvedLikedTint,
                        modifier = popMod,
                    )
                } else {
                    Icon(
                        painter = painterResource(resolvedFilled),
                        contentDescription = null,
                        tint = resolvedLikedTint,
                        modifier = popMod,
                    )
                }
            }
            !liked -> {
                if (useVectorOutlinedStar) {
                    Icon(
                        imageVector = Icons.Rounded.StarOutline,
                        contentDescription = null,
                        tint = unlikedTint,
                        modifier = Modifier.size(iconSize),
                    )
                } else {
                    Icon(
                        painter = painterResource(resolvedOutlined),
                        contentDescription = null,
                        tint = unlikedTint,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }
    }
}

@Composable
fun ChorusBurstLikeButton(
    liked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconType: BurstLikeIcon = BurstLikeIcon.HEART,
    iconSize: Dp = 20.dp,
    likedTint: Color? = null,
    unlikedTint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        ),
    ) {
        ChorusBurstLikeIcon(
            liked = liked,
            iconType = iconType,
            iconSize = iconSize,
            likedTint = likedTint,
            unlikedTint = unlikedTint,
        )
    }
}

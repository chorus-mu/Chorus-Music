package pushkar.chorus.music.ui.screens.lockscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.ClockFaceStyle
import pushkar.chorus.music.constants.LockscreenAodColorMode
import pushkar.chorus.music.constants.LockscreenClockAlignment
import pushkar.chorus.music.constants.LockscreenClockColorMode
import pushkar.chorus.music.constants.LockscreenClockFontFamily
import pushkar.chorus.music.constants.LockscreenClockFontStyle
import pushkar.chorus.music.constants.LockscreenClockStyle
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private const val BURN_IN_SHIFT_INTERVAL_MS = 60_000L

/**
 * Shared artwork image opacity and dark scrim alpha calculation for iOS-Style Dimmed Wallpaper AOD.
 * Ensures the Settings live preview and real lock-screen AOD respond identically to the dimness slider.
 */
internal fun computeIosAodDimMetrics(iosAodDimIntensity: Float): Pair<Float, Float> {
    val clamped = iosAodDimIntensity.coerceIn(0.10f, 0.95f)
    val imageAlpha = (1f - clamped * 0.62f).coerceIn(0.22f, 0.94f)
    val scrimAlpha = clamped
    return imageAlpha to scrimAlpha
}

/**
 * Layout-phase pixel-shift burn-in protection modifier for AMOLED AOD mode.
 * Reads the deterministic Lissajous offset inside `Modifier.offset { ... }`
 * every 60 seconds so zero recomposition occurs on shift ticks.
 */
fun Modifier.burnInProtection(
    enabled: Boolean,
    maxOffsetDp: Dp = 9.dp,
    intervalMs: Long = BURN_IN_SHIFT_INTERVAL_MS,
): Modifier = composed {
    if (!enabled) return@composed this

    val density = LocalDensity.current
    var step by remember { mutableIntStateOf(0) }

    LaunchedEffect(enabled, intervalMs) {
        while (isActive) {
            delay(intervalMs)
            step = (step + 1) % 36
        }
    }

    val maxPx = remember(maxOffsetDp, density) {
        with(density) { maxOffsetDp.toPx() }
    }

    this.offset {
        if (step == 0) {
            IntOffset.Zero
        } else {
            val angle = step * (2.0 * PI / 12.0)
            val xPx = (sin(angle) * maxPx).roundToInt()
            val yPx = (sin(angle * 1.5) * maxPx).roundToInt()
            IntOffset(xPx, yPx)
        }
    }
}

/**
 * Pure AMOLED Black (#000000) Always-On Display overlay.
 * Renders STRICTLY four elements:
 * 1. Selected Lock Screen Clock
 * 2. Song Name
 * 3. Artist Name
 * 4. Working Player Control Buttons (Previous, Play/Pause, Next)
 */
@Composable
fun PureAmoledAodOverlay(
    trackTitle: String,
    trackArtist: String,
    isPlaying: Boolean,
    clockStyle: LockscreenClockStyle,
    palette: LockscreenArtworkPalette,
    aodColorMode: LockscreenAodColorMode,
    iosLiquidGlass: Boolean,
    iosHeightScale: Float = 1.60f,
    iosWidthScale: Float = 1.50f,
    iosSpacingSp: Float = -6.0f,
    iosScale: Float = 1.0f,
    iosNumberWidth: Float = 1.45f,
    customFontFamily: LockscreenClockFontFamily,
    customFontStyle: LockscreenClockFontStyle,
    customScale: Float,
    customHeightScale: Float,
    customWidthScale: Float,
    customLetterSpacingSp: Float,
    customNumberWidth: Float = 1.0f,
    customSelectedFontId: String = "",
    importedFonts: List<ImportedLockscreenFont> = emptyList(),
    customColorMode: LockscreenClockColorMode,
    customAccentColor: Color,
    customAlignment: LockscreenClockAlignment,
    customVerticalOffsetDp: Float,
    customShowDate: Boolean,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onWakeFromAod: () -> Unit,
    modifier: Modifier = Modifier,
    clockFaceEnabled: Boolean = false,
    clockFaceStyle: ClockFaceStyle = ClockFaceStyle.EDITORIAL_STAGGERED_SERIF,
    burnInEnabled: Boolean = true,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val elementColor = remember(aodColorMode, palette.aodAccent, isNothing) {
        when {
            isNothing -> Color.White.copy(alpha = 0.86f)
            aodColorMode == LockscreenAodColorMode.ALBUM_COLORED -> palette.aodAccent
            else -> Color.White.copy(alpha = 0.85f)
        }
    }
    val secondaryElementColor = remember(elementColor) {
        elementColor.copy(alpha = (elementColor.alpha * 0.72f).coerceAtMost(0.70f))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onWakeFromAod,
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Auto }
                .burnInProtection(enabled = burnInEnabled)
                .displayCutoutPadding()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 28.dp)
        ) {
            // Match the 38.dp AOD trigger band height in LockscreenPlayer so the clock
            // stays at the exact same Y position during smooth Lockscreen <-> AOD transitions.
            Spacer(Modifier.height(38.dp))

            // 1. Selected Lock Screen Clock
            LockscreenClock(
                clockStyle = clockStyle,
                palette = palette,
                iosLiquidGlass = iosLiquidGlass,
                iosHeightScale = iosHeightScale,
                iosWidthScale = iosWidthScale,
                iosSpacingSp = iosSpacingSp,
                iosScale = iosScale,
                iosNumberWidth = iosNumberWidth,
                customFontFamily = customFontFamily,
                customFontStyle = customFontStyle,
                customScale = customScale,
                customHeightScale = customHeightScale,
                customWidthScale = customWidthScale,
                customLetterSpacingSp = customLetterSpacingSp,
                customNumberWidth = customNumberWidth,
                customSelectedFontId = customSelectedFontId,
                importedFonts = importedFonts,
                customColorMode = customColorMode,
                customAccentColor = customAccentColor,
                customAlignment = customAlignment,
                customVerticalOffsetDp = customVerticalOffsetDp.coerceAtLeast(0f),
                customShowDate = customShowDate,
                customShowSeconds = false,
                colorOverride = if (clockFaceEnabled && aodColorMode == LockscreenAodColorMode.ALBUM_COLORED) {
                    null
                } else {
                    elementColor
                },
                isAodMode = true,
                clockFaceEnabled = clockFaceEnabled,
                clockFaceStyle = clockFaceStyle,
                applyAodBurnInShift = false,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.weight(1f))

            // 2. Song Name, 3. Artist Name, and 4. Working Player Control Buttons
            PureAmoledAodPlaybar(
                trackTitle = trackTitle,
                trackArtist = trackArtist,
                isPlaying = isPlaying,
                elementColor = elementColor,
                secondaryElementColor = secondaryElementColor,
                onPrevious = onPrevious,
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNext,
            )

            Spacer(Modifier.height(44.dp))
        }
    }
}

/**
 * Shared Pure AMOLED Black AOD track info + circular-bordered transport playbar.
 * Keeps live [PureAmoledAodOverlay] untouched while allowing scaled rendering in compact previews.
 */
@Composable
internal fun PureAmoledAodPlaybar(
    trackTitle: String,
    trackArtist: String,
    isPlaying: Boolean,
    elementColor: Color,
    secondaryElementColor: Color,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val titleSize = if (compact) 15.sp else 20.sp
    val artistSize = if (compact) 12.sp else 14.sp
    val controlsSpacer = if (compact) 12.dp else 28.dp
    val buttonSpacing = if (compact) 18.dp else 28.dp
    val sideButtonSize = if (compact) 38.dp else 56.dp
    val sideIconSize = if (compact) 18.dp else 26.dp
    val sideBorderWidth = if (compact) 1.dp else 1.25.dp
    val centerButtonSize = if (compact) 46.dp else 68.dp
    val centerIconSize = if (compact) 22.dp else 30.dp
    val centerBorderWidth = if (compact) 1.5.dp else 1.75.dp

    val isNothing = MaterialTheme.isNothingTheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = trackTitle,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
                fontWeight = FontWeight.SemiBold,
                fontSize = titleSize,
            ),
            color = elementColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000, velocity = 30.dp),
        )
        if (trackArtist.isNotEmpty()) {
            Spacer(Modifier.height(if (compact) 2.dp else 4.dp))
            Text(
                text = trackArtist,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = if (isNothing) NothingFonts.Sans else null,
                    fontSize = artistSize,
                ),
                color = secondaryElementColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000, velocity = 30.dp),
            )
        }

        Spacer(Modifier.height(controlsSpacer))

        Row(
            horizontalArrangement = Arrangement.spacedBy(buttonSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPrevious,
                modifier = Modifier
                    .size(sideButtonSize)
                    .clip(CircleShape)
                    .border(sideBorderWidth, elementColor.copy(alpha = 0.45f), CircleShape)
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_previous),
                    contentDescription = "Previous",
                    tint = elementColor,
                    modifier = Modifier.size(sideIconSize)
                )
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(centerButtonSize)
                    .clip(CircleShape)
                    .border(
                        width = if (isNothing && isPlaying) 2.dp else centerBorderWidth,
                        color = if (isNothing && isPlaying) NothingRed else elementColor.copy(alpha = 0.78f),
                        shape = CircleShape,
                    )
            ) {
                Icon(
                    painter = painterResource(
                        if (isPlaying) R.drawable.pause else R.drawable.play
                    ),
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = elementColor,
                    modifier = Modifier.size(centerIconSize)
                )
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier
                    .size(sideButtonSize)
                    .clip(CircleShape)
                    .border(sideBorderWidth, elementColor.copy(alpha = 0.45f), CircleShape)
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_next),
                    contentDescription = "Next",
                    tint = elementColor,
                    modifier = Modifier.size(sideIconSize)
                )
            }
        }
    }
}

/**
 * Low-power pure-black sleep surface shown once AOD exceeds its idle timeout.
 * Suppresses all AOD drawing and animations until a user touch or wake event arrives.
 */
@Composable
fun AodSleepOverlay(
    onWakeFromSleep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onWakeFromSleep,
            )
    )
}

/**
 * Pure-black touch-blocking overlay shown while Pocket Mode detects the proximity sensor covered.
 * Consumes all pointer events to prevent accidental pocket taps while saving AMOLED power.
 */
@Composable
fun PocketModeBlankOverlay(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    }
                }
            }
    )
}

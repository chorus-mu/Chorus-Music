package pushkar.chorus.music.ui.screens.lockscreen

import android.os.Build
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import pushkar.chorus.music.constants.ClockFaceStyle
import pushkar.chorus.music.constants.LockscreenClockAlignment
import pushkar.chorus.music.constants.LockscreenClockColorMode
import pushkar.chorus.music.constants.LockscreenClockFontFamily
import pushkar.chorus.music.constants.LockscreenClockFontStyle
import pushkar.chorus.music.constants.LockscreenClockStyle
import pushkar.chorus.music.ui.player.LocalDefaultChrome
import pushkar.chorus.music.ui.player.additiveChrome
import pushkar.chorus.music.ui.theme.isNothingTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val NothingAccentRed = Color(0xFFD71921)

@Composable
fun LockscreenClock(
    clockStyle: LockscreenClockStyle,
    palette: LockscreenArtworkPalette,
    modifier: Modifier = Modifier,
    iosLiquidGlass: Boolean = true,
    iosHeightScale: Float = 1.60f,
    iosWidthScale: Float = 1.50f,
    iosSpacingSp: Float = -6.0f,
    iosScale: Float = 1.0f,
    iosNumberWidth: Float = 1.45f,
    customFontFamily: LockscreenClockFontFamily = LockscreenClockFontFamily.SYSTEM,
    customFontStyle: LockscreenClockFontStyle = LockscreenClockFontStyle.BOLD,
    customScale: Float = 1.0f,
    customHeightScale: Float = 1.0f,
    customWidthScale: Float = 1.0f,
    customLetterSpacingSp: Float = 0f,
    customNumberWidth: Float = 1.0f,
    customSelectedFontId: String = "",
    importedFonts: List<ImportedLockscreenFont> = emptyList(),
    customColorMode: LockscreenClockColorMode = LockscreenClockColorMode.ALBUM_ART_DYNAMIC,
    customAccentColor: Color = Color.White,
    customAlignment: LockscreenClockAlignment = LockscreenClockAlignment.CENTER,
    customVerticalOffsetDp: Float = 0f,
    customShowDate: Boolean = true,
    customShowSeconds: Boolean = false,
    colorOverride: Color? = null,
    isAodMode: Boolean = false,
    previewScaleFactor: Float = 1.0f,
    clockFaceEnabled: Boolean = false,
    clockFaceStyle: ClockFaceStyle = ClockFaceStyle.EDITORIAL_STAGGERED_SERIF,
    applyAodBurnInShift: Boolean = false,
    clockFaceOptionalLabel: String? = null,
    aodTransitionProgress: Float = if (isAodMode) 1f else 0f,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isNothing = MaterialTheme.isNothingTheme
    val effectiveAlignment = if (previewScaleFactor < 0.45f) LockscreenClockAlignment.CENTER else customAlignment
    if (clockFaceEnabled && !isNothing) {
        ChorusClockFaceRenderer(
            style = clockFaceStyle,
            palette = palette,
            colorMode = customColorMode,
            customAccentColor = customAccentColor,
            colorOverride = colorOverride,
            isAodMode = isAodMode,
            applyBurnInShift = applyAodBurnInShift,
            previewScaleFactor = previewScaleFactor,
            heightScale = customHeightScale,
            widthScale = customWidthScale,
            letterSpacingSp = customLetterSpacingSp,
            numberWidth = customNumberWidth,
            optionalLabel = clockFaceOptionalLabel,
            alignment = effectiveAlignment,
            aodTransitionProgress = aodTransitionProgress,
            modifier = modifier,
        )
        return
    }
    val is24Hour = DateFormat.is24HourFormat(context)
    val effectiveClockStyle = if (isNothing) LockscreenClockStyle.NOTHING_OS else clockStyle
    val effectiveShowSeconds = !isAodMode && effectiveClockStyle == LockscreenClockStyle.CUSTOM && customShowSeconds

    val currentTimeMillis by produceState(initialValue = System.currentTimeMillis(), effectiveShowSeconds) {
        while (isActive) {
            value = System.currentTimeMillis()
            delay(if (effectiveShowSeconds) 1000L else 15_000L)
        }
    }

    val hourFormat = remember(is24Hour) {
        SimpleDateFormat(if (is24Hour) "HH" else "h", Locale.getDefault())
    }
    val minuteFormat = remember {
        SimpleDateFormat("mm", Locale.getDefault())
    }
    val secondFormat = remember {
        SimpleDateFormat("ss", Locale.getDefault())
    }
    val dateFormat = remember {
        SimpleDateFormat("EEEE, MMM d", Locale.getDefault())
    }

    val dateObj = remember(currentTimeMillis) { Date(currentTimeMillis) }
    val hours = remember(dateObj, hourFormat) { hourFormat.format(dateObj) }
    val minutes = remember(dateObj, minuteFormat) { minuteFormat.format(dateObj) }
    val seconds = remember(dateObj, secondFormat, effectiveShowSeconds) {
        if (effectiveShowSeconds) secondFormat.format(dateObj) else null
    }
    val fullTime = remember(hours, minutes, seconds) {
        if (seconds != null) "$hours:$minutes:$seconds" else "$hours:$minutes"
    }
    val dateText = remember(dateObj, dateFormat) { dateFormat.format(dateObj) }

    val resolvedColor = colorOverride ?: when {
        effectiveClockStyle == LockscreenClockStyle.CUSTOM && customColorMode == LockscreenClockColorMode.CUSTOM -> customAccentColor
        isNothing -> Color.White
        effectiveClockStyle == LockscreenClockStyle.IOS -> Color.White
        effectiveClockStyle == LockscreenClockStyle.ONE_UI -> palette.lightVibrant.copy(alpha = 0.96f)
        effectiveClockStyle == LockscreenClockStyle.NOTHING_OS -> Color.White
        effectiveClockStyle == LockscreenClockStyle.PIXEL -> palette.lightVibrant
        effectiveClockStyle == LockscreenClockStyle.CUSTOM -> when (customColorMode) {
            LockscreenClockColorMode.ALBUM_ART_DYNAMIC -> palette.lightVibrant
            LockscreenClockColorMode.WHITE -> Color.White
            LockscreenClockColorMode.CUSTOM -> customAccentColor
        }
        else -> Color.White
    }

    val columnAlignment = when (effectiveAlignment) {
        LockscreenClockAlignment.START -> Alignment.Start
        LockscreenClockAlignment.CENTER -> Alignment.CenterHorizontally
        LockscreenClockAlignment.END -> Alignment.End
    }

    val pivotX = when (effectiveAlignment) {
        LockscreenClockAlignment.START -> 0f
        LockscreenClockAlignment.CENTER -> 0.5f
        LockscreenClockAlignment.END -> 1f
    }

    val textAlign = when (columnAlignment) {
        Alignment.Start -> TextAlign.Start
        Alignment.End -> TextAlign.End
        else -> TextAlign.Center
    }

    val verticalOffsetPx = remember(customVerticalOffsetDp, clockStyle, previewScaleFactor, density) {
        if (effectiveClockStyle == LockscreenClockStyle.CUSTOM) {
            with(density) { (customVerticalOffsetDp * previewScaleFactor).dp.toPx().roundToInt() }
        } else {
            0
        }
    }

    val depthShadow = if (isAodMode) {
        null
    } else {
        Shadow(
            color = Color.Black.copy(alpha = 0.32f),
            offset = Offset(0f, 2f * previewScaleFactor),
            blurRadius = 14f * previewScaleFactor,
        )
    }
    val dateColor = if (isAodMode) {
        resolvedColor.copy(alpha = 0.72f)
    } else {
        androidx.compose.ui.graphics.lerp(resolvedColor, Color.White, 0.22f).copy(alpha = 0.90f)
    }

    Column(
        horizontalAlignment = columnAlignment,
        modifier = modifier
            .fillMaxWidth()
            .offset { IntOffset(0, verticalOffsetPx) }
            .additiveChrome(LocalDefaultChrome.current && !isAodMode),
    ) {
        when (effectiveClockStyle) {
            LockscreenClockStyle.IOS -> {
                val iosFont = remember {
                    LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT)
                }
                val clampedIosScale = iosScale.coerceIn(0.7f, 1.4f)
                val clampedIosHeight = iosHeightScale.coerceIn(0.7f, 1.6f)
                val clampedIosWidth = iosWidthScale.coerceIn(0.7f, 1.25f)
                val clampedIosSpacing = iosSpacingSp.coerceIn(-6f, 8f)
                val clampedIosNumWidth = iosNumberWidth.coerceIn(0.65f, 1.45f)

                Text(
                    text = dateText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = iosFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (16f * previewScaleFactor).sp,
                        letterSpacing = (0.2f + clampedIosSpacing * 0.1f).coerceIn(-0.4f, 1.6f).sp,
                        shadow = depthShadow,
                    ),
                    color = dateColor,
                    textAlign = textAlign,
                )
                Spacer(
                    Modifier.height(
                        ((2f + (clampedIosHeight - 1f).coerceAtLeast(0f) * 14f) * previewScaleFactor).dp
                    )
                )

                val iosFontSize = (76f * clampedIosScale * previewScaleFactor).sp
                val iosNumeralStyle = MaterialTheme.typography.displayLarge.copy(
                    fontFamily = iosFont,
                    fontWeight = mappedNumeralWeight(FontWeight.Bold, clampedIosNumWidth),
                    fontSize = iosFontSize,
                    lineHeight = iosFontSize * 1.18f,
                    letterSpacing = (clampedIosSpacing * previewScaleFactor).sp,
                )

                if (iosLiquidGlass && !isAodMode) {
                    IosLiquidGlassClockText(
                        text = fullTime,
                        baseStyle = iosNumeralStyle,
                        palette = palette,
                        textAlign = textAlign,
                        previewScaleFactor = previewScaleFactor,
                        scaleXFactor = clampedIosWidth,
                        scaleYFactor = clampedIosHeight,
                        numberWidthFactor = clampedIosNumWidth,
                        pivotX = pivotX,
                    )
                } else {
                    ClockNumeralText(
                        text = fullTime,
                        style = iosNumeralStyle.copy(shadow = depthShadow),
                        color = resolvedColor,
                        textAlign = textAlign,
                        numberWidthFactor = clampedIosNumWidth,
                        previewScaleFactor = previewScaleFactor,
                        modifier = Modifier.graphicsLayer {
                            scaleX = clampedIosWidth
                            scaleY = clampedIosHeight
                            transformOrigin = TransformOrigin(pivotX, 0.5f)
                        },
                    )
                }
            }

            LockscreenClockStyle.ONE_UI -> {
                val oneUiFont = remember {
                    LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OSWALD)
                }
                val numW = customNumberWidth.coerceIn(0.65f, 1.45f)
                val timeAnnotated = remember(hours, minutes, resolvedColor, numW) {
                    buildAnnotatedString {
                        append(
                            buildNumeralAnnotatedString(
                                raw = hours,
                                numberWidth = numW,
                                baseWeight = FontWeight.Bold,
                                primaryColor = resolvedColor,
                                secondaryColor = resolvedColor,
                            )
                        )
                        withStyle(
                            SpanStyle(
                                fontWeight = mappedNumeralWeight(FontWeight.Light, numW),
                                color = resolvedColor.copy(alpha = 0.82f),
                            )
                        ) {
                            append(":")
                        }
                        append(
                            buildNumeralAnnotatedString(
                                raw = minutes,
                                numberWidth = numW,
                                baseWeight = FontWeight.Light,
                                primaryColor = resolvedColor.copy(alpha = 0.82f),
                                secondaryColor = resolvedColor.copy(alpha = 0.82f),
                            )
                        )
                    }
                }
                Text(
                    text = timeAnnotated,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = oneUiFont,
                        fontSize = (66f * previewScaleFactor).sp,
                        lineHeight = (68f * previewScaleFactor).sp,
                        letterSpacing = ((0.5f + customLetterSpacingSp) * previewScaleFactor).sp,
                        shadow = depthShadow,
                    ),
                    textAlign = textAlign,
                    modifier = Modifier.graphicsLayer {
                        scaleX = (0.88f * customWidthScale).coerceIn(0.6f, 1.25f)
                        scaleY = (1.18f * customHeightScale).coerceIn(0.75f, 1.75f)
                        transformOrigin = TransformOrigin(pivotX, 0.5f)
                    }
                )
                Spacer(Modifier.height(((6f + (customHeightScale - 1f).coerceAtLeast(0f) * 14f) * previewScaleFactor).dp))
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = (14f * previewScaleFactor).sp,
                        letterSpacing = 0.3.sp,
                        shadow = depthShadow,
                    ),
                    color = dateColor,
                    textAlign = textAlign,
                )
            }

            LockscreenClockStyle.NOTHING_OS -> {
                val nothingDotFont = remember {
                    LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.DOTGOTHIC16)
                }
                val numW = customNumberWidth.coerceIn(0.65f, 1.45f)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((6f * previewScaleFactor).dp)
                ) {
                    if (!isAodMode) {
                        Box(
                            modifier = Modifier
                                .size((6f * previewScaleFactor).dp)
                                .clip(CircleShape)
                                .background(NothingAccentRed)
                        )
                    }
                    Text(
                        text = dateText.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            fontSize = (11.5f * previewScaleFactor).sp,
                            letterSpacing = (2.2f * previewScaleFactor).sp,
                            shadow = depthShadow,
                        ),
                        color = dateColor,
                        textAlign = textAlign,
                    )
                }
                Spacer(Modifier.height((4f * previewScaleFactor).dp))
                ClockNumeralText(
                    text = fullTime,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = nothingDotFont,
                        fontWeight = mappedNumeralWeight(FontWeight.Normal, numW),
                        fontSize = (62f * previewScaleFactor).sp,
                        lineHeight = (64f * previewScaleFactor).sp,
                        letterSpacing = ((4.0f + customLetterSpacingSp) * previewScaleFactor).sp,
                        shadow = depthShadow,
                    ),
                    color = resolvedColor,
                    textAlign = textAlign,
                    numberWidthFactor = numW,
                    previewScaleFactor = previewScaleFactor,
                    modifier = Modifier.graphicsLayer {
                        scaleX = customWidthScale.coerceIn(0.7f, 1.25f)
                        scaleY = customHeightScale.coerceIn(0.7f, 1.6f)
                        transformOrigin = TransformOrigin(pivotX, 0.5f)
                    },
                )
            }

            LockscreenClockStyle.PIXEL -> {
                val pixelFont = remember {
                    LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.SPACE_GROTESK)
                }
                val numW = customNumberWidth.coerceIn(0.65f, 1.45f)
                val pixelTime = remember(hours, minutes) {
                    "${hours.padStart(2, '0')}\n${minutes.padStart(2, '0')}"
                }
                ClockNumeralText(
                    text = pixelTime,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = pixelFont,
                        fontWeight = mappedNumeralWeight(FontWeight.Bold, numW),
                        fontSize = (72f * previewScaleFactor).sp,
                        lineHeight = (66f * previewScaleFactor).sp,
                        letterSpacing = ((-1.8f + customLetterSpacingSp) * previewScaleFactor).sp,
                        shadow = depthShadow,
                    ),
                    color = resolvedColor,
                    textAlign = textAlign,
                    numberWidthFactor = numW,
                    previewScaleFactor = previewScaleFactor,
                    modifier = Modifier.graphicsLayer {
                        scaleX = customWidthScale.coerceIn(0.7f, 1.25f)
                        scaleY = customHeightScale.coerceIn(0.7f, 1.6f)
                        transformOrigin = TransformOrigin(pivotX, 0.5f)
                    },
                )
                Spacer(Modifier.height(((6f + (customHeightScale - 1f).coerceAtLeast(0f) * 18f) * previewScaleFactor).dp))
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = pixelFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = (15f * previewScaleFactor).sp,
                        shadow = depthShadow,
                    ),
                    color = dateColor,
                    textAlign = textAlign,
                )
            }

            LockscreenClockStyle.CUSTOM -> {
                val baseWeight = when (customFontStyle) {
                    LockscreenClockFontStyle.THIN -> FontWeight.Thin
                    LockscreenClockFontStyle.REGULAR -> FontWeight.Normal
                    LockscreenClockFontStyle.BOLD -> FontWeight.Bold
                    LockscreenClockFontStyle.CONDENSED -> FontWeight.SemiBold
                    LockscreenClockFontStyle.DOTTED -> FontWeight.Normal
                }
                val numW = customNumberWidth.coerceIn(0.65f, 1.45f)
                val fontWeight = mappedNumeralWeight(baseWeight, numW)
                val resolvedFamily = remember(customFontFamily, customFontStyle, customSelectedFontId, importedFonts) {
                    LockscreenCustomFontStore.resolveClockFontFamily(
                        bundledFamily = customFontFamily,
                        selectedCustomFontId = customSelectedFontId,
                        importedFonts = importedFonts,
                        customFontStyle = customFontStyle,
                    )
                }
                val isCustomImportedSelected = customSelectedFontId.isNotBlank() &&
                    importedFonts.any { it.id == customSelectedFontId }
                val isDottedFamily = !isCustomImportedSelected && (
                    customFontFamily == LockscreenClockFontFamily.DOTGOTHIC16 ||
                        customFontFamily == LockscreenClockFontFamily.CODYSTAR ||
                        (customFontFamily == LockscreenClockFontFamily.SYSTEM && customFontStyle == LockscreenClockFontStyle.DOTTED)
                    )

                val baseFontSize = if (isDottedFamily) 54f else 62f
                val scaledFontSize = (baseFontSize * customScale.coerceIn(0.7f, 1.4f) * previewScaleFactor).sp
                val baseTracking = if (isDottedFamily) 2.2f else 0f
                val effectiveLetterSpacing = ((baseTracking + customLetterSpacingSp) * previewScaleFactor).sp
                val dateLetterSpacing = ((customLetterSpacingSp * 0.35f) * previewScaleFactor).sp

                ClockNumeralText(
                    text = fullTime,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = resolvedFamily,
                        fontWeight = fontWeight,
                        fontSize = scaledFontSize,
                        lineHeight = scaledFontSize * 1.02f,
                        letterSpacing = effectiveLetterSpacing,
                        shadow = depthShadow,
                    ),
                    color = resolvedColor,
                    textAlign = textAlign,
                    numberWidthFactor = numW,
                    previewScaleFactor = previewScaleFactor,
                    modifier = Modifier.graphicsLayer {
                        scaleX = customWidthScale.coerceIn(0.7f, 1.25f)
                        scaleY = customHeightScale.coerceIn(0.7f, 1.6f)
                        transformOrigin = TransformOrigin(pivotX, 0.5f)
                    }
                )

                if (customShowDate) {
                    Spacer(Modifier.height(((4f + (customHeightScale - 1f).coerceAtLeast(0f) * 14f) * previewScaleFactor).dp))
                    Text(
                        text = if (isDottedFamily) {
                            dateText.uppercase(Locale.getDefault())
                        } else {
                            dateText
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = if (customFontFamily == LockscreenClockFontFamily.SYSTEM && isDottedFamily) {
                                FontFamily.Monospace
                            } else {
                                resolvedFamily
                            },
                            fontWeight = FontWeight.Medium,
                            fontSize = (14f * previewScaleFactor).sp,
                            letterSpacing = dateLetterSpacing,
                            shadow = depthShadow,
                        ),
                        color = dateColor,
                        textAlign = textAlign,
                    )
                }
            }
        }
    }
}

private fun mappedNumeralWeight(baseWeight: FontWeight, numberWidthFactor: Float): FontWeight {
    val delta = ((numberWidthFactor - 1.0f) * 320f).roundToInt()
    val w = (baseWeight.weight + delta).coerceIn(100, 900)
    return FontWeight(w)
}

private fun buildNumeralAnnotatedString(
    raw: String,
    numberWidth: Float,
    baseWeight: FontWeight,
    primaryColor: Color,
    secondaryColor: Color,
): AnnotatedString {
    val clamped = numberWidth.coerceIn(0.65f, 1.45f)
    val effectiveWeight = mappedNumeralWeight(baseWeight, clamped)
    return buildAnnotatedString {
        raw.forEach { ch ->
            if (ch.isDigit()) {
                withStyle(
                    SpanStyle(
                        color = primaryColor,
                        fontWeight = effectiveWeight,
                        textGeometricTransform = if (kotlin.math.abs(clamped - 1.0f) > 0.02f) {
                            TextGeometricTransform(scaleX = clamped)
                        } else {
                            null
                        },
                    )
                ) {
                    append(ch)
                }
            } else {
                withStyle(
                    SpanStyle(
                        color = secondaryColor,
                        fontWeight = baseWeight,
                    )
                ) {
                    append(ch)
                }
            }
        }
    }
}

@Composable
private fun ClockNumeralText(
    text: String,
    style: TextStyle,
    color: Color,
    textAlign: TextAlign,
    numberWidthFactor: Float,
    previewScaleFactor: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val clamped = numberWidthFactor.coerceIn(0.65f, 1.45f)
    val baseWeight = style.fontWeight ?: FontWeight.Bold
    val annotated = remember(text, clamped, baseWeight, color) {
        buildNumeralAnnotatedString(
            raw = text,
            numberWidth = clamped,
            baseWeight = baseWeight,
            primaryColor = color,
            secondaryColor = color,
        )
    }

    if (clamped > 1.05f) {
        val extraStrokePx = remember(clamped, previewScaleFactor, density) {
            with(density) { (((clamped - 1.0f) * 7.5f) * previewScaleFactor).dp.toPx() }
        }
        Box(contentAlignment = Alignment.Center, modifier = modifier) {
            Text(
                text = annotated,
                style = style.copy(shadow = null, drawStyle = Stroke(width = extraStrokePx, join = StrokeJoin.Round)),
                textAlign = textAlign,
            )
            Text(
                text = annotated,
                style = style,
                textAlign = textAlign,
            )
        }
    } else {
        Text(
            text = annotated,
            style = style,
            textAlign = textAlign,
            modifier = modifier,
        )
    }
}

/**
 * Optical Liquid Glass numeral renderer for iOS Lock Screen clock.
 * On Android 13+ (API 33+), uses [iosLiquidGlassClock] (AGSL RuntimeShader) to refract the
 * album artwork backdrop, add RGB edge dispersion, and render directional specular highlights.
 * Below API 33, gracefully falls back to translucent Compose gradients + stroke rim lighting.
 */
@Composable
private fun IosLiquidGlassClockText(
    text: String,
    baseStyle: TextStyle,
    palette: LockscreenArtworkPalette,
    textAlign: TextAlign,
    previewScaleFactor: Float,
    scaleXFactor: Float,
    scaleYFactor: Float,
    numberWidthFactor: Float,
    pivotX: Float = 0.5f,
) {
    val clampedIntensity = 0.25f
    val clampedNumWidth = numberWidthFactor.coerceIn(0.65f, 1.45f)
    val density = LocalDensity.current
    val annotatedGlassText = remember(text, clampedNumWidth, baseStyle.fontWeight) {
        buildNumeralAnnotatedString(
            raw = text,
            numberWidth = clampedNumWidth,
            baseWeight = baseStyle.fontWeight ?: FontWeight.Bold,
            primaryColor = Color.White,
            secondaryColor = Color.White,
        )
    }
    val annotatedShadowText = remember(text, clampedNumWidth, baseStyle.fontWeight) {
        buildNumeralAnnotatedString(
            raw = text,
            numberWidth = clampedNumWidth,
            baseWeight = baseStyle.fontWeight ?: FontWeight.Bold,
            primaryColor = Color.Black.copy(alpha = 0.02f),
            secondaryColor = Color.Black.copy(alpha = 0.02f),
        )
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val extraStrokePx = remember(clampedNumWidth, previewScaleFactor, density) {
            if (clampedNumWidth > 1.05f) {
                with(density) { (((clampedNumWidth - 1.0f) * 7.5f) * previewScaleFactor).dp.toPx() }
            } else {
                0f
            }
        }
        val bleedHorizontalDp = remember(extraStrokePx, previewScaleFactor, density) {
            with(density) { (extraStrokePx * 1.25f).toDp() } + (36f * previewScaleFactor).dp
        }
        val bleedVerticalDp = remember(extraStrokePx, previewScaleFactor, density) {
            with(density) { (extraStrokePx * 1.25f).toDp() } + (28f * previewScaleFactor).dp
        }
        val effectiveScales = remember(scaleXFactor, scaleYFactor) {
            floatArrayOf(scaleXFactor, scaleYFactor)
        }
        val glassAlignment = when (textAlign) {
            TextAlign.Start -> Alignment.CenterStart
            TextAlign.End -> Alignment.CenterEnd
            else -> Alignment.Center
        }
        Box(contentAlignment = glassAlignment) {
            // Soft drop shadow rendered behind the shader layer so translucent glass interior stays clear
            Text(
                text = annotatedShadowText,
                style = baseStyle.copy(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.24f + 0.12f * clampedIntensity),
                        offset = Offset(0f, 3f * previewScaleFactor),
                        blurRadius = (18f * previewScaleFactor),
                    )
                ),
                textAlign = textAlign,
                softWrap = false,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    clip = false
                    scaleX = effectiveScales[0]
                    scaleY = effectiveScales[1]
                    transformOrigin = TransformOrigin(pivotX, 0.5f)
                },
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val bleedXPx = bleedHorizontalDp.roundToPx()
                        val bleedYPx = bleedVerticalDp.roundToPx()
                        val placeable = measurable.measure(
                            Constraints(
                                minWidth = 0,
                                maxWidth = Constraints.Infinity,
                                minHeight = 0,
                                maxHeight = Constraints.Infinity,
                            )
                        )
                        val rawTextW = (placeable.width - bleedXPx * 2).coerceAtLeast(1)
                        val rawTextH = (placeable.height - bleedYPx * 2).coerceAtLeast(1)
                        val targetScaledW = rawTextW * scaleXFactor
                        val fitRatio = if (constraints.hasBoundedWidth && targetScaledW > constraints.maxWidth) {
                            (constraints.maxWidth.toFloat() / targetScaledW).coerceIn(0.4f, 1f)
                        } else {
                            1f
                        }
                        val effScaleX = (scaleXFactor * fitRatio).coerceIn(0.55f, 1.25f)
                        val effScaleY = (scaleYFactor * fitRatio).coerceIn(0.55f, 1.6f)
                        effectiveScales[0] = effScaleX
                        effectiveScales[1] = effScaleY

                        val reportedW = (rawTextW * effScaleX)
                            .roundToInt()
                            .coerceIn(constraints.minWidth, constraints.maxWidth)
                        val reportedH = (rawTextH * effScaleY)
                            .roundToInt()
                            .coerceIn(constraints.minHeight, constraints.maxHeight)
                        layout(reportedW, reportedH) {
                            placeable.placeRelative(
                                (reportedW - placeable.width) / 2,
                                (reportedH - placeable.height) / 2,
                            )
                        }
                    }
                    .iosLiquidGlassClock(
                        enabled = true,
                        isAodMode = false,
                        intensity = clampedIntensity,
                        scaleXFactor = scaleXFactor,
                        scaleYFactor = scaleYFactor,
                        palette = palette,
                        scaleXProvider = { effectiveScales[0] },
                        scaleYProvider = { effectiveScales[1] },
                    )
                    .padding(horizontal = bleedHorizontalDp, vertical = bleedVerticalDp),
            ) {
                if (extraStrokePx > 0.5f) {
                    Text(
                        text = annotatedGlassText,
                        style = baseStyle.copy(
                            drawStyle = Stroke(width = extraStrokePx, join = StrokeJoin.Round)
                        ),
                        textAlign = textAlign,
                        softWrap = false,
                        maxLines = 1,
                    )
                }
                Text(
                    text = annotatedGlassText,
                    style = baseStyle,
                    textAlign = textAlign,
                    softWrap = false,
                    maxLines = 1,
                )
            }
        }
        return
    }

    val strokeWidthPx = remember(previewScaleFactor, density) {
        with(density) { (1.5f * previewScaleFactor).dp.toPx() }
    }
    val glassFillBrush = remember(palette.lightVibrant, palette.vibrant, clampedIntensity) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.72f + 0.14f * clampedIntensity),
                palette.lightVibrant.copy(alpha = 0.34f + 0.22f * clampedIntensity),
                Color.White.copy(alpha = 0.24f + 0.12f * clampedIntensity),
            )
        )
    }
    val specularRimBrush = remember(clampedIntensity) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.76f + 0.20f * clampedIntensity),
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.45f + 0.18f * clampedIntensity),
            )
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.graphicsLayer {
            scaleX = scaleXFactor
            scaleY = scaleYFactor
            transformOrigin = TransformOrigin(pivotX, 0.5f)
        },
    ) {
        // 1. Soft refractive depth shadow behind numerals
        Text(
            text = text,
            style = baseStyle.copy(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.42f),
                    offset = Offset(0f, 5f * previewScaleFactor),
                    blurRadius = 16f * previewScaleFactor,
                )
            ),
            color = Color.Black.copy(alpha = 0.16f),
            textAlign = textAlign,
        )

        // 2. Frosted translucent fill
        Text(
            text = text,
            style = baseStyle.copy(brush = glassFillBrush),
            textAlign = textAlign,
        )

        // 3. Top/edge specular highlight rim
        Text(
            text = text,
            style = baseStyle.copy(
                brush = specularRimBrush,
                drawStyle = Stroke(
                    width = strokeWidthPx,
                    join = StrokeJoin.Round,
                ),
            ),
            textAlign = textAlign,
        )
    }
}

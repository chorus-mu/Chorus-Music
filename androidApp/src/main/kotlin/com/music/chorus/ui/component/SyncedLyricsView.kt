@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.component

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import pushkar.chorus.music.di.LyricsHelperEntryPoint
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.constants.BeatTrackerModelEnabledKey
import pushkar.chorus.music.constants.FullScreenLyricsKey
import pushkar.chorus.music.constants.LyricsClickKey
import pushkar.chorus.music.constants.LyricsConvertedSyllableKey
import pushkar.chorus.music.constants.LyricsConvertedSyncedKey
import pushkar.chorus.music.constants.LyricsRomanizeAsMainKey
import pushkar.chorus.music.constants.LyricsRomanizeBelarusianKey
import pushkar.chorus.music.constants.LyricsRomanizeBulgarianKey
import pushkar.chorus.music.constants.LyricsRomanizeChineseKey
import pushkar.chorus.music.constants.LyricsRomanizeEnabledKey
import pushkar.chorus.music.constants.LyricsRomanizeHindiKey
import pushkar.chorus.music.constants.LyricsRomanizeJapaneseKey
import pushkar.chorus.music.constants.LyricsRomanizeKoreanKey
import pushkar.chorus.music.constants.LyricsRomanizeKyrgyzKey
import pushkar.chorus.music.constants.LyricsRomanizeMacedonianKey
import pushkar.chorus.music.constants.LyricsRomanizePunjabiKey
import pushkar.chorus.music.constants.LyricsRomanizeRussianKey
import pushkar.chorus.music.constants.LyricsRomanizeSerbianKey
import pushkar.chorus.music.constants.LyricsRomanizeUkrainianKey
import pushkar.chorus.music.constants.LyricsScrollKey
import pushkar.chorus.music.constants.LyricsStandardBlurKey
import pushkar.chorus.music.constants.NeuralForcedAlignmentKey
import pushkar.chorus.music.constants.MmsForcedAlignmentEnabledKey
import pushkar.chorus.music.constants.VocalSeparationModelEnabledKey
import pushkar.chorus.music.ml.BeatTrackerEngine
import pushkar.chorus.music.ml.VocalSeparationEngine
import pushkar.chorus.music.lyrics.LyricsUtils
import pushkar.chorus.music.lyrics.synced.MmsForcedAligner
import pushkar.chorus.music.lyrics.synced.NeuralVocalAligner
import pushkar.chorus.music.lyrics.synced.CharGrowth
import pushkar.chorus.music.lyrics.synced.EnhancedLrc
import pushkar.chorus.music.lyrics.synced.GrowingWord
import pushkar.chorus.music.lyrics.synced.LrcLib
import pushkar.chorus.music.lyrics.synced.LrcToTtmlConverter
import pushkar.chorus.music.lyrics.synced.PlainTextToTtmlConverter
import pushkar.chorus.music.lyrics.synced.LyricAlignment
import pushkar.chorus.music.lyrics.synced.LyricLine
import pushkar.chorus.music.lyrics.synced.LyricWord
import pushkar.chorus.music.lyrics.synced.withBackgroundVocals
import pushkar.chorus.music.lyrics.synced.withInstrumentalGaps
import pushkar.chorus.music.playback.audio.VocalEnergyMonitor
import pushkar.chorus.music.ui.player.LocalBackdropLuminance
import pushkar.chorus.music.ui.player.LocalDefaultChrome
import pushkar.chorus.music.ui.player.adaptiveLyricChrome
import pushkar.chorus.music.ui.player.additiveChrome
import pushkar.chorus.music.ui.player.defaultChromeWhite
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.SFProDisplay
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.rememberPreference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import java.util.Locale

private const val UNSUNG_ALPHA = 0.45f
private const val GLOW_ALPHA = 0.88f
private val GLOW_RADIUS = 10.dp
private val GLOW_ROOM = 14.dp
private val WIPE_FEATHER = 18.dp
private val WORD_RISE = 3.5.dp
private const val GROW_HEADROOM = 3f
private val DUET_LANE = 44.dp

private val BACKING_FONT_SIZE = 23.sp
private val BACKING_LINE_HEIGHT = 29.sp
private const val BACKING_ALPHA = 0.72f
private const val BACKING_OPEN_MS = 420
private const val BACKING_CLOSE_MS = 620
private const val BACKING_LEAD_MS = 340L
private const val BACKING_LINGER_MS = 420L
private val BACKING_RISE = 6.dp
private const val BACKING_REST_SCALE = 0.94f
private const val BACKING_FADE_LEAD = 1.6f

private val GAP_ROW_HEIGHT = 40.dp
private val GAP_ROW_SPACING = 16.dp
private const val GAP_DOTS = 3
private val GAP_DOT_SIZE = 13.dp
private val GAP_DOT_GAP = 5.dp
private const val GAP_DOT_REST = 0.25f
private const val GAP_REST_SCALE = 0.76f

private val LINE_FALLOFF_ALPHA_PHONE = floatArrayOf(1f, 0.74f, 0.6f, 0.48f, 0.4f, 0.34f)
private val LINE_FALLOFF_BLUR = arrayOf(0.dp, 1.dp, 1.dp, 1.7.dp, 2.4.dp)
private const val BROWSING_ALPHA = 0.8f
private const val INACTIVE_SCALE = 0.98f
private const val PRESSED_SCALE = 0.96f

private const val PHASE_BEFORE = 0
private const val PHASE_MOVING = 1
private const val PHASE_AFTER = 2

private fun isRtl(text: String): Boolean {
    for (ch in text) {
        val dir = Character.getDirectionality(ch)
        if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
        ) return true
        if (dir == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return false
    }
    return false
}

private fun alignsRight(text: String, alignEnd: Boolean, laneLocked: Boolean): Boolean =
    if (laneLocked) alignEnd else isRtl(text)

private fun voiceStyle(
    base: TextStyle,
    text: String,
    alignEnd: Boolean,
    laneLocked: Boolean,
): TextStyle = base.copy(
    textAlign = if (alignsRight(text, alignEnd, laneLocked)) TextAlign.Right else TextAlign.Left,
    textDirection = if (isRtl(text)) TextDirection.Rtl else TextDirection.Ltr,
)

private fun Modifier.alphaLayerWithOutset(alpha: () -> Float, outset: Dp): Modifier = drawWithCache {
    val outsetPx = outset.toPx()
    val bounds = Rect(-outsetPx, -outsetPx, size.width + outsetPx, size.height + outsetPx)
    val paint = Paint()
    onDrawWithContent {
        paint.alpha = alpha()
        val canvas = drawContext.canvas
        canvas.saveLayer(bounds, paint)
        try {
            drawContent()
        } finally {
            canvas.restore()
        }
    }
}

private const val SCROLL_LEAD_MIN_MS = 160L
private const val SCROLL_LEAD_MAX_MS = 220L
private val LYRIC_EASING = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide
private val LYRIC_LONG_JUMP_EASING = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide
private const val LYRIC_SETTLE_MS = 820
private const val STAGGER_STEPS = 5
private const val STAGGER_FRACTION = 0.065f
private val LYRIC_RUBBER_SPRING = pushkar.chorus.music.ui.theme.ChorusMotion.LyricSpring
private const val SAME_CLOCK_NANOS = 250_000_000L
private val CONTROLS_SCROLL_SLOP = 20.dp
private val SUB_LYRIC_FONT_SIZE = 20.sp
private val SUB_LYRIC_LINE_HEIGHT = 25.sp
private val SUB_BACKING_FONT_SIZE = 16.sp
private val SUB_BACKING_LINE_HEIGHT = 21.sp
private const val SUB_LYRIC_ALPHA = 0.85f
private val SUB_LYRIC_TUCK = 6.dp
private const val SUB_LYRIC_OPEN_MS = 560
private const val SUB_LYRIC_CLOSE_MS = 420
private const val TRANSLATION_MOTION_MS = 540
private const val PARTICLES_PER_VOICE = 18

@Composable
private fun rememberPlayerControlsOnScroll(
    enabled: Boolean = true,
    onReveal: () -> Unit,
    onHide: () -> Unit,
): NestedScrollConnection {
    val controlsSlopPx = with(LocalDensity.current) { CONTROLS_SCROLL_SLOP.toPx() }
    val revealControls by rememberUpdatedState(onReveal)
    val hideControls by rememberUpdatedState(onHide)
    return remember(enabled, controlsSlopPx) {
        object : NestedScrollConnection {
            private var travel = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (enabled && source == NestedScrollSource.UserInput && available.y != 0f) {
                    if (travel != 0f && (travel > 0f) != (available.y > 0f)) travel = 0f
                    travel += available.y
                    if (travel <= -controlsSlopPx) {
                        travel = 0f
                        hideControls()
                    } else if (travel >= controlsSlopPx) {
                        travel = 0f
                        revealControls()
                    }
                }
                return Offset.Zero
            }
        }
    }
}

private class ScrollRun(
    val id: Int,
    val delta: Float,
    val durationMs: Int,
    val easing: androidx.compose.animation.core.Easing = LYRIC_EASING,
) {
    val spanMs: Float get() = durationMs * (1f + STAGGER_FRACTION * STAGGER_STEPS)
}

private fun scrollLead(lines: List<LyricLine>, positionMs: Long): Long {
    val current = lines.indexOfLast { it.timeMs <= positionMs }
    if (current < 0) return SCROLL_LEAD_MIN_MS
    val next = lines.getOrNull(current + 1) ?: return SCROLL_LEAD_MIN_MS
    val gap = next.timeMs - lines[current].endMs
    return gap.coerceIn(SCROLL_LEAD_MIN_MS, SCROLL_LEAD_MAX_MS)
}

private fun activeLyricRows(lines: List<LyricLine>, positionMs: Long): List<Int> {
    val latest = lines.indexOfLast { it.timeMs <= positionMs }
    if (latest < 0) return emptyList()
    return lines.indices.filter { index ->
        if (index == latest) return@filter true
        if (index > latest) return@filter false
        val line = lines[index]
        !line.isGap &&
            (line.hasKnownEnd || line.background?.hasKnownEnd == true) &&
            line.timeMs <= positionMs &&
            positionMs < line.endMs
    }
}

private fun parsePlainTextLyrics(raw: String): List<LyricLine> =
    PlainTextToTtmlConverter.extractSingableLines(raw).map { line ->
        LyricLine(
            timeMs = 0L,
            text = line.text,
            alignment = if (line.agent == "v2") LyricAlignment.End else LyricAlignment.Start,
        )
    }

internal fun parseChorusLyricsToSynced(raw: String): List<LyricLine> {
    val linePattern = Regex("""^\[(\d{1,3}:\d{2}[.:]\d{2,3})](.*)$""")
    val agentPattern = Regex("""\{agent:([^}]+)\}""")
    val bgPattern = Regex("""\{bg\}""")

    var firstAgent: String? = null
    data class TaggedLine(val isBg: Boolean, val alignment: LyricAlignment, val cleaned: String)

    val taggedLines = raw.lineSequence().mapNotNull { rawLine ->
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return@mapNotNull null
        val isBg = bgPattern.containsMatchIn(trimmed)
        val agentId = agentPattern.find(trimmed)?.groupValues?.getOrNull(1)
        val alignment = when {
            agentId == null -> LyricAlignment.Start
            agentId == "v2" || agentId == "2" || agentId.equals("B", ignoreCase = true) -> LyricAlignment.End
            firstAgent == null -> {
                firstAgent = agentId
                LyricAlignment.Start
            }
            agentId == firstAgent -> LyricAlignment.Start
            else -> LyricAlignment.End
        }
        val cleaned = trimmed
            .replace(bgPattern, "")
            .replace(agentPattern, "")
        if (linePattern.matches(cleaned) || !cleaned.startsWith("[")) {
            TaggedLine(isBg = isBg, alignment = alignment, cleaned = cleaned)
        } else {
            null
        }
    }.toList()

    if (taggedLines.isEmpty()) return parsePlainTextLyrics(raw)

    val hasAnyTags = taggedLines.any { it.isBg || it.alignment == LyricAlignment.End }
    if (!hasAnyTags) {
        val joined = taggedLines.joinToString("\n") { it.cleaned }
        val enhanced = EnhancedLrc.parse(joined)
        val base = if (enhanced.isNotEmpty()) enhanced else LrcLib.parseLrc(joined)
        if (base.isNotEmpty()) {
            return base.withBackgroundVocals().withInstrumentalGaps()
        }
        return parsePlainTextLyrics(raw)
    }

    val merged = ArrayList<LyricLine>(taggedLines.size)
    val mainLines = taggedLines.filter { !it.isBg }
    val mainParsed = mainLines.joinToString("\n") { it.cleaned }.let { joined ->
        val enhanced = EnhancedLrc.parse(joined)
        if (enhanced.isNotEmpty()) enhanced else LrcLib.parseLrc(joined)
    }.filter { !it.isGap }

    // Map each main parsed line back to its alignment by order/timestamp
    var mainCursor = 0
    for (tag in taggedLines) {
        if (!tag.isBg) {
            val parsed = mainParsed.getOrNull(mainCursor++) ?: continue
            merged += parsed.copy(alignment = tag.alignment)
        } else {
            val bgParsed = EnhancedLrc.parse(tag.cleaned)
                .ifEmpty { LrcLib.parseLrc(tag.cleaned) }
                .firstOrNull { !it.isGap } ?: continue
            val lastIdx = merged.lastIndex
            if (lastIdx >= 0 && merged[lastIdx].background == null) {
                merged[lastIdx] = merged[lastIdx].copy(background = bgParsed)
            } else {
                merged += bgParsed.copy(alignment = tag.alignment)
            }
        }
    }

    val withDuetOverlap = merged.mapIndexed { idx, line ->
        val next = merged.getOrNull(idx + 1)
        if (next != null && next.alignment != line.alignment && (next.timeMs - line.timeMs) in 0L..1_500L) {
            val extendedEnd = maxOf(line.endMs, next.endMs)
            line.copy(sungUntilMs = extendedEnd)
        } else {
            line
        }
    }

    if (withDuetOverlap.isNotEmpty()) {
        return withDuetOverlap.withBackgroundVocals().withInstrumentalGaps()
    }
    return parsePlainTextLyrics(raw)
}

@Composable
fun SyncedLyricsView(
    rawLyrics: String,
    positionProvider: () -> Long,
    showLyrics: Boolean,
    modifier: Modifier = Modifier,
    onRevealControls: () -> Unit = {},
    onHideControls: () -> Unit = {},
    controlsOpen: Boolean = true,
    onSetControlsOpen: ((Boolean) -> Unit)? = null,
    expectedVideoExtraMs: Long = 0L,
    showActionButtons: Boolean = true,
    showFullscreenButton: Boolean = true,
    allowSeekOnTap: Boolean = true,
    lyricColorOverride: Color? = null,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val database = LocalDatabase.current
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val sponsorSegments by playerConnection.sponsorSegments.collectAsState()
    val lyricsBlur by rememberPreference(LyricsStandardBlurKey, true)
    // Vocal-pressure-driven glow is always ON by default (no toggle), scaling smoothly
    // with live vocal energy so quiet lines stay crisp and only pressured notes glow.
    var liveVocalPressure by remember { mutableFloatStateOf(0f) }
    val clickToSeek = true
    val autoScroll = true
    val convertedSyllable by rememberPreference(LyricsConvertedSyllableKey, false)
    val convertedSynced by rememberPreference(LyricsConvertedSyncedKey, false)
    val neuralForcedAlignment by rememberPreference(NeuralForcedAlignmentKey, true)
    val mmsForcedAlignment by rememberPreference(MmsForcedAlignmentEnabledKey, false)
    val vocalSeparationEnabled by rememberPreference(VocalSeparationModelEnabledKey, true)
    val beatTrackerEnabled by rememberPreference(BeatTrackerModelEnabledKey, true)
    val (fullScreenLyrics, onFullScreenLyricsChange) = rememberPreference(FullScreenLyricsKey, true)
    val (romanizationEnabled, onRomanizationEnabledChange) = rememberPreference(LyricsRomanizeEnabledKey, true)
    val romanizeAsMain by rememberPreference(LyricsRomanizeAsMainKey, false)
    val romanizeJapanese by rememberPreference(LyricsRomanizeJapaneseKey, true)
    val romanizeKorean by rememberPreference(LyricsRomanizeKoreanKey, true)
    val romanizeChinese by rememberPreference(LyricsRomanizeChineseKey, true)
    val romanizeHindi by rememberPreference(LyricsRomanizeHindiKey, true)
    val romanizePunjabi by rememberPreference(LyricsRomanizePunjabiKey, true)
    val romanizeRussian by rememberPreference(LyricsRomanizeRussianKey, true)
    val romanizeUkrainian by rememberPreference(LyricsRomanizeUkrainianKey, true)
    val romanizeSerbian by rememberPreference(LyricsRomanizeSerbianKey, true)
    val romanizeBulgarian by rememberPreference(LyricsRomanizeBulgarianKey, true)
    val romanizeBelarusian by rememberPreference(LyricsRomanizeBelarusianKey, true)
    val romanizeKyrgyz by rememberPreference(LyricsRomanizeKyrgyzKey, true)
    val romanizeMacedonian by rememberPreference(LyricsRomanizeMacedonianKey, true)

    val trackRomanizeEnabled = currentSong?.song?.romanizeLyrics ?: true
    val effectiveRomanization = romanizationEnabled && trackRomanizeEnabled

    val trackDurationMs = ((currentSong?.song?.duration ?: 0) * 1000L).coerceAtLeast(0L)
    val sponsorIntroEndMs = remember(sponsorSegments) {
        sponsorSegments
            .filter { (it.category == "music_offtopic" || it.category == "intro") && it.segment.size >= 2 && it.segment[0] <= 2.5f }
            .maxOfOrNull { (it.segment[1] * 1000f).toLong() }
            ?: 0L
    }
    val baseLines = remember(rawLyrics) { parseChorusLyricsToSynced(rawLyrics) }
    val isPlainSource = remember(baseLines) { PlainTextToTtmlConverter.isPlainTextOnly(baseLines) }
    var lines by remember(rawLyrics, convertedSyllable, convertedSynced, trackDurationMs, sponsorIntroEndMs) {
        val resolved = PlainTextToTtmlConverter.resolveLines(
            rawText = rawLyrics,
            base = baseLines,
            trackDurationMs = trackDurationMs,
            convertedSyllable = convertedSyllable,
            convertedSynced = convertedSynced,
            introOffsetMs = sponsorIntroEndMs,
        )
        // Do not inject synthetic 3-dot instrumental gaps into unaligned plain-text guesses.
        val finalLines = if (isPlainSource) resolved else resolved.withInstrumentalGaps()
        mutableStateOf(finalLines)
    }
    var alignedFromAudio by remember(currentSong?.song?.id, rawLyrics, convertedSyllable, convertedSynced) {
        mutableStateOf(false)
    }
    var isAligning by remember(currentSong?.song?.id, rawLyrics, convertedSyllable, convertedSynced) {
        mutableStateOf(false)
    }
    var liveOnsetAnchored by remember(currentSong?.song?.id, rawLyrics, convertedSyllable, convertedSynced) {
        mutableStateOf(false)
    }
    val isSynced = remember(lines) { lines.any { it.timeMs > 0L } }
    val hasNonLatin = remember(lines) {
        lines.any {
            !it.isGap && (
                LyricsUtils.containsNonLatinLetters(it.text) ||
                    (it.background?.text?.let(LyricsUtils::containsNonLatinLetters) == true)
                )
        }
    }
    val romanizeSlots = remember(lines) {
        buildList {
            lines.forEachIndexed { idx, line ->
                if (!line.isGap && line.text.isNotBlank()) {
                    add(LyricsUtils.RomanizeSlot(idx, background = false, line.text))
                }
                line.background?.text?.takeIf { it.isNotBlank() }?.let { bgText ->
                    add(LyricsUtils.RomanizeSlot(idx, background = true, bgText))
                }
            }
        }
    }
    val romanizationOptions = remember(
        romanizeJapanese,
        romanizeKorean,
        romanizeChinese,
        romanizeHindi,
        romanizePunjabi,
        romanizeRussian,
        romanizeUkrainian,
        romanizeSerbian,
        romanizeBulgarian,
        romanizeBelarusian,
        romanizeKyrgyz,
        romanizeMacedonian,
    ) {
        LyricsUtils.RomanizationOptions(
            allowJapanese = romanizeJapanese,
            allowKorean = romanizeKorean,
            allowChinese = romanizeChinese,
            allowHindi = romanizeHindi,
            allowPunjabi = romanizePunjabi,
            allowRussian = romanizeRussian,
            allowUkrainian = romanizeUkrainian,
            allowSerbian = romanizeSerbian,
            allowBulgarian = romanizeBulgarian,
            allowBelarusian = romanizeBelarusian,
            allowKyrgyz = romanizeKyrgyz,
            allowMacedonian = romanizeMacedonian,
        )
    }

    val cachedRomanization = remember(romanizeSlots, effectiveRomanization, hasNonLatin, romanizationOptions) {
        if (!effectiveRomanization || !hasNonLatin) {
            null
        } else {
            LyricsUtils.getCachedRomanizedLines(romanizeSlots)
                ?.takeIf { LyricsUtils.isLanguageAllowed(it.sourceLanguage, romanizationOptions) }
        }
    }
    var romanizedLines by remember(romanizeSlots, effectiveRomanization, romanizationOptions) {
        mutableStateOf(cachedRomanization?.mainLines ?: emptyMap())
    }
    var romanizedBackings by remember(romanizeSlots, effectiveRomanization, romanizationOptions) {
        mutableStateOf(cachedRomanization?.backings ?: emptyMap())
    }
    var isRomanizing by remember(romanizeSlots, effectiveRomanization, romanizationOptions) {
        mutableStateOf(false)
    }

    val context = LocalContext.current
    val targetLanguage = remember {
        Locale.getDefault().language.ifBlank { "en" }
    }
    val cachedTranslation = remember(romanizeSlots, targetLanguage) {
        LyricsUtils.getCachedTranslatedLines(romanizeSlots, targetLanguage)
    }
    var translatedLines by remember(romanizeSlots, targetLanguage) {
        mutableStateOf(cachedTranslation?.mainLines ?: emptyMap())
    }
    var translatedBackings by remember(romanizeSlots, targetLanguage) {
        mutableStateOf(cachedTranslation?.backings ?: emptyMap())
    }
    var showingTranslation by remember(romanizeSlots, targetLanguage) {
        val songId = currentSong?.song?.id
        mutableStateOf(songId != null && LyricsUtils.activeTranslationSongId == songId)
    }
    var isTranslating by remember(romanizeSlots, targetLanguage) {
        mutableStateOf(false)
    }
    var translationSameLanguage by remember(romanizeSlots, targetLanguage) {
        mutableStateOf(false)
    }
    var toggleTransition by remember(lines) { mutableIntStateOf(0) }

    LaunchedEffect(romanizeSlots, showingTranslation, targetLanguage) {
        if (!showingTranslation || romanizeSlots.isEmpty()) return@LaunchedEffect
        if (cachedTranslation != null && translatedLines.isNotEmpty()) {
            isTranslating = false
            return@LaunchedEffect
        }
        isTranslating = true
        try {
            val result = LyricsUtils.translateBatch(romanizeSlots, targetLanguage)
            if (result == null) {
                showingTranslation = false
                LyricsUtils.activeTranslationSongId = null
                Toast.makeText(context, "Translation unavailable", Toast.LENGTH_SHORT).show()
            } else if (LyricsUtils.isSameLanguage(result.sourceLanguage, targetLanguage)) {
                translationSameLanguage = true
                showingTranslation = false
                LyricsUtils.activeTranslationSongId = null
                Toast.makeText(context, "Already in app language", Toast.LENGTH_SHORT).show()
            } else {
                translatedLines = result.mainLines
                translatedBackings = result.backings
                LyricsUtils.activeTranslationSongId = currentSong?.song?.id
                toggleTransition++
            }
        } finally {
            isTranslating = false
        }
    }

    val targetSubMode = when {
        showingTranslation && translatedLines.isNotEmpty() -> 2
        effectiveRomanization && romanizedLines.isNotEmpty() -> 1
        else -> 0
    }
    val shownSubMode = remember(lines) { mutableIntStateOf(targetSubMode) }
    val subRevealProgress = remember(lines) { Animatable(if (targetSubMode != 0) 1f else 0f) }
    var closingMainSubs by remember(lines) {
        mutableStateOf(
            when (targetSubMode) {
                2 -> translatedLines
                1 -> romanizedLines
                else -> emptyMap()
            }
        )
    }
    var closingBgSubs by remember(lines) {
        mutableStateOf(
            when (targetSubMode) {
                2 -> translatedBackings
                1 -> romanizedBackings
                else -> emptyMap()
            }
        )
    }
    val isThermalSafe = pushkar.chorus.music.ui.theme.ChorusMotion.isThermalSafe
    val openSubMs = if (isThermalSafe) 220 else SUB_LYRIC_OPEN_MS
    val closeSubMs = if (isThermalSafe) 180 else SUB_LYRIC_CLOSE_MS

    LaunchedEffect(targetSubMode, lines) {
        if (shownSubMode.intValue != 0 && shownSubMode.intValue != targetSubMode && subRevealProgress.value > 0f) {
            subRevealProgress.animateTo(0f, tween(closeSubMs, easing = LYRIC_EASING))
        }
        if (targetSubMode != 0) {
            shownSubMode.intValue = targetSubMode
            closingMainSubs = if (targetSubMode == 2) translatedLines else romanizedLines
            closingBgSubs = if (targetSubMode == 2) translatedBackings else romanizedBackings
            subRevealProgress.animateTo(1f, tween(openSubMs, easing = LYRIC_EASING))
        } else {
            shownSubMode.intValue = 0
            closingMainSubs = emptyMap()
            closingBgSubs = emptyMap()
        }
    }

    val activeMainSubs = when (shownSubMode.intValue) {
        2 -> translatedLines.ifEmpty { closingMainSubs }
        1 -> romanizedLines.ifEmpty { closingMainSubs }
        else -> emptyMap()
    }
    val activeBgSubs = when (shownSubMode.intValue) {
        2 -> translatedBackings.ifEmpty { closingBgSubs }
        1 -> romanizedBackings.ifEmpty { closingBgSubs }
        else -> emptyMap()
    }

    val particleClock = remember { Animatable(1f) }
    var consumedToggle by remember { mutableIntStateOf(toggleTransition) }
    LaunchedEffect(toggleTransition) {
        if (toggleTransition != consumedToggle && toggleTransition > 0) {
            consumedToggle = toggleTransition
            particleClock.snapTo(0f)
            particleClock.animateTo(1f, tween(TRANSLATION_MOTION_MS, easing = LinearEasing))
        }
    }
    val particleProgress: State<Float>? = particleClock.asState().takeIf { toggleTransition > 0 }

    LaunchedEffect(romanizeSlots, effectiveRomanization, hasNonLatin, romanizationOptions) {
        if (!effectiveRomanization || !hasNonLatin) {
            romanizedLines = emptyMap()
            romanizedBackings = emptyMap()
            isRomanizing = false
            return@LaunchedEffect
        }
        if (cachedRomanization != null) {
            romanizedLines = cachedRomanization.mainLines
            romanizedBackings = cachedRomanization.backings
            isRomanizing = false
            return@LaunchedEffect
        }
        isRomanizing = true
        try {
            val result = LyricsUtils.romanizeBatch(romanizeSlots)
            if (result != null && LyricsUtils.isLanguageAllowed(result.sourceLanguage, romanizationOptions)) {
                romanizedLines = result.mainLines
                romanizedBackings = result.backings
            } else {
                romanizedLines = emptyMap()
                romanizedBackings = emptyMap()
            }
        } finally {
            isRomanizing = false
        }
    }
    val renderEffectSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val clock = remember { mutableLongStateOf(positionProvider()) }
    val lyricClock = remember { LyricClock(positionProvider()) }
    var lastPos by remember { mutableLongStateOf(positionProvider()) }
    var lastSampledAt by remember { mutableStateOf(0.0) }
    var discontinuity by remember { mutableLongStateOf(0L) }
    var liveEndingFinished by remember(currentSong?.song?.id, rawLyrics) { mutableStateOf(false) }
    var pendingSeekTargetMs by remember(currentSong?.song?.id, rawLyrics) { mutableStateOf<Long?>(null) }
    var pendingSeekSetAtMs by remember(currentSong?.song?.id, rawLyrics) { mutableStateOf(0.0) }

    val lyricsCacheHash = remember(
        rawLyrics,
        neuralForcedAlignment,
        mmsForcedAlignment,
        vocalSeparationEnabled,
        beatTrackerEnabled,
    ) {
        val modelSignature = (if (neuralForcedAlignment) 1 else 0) or
            (if (vocalSeparationEnabled) 2 else 0) or
            (if (beatTrackerEnabled) 4 else 0) or
            (if (mmsForcedAlignment) 8 else 0)
        ((rawLyrics.hashCode() * 31) xor modelSignature) xor (MmsForcedAligner.ALIGNMENT_VERSION * 997)
    }

    LaunchedEffect(
        currentSong?.song?.id,
        rawLyrics,
        neuralForcedAlignment,
        mmsForcedAlignment,
        vocalSeparationEnabled,
        beatTrackerEnabled,
        convertedSyllable,
        convertedSynced,
        lyricsCacheHash,
    ) {
        VocalEnergyMonitor.resetTrackState()
        val songId = currentSong?.song?.id
        // Never overwrite native synced/TTML provider lyrics with forced alignment or stale caches.
        val shouldAlign = isPlainSource && (convertedSyllable || convertedSynced)

        if (isPlainSource && (convertedSyllable || convertedSynced) && !songId.isNullOrBlank()) {
            val cached = withContext(Dispatchers.IO) {
                LrcToTtmlConverter.loadCachedTtml(
                    cacheDir = context.cacheDir,
                    songId = songId,
                    rawHash = lyricsCacheHash,
                    wordByWord = convertedSyllable,
                )
            }
            if (cached != null) {
                lines = cached.withInstrumentalGaps()
                alignedFromAudio = true
            }
        }

        if (neuralForcedAlignment) {
            if (!NeuralVocalAligner.isModelDownloaded(context.filesDir)) {
                NeuralVocalAligner.downloadModel(context.filesDir)
            }
            NeuralVocalAligner.initLive(context.filesDir)
        }

        if (!shouldAlign) return@LaunchedEffect
        isAligning = true
        try {

        val mediaUri = playerConnection.player.currentMediaItem?.localConfiguration?.uri
        val entryPoint = if (mediaUri?.scheme != "file" && mediaUri?.scheme != "content" && !songId.isNullOrBlank()) {
            runCatching {
                EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    LyricsHelperEntryPoint::class.java,
                )
            }.getOrNull()
        } else {
            null
        }

        val pcm16k = withContext(Dispatchers.IO) {
            when {
                mediaUri?.scheme == "file" && !mediaUri.path.isNullOrBlank() ->
                    NeuralVocalAligner.decodeTo16kMono(mediaUri.path!!, maxSeconds = 300)
                mediaUri?.scheme == "content" ->
                    NeuralVocalAligner.decodeUriTo16kMono(context, mediaUri, maxSeconds = 300)
                !songId.isNullOrBlank() && entryPoint != null ->
                    NeuralVocalAligner.decodeCachedTo16kMono(
                        mediaId = songId,
                        downloadCache = entryPoint.downloadCache(),
                        playerCache = entryPoint.playerCache(),
                        maxSeconds = 300,
                    )
                else -> null
            }
        } ?: return@LaunchedEffect

        val dspProbs = withContext(Dispatchers.Default) {
            NeuralVocalAligner.scoreDspVocalProbs16k(pcm16k)
        }
        val sileroProbs = if (neuralForcedAlignment && NeuralVocalAligner.isModelDownloaded(context.filesDir)) {
            withContext(Dispatchers.Default) {
                NeuralVocalAligner.scoreFrames16k(context.filesDir, pcm16k)
            }
        } else {
            FloatArray(0)
        }

        val umxVocalProbs = if (vocalSeparationEnabled && VocalSeparationEngine.isModelDownloaded(context.filesDir)) {
            val stereo44k = withContext(Dispatchers.IO) {
                when {
                    mediaUri?.scheme == "file" && !mediaUri.path.isNullOrBlank() ->
                        NeuralVocalAligner.decodeTo44kStereo(mediaUri.path!!, maxSeconds = 300)
                    mediaUri?.scheme == "content" ->
                        NeuralVocalAligner.decodeUriTo44kStereo(context, mediaUri, maxSeconds = 300)
                    !songId.isNullOrBlank() && entryPoint != null ->
                        NeuralVocalAligner.decodeCachedTo44kStereo(
                            mediaId = songId,
                            downloadCache = entryPoint.downloadCache(),
                            playerCache = entryPoint.playerCache(),
                            maxSeconds = 300,
                        )
                    else -> null
                }
            }
            if (stereo44k != null) {
                VocalSeparationEngine.computeVocalCurve32ms(
                    filesDir = context.filesDir,
                    left44k = stereo44k.first,
                    right44k = stereo44k.second,
                )
            } else {
                FloatArray(0)
            }
        } else {
            FloatArray(0)
        }

        val probs = NeuralVocalAligner.fuseMultiModelProbs(
            dspProbs = dspProbs,
            neuralProbs = sileroProbs,
            umxVocalProbs = umxVocalProbs,
        )
        if (probs.isEmpty()) return@LaunchedEffect

        val beatResult = if (isPlainSource && beatTrackerEnabled && BeatTrackerEngine.isModelDownloaded(context.filesDir)) {
            val mono22k = withContext(Dispatchers.Default) { BeatTrackerEngine.resample16kTo22k(pcm16k) }
            BeatTrackerEngine.analyzeBeats22k(context.filesDir, mono22k)
        } else {
            null
        }

        val aligned = if (isPlainSource && mmsForcedAlignment && MmsForcedAligner.isModelDownloaded(context.filesDir)) {
            MmsForcedAligner.alignPlainText(
                filesDir = context.filesDir,
                mono16k = pcm16k,
                rawText = rawLyrics,
                wordByWord = convertedSyllable,
                vocalGuideProbs32ms = probs,
            ).ifEmpty {
                PlainTextToTtmlConverter.alignPlainTextWithProbs(
                    rawText = rawLyrics,
                    probs = probs,
                    trackDurationMs = trackDurationMs,
                    wordByWord = convertedSyllable,
                    beatAnchorsMs = beatResult?.beatTimesMs ?: LongArray(0),
                    downbeatAnchorsMs = beatResult?.downbeatTimesMs ?: LongArray(0),
                )
            }
        } else if (isPlainSource) {
            PlainTextToTtmlConverter.alignPlainTextWithProbs(
                rawText = rawLyrics,
                probs = probs,
                trackDurationMs = trackDurationMs,
                wordByWord = convertedSyllable,
                beatAnchorsMs = beatResult?.beatTimesMs ?: LongArray(0),
                downbeatAnchorsMs = beatResult?.downbeatTimesMs ?: LongArray(0),
            )
        } else if (mmsForcedAlignment && MmsForcedAligner.isModelDownloaded(context.filesDir)) {
            MmsForcedAligner.alignSyncedLines(
                filesDir = context.filesDir,
                mono16k = pcm16k,
                lines = lines,
                vocalGuideProbs32ms = probs,
            ).ifEmpty {
                withContext(Dispatchers.Default) {
                    NeuralVocalAligner.alignLinesWithProbs(lines, probs)
                }
            }
        } else {
            withContext(Dispatchers.Default) {
                NeuralVocalAligner.alignLinesWithProbs(lines, probs)
            }
        }
        if (aligned !== lines && aligned.isNotEmpty()) {
            val finalized = aligned.withInstrumentalGaps()
            lines = finalized
            alignedFromAudio = true
            if (isPlainSource && (convertedSyllable || convertedSynced) && finalized.any { !it.isGap && it.timeMs > 0L }) {
                withContext(Dispatchers.IO) {
                    LrcToTtmlConverter.saveCachedTtml(
                        cacheDir = context.cacheDir,
                        songId = songId,
                        rawHash = lyricsCacheHash,
                        lines = finalized,
                        wordByWord = convertedSyllable,
                    )
                }
            }
        }
        } finally {
            isAligning = false
        }
    }

    DisposableEffect(currentSong?.song?.id, rawLyrics, convertedSyllable, convertedSynced, isPlainSource, lyricsCacheHash) {
        onDispose {
            if (isPlainSource && (convertedSyllable || convertedSynced) && alignedFromAudio && lines.any { !it.isGap && it.timeMs > 0L }) {
                LrcToTtmlConverter.saveCachedTtml(
                    cacheDir = context.cacheDir,
                    songId = currentSong?.song?.id,
                    rawHash = lyricsCacheHash,
                    lines = lines,
                    wordByWord = convertedSyllable,
                )
            }
        }
    }

    DisposableEffect(showLyrics) {
        if (showLyrics) VocalEnergyMonitor.acquire()
        onDispose {
            if (showLyrics) VocalEnergyMonitor.release()
        }
    }

    val latestPositionProvider by rememberUpdatedState(positionProvider)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val offsetMs = (currentSong?.song?.lyricsOffset ?: 0).toLong()
    val firstLyricMs = remember(lines) { lines.firstOrNull { !it.isGap }?.timeMs ?: 0L }

    LaunchedEffect(showLyrics, rawLyrics, convertedSyllable, convertedSynced) {
        if (!showLyrics) return@LaunchedEffect
        lastSampledAt = 0.0
        while (isActive) {
            withFrameNanos { frameNanos ->
                val rawVocal = if (VocalEnergyMonitor.isLive(frameNanos)) {
                    VocalEnergyMonitor.vocalEnergy.coerceIn(0f, 1f)
                } else {
                    0f
                }
                val vocalRate = if (rawVocal > liveVocalPressure) 0.22f else 0.08f
                liveVocalPressure += (rawVocal - liveVocalPressure) * vocalRate
                val providedPos = latestPositionProvider()
                val directPos = playerConnection.player.currentPosition
                val basePos = if (abs(directPos - providedPos) < 2_000L) directPos else providedPos
                val baseRawPos = basePos + offsetMs
                val sysNanos = System.nanoTime()
                val nowNanos = if (abs(sysNanos - frameNanos) < SAME_CLOCK_NANOS) frameNanos else sysNanos
                val nowMs = nowNanos / 1_000_000.0

                val inSponsorIntro = sponsorSegments.any { seg ->
                    (seg.category == "music_offtopic" || seg.category == "intro") &&
                        seg.segment.size >= 2 &&
                        basePos >= (seg.segment[0] * 1000f).toLong() &&
                        basePos < (seg.segment[1] * 1000f).toLong()
                }
                var rawPos = baseRawPos.coerceAtLeast(0L)
                if (firstLyricMs > 0L && latestIsPlaying && inSponsorIntro && baseRawPos >= firstLyricMs - 150L) {
                    // Inside a verified SponsorBlock non-music/intro segment: hold on 3-dot intro until the segment ends
                    rawPos = (firstLyricMs - 150L).coerceAtLeast(0L)
                }

                val gatedSeekTarget = pendingSeekTargetMs
                if (gatedSeekTarget != null) {
                    val playerReady = playerConnection.player.playbackState == androidx.media3.common.Player.STATE_READY
                    val audioReachedLine = baseRawPos >= gatedSeekTarget - 40L
                    val timedOut = nowMs - pendingSeekSetAtMs >= 1_500.0
                    if ((playerReady && audioReachedLine) || timedOut) {
                        pendingSeekTargetMs = null
                        rawPos = maxOf(rawPos, gatedSeekTarget)
                        discontinuity++
                    } else {
                        rawPos = (gatedSeekTarget - 1L).coerceAtLeast(0L)
                    }
                }

                val isJump = abs(rawPos - lastPos) > 1_000L || rawPos < lastPos - 50L
                val sampleIntervalMs = pushkar.chorus.music.ui.theme.ChorusMotion.lyricClockSampleMs
                if (lastSampledAt == 0.0 || isJump || (nowMs - lastSampledAt >= sampleIntervalMs && rawPos != lastPos)) {
                    if (isJump) discontinuity++
                    lastPos = rawPos
                    lastSampledAt = nowMs
                }
                val isActuallyPlaying = latestIsPlaying &&
                    playerConnection.player.playbackState == androidx.media3.common.Player.STATE_READY
                val newClock = lyricClock.frame(
                    nowMs = nowMs,
                    reading = LyricClockReading(
                        positionMs = lastPos,
                        sampledAtMs = lastSampledAt,
                        discontinuity = discontinuity,
                        isPlaying = isActuallyPlaying,
                    )
                )
                clock.longValue = newClock

                val live = VocalEnergyMonitor.isLive(nowNanos)
                if (isPlainSource && (convertedSyllable || convertedSynced) &&
                    !alignedFromAudio && !isAligning && !liveOnsetAnchored &&
                    latestIsPlaying && live && VocalEnergyMonitor.isSingingActive &&
                    newClock in 500L..28_000L && firstLyricMs > 0L &&
                    abs(newClock - firstLyricMs) >= 800L
                ) {
                    liveOnsetAnchored = true
                    val anchored = PlainTextToTtmlConverter.resolveLines(
                        rawText = rawLyrics,
                        base = baseLines,
                        trackDurationMs = trackDurationMs,
                        convertedSyllable = convertedSyllable,
                        convertedSynced = convertedSynced,
                        introOffsetMs = newClock,
                    )
                    if (anchored.isNotEmpty()) {
                        lines = if (anchored.first().timeMs >= 4_000L) {
                            listOf(LyricLine(0L, "")) + anchored.filter { !it.isGap }
                        } else {
                            anchored.filter { !it.isGap }
                        }
                    }
                }
                val idx = activeLyricRows(lines, newClock).firstOrNull() ?: -1
                val activeLine = lines.getOrNull(idx)
                if (latestIsPlaying && activeLine != null && !activeLine.isGap && live) {
                    if (idx == lines.lastIndex && newClock > activeLine.timeMs + 600L) {
                        liveEndingFinished = !VocalEnergyMonitor.isSingingActive
                    } else if (liveEndingFinished) {
                        liveEndingFinished = false
                    }
                } else if (liveEndingFinished) {
                    liveEndingFinished = false
                }
            }
        }
    }

    val listState = rememberLazyListState()
    var browsingByDrag by remember { mutableStateOf(false) }
    val browsing = browsingByDrag || !autoScroll

    val activeRows by remember(lines, isSynced) {
        derivedStateOf {
            if (!isSynced) emptyList() else activeLyricRows(lines, clock.longValue)
        }
    }
    val firstActiveLine by remember(lines, isSynced) {
        derivedStateOf { activeRows.firstOrNull() ?: -1 }
    }
    val lastActiveLine by remember(lines, isSynced) {
        derivedStateOf { activeRows.lastOrNull() ?: -1 }
    }
    val activeWindowEndMs by remember(lines, isSynced) {
        derivedStateOf {
            if (firstActiveLine < 0 || lastActiveLine < 0) -1L
            else {
                var maxEnd = -1L
                for (idx in activeRows) {
                    val line = lines.getOrNull(idx) ?: continue
                    if (line.isGap) continue
                    val knownEnd = when {
                        line.hasKnownEnd && line.background?.hasKnownEnd == true -> maxOf(line.endMs, line.background!!.endMs)
                        line.background?.hasKnownEnd == true -> line.background!!.endMs
                        line.hasKnownEnd -> line.endMs
                        else -> -1L
                    }
                    if (knownEnd > maxEnd) maxEnd = knownEnd
                }
                maxEnd
            }
        }
    }
    val scrollLine = firstActiveLine
    val leadLine by remember(lines, isSynced) {
        derivedStateOf {
            if (!isSynced) -1 else {
                val now = clock.longValue
                // Adaptive tthaharaav: hold the current line briefly when there is a real pause
                // before the next vocal, but advance immediately on fast back-to-back lines/rap.
                val upcoming = lines.indexOfFirst { it.timeMs > now }
                val nextGapMs = if (upcoming >= 0 && activeWindowEndMs > 0L) {
                    lines[upcoming].timeMs - activeWindowEndMs
                } else {
                    Long.MAX_VALUE
                }
                val holdMs = if (nextGapMs >= 260L) 120L else 0L
                if (activeWindowEndMs > now - holdMs && firstActiveLine >= 0) {
                    firstActiveLine
                } else if (upcoming >= 0 && upcoming == firstActiveLine + 1 &&
                    lines[upcoming].timeMs - now <= SCROLL_LEAD_MAX_MS
                ) {
                    upcoming
                } else {
                    firstActiveLine
                }
            }
        }
    }
    val focusLine = if (leadLine >= 0) leadLine else scrollLine

    var run by remember { mutableStateOf(ScrollRun(0, 0f, LYRIC_SETTLE_MS)) }
    val since = remember { mutableFloatStateOf(0f) }

    var placed by remember { mutableStateOf(false) }
    val userScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 2f) {
                    browsingByDrag = true
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(browsingByDrag, listState.isScrollInProgress) {
        if (browsingByDrag && !listState.isScrollInProgress) {
            delay(1_800)
            browsingByDrag = false
        }
    }

    val density = LocalDensity.current
    val focusTopOffsetPx = 0
    LaunchedEffect(run.id) {
        if (run.id <= 0) return@LaunchedEffect
        since.floatValue = 0f
        animate(
            initialValue = 0f,
            targetValue = run.spanMs,
            animationSpec = tween(run.spanMs.toInt(), easing = LinearEasing),
        ) { value, _ -> since.floatValue = value }
    }
    LaunchedEffect(focusLine, browsing, showLyrics) {
        if (!showLyrics || browsing || focusLine !in lines.indices) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == focusLine }
        if (!placed) {
            listState.scrollToItem(focusLine, scrollOffset = -focusTopOffsetPx)
            since.floatValue = 0f
            run = ScrollRun(0, 0f, LYRIC_SETTLE_MS)
            placed = true
        } else if (visible != null) {
            val distance = (visible.offset - focusTopOffsetPx).toFloat()
            if (abs(distance) > 4f) {
                val isLongJump = abs(distance) > with(density) { 480.dp.toPx() }
                val effectiveSpan = if (isThermalSafe) 360 else if (isLongJump) 520 else 620
                val effectiveEasing = if (isLongJump) LYRIC_LONG_JUMP_EASING else LYRIC_EASING
                run = ScrollRun(run.id + 1, distance, effectiveSpan, effectiveEasing)
                if (isThermalSafe) {
                    listState.animateScrollBy(
                        distance,
                        tween(durationMillis = effectiveSpan, easing = LYRIC_EASING),
                    )
                } else {
                    // Use the unified butter-smooth rubbery spring on every visible lyric slide.
                    listState.animateScrollBy(
                        distance,
                        LYRIC_RUBBER_SPRING,
                    )
                }
            }
        } else {
            listState.animateScrollToItem(focusLine, scrollOffset = -focusTopOffsetPx)
        }
    }

    val topEdgePx = with(density) { 36.dp.toPx() }
    val bottomEdgePx = with(density) { 72.dp.toPx() }
    val duet = remember(lines) { lines.any { it.alignment == LyricAlignment.End } }
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val lyricColor = lyricColorOverride ?: if (isNothing) nothingTokens.textPrimary else Color.White
    val backdropLuminance = LocalBackdropLuminance.current
    Box(modifier = modifier.fillMaxSize()) {
    val controlsOnScroll = rememberPlayerControlsOnScroll(
        enabled = showLyrics,
        onReveal = onRevealControls,
        onHide = onHideControls,
    )

    var viewportHeightPx by remember { mutableIntStateOf(0) }
    val bottomContentPadding = maxOf(160.dp, with(density) { viewportHeightPx.toDp() } * 0.8f)

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            top = 50.dp,
            bottom = bottomContentPadding,
            start = 24.dp - GLOW_ROOM,
            end = 24.dp - GLOW_ROOM,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp - GLOW_ROOM),
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewportHeightPx = it.height }
            .nestedScroll(controlsOnScroll)
            .nestedScroll(userScrollConnection)
            .adaptiveLyricChrome(
                enabled = !isNothing,
                backdropLuminance = { backdropLuminance },
            )
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val h = size.height
                if (h > topEdgePx + bottomEdgePx) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            (topEdgePx / h) to Color.Black,
                            1f - (bottomEdgePx / h) to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
            }
    ) {
        itemsIndexed(lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { index, line ->
            val offset = if (scrollLine < 0) 0 else index - scrollLine
            val sung = offset < 0
            val isActive = index in activeRows
            val step = abs(offset)
            val falloffAlpha = LINE_FALLOFF_ALPHA_PHONE[step.coerceAtMost(LINE_FALLOFF_ALPHA_PHONE.lastIndex)]
            val targetBlur = if (!isSynced || !lyricsBlur || !renderEffectSupported || isThermalSafe || browsing || isActive) {
                0.dp
            } else {
                LINE_FALLOFF_BLUR[step.coerceAtMost(LINE_FALLOFF_BLUR.lastIndex)]
            }
            val blur by animateDpAsState(
                targetValue = targetBlur,
                animationSpec = tween(if (isThermalSafe) 180 else LYRIC_SETTLE_MS, easing = LYRIC_EASING),
                label = "syncedLyricBlur"
            )
            val lineAlpha by animateFloatAsState(
                targetValue = when {
                    !isSynced -> 0.95f
                    isActive -> 1f
                    browsing -> BROWSING_ALPHA
                    else -> falloffAlpha
                },
                animationSpec = tween(LYRIC_SETTLE_MS, easing = LYRIC_EASING),
                label = "syncedLyricAlpha"
            )

            if (line.isGap) {
                val swell by animateFloatAsState(
                    targetValue = if (isActive) 1f else 0f,
                    animationSpec = tween(520, easing = LYRIC_EASING),
                    label = "gapSwell"
                )
                var lastThrough by remember(line) { mutableFloatStateOf(0f) }
                if (swell > 0.005f) {
                    val gapScale = GAP_REST_SCALE + (1f - GAP_REST_SCALE) * swell
                    val upShiftPx = with(density) { 10.dp.toPx() }
                    Box(
                        contentAlignment = Alignment.TopStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((GAP_ROW_HEIGHT + GAP_ROW_SPACING) * swell)
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                alpha = lineAlpha * swell
                                translationY = if (isActive) 0f else -upShiftPx * (1f - swell)
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(GLOW_ROOM)
                                .graphicsLayer {
                                    scaleX = gapScale
                                    scaleY = gapScale
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                        ) {
                            val nextTime = lines.getOrNull(index + 1)?.timeMs ?: (line.timeMs + 4_000L)
                            val span = (nextTime - line.timeMs).coerceAtLeast(1L).toFloat()
                            Canvas(modifier = Modifier.size(width = GAP_DOT_SIZE * 3 + GAP_DOT_GAP * 2, height = GAP_DOT_SIZE)) {
                                val through = if (isActive) {
                                    ((clock.longValue - line.timeMs).toFloat() / span).coerceIn(0f, 1f).also {
                                        lastThrough = it
                                    }
                                } else {
                                    lastThrough
                                }
                                val dotPx = GAP_DOT_SIZE.toPx()
                                val gapPx = GAP_DOT_GAP.toPx()
                                for (dot in 0 until GAP_DOTS) {
                                    val lit = (through * GAP_DOTS - dot).coerceIn(0f, 1f)
                                    val dotAlpha = GAP_DOT_REST + (1f - GAP_DOT_REST) * lit
                                    drawCircle(
                                        color = lyricColor.copy(alpha = dotAlpha),
                                        radius = dotPx / 2f,
                                        center = Offset(dot * (dotPx + gapPx) + dotPx / 2f, dotPx / 2f)
                                    )
                                }
                            }
                        }
                    }
                }
                return@itemsIndexed
            }

            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = when {
                    pressed -> PRESSED_SCALE
                    isActive -> 1f
                    else -> INACTIVE_SCALE
                },
                animationSpec = if (pressed || isThermalSafe) {
                    tween(if (pressed) 120 else 220, easing = LYRIC_EASING)
                } else {
                    LYRIC_RUBBER_SPRING
                },
                label = "syncedLyricScale"
            )
            // Scale glow strictly by real vocal pressure: quiet/spoken lines (<= 0.22) stay crisp (0f),
            // belted/sustained vocal peaks ramp smoothly and generously up to GLOW_ALPHA.
            val vocalGlowFraction = ((liveVocalPressure - 0.22f) / 0.40f).coerceIn(0f, 1f)
            val glowTarget = if (isActive && renderEffectSupported && !isThermalSafe && !isNothing) {
                GLOW_ALPHA * vocalGlowFraction
            } else {
                0f
            }
            val glow by animateFloatAsState(
                targetValue = glowTarget,
                animationSpec = tween(320, easing = LYRIC_EASING),
                label = "syncedLyricGlow"
            )
            val alignEnd = duet && line.alignment == LyricAlignment.End

            val behind = if (run.delta >= 0f) index - focusLine else focusLine - index
            val staggerDelay = behind.coerceIn(0, STAGGER_STEPS) * STAGGER_FRACTION * run.durationMs

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (duet && alignEnd) DUET_LANE else 0.dp,
                        end = if (duet && !alignEnd) DUET_LANE else 0.dp,
                    )
                    .graphicsLayer {
                        val elapsed = since.floatValue
                        if (run.id > 0 && elapsed < run.spanMs && abs(run.delta) > 0.5f) {
                            val d = run.durationMs.toFloat().coerceAtLeast(1f)
                            val e = run.easing
                            val rawOffset = run.delta * (
                                e.transform((elapsed / d).coerceIn(0f, 1f)) -
                                    e.transform(((elapsed - staggerDelay) / d).coerceIn(0f, 1f))
                                )
                            // Keep the active docked line (and lines above it) from ever slipping
                            // upward into the top fade mask during elastic settle.
                            translationY = if (behind <= 0) rawOffset.coerceAtLeast(0f) else rawOffset
                        } else {
                            translationY = 0f
                        }
                        alpha = lineAlpha
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(if (alignEnd) 1f else 0f, 0.5f)
                    }
                    .then(
                        if (!MaterialTheme.isNothingTheme && !isThermalSafe && blur > 1.5.dp) Modifier.blur(blur, BlurredEdgeTreatment.Unbounded)
                        else Modifier
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .pointerInput(allowSeekOnTap, clickToSeek, line.timeMs) {
                        detectTapGestures(
                            onTap = {
                                if (allowSeekOnTap && clickToSeek && isSynced && playerConnection.player.isCurrentMediaItemSeekable) {
                                    val rawSeek = (line.timeMs - offsetMs).coerceAtLeast(0L)
                                    val dur = playerConnection.player.duration
                                    val seekTarget = if (dur > 0L && dur != androidx.media3.common.C.TIME_UNSET) {
                                        rawSeek.coerceAtMost(dur)
                                    } else {
                                        rawSeek
                                    }
                                    val nowMs = System.nanoTime() / 1_000_000.0
                                    val preSplashMs = (line.timeMs - 1L).coerceAtLeast(0L)
                                    liveEndingFinished = false
                                    pendingSeekTargetMs = line.timeMs
                                    pendingSeekSetAtMs = nowMs
                                    discontinuity++
                                    lastPos = preSplashMs
                                    lastSampledAt = nowMs
                                    lyricClock.hold(preSplashMs, nowMs, discontinuity, preserveDisplay = false)
                                    clock.longValue = preSplashMs
                                    playerConnection.player.seekTo(seekTarget)
                                    browsingByDrag = false
                                }
                            }
                        )
                    }
                    .padding(vertical = 4.dp)
            ) {
                val lineFontFamily = remember(line.text, isNothing) {
                    val hasNonLatin = line.text.any { ch -> ch.code > 0x024F }
                    if (isNothing && !hasNonLatin) NothingFonts.DotMatrix else SFProDisplay
                }
                val style = TextStyle(
                    fontFamily = lineFontFamily,
                    fontSize = 34.sp,
                    lineHeight = 41.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                    textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.None
                    )
                )
                val romanizedMain = activeMainSubs[index]?.takeIf { it.differsFrom(line.text) }
                if (romanizeAsMain && !showingTranslation) {
                    AnimatedContent(
                        targetState = romanizedMain,
                        transitionSpec = {
                            fadeIn(tween(220, easing = LYRIC_EASING)) togetherWith
                                fadeOut(tween(160, easing = LYRIC_EASING))
                        },
                        label = "romanizedMainSwap",
                    ) { activeRomanized ->
                        Column(
                            horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
                        ) {
                            if (activeRomanized != null) {
                                val litAlpha by animateFloatAsState(
                                    targetValue = if (!isSynced || isActive) 1f else UNSUNG_ALPHA,
                                    animationSpec = tween(LYRIC_SETTLE_MS, easing = LYRIC_EASING),
                                    label = "lineLitAlpha"
                                )
                                Text(
                                    text = activeRomanized,
                                    style = style,
                                    color = lyricColor.copy(alpha = litAlpha),
                                    modifier = Modifier.padding(GLOW_ROOM),
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = line.text,
                                    style = TextStyle(
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                                    ),
                                    color = lyricColor.copy(alpha = if (!isSynced || isActive) 0.72f else 0.44f),
                                    modifier = Modifier.padding(horizontal = GLOW_ROOM),
                                )
                            } else if (isSynced && line.isWordSynced) {
                                val tail by animateFloatAsState(
                                    targetValue = if (sung) 1f else UNSUNG_ALPHA,
                                    label = "lyricTail"
                                )
                                SweptLyricLine(
                                    line = line,
                                    clock = clock,
                                    color = lyricColor,
                                    dimAlpha = tail,
                                    glowAlpha = glow,
                                    style = voiceStyle(style, line.text, alignEnd, duet),
                                    glowRoom = GLOW_ROOM,
                                    glowLayerOutset = 16.dp,
                                    feather = isActive,
                                    alignEnd = alignEnd,
                                    laneLocked = duet,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                val litAlpha by animateFloatAsState(
                                    targetValue = if (!isSynced || isActive) 1f else UNSUNG_ALPHA,
                                    animationSpec = tween(LYRIC_SETTLE_MS, easing = LYRIC_EASING),
                                    label = "lineLitAlpha"
                                )
                                Text(
                                    text = line.text,
                                    style = style,
                                    color = lyricColor.copy(alpha = litAlpha),
                                    modifier = Modifier.padding(GLOW_ROOM),
                                )
                            }
                        }
                    }
                } else {
                    if (isSynced && line.isWordSynced) {
                        val tail by animateFloatAsState(
                            targetValue = if (sung) 1f else UNSUNG_ALPHA,
                            label = "lyricTail"
                        )
                        SweptLyricLine(
                            line = line,
                            clock = clock,
                            color = lyricColor,
                            dimAlpha = tail,
                            glowAlpha = glow,
                            style = voiceStyle(style, line.text, alignEnd, duet),
                            glowRoom = GLOW_ROOM,
                            glowLayerOutset = 16.dp,
                            feather = isActive,
                            alignEnd = alignEnd,
                            laneLocked = duet,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        val litAlpha by animateFloatAsState(
                            targetValue = if (!isSynced || isActive) 1f else UNSUNG_ALPHA,
                            animationSpec = tween(LYRIC_SETTLE_MS, easing = LYRIC_EASING),
                            label = "lineLitAlpha"
                        )
                        Text(
                            text = line.text,
                            style = style,
                            color = lyricColor.copy(alpha = litAlpha),
                            modifier = Modifier.padding(GLOW_ROOM),
                        )
                    }
                    val subText = romanizedMain
                    val showSub = subText != null || (shownSubMode.intValue != 0 && subRevealProgress.value > 0.01f)
                    if (subText != null && showSub) {
                        val subFontFamily = remember(subText, isNothing) {
                            val hasNonLatin = subText.any { ch -> ch.code > 0x024F }
                            if (isNothing && !hasNonLatin) NothingFonts.DotMatrix else SFProDisplay
                        }
                        val subStyle = TextStyle(
                            fontFamily = subFontFamily,
                            fontSize = SUB_LYRIC_FONT_SIZE,
                            lineHeight = SUB_LYRIC_LINE_HEIGHT,
                            fontWeight = FontWeight.Bold,
                            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                        )
                        val rowParticles = particleProgress.takeIf {
                            if (isSynced) abs(index - focusLine) <= 1 else index < 4
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .revealBelow(subRevealProgress.asState())
                                .offset(y = -SUB_LYRIC_TUCK)
                                .graphicsLayer { alpha = SUB_LYRIC_ALPHA },
                        ) {
                            if (isSynced && line.isWordSynced && subText.isNotEmpty()) {
                                val subTail by animateFloatAsState(
                                    targetValue = if (sung) 1f else UNSUNG_ALPHA,
                                    animationSpec = tween(if (isThermalSafe) 140 else 280, easing = LYRIC_EASING),
                                    label = "subLyricTail"
                                )
                                val subLine = remember(line, subText) { line.romanizedSubLine(subText) }
                                SweptLyricLine(
                                    line = subLine,
                                    clock = clock,
                                    color = lyricColor,
                                    dimAlpha = subTail,
                                    glowAlpha = glow,
                                    style = voiceStyle(subStyle, subText, alignEnd, laneLocked = true),
                                    glowRoom = GLOW_ROOM,
                                    glowLayerOutset = 16.dp,
                                    feather = isActive,
                                    rise = true,
                                    alignEnd = alignEnd,
                                    laneLocked = true,
                                    particleProgress = rowParticles,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                var subLayout by remember(subText) { mutableStateOf<TextLayoutResult?>(null) }
                                Text(
                                    text = subText,
                                    style = voiceStyle(subStyle, subText, alignEnd, laneLocked = true),
                                    color = lyricColor.copy(alpha = if (!isSynced || isActive) 1f else UNSUNG_ALPHA),
                                    onTextLayout = { subLayout = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = GLOW_ROOM)
                                        .lyricParticles(subLayout, rowParticles, 0.dp),
                                )
                            }
                        }
                    }
                }

                line.background?.let { backing ->
                    val isLastRow = index == lines.lastIndex
                    val wanted by remember(backing, isLastRow, liveEndingFinished, isSynced, isActive, index, focusLine, clock) {
                        derivedStateOf {
                            if (!isSynced) {
                                true
                            } else if (backing.isWordSynced) {
                                val now = clock.longValue
                                val endedByAudio = isLastRow && liveEndingFinished && now > backing.timeMs + 350L
                                now >= backing.timeMs - BACKING_LEAD_MS && now < backing.endMs + BACKING_LINGER_MS && !endedByAudio
                            } else {
                                isActive || index == focusLine
                            }
                        }
                    }
                    val open by animateFloatAsState(
                        targetValue = if (wanted) 1f else 0f,
                        animationSpec = if (wanted) {
                            tween(BACKING_OPEN_MS, easing = LYRIC_EASING)
                        } else {
                            tween(
                                BACKING_CLOSE_MS,
                                easing = LYRIC_EASING
                            )
                        },
                        label = "backingOpen"
                    )
                    if (open > 0.01f) {
                        val risePx = with(density) { BACKING_RISE.toPx() }
                        val bScale = BACKING_REST_SCALE + (1f - BACKING_REST_SCALE) * open
                        Box(
                            modifier = Modifier
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints)
                                    layout(placeable.width, (placeable.height * open).roundToInt()) {
                                        placeable.placeRelative(0, 0)
                                    }
                                }
                                .graphicsLayer {
                                    alpha = (open * BACKING_FADE_LEAD).coerceAtMost(1f) * BACKING_ALPHA
                                    translationY = if (wanted) risePx * (1f - open) else -risePx * (1f - open)
                                    scaleX = bScale
                                    scaleY = bScale
                                    transformOrigin = TransformOrigin(if (alignEnd) 1f else 0f, 0f)
                                }
                        ) {
                            val bStyle = TextStyle(
                                fontFamily = if (MaterialTheme.isNothingTheme) NothingFonts.DotMatrix else SFProDisplay,
                                fontSize = BACKING_FONT_SIZE,
                                lineHeight = BACKING_LINE_HEIGHT,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                            )
                            Column(
                                horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
                            ) {
                                if (backing.isWordSynced && isSynced) {
                                    val backingSung by remember(backing, clock) {
                                        derivedStateOf { clock.longValue >= backing.endMs }
                                    }
                                    val bgTail by animateFloatAsState(
                                        targetValue = if (backingSung) 1f else UNSUNG_ALPHA,
                                        animationSpec = tween(if (isThermalSafe) 140 else 280, easing = LYRIC_EASING),
                                        label = "bgLyricTail"
                                    )
                                    SweptLyricLine(
                                        line = backing,
                                        clock = clock,
                                        color = lyricColor,
                                        dimAlpha = bgTail,
                                        glowAlpha = if (wanted) glow else 0f,
                                        style = voiceStyle(bStyle, backing.text, alignEnd, duet),
                                        glowRoom = GLOW_ROOM,
                                        glowLayerOutset = 16.dp,
                                        feather = isActive || wanted,
                                        rise = true,
                                        alignEnd = alignEnd,
                                        laneLocked = duet,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    Text(
                                        text = backing.text,
                                        style = voiceStyle(bStyle, backing.text, alignEnd, duet),
                                        color = lyricColor,
                                        modifier = Modifier.padding(start = GLOW_ROOM, end = GLOW_ROOM, bottom = GLOW_ROOM),
                                    )
                                }
                                val romanizedBg = activeBgSubs[index]?.takeIf { it.differsFrom(backing.text) }
                                if (romanizedBg != null) {
                                    Text(
                                        text = romanizedBg,
                                        style = voiceStyle(
                                            TextStyle(
                                                fontFamily = if (MaterialTheme.isNothingTheme) NothingFonts.DotMatrix else SFProDisplay,
                                                fontSize = SUB_BACKING_FONT_SIZE,
                                                lineHeight = SUB_BACKING_LINE_HEIGHT,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                                            ),
                                            romanizedBg,
                                            alignEnd,
                                            laneLocked = true,
                                        ),
                                        color = lyricColor.copy(alpha = SUB_LYRIC_ALPHA),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .revealBelow(subRevealProgress.asState())
                                            .padding(start = GLOW_ROOM, end = GLOW_ROOM, bottom = GLOW_ROOM)
                                            .offset(y = -SUB_LYRIC_TUCK),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showActionButtons && hasNonLatin) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 14.dp)
        ) {
            SyncedRomanizationToggleButton(
                showingRomanization = effectiveRomanization && !showingTranslation,
                isLoading = isRomanizing,
                onClick = {
                    val turningOn = !(effectiveRomanization && !showingTranslation)
                    if (showingTranslation) {
                        showingTranslation = false
                        LyricsUtils.activeTranslationSongId = null
                    }
                    onRomanizationEnabledChange(turningOn)
                    currentSong?.song?.let { song ->
                        if (song.romanizeLyrics != turningOn) {
                            database.query {
                                upsert(song.copy(romanizeLyrics = turningOn))
                            }
                        }
                    }
                    toggleTransition++
                },
            )
        }
    }
    if (showActionButtons) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 16.dp, bottom = 14.dp)
    ) {
        val inLyricsFullscreen = !controlsOpen
        if (showFullscreenButton && (inLyricsFullscreen || !fullScreenLyrics)) {
            SyncedDiscToggleButton(
                active = inLyricsFullscreen,
                isLoading = false,
                disabled = false,
                icon = if (inLyricsFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                contentDescription = if (inLyricsFullscreen) "Exit full-screen lyrics" else "Enable full-screen lyrics",
                onClick = {
                    if (inLyricsFullscreen) {
                        onFullScreenLyricsChange(false)
                        onSetControlsOpen?.invoke(true)
                    } else {
                        onFullScreenLyricsChange(true)
                        onSetControlsOpen?.invoke(false)
                    }
                },
            )
        }
        if (lines.isNotEmpty()) {
            SyncedTranslationToggleButton(
                showingTranslation = showingTranslation,
                isLoading = isTranslating,
                disabled = translationSameLanguage,
                onClick = {
                    if (translationSameLanguage) {
                        Toast.makeText(context, "Already in app language", Toast.LENGTH_SHORT).show()
                        return@SyncedTranslationToggleButton
                    }
                    showingTranslation = !showingTranslation
                    if (!showingTranslation) {
                        LyricsUtils.activeTranslationSongId = null
                        toggleTransition++
                    } else if (translatedLines.isNotEmpty()) {
                        LyricsUtils.activeTranslationSongId = currentSong?.song?.id
                        toggleTransition++
                    }
                },
            )
        }
    }
    }
    }
}

@Composable
private fun SyncedRomanizationToggleButton(
    showingRomanization: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
) = SyncedDiscToggleButton(
    active = showingRomanization || isLoading,
    isLoading = isLoading,
    disabled = false,
    icon = Icons.Rounded.Language,
    contentDescription = if (showingRomanization) "Show original lyrics" else "Romanize lyrics",
    onClick = onClick,
)

@Composable
private fun SyncedTranslationToggleButton(
    showingTranslation: Boolean,
    isLoading: Boolean,
    disabled: Boolean,
    onClick: () -> Unit,
) = SyncedDiscToggleButton(
    active = showingTranslation || isLoading,
    isLoading = isLoading,
    disabled = disabled,
    icon = Icons.Rounded.Translate,
    contentDescription = if (showingTranslation) "Show original lyrics" else "Translate lyrics",
    onClick = onClick,
)

@Composable
private fun SyncedDiscToggleButton(
    active: Boolean,
    isLoading: Boolean,
    disabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val chrome = LocalDefaultChrome.current && !MaterialTheme.isNothingTheme
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val contentTint = if (isNothing) nothingTokens.textPrimary else Color.White
    val tint = when {
        disabled -> if (chrome) defaultChromeWhite(0.42f) else contentTint.copy(alpha = 0.42f)
        chrome && active -> defaultChromeWhite(0.95f)
        chrome -> defaultChromeWhite(0.78f)
        active -> contentTint.copy(alpha = 0.95f)
        else -> contentTint.copy(alpha = 0.78f)
    }
    val discAlpha by animateFloatAsState(
        targetValue = if (active) {
            if (chrome) 0.34f else if (isNothing) 0.14f else 0.28f
        } else {
            if (chrome) 0.18f else if (isNothing) 0.08f else 0.14f
        },
        animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.fullscreenFadeSpec(),
        label = "discAlpha",
    )
    val bgColor = when {
        chrome -> Color.White.copy(alpha = discAlpha)
        isNothing && !active -> nothingTokens.surface1
        else -> contentTint.copy(alpha = discAlpha)
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .additiveChrome(chrome)
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = tint,
                strokeWidth = 1.7.dp,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

private data class TranslationParticle(
    val anchor: Offset,
    val drift: Offset,
    val radius: Float,
    val delay: Float,
)

private fun Modifier.revealBelow(progress: State<Float>): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val open = progress.value
        val clamped = open.coerceIn(0f, 1f)
        val height = (placeable.height * open.coerceAtLeast(0f)).roundToInt()
        layout(placeable.width, height) {
            placeable.placeWithLayer(0, 0) {
                translationY = -placeable.height * (1f - open) * 0.65f
                scaleY = (0.92f + 0.08f * open).coerceAtLeast(0.01f)
                transformOrigin = TransformOrigin(0.5f, 0f)
                alpha = clamped * clamped
            }
        }
    }

private fun Modifier.lyricParticles(
    layout: TextLayoutResult?,
    progress: State<Float>?,
    room: Dp,
): Modifier {
    if (layout == null || progress == null) return this
    return drawWithCache {
        val text = layout.layoutInput.text.text
        val candidates = text.indices.filter { text[it].isLetterOrDigit() }
        val random = Random(text.hashCode())
        val inset = room.toPx()
        val particles = candidates.shuffled(random).take(PARTICLES_PER_VOICE).map { index ->
            val glyph = layout.getBoundingBox(index)
            TranslationParticle(
                anchor = glyph.center + Offset(inset, inset),
                drift = Offset(
                    (random.nextFloat() - 0.5f) * 12.dp.toPx(),
                    -(5f + random.nextFloat() * 11f).dp.toPx(),
                ),
                radius = (0.65f + random.nextFloat() * 0.65f).dp.toPx(),
                delay = 0.16f * index / text.length.coerceAtLeast(1),
            )
        }
        onDrawWithContent {
            drawContent()
            val value = progress.value
            if (value > 0f && value < 1f) {
                particles.forEach { particle ->
                    val t = ((value - particle.delay) / 0.84f).coerceIn(0f, 1f)
                    val envelope = sin(PI * t).toFloat()
                    val ease = 1f - (1f - t) * (1f - t)
                    val center = particle.anchor + Offset(
                        particle.drift.x * ease,
                        particle.drift.y * ease + 3.dp.toPx() * t * t,
                    )
                    drawCircle(Color.White, particle.radius * 2.7f, center, alpha = envelope * 0.07f)
                    drawCircle(Color.White, particle.radius, center, alpha = envelope * 0.58f)
                }
            }
        }
    }
}

private fun String.differsFrom(other: String): Boolean =
    !trim().equals(other.trim(), ignoreCase = true)

private val ROMANIZED_WORD_REGEX = Regex("\\S+\\s*")

private fun LyricLine.romanizedSubLine(romaji: String): LyricLine {
    val projectedWords = if (words.isEmpty() || romaji.isEmpty()) {
        emptyList()
    } else {
        val tokens = ROMANIZED_WORD_REGEX.findAll(romaji).toList()
        if (tokens.isEmpty()) {
            listOf(LyricWord(words.first().startMs, words.last().endMs, romaji))
        } else if (tokens.size == words.size) {
            // Exact 1:1 vocal lock when romanized/translated token count matches source words.
            tokens.mapIndexed { idx, match ->
                val src = words[idx]
                LyricWord(src.startMs, src.endMs.coerceAtLeast(src.startMs + 1L), match.value)
            }
        } else {
            // Character-length weighted projection against real source word timestamps so pauses,
            // stretched syllables, and different word counts sweep smoothly in lockstep with the
            // main line instead of jumping abruptly.
            val totalLen = romaji.length.coerceAtLeast(1).toFloat()
            val weights = FloatArray(words.size) { words[it].text.length.coerceAtLeast(1).toFloat() }
            val totalWeight = weights.sum().coerceAtLeast(1f)
            val cumulative = FloatArray(words.size)
            var running = 0f
            for (i in words.indices) {
                running += weights[i] / totalWeight
                cumulative[i] = running
            }
            fun mapPosToMs(charPos: Int): Long {
                val frac = (charPos / totalLen).coerceIn(0f, 1f)
                var wordIdx = 0
                while (wordIdx < words.lastIndex && frac > cumulative[wordIdx]) {
                    wordIdx++
                }
                val prevCum = if (wordIdx == 0) 0f else cumulative[wordIdx - 1]
                val span = (cumulative[wordIdx] - prevCum).coerceAtLeast(1e-4f)
                val localFrac = ((frac - prevCum) / span).coerceIn(0f, 1f)
                val src = words[wordIdx]
                return src.startMs + ((src.endMs - src.startMs).coerceAtLeast(0L) * localFrac).toLong()
            }
            tokens.map { match ->
                val wStart = mapPosToMs(match.range.first)
                val wEnd = mapPosToMs(match.range.last + 1).coerceAtLeast(wStart + 1L)
                LyricWord(wStart, wEnd, match.value)
            }
        }
    }
    return copy(
        text = romaji,
        words = projectedWords,
        // Use the projected word timings directly so revealedChars() never mismatches romaji length.
        timingSource = null,
    )
}

@Composable
internal fun SweptLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    color: Color,
    dimAlpha: Float,
    glowAlpha: Float,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    glowRadius: Dp = GLOW_RADIUS,
    glowRoom: Dp = 0.dp,
    glowLayerOutset: Dp = 0.dp,
    feather: Boolean = false,
    rise: Boolean = true,
    alignEnd: Boolean = false,
    laneLocked: Boolean = false,
    particleProgress: State<Float>? = null,
) {
    var layout by remember(line.text) { mutableStateOf<TextLayoutResult?>(null) }
    val growth = remember { CharGrowth() }

    val phase = remember(line, clock) {
        derivedStateOf(structuralEqualityPolicy()) {
            val now = clock.longValue
            when {
                now < line.animatesFromMs -> PHASE_BEFORE
                now > line.animatesUntilMs -> PHASE_AFTER
                else -> PHASE_MOVING
            }
        }
    }
    val drawnAt: () -> Long = {
        when (phase.value) {
            PHASE_MOVING -> clock.longValue
            PHASE_BEFORE -> line.animatesFromMs - 1
            else -> line.animatesUntilMs + 1
        }
    }

    val room = if (glowRoom > 0.dp) Modifier.padding(glowRoom) else Modifier

    val riseAgainst: (Modifier) -> Modifier = { inner ->
        if (!rise) {
            inner
        } else {
            Modifier
                .drawWithContent {
                    val measured = layout
                    if (measured == null || line.words.isEmpty()) {
                        drawContent()
                    } else {
                        riseWith(
                            layout = measured,
                            line = line,
                            positionMs = drawnAt(),
                            inset = glowRoom.toPx(),
                            peak = WORD_RISE.toPx(),
                            growth = growth,
                        )
                    }
                }
                .then(inner)
        }
    }

    val sweep = Modifier.drawWithContent {
        val position = drawnAt()
        when {
            position >= line.endMs -> drawContent()
            position < line.animatesFromMs -> Unit
            else -> layout?.let {
                sweepTo(it, line.revealedChars(position), line.sweepSpans, feather)
            }
        }
    }

    val right = alignsRight(line.text, alignEnd, laneLocked)
    Box(
        modifier = modifier.lyricParticles(layout, particleProgress, glowRoom),
        contentAlignment = if (right) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft,
    ) {
        if (!rise && glowAlpha <= 0.01f) {
            Text(
                text = line.text,
                style = style,
                color = color,
                maxLines = maxLines,
                overflow = overflow,
                onTextLayout = { layout = it },
                modifier = Modifier
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .then(room)
                    .drawWithContent {
                        drawContent()
                        val measured = layout ?: return@drawWithContent
                        val position = drawnAt()
                        val dimColor = color.copy(alpha = dimAlpha)
                        when {
                            position >= line.endMs -> drawRect(color = color, blendMode = BlendMode.SrcIn)
                            position <= line.timeMs -> drawRect(color = dimColor, blendMode = BlendMode.SrcIn)
                            else -> maskSweep(
                                layout = measured,
                                revealedChars = line.revealedChars(position),
                                spans = line.sweepSpans,
                                litColor = color,
                                dimColor = dimColor,
                                feather = feather,
                            )
                        }
                    },
            )
        } else {
            Text(
                text = line.text,
                style = style,
                color = color.copy(alpha = dimAlpha),
                maxLines = maxLines,
                overflow = overflow,
                onTextLayout = { layout = it },
                modifier = riseAgainst(room),
            )
            if (glowAlpha > 0.01f) {
                val glowAlphaLayer = if (glowLayerOutset > 0.dp) {
                    Modifier.alphaLayerWithOutset(alpha = { glowAlpha }, outset = glowLayerOutset)
                } else {
                    Modifier.graphicsLayer { alpha = glowAlpha }
                }
                Text(
                    text = line.text,
                    style = style,
                    color = color,
                    maxLines = maxLines,
                    overflow = overflow,
                    modifier = glowAlphaLayer
                        .then(if (!MaterialTheme.isNothingTheme) Modifier.blur(glowRadius, BlurredEdgeTreatment.Unbounded) else Modifier)
                        .then(room)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            val measured = layout ?: return@drawWithContent
                            glowGrown(
                                layout = measured,
                                line = line,
                                positionMs = drawnAt(),
                                inset = glowRoom.toPx(),
                                peak = WORD_RISE.toPx(),
                                growth = growth,
                            )
                        },
                )
            }
            Text(
                text = line.text,
                style = style,
                color = color,
                maxLines = maxLines,
                overflow = overflow,
                modifier = riseAgainst(
                    Modifier
                        .graphicsLayer {
                            compositingStrategy = if (feather) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                        }
                        .then(room)
                        .then(sweep),
                ),
            )
        }
    }
}

private inline fun DrawScope.clipShiftedDown(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    dy: Float,
    block: DrawScope.() -> Unit,
) {
    clipRect(left = left, top = top, right = right, bottom = bottom) {
        translate(top = dy) { block() }
    }
}

private fun ContentDrawScope.glowGrown(
    layout: TextLayoutResult,
    line: LyricLine,
    positionMs: Long,
    inset: Float,
    peak: Float,
    growth: CharGrowth,
) {
    if (!line.isGrowing(positionMs)) return
    val em = layout.layoutInput.style.fontSize.let { if (it.isSp) it.toPx() else 16.sp.toPx() }
    val length = layout.layoutInput.text.length
    for (word in line.growingWords) {
        if (positionMs < word.startMs || positionMs > word.restsAtMs) continue
        val span = line.wordSpans.getOrNull(word.index) ?: continue
        val fall = line.wordFall(word.index, positionMs)
        for (char in span.first..minOf(span.last, length - 1)) {
            word.sampleInto(char - span.first, positionMs, growth)
            if (growth.bloom <= 0.01f) continue
            val visualLine = layout.getLineForOffset(char)
            val from = layout.xOn(char, visualLine, inset)
            val to = layout.xOn(char + 1, visualLine, inset)
            if (to <= from) continue
            val dx = growth.shift * em
            val dy = -growth.rise * peak * fall
            val rowTop = layout.getLineTop(visualLine) + inset
            val bottom = layout.getLineBottom(visualLine) + inset
            val overhang = (to - from) * (growth.scale - 1f) / 2f
            clipRect(
                left = from - overhang + dx,
                top = rowTop - peak * GROW_HEADROOM,
                right = to + overhang + dx,
                bottom = bottom,
            ) {
                translate(left = dx, top = dy) {
                    scale(
                        growth.scale,
                        growth.scale,
                        Offset((from + to) / 2f, (rowTop + bottom) / 2f),
                    ) {
                        this@glowGrown.drawContent()
                    }
                }
                drawRect(
                    color = Color.White.copy(alpha = growth.bloom),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
    }
}

private fun ContentDrawScope.riseWith(
    layout: TextLayoutResult,
    line: LyricLine,
    positionMs: Long,
    inset: Float,
    peak: Float,
    growth: CharGrowth,
) {
    if (!line.isLifted(positionMs)) {
        drawContent()
        return
    }
    val em = layout.layoutInput.style.fontSize.let { if (it.isSp) it.toPx() else 16.sp.toPx() }
    for (visualLine in 0 until layout.lineCount) {
        val lineStart = layout.getLineStart(visualLine)
        val lineEnd = layout.getLineEnd(visualLine, visibleEnd = true)
        val top = layout.getLineTop(visualLine) + inset
        val bottom = layout.getLineBottom(visualLine) + inset
        var at = lineStart
        var edge = layout.getLineLeft(visualLine) + inset
        var anyLifted = false
        for (index in line.words.indices) {
            val span = line.wordSpans[index]
            val start = maxOf(span.first, lineStart)
            val end = minOf(span.last + 1, lineEnd)
            if (start >= end) continue
            if (line.growingAt(index)?.takeIf { positionMs in it.startMs..it.restsAtMs } != null ||
                line.wordLift(index, positionMs) > 0.03f
            ) {
                anyLifted = true
                break
            }
        }
        if (!anyLifted) {
            sliceRisen(edge, top, layout.getLineRight(visualLine) + inset, bottom, 0f)
            continue
        }
        for (index in line.words.indices) {
            val span = line.wordSpans[index]
            val start = maxOf(span.first, lineStart)
            val end = minOf(span.last + 1, lineEnd)
            if (start >= end) continue
            val held = line.growingAt(index)?.takeIf { positionMs in it.startMs..it.restsAtMs }
            val lift = line.wordLift(index, positionMs)
            if (held == null && lift <= 0.03f) continue
            val from = layout.xOn(start, visualLine, inset)
            val to = layout.xOn(end, visualLine, inset)
            if (to <= from) continue
            if (start > at) sliceRisen(edge, top, from, bottom, 0f)
            if (held != null) {
                growEach(
                    layout, held, line, positionMs, visualLine,
                    start, end, top, bottom, inset, peak, em, growth,
                )
            } else {
                sliceRisen(from, top - peak, to, bottom, -lift * peak)
            }
            at = end
            edge = to
        }
        if (at < lineEnd) {
            sliceRisen(edge, top, layout.getLineRight(visualLine) + inset, bottom, 0f)
        }
    }
}

@Suppress("LongParameterList")
private fun ContentDrawScope.growEach(
    layout: TextLayoutResult,
    word: GrowingWord,
    line: LyricLine,
    positionMs: Long,
    visualLine: Int,
    start: Int,
    end: Int,
    top: Float,
    bottom: Float,
    inset: Float,
    peak: Float,
    em: Float,
    growth: CharGrowth,
) {
    val fall = line.wordFall(word.index, positionMs)
    val first = line.wordSpans[word.index].first
    val ceiling = top - peak * GROW_HEADROOM
    val middle = (top + bottom) / 2f
    for (char in start until end) {
        word.sampleInto(char - first, positionMs, growth)
        val from = layout.xOn(char, visualLine, inset)
        val to = layout.xOn(char + 1, visualLine, inset)
        if (to <= from) continue
        val dx = growth.shift * em
        val dy = -growth.rise * peak * fall
        val overhang = (to - from) * (growth.scale - 1f) / 2f
        clipShiftedDown(
            left = from - overhang + dx,
            top = ceiling,
            right = to + overhang + dx,
            bottom = bottom,
            dy = dy,
        ) {
            translate(left = dx) {
                scale(growth.scale, growth.scale, Offset((from + to) / 2f, middle)) {
                    this@growEach.drawContent()
                }
            }
        }
    }
}

private fun TextLayoutResult.xOn(offset: Int, visualLine: Int, inset: Float): Float {
    val lineStart = getLineStart(visualLine)
    val lineEndVisible = getLineEnd(visualLine, visibleEnd = true)
    val lineLeft = getLineLeft(visualLine) + inset
    val lineRight = getLineRight(visualLine) + inset

    val rtl = getParagraphDirection(lineStart.coerceIn(0, (layoutInput.text.length - 1).coerceAtLeast(0))) ==
        ResolvedTextDirection.Rtl

    return when {
        offset <= lineStart -> if (rtl) lineRight else lineLeft
        offset >= lineEndVisible -> if (rtl) lineLeft else lineRight
        else -> (getHorizontalPosition(offset, usePrimaryDirection = true) + inset)
            .coerceIn(lineLeft, lineRight)
    }
}

private fun ContentDrawScope.sliceRisen(
    from: Float,
    top: Float,
    to: Float,
    bottom: Float,
    dy: Float,
) {
    if (to <= from) return
    clipShiftedDown(left = from, top = top, right = to, bottom = bottom, dy = dy) {
        this@sliceRisen.drawContent()
    }
}

private fun horizontalAt(
    layout: TextLayoutResult,
    chars: Float,
    visualLine: Int,
    spans: List<IntRange>,
): Float {
    val lineStart = layout.getLineStart(visualLine)
    val lineEndVisible = layout.getLineEnd(visualLine, visibleEnd = true)
    val lineEndAll = layout.getLineEnd(visualLine, visibleEnd = false)
    val word = spans.firstOrNull { chars >= it.first && chars < it.last + 1 }
    if (word != null && word.first >= lineStart && word.last + 1 <= lineEndVisible) {
        val from = layout.xOn(word.first, visualLine, 0f)
        val to = layout.xOn(word.last + 1, visualLine, 0f)
        return from + (to - from) * (chars - word.first) / (word.last + 1 - word.first)
    }
    val index = chars.toInt().coerceIn(lineStart, lineEndAll)
    val here = layout.xOn(index, visualLine, 0f)
    val rawNext = index + 1
    val textLen = layout.layoutInput.text.length
    val spills: Boolean = layout.getLineForOffset(rawNext.coerceIn(0, textLen)) != visualLine
    val next: Float = if (spills) {
        if (rawNext > lineEndVisible) {
            val rtl = layout.getParagraphDirection(
                visualLine.coerceAtMost(lineEndAll).coerceIn(0, (textLen - 1).coerceAtLeast(0))
            ) == ResolvedTextDirection.Rtl
            val farLeft = layout.getLineLeft(visualLine)
            val farRight = layout.getLineRight(visualLine)
            if (rtl) farLeft else farRight
        } else {
            layout.xOn(rawNext.coerceAtMost(lineEndVisible), visualLine, 0f)
        }
    } else {
        layout.xOn(rawNext, visualLine, 0f)
    }
    return here + (next - here) * (chars - index)
}

private fun ContentDrawScope.sweepTo(
    layout: TextLayoutResult,
    revealedChars: Float,
    spans: List<IntRange>,
    feather: Boolean,
) {
    if (revealedChars <= 0f) return
    val textLen = layout.layoutInput.text.length
    if (revealedChars >= textLen) {
        drawContent()
        return
    }
    val offset = layout.getLineStart(0).coerceIn(0, (layout.layoutInput.text.length - 1).coerceAtLeast(0))
    val rtl = layout.getParagraphDirection(offset) == ResolvedTextDirection.Rtl

    for (visualLine in 0 until layout.lineCount) {
        val lineStart = layout.getLineStart(visualLine)
        val lineEndAll = layout.getLineEnd(visualLine, visibleEnd = false)

        if (revealedChars <= lineStart) return

        val cut = revealedChars < lineEndAll
        val charPos = if (cut) {
            horizontalAt(layout, revealedChars, visualLine, spans)
        } else {
            if (rtl) layout.getLineLeft(visualLine) else layout.getLineRight(visualLine)
        }

        val lineLeft = layout.getLineLeft(visualLine)
        val lineRight = layout.getLineRight(visualLine)
        val safeCharPos = charPos.coerceIn(lineLeft, lineRight)

        val distFromStart = if (rtl) lineRight - safeCharPos else safeCharPos - lineLeft
        val distToEnd = if (rtl) safeCharPos - lineLeft else lineRight - safeCharPos
        val featherPx = if (feather && cut) {
            minOf(
                WIPE_FEATHER.toPx(),
                distFromStart * 1.4f,
                distToEnd * 1.4f,
            ).coerceAtLeast(0f)
        } else {
            0f
        }
        val halfFeather = featherPx * 0.5f
        val trail = if (rtl) {
            (safeCharPos + halfFeather).coerceAtMost(lineRight)
        } else {
            (safeCharPos - halfFeather).coerceAtLeast(lineLeft)
        }
        val lead = if (rtl) {
            (safeCharPos - halfFeather).coerceAtLeast(lineLeft)
        } else {
            (safeCharPos + halfFeather).coerceAtMost(lineRight)
        }

        val (clipLeft, clipRight) = if (rtl) {
            lead to lineRight
        } else {
            lineLeft to lead
        }

        if (clipLeft >= clipRight) continue

        val top = layout.getLineTop(visualLine)
        val bottom = layout.getLineBottom(visualLine)
        if (bottom <= top) continue
        clipRect(
            left = clipLeft,
            top = top,
            right = clipRight,
            bottom = bottom,
        ) {
            this@sweepTo.drawContent()
        }

        if (featherPx < 0.5f) continue

        clipRect(top = top, bottom = bottom) {
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.White,
                    1f to Color.Transparent,
                    startX = trail,
                    endX = lead,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }
}

private fun ContentDrawScope.maskSweep(
    layout: TextLayoutResult,
    revealedChars: Float,
    spans: List<IntRange>,
    litColor: Color,
    dimColor: Color,
    feather: Boolean,
) {
    if (revealedChars <= 0f) {
        drawRect(color = dimColor, blendMode = BlendMode.SrcIn)
        return
    }
    val textLen = layout.layoutInput.text.length
    if (revealedChars >= textLen) {
        drawRect(color = litColor, blendMode = BlendMode.SrcIn)
        return
    }
    val offset = layout.getLineStart(0).coerceIn(0, (textLen - 1).coerceAtLeast(0))
    val rtl = layout.getParagraphDirection(offset) == ResolvedTextDirection.Rtl

    for (visualLine in 0 until layout.lineCount) {
        val lineStart = layout.getLineStart(visualLine)
        val lineEndAll = layout.getLineEnd(visualLine, visibleEnd = false)
        val top = layout.getLineTop(visualLine)
        val bottom = layout.getLineBottom(visualLine)
        if (bottom <= top) continue

        if (revealedChars <= lineStart) {
            clipRect(top = top, bottom = bottom) {
                drawRect(color = dimColor, blendMode = BlendMode.SrcIn)
            }
            continue
        }

        val cut = revealedChars < lineEndAll
        if (!cut) {
            clipRect(top = top, bottom = bottom) {
                drawRect(color = litColor, blendMode = BlendMode.SrcIn)
            }
            continue
        }

        val lineLeft = layout.getLineLeft(visualLine)
        val lineRight = layout.getLineRight(visualLine)
        val charPos = horizontalAt(layout, revealedChars, visualLine, spans).coerceIn(lineLeft, lineRight)

        val distFromStart = if (rtl) lineRight - charPos else charPos - lineLeft
        val distToEnd = if (rtl) charPos - lineLeft else lineRight - charPos
        val featherPx = if (feather) {
            minOf(
                WIPE_FEATHER.toPx(),
                distFromStart * 1.4f,
                distToEnd * 1.4f,
            ).coerceAtLeast(0f)
        } else {
            0f
        }
        val halfFeather = featherPx * 0.5f

        clipRect(top = top, bottom = bottom) {
            if (rtl) {
                val lead = (charPos - halfFeather).coerceAtLeast(lineLeft)
                val trail = (charPos + halfFeather).coerceAtMost(lineRight)
                if (lead > 0f) {
                    drawRect(
                        color = dimColor,
                        topLeft = androidx.compose.ui.geometry.Offset(0f, top),
                        size = androidx.compose.ui.geometry.Size(lead, bottom - top),
                        blendMode = BlendMode.SrcIn,
                    )
                }
                if (featherPx >= 0.5f && trail > lead) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to dimColor,
                            1f to litColor,
                            startX = lead,
                            endX = trail,
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(lead, top),
                        size = androidx.compose.ui.geometry.Size(trail - lead, bottom - top),
                        blendMode = BlendMode.SrcIn,
                    )
                }
                if (size.width > trail) {
                    drawRect(
                        color = litColor,
                        topLeft = androidx.compose.ui.geometry.Offset(trail, top),
                        size = androidx.compose.ui.geometry.Size(size.width - trail, bottom - top),
                        blendMode = BlendMode.SrcIn,
                    )
                }
            } else {
                val trail = (charPos - halfFeather).coerceAtLeast(lineLeft)
                val lead = (charPos + halfFeather).coerceAtMost(lineRight)
                if (trail > 0f) {
                    drawRect(
                        color = litColor,
                        topLeft = androidx.compose.ui.geometry.Offset(0f, top),
                        size = androidx.compose.ui.geometry.Size(trail, bottom - top),
                        blendMode = BlendMode.SrcIn,
                    )
                }
                if (featherPx >= 0.5f && lead > trail) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to litColor,
                            1f to dimColor,
                            startX = trail,
                            endX = lead,
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(trail, top),
                        size = androidx.compose.ui.geometry.Size(lead - trail, bottom - top),
                        blendMode = BlendMode.SrcIn,
                    )
                }
                if (size.width > lead) {
                    drawRect(
                        color = dimColor,
                        topLeft = androidx.compose.ui.geometry.Offset(lead, top),
                        size = androidx.compose.ui.geometry.Size(size.width - lead, bottom - top),
                        blendMode = BlendMode.SrcIn,
                    )
                }
            }
        }
    }
}

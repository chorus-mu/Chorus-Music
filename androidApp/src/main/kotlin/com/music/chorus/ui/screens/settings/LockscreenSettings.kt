package pushkar.chorus.music.ui.screens.settings

import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import pushkar.chorus.music.ui.component.ChorusSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import pushkar.chorus.music.playback.launchOverlayPermissionSetting
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.media3.common.Player
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.ClockFaceStyle
import pushkar.chorus.music.constants.ClockFaceStyleKey
import pushkar.chorus.music.constants.LockscreenAodColorMode
import pushkar.chorus.music.constants.LockscreenAodColorModeKey
import pushkar.chorus.music.constants.LockscreenAodEnabledKey
import pushkar.chorus.music.constants.LockscreenAodStyle
import pushkar.chorus.music.constants.LockscreenAodStyleKey
import pushkar.chorus.music.constants.LockscreenAodTimeoutSecondsKey
import pushkar.chorus.music.constants.LockscreenArtworkBlurKey
import pushkar.chorus.music.constants.LockscreenArtworkDimKey
import pushkar.chorus.music.constants.LockscreenClockAlignment
import pushkar.chorus.music.constants.LockscreenClockAlignmentKey
import pushkar.chorus.music.constants.LockscreenClockColorMode
import pushkar.chorus.music.constants.LockscreenClockColorModeKey
import pushkar.chorus.music.constants.LockscreenClockCustomColorKey
import pushkar.chorus.music.constants.LockscreenClockFaceEnabledKey
import pushkar.chorus.music.constants.LockscreenClockFontFamily
import pushkar.chorus.music.constants.LockscreenClockFontFamilyKey
import pushkar.chorus.music.constants.LockscreenClockFontStyle
import pushkar.chorus.music.constants.LockscreenClockFontStyleKey
import pushkar.chorus.music.constants.LockscreenClockHeightScaleKey
import pushkar.chorus.music.constants.LockscreenClockLetterSpacingKey
import pushkar.chorus.music.constants.LockscreenClockNumberWidthKey
import pushkar.chorus.music.constants.LockscreenClockScaleKey
import pushkar.chorus.music.constants.LockscreenClockSelectedCustomFontIdKey
import pushkar.chorus.music.constants.LockscreenClockShowDateKey
import pushkar.chorus.music.constants.LockscreenClockShowSecondsKey
import pushkar.chorus.music.constants.LockscreenClockStyle
import pushkar.chorus.music.constants.LockscreenClockStyleKey
import pushkar.chorus.music.constants.LockscreenClockVerticalOffsetKey
import pushkar.chorus.music.constants.LockscreenClockWidthScaleKey
import pushkar.chorus.music.constants.LockscreenImportedFontsJsonKey
import pushkar.chorus.music.constants.LockscreenIosAodDimIntensityKey
import pushkar.chorus.music.constants.LockscreenIosClockHeightScaleKey
import pushkar.chorus.music.constants.LockscreenIosClockNumberWidthKey
import pushkar.chorus.music.constants.LockscreenIosClockScaleKey
import pushkar.chorus.music.constants.LockscreenIosClockSpacingKey
import pushkar.chorus.music.constants.LockscreenIosClockWidthScaleKey
import pushkar.chorus.music.constants.LockscreenPlayerEnabledKey
import pushkar.chorus.music.constants.LockscreenPlayerStyle
import pushkar.chorus.music.constants.LockscreenPlayerStyleKey
import pushkar.chorus.music.constants.LockscreenPocketModeKey
import pushkar.chorus.music.ui.component.ColorPickerDialog
import pushkar.chorus.music.ui.component.EnumDialog
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.player.LocalChromeSoftened
import pushkar.chorus.music.ui.player.LocalDefaultChrome
import pushkar.chorus.music.ui.screens.lockscreen.ChorusClockFaceRegistry
import pushkar.chorus.music.ui.screens.lockscreen.ChorusClockFaceRenderer
import pushkar.chorus.music.ui.screens.lockscreen.ImportedLockscreenFont
import pushkar.chorus.music.ui.screens.lockscreen.LockscreenArtworkPalette
import pushkar.chorus.music.ui.screens.lockscreen.LockscreenClock
import pushkar.chorus.music.ui.player.HERO_FADE_FRACTION
import pushkar.chorus.music.ui.player.artworkBottomFade
import pushkar.chorus.music.ui.screens.lockscreen.LockscreenCustomFontStore
import pushkar.chorus.music.ui.screens.lockscreen.LockscreenFontRegistry
import pushkar.chorus.music.ui.screens.lockscreen.LockscreenPlayerTemplateCard
import pushkar.chorus.music.ui.screens.lockscreen.PureAmoledAodPlaybar
import pushkar.chorus.music.ui.screens.lockscreen.computeIosAodDimMetrics
import pushkar.chorus.music.ui.screens.lockscreen.rememberLockscreenPalette
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class LockscreenPreviewMode {
    LOCKSCREEN,
    AOD,
}

private enum class CustomiserFocusMode {
    CLOCK,
    PLAYER_AOD,
}

private enum class ClockDimensionOption(val label: String) {
    HEIGHT("Height"),
    WIDTH("Width"),
    SPACING("Spacing"),
    NUMBER_WIDTH("Number Width"),
}

private val AodTimeoutOptions = listOf(15, 30, 60, 120, 0)

private val MiuiClockFaceVariants: List<Pair<ClockFaceStyle, String>> = listOf(
    ClockFaceStyle.EDITORIAL_STAGGERED_SERIF to "MIUI - 1",
    ClockFaceStyle.GIANT_STACK_SOLID_SPLIT to "MIUI - 2",
    ClockFaceStyle.GIANT_STACK_HYBRID_SPLIT to "MIUI - 3",
    ClockFaceStyle.SERIF_SPACED_INLINE to "MIUI - 4",
    ClockFaceStyle.STACKED_DATE_SPLIT to "MIUI - 5",
    ClockFaceStyle.TALL_OUTLINE to "MIUI - 6",
    ClockFaceStyle.TALL_SOLID to "MIUI - 7",
    ClockFaceStyle.VERTICAL_STACK_CONDENSED to "MIUI - 8",
    ClockFaceStyle.SPLIT_HALF_FILL to "MIUI - 9",
    ClockFaceStyle.DUAL_TONE_SOLID to "MIUI - 10",
    ClockFaceStyle.GIANT_STACK_OUTLINE_SPLIT to "MIUI - 11",
    ClockFaceStyle.ULTRA_TALL_MONO to "MIUI - 12",
)

private val MiuiClockFaceLabelByStyle: Map<ClockFaceStyle, String> = MiuiClockFaceVariants.toMap()

private val MiuiClockFaceStyleSet: Set<ClockFaceStyle> = MiuiClockFaceLabelByStyle.keys

private val DefaultMiuiClockFace: ClockFaceStyle = ClockFaceStyle.EDITORIAL_STAGGERED_SERIF

private sealed interface NothingClockVariant {
    val key: String
    val label: String

    data object Classic : NothingClockVariant {
        override val key: String = "NOTHING_CLASSIC"
        override val label: String = "Nothing - 1"
    }

    data class Face(val style: ClockFaceStyle, override val label: String) : NothingClockVariant {
        override val key: String = style.name
    }
}

private val NothingClockFaceVariants: List<NothingClockVariant> = listOf(
    NothingClockVariant.Classic,
    NothingClockVariant.Face(ClockFaceStyle.NOTHING_DOT_TWO_TONE, "Nothing - 2"),
    NothingClockVariant.Face(ClockFaceStyle.NOTHING_RADIAL_ANALOG, "Nothing - 3"),
    NothingClockVariant.Face(ClockFaceStyle.NOTHING_SEGMENT_GRID, "Nothing - 4"),
    NothingClockVariant.Face(ClockFaceStyle.NOTHING_NDOT_META, "Nothing - 5"),
    NothingClockVariant.Face(ClockFaceStyle.NOTHING_WIDE_CYBER, "Nothing - 6"),
    NothingClockVariant.Face(ClockFaceStyle.NOTHING_ANGULAR_WIREFRAME, "Nothing - 7"),
    NothingClockVariant.Face(ClockFaceStyle.NOTHING_PIXEL_ROUNDED, "Nothing - 8"),
)

private val NothingClockFaceLabelByStyle: Map<ClockFaceStyle, String> = NothingClockFaceVariants
    .filterIsInstance<NothingClockVariant.Face>()
    .associate { it.style to it.label }

private val NothingClockFaceStyleSet: Set<ClockFaceStyle> = NothingClockFaceLabelByStyle.keys

private sealed interface FamilyClockVariant {
    val key: String
    val label: String

    data class Classic(
        override val key: String,
        override val label: String,
        val style: LockscreenClockStyle,
    ) : FamilyClockVariant

    data class Face(
        val style: ClockFaceStyle,
        override val label: String,
    ) : FamilyClockVariant {
        override val key: String = style.name
    }
}

private val PixelClockFaceVariants: List<FamilyClockVariant> = listOf(
    FamilyClockVariant.Classic("PIXEL_CLASSIC", "Pixel - 1", LockscreenClockStyle.PIXEL),
    FamilyClockVariant.Face(ClockFaceStyle.PIXEL_SQUIRCLE_DUAL, "Pixel - 2"),
    FamilyClockVariant.Face(ClockFaceStyle.PIXEL_STICKER_LIME, "Pixel - 3"),
    FamilyClockVariant.Face(ClockFaceStyle.PIXEL_STACKED_CONDENSED_DAY, "Pixel - 4"),
    FamilyClockVariant.Face(ClockFaceStyle.PIXEL_FRAMED_AMPM, "Pixel - 5"),
    FamilyClockVariant.Face(ClockFaceStyle.PIXEL_CAPSULE_PILL, "Pixel - 6"),
    FamilyClockVariant.Face(ClockFaceStyle.PIXEL_TELEMETRY_PILL, "Pixel - 7"),
    FamilyClockVariant.Face(ClockFaceStyle.PIXEL_SCALLOPED_CHECK, "Pixel - 8"),
)

private val PixelClockFaceLabelByStyle: Map<ClockFaceStyle, String> = PixelClockFaceVariants
    .filterIsInstance<FamilyClockVariant.Face>()
    .associate { it.style to it.label }

private val PixelClockFaceStyleSet: Set<ClockFaceStyle> = PixelClockFaceLabelByStyle.keys

private val OneUiClockFaceVariants: List<FamilyClockVariant> = listOf(
    FamilyClockVariant.Classic("ONEUI_CLASSIC", "One UI - 1", LockscreenClockStyle.ONE_UI),
    FamilyClockVariant.Face(ClockFaceStyle.ONEUI_CONDENSED_VERTICAL, "One UI - 2"),
    FamilyClockVariant.Face(ClockFaceStyle.ONEUI_OUTLINE_GRADIENT_STACK, "One UI - 3"),
    FamilyClockVariant.Face(ClockFaceStyle.ONEUI_OUTLINE_GRADIENT_INLINE, "One UI - 4"),
    FamilyClockVariant.Face(ClockFaceStyle.ONEUI_DOT_CENTER_STACK, "One UI - 5"),
    FamilyClockVariant.Face(ClockFaceStyle.ONEUI_THIN_CLEAN_STACK, "One UI - 6"),
    FamilyClockVariant.Face(ClockFaceStyle.ONEUI_FRAMED_SPLIT, "One UI - 7"),
    FamilyClockVariant.Face(ClockFaceStyle.ONEUI_WORD_CLOCK, "One UI - 8"),
    FamilyClockVariant.Face(ClockFaceStyle.ONEUI_ROTATED_SIDE_RAIL, "One UI - 9"),
)

private val OneUiClockFaceLabelByStyle: Map<ClockFaceStyle, String> = OneUiClockFaceVariants
    .filterIsInstance<FamilyClockVariant.Face>()
    .associate { it.style to it.label }

private val OneUiClockFaceStyleSet: Set<ClockFaceStyle> = OneUiClockFaceLabelByStyle.keys

private val MoreClockFaceVariants: List<FamilyClockVariant> = listOf(
    FamilyClockVariant.Face(ClockFaceStyle.EXP_TICK_DIAL_LIME, "More - 1"),
    FamilyClockVariant.Face(ClockFaceStyle.EXP_RADIAL_CONCENTRIC, "More - 2"),
    FamilyClockVariant.Face(ClockFaceStyle.EXP_RADIAL_SPIRAL, "More - 3"),
    FamilyClockVariant.Face(ClockFaceStyle.EXP_ORBITAL_RINGS, "More - 4"),
    FamilyClockVariant.Face(ClockFaceStyle.EXP_SCRAMBLED_ANALOG, "More - 5"),
    FamilyClockVariant.Face(ClockFaceStyle.EXP_LINE_AXIS_DATE, "More - 6"),
    FamilyClockVariant.Face(ClockFaceStyle.EXP_ARC_TICK_RING, "More - 7"),
    FamilyClockVariant.Face(ClockFaceStyle.EXP_HORIZON_HANDS, "More - 8"),
    FamilyClockVariant.Face(ClockFaceStyle.EXP_HEART_SEPARATOR, "More - 9"),
    FamilyClockVariant.Face(ClockFaceStyle.EXP_FLIP_OUTLINE, "More - 10"),
)

private val MoreClockFaceLabelByStyle: Map<ClockFaceStyle, String> = MoreClockFaceVariants
    .filterIsInstance<FamilyClockVariant.Face>()
    .associate { it.style to it.label }

private val MoreClockFaceStyleSet: Set<ClockFaceStyle> = MoreClockFaceLabelByStyle.keys

private val DefaultMoreClockFace: ClockFaceStyle = ClockFaceStyle.EXP_TICK_DIAL_LIME

private val PlayerAodSearchKeys = setOf(
    "Lock screen player",
    "Player Style",
    "Lock screen player style",
    "Artwork blur",
    "Background dim",
    "Always-On Display (AOD)",
    "AOD style",
    "AOD artwork dimness",
    "AOD element colors",
    "AOD idle timeout",
    "Pocket mode",
)

private val AllLockscreenPreferenceKeys: List<Preferences.Key<*>> = listOf(
    LockscreenPlayerEnabledKey,
    LockscreenPlayerStyleKey,
    LockscreenClockStyleKey,
    LockscreenClockFaceEnabledKey,
    ClockFaceStyleKey,
    LockscreenIosClockHeightScaleKey,
    LockscreenIosClockWidthScaleKey,
    LockscreenIosClockSpacingKey,
    LockscreenIosClockScaleKey,
    LockscreenIosClockNumberWidthKey,
    LockscreenClockFontFamilyKey,
    LockscreenClockFontStyleKey,
    LockscreenClockScaleKey,
    LockscreenClockHeightScaleKey,
    LockscreenClockWidthScaleKey,
    LockscreenClockLetterSpacingKey,
    LockscreenClockNumberWidthKey,
    LockscreenClockSelectedCustomFontIdKey,
    LockscreenImportedFontsJsonKey,
    LockscreenClockColorModeKey,
    LockscreenClockCustomColorKey,
    LockscreenClockAlignmentKey,
    LockscreenClockVerticalOffsetKey,
    LockscreenClockShowDateKey,
    LockscreenClockShowSecondsKey,
    LockscreenArtworkBlurKey,
    LockscreenArtworkDimKey,
    LockscreenAodEnabledKey,
    LockscreenAodTimeoutSecondsKey,
    LockscreenAodStyleKey,
    LockscreenAodColorModeKey,
    LockscreenIosAodDimIntensityKey,
    LockscreenPocketModeKey,
)

private fun formatAodTimeout(seconds: Int): String = when (seconds) {
    0 -> "Manual only — not recommended"
    else -> "${seconds}s idle"
}

@Composable
fun LockscreenSettings(
    navController: NavController,
    @Suppress("UNUSED_PARAMETER") scrollBehavior: TopAppBarScrollBehavior,
    highlightKey: String? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasOverlayPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else true
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Settings.canDrawOverlays(context)
                } else true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current

    // Snapshot pre-session preferences so Cancel cleanly reverts any edits made in this session
    var initialPrefsSnapshot by remember { mutableStateOf<Map<Preferences.Key<*>, Any?>?>(null) }
    LaunchedEffect(Unit) {
        val prefs = context.dataStore.data.first()
        initialPrefsSnapshot = AllLockscreenPreferenceKeys.associateWith { prefs[it] }
    }

    val (lockscreenEnabled, onLockscreenEnabledChange) = rememberPreference(
        LockscreenPlayerEnabledKey,
        defaultValue = false,
    )
    val (rawPlayerStyle, onPlayerStyleChange) = rememberEnumPreference(
        LockscreenPlayerStyleKey,
        defaultValue = LockscreenPlayerStyle.ONE_UI,
    )
    val playerStyle = rawPlayerStyle.normalizedTemplate()

    val (clockStyle, onClockStyleChange) = rememberEnumPreference(
        LockscreenClockStyleKey,
        defaultValue = LockscreenClockStyle.IOS,
    )
    val (clockFaceEnabled, onClockFaceEnabledChange) = rememberPreference(
        LockscreenClockFaceEnabledKey,
        defaultValue = false,
    )
    val (clockFaceStyle, onClockFaceStyleChange) = rememberEnumPreference(
        ClockFaceStyleKey,
        defaultValue = ClockFaceStyle.EDITORIAL_STAGGERED_SERIF,
    )
    val (iosHeightScale, onIosHeightScaleChange) = rememberPreference(
        LockscreenIosClockHeightScaleKey,
        defaultValue = 1.60f,
    )
    val (iosWidthScale, onIosWidthScaleChange) = rememberPreference(
        LockscreenIosClockWidthScaleKey,
        defaultValue = 1.50f,
    )
    val (iosSpacingSp, onIosSpacingChange) = rememberPreference(
        LockscreenIosClockSpacingKey,
        defaultValue = -6.0f,
    )
    val (iosScale, _) = rememberPreference(
        LockscreenIosClockScaleKey,
        defaultValue = 1.0f,
    )
    val (iosNumberWidth, onIosNumberWidthChange) = rememberPreference(
        LockscreenIosClockNumberWidthKey,
        defaultValue = 1.45f,
    )
    val (clockFontFamily, onClockFontFamilyChange) = rememberEnumPreference(
        LockscreenClockFontFamilyKey,
        defaultValue = LockscreenClockFontFamily.SYSTEM,
    )
    val (clockFontStyle, _) = rememberEnumPreference(
        LockscreenClockFontStyleKey,
        defaultValue = LockscreenClockFontStyle.BOLD,
    )
    val (clockScale, _) = rememberPreference(
        LockscreenClockScaleKey,
        defaultValue = 1.0f,
    )
    val (clockHeightScale, onClockHeightScaleChange) = rememberPreference(
        LockscreenClockHeightScaleKey,
        defaultValue = 1.0f,
    )
    val (clockWidthScale, onClockWidthScaleChange) = rememberPreference(
        LockscreenClockWidthScaleKey,
        defaultValue = 1.0f,
    )
    val (clockLetterSpacing, onClockLetterSpacingChange) = rememberPreference(
        LockscreenClockLetterSpacingKey,
        defaultValue = 0f,
    )
    val (clockNumberWidth, onClockNumberWidthChange) = rememberPreference(
        LockscreenClockNumberWidthKey,
        defaultValue = 1.0f,
    )
    val (clockColorMode, onClockColorModeChange) = rememberEnumPreference(
        LockscreenClockColorModeKey,
        defaultValue = LockscreenClockColorMode.ALBUM_ART_DYNAMIC,
    )
    val (clockCustomColorInt, onClockCustomColorChange) = rememberPreference(
        LockscreenClockCustomColorKey,
        defaultValue = 0xFFFFFFFF.toInt(),
    )
    val (clockAlignment, onClockAlignmentChange) = rememberEnumPreference(
        LockscreenClockAlignmentKey,
        defaultValue = LockscreenClockAlignment.CENTER,
    )
    val (clockVerticalOffset, onClockVerticalOffsetChange) = rememberPreference(
        LockscreenClockVerticalOffsetKey,
        defaultValue = 0f,
    )
    val (clockShowDate, onClockShowDateChange) = rememberPreference(
        LockscreenClockShowDateKey,
        defaultValue = true,
    )
    val (clockShowSeconds, onClockShowSecondsChange) = rememberPreference(
        LockscreenClockShowSecondsKey,
        defaultValue = false,
    )

    val (artworkBlur, onArtworkBlurChange) = rememberPreference(
        LockscreenArtworkBlurKey,
        defaultValue = 0.04f,
    )
    var isDraggingArtworkBlur by remember { mutableStateOf(false) }
    var draftArtworkBlur by remember { mutableFloatStateOf(artworkBlur) }
    LaunchedEffect(artworkBlur, isDraggingArtworkBlur) {
        if (!isDraggingArtworkBlur) {
            draftArtworkBlur = artworkBlur
        }
    }
    val (artworkDim, onArtworkDimChange) = rememberPreference(
        LockscreenArtworkDimKey,
        defaultValue = 0.40f,
    )

    val (aodEnabled, onAodEnabledChange) = rememberPreference(
        LockscreenAodEnabledKey,
        defaultValue = false,
    )
    val (aodTimeoutSeconds, onAodTimeoutChange) = rememberPreference(
        LockscreenAodTimeoutSecondsKey,
        defaultValue = 30,
    )
    val (aodStyle, onAodStyleChange) = rememberEnumPreference(
        LockscreenAodStyleKey,
        defaultValue = LockscreenAodStyle.IOS_DIMMED,
    )
    val (aodColorMode, onAodColorModeChange) = rememberEnumPreference(
        LockscreenAodColorModeKey,
        defaultValue = LockscreenAodColorMode.ALBUM_COLORED,
    )
    val (iosAodDimIntensity, onIosAodDimIntensityChange) = rememberPreference(
        LockscreenIosAodDimIntensityKey,
        defaultValue = 0.80f,
    )
    val (pocketModeEnabled, onPocketModeEnabledChange) = rememberPreference(
        LockscreenPocketModeKey,
        defaultValue = true,
    )
    val (importedFontsJson, onImportedFontsJsonChange) = rememberPreference(
        LockscreenImportedFontsJsonKey,
        defaultValue = "",
    )
    val (selectedCustomFontId, onSelectedCustomFontIdChange) = rememberPreference(
        LockscreenClockSelectedCustomFontIdKey,
        defaultValue = "",
    )
    val importedFonts = remember(importedFontsJson) {
        LockscreenCustomFontStore.parseImportedFonts(importedFontsJson)
    }

    var importFontError by rememberSaveable { mutableStateOf<String?>(null) }
    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val result = LockscreenCustomFontStore.importTtfFromUri(context, pickedUri)
            result.onSuccess { newFont ->
                val updated = importedFonts + newFont
                onImportedFontsJsonChange(LockscreenCustomFontStore.serializeImportedFonts(updated))
                onSelectedCustomFontIdChange(newFont.id)
                if (clockStyle != LockscreenClockStyle.CUSTOM) {
                    onClockStyleChange(LockscreenClockStyle.CUSTOM)
                }
                importFontError = null
            }.onFailure { err ->
                importFontError = err.message ?: "Selected file is not a valid .ttf font."
            }
        }
    }

    var previewMode by rememberSaveable { mutableStateOf(LockscreenPreviewMode.LOCKSCREEN) }
    var focusMode by rememberSaveable {
        mutableStateOf(
            if (highlightKey != null && highlightKey in PlayerAodSearchKeys) {
                CustomiserFocusMode.PLAYER_AOD
            } else {
                CustomiserFocusMode.CLOCK
            }
        )
    }
    val clockScrollState = rememberScrollState()
    val playerAodScrollState = rememberScrollState()
    val scrollState = if (focusMode == CustomiserFocusMode.CLOCK) {
        clockScrollState
    } else {
        playerAodScrollState
    }
    var previewPlaying by remember { mutableStateOf(true) }
    var previewLiked by remember { mutableStateOf(false) }
    var previewShuffle by remember { mutableStateOf(false) }
    var previewRepeat by remember { mutableStateOf(Player.REPEAT_MODE_OFF) }
    var previewPosition by remember { mutableLongStateOf(102_000L) }
    var dragPosition by remember { mutableStateOf<Long?>(null) }
    var isFullPreviewHeld by remember { mutableStateOf(false) }
    var showUnsavedDialog by rememberSaveable { mutableStateOf(false) }
    var customiseFontRowExpanded by rememberSaveable {
        mutableStateOf(!clockFaceEnabled && clockStyle == LockscreenClockStyle.CUSTOM)
    }
    var expandedDimension by rememberSaveable {
        mutableStateOf<ClockDimensionOption?>(
            when (highlightKey) {
                "Height" -> ClockDimensionOption.HEIGHT
                "Width" -> ClockDimensionOption.WIDTH
                "Spacing" -> ClockDimensionOption.SPACING
                "Number Width" -> ClockDimensionOption.NUMBER_WIDTH
                else -> null
            }
        )
    }

    var showPlayerStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showLockscreenBgThemeDialog by rememberSaveable { mutableStateOf(false) }
    val (lockscreenBgTheme, onLockscreenBgThemeChange) = rememberEnumPreference(
        pushkar.chorus.music.constants.LockscreenPlayerThemeKey,
        defaultValue = pushkar.chorus.music.constants.SurfaceBackdropTheme.MATCH_PLAYER,
    )
    var showColorModeDialog by rememberSaveable { mutableStateOf(false) }
    var showCustomColorPicker by rememberSaveable { mutableStateOf(false) }
    var showAlignmentDialog by rememberSaveable { mutableStateOf(false) }
    var showAodStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showAodColorModeDialog by rememberSaveable { mutableStateOf(false) }
    var showAodTimeoutDialog by rememberSaveable { mutableStateOf(false) }

    val mediaMetadataFlow = remember(playerConnection) {
        playerConnection?.mediaMetadata ?: kotlinx.coroutines.flow.flowOf(null)
    }
    val mediaMetadata by mediaMetadataFlow.collectAsState(initial = null)
    val livePlayingFlow = remember(playerConnection) {
        playerConnection?.isPlaying ?: kotlinx.coroutines.flow.flowOf(false)
    }
    val liveIsPlaying by livePlayingFlow.collectAsState(initial = false)
    val liveShuffleFlow = remember(playerConnection) {
        playerConnection?.shuffleModeEnabled ?: kotlinx.coroutines.flow.flowOf(false)
    }
    val liveShuffleMode by liveShuffleFlow.collectAsState(initial = false)
    val liveRepeatFlow = remember(playerConnection) {
        playerConnection?.repeatMode ?: kotlinx.coroutines.flow.flowOf(Player.REPEAT_MODE_OFF)
    }
    val liveRepeatMode by liveRepeatFlow.collectAsState(initial = Player.REPEAT_MODE_OFF)
    val currentSongFlow = remember(playerConnection) {
        playerConnection?.currentSong ?: kotlinx.coroutines.flow.flowOf(null)
    }
    val currentSong by currentSongFlow.collectAsState(initial = null)

    val hasLiveTrack = mediaMetadata != null && playerConnection != null
    val isPreviewDimmedAod =
        previewMode == LockscreenPreviewMode.AOD && aodStyle == LockscreenAodStyle.IOS_DIMMED
    var livePosition by remember { mutableLongStateOf(0L) }
    var liveDuration by remember { mutableLongStateOf(0L) }

    LaunchedEffect(playerConnection, mediaMetadata?.id, liveIsPlaying, isPreviewDimmedAod) {
        val conn = playerConnection
        if (conn != null && mediaMetadata != null) {
            while (isActive) {
                livePosition = conn.player.currentPosition
                liveDuration = conn.player.duration
                delay(if (isPreviewDimmedAod) 5_000L else 500L)
            }
        }
    }

    val effectiveIsPlaying = if (hasLiveTrack) liveIsPlaying else previewPlaying
    val effectiveIsLiked = if (hasLiveTrack) currentSong?.song?.liked == true else previewLiked
    val effectiveShuffleMode = if (hasLiveTrack) liveShuffleMode else previewShuffle
    val effectiveRepeatMode = if (hasLiveTrack) liveRepeatMode else previewRepeat
    val effectiveDuration = if (hasLiveTrack) liveDuration else 236_000L
    val effectivePosition = dragPosition ?: if (hasLiveTrack) livePosition else previewPosition

    var previewPaletteReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(220L)
        previewPaletteReady = true
    }
    val lockscreenPalette = rememberLockscreenPalette(
        trackId = if (previewPaletteReady) mediaMetadata?.id else null,
        artworkUrl = if (previewPaletteReady) mediaMetadata?.thumbnailUrl else null,
    )

    val currentPrefs by context.dataStore.data.collectAsState(initial = null)
    val hasUnsavedChanges = remember(initialPrefsSnapshot, currentPrefs) {
        val initial = initialPrefsSnapshot ?: return@remember false
        val current = currentPrefs ?: return@remember false
        AllLockscreenPreferenceKeys.any { key -> initial[key] != current[key] }
    }

    val cancelAndRevert: () -> Unit = {
        val snapshot = initialPrefsSnapshot
        if (snapshot != null) {
            coroutineScope.launch {
                context.dataStore.edit { mutablePrefs ->
                    snapshot.forEach { (key, savedValue) ->
                        @Suppress("UNCHECKED_CAST")
                        val typedKey = key as Preferences.Key<Any>
                        if (savedValue != null) {
                            mutablePrefs[typedKey] = savedValue
                        } else {
                            mutablePrefs.remove(typedKey)
                        }
                    }
                }
                navController.navigateUp()
            }
        } else {
            navController.navigateUp()
        }
    }

    val handleAttemptExit: () -> Unit = {
        if (hasUnsavedChanges) {
            showUnsavedDialog = true
        } else {
            navController.navigateUp()
        }
    }

    if (showPlayerStyleDialog) {
        EnumDialog(
            onDismiss = { showPlayerStyleDialog = false },
            onSelect = {
                onPlayerStyleChange(it)
                showPlayerStyleDialog = false
            },
            title = "Player Style",
            current = playerStyle,
            values = LockscreenPlayerStyle.selectableTemplates,
            valueText = { it.displayName }
        )
    }

    if (showLockscreenBgThemeDialog && !MaterialTheme.isNothingTheme) {
        EnumDialog(
            onDismiss = { showLockscreenBgThemeDialog = false },
            onSelect = {
                onLockscreenBgThemeChange(it)
                showLockscreenBgThemeDialog = false
            },
            title = "Background style",
            current = lockscreenBgTheme,
            values = pushkar.chorus.music.constants.SurfaceBackdropTheme.entries,
            valueText = {
                when (it) {
                    pushkar.chorus.music.constants.SurfaceBackdropTheme.MATCH_PLAYER -> "Match player"
                    pushkar.chorus.music.constants.SurfaceBackdropTheme.MESH -> "Mesh (Default)"
                    pushkar.chorus.music.constants.SurfaceBackdropTheme.LIVING_MESH -> "Living Mesh"
                    pushkar.chorus.music.constants.SurfaceBackdropTheme.LEGACY -> "Legacy Blobs"
                    pushkar.chorus.music.constants.SurfaceBackdropTheme.SIMPLE -> "Simple Blur"
                }
            },
        )
    }

    if (showColorModeDialog) {
        EnumDialog(
            onDismiss = { showColorModeDialog = false },
            onSelect = {
                onClockColorModeChange(it)
                showColorModeDialog = false
            },
            title = "Clock color mode",
            current = clockColorMode,
            values = LockscreenClockColorMode.entries,
            valueText = { it.displayName }
        )
    }

    if (showCustomColorPicker) {
        ColorPickerDialog(
            initialColor = Color(clockCustomColorInt),
            title = "Clock accent color",
            onDismiss = { showCustomColorPicker = false },
            onConfirm = { picked ->
                onClockCustomColorChange(picked.toArgb())
                showCustomColorPicker = false
            },
            defaultColor = Color.White
        )
    }

    if (showAlignmentDialog) {
        EnumDialog(
            onDismiss = { showAlignmentDialog = false },
            onSelect = {
                onClockAlignmentChange(it)
                showAlignmentDialog = false
            },
            title = "Clock alignment",
            current = clockAlignment,
            values = LockscreenClockAlignment.entries,
            valueText = { it.displayName }
        )
    }

    if (showAodStyleDialog) {
        EnumDialog(
            onDismiss = { showAodStyleDialog = false },
            onSelect = {
                onAodStyleChange(it)
                showAodStyleDialog = false
            },
            title = "AOD style",
            current = aodStyle,
            values = LockscreenAodStyle.entries,
            valueText = { it.displayName }
        )
    }

    if (showAodColorModeDialog) {
        EnumDialog(
            onDismiss = { showAodColorModeDialog = false },
            onSelect = {
                onAodColorModeChange(it)
                showAodColorModeDialog = false
            },
            title = "AOD element colors",
            current = aodColorMode,
            values = LockscreenAodColorMode.entries,
            valueText = { it.displayName }
        )
    }

    if (showAodTimeoutDialog) {
        EnumDialog(
            onDismiss = { showAodTimeoutDialog = false },
            onSelect = {
                onAodTimeoutChange(it)
                showAodTimeoutDialog = false
            },
            title = "AOD idle timeout",
            current = aodTimeoutSeconds,
            values = AodTimeoutOptions,
            valueText = { formatAodTimeout(it) }
        )
    }

    importFontError?.let { errorMsg ->
        AlertDialog(
            onDismissRequest = { importFontError = null },
            title = { Text("Font Import Failed") },
            text = { Text(errorMsg) },
            confirmButton = {
                TextButton(onClick = { importFontError = null }) {
                    Text("OK")
                }
            }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(pushkar.chorus.music.ui.theme.pageContainerColor()),
    ) {
        val isIosClockActive = !clockFaceEnabled && (clockStyle == LockscreenClockStyle.IOS)
        val persistedHeight = if (isIosClockActive) iosHeightScale else clockHeightScale
        val persistedWidth = if (isIosClockActive) iosWidthScale else clockWidthScale
        val persistedSpacing = if (isIosClockActive) iosSpacingSp else clockLetterSpacing
        val persistedNumberWidth = if (isIosClockActive) iosNumberWidth else clockNumberWidth

        var activeDragDimension by remember { mutableStateOf<ClockDimensionOption?>(null) }
        var draftHeight by remember(isIosClockActive) { mutableFloatStateOf(persistedHeight) }
        var draftWidth by remember(isIosClockActive) { mutableFloatStateOf(persistedWidth) }
        var draftSpacing by remember(isIosClockActive) { mutableFloatStateOf(persistedSpacing) }
        var draftNumberWidth by remember(isIosClockActive) { mutableFloatStateOf(persistedNumberWidth) }

        LaunchedEffect(persistedHeight, activeDragDimension, isIosClockActive) {
            if (activeDragDimension != ClockDimensionOption.HEIGHT) {
                draftHeight = persistedHeight
            }
        }
        LaunchedEffect(persistedWidth, activeDragDimension, isIosClockActive) {
            if (activeDragDimension != ClockDimensionOption.WIDTH) {
                draftWidth = persistedWidth
            }
        }
        LaunchedEffect(persistedSpacing, activeDragDimension, isIosClockActive) {
            if (activeDragDimension != ClockDimensionOption.SPACING) {
                draftSpacing = persistedSpacing
            }
        }
        LaunchedEffect(persistedNumberWidth, activeDragDimension, isIosClockActive) {
            if (activeDragDimension != ClockDimensionOption.NUMBER_WIDTH) {
                draftNumberWidth = persistedNumberWidth
            }
        }
        LaunchedEffect(expandedDimension, isIosClockActive) {
            activeDragDimension = null
        }

        val liveIosHeight = if (isIosClockActive) draftHeight else iosHeightScale
        val liveIosWidth = if (isIosClockActive) draftWidth else iosWidthScale
        val liveIosSpacing = if (isIosClockActive) draftSpacing else iosSpacingSp
        val liveIosNumberWidth = if (isIosClockActive) draftNumberWidth else iosNumberWidth
        val liveClockHeight = if (!isIosClockActive) draftHeight else clockHeightScale
        val liveClockWidth = if (!isIosClockActive) draftWidth else clockWidthScale
        val liveClockSpacing = if (!isIosClockActive) draftSpacing else clockLetterSpacing
        val liveClockNumberWidth = if (!isIosClockActive) draftNumberWidth else clockNumberWidth

        val baseSheetFraction = if (focusMode == CustomiserFocusMode.CLOCK) 0.56f else 0.58f
        val canvasHeightFraction by animateFloatAsState(
            targetValue = if (isFullPreviewHeld) 1.0f else (1f - baseSheetFraction),
            animationSpec = tween(durationMillis = pushkar.chorus.music.ui.theme.ChorusMotion.PAGE_DURATION_MS, easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide),
            label = "canvasHeightFraction",
        )
        val sheetCornerOverlap by animateDpAsState(
            targetValue = if (isFullPreviewHeld) 0.dp else 28.dp,
            animationSpec = tween(durationMillis = pushkar.chorus.music.ui.theme.ChorusMotion.PAGE_DURATION_MS, easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide),
            label = "sheetCornerOverlap",
        )

        // 1. Upper Live Lock-Screen Canvas (expands to 100% full-screen lock preview during 0.5s press-and-hold)
        Crossfade(
            targetState = previewMode,
            animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec,
            modifier = Modifier
                .fillMaxWidth()
                .height((maxHeight * canvasHeightFraction + sheetCornerOverlap).coerceAtMost(maxHeight))
                .align(Alignment.TopCenter),
            label = "lockscreenPreviewMode",
        ) { targetPreviewMode ->
            LockscreenCustomiserCanvas(
                modifier = Modifier.fillMaxSize(),
                previewMode = targetPreviewMode,
                onPreviewModeChange = { previewMode = it },
                focusMode = focusMode,
                onEnterClockFocus = { focusMode = CustomiserFocusMode.CLOCK },
                isFullPreviewHeld = isFullPreviewHeld,
                onFullPreviewHoldChange = { isFullPreviewHeld = it },
                previewPlaying = effectiveIsPlaying,
                isLiked = effectiveIsLiked,
                shuffleMode = effectiveShuffleMode,
                repeatMode = effectiveRepeatMode,
                position = effectivePosition,
                duration = effectiveDuration,
                onToggleLike = {
                    if (hasLiveTrack) playerConnection.toggleLike()
                    else previewLiked = !previewLiked
                },
                onSeekChange = { newPos -> dragPosition = newPos },
                onSeekFinish = {
                    val target = dragPosition ?: effectivePosition
                    if (hasLiveTrack) {
                        playerConnection.seekTo(target)
                    } else {
                        previewPosition = target
                    }
                    dragPosition = null
                },
                onToggleShuffle = {
                    if (hasLiveTrack) {
                        playerConnection.player.shuffleModeEnabled = !effectiveShuffleMode
                    } else {
                        previewShuffle = !previewShuffle
                    }
                },
                onPrevious = {
                    if (hasLiveTrack) playerConnection.seekToPrevious()
                    else previewPosition = 0L
                },
                onTogglePreviewPlaying = {
                    if (hasLiveTrack) playerConnection.togglePlayPause()
                    else previewPlaying = !previewPlaying
                },
                onNext = {
                    if (hasLiveTrack) playerConnection.seekToNext()
                    else previewPosition = 0L
                },
                onCycleRepeat = {
                    val nextMode = when (effectiveRepeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    if (hasLiveTrack) {
                        playerConnection.player.repeatMode = nextMode
                    } else {
                        previewRepeat = nextMode
                    }
                },
                trackTitle = mediaMetadata?.title ?: "Nothing playing",
                trackArtist = mediaMetadata?.artists?.joinToString(", ") { it.name }
                    ?.takeIf { it.isNotBlank() } ?: "Play a song to preview live",
                artworkUrl = mediaMetadata?.thumbnailUrl,
                palette = lockscreenPalette,
                clockStyle = clockStyle,
                clockFaceEnabled = clockFaceEnabled,
                clockFaceStyle = clockFaceStyle,
                iosLiquidGlass = true,
                iosHeightScale = liveIosHeight,
                iosWidthScale = liveIosWidth,
                iosSpacingSp = liveIosSpacing,
                iosScale = iosScale,
                iosNumberWidth = liveIosNumberWidth,
                clockFontFamily = clockFontFamily,
                clockFontStyle = clockFontStyle,
                clockScale = clockScale,
                clockHeightScale = liveClockHeight,
                clockWidthScale = liveClockWidth,
                clockLetterSpacing = liveClockSpacing,
                clockNumberWidth = liveClockNumberWidth,
                customSelectedFontId = selectedCustomFontId,
                importedFonts = importedFonts,
                clockColorMode = clockColorMode,
                clockCustomColor = Color(clockCustomColorInt),
                clockAlignment = clockAlignment,
                clockVerticalOffset = clockVerticalOffset,
                onClockVerticalOffsetDelta = { deltaDp ->
                    if (clockStyle == LockscreenClockStyle.CUSTOM) {
                        onClockVerticalOffsetChange((clockVerticalOffset + deltaDp).coerceIn(-24f, 48f))
                    }
                },
                clockShowDate = clockShowDate,
                clockShowSeconds = clockShowSeconds,
                playerStyle = playerStyle,
                artworkBlur = draftArtworkBlur,
                artworkDim = artworkDim,
                aodStyle = aodStyle,
                aodColorMode = aodColorMode,
                iosAodDimIntensity = iosAodDimIntensity,
                onCancel = handleAttemptExit,
                onDone = { navController.navigateUp() },
            )
        }

        // 2. Bottom Rounded Dark Customiser Sheet
        AnimatedVisibility(
            visible = !isFullPreviewHeld,
            enter = fadeIn(pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec) + slideInVertically(tween(pushkar.chorus.music.ui.theme.ChorusMotion.PAGE_DURATION_MS, easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide)) { it / 3 },
            exit = fadeOut(pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec) + slideOutVertically(tween(pushkar.chorus.music.ui.theme.ChorusMotion.PAGE_DURATION_MS, easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide)) { it / 3 },
            modifier = Modifier
                .fillMaxWidth()
                .height(maxHeight * baseSheetFraction)
                .align(Alignment.BottomCenter),
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)
                        )
                        .verticalScroll(scrollState)
                        .padding(top = 10.dp),
                ) {
                    // Sheet drag indicator
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
                    )

                    Spacer(Modifier.height(10.dp))

                    // Sheet header with clean Clock / Player & AOD focus selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (focusMode == CustomiserFocusMode.CLOCK) {
                                    "Clock face"
                                } else {
                                    "Player & AOD"
                                },
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (focusMode == CustomiserFocusMode.CLOCK) {
                                    if (MaterialTheme.isNothingTheme) {
                                        "Nothing OS"
                                    } else if (clockFaceEnabled) {
                                        val faceLabel = MiuiClockFaceLabelByStyle[clockFaceStyle]
                                            ?: NothingClockFaceLabelByStyle[clockFaceStyle]
                                            ?: PixelClockFaceLabelByStyle[clockFaceStyle]
                                            ?: OneUiClockFaceLabelByStyle[clockFaceStyle]
                                            ?: MoreClockFaceLabelByStyle[clockFaceStyle]
                                            ?: clockFaceStyle.displayName
                                        "$faceLabel · ${clockColorMode.displayName}"
                                    } else if (clockStyle == LockscreenClockStyle.CUSTOM) {
                                        val activeFontLabel = importedFonts
                                            .firstOrNull { it.id == selectedCustomFontId }
                                            ?.displayName ?: clockFontFamily.displayName
                                        "${clockStyle.displayName} · $activeFontLabel"
                                    } else {
                                        clockStyle.displayName
                                    }
                                } else {
                                    "${playerStyle.displayName} · ${aodStyle.displayName}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        // Mode switch capsule: matches ChipsRow spring morph & Nothing OS styling
                        val modeIsNothing = MaterialTheme.isNothingTheme
                        val modeNothingTokens = MaterialTheme.nothing
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (modeIsNothing) modeNothingTokens.surface1 else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.border(
                                1.dp,
                                if (modeIsNothing) modeNothingTokens.border else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                RoundedCornerShape(14.dp),
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                FocusPillTab(
                                    selected = focusMode == CustomiserFocusMode.CLOCK,
                                    label = "Clock",
                                    onClick = { focusMode = CustomiserFocusMode.CLOCK },
                                )
                                FocusPillTab(
                                    selected = focusMode == CustomiserFocusMode.PLAYER_AOD,
                                    label = "Player & AOD",
                                    onClick = { focusMode = CustomiserFocusMode.PLAYER_AOD },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Crossfade(
                        targetState = focusMode,
                        animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec,
                        label = "lockscreenSettingsFocus",
                    ) { targetFocusMode ->
                        val targetScrollState = if (targetFocusMode == CustomiserFocusMode.CLOCK) {
                            clockScrollState
                        } else {
                            playerAodScrollState
                        }
                        if (targetFocusMode == CustomiserFocusMode.CLOCK) {
                            if (MaterialTheme.isNothingTheme) {
                                val nothingTokens = MaterialTheme.nothing
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = nothingTokens.surface1,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 8.dp)
                                        .border(1.dp, nothingTokens.border, RoundedCornerShape(14.dp)),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "NOTHING OS CLOCK",
                                            style = pushkar.chorus.music.ui.theme.NothingTextStyles.monoBadge,
                                            color = nothingTokens.textPrimary,
                                        )
                                        Text(
                                            text = "Custom clock styles, fonts, and size controls are hidden while the Nothing OS theme is active.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = nothingTokens.textSecondary,
                                        )
                                    }
                                }
                            } else {
                            // === CLOCK ADJUSTMENT MODE (ONLY Clock Controls) ===
                            Column(modifier = Modifier.fillMaxWidth()) {
                            val isMiuiFamilySelected = clockFaceEnabled && clockFaceStyle in MiuiClockFaceStyleSet
                            val isMoreFamilySelected = clockFaceEnabled && clockFaceStyle in MoreClockFaceStyleSet
                            val isNothingFamilySelected = (!clockFaceEnabled && clockStyle == LockscreenClockStyle.NOTHING_OS) ||
                                (clockFaceEnabled && clockFaceStyle in NothingClockFaceStyleSet)
                            val isPixelFamilySelected = (!clockFaceEnabled && clockStyle == LockscreenClockStyle.PIXEL) ||
                                (clockFaceEnabled && clockFaceStyle in PixelClockFaceStyleSet)
                            val isOneUiFamilySelected = (!clockFaceEnabled && clockStyle == LockscreenClockStyle.ONE_UI) ||
                                (clockFaceEnabled && clockFaceStyle in OneUiClockFaceStyleSet)
                            val isCustomiseSelected = !clockFaceEnabled && clockStyle == LockscreenClockStyle.CUSTOM
                            val isAodPreviewMode = (previewMode == LockscreenPreviewMode.AOD)

                            ClockThemeThumbnailRow(
                                selectedStyle = if (clockFaceEnabled) null else clockStyle,
                                isMiuiSelected = isMiuiFamilySelected,
                                isMoreSelected = isMoreFamilySelected,
                                isNothingSelected = isNothingFamilySelected,
                                isPixelSelected = isPixelFamilySelected,
                                isOneUiSelected = isOneUiFamilySelected,
                                isCustomiseSelected = isCustomiseSelected,
                                palette = lockscreenPalette,
                                iosLiquidGlass = true,
                                clockColorMode = clockColorMode,
                                isAodPreview = isAodPreviewMode,
                                customFontFamily = clockFontFamily,
                                customSelectedFontId = selectedCustomFontId,
                                importedFonts = importedFonts,
                                customAccentColor = Color(clockCustomColorInt),
                                onSelectMiui = {
                                    onClockFaceEnabledChange(true)
                                    if (!isMiuiFamilySelected) {
                                        onClockFaceStyleChange(DefaultMiuiClockFace)
                                    }
                                    customiseFontRowExpanded = false
                                },
                                onSelectMore = {
                                    onClockFaceEnabledChange(true)
                                    if (!isMoreFamilySelected) {
                                        onClockFaceStyleChange(DefaultMoreClockFace)
                                    }
                                    customiseFontRowExpanded = false
                                },
                                onSelectStyle = { selected ->
                                    when (selected) {
                                        LockscreenClockStyle.NOTHING_OS -> {
                                            if (!isNothingFamilySelected) {
                                                onClockFaceEnabledChange(false)
                                                onClockStyleChange(LockscreenClockStyle.NOTHING_OS)
                                            }
                                            customiseFontRowExpanded = false
                                        }
                                        LockscreenClockStyle.PIXEL -> {
                                            if (!isPixelFamilySelected) {
                                                onClockFaceEnabledChange(false)
                                                onClockStyleChange(LockscreenClockStyle.PIXEL)
                                            }
                                            customiseFontRowExpanded = false
                                        }
                                        LockscreenClockStyle.ONE_UI -> {
                                            if (!isOneUiFamilySelected) {
                                                onClockFaceEnabledChange(false)
                                                onClockStyleChange(LockscreenClockStyle.ONE_UI)
                                            }
                                            customiseFontRowExpanded = false
                                        }
                                        LockscreenClockStyle.CUSTOM -> {
                                            onClockFaceEnabledChange(false)
                                            onClockStyleChange(LockscreenClockStyle.CUSTOM)
                                            customiseFontRowExpanded = true
                                        }
                                        LockscreenClockStyle.IOS -> {
                                            onClockFaceEnabledChange(false)
                                            onClockStyleChange(LockscreenClockStyle.IOS)
                                            customiseFontRowExpanded = false
                                        }
                                    }
                                },
                            )

                            // Expandable Nothing OS variant sub-option row (mutually exclusive with other families)
                            AnimatedVisibility(
                                visible = isNothingFamilySelected,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Spacer(Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Nothing styles",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (isAodPreviewMode) {
                                            Text(
                                                text = "AOD preview",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    NothingClockVariantRow(
                                        selectedClassic = !clockFaceEnabled && clockStyle == LockscreenClockStyle.NOTHING_OS,
                                        selectedFace = if (clockFaceEnabled && clockFaceStyle in NothingClockFaceStyleSet) clockFaceStyle else null,
                                        palette = lockscreenPalette,
                                        colorMode = clockColorMode,
                                        customAccentColor = Color(clockCustomColorInt),
                                        isAodPreview = isAodPreviewMode,
                                        onSelectVariant = { variant ->
                                            when (variant) {
                                                NothingClockVariant.Classic -> {
                                                    onClockFaceEnabledChange(false)
                                                    onClockStyleChange(LockscreenClockStyle.NOTHING_OS)
                                                }
                                                is NothingClockVariant.Face -> {
                                                    onClockFaceEnabledChange(true)
                                                    onClockFaceStyleChange(variant.style)
                                                }
                                            }
                                            customiseFontRowExpanded = false
                                        },
                                    )
                                }
                            }

                            // Expandable Pixel variant sub-option row
                            AnimatedVisibility(
                                visible = isPixelFamilySelected,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Spacer(Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Pixel styles",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (isAodPreviewMode) {
                                            Text(
                                                text = "AOD preview",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    FamilyClockVariantRow(
                                        variants = PixelClockFaceVariants,
                                        selectedClassic = !clockFaceEnabled && clockStyle == LockscreenClockStyle.PIXEL,
                                        selectedFace = if (clockFaceEnabled && clockFaceStyle in PixelClockFaceStyleSet) clockFaceStyle else null,
                                        palette = lockscreenPalette,
                                        colorMode = clockColorMode,
                                        customAccentColor = Color(clockCustomColorInt),
                                        customFontFamily = clockFontFamily,
                                        customSelectedFontId = selectedCustomFontId,
                                        importedFonts = importedFonts,
                                        isAodPreview = isAodPreviewMode,
                                        onSelectVariant = { variant ->
                                            when (variant) {
                                                is FamilyClockVariant.Classic -> {
                                                    onClockFaceEnabledChange(false)
                                                    onClockStyleChange(variant.style)
                                                }
                                                is FamilyClockVariant.Face -> {
                                                    onClockFaceEnabledChange(true)
                                                    onClockFaceStyleChange(variant.style)
                                                }
                                            }
                                            customiseFontRowExpanded = false
                                        },
                                    )
                                }
                            }

                            // Expandable One UI variant sub-option row
                            AnimatedVisibility(
                                visible = isOneUiFamilySelected,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Spacer(Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "One UI styles",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (isAodPreviewMode) {
                                            Text(
                                                text = "AOD preview",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    FamilyClockVariantRow(
                                        variants = OneUiClockFaceVariants,
                                        selectedClassic = !clockFaceEnabled && clockStyle == LockscreenClockStyle.ONE_UI,
                                        selectedFace = if (clockFaceEnabled && clockFaceStyle in OneUiClockFaceStyleSet) clockFaceStyle else null,
                                        palette = lockscreenPalette,
                                        colorMode = clockColorMode,
                                        customAccentColor = Color(clockCustomColorInt),
                                        customFontFamily = clockFontFamily,
                                        customSelectedFontId = selectedCustomFontId,
                                        importedFonts = importedFonts,
                                        isAodPreview = isAodPreviewMode,
                                        onSelectVariant = { variant ->
                                            when (variant) {
                                                is FamilyClockVariant.Classic -> {
                                                    onClockFaceEnabledChange(false)
                                                    onClockStyleChange(variant.style)
                                                }
                                                is FamilyClockVariant.Face -> {
                                                    onClockFaceEnabledChange(true)
                                                    onClockFaceStyleChange(variant.style)
                                                }
                                            }
                                            customiseFontRowExpanded = false
                                        },
                                    )
                                }
                            }

                            // Expandable More (experimental) variant sub-option row (mutually exclusive with other families)
                            AnimatedVisibility(
                                visible = isMoreFamilySelected,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Spacer(Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "More styles",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (isAodPreviewMode) {
                                            Text(
                                                text = "AOD preview",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    FamilyClockVariantRow(
                                        variants = MoreClockFaceVariants,
                                        selectedClassic = false,
                                        selectedFace = if (isMoreFamilySelected) clockFaceStyle else null,
                                        palette = lockscreenPalette,
                                        colorMode = clockColorMode,
                                        customAccentColor = Color(clockCustomColorInt),
                                        customFontFamily = clockFontFamily,
                                        customSelectedFontId = selectedCustomFontId,
                                        importedFonts = importedFonts,
                                        isAodPreview = isAodPreviewMode,
                                        onSelectVariant = { variant ->
                                            if (variant is FamilyClockVariant.Face) {
                                                onClockFaceEnabledChange(true)
                                                onClockFaceStyleChange(variant.style)
                                                customiseFontRowExpanded = false
                                            }
                                        },
                                    )
                                }
                            }

                            // Expandable MIUI variant sub-option row (auto-expanded when a MIUI face is persisted)
                            AnimatedVisibility(
                                visible = isMiuiFamilySelected,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Spacer(Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "MIUI styles",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (isAodPreviewMode) {
                                            Text(
                                                text = "AOD preview",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    MiuiClockVariantRow(
                                        selectedFace = if (isMiuiFamilySelected) clockFaceStyle else null,
                                        palette = lockscreenPalette,
                                        colorMode = clockColorMode,
                                        customAccentColor = Color(clockCustomColorInt),
                                        isAodPreview = isAodPreviewMode,
                                        onSelectFace = { selected ->
                                            onClockFaceEnabledChange(true)
                                            onClockFaceStyleChange(selected)
                                            customiseFontRowExpanded = false
                                        },
                                    )
                                }
                            }

                            // Expandable Secondary Font Row when "Customise" is active
                            AnimatedVisibility(
                                visible = customiseFontRowExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = "Custom fonts",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    CustomFontThumbnailRow(
                                        selectedFont = clockFontFamily,
                                        selectedCustomFontId = selectedCustomFontId,
                                        importedFonts = importedFonts,
                                        accentColor = when (clockColorMode) {
                                            LockscreenClockColorMode.ALBUM_ART_DYNAMIC -> lockscreenPalette.lightVibrant
                                            LockscreenClockColorMode.WHITE -> Color.White
                                            LockscreenClockColorMode.CUSTOM -> Color(clockCustomColorInt)
                                        },
                                        onImportTtfClick = {
                                            fontPickerLauncher.launch(
                                                arrayOf(
                                                    "font/ttf",
                                                    "application/x-font-ttf",
                                                    "application/font-sfnt",
                                                    "*/*",
                                                )
                                            )
                                        },
                                        onSelectImportedFont = { chosen ->
                                            onSelectedCustomFontIdChange(chosen.id)
                                            if (clockStyle != LockscreenClockStyle.CUSTOM) {
                                                onClockStyleChange(LockscreenClockStyle.CUSTOM)
                                            }
                                        },
                                        onRemoveImportedFont = { target ->
                                            LockscreenCustomFontStore.deleteImportedFontFile(context, target)
                                            val remaining = importedFonts.filterNot { it.id == target.id }
                                            onImportedFontsJsonChange(
                                                LockscreenCustomFontStore.serializeImportedFonts(remaining)
                                            )
                                            if (selectedCustomFontId == target.id) {
                                                onSelectedCustomFontIdChange("")
                                            }
                                        },
                                        onSelectBundledFont = { chosenFont ->
                                            onSelectedCustomFontIdChange("")
                                            onClockFontFamilyChange(chosenFont)
                                            if (clockStyle != LockscreenClockStyle.CUSTOM) {
                                                onClockStyleChange(LockscreenClockStyle.CUSTOM)
                                            }
                                        },
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            // Compact universal alignment selector (applies to every clock face & classic style)
                            ClockAlignmentSelectorRow(
                                selectedAlignment = clockAlignment,
                                onSelectAlignment = onClockAlignmentChange,
                            )

                            Spacer(Modifier.height(10.dp))

                            // Exactly 4 Collapsible Dimension Buttons: Height, Width, Spacing, Number Width
                            val isIos = isIosClockActive

                            ClockDimensionSelectorRow(
                                expandedOption = expandedDimension,
                                onToggleOption = { tapped ->
                                    expandedDimension = if (expandedDimension == tapped) null else tapped
                                },
                                heightValue = draftHeight,
                                widthValue = draftWidth,
                                spacingValue = draftSpacing,
                                numberWidthValue = draftNumberWidth,
                            )

                            // Collapsible slider directly below the 4 dimension buttons
                            AnimatedVisibility(
                                visible = expandedDimension != null,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                val currentDim = expandedDimension
                                if (currentDim != null) {
                                    val (sliderVal, sliderRange, valueDisplay, onSliderChange, onResetOne) = when (currentDim) {
                                        ClockDimensionOption.HEIGHT -> DimensionSliderSpec(
                                            value = draftHeight,
                                            range = 0.7f..1.6f,
                                            label = "${String.format("%.2f", draftHeight)}x",
                                            onChange = { v ->
                                                activeDragDimension = ClockDimensionOption.HEIGHT
                                                draftHeight = v
                                            },
                                            onReset = {
                                                val def = if (isIos) 1.60f else 1.0f
                                                activeDragDimension = null
                                                draftHeight = def
                                                if (isIos) onIosHeightScaleChange(def) else onClockHeightScaleChange(def)
                                            },
                                        )

                                        ClockDimensionOption.WIDTH -> DimensionSliderSpec(
                                            value = draftWidth.coerceIn(0.7f, 1.25f),
                                            range = 0.7f..1.25f,
                                            label = "${String.format("%.2f", draftWidth.coerceIn(0.7f, 1.25f))}x",
                                            onChange = { v ->
                                                activeDragDimension = ClockDimensionOption.WIDTH
                                                draftWidth = v
                                            },
                                            onReset = {
                                                val def = if (isIos) 1.25f else 1.0f
                                                activeDragDimension = null
                                                draftWidth = def
                                                if (isIos) onIosWidthScaleChange(def) else onClockWidthScaleChange(def)
                                            },
                                        )

                                        ClockDimensionOption.SPACING -> DimensionSliderSpec(
                                            value = draftSpacing,
                                            range = if (isIos) -6.0f..8.0f else -4.0f..12.0f,
                                            label = "${String.format("%.1f", draftSpacing)} sp",
                                            onChange = { v ->
                                                activeDragDimension = ClockDimensionOption.SPACING
                                                draftSpacing = v
                                            },
                                            onReset = {
                                                val def = if (isIos) -6.0f else 0f
                                                activeDragDimension = null
                                                draftSpacing = def
                                                if (isIos) onIosSpacingChange(def) else onClockLetterSpacingChange(def)
                                            },
                                        )

                                        ClockDimensionOption.NUMBER_WIDTH -> DimensionSliderSpec(
                                            value = draftNumberWidth,
                                            range = 0.65f..1.45f,
                                            label = "${(draftNumberWidth * 100).roundToInt()}%",
                                            onChange = { v ->
                                                activeDragDimension = ClockDimensionOption.NUMBER_WIDTH
                                                draftNumberWidth = v
                                            },
                                            onReset = {
                                                val def = if (isIos) 1.45f else 1.0f
                                                activeDragDimension = null
                                                draftNumberWidth = def
                                                if (isIos) onIosNumberWidthChange(def) else onClockNumberWidthChange(def)
                                            },
                                        )
                                    }

                                    val onSliderCommit: () -> Unit = {
                                        val committedDim = currentDim
                                        when (committedDim) {
                                            ClockDimensionOption.HEIGHT -> {
                                                if (isIos) onIosHeightScaleChange(draftHeight)
                                                else onClockHeightScaleChange(draftHeight)
                                            }
                                            ClockDimensionOption.WIDTH -> {
                                                if (isIos) onIosWidthScaleChange(draftWidth)
                                                else onClockWidthScaleChange(draftWidth)
                                            }
                                            ClockDimensionOption.SPACING -> {
                                                if (isIos) onIosSpacingChange(draftSpacing)
                                                else onClockLetterSpacingChange(draftSpacing)
                                            }
                                            ClockDimensionOption.NUMBER_WIDTH -> {
                                                if (isIos) onIosNumberWidthChange(draftNumberWidth)
                                                else onClockNumberWidthChange(draftNumberWidth)
                                            }
                                        }
                                        coroutineScope.launch {
                                            delay(180L)
                                            if (activeDragDimension == committedDim) {
                                                activeDragDimension = null
                                            }
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp)
                                            .border(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                                RoundedCornerShape(18.dp),
                                            ),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "${currentDim.label}: $valueDisplay",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                                TextButton(
                                                    onClick = onResetOne,
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                ) {
                                                    Text("Reset", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                            ChorusSlider(
                                                value = sliderVal,
                                                onValueChange = onSliderChange,
                                                onValueChangeFinished = onSliderCommit,
                                                valueRange = sliderRange,
                                            )
                                        }
                                    }
                                }
                            }

                            // Essential non-redundant Clock options only (Customised classic clock only)
                            if (!clockFaceEnabled && clockStyle == LockscreenClockStyle.CUSTOM) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Material3SettingsGroup(
                                        scrollState = targetScrollState,
                                        items = buildList {
                                            add(
                                                Material3SettingsItem(
                                                    isHighlighted = (highlightKey == "Clock color mode"),
                                                    icon = painterResource(R.drawable.palette),
                                                    title = { Text("Clock color mode") },
                                                    description = { Text(clockColorMode.displayName) },
                                                    onClick = { showColorModeDialog = true },
                                                )
                                            )

                                            if (clockColorMode == LockscreenClockColorMode.CUSTOM) {
                                                add(
                                                    Material3SettingsItem(
                                                        isHighlighted = (highlightKey == "Clock accent color"),
                                                        customIcon = {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(22.dp)
                                                                    .clip(CircleShape)
                                                                    .background(Color(clockCustomColorInt))
                                                                    .border(
                                                                        1.dp,
                                                                        MaterialTheme.colorScheme.outline,
                                                                        CircleShape,
                                                                    ),
                                                            )
                                                        },
                                                        title = { Text("Custom accent color") },
                                                        description = { Text("Tap to pick clock accent color") },
                                                        onClick = { showCustomColorPicker = true },
                                                    )
                                                )
                                            }

                                            add(
                                                Material3SettingsItem(
                                                    isHighlighted = (highlightKey == "Clock alignment"),
                                                    customIcon = {
                                                        val alignIcon = when (clockAlignment) {
                                                            LockscreenClockAlignment.START -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                                                            LockscreenClockAlignment.CENTER -> Icons.Rounded.FormatAlignCenter
                                                            LockscreenClockAlignment.END -> Icons.AutoMirrored.Rounded.FormatAlignRight
                                                        }
                                                        Icon(
                                                            imageVector = alignIcon,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(24.dp),
                                                        )
                                                    },
                                                    title = { Text("Alignment") },
                                                    description = { Text(clockAlignment.displayName) },
                                                    onClick = { showAlignmentDialog = true },
                                                )
                                            )

                                            add(
                                                Material3SettingsItem(
                                                    isHighlighted = (highlightKey == "Show date on clock"),
                                                    icon = painterResource(R.drawable.check),
                                                    title = { Text("Show date") },
                                                    trailingContent = {
                                                        Switch(
                                                            checked = clockShowDate,
                                                            onCheckedChange = onClockShowDateChange,
                                                            thumbContent = {
                                                                Icon(
                                                                    painter = painterResource(
                                                                        if (clockShowDate) R.drawable.check else R.drawable.close
                                                                    ),
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                                                )
                                                            },
                                                        )
                                                    },
                                                    onClick = { onClockShowDateChange(!clockShowDate) },
                                                )
                                            )

                                            add(
                                                Material3SettingsItem(
                                                    isHighlighted = (highlightKey == "Show seconds on clock"),
                                                    icon = painterResource(R.drawable.timer),
                                                    title = { Text("Show seconds") },
                                                    trailingContent = {
                                                        Switch(
                                                            checked = clockShowSeconds,
                                                            onCheckedChange = onClockShowSecondsChange,
                                                            thumbContent = {
                                                                Icon(
                                                                    painter = painterResource(
                                                                        if (clockShowSeconds) R.drawable.check else R.drawable.close
                                                                    ),
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                                                )
                                                            },
                                                        )
                                                    },
                                                    onClick = { onClockShowSecondsChange(!clockShowSeconds) },
                                                )
                                            )
                                        },
                                    )
                                }
                            }
                            }
                            }
                        } else {
                            // === PLAYER & AOD SETTINGS MODE ===
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                            ) {
                                // Single Lock Screen Player toggle switch (zero duplicate buttons!)
                                val toggleLockscreenEnabled: (Boolean) -> Unit = { next ->
                                    onLockscreenEnabledChange(next)
                                    if (next) {
                                        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                            Settings.canDrawOverlays(context)
                                        } else true
                                        hasOverlayPermission = granted
                                        if (!granted) {
                                            launchOverlayPermissionSetting(context)
                                        }
                                    }
                                }
                                Material3SettingsGroup(
                                    scrollState = targetScrollState,
                                    title = "Lock Screen Player",
                                    items = buildList {
                                        add(
                                            Material3SettingsItem(
                                                isHighlighted = (highlightKey == "Lock screen player"),
                                                icon = painterResource(R.drawable.lock),
                                                title = { Text("Lock screen player") },
                                                description = { Text("Show Chorus player over the lock screen during playback") },
                                                trailingContent = {
                                                    Switch(
                                                        checked = lockscreenEnabled,
                                                        onCheckedChange = toggleLockscreenEnabled,
                                                        thumbContent = {
                                                            Icon(
                                                                painter = painterResource(
                                                                    if (lockscreenEnabled) R.drawable.check else R.drawable.close
                                                                ),
                                                                contentDescription = null,
                                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                                            )
                                                        },
                                                    )
                                                },
                                                onClick = { toggleLockscreenEnabled(!lockscreenEnabled) },
                                            )
                                        )
                                        if (lockscreenEnabled && !hasOverlayPermission) {
                                            add(
                                                Material3SettingsItem(
                                                    icon = painterResource(R.drawable.warning),
                                                    title = {
                                                        Text(
                                                            text = "Allow Display over other apps",
                                                            color = MaterialTheme.colorScheme.error,
                                                        )
                                                    },
                                                    description = {
                                                        Text("Required on Android 14–16 to launch the lock screen player over the keyguard. Tap to open Settings.")
                                                    },
                                                    onClick = { launchOverlayPermissionSetting(context) },
                                                )
                                            )
                                        }
                                    },
                                )

                                Spacer(Modifier.height(18.dp))

                                // Player & Album Art ("Player Style" — renamed from "Player template", no duplicate!)
                                val settingsIsNothing = MaterialTheme.isNothingTheme
                                Material3SettingsGroup(
                                    scrollState = targetScrollState,
                                    title = "Player & Album Art",
                                    items = listOfNotNull(
                                        Material3SettingsItem(
                                            isHighlighted = (highlightKey == "Player Style" || highlightKey == "Lock screen player style"),
                                            icon = painterResource(R.drawable.image),
                                            title = { Text("Player Style") },
                                            description = { Text(playerStyle.displayName) },
                                            onClick = { showPlayerStyleDialog = true },
                                        ),
                                        if (!settingsIsNothing) {
                                            clockSliderItem(
                                                isHighlighted = (highlightKey == "Artwork blur"),
                                                title = "Artwork blur",
                                                valueText = "${(draftArtworkBlur * 100).roundToInt()}%",
                                                value = draftArtworkBlur,
                                                onValueChange = { next ->
                                                    isDraggingArtworkBlur = true
                                                    draftArtworkBlur = next.coerceIn(0f, 1f)
                                                },
                                                onValueChangeFinished = {
                                                    onArtworkBlurChange(draftArtworkBlur)
                                                    coroutineScope.launch {
                                                        delay(180L)
                                                        isDraggingArtworkBlur = false
                                                    }
                                                },
                                                valueRange = 0f..1f,
                                            )
                                        } else null,
                                        if (!settingsIsNothing) {
                                            Material3SettingsItem(
                                                isHighlighted = (highlightKey == "Background style"),
                                                customIcon = {
                                                    Icon(
                                                        painter = painterResource(R.drawable.gradient),
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(24.dp),
                                                    )
                                                },
                                                title = { Text("Background style") },
                                                description = {
                                                    Text(
                                                        when (lockscreenBgTheme) {
                                                            pushkar.chorus.music.constants.SurfaceBackdropTheme.MATCH_PLAYER -> "Match player"
                                                            pushkar.chorus.music.constants.SurfaceBackdropTheme.MESH -> "Mesh (Default)"
                                                            pushkar.chorus.music.constants.SurfaceBackdropTheme.LIVING_MESH -> "Living Mesh"
                                                            pushkar.chorus.music.constants.SurfaceBackdropTheme.LEGACY -> "Legacy Blobs"
                                                            pushkar.chorus.music.constants.SurfaceBackdropTheme.SIMPLE -> "Simple Blur"
                                                        },
                                                    )
                                                },
                                                onClick = { showLockscreenBgThemeDialog = true },
                                            )
                                        } else null,
                                        if (!settingsIsNothing) {
                                            Material3SettingsItem(
                                                isHighlighted = (highlightKey == "Background dim"),
                                                customIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.BrightnessLow,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(24.dp),
                                                    )
                                                },
                                                title = { Text("Background dim") },
                                                description = {
                                                    Column {
                                                        Text("${(artworkDim * 100).roundToInt()}%")
                                                        ChorusSlider(
                                                            value = artworkDim,
                                                            onValueChange = onArtworkDimChange,
                                                            valueRange = 0f..0.85f,
                                                        )
                                                    }
                                                },
                                            )
                                        } else null,
                                    ),
                                )

                                Spacer(Modifier.height(18.dp))

                                // Always-On Display (AOD)
                                Material3SettingsGroup(
                                    scrollState = targetScrollState,
                                    title = "Always-On Display (AOD)",
                                    items = buildList {
                                        add(
                                            Material3SettingsItem(
                                                isHighlighted = (highlightKey == "Always-On Display (AOD)"),
                                                customIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.NightsStay,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(24.dp),
                                                    )
                                                },
                                                title = { Text("Always-On Display (AOD)") },
                                                description = { Text("Low-power AOD view on the lock screen with 60s pixel-shift burn-in protection") },
                                                trailingContent = {
                                                    Switch(
                                                        checked = aodEnabled,
                                                        onCheckedChange = onAodEnabledChange,
                                                        thumbContent = {
                                                            Icon(
                                                                painter = painterResource(
                                                                    if (aodEnabled) R.drawable.check else R.drawable.close
                                                                ),
                                                                contentDescription = null,
                                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                                            )
                                                        },
                                                    )
                                                },
                                                onClick = { onAodEnabledChange(!aodEnabled) },
                                            )
                                        )

                                        if (aodEnabled) {
                                            add(
                                                Material3SettingsItem(
                                                    isHighlighted = (highlightKey == "AOD style"),
                                                    icon = painterResource(R.drawable.palette),
                                                    title = { Text("AOD style") },
                                                    description = { Text(aodStyle.displayName) },
                                                    onClick = { showAodStyleDialog = true },
                                                )
                                            )

                                            if (aodStyle == LockscreenAodStyle.IOS_DIMMED) {
                                                add(
                                                    clockSliderItem(
                                                        isHighlighted = (highlightKey == "AOD artwork dimness"),
                                                        title = "AOD artwork dimness",
                                                        valueText = "${(iosAodDimIntensity * 100).roundToInt()}%",
                                                        value = iosAodDimIntensity,
                                                        onValueChange = { next ->
                                                            previewMode = LockscreenPreviewMode.AOD
                                                            onIosAodDimIntensityChange(next)
                                                        },
                                                        valueRange = 0.10f..0.95f,
                                                    )
                                                )
                                            }

                                            if (aodStyle == LockscreenAodStyle.AMOLED_BLACK) {
                                                add(
                                                    Material3SettingsItem(
                                                        isHighlighted = (highlightKey == "AOD element colors"),
                                                        icon = painterResource(R.drawable.palette),
                                                        title = { Text("AMOLED element colors") },
                                                        description = { Text(aodColorMode.displayName) },
                                                        onClick = { showAodColorModeDialog = true },
                                                    )
                                                )
                                            }

                                            add(
                                                Material3SettingsItem(
                                                    isHighlighted = (highlightKey == "AOD idle timeout"),
                                                    icon = painterResource(R.drawable.timer),
                                                    title = { Text("AOD idle timeout") },
                                                    description = { Text(formatAodTimeout(aodTimeoutSeconds)) },
                                                    onClick = { showAodTimeoutDialog = true },
                                                )
                                            )
                                        }

                                        add(
                                            Material3SettingsItem(
                                                isHighlighted = (highlightKey == "Pocket mode"),
                                                icon = painterResource(R.drawable.lock),
                                                title = { Text("Pocket mode") },
                                                description = {
                                                    Text("Blank lock screen & AOD and block accidental touches when proximity sensor is covered")
                                                },
                                                trailingContent = {
                                                    Switch(
                                                        checked = pocketModeEnabled,
                                                        onCheckedChange = onPocketModeEnabledChange,
                                                        thumbContent = {
                                                            Icon(
                                                                painter = painterResource(
                                                                    if (pocketModeEnabled) R.drawable.check else R.drawable.close
                                                                ),
                                                                contentDescription = null,
                                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                                            )
                                                        },
                                                    )
                                                },
                                                onClick = { onPocketModeEnabledChange(!pocketModeEnabled) },
                                            )
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Spacer(Modifier.navigationBarsPadding())
                }
            }
        }

        if (showUnsavedDialog) {
            Dialog(onDismissRequest = { showUnsavedDialog = false }) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Your Changes are not Saved",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    showUnsavedDialog = false
                                    cancelAndRevert()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = "Discard",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Button(
                                onClick = {
                                    showUnsavedDialog = false
                                    navController.navigateUp()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = "Save",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class DimensionSliderSpec(
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val label: String,
    val onChange: (Float) -> Unit,
    val onReset: () -> Unit,
)

@Composable
private fun FocusPillTab(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 20.dp else 8.dp,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
        ),
        label = "focusPillCorner",
    )
    val pillShape = RoundedCornerShape(cornerRadius)
    Surface(
        shape = pillShape,
        color = when {
            isNothing && selected -> nothingTokens.textPrimary
            isNothing -> nothingTokens.surface1
            selected -> MaterialTheme.colorScheme.primaryContainer
            else -> Color.Transparent
        },
        border = if (isNothing) {
            BorderStroke(1.dp, if (selected) nothingTokens.textPrimary else nothingTokens.border)
        } else {
            null
        },
        modifier = Modifier
            .clip(pillShape)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = if (isNothing) label.uppercase() else label,
            style = if (isNothing) {
                pushkar.chorus.music.ui.theme.NothingTextStyles.monoBadge
            } else {
                MaterialTheme.typography.labelLarge
            },
            color = when {
                isNothing && selected -> nothingTokens.canvas
                isNothing -> nothingTokens.textPrimary
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ClockAlignmentSelectorRow(
    selectedAlignment: LockscreenClockAlignment,
    onSelectAlignment: (LockscreenClockAlignment) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LockscreenClockAlignment.entries.forEach { option ->
            val isSelected = selectedAlignment == option
            val icon = when (option) {
                LockscreenClockAlignment.START -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                LockscreenClockAlignment.CENTER -> Icons.Rounded.FormatAlignCenter
                LockscreenClockAlignment.END -> Icons.AutoMirrored.Rounded.FormatAlignRight
            }
            val shape = RoundedCornerShape(14.dp)
            Surface(
                shape = shape,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                },
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        },
                        shape = shape,
                    )
                    .clickable { onSelectAlignment(option) },
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = option.displayName,
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = option.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClockDimensionSelectorRow(
    expandedOption: ClockDimensionOption?,
    onToggleOption: (ClockDimensionOption) -> Unit,
    heightValue: Float,
    widthValue: Float,
    spacingValue: Float,
    numberWidthValue: Float,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClockDimensionOption.entries.forEach { option ->
            val isExpanded = expandedOption == option
            val valueSummary = when (option) {
                ClockDimensionOption.HEIGHT -> "${String.format("%.2f", heightValue)}x"
                ClockDimensionOption.WIDTH -> "${String.format("%.2f", widthValue)}x"
                ClockDimensionOption.SPACING -> "${String.format("%.1f", spacingValue)}sp"
                ClockDimensionOption.NUMBER_WIDTH -> "${(numberWidthValue * 100).roundToInt()}%"
            }
            val shape = RoundedCornerShape(16.dp)

            Surface(
                shape = shape,
                color = if (isExpanded) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                },
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .border(
                        width = if (isExpanded) 1.5.dp else 1.dp,
                        color = if (isExpanded) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        },
                        shape = shape,
                    )
                    .clickable { onToggleOption(option) },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isExpanded) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 10.5.sp,
                                lineHeight = 12.sp,
                            ),
                            color = if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = if (isExpanded) {
                                Icons.Rounded.KeyboardArrowUp
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = if (isExpanded) "Collapse slider" else "Expand slider",
                            tint = if (isExpanded) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = valueSummary,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun clockSliderItem(
    isHighlighted: Boolean,
    title: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChangeFinished: (() -> Unit)? = null,
): Material3SettingsItem = Material3SettingsItem(
    isHighlighted = isHighlighted,
    icon = painterResource(R.drawable.tune),
    title = { Text(title) },
    description = {
        Column {
            Text(valueText)
            ChorusSlider(
                value = value,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = valueRange,
            )
        }
    },
)

@Composable
private fun LockscreenCustomiserCanvas(
    modifier: Modifier = Modifier,
    previewMode: LockscreenPreviewMode,
    onPreviewModeChange: (LockscreenPreviewMode) -> Unit,
    focusMode: CustomiserFocusMode,
    onEnterClockFocus: () -> Unit,
    isFullPreviewHeld: Boolean,
    onFullPreviewHoldChange: (Boolean) -> Unit,
    previewPlaying: Boolean,
    isLiked: Boolean,
    shuffleMode: Boolean,
    repeatMode: Int,
    position: Long,
    duration: Long,
    onToggleLike: () -> Unit,
    onSeekChange: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePreviewPlaying: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    trackTitle: String,
    trackArtist: String,
    artworkUrl: String?,
    palette: LockscreenArtworkPalette,
    clockStyle: LockscreenClockStyle,
    clockFaceEnabled: Boolean,
    clockFaceStyle: ClockFaceStyle,
    iosLiquidGlass: Boolean,
    iosHeightScale: Float,
    iosWidthScale: Float,
    iosSpacingSp: Float,
    iosScale: Float,
    iosNumberWidth: Float,
    clockFontFamily: LockscreenClockFontFamily,
    clockFontStyle: LockscreenClockFontStyle,
    clockScale: Float,
    clockHeightScale: Float,
    clockWidthScale: Float,
    clockLetterSpacing: Float,
    clockNumberWidth: Float,
    customSelectedFontId: String,
    importedFonts: List<ImportedLockscreenFont>,
    clockColorMode: LockscreenClockColorMode,
    clockCustomColor: Color,
    clockAlignment: LockscreenClockAlignment,
    clockVerticalOffset: Float,
    onClockVerticalOffsetDelta: (Float) -> Unit,
    clockShowDate: Boolean,
    clockShowSeconds: Boolean,
    playerStyle: LockscreenPlayerStyle,
    artworkBlur: Float,
    artworkDim: Float,
    aodStyle: LockscreenAodStyle,
    aodColorMode: LockscreenAodColorMode,
    iosAodDimIntensity: Float,
    onCancel: () -> Unit,
    onDone: () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val isAod = previewMode == LockscreenPreviewMode.AOD
    val isPureAmoledAod = isAod && aodStyle == LockscreenAodStyle.AMOLED_BLACK
    val isDimmedWallpaperAod = isAod && aodStyle == LockscreenAodStyle.IOS_DIMMED
    val isClockFocus = focusMode == CustomiserFocusMode.CLOCK

    val previewArtworkStyle by rememberEnumPreference(
        pushkar.chorus.music.constants.PlayerArtworkStyleKey,
        defaultValue = pushkar.chorus.music.constants.PlayerArtworkStyle.CARD,
    )
    val previewFullBleed = previewArtworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.FULL_BLEED
    val previewCornerRadius by rememberPreference(
        pushkar.chorus.music.constants.ThumbnailCornerRadiusKey,
        defaultValue = 16f,
    )
    val previewVinylTonearm by rememberPreference(
        pushkar.chorus.music.constants.VinylTonearmKey,
        defaultValue = true,
    )
    val previewCropArt by rememberPreference(
        pushkar.chorus.music.constants.CropAlbumArtKey,
        defaultValue = true,
    )
    val previewGlobalTheme by rememberEnumPreference(
        pushkar.chorus.music.constants.DefaultPlayerThemeKey,
        defaultValue = pushkar.chorus.music.constants.DefaultPlayerTheme.MESH,
    )
    val previewLockscreenThemeOverride by rememberEnumPreference(
        pushkar.chorus.music.constants.LockscreenPlayerThemeKey,
        defaultValue = pushkar.chorus.music.constants.SurfaceBackdropTheme.MATCH_PLAYER,
    )
    val previewDefaultTheme = previewLockscreenThemeOverride.resolve(previewGlobalTheme)
    val previewMeshIntensity by rememberPreference(
        pushkar.chorus.music.constants.DefaultMeshIntensityKey,
        defaultValue = 1.0f,
    )
    val previewCrossfadeMs by rememberPreference(
        pushkar.chorus.music.constants.DefaultBackdropCrossfadeMsKey,
        defaultValue = 900,
    )
    val previewEnableCanvas by rememberPreference(
        pushkar.chorus.music.constants.MotionArtEnabledKey,
        defaultValue = false,
    )
    val previewMotionArtSource by rememberEnumPreference(
        pushkar.chorus.music.constants.MotionArtSourceKey,
        defaultValue = pushkar.chorus.music.constants.MotionArtSource.AUTO,
    )
    val previewClassicBgStyle by rememberEnumPreference(
        pushkar.chorus.music.constants.PlayerBackgroundStyleKey,
        defaultValue = pushkar.chorus.music.constants.PlayerBackgroundStyle.GRADIENT,
    )
    val previewClassicStaticColor by rememberPreference(
        pushkar.chorus.music.constants.PlayerStaticColorKey,
        defaultValue = 0xFF1A1A1A.toInt(),
    )
    val previewClassicGradientStopsRaw by rememberPreference(
        pushkar.chorus.music.constants.PlayerGradientStopsKey,
        defaultValue = "",
    )
    val previewClassicGradientStops = remember(previewClassicGradientStopsRaw) {
        pushkar.chorus.music.ui.theme.decodeGradientStops(previewClassicGradientStopsRaw)
    }
    val previewPlayerConnection = LocalPlayerConnection.current
    val previewDatabase = pushkar.chorus.music.LocalDatabase.current
    val previewMediaMetadata = previewPlayerConnection?.mediaMetadata?.collectAsState()?.value
    val previewDimmedFilter = remember(isDimmedWallpaperAod) {
        if (isDimmedWallpaperAod) {
            androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0.45f) }
            )
        } else {
            null
        }
    }
    val previewHaze = remember { HazeState() }

    val previewElementTint = when {
        isPureAmoledAod && aodColorMode == LockscreenAodColorMode.ALBUM_COLORED -> palette.aodAccent
        isPureAmoledAod -> Color.White.copy(alpha = 0.85f)
        isDimmedWallpaperAod -> Color.White.copy(alpha = 0.72f)
        else -> Color.White
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slop = viewConfiguration.touchSlop
                    var abortedByUpOrMove = false
                    val timedOut = withTimeoutOrNull(500L) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed ||
                                (change.position - down.position).getDistance() > slop
                            ) {
                                abortedByUpOrMove = true
                                break
                            }
                        }
                        Unit
                    } == null

                    if (timedOut && !abortedByUpOrMove) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onFullPreviewHoldChange(true)
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    change?.consume()
                                    break
                                }
                            }
                        } finally {
                            onFullPreviewHoldChange(false)
                        }
                    }
                }
            },
    ) {
        // Color-matched mesh/backdrop + optional Full-Bleed Song Art
        if (!isPureAmoledAod) {
            val (aodImageAlpha, aodScrimAlpha) = remember(iosAodDimIntensity) {
                computeIosAodDimMetrics(iosAodDimIntensity)
            }
            if (isDimmedWallpaperAod) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(previewHaze)
            ) {
                val previewBlurRadiusDp = remember(artworkBlur) {
                    (artworkBlur.coerceIn(0f, 1f) * 32f).dp
                }
                val bgModifier = Modifier
                    .fillMaxSize()
                    .then(if (isDimmedWallpaperAod) Modifier.alpha(aodImageAlpha) else Modifier)
                    .clipToBounds()
                    .then(
                        if (previewBlurRadiusDp > 0.dp) {
                            Modifier.blur(
                                radius = previewBlurRadiusDp,
                                edgeTreatment = BlurredEdgeTreatment.Rectangle,
                            )
                        } else {
                            Modifier
                        }
                    )
                pushkar.chorus.music.ui.player.DefaultPlayerBackdrop(
                    artworkUrl = artworkUrl,
                    gradientColors = listOf(palette.dominant, palette.muted, palette.darkBase),
                    p = { 0f },
                    theme = previewDefaultTheme,
                    seamY = {
                        if (previewFullBleed && artworkUrl != null) {
                            with(density) { 240.dp.toPx() } * (1f - pushkar.chorus.music.ui.player.HERO_FADE_FRACTION * 0.55f)
                        } else {
                            0f
                        }
                    },
                    overlayOpen = false,
                    blurOnOverlay = false,
                    vibranceMultiplier = previewMeshIntensity,
                    fadeDurationMs = previewCrossfadeMs,
                    reduceMotion = isDimmedWallpaperAod,
                    trackKey = previewMediaMetadata?.id ?: artworkUrl,
                    modifier = bgModifier,
                )
                if (previewFullBleed && artworkUrl != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .then(if (isDimmedWallpaperAod) Modifier.alpha(aodImageAlpha) else Modifier)
                    ) {
                        AsyncImage(
                            model = artworkUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = previewDimmedFilter,
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds()
                                .then(
                                    if (previewBlurRadiusDp > 0.dp) {
                                        Modifier.blur(
                                            radius = previewBlurRadiusDp,
                                            edgeTreatment = BlurredEdgeTreatment.Rectangle,
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .artworkBottomFade { HERO_FADE_FRACTION }
                        )
                    }
                }
            }

            val effectiveDim = if (isDimmedWallpaperAod) aodScrimAlpha else (artworkDim * 0.45f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = effectiveDim))
            )
            val previewTopBaseAlpha = remember(palette.dominant) {
                val lum = palette.dominant.luminance()
                val brightBoost = ((lum - 0.35f).coerceIn(0f, 0.50f) * 0.46f)
                (0.36f + brightBoost).coerceIn(0.36f, 0.58f)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(
                                    alpha = if (isDimmedWallpaperAod) {
                                        (aodScrimAlpha * 0.85f).coerceIn(0.25f, 0.82f)
                                    } else {
                                        previewTopBaseAlpha
                                    }
                                ),
                                Color.Black.copy(
                                    alpha = if (isDimmedWallpaperAod) 0f else previewTopBaseAlpha * 0.42f
                                ),
                                Color.Transparent,
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .height(220.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(
                                    alpha = if (isDimmedWallpaperAod) {
                                        (aodScrimAlpha * 0.85f).coerceIn(0.30f, 0.85f)
                                    } else {
                                        0.36f
                                    }
                                ),
                                Color.Black.copy(
                                    alpha = if (isDimmedWallpaperAod) {
                                        (aodScrimAlpha + 0.12f).coerceIn(0.40f, 0.94f)
                                    } else {
                                        0.62f
                                    }
                                ),
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .padding(bottom = if (isFullPreviewHeld) 0.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar: Cancel | Lock / AOD | Done (hidden cleanly during 0.5s press-and-hold full preview)
            AnimatedVisibility(
                visible = !isFullPreviewHeld,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(120)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), CircleShape)
                            .clickable(onClick = onCancel),
                    ) {
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                        modifier = Modifier
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), CircleShape),
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CanvasModeChip(
                                selected = previewMode == LockscreenPreviewMode.LOCKSCREEN,
                                icon = Icons.Rounded.Smartphone,
                                label = "Lock",
                                onClick = { onPreviewModeChange(LockscreenPreviewMode.LOCKSCREEN) },
                            )
                            CanvasModeChip(
                                selected = previewMode == LockscreenPreviewMode.AOD,
                                icon = Icons.Rounded.NightsStay,
                                label = "AOD",
                                onClick = { onPreviewModeChange(LockscreenPreviewMode.AOD) },
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onDone),
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            var dragVerticalOffset by remember { mutableStateOf<Float?>(null) }
            val effectiveVerticalOffset = dragVerticalOffset ?: clockVerticalOffset

            Crossfade(
                targetState = isFullPreviewHeld,
                animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "fullPreviewHoldCrossfade",
            ) { heldFullPreview ->
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            if (heldFullPreview) {
                // Full-screen lock screen / AOD preview while user holds for 0.5s
                Spacer(Modifier.height(24.dp))

                LockscreenClock(
                    clockStyle = clockStyle,
                    palette = palette,
                    iosLiquidGlass = iosLiquidGlass,
                    iosHeightScale = iosHeightScale,
                    iosWidthScale = iosWidthScale,
                    iosSpacingSp = iosSpacingSp,
                    iosScale = iosScale,
                    iosNumberWidth = iosNumberWidth,
                    customFontFamily = clockFontFamily,
                    customFontStyle = clockFontStyle,
                    customScale = clockScale,
                    customHeightScale = clockHeightScale,
                    customWidthScale = clockWidthScale,
                    customLetterSpacingSp = clockLetterSpacing,
                    customNumberWidth = clockNumberWidth,
                    customSelectedFontId = customSelectedFontId,
                    importedFonts = importedFonts,
                    customColorMode = clockColorMode,
                    customAccentColor = clockCustomColor,
                    customAlignment = clockAlignment,
                    customVerticalOffsetDp = effectiveVerticalOffset,
                    customShowDate = clockShowDate,
                    customShowSeconds = if (isPureAmoledAod) false else clockShowSeconds,
                    colorOverride = when {
                        isPureAmoledAod && (!clockFaceEnabled || aodColorMode != LockscreenAodColorMode.ALBUM_COLORED) -> previewElementTint
                        isDimmedWallpaperAod && !clockFaceEnabled -> Color.White.copy(alpha = 0.72f)
                        else -> null
                    },
                    isAodMode = isAod,
                    previewScaleFactor = 1.0f,
                    clockFaceEnabled = clockFaceEnabled,
                    clockFaceStyle = clockFaceStyle,
                    applyAodBurnInShift = false,
                )

                if (isPureAmoledAod) {
                    Spacer(Modifier.weight(1f))
                    val secondaryPreviewTint = remember(previewElementTint) {
                        previewElementTint.copy(
                            alpha = (previewElementTint.alpha * 0.72f).coerceAtMost(0.70f)
                        )
                    }
                    PureAmoledAodPlaybar(
                        trackTitle = trackTitle,
                        trackArtist = trackArtist,
                        isPlaying = previewPlaying,
                        elementColor = previewElementTint,
                        secondaryElementColor = secondaryPreviewTint,
                        onPrevious = onPrevious,
                        onTogglePlayPause = onTogglePreviewPlaying,
                        onNext = onNext,
                        compact = false,
                    )
                } else {
                    if (!previewFullBleed) {
                        val (previewAodImageAlpha, _) = remember(iosAodDimIntensity) {
                            computeIosAodDimMetrics(iosAodDimIntensity)
                        }
                        androidx.compose.foundation.layout.BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (artworkUrl != null) {
                                val previewArtSize = minOf(maxWidth - 16.dp, maxHeight - 4.dp).coerceIn(96.dp, 260.dp)
                                pushkar.chorus.music.ui.screens.lockscreen.LockscreenStyledArtwork(
                                    artworkUrl = artworkUrl,
                                    artworkStyle = previewArtworkStyle,
                                    cornerRadiusDp = previewCornerRadius,
                                    vinylTonearm = previewVinylTonearm,
                                    cropAlbumArt = previewCropArt,
                                    isPlaying = previewPlaying && !isDimmedWallpaperAod,
                                    canvasSource = previewMotionArtSource,
                                    enableCanvas = previewEnableCanvas && !isDimmedWallpaperAod,
                                    mediaId = previewMediaMetadata?.id,
                                    songTitle = trackTitle,
                                    artistName = trackArtist,
                                    albumName = previewMediaMetadata?.album?.title,
                                    isDimmedAod = isDimmedWallpaperAod,
                                    aodImageAlpha = previewAodImageAlpha,
                                    dimmedColorFilter = previewDimmedFilter,
                                    artSize = previewArtSize,
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    CompositionLocalProvider(
                        LocalDefaultChrome provides !isDimmedWallpaperAod,
                        LocalChromeSoftened provides true,
                    ) {
                        LockscreenPlayerTemplateCard(
                            hazeState = previewHaze,
                            playerStyle = playerStyle,
                            palette = palette,
                            trackTitle = trackTitle,
                            trackArtist = trackArtist,
                            isLiked = isLiked,
                            isPlaying = previewPlaying,
                            shuffleMode = shuffleMode,
                            repeatMode = repeatMode,
                            position = position,
                            duration = duration,
                            isCompactHeight = true,
                            isDimmedAod = isDimmedWallpaperAod,
                            onToggleLike = onToggleLike,
                            onSeekChange = onSeekChange,
                            onSeekFinish = onSeekFinish,
                            onToggleShuffle = onToggleShuffle,
                            onPrevious = onPrevious,
                            onTogglePlayPause = onTogglePreviewPlaying,
                            onNext = onNext,
                            onCycleRepeat = onCycleRepeat,
                            compactPreview = false,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp),
                ) {
                    val unlockTint = if (isAod) {
                        Color.White.copy(alpha = 0.56f)
                    } else {
                        Color.White.copy(alpha = 0.85f)
                    }
                    Icon(
                        painter = painterResource(R.drawable.lock),
                        contentDescription = null,
                        tint = unlockTint,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isAod) "Tap to wake or unlock" else "Tap to Unlock",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.8.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = unlockTint.copy(alpha = unlockTint.alpha * 0.82f),
                        textAlign = TextAlign.Center,
                    )
                }
            } else if (isClockFocus) {
                // Full-scale (1.0f) unobstructed clock inside a clipped, scrollable viewport (no decorative bounding box)
                val clockViewportScroll = rememberScrollState()

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 8.dp)
                        .clipToBounds()
                        .pointerInput(clockStyle, density, clockVerticalOffset) {
                            if (clockStyle == LockscreenClockStyle.CUSTOM) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        dragVerticalOffset = clockVerticalOffset
                                    },
                                    onDragEnd = {
                                        val finalOffset = dragVerticalOffset
                                        dragVerticalOffset = null
                                        if (finalOffset != null) {
                                            onClockVerticalOffsetDelta(finalOffset - clockVerticalOffset)
                                        }
                                    },
                                    onDragCancel = {
                                        dragVerticalOffset = null
                                    },
                                ) { _, dragAmount ->
                                    val deltaDp = with(density) { dragAmount.toDp().value }
                                    val base = dragVerticalOffset ?: clockVerticalOffset
                                    dragVerticalOffset = (base + deltaDp).coerceIn(-24f, 48f)
                                }
                            }
                        }
                        .verticalScroll(clockViewportScroll)
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                ) {
                    LockscreenClock(
                        clockStyle = clockStyle,
                        palette = palette,
                        iosLiquidGlass = iosLiquidGlass,
                        iosHeightScale = iosHeightScale,
                        iosWidthScale = iosWidthScale,
                        iosSpacingSp = iosSpacingSp,
                        iosScale = iosScale,
                        iosNumberWidth = iosNumberWidth,
                        customFontFamily = clockFontFamily,
                        customFontStyle = clockFontStyle,
                        customScale = clockScale,
                        customHeightScale = clockHeightScale,
                        customWidthScale = clockWidthScale,
                        customLetterSpacingSp = clockLetterSpacing,
                        customNumberWidth = clockNumberWidth,
                        customSelectedFontId = customSelectedFontId,
                        importedFonts = importedFonts,
                        customColorMode = clockColorMode,
                        customAccentColor = clockCustomColor,
                        customAlignment = clockAlignment,
                        customVerticalOffsetDp = clockVerticalOffset,
                        customShowDate = clockShowDate,
                        customShowSeconds = if (isPureAmoledAod) false else clockShowSeconds,
                        colorOverride = when {
                            isPureAmoledAod && (!clockFaceEnabled || aodColorMode != LockscreenAodColorMode.ALBUM_COLORED) -> previewElementTint
                            isDimmedWallpaperAod && !clockFaceEnabled -> Color.White.copy(alpha = 0.72f)
                            else -> null
                        },
                        isAodMode = isAod,
                        previewScaleFactor = 1.0f,
                        clockFaceEnabled = clockFaceEnabled,
                        clockFaceStyle = clockFaceStyle,
                        applyAodBurnInShift = false,
                    )
                }
            } else {
                // Player & AOD focus preview
                Spacer(Modifier.weight(0.5f))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEnterClockFocus() },
                ) {
                    LockscreenClock(
                        clockStyle = clockStyle,
                        palette = palette,
                        iosLiquidGlass = iosLiquidGlass,
                        iosHeightScale = iosHeightScale,
                        iosWidthScale = iosWidthScale,
                        iosSpacingSp = iosSpacingSp,
                        iosScale = iosScale,
                        iosNumberWidth = iosNumberWidth,
                        customFontFamily = clockFontFamily,
                        customFontStyle = clockFontStyle,
                        customScale = clockScale,
                        customHeightScale = clockHeightScale,
                        customWidthScale = clockWidthScale,
                        customLetterSpacingSp = clockLetterSpacing,
                        customNumberWidth = clockNumberWidth,
                        customSelectedFontId = customSelectedFontId,
                        importedFonts = importedFonts,
                        customColorMode = clockColorMode,
                        customAccentColor = clockCustomColor,
                        customAlignment = clockAlignment,
                        customVerticalOffsetDp = clockVerticalOffset,
                        customShowDate = clockShowDate,
                        customShowSeconds = if (isPureAmoledAod) false else clockShowSeconds,
                        colorOverride = when {
                            isPureAmoledAod && (!clockFaceEnabled || aodColorMode != LockscreenAodColorMode.ALBUM_COLORED) -> previewElementTint
                            isDimmedWallpaperAod && !clockFaceEnabled -> Color.White.copy(alpha = 0.72f)
                            else -> null
                        },
                        isAodMode = isAod,
                        previewScaleFactor = 0.62f,
                        clockFaceEnabled = clockFaceEnabled,
                        clockFaceStyle = clockFaceStyle,
                        applyAodBurnInShift = false,
                    )
                }

                Spacer(Modifier.weight(0.5f))

                if (isPureAmoledAod) {
                    val secondaryPreviewTint = remember(previewElementTint) {
                        previewElementTint.copy(
                            alpha = (previewElementTint.alpha * 0.72f).coerceAtMost(0.70f)
                        )
                    }
                    PureAmoledAodPlaybar(
                        trackTitle = trackTitle,
                        trackArtist = trackArtist,
                        isPlaying = previewPlaying,
                        elementColor = previewElementTint,
                        secondaryElementColor = secondaryPreviewTint,
                        onPrevious = onPrevious,
                        onTogglePlayPause = onTogglePreviewPlaying,
                        onNext = onNext,
                        compact = true,
                    )
                } else {
                    CompositionLocalProvider(
                        LocalDefaultChrome provides !isDimmedWallpaperAod,
                        LocalChromeSoftened provides true,
                    ) {
                        LockscreenPlayerTemplateCard(
                            hazeState = previewHaze,
                            playerStyle = playerStyle,
                            palette = palette,
                            trackTitle = trackTitle,
                            trackArtist = trackArtist,
                            isLiked = isLiked,
                            isPlaying = previewPlaying,
                            shuffleMode = shuffleMode,
                            repeatMode = repeatMode,
                            position = position,
                            duration = duration,
                            isCompactHeight = true,
                            isDimmedAod = isDimmedWallpaperAod,
                            onToggleLike = onToggleLike,
                            onSeekChange = onSeekChange,
                            onSeekFinish = onSeekFinish,
                            onToggleShuffle = onToggleShuffle,
                            onPrevious = onPrevious,
                            onTogglePlayPause = onTogglePreviewPlaying,
                            onNext = onNext,
                            onCycleRepeat = onCycleRepeat,
                            compactPreview = true,
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
            }
            }
            }
        }
    }
}

@Composable
private fun CanvasModeChip(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 20.dp else 8.dp,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
        ),
        label = "canvasChipCorner",
    )
    val chipShape = RoundedCornerShape(cornerRadius)
    val contentTint = when {
        isNothing && selected -> nothingTokens.canvas
        isNothing -> nothingTokens.textPrimary
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = chipShape,
        color = when {
            isNothing && selected -> nothingTokens.textPrimary
            isNothing -> nothingTokens.surface1
            selected -> MaterialTheme.colorScheme.primaryContainer
            else -> Color.Transparent
        },
        border = if (isNothing) {
            BorderStroke(1.dp, if (selected) nothingTokens.textPrimary else nothingTokens.border)
        } else {
            null
        },
        modifier = Modifier
            .clip(chipShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (isNothing) label.uppercase() else label,
                style = if (isNothing) {
                    pushkar.chorus.music.ui.theme.NothingTextStyles.monoBadge
                } else {
                    MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                color = contentTint,
            )
        }
    }
}

@Composable
private fun ClockThemeThumbnailRow(
    selectedStyle: LockscreenClockStyle?,
    isMiuiSelected: Boolean,
    isMoreSelected: Boolean,
    isNothingSelected: Boolean,
    isPixelSelected: Boolean,
    isOneUiSelected: Boolean,
    isCustomiseSelected: Boolean,
    palette: LockscreenArtworkPalette,
    iosLiquidGlass: Boolean,
    clockColorMode: LockscreenClockColorMode,
    isAodPreview: Boolean,
    customFontFamily: LockscreenClockFontFamily,
    customSelectedFontId: String,
    importedFonts: List<ImportedLockscreenFont>,
    customAccentColor: Color,
    onSelectMiui: () -> Unit,
    onSelectMore: () -> Unit,
    onSelectStyle: (LockscreenClockStyle) -> Unit,
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val previewTimeMillis = rememberClockFacePreviewTimeMillis()
    val sampleTime = remember(is24Hour) {
        val pattern = if (is24Hour) "HH:mm" else "h:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }
    val hourStr = remember(sampleTime) { sampleTime.substringBefore(":") }
    val minStr = remember(sampleTime) { sampleTime.substringAfter(":", "00") }

    val iosFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val oneUiFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OSWALD) }
    val nothingFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.DOTGOTHIC16) }
    val pixelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.SPACE_GROTESK) }
    val customFont = remember(customFontFamily, customSelectedFontId, importedFonts) {
        LockscreenCustomFontStore.resolveClockFontFamily(
            bundledFamily = customFontFamily,
            selectedCustomFontId = customSelectedFontId,
            importedFonts = importedFonts,
        )
    }
    val baseStylesBeforeCustom = remember {
        LockscreenClockStyle.entries.filterNot { it == LockscreenClockStyle.CUSTOM }
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(baseStylesBeforeCustom, key = { it.name }) { style ->
            val isSelected = when (style) {
                LockscreenClockStyle.NOTHING_OS -> isNothingSelected
                LockscreenClockStyle.PIXEL -> isPixelSelected
                LockscreenClockStyle.ONE_UI -> isOneUiSelected
                LockscreenClockStyle.CUSTOM -> isCustomiseSelected
                LockscreenClockStyle.IOS -> selectedStyle == style
            }
            val cardShape = RoundedCornerShape(20.dp)
            val borderColor = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
            val cardBg = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(92.dp)
                    .clip(cardShape)
                    .background(cardBg)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = cardShape,
                    )
                    .clickable { onSelectStyle(style) }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF141418)),
                ) {
                    when (style) {
                        LockscreenClockStyle.IOS -> {
                            Text(
                                text = sampleTime,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = iosFont,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-1).sp,
                                    brush = if (iosLiquidGlass) {
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White,
                                                palette.lightVibrant.copy(alpha = 0.85f),
                                                Color.White.copy(alpha = 0.72f),
                                            )
                                        )
                                    } else {
                                        null
                                    },
                                ),
                                color = if (iosLiquidGlass) Color.Unspecified else Color.White,
                                maxLines = 1,
                            )
                        }

                        LockscreenClockStyle.ONE_UI -> {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = palette.lightVibrant)) {
                                        append(hourStr)
                                    }
                                    withStyle(SpanStyle(fontWeight = FontWeight.Light, color = palette.lightVibrant.copy(alpha = 0.75f))) {
                                        append(":$minStr")
                                    }
                                },
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = oneUiFont),
                                maxLines = 1,
                            )
                        }

                        LockscreenClockStyle.NOTHING_OS -> {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = sampleTime,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = nothingFont,
                                        fontWeight = FontWeight.Normal,
                                        letterSpacing = 1.sp,
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(top = 4.dp, start = 2.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFD71921))
                                )
                            }
                        }

                        LockscreenClockStyle.PIXEL -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = hourStr.padStart(2, '0'),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = pixelFont,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 18.sp,
                                    ),
                                    color = palette.lightVibrant,
                                )
                                Text(
                                    text = minStr.padStart(2, '0'),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = pixelFont,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 18.sp,
                                    ),
                                    color = Color.White.copy(alpha = 0.90f),
                                )
                            }
                        }

                        LockscreenClockStyle.CUSTOM -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = sampleTime,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = customFont,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = customAccentColor,
                                    maxLines = 1,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(13.dp)
                                        .align(Alignment.TopEnd),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = when (style) {
                        LockscreenClockStyle.IOS -> "iOS"
                        LockscreenClockStyle.ONE_UI -> "One UI"
                        LockscreenClockStyle.NOTHING_OS -> "Nothing"
                        LockscreenClockStyle.PIXEL -> "Pixel"
                        LockscreenClockStyle.CUSTOM -> "Customise"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Top-level MIUI family tile (uses MIUI - 1 / EDITORIAL_STAGGERED_SERIF preview)
        item(key = "MIUI_FAMILY") {
            val cardShape = RoundedCornerShape(20.dp)
            val borderColor = if (isMiuiSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
            val cardBg = if (isMiuiSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(92.dp)
                    .clip(cardShape)
                    .background(cardBg)
                    .border(
                        width = if (isMiuiSelected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = cardShape,
                    )
                    .clickable(onClick = onSelectMiui)
                    .padding(horizontal = 6.dp, vertical = 10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isAodPreview) Color.Black else Color(0xFF141418))
                        .clipToBounds(),
                ) {
                    ChorusClockFaceRenderer(
                        style = DefaultMiuiClockFace,
                        palette = palette,
                        colorMode = clockColorMode,
                        customAccentColor = customAccentColor,
                        isAodMode = isAodPreview,
                        applyBurnInShift = false,
                        previewScaleFactor = 0.16f,
                        previewTimeMillis = previewTimeMillis,
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "MIUI",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isMiuiSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isMiuiSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Top-level More family tile (14 experimental clock faces; uses More - 1 preview)
        item(key = "MORE_FAMILY") {
            val cardShape = RoundedCornerShape(20.dp)
            val borderColor = if (isMoreSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
            val cardBg = if (isMoreSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(92.dp)
                    .clip(cardShape)
                    .background(cardBg)
                    .border(
                        width = if (isMoreSelected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = cardShape,
                    )
                    .clickable(onClick = onSelectMore)
                    .padding(horizontal = 6.dp, vertical = 10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isAodPreview) Color.Black else Color(0xFF141418))
                        .clipToBounds(),
                ) {
                    ChorusClockFaceRenderer(
                        style = DefaultMoreClockFace,
                        palette = palette,
                        colorMode = clockColorMode,
                        customAccentColor = customAccentColor,
                        isAodMode = isAodPreview,
                        applyBurnInShift = false,
                        previewScaleFactor = 0.16f,
                        previewTimeMillis = previewTimeMillis,
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "More",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isMoreSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isMoreSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Keep "Customise" always as the last top-level option
        item(key = LockscreenClockStyle.CUSTOM.name) {
            val style = LockscreenClockStyle.CUSTOM
            val isSelected = isCustomiseSelected
            val cardShape = RoundedCornerShape(20.dp)
            val borderColor = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
            val cardBg = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(92.dp)
                    .clip(cardShape)
                    .background(cardBg)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = cardShape,
                    )
                    .clickable { onSelectStyle(style) }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF141418)),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = sampleTime,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = customFont,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = customAccentColor,
                            maxLines = 1,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(13.dp)
                                .align(Alignment.TopEnd),
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Customise",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun CustomFontThumbnailRow(
    selectedFont: LockscreenClockFontFamily,
    selectedCustomFontId: String,
    importedFonts: List<ImportedLockscreenFont>,
    accentColor: Color,
    onImportTtfClick: () -> Unit,
    onSelectImportedFont: (ImportedLockscreenFont) -> Unit,
    onRemoveImportedFont: (ImportedLockscreenFont) -> Unit,
    onSelectBundledFont: (LockscreenClockFontFamily) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Base bundled open-source fonts + system default
        items(LockscreenClockFontFamily.entries, key = { it.name }) { entry ->
            val fontFamily = remember(entry) { LockscreenFontRegistry.fontFamilyFor(entry) }
            val isSelected = selectedCustomFontId.isBlank() && entry == selectedFont
            val shape = RoundedCornerShape(16.dp)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .width(96.dp)
                    .height(74.dp)
                    .clip(shape)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    )
                    .border(
                        width = if (isSelected) 1.8.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        shape = shape,
                    )
                    .clickable { onSelectBundledFont(entry) }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "2:21",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = fontFamily,
                        fontSize = 22.sp,
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else accentColor,
                    maxLines = 1,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Imported custom .ttf fonts
        items(importedFonts, key = { "imported_${it.id}" }) { imported ->
            val fontFamily = remember(imported) {
                LockscreenCustomFontStore.loadCustomFontFamily(imported) ?: androidx.compose.ui.text.font.FontFamily.Default
            }
            val isSelected = selectedCustomFontId == imported.id
            val shape = RoundedCornerShape(16.dp)

            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(74.dp)
                    .clip(shape)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    )
                    .border(
                        width = if (isSelected) 1.8.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        shape = shape,
                    )
                    .clickable { onSelectImportedFont(imported) },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "2:21",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = fontFamily,
                            fontSize = 22.sp,
                        ),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else accentColor,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = imported.displayName,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { onRemoveImportedFont(imported) },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove ${imported.displayName}",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }

        // Dedicated "+" / "import .ttf" card as the very last item in the row
        item(key = "import_ttf_card") {
            val shape = RoundedCornerShape(16.dp)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .width(96.dp)
                    .height(74.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .border(
                        width = 1.4.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                        shape = shape,
                    )
                    .clickable(onClick = onImportTtfClick)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Import .ttf font",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "import .ttf",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun rememberClockFacePreviewTimeMillis(): Long = remember {
    java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.YEAR, 2027)
        set(java.util.Calendar.MONTH, java.util.Calendar.JANUARY)
        set(java.util.Calendar.DAY_OF_MONTH, 1)
        set(java.util.Calendar.HOUR_OF_DAY, 1)
        set(java.util.Calendar.MINUTE, 12)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
}

@Composable
private fun NothingClockVariantRow(
    selectedClassic: Boolean,
    selectedFace: ClockFaceStyle?,
    palette: LockscreenArtworkPalette,
    colorMode: LockscreenClockColorMode,
    customAccentColor: Color,
    isAodPreview: Boolean,
    onSelectVariant: (NothingClockVariant) -> Unit,
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val nothingFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.DOTGOTHIC16) }
    val previewTimeMillis = rememberClockFacePreviewTimeMillis()
    val sampleTime = remember(is24Hour) {
        val pattern = if (is24Hour) "HH:mm" else "h:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(previewTimeMillis))
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(NothingClockFaceVariants, key = { it.key }) { variant ->
            val isSelected = when (variant) {
                NothingClockVariant.Classic -> selectedClassic
                is NothingClockVariant.Face -> selectedFace == variant.style
            }
            val cardShape = RoundedCornerShape(18.dp)
            val borderColor = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
            val cardBg = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(96.dp)
                    .clip(cardShape)
                    .background(cardBg)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = cardShape,
                    )
                    .clickable { onSelectVariant(variant) }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isAodPreview) Color.Black else Color(0xFF141418))
                        .clipToBounds(),
                ) {
                    when (variant) {
                        NothingClockVariant.Classic -> {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = sampleTime,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = nothingFont,
                                        fontWeight = FontWeight.Normal,
                                        letterSpacing = 1.sp,
                                    ),
                                    color = if (isAodPreview) Color.White.copy(alpha = 0.78f) else Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                if (!isAodPreview) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 4.dp, start = 2.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFD71921))
                                    )
                                }
                            }
                        }

                        is NothingClockVariant.Face -> {
                            val spec = remember(variant.style) { ChorusClockFaceRegistry.specFor(variant.style) }
                            ChorusClockFaceRenderer(
                                style = variant.style,
                                palette = palette,
                                colorMode = colorMode,
                                customAccentColor = customAccentColor,
                                isAodMode = isAodPreview,
                                applyBurnInShift = false,
                                previewScaleFactor = spec.previewScaleFactor,
                                previewTimeMillis = previewTimeMillis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = variant.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun MiuiClockVariantRow(
    selectedFace: ClockFaceStyle?,
    palette: LockscreenArtworkPalette,
    colorMode: LockscreenClockColorMode,
    customAccentColor: Color,
    isAodPreview: Boolean,
    onSelectFace: (ClockFaceStyle) -> Unit,
) {
    val previewTimeMillis = rememberClockFacePreviewTimeMillis()
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(MiuiClockFaceVariants, key = { it.first.name }) { (faceStyle, variantLabel) ->
            val spec = remember(faceStyle) { ChorusClockFaceRegistry.specFor(faceStyle) }
            val isSelected = selectedFace == faceStyle
            val cardShape = RoundedCornerShape(18.dp)
            val borderColor = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
            val cardBg = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(96.dp)
                    .clip(cardShape)
                    .background(cardBg)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = cardShape,
                    )
                    .clickable { onSelectFace(faceStyle) }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isAodPreview) Color.Black else Color(0xFF141418))
                        .clipToBounds(),
                ) {
                    ChorusClockFaceRenderer(
                        style = faceStyle,
                        palette = palette,
                        colorMode = colorMode,
                        customAccentColor = customAccentColor,
                        isAodMode = isAodPreview,
                        applyBurnInShift = false,
                        previewScaleFactor = spec.previewScaleFactor,
                        previewTimeMillis = previewTimeMillis,
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = variantLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun FamilyClockVariantRow(
    variants: List<FamilyClockVariant>,
    selectedClassic: Boolean,
    selectedFace: ClockFaceStyle?,
    palette: LockscreenArtworkPalette,
    colorMode: LockscreenClockColorMode,
    customAccentColor: Color,
    customFontFamily: LockscreenClockFontFamily,
    customSelectedFontId: String,
    importedFonts: List<ImportedLockscreenFont>,
    isAodPreview: Boolean,
    onSelectVariant: (FamilyClockVariant) -> Unit,
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val previewTimeMillis = rememberClockFacePreviewTimeMillis()
    val sampleTime = remember(is24Hour) {
        val pattern = if (is24Hour) "HH:mm" else "h:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(previewTimeMillis))
    }
    val hourStr = remember(sampleTime) { sampleTime.substringBefore(":") }
    val minStr = remember(sampleTime) { sampleTime.substringAfter(":", "00") }
    val oneUiFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OSWALD) }
    val pixelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.SPACE_GROTESK) }
    val customFont = remember(customFontFamily, customSelectedFontId, importedFonts) {
        LockscreenCustomFontStore.resolveClockFontFamily(
            bundledFamily = customFontFamily,
            selectedCustomFontId = customSelectedFontId,
            importedFonts = importedFonts,
        )
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(variants, key = { it.key }) { variant ->
            val isSelected = when (variant) {
                is FamilyClockVariant.Classic -> selectedClassic
                is FamilyClockVariant.Face -> selectedFace == variant.style
            }
            val cardShape = RoundedCornerShape(18.dp)
            val borderColor = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
            val cardBg = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(96.dp)
                    .clip(cardShape)
                    .background(cardBg)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = cardShape,
                    )
                    .clickable { onSelectVariant(variant) }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isAodPreview) Color.Black else Color(0xFF141418))
                        .clipToBounds(),
                ) {
                    when (variant) {
                        is FamilyClockVariant.Classic -> when (variant.style) {
                            LockscreenClockStyle.ONE_UI -> {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                fontWeight = FontWeight.Bold,
                                                color = if (isAodPreview) Color.White.copy(alpha = 0.78f) else palette.lightVibrant,
                                            )
                                        ) { append(hourStr) }
                                        withStyle(
                                            SpanStyle(
                                                fontWeight = FontWeight.Light,
                                                color = if (isAodPreview) Color.White.copy(alpha = 0.56f) else palette.lightVibrant.copy(alpha = 0.75f),
                                            )
                                        ) { append(":$minStr") }
                                    },
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = oneUiFont),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            LockscreenClockStyle.PIXEL -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = hourStr.padStart(2, '0'),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = pixelFont,
                                            fontWeight = FontWeight.ExtraBold,
                                            lineHeight = 18.sp,
                                        ),
                                        color = if (isAodPreview) Color.White.copy(alpha = 0.78f) else palette.lightVibrant,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    Text(
                                        text = minStr.padStart(2, '0'),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = pixelFont,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 18.sp,
                                        ),
                                        color = if (isAodPreview) Color.White.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.90f),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            else -> {
                                Text(
                                    text = sampleTime,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = customFont,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (isAodPreview) Color.White.copy(alpha = 0.78f) else customAccentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        is FamilyClockVariant.Face -> {
                            val spec = remember(variant.style) { ChorusClockFaceRegistry.specFor(variant.style) }
                            ChorusClockFaceRenderer(
                                style = variant.style,
                                palette = palette,
                                colorMode = colorMode,
                                customAccentColor = customAccentColor,
                                isAodMode = isAodPreview,
                                applyBurnInShift = false,
                                previewScaleFactor = spec.previewScaleFactor,
                                previewTimeMillis = previewTimeMillis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = variant.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

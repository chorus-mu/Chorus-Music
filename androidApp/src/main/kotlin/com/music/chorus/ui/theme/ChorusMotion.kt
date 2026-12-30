package pushkar.chorus.music.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.ui.utils.RenderQualityController
import pushkar.chorus.music.ui.utils.RenderQualityTier

/**
 * Single source of truth for Chorus motion physics across navigation, sheets,
 * player overlays, theme crossfades, and synced lyrics — connected to
 * [RenderQualityController] so motion adapts smoothly to live GPU/thermal state.
 */
object ChorusMotion {
    val EaseGlide = CubicBezierEasing(0.25f, 0.85f, 0.30f, 1.0f)
    val EaseEmphasized = CubicBezierEasing(0.20f, 0.00f, 0.00f, 1.0f)

    const val TAB_DURATION_MS = 220
    const val PAGE_DURATION_MS = 300
    const val COLOR_SWITCH_MS = 420

    val isThermalSafe: Boolean
        get() = RenderQualityController.tier.value == RenderQualityTier.THERMAL_SAFE

    val TabFadeSpec = tween<Float>(durationMillis = TAB_DURATION_MS, easing = EaseGlide)
    val PageSlideSpec = tween<IntOffset>(durationMillis = PAGE_DURATION_MS, easing = EaseGlide)
    val PageFadeSpec = tween<Float>(durationMillis = PAGE_DURATION_MS, easing = EaseGlide)

    // Predictive back stays linear so surfaces track the user's finger 1:1.
    val PredictiveSlideSpec = tween<IntOffset>(durationMillis = PAGE_DURATION_MS, easing = LinearEasing)
    val PredictiveFadeSpec = tween<Float>(durationMillis = PAGE_DURATION_MS, easing = LinearEasing)

    val SheetSpring: AnimationSpec<Dp> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 140f,
        visibilityThreshold = 0.5.dp,
    )

    // Best of both worlds: lively playful bounce with a clean, crisp settle.
    val OverlaySpring = spring<Float>(
        dampingRatio = 0.56f,
        stiffness = 210f,
        visibilityThreshold = 0.0005f,
    )

    // Dedicated zero-bounce, critically-damped motion for the full-player dock & overlays.
    // Prevents alpha overshoot (> 1f) and bounce/jerk when returning to the player deck.
    val DockSpring: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 380f,
        visibilityThreshold = 0.0005f,
    )

    fun dockSpringSpec(): AnimationSpec<Float> =
        if (isThermalSafe) tween(durationMillis = 150, easing = EaseGlide) else DockSpring

    fun dockFadeSpec(): AnimationSpec<Float> =
        tween(durationMillis = if (isThermalSafe) 120 else 180, easing = EaseGlide)

    // Silky, noticeably rubbery spring for every lyric slide & focus scale.
    val LyricSpring = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 210f,
        visibilityThreshold = 0.0005f,
    )

    // LyricClock sampling cadence wired directly to live thermal/GPU state.
    val lyricClockSampleMs: Double
        get() = if (isThermalSafe) 150.0 else 100.0

    // Dedicated zero-bounce motion for full-screen lyrics toggle, disc alpha, and bottom padding.
    fun fullscreenFadeSpec(): AnimationSpec<Float> =
        tween(durationMillis = if (isThermalSafe) 110 else 160, easing = EaseGlide)

    fun fullscreenDpSpec(): AnimationSpec<Dp> =
        tween(durationMillis = if (isThermalSafe) 150 else 220, easing = EaseGlide)

    // Jamming room button press bounce (Create / Join / Leave / mode pills).
    val JammingButtonSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.54f,
        stiffness = 320f,
        visibilityThreshold = 0.001f,
    )

    fun jammingButtonSpec(): AnimationSpec<Float> =
        if (isThermalSafe) tween(durationMillis = 110, easing = EaseGlide) else JammingButtonSpring

    // Silky rubber-band spring shared by outgoing chat send & incoming 3-dot typing morph.
    val JammingChatSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.62f,
        stiffness = 210f,
        visibilityThreshold = 0.002f,
    )

    fun jammingChatSpec(): AnimationSpec<Float> =
        if (isThermalSafe) tween(durationMillis = 150, easing = EaseGlide) else JammingChatSpring

    fun jammingRoomEnterMs(): Int = if (isThermalSafe) 150 else 260
    fun jammingRoomExitMs(): Int = if (isThermalSafe) 110 else 200

    // Playful quick damped spring for Discord-style voice icon wobble on tap.
    fun voiceIconWiggleSpec(): AnimationSpec<Float> =
        if (isThermalSafe) tween(durationMillis = 120, easing = EaseGlide)
        else spring(dampingRatio = 0.42f, stiffness = 520f, visibilityThreshold = 0.01f)

    fun colorSwitchSpec() = tween<androidx.compose.ui.graphics.Color>(
        durationMillis = if (isThermalSafe) 180 else COLOR_SWITCH_MS,
        easing = EaseGlide,
    )
}

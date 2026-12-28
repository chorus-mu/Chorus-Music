package pushkar.chorus.music.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import pushkar.chorus.music.LocalDatabase
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.MonochromeModeKey
import pushkar.chorus.music.ui.theme.LocalNothingTokens
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.utils.rememberPreference

enum class LibraryCardStyle(
    val gradientStart: Color,
    val gradientEnd: Color,
    val defaultSubtitle: String,
) {
    LIKED(
        gradientStart = Color(0xFFD81B60),
        gradientEnd = Color(0xFFFF5252),
        defaultSubtitle = "Your favorites",
    ),
    DOWNLOADED(
        gradientStart = Color(0xFF00695C),
        gradientEnd = Color(0xFF00ACC1),
        defaultSubtitle = "Saved on device",
    ),
    EXPORTED(
        gradientStart = Color(0xFF3949AB),
        gradientEnd = Color(0xFF7E57C2),
        defaultSubtitle = "Exported tracks",
    ),
    IMPORT(
        gradientStart = Color(0xFF1565C0),
        gradientEnd = Color(0xFF29B6F6),
        defaultSubtitle = "External playlists",
    ),
    CACHED(
        gradientStart = Color(0xFFE65100),
        gradientEnd = Color(0xFFFFB300),
        defaultSubtitle = "Quick playback",
    ),
    TOP(
        gradientStart = Color(0xFF6A1B9A),
        gradientEnd = Color(0xFFFF6D00),
        defaultSubtitle = "Most played",
    ),
    LOCAL(
        gradientStart = Color(0xFF1B5E20),
        gradientEnd = Color(0xFF26A69A),
        defaultSubtitle = "Device storage",
    ),
    FOLLOWED_ARTISTS(
        gradientStart = Color(0xFF880E4F),
        gradientEnd = Color(0xFFEC407A),
        defaultSubtitle = "Following",
    ),
}

@Composable
fun AutoPlaylistButton(
    title: String,
    @DrawableRes icon: Int,
    iconTint: Color = Color.White,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: LibraryCardStyle? = null,
    subtitle: String? = style?.defaultSubtitle,
) {
    val resolvedStyle = style ?: remember(icon) {
        val allStyles = LibraryCardStyle.entries
        allStyles[kotlin.math.abs(icon * 31) % allStyles.size]
    }
    val resolvedSubtitle = subtitle ?: resolvedStyle.defaultSubtitle

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "LibraryCardScale",
    )

    val isNothing = MaterialTheme.isNothingTheme
    val isMono by rememberPreference(MonochromeModeKey, defaultValue = false)
    val nothingTokens = LocalNothingTokens.current

    val cardShape = RoundedCornerShape(if (isNothing) 16.dp else 12.dp)
    if (isNothing) {
        Surface(
            shape = cardShape,
            color = nothingTokens.surface1,
            shadowElevation = 0.dp,
            border = BorderStroke(nothingTokens.borderWidth, nothingTokens.border),
            modifier = modifier
                .height(76.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(cardShape)
                .clickable(
                    interactionSource = interactionSource,
                    onClick = onClick,
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(nothingTokens.surface2)
                        .border(nothingTokens.borderWidth, nothingTokens.border, RoundedCornerShape(10.dp)),
                ) {
                    Icon(
                        painter = painterResource(id = icon),
                        contentDescription = null,
                        tint = nothingTokens.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = nothingTokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (resolvedSubtitle.isNotBlank()) {
                        Text(
                            text = resolvedSubtitle.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.4.sp,
                            ),
                            color = nothingTokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        return
    }

    val monoStart = MaterialTheme.colorScheme.surfaceContainerHigh
    val monoEnd = MaterialTheme.colorScheme.surfaceContainer
    val scheme = MaterialTheme.colorScheme
    val isDarkCard = androidx.core.graphics.ColorUtils.calculateLuminance(
        scheme.surface.let { androidx.compose.ui.graphics.Color(it.red, it.green, it.blue, 1f) }
            .let { android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) },
    ) < 0.5
    val (dynamicStart, dynamicEnd) = remember(resolvedStyle, isMono, scheme.primary, scheme.secondary, scheme.tertiary, scheme.surfaceContainerHigh, isDarkCard) {
        if (isMono) {
            monoStart to monoEnd
        } else {
            val base = scheme.surfaceContainerHigh
            val tintAlphaStart = if (isDarkCard) 0.62f else 0.28f
            val tintAlphaEnd = if (isDarkCard) 0.38f else 0.16f
            fun blend(accent: Color, alpha: Float): Color =
                androidx.compose.ui.graphics.lerp(base, accent, alpha)
            when (resolvedStyle) {
                LibraryCardStyle.LIKED -> blend(scheme.primary, tintAlphaStart) to blend(scheme.tertiary, tintAlphaEnd)
                LibraryCardStyle.DOWNLOADED -> blend(scheme.secondary, tintAlphaStart) to blend(scheme.primary, tintAlphaEnd)
                LibraryCardStyle.EXPORTED -> blend(scheme.tertiary, tintAlphaStart) to blend(scheme.secondary, tintAlphaEnd)
                LibraryCardStyle.IMPORT -> blend(scheme.primary, tintAlphaStart) to blend(scheme.secondary, tintAlphaEnd)
                LibraryCardStyle.CACHED -> blend(scheme.tertiary, tintAlphaStart) to blend(scheme.primary, tintAlphaEnd)
                LibraryCardStyle.TOP -> blend(scheme.secondary, tintAlphaStart) to blend(scheme.tertiary, tintAlphaEnd)
                LibraryCardStyle.LOCAL -> blend(scheme.primary, tintAlphaStart * 0.85f) to blend(scheme.tertiary, tintAlphaEnd * 0.85f)
                LibraryCardStyle.FOLLOWED_ARTISTS -> blend(scheme.secondary, tintAlphaStart * 0.90f) to blend(scheme.primary, tintAlphaEnd * 0.90f)
            }
        }
    }
    val accentDot = when (resolvedStyle) {
        LibraryCardStyle.LIKED, LibraryCardStyle.IMPORT, LibraryCardStyle.LOCAL -> scheme.primary
        LibraryCardStyle.DOWNLOADED, LibraryCardStyle.TOP, LibraryCardStyle.FOLLOWED_ARTISTS -> scheme.secondary
        LibraryCardStyle.EXPORTED, LibraryCardStyle.CACHED -> scheme.tertiary
    }
    val backgroundBrush = remember(dynamicStart, dynamicEnd) {
        Brush.linearGradient(colors = listOf(dynamicStart, dynamicEnd))
    }
    val resolvedTextColor = MaterialTheme.colorScheme.onSurface
    val resolvedIconTint = if (isMono) MaterialTheme.colorScheme.onSurface else accentDot
    val borderBrush = remember(isMono, accentDot, scheme.outlineVariant) {
        Brush.linearGradient(
            colors = if (isMono) {
                listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f))
            } else {
                listOf(accentDot.copy(alpha = 0.36f), scheme.outlineVariant.copy(alpha = 0.18f))
            },
        )
    }

    Surface(
        shape = cardShape,
        color = Color.Transparent,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, borderBrush),
        modifier = modifier
            .height(76.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = resolvedIconTint),
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCardMotif(resolvedStyle)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(resolvedIconTint.copy(alpha = if (isMono) 0.14f else 0.18f)),
                ) {
                    Icon(
                        painter = painterResource(id = icon),
                        contentDescription = null,
                        tint = resolvedIconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = resolvedTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (resolvedSubtitle.isNotBlank()) {
                        Text(
                            text = resolvedSubtitle,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = resolvedTextColor.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawCardMotif(style: LibraryCardStyle) {
    val w = size.width
    val h = size.height
    val motifColor = Color.White.copy(alpha = 0.14f)
    val accentColor = Color.White.copy(alpha = 0.22f)

    when (style) {
        LibraryCardStyle.LIKED -> {
            val center = Offset(w * 0.90f, h * 0.35f)
            drawCircle(color = motifColor, radius = h * 0.62f, center = center)
            drawCircle(
                color = accentColor,
                radius = h * 0.38f,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            // Subtle heart silhouette on the trailing edge
            val hx = w * 0.84f
            val hy = h * 0.60f
            val hs = h * 0.22f
            val heart = Path().apply {
                moveTo(hx, hy + hs * 0.7f)
                cubicTo(hx - hs * 1.2f, hy - hs * 0.1f, hx - hs * 0.6f, hy - hs * 1.1f, hx, hy - hs * 0.35f)
                cubicTo(hx + hs * 0.6f, hy - hs * 1.1f, hx + hs * 1.2f, hy - hs * 0.1f, hx, hy + hs * 0.7f)
                close()
            }
            drawPath(path = heart, color = accentColor)
        }

        LibraryCardStyle.DOWNLOADED -> {
            val center = Offset(w * 0.92f, h * 0.85f)
            drawCircle(
                color = motifColor,
                radius = h * 0.78f,
                center = center,
                style = Stroke(width = 6.dp.toPx()),
            )
            drawCircle(
                color = accentColor,
                radius = h * 0.48f,
                center = center,
                style = Stroke(width = 3.dp.toPx()),
            )
            drawCircle(color = motifColor, radius = h * 0.24f, center = center)
        }

        LibraryCardStyle.EXPORTED -> {
            // Layered card-stack silhouette
            val cardW = h * 0.56f
            val cardH = h * 0.68f
            drawRoundRect(
                color = motifColor,
                topLeft = Offset(w * 0.74f, h * 0.24f),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(10.dp.toPx()),
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(w * 0.81f, h * 0.10f),
                size = Size(cardW, cardH),
                cornerRadius = CornerRadius(10.dp.toPx()),
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        LibraryCardStyle.IMPORT -> {
            // Incoming sync arcs & angled stripes
            val center = Offset(w * 0.88f, h * 0.50f)
            drawCircle(
                color = motifColor,
                radius = h * 0.55f,
                center = center,
                style = Stroke(width = 5.dp.toPx()),
            )
            drawLine(
                color = accentColor,
                start = Offset(w * 0.72f, h * 0.95f),
                end = Offset(w * 0.94f, h * 0.05f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = motifColor,
                start = Offset(w * 0.80f, h * 0.95f),
                end = Offset(w * 1.02f, h * 0.05f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        LibraryCardStyle.CACHED -> {
            // Fast-playback lightning bolt + speed lines
            val bolt = Path().apply {
                moveTo(w * 0.88f, h * 0.14f)
                lineTo(w * 0.79f, h * 0.52f)
                lineTo(w * 0.86f, h * 0.52f)
                lineTo(w * 0.81f, h * 0.88f)
                lineTo(w * 0.94f, h * 0.44f)
                lineTo(w * 0.86f, h * 0.44f)
                close()
            }
            drawPath(path = bolt, color = accentColor)
            drawCircle(color = motifColor, radius = h * 0.45f, center = Offset(w * 0.95f, h * 0.20f))
        }

        LibraryCardStyle.TOP -> {
            // Rising 4-bar equalizer / chart
            val barWidth = 6.dp.toPx()
            val gap = 4.dp.toPx()
            val heights = floatArrayOf(0.32f, 0.56f, 0.42f, 0.76f)
            val startX = w - (heights.size * (barWidth + gap)) - 10.dp.toPx()
            heights.forEachIndexed { index, ratio ->
                val barH = h * ratio
                drawRoundRect(
                    color = if (index == heights.lastIndex) accentColor else motifColor,
                    topLeft = Offset(
                        x = startX + index * (barWidth + gap),
                        y = h - barH - 8.dp.toPx(),
                    ),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
        }

        LibraryCardStyle.LOCAL -> {
            // Folder silhouette + mini waveform bars
            val folderTop = h * 0.28f
            val folderLeft = w * 0.74f
            drawRoundRect(
                color = motifColor,
                topLeft = Offset(folderLeft, folderTop - 5.dp.toPx()),
                size = Size(h * 0.30f, 10.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            drawRoundRect(
                color = motifColor,
                topLeft = Offset(folderLeft, folderTop),
                size = Size(h * 0.72f, h * 0.56f),
                cornerRadius = CornerRadius(8.dp.toPx()),
            )
        }

        LibraryCardStyle.FOLLOWED_ARTISTS -> {
            // Overlapping spotlight halo rings
            drawCircle(
                color = motifColor,
                radius = h * 0.44f,
                center = Offset(w * 0.80f, h * 0.65f),
            )
            drawCircle(
                color = accentColor,
                radius = h * 0.36f,
                center = Offset(w * 0.90f, h * 0.35f),
                style = Stroke(width = 2.5.dp.toPx()),
            )
            drawCircle(
                color = motifColor,
                radius = h * 0.22f,
                center = Offset(w * 0.90f, h * 0.35f),
            )
        }
    }
}

@Composable
fun LibraryQuickCardsGrid(
    navController: NavController,
    showLiked: Boolean,
    showDownloaded: Boolean,
    showExported: Boolean,
    showCached: Boolean,
    showTop: Boolean,
    topSize: Int,
    includeLocalAndArtists: Boolean = true,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        maxItemsInEachRow = 2,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        val itemModifier = Modifier.weight(1f)
        if (showLiked) {
            AutoPlaylistButton(
                title = stringResource(R.string.liked),
                icon = R.drawable.favorite,
                style = LibraryCardStyle.LIKED,
                onClick = { navController.navigate("auto_playlist/liked") },
                modifier = itemModifier,
            )
        }
        if (showDownloaded) {
            AutoPlaylistButton(
                title = stringResource(R.string.offline),
                icon = R.drawable.offline,
                style = LibraryCardStyle.DOWNLOADED,
                onClick = { navController.navigate("auto_playlist/downloaded") },
                modifier = itemModifier,
            )
        }
        if (showExported) {
            AutoPlaylistButton(
                title = stringResource(R.string.action_exported),
                icon = R.drawable.file_export,
                style = LibraryCardStyle.EXPORTED,
                onClick = { navController.navigate("auto_playlist/exported") },
                modifier = itemModifier,
            )
        }
        AutoPlaylistButton(
            title = "Soundprint Mix",
            subtitle = "Build & browse smart mixes",
            icon = R.drawable.sparks,
            style = LibraryCardStyle.IMPORT,
            onClick = { navController.navigate("soundprint") },
            modifier = itemModifier,
        )
        if (showCached) {
            AutoPlaylistButton(
                title = stringResource(R.string.cached_playlist),
                icon = R.drawable.cached,
                style = LibraryCardStyle.CACHED,
                onClick = { navController.navigate("cache_playlist/cached") },
                modifier = itemModifier,
            )
        }
        if (showTop) {
            AutoPlaylistButton(
                title = stringResource(R.string.my_top) + " $topSize",
                icon = R.drawable.trending_up,
                style = LibraryCardStyle.TOP,
                onClick = { navController.navigate("top_playlist/$topSize") },
                modifier = itemModifier,
            )
        }
        if (includeLocalAndArtists) {
            AutoPlaylistButton(
                title = stringResource(R.string.filter_local),
                icon = R.drawable.snippet_folder,
                style = LibraryCardStyle.LOCAL,
                onClick = { navController.navigate("local_songs") },
                modifier = itemModifier,
            )
            AutoPlaylistButton(
                title = "Followed Artists",
                icon = R.drawable.subscribed,
                style = LibraryCardStyle.FOLLOWED_ARTISTS,
                onClick = { navController.navigate("followed_artists") },
                modifier = itemModifier,
            )
        }
    }
}

@Composable
fun LibraryPlaylistHeroCard(
    style: LibraryCardStyle,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = LocalNothingTokens.current
    if (isNothing) {
        val cardShape = RoundedCornerShape(16.dp)
        Surface(
            shape = cardShape,
            color = nothingTokens.surface1,
            shadowElevation = 0.dp,
            border = BorderStroke(nothingTokens.borderWidth, nothingTokens.border),
            modifier = modifier.clip(cardShape),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(nothingTokens.surface2)
                        .border(nothingTokens.borderWidth, nothingTokens.border, RoundedCornerShape(16.dp)),
                ) {
                    Icon(
                        painter = painterResource(id = icon),
                        contentDescription = null,
                        tint = nothingTokens.textPrimary,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        }
        return
    }
    val cardShape = RoundedCornerShape(14.dp)
    val isMono by rememberPreference(MonochromeModeKey, defaultValue = false)
    val scheme = MaterialTheme.colorScheme
    val isDarkHero = androidx.core.graphics.ColorUtils.calculateLuminance(
        scheme.surface.let {
            android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
        },
    ) < 0.5
    val (heroStart, heroEnd, heroAccent) = remember(style, isMono, scheme.primary, scheme.secondary, scheme.tertiary, scheme.surfaceContainerHigh, isDarkHero) {
        if (isMono) {
            Triple(scheme.surfaceContainerHigh, scheme.surfaceContainer, scheme.onSurface)
        } else {
            val base = scheme.surfaceContainerHigh
            val sA = if (isDarkHero) 0.68f else 0.34f
            val eA = if (isDarkHero) 0.42f else 0.18f
            fun blend(c: Color, a: Float) = androidx.compose.ui.graphics.lerp(base, c, a)
            when (style) {
                LibraryCardStyle.LIKED -> Triple(blend(scheme.primary, sA), blend(scheme.tertiary, eA), scheme.primary)
                LibraryCardStyle.DOWNLOADED -> Triple(blend(scheme.secondary, sA), blend(scheme.primary, eA), scheme.secondary)
                LibraryCardStyle.EXPORTED -> Triple(blend(scheme.tertiary, sA), blend(scheme.secondary, eA), scheme.tertiary)
                LibraryCardStyle.IMPORT -> Triple(blend(scheme.primary, sA), blend(scheme.secondary, eA), scheme.primary)
                LibraryCardStyle.CACHED -> Triple(blend(scheme.tertiary, sA), blend(scheme.primary, eA), scheme.tertiary)
                LibraryCardStyle.TOP -> Triple(blend(scheme.secondary, sA), blend(scheme.tertiary, eA), scheme.secondary)
                LibraryCardStyle.LOCAL -> Triple(blend(scheme.primary, sA * 0.85f), blend(scheme.tertiary, eA * 0.85f), scheme.primary)
                LibraryCardStyle.FOLLOWED_ARTISTS -> Triple(blend(scheme.secondary, sA * 0.9f), blend(scheme.primary, eA * 0.9f), scheme.secondary)
            }
        }
    }
    val backgroundBrush = remember(heroStart, heroEnd) {
        Brush.linearGradient(colors = listOf(heroStart, heroEnd))
    }
    val borderBrush = remember(isMono, heroAccent, scheme.outlineVariant) {
        Brush.linearGradient(
            colors = if (isMono) {
                listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))
            } else {
                listOf(heroAccent.copy(alpha = 0.42f), scheme.outlineVariant.copy(alpha = 0.18f))
            },
        )
    }

    Surface(
        shape = cardShape,
        color = Color.Transparent,
        shadowElevation = 8.dp,
        border = BorderStroke(1.5.dp, borderBrush),
        modifier = modifier.clip(cardShape),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCardMotif(style)
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(heroAccent.copy(alpha = if (isMono) 0.16f else 0.22f))
                    .border(
                        width = 1.dp,
                        color = heroAccent.copy(alpha = if (isMono) 0.24f else 0.40f),
                        shape = RoundedCornerShape(14.dp),
                    ),
            ) {
                Icon(
                    painter = painterResource(id = icon),
                    contentDescription = null,
                    tint = if (isMono) scheme.onSurface else heroAccent,
                    modifier = Modifier.size(44.dp),
                )
            }
        }
    }
}

@Composable
fun LibraryCardBlurBackground(
    style: LibraryCardStyle,
    modifier: Modifier = Modifier,
) {
    if (MaterialTheme.isNothingTheme) {
        Box(modifier = modifier.background(MaterialTheme.colorScheme.background))
        return
    }
    val isMono by rememberPreference(MonochromeModeKey, defaultValue = false)
    val scheme = MaterialTheme.colorScheme
    val (blurStart, blurEnd) = remember(style, isMono, scheme.primary, scheme.secondary, scheme.tertiary, scheme.surfaceContainerHigh) {
        if (isMono) {
            scheme.surfaceContainerHigh to scheme.surfaceContainer
        } else {
            when (style) {
                LibraryCardStyle.LIKED -> scheme.primary to scheme.tertiary
                LibraryCardStyle.DOWNLOADED -> scheme.secondary to scheme.primary
                LibraryCardStyle.EXPORTED -> scheme.tertiary to scheme.secondary
                LibraryCardStyle.IMPORT -> scheme.primary to scheme.secondary
                LibraryCardStyle.CACHED -> scheme.tertiary to scheme.primary
                LibraryCardStyle.TOP -> scheme.secondary to scheme.tertiary
                LibraryCardStyle.LOCAL -> scheme.primary to scheme.tertiary
                LibraryCardStyle.FOLLOWED_ARTISTS -> scheme.secondary to scheme.primary
            }
        }
    }
    val bgColor = pushkar.chorus.music.ui.theme.pageContainerColor()
    Box(modifier = modifier) {
        // Pure multi-stop vertical gradient (no .blur(64.dp) RenderNode stall / ghosting flash during nav transitions)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to blurStart.copy(alpha = if (isMono) 0.24f else 0.34f),
                        0.32f to blurEnd.copy(alpha = if (isMono) 0.14f else 0.20f),
                        0.68f to blurStart.copy(alpha = 0.06f),
                        1.00f to Color.Transparent,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.58f to Color.Transparent,
                        1.0f to bgColor,
                    ),
                ),
        )
    }
}

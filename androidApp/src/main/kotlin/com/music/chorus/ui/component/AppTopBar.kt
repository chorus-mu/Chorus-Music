package pushkar.chorus.music.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import dev.chrisbanes.haze.HazeState
import pushkar.chorus.music.ui.theme.SFProDisplay
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import coil3.compose.AsyncImage
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.constants.NavigationBarHeight
import pushkar.chorus.music.ui.screens.Screens

@Composable
fun AppTopBar(
    title: String,
    currentRoute: String?,
    isOffline: Boolean,
    showHistoryButton: Boolean,
    accountImageUrl: String?,
    scrollBehavior: TopAppBarScrollBehavior,
    pureBlack: Boolean,
    showRail: Boolean,
    cutoutInsets: WindowInsets,
    onHistoryClick: () -> Unit,
    onStatsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onCreateBlendClick: () -> Unit = {},
    onJammingClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    var showLibraryMenu by remember { mutableStateOf(false) }
    var showJammingSheet by remember { mutableStateOf(false) }
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()

    Box(modifier = modifier.fillMaxWidth()) {
        if (hazeState != null) {
            TopFadeBlur(
                hazeState = hazeState,
                pageColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTop + AppBarHeight + 16.dp),
            )
        }

        TopAppBar(
        title = {
            AppTopBarTitle(text = title)
        },
        navigationIcon = {},
        actions = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 12.dp),
            ) {
                val activeActionKey = when (currentRoute) {
                    Screens.Home.route -> "home"
                    Screens.Library.route -> "library"
                    else -> "none"
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp),
                ) {
                    AnimatedContent(
                        targetState = activeActionKey,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)))
                                .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.85f, animationSpec = tween(120)))
                        },
                        label = "topBarContextAction",
                    ) { key ->
                        when (key) {
                            "home" -> {
                                val jamUnread by pushkar.chorus.music.ui.components.JammingUnreadState.unreadCount.collectAsState()
                                TopBarIconButton(
                                    onClick = onJammingClick,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(R.drawable.group),
                                            contentDescription = "Jamming",
                                            modifier = Modifier.size(24.dp),
                                        )
                                        if (jamUnread > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(8.dp)
                                                    .background(
                                                        color = pushkar.chorus.music.ui.theme.NothingRed,
                                                        shape = CircleShape,
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                            "library" -> {
                                Box {
                                    TopBarIconButton(onClick = { showLibraryMenu = true }) {
                                        Icon(
                                            painter = painterResource(R.drawable.more_vert),
                                            contentDescription = stringResource(R.string.more_options),
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showLibraryMenu,
                                        onDismissRequest = { showLibraryMenu = false },
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        tonalElevation = 0.dp,
                                        shadowElevation = 0.dp,
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.create_playlist)) },
                                            leadingIcon = {
                                                Icon(
                                                    painter = painterResource(R.drawable.add),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            },
                                            onClick = {
                                                showLibraryMenu = false
                                                onCreatePlaylistClick()
                                            }
                                        )

                                        DropdownMenuItem(
                                            text = { Text("Create a Blend") },
                                            leadingIcon = {
                                                Icon(
                                                    painter = painterResource(R.drawable.group),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            },
                                            onClick = {
                                                showLibraryMenu = false
                                                onCreateBlendClick()
                                            }
                                        )

                                        if (showHistoryButton) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.history)) },
                                                leadingIcon = {
                                                    Icon(
                                                        painter = painterResource(R.drawable.music_history),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showLibraryMenu = false
                                                    onHistoryClick()
                                                }
                                            )
                                        }

                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.stats)) },
                                            leadingIcon = {
                                                Icon(
                                                    painter = painterResource(R.drawable.stats),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            },
                                            onClick = {
                                                showLibraryMenu = false
                                                onStatsClick()
                                            }
                                        )
                                    }
                                }
                            }
                            else -> Spacer(Modifier.size(48.dp))
                        }
                    }
                }
                if (!showRail) {
                    Spacer(Modifier.width(48.dp))
                }
            }
        },
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface
        ),
        windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top),
        modifier = Modifier
            .windowInsetsPadding(
                if (showRail) {
                    WindowInsets(left = FloatingRailSlotWidth)
                        .add(
                            WindowInsets.systemBars
                                .only(WindowInsetsSides.Horizontal)
                                .union(cutoutInsets.only(WindowInsetsSides.Start + WindowInsetsSides.End))
                        )
                } else {
                    cutoutInsets.only(WindowInsetsSides.Start + WindowInsetsSides.End)
                }
            )
    )
    }
}

@Composable
fun TopBarAccountButton(
    accountImageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val translation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val ringColor = if (isNothing) tokens.border else MaterialTheme.colorScheme.outlineVariant
    val ringWidth = if (isNothing) tokens.borderWidth else 1.dp
    val iconTint = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant

    TopBarIconButton(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer { translationY = translation.value }
            .pointerInput(Unit) {
                var drag = 0f
                detectVerticalDragGestures(
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        drag += amount
                    },
                    onDragEnd = {
                        if (abs(drag) < 28f) {
                            drag = 0f
                            return@detectVerticalDragGestures
                        }
                        val dir = if (drag > 0f) 9f else -9f
                        drag = 0f
                        scope.launch {
                            translation.snapTo(dir)
                            translation.animateTo(0f, spring())
                        }
                    },
                )
            },
    ) {
        if (!accountImageUrl.isNullOrBlank()) {
            AsyncImage(
                model = accountImageUrl,
                contentDescription = stringResource(R.string.account),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .border(ringWidth, ringColor, CircleShape),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .border(ringWidth, ringColor, CircleShape),
            ) {
                Icon(
                    painter = painterResource(R.drawable.account),
                    contentDescription = stringResource(R.string.account),
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}


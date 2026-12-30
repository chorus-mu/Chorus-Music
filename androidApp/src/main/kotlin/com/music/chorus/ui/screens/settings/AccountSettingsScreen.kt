package pushkar.chorus.music.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.chorus.auth.ChorusAccountManager
import com.music.chorus.sync.AvatarSync
import com.music.innertube.YouTube
import com.music.innertube.utils.parseCookieString
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AccountEmailKey
import pushkar.chorus.music.constants.DiscordTokenKey
import pushkar.chorus.music.constants.InnerTubeCookieKey
import pushkar.chorus.music.constants.LastFMSessionKey
import pushkar.chorus.music.constants.LastFMUsernameKey
import pushkar.chorus.music.constants.ListenBrainzEnabledKey
import pushkar.chorus.music.constants.ListenBrainzTokenKey
import pushkar.chorus.music.constants.UseLoginForBrowse
import pushkar.chorus.music.constants.YtmSyncKey
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.DefaultDialog
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.screens.auth.ChorusAuthSheet
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.AccountSettingsViewModel
import pushkar.chorus.music.viewmodels.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingsScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    highlightKey: String? = null,
) {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val (accountEmail, _) = rememberPreference(AccountEmailKey, "")
    val (innerTubeCookie, onInnerTubeCookieChange) = rememberPreference(InnerTubeCookieKey, "")
    val (discordToken, _) = rememberPreference(DiscordTokenKey, "")
    val (lastfmSession, _) = rememberPreference(LastFMSessionKey, "")
    val (lastfmUsername, _) = rememberPreference(LastFMUsernameKey, "")
    val (listenBrainzEnabled, onListenBrainzEnabledChange) = rememberPreference(ListenBrainzEnabledKey, false)
    val (listenBrainzToken, onListenBrainzTokenChange) = rememberPreference(ListenBrainzTokenKey, "")
    val (useLoginForBrowse, onUseLoginForBrowseChange) = rememberPreference(UseLoginForBrowse, true)
    val (ytmSync, onYtmSyncChange) = rememberPreference(YtmSyncKey, true)
    val (ytmLinkedToChorus, onYtmLinkedToChorusChange) = rememberPreference(
        pushkar.chorus.music.constants.YtmLinkedToChorusKey,
        defaultValue = false,
    )
    val (ytmLinkLastSyncAt, onYtmLinkLastSyncAtChange) = rememberPreference(
        pushkar.chorus.music.constants.YtmLinkLastSyncAtKey,
        defaultValue = 0L,
    )
    var isSyncingYtmLink by remember { mutableStateOf(false) }

    val isYtmLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in parseCookieString(innerTubeCookie)
    }

    val homeViewModel: HomeViewModel = hiltViewModel()
    val accountSettingsViewModel: AccountSettingsViewModel = hiltViewModel()
    val ytmAccountName by homeViewModel.accountName.collectAsState()
    val ytmAccountImageUrl by homeViewModel.accountImageUrl.collectAsState()

    val chorusAccount by remember(context) {
        ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)

    var showChorusAuthSheet by remember { mutableStateOf(false) }
    var showEditChorusNameDialog by remember { mutableStateOf(false) }
    var showChorusLogoutDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showListenBrainzTokenSheet by remember { mutableStateOf(false) }
    var isUploadingAvatar by remember { mutableStateOf(false) }
    val hazeState = remember { HazeState() }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            isUploadingAvatar = true
            scope.launch {
                AvatarSync.uploadFromUri(context, uri)
                isUploadingAvatar = false
            }
        }
    }

    // Flush queued offline edits & refresh account AFTER the page slide-in finishes so frame-0 stays smooth.
    LaunchedEffect(chorusAccount?.userId) {
        if (chorusAccount != null) {
            kotlinx.coroutines.delay(pushkar.chorus.music.ui.theme.ChorusMotion.PAGE_DURATION_MS.toLong())
            ChorusAccountManager.flushOutbox(context)
            ChorusAccountManager.refreshMe(context)
        }
    }

    Scaffold(
        topBar = {
            Box(modifier = Modifier.fillMaxWidth()) {
                TopBarHazeOverlay(
                    hazeState = hazeState,
                    visible = scrollState.value > 0,
                )
                CenterAlignedTopAppBar(
                    title = { AppTopBarTitle(text = stringResource(R.string.account)) },
                    navigationIcon = { TopBarBackButton(navController) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Horizontal,
                    ),
                )
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(padding.calculateTopPadding() + 4.dp))

            // 1. Unified Accounts group (matches Integrations & all themes: Normal, Dynamic, Monochrome, Nothing OS)
            val isChorusSignedIn = !chorusAccount?.username.isNullOrBlank()
            val chorusAvatarUrl = AvatarSync.resolveAvatarUrl(chorusAccount?.avatarUrl)
            val isNothing = MaterialTheme.isNothingTheme
            val nothingTokens = MaterialTheme.nothing
            val actionBg = if (isNothing) NothingRed.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            val actionFg = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
            val actionBorder = if (isNothing) BorderStroke(nothingTokens.borderWidth, NothingRed.copy(alpha = 0.5f)) else null

            Box(modifier = Modifier.fillMaxWidth()) {
                Material3SettingsGroup(
                    scrollState = scrollState,
                    items = listOf(
                    Material3SettingsItem(
                        customIcon = if (isUploadingAvatar || (isChorusSignedIn && !chorusAvatarUrl.isNullOrBlank())) {
                            {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                                        .clickable(enabled = isChorusSignedIn) {
                                        navController.navigate("chorus_profile") { launchSingleTop = true }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isUploadingAvatar) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    } else {
                                        AsyncImage(
                                            model = chorusAvatarUrl,
                                            contentDescription = "Chorus avatar",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        } else {
                            null
                        },
                        tintIcon = !(isUploadingAvatar || (isChorusSignedIn && !chorusAvatarUrl.isNullOrBlank())),
                        icon = if (isUploadingAvatar || (isChorusSignedIn && !chorusAvatarUrl.isNullOrBlank())) {
                            null
                        } else {
                            painterResource(R.drawable.account)
                        },
                        title = {
                            Text(
                                text = if (isChorusSignedIn) {
                                    chorusAccount?.displayName.orEmpty().ifBlank { chorusAccount?.username.orEmpty() }
                                } else {
                                    "Chorus Account"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        description = {
                            Text(
                                text = if (isChorusSignedIn) {
                                    "@${chorusAccount?.username}"
                                } else {
                                    "Sign in to your Chorus account"
                                },
                            )
                        },
                        trailingContent = {
                            if (isChorusSignedIn) {
                                Surface(
                                    onClick = { showChorusLogoutDialog = true },
                                    shape = RoundedCornerShape(50),
                                    color = Color.Transparent,
                                    border = BorderStroke(
                                        width = if (isNothing) nothingTokens.borderWidth else 1.dp,
                                        color = if (isNothing) nothingTokens.border else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    Text(
                                        text = "Sign out",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    )
                                }
                            } else {
                                Surface(
                                    onClick = { showChorusAuthSheet = true },
                                    shape = RoundedCornerShape(50),
                                    color = actionBg,
                                    border = actionBorder,
                                ) {
                                    Text(
                                        text = "Sign in",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = actionFg,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        },
                        onClick = if (isChorusSignedIn) {
                            { navController.navigate("chorus_profile") { launchSingleTop = true } }
                        } else {
                            { showChorusAuthSheet = true }
                        },
                    ),
                    Material3SettingsItem(
                        customIcon = if (isYtmLoggedIn && !ytmAccountImageUrl.isNullOrBlank()) {
                            {
                                AsyncImage(
                                    model = ytmAccountImageUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                            }
                        } else {
                            null
                        },
                        tintIcon = !(isYtmLoggedIn && !ytmAccountImageUrl.isNullOrBlank()),
                        icon = if (isYtmLoggedIn && !ytmAccountImageUrl.isNullOrBlank()) {
                            null
                        } else {
                            painterResource(R.drawable.login)
                        },
                        title = {
                            Text(
                                text = if (isYtmLoggedIn) ytmAccountName.ifBlank { "YouTube Music" } else "YouTube Music",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        description = {
                            Text(
                                text = when {
                                    isYtmLoggedIn && isChorusSignedIn && ytmLinkedToChorus ->
                                        accountEmail.ifBlank { "Linked with @${chorusAccount?.username.orEmpty()} for playback" }
                                    isYtmLoggedIn && isChorusSignedIn ->
                                        accountEmail.ifBlank { "Signed in separately — link below to unify playback" }
                                    isYtmLoggedIn ->
                                        accountEmail.ifBlank { "Connected" }
                                    isChorusSignedIn ->
                                        "Optional — sign in anytime to play your YouTube Music library"
                                    else ->
                                        "Sign in to play your YouTube Music playlists and likes"
                                },
                            )
                        },
                        trailingContent = {
                            if (isYtmLoggedIn) {
                                Surface(
                                    onClick = { showLogoutDialog = true },
                                    shape = RoundedCornerShape(50),
                                    color = Color.Transparent,
                                    border = BorderStroke(
                                        width = if (isNothing) nothingTokens.borderWidth else 1.dp,
                                        color = if (isNothing) nothingTokens.border else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_logout),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    )
                                }
                            } else {
                                Surface(
                                    onClick = { navController.navigate("login") },
                                    shape = RoundedCornerShape(50),
                                    color = actionBg,
                                    border = actionBorder,
                                ) {
                                    Text(
                                        text = "Sign in",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = actionFg,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        },
                        onClick = if (isYtmLoggedIn) {
                            { navController.navigate("account") { launchSingleTop = true } }
                        } else {
                            { navController.navigate("login") }
                        },
                    ),
                ),
            )
                if (isChorusSignedIn && isYtmLoggedIn && ytmLinkedToChorus) {
                    Surface(
                        shape = CircleShape,
                        color = if (isNothing) nothingTokens.surface1 else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            width = if (isNothing) nothingTokens.borderWidth else 1.dp,
                            color = if (isNothing) nothingTokens.border else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .size(26.dp)
                            .align(Alignment.Center),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = "Linked accounts",
                                tint = actionFg,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isYtmLoggedIn) {
                Material3SettingsGroup(
                    scrollState = scrollState,
                    title = stringResource(R.string.settings_section_player_content),
                    items = buildList {
                        if (isChorusSignedIn) {
                            add(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.link),
                                    title = { Text("Link with Chorus") },
                                    description = {
                                        Text(
                                            if (ytmLinkedToChorus) {
                                                val ago = if (ytmLinkLastSyncAt > 0L) {
                                                    " · Synced ${android.text.format.DateUtils.getRelativeTimeSpanString(ytmLinkLastSyncAt)}"
                                                } else ""
                                                "Optional playback link active$ago. Chorus name & avatar stay separate."
                                            } else {
                                                "Optional — sync playlists, likes & playback with @${chorusAccount?.username.orEmpty()}. Cookies stay on device."
                                            },
                                        )
                                    },
                                    trailingContent = {
                                        Switch(
                                            checked = ytmLinkedToChorus,
                                            enabled = !isSyncingYtmLink,
                                            onCheckedChange = { enabled ->
                                                onYtmLinkedToChorusChange(enabled)
                                                if (enabled) {
                                                    YouTube.useLoginForBrowse = true
                                                    onUseLoginForBrowseChange(true)
                                                    isSyncingYtmLink = true
                                                    scope.launch {
                                                        runCatching {
                                                            homeViewModel.syncUtils.performFullSyncSuspend()
                                                        }.let { }
                                                        onYtmLinkLastSyncAtChange(System.currentTimeMillis())
                                                        isSyncingYtmLink = false
                                                        homeViewModel.refresh()
                                                    }
                                                }
                                            },
                                            thumbContent = {
                                                Icon(
                                                    painter = painterResource(
                                                        id = if (ytmLinkedToChorus) R.drawable.check else R.drawable.close,
                                                    ),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                                )
                                            },
                                        )
                                    },
                                    onClick = {
                                        if (isSyncingYtmLink) return@Material3SettingsItem
                                        val next = !ytmLinkedToChorus
                                        onYtmLinkedToChorusChange(next)
                                        if (next) {
                                            YouTube.useLoginForBrowse = true
                                            onUseLoginForBrowseChange(true)
                                            isSyncingYtmLink = true
                                            scope.launch {
                                                runCatching {
                                                    homeViewModel.syncUtils.performFullSyncSuspend()
                                                }.let { }
                                                onYtmLinkLastSyncAtChange(System.currentTimeMillis())
                                                isSyncingYtmLink = false
                                                homeViewModel.refresh()
                                            }
                                        }
                                    },
                                )
                            )
                            if (ytmLinkedToChorus) {
                                add(
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.sync),
                                        title = { Text(if (isSyncingYtmLink) "Syncing YouTube Music…" else "Sync YouTube Music now") },
                                        onClick = {
                                            if (isSyncingYtmLink) return@Material3SettingsItem
                                            isSyncingYtmLink = true
                                            scope.launch {
                                                runCatching {
                                                    homeViewModel.syncUtils.performFullSyncSuspend()
                                                }.let { }
                                                onYtmLinkLastSyncAtChange(System.currentTimeMillis())
                                                isSyncingYtmLink = false
                                                homeViewModel.refresh()
                                            }
                                        },
                                    )
                                )
                            }
                        }
                        add(
                            Material3SettingsItem(
                                isHighlighted = highlightKey == stringResource(R.string.more_content),
                                icon = painterResource(R.drawable.add_circle),
                                title = { Text(stringResource(R.string.more_content)) },
                                trailingContent = {
                                    Switch(
                                        checked = useLoginForBrowse,
                                        onCheckedChange = {
                                            YouTube.useLoginForBrowse = it
                                            onUseLoginForBrowseChange(it)
                                        },
                                        thumbContent = {
                                            Icon(
                                                painter = painterResource(
                                                    id = if (useLoginForBrowse) R.drawable.check else R.drawable.close,
                                                ),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        },
                                    )
                                },
                                onClick = {
                                    val newValue = !useLoginForBrowse
                                    YouTube.useLoginForBrowse = newValue
                                    onUseLoginForBrowseChange(newValue)
                                },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                isHighlighted = highlightKey == stringResource(R.string.yt_sync),
                                icon = painterResource(R.drawable.cached),
                            title = { Text(stringResource(R.string.yt_sync)) },
                            trailingContent = {
                                Switch(
                                    checked = ytmSync,
                                    onCheckedChange = onYtmSyncChange,
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (ytmSync) R.drawable.check else R.drawable.close,
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onYtmSyncChange(!ytmSync) },
                        ),
                        )
                    },
                )

                Spacer(modifier = Modifier.height(16.dp))
            }

            Material3SettingsGroup(
                scrollState = scrollState,
                title = stringResource(R.string.integrations),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.ic_import_apps),
                        title = { Text("Import from other apps") },
                        description = { Text("Connect Spotify and bring your playlists & saved tracks") },
                        onClick = { navController.navigate("settings/spotify_import") },
                    ),
                    Material3SettingsItem(
                        isHighlighted = highlightKey == stringResource(R.string.discord_integration),
                        icon = painterResource(R.drawable.discord),
                        title = { Text(stringResource(R.string.discord_integration)) },
                        description = { Text(if (discordToken.isNotBlank()) "Connected" else "Not connected") },
                        onClick = { navController.navigate("settings/discord") },
                    ),
                    Material3SettingsItem(
                        isHighlighted = highlightKey == stringResource(R.string.lastfm_integration),
                        icon = painterResource(R.drawable.ic_lastfm),
                        title = { Text(stringResource(R.string.lastfm_integration)) },
                        description = {
                            Text(
                                if (lastfmSession.isNotBlank()) {
                                    "Connected as ${lastfmUsername.ifBlank { "Last.fm" }}"
                                } else {
                                    "Not connected"
                                },
                            )
                        },
                        onClick = { navController.navigate("settings/lastfm") },
                    ),
                    Material3SettingsItem(
                        isHighlighted = highlightKey == stringResource(R.string.listenbrainz_scrobbling),
                        icon = painterResource(R.drawable.ic_listenbrainz),
                        title = { Text(stringResource(R.string.listenbrainz_scrobbling)) },
                        description = {
                            Text(if (listenBrainzToken.isNotBlank()) "Token configured" else "Tap below to add user token")
                        },
                        trailingContent = {
                            Switch(
                                checked = listenBrainzEnabled,
                                onCheckedChange = onListenBrainzEnabledChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (listenBrainzEnabled) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onListenBrainzEnabledChange(!listenBrainzEnabled) },
                    ),
                    Material3SettingsItem(
                        isHighlighted = highlightKey == stringResource(R.string.set_listenbrainz_token),
                        icon = painterResource(R.drawable.edit),
                        title = {
                            Text(
                                if (listenBrainzToken.isBlank()) {
                                    stringResource(R.string.set_listenbrainz_token)
                                } else {
                                    "Manage ListenBrainz token"
                                },
                            )
                        },
                        onClick = { showListenBrainzTokenSheet = true },
                    ),
                ),
            )

            Spacer(modifier = Modifier.height(24.dp))
            Spacer(
                Modifier.windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom),
                ),
            )
        }

        if (showChorusAuthSheet) {
            ChorusAuthSheet(
                onDismiss = { showChorusAuthSheet = false },
                onAuthenticated = { showChorusAuthSheet = false },
            )
        }

        if (showEditChorusNameDialog && chorusAccount != null) {
            var draftName by remember(chorusAccount?.displayName) {
                mutableStateOf(chorusAccount?.displayName.orEmpty())
            }
            DefaultDialog(
                onDismiss = { showEditChorusNameDialog = false },
                title = { Text("Edit display name") },
                buttons = {
                    TextButton(onClick = { showEditChorusNameDialog = false }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Button(
                        onClick = {
                            val next = draftName.trim()
                            showEditChorusNameDialog = false
                            scope.launch {
                                ChorusAccountManager.updateProfile(context, displayName = next)
                            }
                        },
                    ) {
                        Text("Save")
                    }
                },
            ) {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { if (it.length <= 48) draftName = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (showChorusLogoutDialog) {
            var alsoSignOutYtm by remember { mutableStateOf(isYtmLoggedIn) }
            DefaultDialog(
                onDismiss = { showChorusLogoutDialog = false },
                title = { Text("Sign out of Chorus Account?") },
                buttons = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isYtmLoggedIn) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                androidx.compose.material3.Checkbox(
                                    checked = alsoSignOutYtm,
                                    onCheckedChange = { alsoSignOutYtm = it },
                                )
                                Text(
                                    text = "Also sign out of YouTube Music",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        Text(
                            text = "Signing out disconnects Spotify, Discord, Last.fm, and ListenBrainz on this device. Your playlists, imports, and stats stay saved under @${chorusAccount?.username.orEmpty()} for when you sign back in.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                showChorusLogoutDialog = false
                                scope.launch {
                                    ChorusAccountManager.logout(
                                        context = context,
                                        revokeAllDevices = false,
                                        disconnectIntegrations = true,
                                        includeYouTubeMusic = alsoSignOutYtm,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Sign out this device")
                        }
                        FilledTonalButton(
                            onClick = {
                                showChorusLogoutDialog = false
                                scope.launch {
                                    ChorusAccountManager.logout(
                                        context = context,
                                        revokeAllDevices = true,
                                        disconnectIntegrations = true,
                                        includeYouTubeMusic = alsoSignOutYtm,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Sign out all devices",
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        TextButton(
                            onClick = {
                                showChorusLogoutDialog = false
                                navController.navigate("chorus_profile")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Manage or delete account",
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        TextButton(
                            onClick = { showChorusLogoutDialog = false },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    }
                },
            ) {
                Text(
                    text = "Your Jamming rooms and Blends stay saved on the server under @${chorusAccount?.username.orEmpty()}.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (showLogoutDialog) {
            DefaultDialog(
                onDismiss = { showLogoutDialog = false },
                title = { Text(stringResource(R.string.logout_dialog_title)) },
                buttons = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                accountSettingsViewModel.logoutKeepData(context, onInnerTubeCookieChange)
                                showLogoutDialog = false
                                navController.navigateUp()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.logout_keep_data))
                        }

                        FilledTonalButton(
                            onClick = {
                                accountSettingsViewModel.logoutAndClearSyncedContent(context, onInnerTubeCookieChange)
                                showLogoutDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.logout_clear_data),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        TextButton(
                            onClick = { showLogoutDialog = false },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    }
                },
            ) {
                Text(
                    text = stringResource(R.string.logout_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }

        if (showListenBrainzTokenSheet) {
            ListenBrainzTokenSheet(
                initialToken = listenBrainzToken,
                onDismiss = { showListenBrainzTokenSheet = false },
                onSave = { token ->
                    onListenBrainzTokenChange(token.trim())
                    showListenBrainzTokenSheet = false
                },
                onClear = {
                    onListenBrainzTokenChange("")
                    onListenBrainzEnabledChange(false)
                    showListenBrainzTokenSheet = false
                },
                onOpenSettings = { uriHandler.openUri("https://listenbrainz.org/settings/") },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListenBrainzTokenSheet(
    initialToken: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val sheetState = pushkar.chorus.music.ui.component.rememberExpandedSheetState()
    val tokenState = androidx.compose.foundation.text.input.rememberTextFieldState(initialText = initialToken)
    val token = tokenState.text.toString()
    var visible by remember { mutableStateOf(false) }

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "ListenBrainz User Token",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.listenbrainz_scrobbling_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.material3.OutlinedSecureTextField(
                state = tokenState,
                label = { Text("User token") },
                textObfuscationMode = if (visible) {
                    androidx.compose.foundation.text.input.TextObfuscationMode.Visible
                } else {
                    androidx.compose.foundation.text.input.TextObfuscationMode.RevealLastTyped
                },
                trailingIcon = {
                    TextButton(onClick = { visible = !visible }) {
                        Text(if (visible) "Hide" else "Show")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = onOpenSettings) {
                Text("Open listenbrainz.org/settings")
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (initialToken.isNotBlank()) {
                    OutlinedButton(
                        onClick = onClear,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Disconnect")
                    }
                }
                Button(
                    onClick = { onSave(token) },
                    enabled = token.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

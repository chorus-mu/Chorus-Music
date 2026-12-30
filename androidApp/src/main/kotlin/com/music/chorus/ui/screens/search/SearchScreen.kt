@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.screens.search
import pushkar.chorus.music.ui.utils.navigateToArtist

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.utils.YouTubeUrlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalIsOffline
import pushkar.chorus.music.LocalIsPlayerExpanded
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.LocalSnackbarHostState
import pushkar.chorus.music.constants.PauseSearchHistoryKey
import pushkar.chorus.music.constants.SearchSource
import pushkar.chorus.music.constants.SearchSourceKey
import pushkar.chorus.music.db.entities.SearchHistory
import pushkar.chorus.music.playback.queues.YouTubeQueue
import pushkar.chorus.music.ui.component.ChorusSearchField
import pushkar.chorus.music.ui.component.PillSegmentedControl
import pushkar.chorus.music.ui.component.TopFadeBlur
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.HomeViewModel
import java.net.URLEncoder

@Composable
fun SearchScreen(
    navController: NavController,
    pureBlack: Boolean
) {
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val isPlayerExpanded = LocalIsPlayerExpanded.current
    val playerConnection = LocalPlayerConnection.current
    val isOffline = LocalIsOffline.current
    val snackbarHostState = LocalSnackbarHostState.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val homeViewModel: HomeViewModel = hiltViewModel()
    val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()

    var searchSource by rememberEnumPreference(SearchSourceKey, SearchSource.ONLINE)
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }
    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)
    var isFirstLaunch by rememberSaveable { mutableStateOf(true) }
    val context = LocalContext.current
    var showVoiceSearchSheet by rememberSaveable { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showVoiceSearchSheet = true
        } else {
            coroutineScope.launch {
                snackbarHostState?.currentSnackbarData?.dismiss()
                snackbarHostState?.showSnackbar(
                    context.getString(pushkar.chorus.music.R.string.voice_search_permission_denied),
                )
            }
        }
    }

    val onSearch: (String) -> Unit = remember(navController, playerConnection, pauseSearchHistory, coroutineScope, database, isOffline, searchSource, snackbarHostState) {
        { searchQuery ->
            val trimmed = searchQuery.trim()
            if (trimmed.isNotEmpty()) {
                keyboardController?.hide()
                focusManager.clearFocus()
                if (searchSource == SearchSource.LOCAL) {
                    return@remember
                }
                if (searchSource == SearchSource.ONLINE && isOffline) {
                    coroutineScope.launch {
                        snackbarHostState?.currentSnackbarData?.dismiss()
                        snackbarHostState?.showSnackbar("You need an internet connection to access the search.")
                    }
                } else {
                when (val parsedUrl = YouTubeUrlParser.parse(trimmed)) {
                    is YouTubeUrlParser.ParsedUrl.Video -> {
                        playerConnection?.playQueue(
                            YouTubeQueue(
                                WatchEndpoint(videoId = parsedUrl.id),
                            ),
                        )
                    }

                    is YouTubeUrlParser.ParsedUrl.Artist -> {
                        navController.navigateToArtist(parsedUrl.id)
                    }

                    null -> {
                        val encoded = URLEncoder.encode(trimmed, "UTF-8")
                        navController.navigate("search/$encoded") {
                            launchSingleTop = true
                        }
                    }
                }

                if (!pauseSearchHistory) {
                    coroutineScope.launch(Dispatchers.IO) {
                        try {
                            database.query {
                                insert(SearchHistory(query = trimmed))
                            }
                        } catch (e: Exception) {
                            pushkar.chorus.music.utils.reportException(e)
                        }
                    }
                }
                }
            }
        }
    }

    if (showVoiceSearchSheet) {
        pushkar.chorus.music.ui.component.VoiceSearchSheet(
            onDismiss = { showVoiceSearchSheet = false },
            onResult = { spokenText ->
                showVoiceSearchSheet = false
                query = TextFieldValue(spokenText, TextRange(spokenText.length))
                onSearch(spokenText)
            },
        )
    }

    val topPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val searchHazeState = remember { HazeState() }
    val density = LocalDensity.current
    var headerHeightDp by remember { mutableStateOf(topPadding + 64.dp) }
    val hasGradientWash = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    val pageColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.background

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (hasGradientWash) Color.Transparent else pageColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = searchHazeState)
        ) {
            when (searchSource) {
                SearchSource.LOCAL -> LibrarySearchScreen(
                    query = query.text,
                    navController = navController,
                    onDismiss = { focusManager.clearFocus() },
                    pureBlack = pureBlack,
                    topPadding = headerHeightDp,
                )

                SearchSource.ONLINE -> OnlineSearchScreen(
                    query = query.text,
                    onQueryChange = { query = it },
                    navController = navController,
                    onSearch = onSearch,
                    onDismiss = { focusManager.clearFocus() },
                    pureBlack = pureBlack,
                    topPadding = headerHeightDp,
                )
            }
        }

        TopFadeBlur(
            hazeState = searchHazeState,
            pageColor = pageColor,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(headerHeightDp + 16.dp),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    headerHeightDp = with(density) { size.height.toDp() }
                }
                .padding(top = topPadding + 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, bottom = 6.dp),
            ) {
                ChorusSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    onSubmit = { onSearch(query.text) },
                    focusRequester = focusRequester,
                    onVoiceClick = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            showVoiceSearchSheet = true
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    placeholder = when (searchSource) {
                        SearchSource.LOCAL -> "Library"
                        SearchSource.ONLINE -> stringResource(pushkar.chorus.music.R.string.search_online)
                    },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(4.dp))
                Spacer(Modifier.width(48.dp))
            }

            AnimatedVisibility(
                visible = query.text.isEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (MaterialTheme.isNothingTheme) {
                        pushkar.chorus.music.ui.component.NothingDottedDivider(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    PillSegmentedControl(
                        options = listOf("Online", "Library"),
                        selectedIndex = if (searchSource == SearchSource.ONLINE) 0 else 1,
                        onSelect = { index ->
                            searchSource = if (index == 0) SearchSource.ONLINE else SearchSource.LOCAL
                        },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                    )
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, isPlayerExpanded) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (isPlayerExpanded) {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    } else if (isFirstLaunch) {
                        try {
                            focusRequester.requestFocus()
                        } catch (_: Exception) {
                        }
                        isFirstLaunch = false
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }

                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        if (isPlayerExpanded) {
            keyboardController?.hide()
            focusManager.clearFocus()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showVoiceSearchSheet) {
        pushkar.chorus.music.ui.component.VoiceSearchSheet(
            onDismiss = { showVoiceSearchSheet = false },
            onResult = { spokenText ->
                showVoiceSearchSheet = false
                query = TextFieldValue(spokenText, TextRange(spokenText.length))
                onSearch(spokenText)
            },
        )
    }
}

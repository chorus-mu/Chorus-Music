package pushkar.chorus.music.ui.screens

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import pushkar.chorus.music.ui.component.TopBarActionGroup
import pushkar.chorus.music.ui.component.TopBarActionGroupItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import pushkar.chorus.music.MainActivity
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.constants.MonochromeModeKey
import pushkar.chorus.music.constants.NothingThemeKey
import pushkar.chorus.music.constants.PureBlackKey
import pushkar.chorus.music.ui.screens.settings.DarkMode
import pushkar.chorus.music.ui.theme.LocalNothingTokens
import pushkar.chorus.music.ui.component.NothingDottedDivider
import pushkar.chorus.music.ui.theme.chorusmusicTheme
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.utils.CrashHandler
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CrashActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val crashLog = CrashHandler.readCrashLog(this, intent) ?: getString(R.string.crash_no_log)

        setContent {
            val enableDarkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
            val pureBlack by rememberPreference(PureBlackKey, defaultValue = false)
            val monochromeMode by rememberPreference(MonochromeModeKey, defaultValue = false)
            val nothingTheme by rememberPreference(NothingThemeKey, defaultValue = false)
            val useDarkTheme = when (enableDarkTheme) {
                DarkMode.ON -> true
                DarkMode.OFF -> false
                DarkMode.AUTO -> isSystemInDarkTheme()
            }
            chorusmusicTheme(
                darkTheme = useDarkTheme,
                pureBlack = pureBlack,
                isMonochrome = monochromeMode,
                isNothingTheme = nothingTheme,
            ) {
                CrashScreen(
                    crashLog = crashLog,
                    onClose = {
                        CrashHandler.clearPendingCrashReport(this)
                        finishAffinity()
                    },
                    onRestart = {
                        CrashHandler.clearPendingCrashReport(this)
                        val restartIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        }
                        startActivity(restartIntent)
                        finishAffinity()
                    },
                    onShare = { shareCrashLog(crashLog) },
                    onCopy = { copyToClipboard(crashLog) }
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            CrashHandler.clearPendingCrashReport(this)
        }
        super.onDestroy()
    }

    private fun copyToClipboard(crashLog: String) {
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val clip = android.content.ClipData.newPlainText("CrashLog", crashLog)
        cm.setPrimaryClip(clip)
        android.widget.Toast.makeText(this, R.string.copied_to_clipboard, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun shareCrashLog(crashLog: String) {
        try {

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "chorusmusic_crash_$timestamp.txt"
            val crashFile = File(cacheDir, fileName)
            crashFile.writeText(crashLog)

            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.FileProvider",
                crashFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, getString(R.string.crash_report_subject))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            startActivity(Intent.createChooser(shareIntent, getString(R.string.crash_share_title)))
        } catch (e: Exception) {

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, crashLog)
                putExtra(Intent.EXTRA_SUBJECT, getString(R.string.crash_report_subject))
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.crash_share_title)))
        }
    }
}

@Composable
fun CrashScreen(
    crashLog: String,
    onClose: () -> Unit,
    onRestart: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = LocalNothingTokens.current
    val bgColor = if (isNothing) nothingTokens.canvas else MaterialTheme.colorScheme.surface
    val hazeState = remember { HazeState() }
    var hazeReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(260L)
        hazeReady = true
    }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isNothing) Modifier.hazeSource(state = hazeState) else Modifier)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = statusBarTop + 64.dp + if (isNothing) 12.dp else 8.dp)
                .navigationBarsPadding(),
        ) {
            Text(
                text = stringResource(R.string.crash_description),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isNothing) nothingTokens.surface1 else MaterialTheme.colorScheme.surfaceContainerHighest)
                    .then(
                        if (isNothing) {
                            Modifier.border(nothingTokens.borderWidth, nothingTokens.border, RoundedCornerShape(16.dp))
                        } else {
                            Modifier
                        }
                    )
                    .padding(16.dp)
            ) {
                Text(
                    text = crashLog,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }

            Spacer(modifier = Modifier.height(96.dp))
        }

        if (hazeReady && !isNothing) {
            TopBarHazeOverlay(hazeState = hazeState)
        }

        Column(modifier = Modifier.align(Alignment.TopCenter)) {
            TopAppBar(
                title = {
                    Text(
                        text = if (isNothing) stringResource(R.string.crash_title).uppercase() else stringResource(R.string.crash_title),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    TopBarActionGroup {
                        TopBarActionGroupItem(onClick = onRestart) {
                            Icon(
                                painter = painterResource(R.drawable.refresh),
                                contentDescription = stringResource(R.string.restart),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        TopBarActionGroupItem(onClick = onCopy) {
                            Icon(
                                painter = painterResource(R.drawable.content_copy),
                                contentDescription = stringResource(R.string.copy_logs),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        TopBarActionGroupItem(onClick = onClose) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = stringResource(R.string.crash_close),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
            if (isNothing) {
                NothingDottedDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
        }

        ExtendedFloatingActionButton(
            onClick = onShare,
            icon = {
                Icon(
                    painter = painterResource(R.drawable.share),
                    contentDescription = null
                )
            },
            text = {
                Text(
                    if (isNothing) stringResource(R.string.crash_share_logs).uppercase()
                    else stringResource(R.string.crash_share_logs)
                )
            },
            shape = if (isNothing) CircleShape else FloatingActionButtonDefaults.extendedFabShape,
            containerColor = if (isNothing) nothingTokens.textPrimary else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (isNothing) nothingTokens.canvas else MaterialTheme.colorScheme.onPrimaryContainer,
            elevation = if (isNothing) FloatingActionButtonDefaults.elevation(0.dp, 0.dp) else FloatingActionButtonDefaults.elevation(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp),
        )
    }
}

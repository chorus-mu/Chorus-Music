package pushkar.chorus.music.ui.component

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import java.util.Locale

private enum class VoiceListenState {
    LISTENING,
    ERROR,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSearchSheet(
    onDismiss: () -> Unit,
    onResult: (String) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val recognitionLanguage = Locale.getDefault().toLanguageTag()

    var listenState by remember { mutableStateOf(VoiceListenState.LISTENING) }
    var partialText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var rmsLevel by remember { mutableFloatStateOf(0f) }
    var retryToken by remember { mutableIntStateOf(0) }

    val fallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                onResult(spoken)
            } else {
                onDismiss()
            }
        } else {
            onDismiss()
        }
    }

    val recognizerAvailable = remember(context) {
        SpeechRecognizer.isRecognitionAvailable(context)
    }

    LaunchedEffect(recognizerAvailable, recognitionLanguage) {
        if (!recognizerAvailable) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognitionLanguage)
                putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.voice_search_prompt))
            }
            val started = runCatching { fallbackLauncher.launch(intent) }.isSuccess
            if (!started) {
                listenState = VoiceListenState.ERROR
                errorMessage = context.getString(R.string.voice_search_unavailable)
            }
        }
    }

    if (recognizerAvailable) {
        DisposableEffect(retryToken, recognitionLanguage) {
            listenState = VoiceListenState.LISTENING
            errorMessage = null
            partialText = ""
            rmsLevel = 0f

            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognitionLanguage)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }

            recognizer.setRecognitionListener(
                object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }

                    override fun onBeginningOfSpeech() {
                        listenState = VoiceListenState.LISTENING
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // SpeechRecognizer reports ~[-2, 10] dB; normalize smoothly to [0, 1]
                        rmsLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        rmsLevel = 0.15f
                    }

                    override fun onError(error: Int) {
                        rmsLevel = 0f
                        listenState = VoiceListenState.ERROR
                        errorMessage = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                            -> context.getString(R.string.voice_search_no_match)

                            SpeechRecognizer.ERROR_AUDIO ->
                                context.getString(R.string.voice_search_audio_error)

                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                            -> context.getString(R.string.voice_search_network_error)

                            else -> context.getString(R.string.voice_search_no_match)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val spoken = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (spoken.isNotEmpty()) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onResult(spoken)
                        } else {
                            listenState = VoiceListenState.ERROR
                            errorMessage = context.getString(R.string.voice_search_no_match)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotEmpty()) {
                            partialText = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                },
            )

            runCatching { recognizer.startListening(intent) }.onFailure {
                listenState = VoiceListenState.ERROR
                errorMessage = context.getString(R.string.voice_search_unavailable)
            }

            onDispose {
                runCatching {
                    recognizer.stopListening()
                    recognizer.cancel()
                    recognizer.destroy()
                }
            }
        }
    }

    val smoothLevel by animateFloatAsState(
        targetValue = if (listenState == VoiceListenState.LISTENING) rmsLevel else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "voiceRmsLevel",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "voiceIdlePulse")
    val idlePulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "voiceOrbPulse",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            Text(
                text = if (listenState == VoiceListenState.LISTENING) {
                    stringResource(R.string.voice_search_listening)
                } else {
                    stringResource(R.string.voice_search_error_title)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (listenState == VoiceListenState.LISTENING) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )

            Spacer(Modifier.height(28.dp))

            // Audio-reactive glowing orb
            val isListening = listenState == VoiceListenState.LISTENING
            val primaryColor = MaterialTheme.colorScheme.primary
            val tertiaryColor = MaterialTheme.colorScheme.tertiary
            val outerScale = if (isListening) 1f + (idlePulse * 0.14f) + (smoothLevel * 0.48f) else 0.96f
            val midScale = if (isListening) 1f + (idlePulse * 0.08f) + (smoothLevel * 0.28f) else 0.98f
            val coreScale = if (isListening) 1f + (smoothLevel * 0.12f) else 1f

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(164.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(144.dp)
                        .graphicsLayer {
                            scaleX = outerScale
                            scaleY = outerScale
                            alpha = if (isListening) 0.16f + (smoothLevel * 0.22f) else 0.08f
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(primaryColor, tertiaryColor.copy(alpha = 0.4f), Color.Transparent),
                            ),
                        ),
                )

                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .graphicsLayer {
                            scaleX = midScale
                            scaleY = midScale
                            alpha = if (isListening) 0.28f + (smoothLevel * 0.26f) else 0.12f
                        }
                        .clip(CircleShape)
                        .background(
                            if (isListening) primaryColor.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                )

                Surface(
                    shape = CircleShape,
                    color = if (isListening) primaryColor else MaterialTheme.colorScheme.surfaceContainerHighest,
                    shadowElevation = if (isListening) 12.dp else 2.dp,
                    modifier = Modifier
                        .size(84.dp)
                        .graphicsLayer {
                            scaleX = coreScale
                            scaleY = coreScale
                        }
                        .border(
                            width = 1.5.dp,
                            color = Color.White.copy(alpha = if (isListening) 0.35f else 0.12f),
                            shape = CircleShape,
                        )
                        .clip(CircleShape)
                        .clickable {
                            if (!isListening) {
                                retryToken++
                            }
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.mic),
                            contentDescription = stringResource(R.string.voice_search),
                            tint = if (isListening) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // 7-bar reactive equalizer strip
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(28.dp),
            ) {
                val weights = remember { listOf(0.42f, 0.72f, 0.95f, 1.0f, 0.95f, 0.72f, 0.42f) }
                weights.forEachIndexed { index, weight ->
                    val phase = ((idlePulse + index * 0.14f) % 1f)
                    val wave = if (isListening) {
                        (0.24f + (smoothLevel * 0.76f * weight) + (phase * 0.18f * weight)).coerceIn(0.18f, 1f)
                    } else {
                        0.18f
                    }
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(24.dp * wave)
                            .clip(CircleShape)
                            .background(
                                if (isListening) primaryColor.copy(alpha = 0.75f + 0.25f * weight)
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            AnimatedContent(
                targetState = when {
                    listenState == VoiceListenState.ERROR -> errorMessage.orEmpty()
                    partialText.isNotEmpty() -> partialText
                    else -> stringResource(R.string.voice_search_prompt)
                },
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                label = "voiceTranscript",
            ) { displayText ->
                Text(
                    text = displayText,
                    style = if (partialText.isNotEmpty() && listenState == VoiceListenState.LISTENING) {
                        MaterialTheme.typography.headlineSmall
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    fontWeight = if (partialText.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (partialText.isNotEmpty() && listenState == VoiceListenState.LISTENING) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(24.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (listenState == VoiceListenState.ERROR) {
                    FilledTonalButton(
                        onClick = { retryToken++ },
                        shape = ButtonDefaults.shape,
                    ) {
                        Text(text = stringResource(R.string.retry))
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    shape = ButtonDefaults.shape,
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            }
        }
    }
}

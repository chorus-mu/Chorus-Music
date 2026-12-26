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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val sheetState = androidx.compose.material3.rememberBottomSheetState(initialValue = androidx.compose.material3.SheetValue.Hidden, confirmValueChange = { it != androidx.compose.material3.SheetValue.PartiallyExpanded })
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
            val candidates = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                .orEmpty()
            val scores = result.data?.getFloatArrayExtra(RecognizerIntent.EXTRA_CONFIDENCE_SCORES)
            val spoken = pickBestRecognitionResult(candidates, scores)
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
                    RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH,
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognitionLanguage)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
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
                    RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH,
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognitionLanguage)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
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
                        val fallbackPartial = normalizeVoiceQuery(partialText)
                        if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                            fallbackPartial.isNotEmpty()
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onResult(fallbackPartial)
                            return
                        }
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
                        val candidates = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            .orEmpty()
                        val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        val spoken = pickBestRecognitionResult(candidates, scores)
                            .ifEmpty { normalizeVoiceQuery(partialText) }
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
                            ?.let(::normalizeVoiceQuery)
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
                val _ = runCatching {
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
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)),
            )
        },
    ) {
        val isListening = listenState == VoiceListenState.LISTENING
        val primaryColor = MaterialTheme.colorScheme.primary
        val tertiaryColor = MaterialTheme.colorScheme.tertiary
        val secondaryColor = MaterialTheme.colorScheme.secondary
        val errorColor = MaterialTheme.colorScheme.error
        val languageLabel = remember { Locale.getDefault().displayLanguage.ifBlank { Locale.getDefault().toLanguageTag() } }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            // Status + language pill header
            Surface(
                shape = CircleShape,
                color = if (isListening) {
                    primaryColor.copy(alpha = 0.12f)
                } else {
                    errorColor.copy(alpha = 0.12f)
                },
                modifier = Modifier.border(
                    width = 1.dp,
                    color = if (isListening) primaryColor.copy(alpha = 0.24f) else errorColor.copy(alpha = 0.24f),
                    shape = CircleShape,
                ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .graphicsLayer {
                                val s = if (isListening) 0.85f + idlePulse * 0.45f else 1f
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .background(if (isListening) primaryColor else errorColor),
                    )
                    Text(
                        text = if (isListening) {
                            stringResource(R.string.voice_search_listening)
                        } else {
                            stringResource(R.string.voice_search_error_title)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isListening) primaryColor else errorColor,
                    )
                    Text(
                        text = "• $languageLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // Audio-reactive ripple rings + glowing gradient orb
            val coreScale = if (isListening) 1f + (smoothLevel * 0.14f) else 1f
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(180.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = center
                    val maxR = size.minDimension / 2f
                    if (isListening) {
                        val ripple1 = (0.58f + idlePulse * 0.20f + smoothLevel * 0.22f).coerceIn(0f, 1f)
                        val ripple2 = (0.46f + ((1f - idlePulse) * 0.14f) + smoothLevel * 0.26f).coerceIn(0f, 1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    primaryColor.copy(alpha = 0.22f + smoothLevel * 0.18f),
                                    tertiaryColor.copy(alpha = 0.10f),
                                    Color.Transparent,
                                ),
                                center = c,
                                radius = maxR * ripple1,
                            ),
                            radius = maxR * ripple1,
                            center = c,
                        )
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.20f + smoothLevel * 0.22f),
                            radius = maxR * ripple2,
                            center = c,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                        drawCircle(
                            color = tertiaryColor.copy(alpha = 0.14f + smoothLevel * 0.16f),
                            radius = maxR * ripple1 * 0.92f,
                            center = c,
                            style = Stroke(width = 1.2.dp.toPx()),
                        )
                    } else {
                        drawCircle(
                            color = errorColor.copy(alpha = 0.12f),
                            radius = maxR * 0.62f,
                            center = c,
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(88.dp)
                        .graphicsLayer {
                            scaleX = coreScale
                            scaleY = coreScale
                        }
                        .clip(CircleShape)
                        .background(
                            if (isListening) {
                                Brush.linearGradient(listOf(primaryColor, secondaryColor, tertiaryColor))
                            } else {
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surfaceContainerHighest,
                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                )
                            }
                        )
                        .border(
                            width = 1.5.dp,
                            color = Color.White.copy(alpha = if (isListening) 0.38f else 0.14f),
                            shape = CircleShape,
                        )
                        .clickable {
                            if (!isListening) {
                                retryToken++
                            }
                        },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.mic),
                        contentDescription = stringResource(R.string.voice_search),
                        tint = if (isListening) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(36.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 11-bar symmetric waveform visualizer rendered in a single Canvas
            val barWeights = remember {
                listOf(0.28f, 0.44f, 0.64f, 0.82f, 0.96f, 1.0f, 0.96f, 0.82f, 0.64f, 0.44f, 0.28f)
            }
            val barInactiveColor = MaterialTheme.colorScheme.outlineVariant
            Canvas(
                modifier = Modifier
                    .width(156.dp)
                    .height(32.dp),
            ) {
                val barCount = barWeights.size
                val barW = 4.dp.toPx()
                val gap = (size.width - barW * barCount) / (barCount - 1).coerceAtLeast(1)
                val maxH = size.height
                barWeights.forEachIndexed { idx, w ->
                    val phase = ((idlePulse + idx * 0.11f) % 1f)
                    val level = if (isListening) {
                        (0.20f + smoothLevel * 0.72f * w + kotlin.math.sin(phase * Math.PI.toFloat()) * 0.16f * w)
                            .coerceIn(0.18f, 1f)
                    } else {
                        0.18f
                    }
                    val h = maxH * level
                    val x = idx * (barW + gap)
                    val y = (maxH - h) / 2f
                    drawRoundRect(
                        color = if (isListening) primaryColor.copy(alpha = 0.68f + 0.32f * w) else barInactiveColor,
                        topLeft = Offset(x, y),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // Frosted transcript card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(20.dp),
                    ),
            ) {
                AnimatedContent(
                    targetState = when {
                        listenState == VoiceListenState.ERROR -> errorMessage.orEmpty()
                        partialText.isNotEmpty() -> partialText
                        else -> stringResource(R.string.voice_search_prompt)
                    },
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                    label = "voiceTranscript",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                ) { displayText ->
                    Text(
                        text = displayText,
                        style = if (partialText.isNotEmpty() && isListening) {
                            MaterialTheme.typography.headlineSmall
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        fontWeight = if (partialText.isNotEmpty() && isListening) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (partialText.isNotEmpty() && isListening) {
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
            }

            Spacer(Modifier.height(20.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isListening) {
                    FilledTonalButton(
                        onClick = { retryToken++ },
                        shape = CircleShape,
                    ) {
                        Text(text = stringResource(R.string.retry))
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            }
        }
    }
}

private fun pickBestRecognitionResult(
    candidates: List<String>,
    confidenceScores: FloatArray?,
): String {
    val normalized = candidates.mapIndexedNotNull { index, raw ->
        val clean = normalizeVoiceQuery(raw)
        if (clean.isEmpty()) null else Triple(index, clean, confidenceScores?.getOrNull(index) ?: -1f)
    }
    if (normalized.isEmpty()) return ""
    return normalized
        .maxWithOrNull(compareBy<Triple<Int, String, Float>> { it.third }.thenByDescending { -it.first })
        ?.second
        .orEmpty()
}

private fun normalizeVoiceQuery(raw: String): String =
    raw.trim().replace(Regex("\\s+"), " ")

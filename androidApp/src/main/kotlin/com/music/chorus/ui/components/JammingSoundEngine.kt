package pushkar.chorus.music.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Zero-asset synthesized "Airy Glass" earcon engine for Jamming room events.
 * Pure sine fundamental + delicate 2nd harmonic + gentle low-pass stereo-like echo tail.
 * Respects device ringer mode and never blocks the UI thread.
 */
object JammingSoundEngine {
    enum class Cue { ROOM, JOIN, LEAVE, VOICE_JOIN, VOICE_LEAVE, MIC_ON, MIC_OFF, DEAFEN_ON, DEAFEN_OFF }

    private const val SAMPLE_RATE = 48_000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cache = HashMap<Cue, ShortArray>(9)
    private val lastPlayedAt = HashMap<Cue, Long>(9)

    private fun isVoiceCue(cue: Cue): Boolean = when (cue) {
        Cue.VOICE_JOIN, Cue.VOICE_LEAVE, Cue.MIC_ON, Cue.MIC_OFF, Cue.DEAFEN_ON, Cue.DEAFEN_OFF -> true
        Cue.ROOM, Cue.JOIN, Cue.LEAVE -> false
    }

    fun play(context: Context, cue: Cue, enabled: Boolean) {
        if (!enabled) return
        val voiceCue = isVoiceCue(cue)
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (!voiceCue && audioManager != null && audioManager.ringerMode == AudioManager.RINGER_MODE_SILENT) {
            return
        }
        val now = System.currentTimeMillis()
        val cooldownMs = if (cue == Cue.MIC_ON || cue == Cue.MIC_OFF || cue == Cue.DEAFEN_ON || cue == Cue.DEAFEN_OFF) 100L else 500L
        synchronized(lastPlayedAt) {
            val prev = lastPlayedAt[cue] ?: 0L
            if (now - prev < cooldownMs) return
            lastPlayedAt[cue] = now
        }
        scope.launch {
            val pcm = synchronized(cache) {
                cache.getOrPut(cue) { synthesize(cue) }
            }
            val inCommMode = audioManager?.mode == AudioManager.MODE_IN_COMMUNICATION
            val usage = when {
                voiceCue && inCommMode -> AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING
                voiceCue -> AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
                else -> AudioAttributes.USAGE_MEDIA
            }
            var track: AudioTrack? = null
            try {
                val byteSize = pcm.size * 2
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(byteSize)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.setVolume(if (voiceCue) 1.0f else 0.78f)
                track.play()
                val durationMs = (pcm.size * 1_000L / SAMPLE_RATE) + 50L
                kotlinx.coroutines.delay(durationMs)
            } catch (_: Throwable) {
                // Silent fail on transient audio device teardown
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun synthesize(cue: Cue): ShortArray {
        val totalSec = when (cue) {
            Cue.ROOM -> 0.92
            Cue.JOIN -> 0.78
            Cue.LEAVE -> 0.72
            Cue.VOICE_JOIN -> 0.78
            Cue.VOICE_LEAVE -> 0.72
            Cue.MIC_ON -> 0.24
            Cue.MIC_OFF -> 0.24
            Cue.DEAFEN_ON -> 0.28
            Cue.DEAFEN_OFF -> 0.28
        }
        val len = (SAMPLE_RATE * totalSec).toInt()
        val mix = FloatArray(len)

        when (cue) {
            Cue.ROOM -> {
                addAiryNote(mix, freq = 523.25, offsetSec = 0.00, durSec = 0.55, peak = 0.22, h2 = 0.06, attackSec = 0.015)
                addAiryNote(mix, freq = 783.99, offsetSec = 0.11, durSec = 0.70, peak = 0.18, h2 = 0.05, attackSec = 0.015)
            }
            Cue.JOIN, Cue.VOICE_JOIN -> {
                addAiryNote(mix, freq = 587.33, offsetSec = 0.00, durSec = 0.36, peak = 0.34, h2 = 0.07, attackSec = 0.010)
                addAiryNote(mix, freq = 880.00, offsetSec = 0.09, durSec = 0.52, peak = 0.30, h2 = 0.05, attackSec = 0.012)
            }
            Cue.LEAVE, Cue.VOICE_LEAVE -> {
                addAiryNote(mix, freq = 659.25, offsetSec = 0.00, durSec = 0.30, peak = 0.30, h2 = 0.04, attackSec = 0.014)
                addAiryNote(mix, freq = 493.88, offsetSec = 0.10, durSec = 0.46, peak = 0.26, h2 = 0.03, attackSec = 0.016)
            }
            Cue.MIC_ON -> {
                addAiryNote(mix, freq = 783.99, offsetSec = 0.00, durSec = 0.075, peak = 0.38, h2 = 0.05, attackSec = 0.004)
                addAiryNote(mix, freq = 1046.50, offsetSec = 0.055, durSec = 0.12, peak = 0.36, h2 = 0.04, attackSec = 0.004)
            }
            Cue.MIC_OFF -> {
                addAiryNote(mix, freq = 698.46, offsetSec = 0.00, durSec = 0.075, peak = 0.36, h2 = 0.04, attackSec = 0.004)
                addAiryNote(mix, freq = 523.25, offsetSec = 0.055, durSec = 0.12, peak = 0.34, h2 = 0.03, attackSec = 0.004)
            }
            Cue.DEAFEN_ON -> {
                addAiryNote(mix, freq = 587.33, offsetSec = 0.00, durSec = 0.09, peak = 0.40, h2 = 0.04, attackSec = 0.005)
                addAiryNote(mix, freq = 392.00, offsetSec = 0.065, durSec = 0.14, peak = 0.36, h2 = 0.03, attackSec = 0.005)
            }
            Cue.DEAFEN_OFF -> {
                addAiryNote(mix, freq = 392.00, offsetSec = 0.00, durSec = 0.09, peak = 0.36, h2 = 0.04, attackSec = 0.005)
                addAiryNote(mix, freq = 587.33, offsetSec = 0.065, durSec = 0.14, peak = 0.40, h2 = 0.05, attackSec = 0.005)
            }
        }

        // Clean soft echo (145ms delay, 22% feedback, damped warm tail)
        val delaySamples = (SAMPLE_RATE * 0.145).toInt()
        val echo = FloatArray(len)
        var lp = 0f
        for (i in delaySamples until len) {
            val raw = mix[i - delaySamples] + echo[i - delaySamples] * 0.22f
            lp += (raw - lp) * 0.22f
            echo[i] = lp
        }

        val out = ShortArray(len)
        for (i in 0 until len) {
            val s = (mix[i] + echo[i] * 0.18f).coerceIn(-0.98f, 0.98f)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun addAiryNote(
        dst: FloatArray,
        freq: Double,
        offsetSec: Double,
        durSec: Double,
        peak: Double,
        h2: Double,
        attackSec: Double,
    ) {
        val start = (offsetSec * SAMPLE_RATE).toInt()
        val count = (durSec * SAMPLE_RATE).toInt()
        val attackSamples = (attackSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        val end = (start + count).coerceAtMost(dst.size)
        val decayRate = 6.2 / durSec
        val twoPi = 2.0 * PI

        for (i in start until end) {
            val local = i - start
            val t = local.toDouble() / SAMPLE_RATE
            val env = if (local < attackSamples) {
                (local.toDouble() / attackSamples).pow(1.0)
            } else {
                exp(-(t - attackSec) * decayRate)
            }
            val fundamental = sin(twoPi * freq * t)
            val harmonic = sin(twoPi * freq * 2.0 * t) * h2 * exp(-t * 14.0)
            dst[i] += ((fundamental + harmonic) * env * peak).toFloat()
        }
    }
}

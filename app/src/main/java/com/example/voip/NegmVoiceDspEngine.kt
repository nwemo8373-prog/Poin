package com.example.voip

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

enum class VoiceEffectMode(val wireName: String) {
    NONE("NONE"),
    DEEP("DEEP"),
    ROBOT("ROBOT"),
    RADIO("RADIO"),
    ECHO("ECHO"),
    STUDIO("STUDIO"),
    PITCH("PITCH")
}

data class VoiceChangerConfig(
    val mode: VoiceEffectMode = VoiceEffectMode.NONE,
    val pitchFactor: Float = 1.0f, // 0.65f .. 1.45f
    val noiseReduction: Boolean = true,
    val voiceEnhancement: Boolean = true
)

/**
 * Pure PCM 16-bit DSP processor for real-time VoIP audio frames (20ms frames at 16kHz).
 * Designed for zero allocations in the hot audio loop and full JVM unit testability.
 */
class VoiceDspProcessor(private val sampleRate: Int = 16000) {
    private val echoBuffer = FloatArray((sampleRate * 0.22f).toInt())
    private var echoWriteIdx = 0

    private val pitchBuffer = FloatArray(2048)
    private var pitchWriteIdx = 0
    private var pitchReadPos = 0f

    private var robotPhase = 0.0
    private var lpState = 0f
    private var hpPrevIn = 0f
    private var hpPrevOut = 0f

    fun processFrame(
        input: ShortArray,
        length: Int,
        config: VoiceChangerConfig,
        output: ShortArray = ShortArray(length)
    ): ShortArray {
        val count = length.coerceAtMost(input.size).coerceAtMost(output.size)
        if (count <= 0) return output

        // 1. Measure RMS for adaptive noise gate
        var sumSq = 0.0
        for (i in 0 until count) {
            val s = input[i] / 32768f
            sumSq += s * s
        }
        val rms = sqrt(sumSq / count).toFloat()
        val gateGain = if (config.noiseReduction && rms < 0.012f) 0.15f else 1.0f

        val pitchRatio = when (config.mode) {
            VoiceEffectMode.DEEP -> 0.74f
            VoiceEffectMode.PITCH -> config.pitchFactor.coerceIn(0.65f, 1.45f)
            else -> 1.0f
        }

        for (i in 0 until count) {
            var sample = (input[i] / 32768f) * gateGain

            // High-pass 85Hz DC/rumble removal for noise reduction or studio clarity
            if (config.noiseReduction || config.mode == VoiceEffectMode.STUDIO || config.mode == VoiceEffectMode.RADIO) {
                val hp = 0.965f * (hpPrevOut + sample - hpPrevIn)
                hpPrevIn = sample
                hpPrevOut = hp
                sample = hp
            }

            // Pitch shift via circular grain-like resampling buffer
            if (pitchRatio != 1.0f) {
                pitchBuffer[pitchWriteIdx] = sample
                pitchWriteIdx = (pitchWriteIdx + 1) % pitchBuffer.size

                val idx0 = pitchReadPos.toInt() % pitchBuffer.size
                val idx1 = (idx0 + 1) % pitchBuffer.size
                val frac = pitchReadPos - pitchReadPos.toInt()
                val interp = pitchBuffer[idx0] * (1f - frac) + pitchBuffer[idx1] * frac
                pitchReadPos += pitchRatio
                if (pitchReadPos >= pitchBuffer.size) {
                    pitchReadPos -= pitchBuffer.size
                }
                sample = interp
            }

            // Mode-specific DSP stage
            sample = when (config.mode) {
                VoiceEffectMode.NONE -> sample
                VoiceEffectMode.DEEP -> {
                    // Warm low-pass shelf + soft saturation
                    lpState = lpState + 0.35f * (sample - lpState)
                    tanh((sample * 0.65f + lpState * 0.55f) * 1.15f)
                }
                VoiceEffectMode.ROBOT -> {
                    // 65Hz ring modulator + subtle step quantization
                    val carrier = sin(robotPhase).toFloat()
                    robotPhase += 2.0 * PI * 65.0 / sampleRate
                    if (robotPhase > 2.0 * PI) robotPhase -= 2.0 * PI
                    val modulated = sample * (0.45f + 0.55f * carrier)
                    val quantized = kotlin.math.round(modulated * 18f) / 18f
                    quantized
                }
                VoiceEffectMode.RADIO -> {
                    // Narrowband 300Hz-3kHz telecom filter + mild drive
                    lpState = lpState + 0.28f * (sample - lpState)
                    val driven = tanh(lpState * 2.2f)
                    driven * 0.85f
                }
                VoiceEffectMode.ECHO -> {
                    val delayed = echoBuffer[echoWriteIdx]
                    val mixed = (sample + delayed * 0.45f).coerceIn(-1f, 1f)
                    echoBuffer[echoWriteIdx] = mixed
                    echoWriteIdx = (echoWriteIdx + 1) % echoBuffer.size
                    mixed
                }
                VoiceEffectMode.STUDIO -> {
                    // Warm presence & soft limiting
                    val boosted = sample * 1.28f
                    tanh(boosted) * 0.92f
                }
                VoiceEffectMode.PITCH -> sample
            }

            if (config.voiceEnhancement && config.mode != VoiceEffectMode.RADIO) {
                // Soft automatic leveler
                sample = tanh(sample * 1.18f)
            }

            val pcm = (sample.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            output[i] = pcm
        }
        return output
    }
}

class NegmVoiceDspEngine(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val processor = VoiceDspProcessor(SAMPLE_RATE)

    private val _config = MutableStateFlow(VoiceChangerConfig())
    val config: StateFlow<VoiceChangerConfig> = _config.asStateFlow()

    private val _isMonitorActive = MutableStateFlow(false)
    val isMonitorActive: StateFlow<Boolean> = _isMonitorActive.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private var workerJob: Job? = null

    fun setMode(mode: VoiceEffectMode) {
        _config.value = _config.value.copy(mode = mode)
    }

    fun setPitchFactor(factor: Float) {
        _config.value = _config.value.copy(pitchFactor = factor.coerceIn(0.65f, 1.45f))
    }

    fun setNoiseReduction(enabled: Boolean) {
        _config.value = _config.value.copy(noiseReduction = enabled)
    }

    fun setVoiceEnhancement(enabled: Boolean) {
        _config.value = _config.value.copy(voiceEnhancement = enabled)
    }

    fun toggleLiveMonitor(enablePlayback: Boolean = true) {
        if (_isMonitorActive.value) {
            stop()
        } else {
            start(enablePlayback)
        }
    }

    fun start(enableLocalPlayback: Boolean) {
        if (_isMonitorActive.value) return
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(TAG, "RECORD_AUDIO permission missing; cannot start DSP audio stream")
            return
        }

        _isMonitorActive.value = true
        workerJob = scope.launch {
            val minRecBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_SAMPLES * 4)

            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minRecBuf
            )

            val aec = if (AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
            } else null

            val ns = if (NoiseSuppressor.isAvailable()) {
                NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
            } else null

            val track = if (enableLocalPlayback) {
                val minPlayBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(FRAME_SAMPLES * 4)
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minPlayBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } else null

            val inBuf = ShortArray(FRAME_SAMPLES)
            val outBuf = ShortArray(FRAME_SAMPLES)

            try {
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    Log.e(TAG, "AudioRecord failed to initialize")
                    return@launch
                }
                record.startRecording()
                track?.play()

                while (isActive && _isMonitorActive.value) {
                    val read = record.read(inBuf, 0, FRAME_SAMPLES)
                    if (read > 0) {
                        val processed = processor.processFrame(inBuf, read, _config.value, outBuf)
                        var peak = 0
                        for (i in 0 until read) {
                            val a = abs(processed[i].toInt())
                            if (a > peak) peak = a
                        }
                        _audioLevel.value = (peak / 32768f).coerceIn(0f, 1f)
                        track?.write(processed, 0, read)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Audio DSP loop error", e)
            } finally {
                _audioLevel.value = 0f
                _isMonitorActive.value = false
                try { aec?.release() } catch (_: Exception) {}
                try { ns?.release() } catch (_: Exception) {}
                try { record.stop() } catch (_: Exception) {}
                try { record.release() } catch (_: Exception) {}
                try { track?.stop() } catch (_: Exception) {}
                try { track?.release() } catch (_: Exception) {}
            }
        }
    }

    fun stop() {
        _isMonitorActive.value = false
        workerJob?.cancel()
        workerJob = null
        _audioLevel.value = 0f
    }

    companion object {
        private const val TAG = "NegmVoiceDsp"
        const val SAMPLE_RATE = 16000
        const val FRAME_SAMPLES = 320 // 20ms low-latency frame
    }
}

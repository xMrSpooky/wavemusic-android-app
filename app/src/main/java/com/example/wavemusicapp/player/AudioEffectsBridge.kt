package com.example.wavemusicapp.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

enum class EqualizerPreset(
    val label: String,
    val description: String,
    val bandWeights: List<Float> // 5 bands normalized [-1f..1f]
) {
    NORMAL("Normal", "Sonido original equilibrado", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS("Graves", "Bajos profundos y cálidos", listOf(0.85f, 0.55f, 0.10f, -0.05f, 0.05f)),
    VOCAL("Vocal", "Voces claras y definidas", listOf(-0.20f, 0.10f, 0.70f, 0.60f, 0.15f)),
    ACOUSTIC("Acústico", "Calidez natural para instrumentos", listOf(0.35f, 0.25f, 0.15f, 0.40f, 0.35f)),
    POP("Pop Pastel", "Dinámico con brillo suave", listOf(0.40f, 0.15f, -0.10f, 0.30f, 0.55f)),
    NIGHT("Noche", "Agudos suaves para descansar", listOf(0.25f, 0.30f, 0.20f, -0.25f, -0.50f))
}

enum class SleepTimerOption(val label: String, val durationMinutes: Int?) {
    OFF("Desactivado", null),
    MIN_15("15 minutos", 15),
    MIN_30("30 minutos", 30),
    MIN_45("45 minutos", 45),
    MIN_60("60 minutos", 60),
    END_OF_TRACK("Al terminar la canción", null)
}

data class SleepTimerState(
    val option: SleepTimerOption = SleepTimerOption.OFF,
    val remainingSeconds: Long = 0L,
    val isFadingOut: Boolean = false
)

object PlaybackEffectsBridge {
    const val WAVE_BAND_COUNT = 28

    private val _waveformLevels = MutableStateFlow(List(WAVE_BAND_COUNT) { 0f })
    val waveformLevels: StateFlow<List<Float>> = _waveformLevels.asStateFlow()

    private val _sleepTimerState = MutableStateFlow(SleepTimerState())
    val sleepTimerState: StateFlow<SleepTimerState> = _sleepTimerState.asStateFlow()

    private val _equalizerPreset = MutableStateFlow(EqualizerPreset.NORMAL)
    val equalizerPreset: StateFlow<EqualizerPreset> = _equalizerPreset.asStateFlow()

    private var onSleepTimerChanged: ((SleepTimerOption) -> Unit)? = null
    private var onEqualizerChanged: ((EqualizerPreset) -> Unit)? = null

    fun attachServiceCallbacks(
        sleepTimerHandler: (SleepTimerOption) -> Unit,
        equalizerHandler: (EqualizerPreset) -> Unit
    ) {
        onSleepTimerChanged = sleepTimerHandler
        onEqualizerChanged = equalizerHandler
    }

    fun detachServiceCallbacks() {
        onSleepTimerChanged = null
        onEqualizerChanged = null
    }

    fun updateWaveform(levels: List<Float>) {
        _waveformLevels.value = levels
    }

    fun resetWaveform() {
        _waveformLevels.value = List(WAVE_BAND_COUNT) { 0f }
    }

    fun updateSleepTimerState(state: SleepTimerState) {
        _sleepTimerState.value = state
    }

    fun requestSleepTimer(option: SleepTimerOption) {
        onSleepTimerChanged?.invoke(option)
            ?: _sleepTimerState.value.let {
                val secs = (option.durationMinutes ?: 0) * 60L
                _sleepTimerState.value = SleepTimerState(option = option, remainingSeconds = secs)
            }
    }

    fun updateEqualizerPreset(preset: EqualizerPreset) {
        _equalizerPreset.value = preset
        onEqualizerChanged?.invoke(preset)
    }
}

@OptIn(UnstableApi::class)
class AudioWaveformSink : TeeAudioProcessor.AudioBufferSink {
    private var currentEncoding: Int = C.ENCODING_PCM_16BIT
    private var currentChannels: Int = 2
    private val smoothed = FloatArray(PlaybackEffectsBridge.WAVE_BAND_COUNT)
    private var lastEmitMs = 0L

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        currentEncoding = encoding
        currentChannels = channelCount.coerceAtLeast(1)
        smoothed.fill(0f)
        PlaybackEffectsBridge.resetWaveform()
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (currentEncoding != C.ENCODING_PCM_16BIT) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastEmitMs < 40L) return
        lastEmitMs = now

        val copy = buffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
        val totalShorts = copy.remaining() / 2
        val step = currentChannels.coerceAtLeast(1)
        val frameCount = totalShorts / step
        if (frameCount < PlaybackEffectsBridge.WAVE_BAND_COUNT) return

        val bandCount = PlaybackEffectsBridge.WAVE_BAND_COUNT
        val framesPerBand = (frameCount / bandCount).coerceAtLeast(1)
        val result = ArrayList<Float>(bandCount)

        for (band in 0 until bandCount) {
            var sumSq = 0.0
            var count = 0
            val startFrame = band * framesPerBand
            val endFrame = ((band + 1) * framesPerBand).coerceAtMost(frameCount)
            val stride = ((endFrame - startFrame) / 16).coerceAtLeast(1)

            var frame = startFrame
            while (frame < endFrame) {
                val byteIdx = copy.position() + (frame * step) * 2
                if (byteIdx + 1 < copy.limit()) {
                    val sample = copy.getShort(byteIdx).toFloat() / 32768f
                    sumSq += (sample * sample).toDouble()
                    count++
                }
                frame += stride
            }

            val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
            val boosted = abs(rms * 2.8f).coerceIn(0f, 1f)
            val prev = smoothed[band]
            val next = if (boosted > prev) {
                prev * 0.35f + boosted * 0.65f
            } else {
                prev * 0.72f + boosted * 0.28f
            }
            smoothed[band] = next
            result.add(next)
        }

        PlaybackEffectsBridge.updateWaveform(result)
    }
}

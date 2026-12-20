package com.melovish.player

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

// =========================================================================
// 📌 PHASE 3: PRO STUDIO EQUALIZER DATA MODELS & BIQUAD DSP ENGINE
// =========================================================================

enum class ProEqMode(val label: String) {
    GRAPHIC_10("10-Band Graphic"),
    PARAMETRIC("Parametric")
}

enum class BiquadFilterType(val label: String) {
    PEAKING("Peak"),
    LOW_SHELF("Low Shelf"),
    HIGH_SHELF("High Shelf"),
    LOW_PASS("Low Pass"),
    HIGH_PASS("High Pass")
}

@Immutable
data class ParametricBand(
    val id: Int,
    val type: BiquadFilterType,
    val freqHz: Float,
    val gainDb: Float,
    val q: Float,
    val enabled: Boolean = true
)

class BiquadFilter {

    private class Coeffs(
        val b0: Float,
        val b1: Float,
        val b2: Float,
        val a1: Float,
        val a2: Float,
        val isBypass: Boolean
    )

    companion object {
        private val UNITY = Coeffs(1f, 0f, 0f, 0f, 0f, isBypass = true)
    }

    @Volatile
    private var coeffs: Coeffs = UNITY

    val b0: Float get() = coeffs.b0
    val b1: Float get() = coeffs.b1
    val b2: Float get() = coeffs.b2
    val a1: Float get() = coeffs.a1
    val a2: Float get() = coeffs.a2
    val isBypass: Boolean get() = coeffs.isBypass

    // Direct Form II Transposed state for up to 2 channels (Stereo)
    private var z1L = 0f
    private var z2L = 0f
    private var z1R = 0f
    private var z2R = 0f

    fun reset() {
        z1L = 0f
        z2L = 0f
        z1R = 0f
        z2R = 0f
    }

    fun setCoefficients(
        type: BiquadFilterType,
        sampleRate: Int,
        freqHz: Float,
        gainDb: Float,
        q: Float
    ) {
        val sr = sampleRate.coerceAtLeast(8000).toDouble()
        val nyquist = sr * 0.48
        val f0 = freqHz.toDouble().coerceIn(20.0, nyquist)
        val qVal = q.toDouble().coerceIn(0.25, 12.0)

        if ((type == BiquadFilterType.PEAKING ||
                type == BiquadFilterType.LOW_SHELF ||
                type == BiquadFilterType.HIGH_SHELF) && abs(gainDb) < 0.05f
        ) {
            coeffs = UNITY
            return
        }

        val aAmp = 10.0.pow(gainDb.toDouble() / 40.0)
        val w0 = 2.0 * PI * f0 / sr
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * qVal)

        val nb0: Double
        val nb1: Double
        val nb2: Double
        val na0: Double
        val na1: Double
        val na2: Double

        when (type) {
            BiquadFilterType.PEAKING -> {
                nb0 = 1.0 + alpha * aAmp
                nb1 = -2.0 * cosW0
                nb2 = 1.0 - alpha * aAmp
                na0 = 1.0 + alpha / aAmp
                na1 = -2.0 * cosW0
                na2 = 1.0 - alpha / aAmp
            }
            BiquadFilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aAmp) * alpha
                nb0 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cosW0 + twoSqrtAAlpha)
                nb1 = 2.0 * aAmp * ((aAmp - 1.0) - (aAmp + 1.0) * cosW0)
                nb2 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cosW0 - twoSqrtAAlpha)
                na0 = (aAmp + 1.0) + (aAmp - 1.0) * cosW0 + twoSqrtAAlpha
                na1 = -2.0 * ((aAmp - 1.0) + (aAmp + 1.0) * cosW0)
                na2 = (aAmp + 1.0) + (aAmp - 1.0) * cosW0 - twoSqrtAAlpha
            }
            BiquadFilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aAmp) * alpha
                nb0 = aAmp * ((aAmp + 1.0) + (aAmp - 1.0) * cosW0 + twoSqrtAAlpha)
                nb1 = -2.0 * aAmp * ((aAmp - 1.0) + (aAmp + 1.0) * cosW0)
                nb2 = aAmp * ((aAmp + 1.0) + (aAmp - 1.0) * cosW0 - twoSqrtAAlpha)
                na0 = (aAmp + 1.0) - (aAmp - 1.0) * cosW0 + twoSqrtAAlpha
                na1 = 2.0 * ((aAmp - 1.0) - (aAmp + 1.0) * cosW0)
                na2 = (aAmp + 1.0) - (aAmp - 1.0) * cosW0 - twoSqrtAAlpha
            }
            BiquadFilterType.LOW_PASS -> {
                nb0 = (1.0 - cosW0) / 2.0
                nb1 = 1.0 - cosW0
                nb2 = (1.0 - cosW0) / 2.0
                na0 = 1.0 + alpha
                na1 = -2.0 * cosW0
                na2 = 1.0 - alpha
            }
            BiquadFilterType.HIGH_PASS -> {
                nb0 = (1.0 + cosW0) / 2.0
                nb1 = -(1.0 + cosW0)
                nb2 = (1.0 + cosW0) / 2.0
                na0 = 1.0 + alpha
                na1 = -2.0 * cosW0
                na2 = 1.0 - alpha
            }
        }

        val invA0 = if (abs(na0) > 1e-9) 1.0 / na0 else 1.0
        val fb0 = (nb0 * invA0).toFloat()
        val fb1 = (nb1 * invA0).toFloat()
        val fb2 = (nb2 * invA0).toFloat()
        val fa1 = (na1 * invA0).toFloat()
        val fa2 = (na2 * invA0).toFloat()

        coeffs = if (fb0.isFinite() && fb1.isFinite() && fb2.isFinite() && fa1.isFinite() && fa2.isFinite()) {
            Coeffs(fb0, fb1, fb2, fa1, fa2, isBypass = false)
        } else {
            UNITY
        }
    }

    fun processLeft(x: Float): Float {
        val c = coeffs
        if (c.isBypass) {
            if (z1L != 0f || z2L != 0f) {
                z1L = 0f
                z2L = 0f
            }
            return x
        }
        val y = c.b0 * x + z1L
        val nz1 = c.b1 * x - c.a1 * y + z2L
        val nz2 = c.b2 * x - c.a2 * y
        if (!y.isFinite() || !nz1.isFinite() || !nz2.isFinite()) {
            z1L = 0f
            z2L = 0f
            return x
        }
        z1L = if (abs(nz1) < 1e-18f) 0f else nz1
        z2L = if (abs(nz2) < 1e-18f) 0f else nz2
        return y
    }

    fun processRight(x: Float): Float {
        val c = coeffs
        if (c.isBypass) {
            if (z1R != 0f || z2R != 0f) {
                z1R = 0f
                z2R = 0f
            }
            return x
        }
        val y = c.b0 * x + z1R
        val nz1 = c.b1 * x - c.a1 * y + z2R
        val nz2 = c.b2 * x - c.a2 * y
        if (!y.isFinite() || !nz1.isFinite() || !nz2.isFinite()) {
            z1R = 0f
            z2R = 0f
            return x
        }
        z1R = if (abs(nz1) < 1e-18f) 0f else nz1
        z2R = if (abs(nz2) < 1e-18f) 0f else nz2
        return y
    }

    fun magnitudeDbAt(freqHz: Float, sampleRate: Int): Float {
        val c = coeffs
        if (c.isBypass) return 0f
        val w = 2.0 * PI * freqHz / sampleRate.coerceAtLeast(8000)
        val cosW = cos(w)
        val sinW = sin(w)
        val cos2W = cos(2.0 * w)
        val sin2W = sin(2.0 * w)

        val numRe = c.b0 + c.b1 * cosW + c.b2 * cos2W
        val numIm = -(c.b1 * sinW + c.b2 * sin2W)
        val denRe = 1.0 + c.a1 * cosW + c.a2 * cos2W
        val denIm = -(c.a1 * sinW + c.a2 * sin2W)

        val numMag = hypot(numRe, numIm)
        val denMag = hypot(denRe, denIm).coerceAtLeast(1e-9)
        val ratio = (numMag / denMag).coerceAtLeast(1e-6)
        return (20.0 * kotlin.math.log10(ratio)).toFloat()
    }
}

@UnstableApi
class ProEqualizerAudioProcessor : BaseAudioProcessor() {

    companion object {
        val GRAPHIC_10_FREQS = floatArrayOf(
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
        )
        val GRAPHIC_10_LABELS = listOf(
            "31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"
        )
    }

    @Volatile var enabled: Boolean = false
    @Volatile var mode: ProEqMode = ProEqMode.GRAPHIC_10
    @Volatile var preampGainLinear: Float = 1.0f
    @Volatile var limiterEnabled: Boolean = true

    // Live Peak LED telemetry (read by UI leaf composable, zero allocation)
    @Volatile var peakLinear: Float = 0f
    @Volatile var isClipping: Boolean = false
    private var clipHoldSamples: Int = 0

    @Volatile private var sampleRateHz: Int = 44100
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT

    private val graphicFilters = Array(10) { BiquadFilter() }
    private val graphicGainsDb = FloatArray(10) { 0f }

    private val parametricFilters = Array(5) { BiquadFilter() }
    private val parametricConfigs = arrayOf(
        ParametricBand(0, BiquadFilterType.LOW_SHELF, 80f, 0f, 0.8f, true),
        ParametricBand(1, BiquadFilterType.PEAKING, 250f, 0f, 1.2f, true),
        ParametricBand(2, BiquadFilterType.PEAKING, 1000f, 0f, 1.2f, true),
        ParametricBand(3, BiquadFilterType.PEAKING, 4000f, 0f, 1.2f, true),
        ParametricBand(4, BiquadFilterType.HIGH_SHELF, 10000f, 0f, 0.8f, true)
    )

    fun updatePreampDb(db: Float) {
        val clamped = db.coerceIn(-12f, 12f)
        preampGainLinear = 10.0.pow(clamped / 20.0).toFloat()
    }

    fun updateGraphicBand(index: Int, gainDb: Float) {
        if (index !in 0 until 10) return
        val clamped = gainDb.coerceIn(-15f, 15f)
        graphicGainsDb[index] = clamped
        graphicFilters[index].setCoefficients(
            type = BiquadFilterType.PEAKING,
            sampleRate = sampleRateHz,
            freqHz = GRAPHIC_10_FREQS[index],
            gainDb = clamped,
            q = 1.414f
        )
    }

    fun updateParametricBand(band: ParametricBand) {
        if (band.id !in 0 until 5) return
        parametricConfigs[band.id] = band
        if (band.enabled) {
            parametricFilters[band.id].setCoefficients(
                type = band.type,
                sampleRate = sampleRateHz,
                freqHz = band.freqHz,
                gainDb = band.gainDb,
                q = band.q
            )
        } else {
            parametricFilters[band.id].setCoefficients(
                type = BiquadFilterType.PEAKING,
                sampleRate = sampleRateHz,
                freqHz = band.freqHz,
                gainDb = 0f,
                q = band.q
            )
        }
    }

    fun rebuildAllFilters() {
        val sr = sampleRateHz
        for (i in 0 until 10) {
            graphicFilters[i].setCoefficients(
                type = BiquadFilterType.PEAKING,
                sampleRate = sr,
                freqHz = GRAPHIC_10_FREQS[i],
                gainDb = graphicGainsDb[i],
                q = 1.414f
            )
        }
        for (i in 0 until 5) {
            updateParametricBand(parametricConfigs[i])
        }
    }

    fun computeFrequencyResponseDb(freqHz: Float, preampDb: Float): Float {
        val sr = sampleRateHz
        var totalDb = preampDb
        if (mode == ProEqMode.GRAPHIC_10) {
            for (i in 0 until 10) {
                totalDb += graphicFilters[i].magnitudeDbAt(freqHz, sr)
            }
        } else {
            for (i in 0 until 5) {
                if (parametricConfigs[i].enabled) {
                    totalDb += parametricFilters[i].magnitudeDbAt(freqHz, sr)
                }
            }
        }
        return totalDb.coerceIn(-18f, 18f)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioFormat.NOT_SET
        }
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        encoding = inputAudioFormat.encoding
        rebuildAllFilters()
        return inputAudioFormat
    }

    override fun onFlush() {
        for (f in graphicFilters) f.reset()
        for (f in parametricFilters) f.reset()
        peakLinear = 0f
        isClipping = false
        clipHoldSamples = 0
    }

    override fun onReset() {
        onFlush()
    }

    private fun softKneeLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= 0.85f) return x
        // Smooth tanh soft-knee above -1.4 dBFS so bass/preamp boosts never hard-clip
        val excess = (ax - 0.85f) / 0.15f
        val limited = 0.85f + 0.145f * tanh(excess.toDouble()).toFloat()
        return if (x >= 0f) limited else -limited
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        if (!enabled) {
            out.put(inputBuffer)
            out.flip()
            peakLinear *= 0.85f
            isClipping = false
            return
        }

        val preamp = preampGainLinear
        val useLimiter = limiterEnabled
        val isGraphic = mode == ProEqMode.GRAPHIC_10
        var blockPeak = 0f
        var clippedThisBlock = false
        var processedFrames = 0

        if (encoding == C.ENCODING_PCM_16BIT) {
            val frames = remaining / (2 * channelCount)
            processedFrames = frames
            for (frame in 0 until frames) {
                if (channelCount >= 2) {
                    var l = (inputBuffer.short / 32768f) * preamp
                    var r = (inputBuffer.short / 32768f) * preamp

                    if (isGraphic) {
                        for (b in 0 until 10) {
                            val f = graphicFilters[b]
                            if (!f.isBypass) {
                                l = f.processLeft(l)
                                r = f.processRight(r)
                            }
                        }
                    } else {
                        for (b in 0 until 5) {
                            val f = parametricFilters[b]
                            if (!f.isBypass) {
                                l = f.processLeft(l)
                                r = f.processRight(r)
                            }
                        }
                    }

                    val rawMax = maxOf(abs(l), abs(r))
                    if (rawMax > blockPeak) blockPeak = rawMax
                    if (rawMax > 0.96f) clippedThisBlock = true

                    if (useLimiter) {
                        l = softKneeLimit(l)
                        r = softKneeLimit(r)
                    } else {
                        l = l.coerceIn(-1f, 1f)
                        r = r.coerceIn(-1f, 1f)
                    }

                    out.putShort((l * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    out.putShort((r * 32767f).toInt().coerceIn(-32768, 32767).toShort())

                    // Copy any extra channels > 2 unmodified
                    for (c in 2 until channelCount) {
                        out.putShort(inputBuffer.short)
                    }
                } else {
                    var m = (inputBuffer.short / 32768f) * preamp
                    if (isGraphic) {
                        for (b in 0 until 10) {
                            val f = graphicFilters[b]
                            if (!f.isBypass) m = f.processLeft(m)
                        }
                    } else {
                        for (b in 0 until 5) {
                            val f = parametricFilters[b]
                            if (!f.isBypass) m = f.processLeft(m)
                        }
                    }
                    val rawMax = abs(m)
                    if (rawMax > blockPeak) blockPeak = rawMax
                    if (rawMax > 0.96f) clippedThisBlock = true
                    m = if (useLimiter) softKneeLimit(m) else m.coerceIn(-1f, 1f)
                    out.putShort((m * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            val frames = remaining / (4 * channelCount)
            processedFrames = frames
            for (frame in 0 until frames) {
                if (channelCount >= 2) {
                    var l = inputBuffer.float * preamp
                    var r = inputBuffer.float * preamp

                    if (isGraphic) {
                        for (b in 0 until 10) {
                            val f = graphicFilters[b]
                            if (!f.isBypass) {
                                l = f.processLeft(l)
                                r = f.processRight(r)
                            }
                        }
                    } else {
                        for (b in 0 until 5) {
                            val f = parametricFilters[b]
                            if (!f.isBypass) {
                                l = f.processLeft(l)
                                r = f.processRight(r)
                            }
                        }
                    }

                    val rawMax = maxOf(abs(l), abs(r))
                    if (rawMax > blockPeak) blockPeak = rawMax
                    if (rawMax > 0.96f) clippedThisBlock = true

                    if (useLimiter) {
                        l = softKneeLimit(l)
                        r = softKneeLimit(r)
                    } else {
                        l = l.coerceIn(-1f, 1f)
                        r = r.coerceIn(-1f, 1f)
                    }

                    out.putFloat(l)
                    out.putFloat(r)
                    for (c in 2 until channelCount) {
                        out.putFloat(inputBuffer.float)
                    }
                } else {
                    var m = inputBuffer.float * preamp
                    if (isGraphic) {
                        for (b in 0 until 10) {
                            val f = graphicFilters[b]
                            if (!f.isBypass) m = f.processLeft(m)
                        }
                    } else {
                        for (b in 0 until 5) {
                            val f = parametricFilters[b]
                            if (!f.isBypass) m = f.processLeft(m)
                        }
                    }
                    val rawMax = abs(m)
                    if (rawMax > blockPeak) blockPeak = rawMax
                    if (rawMax > 0.96f) clippedThisBlock = true
                    m = if (useLimiter) softKneeLimit(m) else m.coerceIn(-1f, 1f)
                    out.putFloat(m)
                }
            }
        }

        peakLinear = (peakLinear * 0.72f + blockPeak * 0.28f).coerceIn(0f, 1.5f)
        if (clippedThisBlock) {
            isClipping = true
            clipHoldSamples = sampleRateHz / 4
        } else if (clipHoldSamples > 0) {
            clipHoldSamples -= processedFrames.coerceAtLeast(1)
            if (clipHoldSamples <= 0) isClipping = false
        }

        out.flip()
    }
}

// =========================================================================
// 📌 PHASE 2: ZERO-PERMISSION REAL-TIME PCM VISUALIZER TAP (REACTIVE GLOW)
// =========================================================================

@UnstableApi
class VisualizerAudioProcessor : BaseAudioProcessor() {

    @Volatile var enabled: Boolean = true
    @Volatile var bassEnergy: Float = 0f
    @Volatile var midEnergy: Float = 0f
    @Volatile var overallEnergy: Float = 0f

    private var encoding: Int = C.ENCODING_PCM_16BIT
    private var channelCount: Int = 2
    private var lpState: Float = 0f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioFormat.NOT_SET
        }
        encoding = inputAudioFormat.encoding
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        return inputAudioFormat
    }

    override fun onFlush() {
        lpState = 0f
        bassEnergy = 0f
        midEnergy = 0f
        overallEnergy = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        if (enabled) {
            val startPos = inputBuffer.position()
            var bassSum = 0f
            var midSum = 0f
            var totalSum = 0f
            var count = 0
            val lpCoeff = 0.06f

            if (encoding == C.ENCODING_PCM_16BIT) {
                val totalShorts = remaining / 2
                val step = (channelCount * 4).coerceAtLeast(1)
                var idx = 0
                while (idx < totalShorts) {
                    val s = inputBuffer.getShort(startPos + idx * 2) / 32768f
                    lpState += lpCoeff * (s - lpState)
                    val high = s - lpState
                    bassSum += lpState * lpState
                    midSum += high * high
                    totalSum += s * s
                    count++
                    idx += step
                }
            } else if (encoding == C.ENCODING_PCM_FLOAT) {
                val totalFloats = remaining / 4
                val step = (channelCount * 4).coerceAtLeast(1)
                var idx = 0
                while (idx < totalFloats) {
                    val s = inputBuffer.getFloat(startPos + idx * 4)
                    if (s.isFinite()) {
                        lpState += lpCoeff * (s - lpState)
                        val high = s - lpState
                        bassSum += lpState * lpState
                        midSum += high * high
                        totalSum += s * s
                        count++
                    }
                    idx += step
                }
            }

            if (!lpState.isFinite()) lpState = 0f

            if (count > 0) {
                val rawBass = (sqrt(bassSum / count) * 3.0f).coerceIn(0f, 1f)
                val rawMid = (sqrt(midSum / count) * 2.4f).coerceIn(0f, 1f)
                val rawTotal = (sqrt(totalSum / count) * 2.6f).coerceIn(0f, 1f)

                bassEnergy = bassEnergy * 0.65f + rawBass * 0.35f
                midEnergy = midEnergy * 0.70f + rawMid * 0.30f
                overallEnergy = overallEnergy * 0.68f + rawTotal * 0.32f
            }
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }
}

// =========================================================================
// 📌 SPATIAL 3D AUDIO PROCESSOR (8D / Auto-Panning Surround)
// =========================================================================

@UnstableApi
class Spatial3DAudioProcessor : BaseAudioProcessor() {

    @Volatile var enabled: Boolean = false
    @Volatile var speedHz: Float = 0.14f
    @Volatile var depth: Float = 0.72f

    private var sampleRate: Int = 44100
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT
    private var phase: Double = 0.0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        encoding = inputAudioFormat.encoding
        return inputAudioFormat
    }

    override fun onFlush() {
        phase = 0.0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        if (!enabled || channelCount < 2) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val phaseInc = (2.0 * PI * speedHz) / sampleRate
        val panDepth = depth.coerceIn(0.1f, 0.95f)

        if (encoding == C.ENCODING_PCM_16BIT) {
            val frames = remaining / (2 * channelCount)
            for (i in 0 until frames) {
                val pan = sin(phase).toFloat() * panDepth
                val leftGain = (1.0f - pan * 0.48f).coerceIn(0.25f, 1.25f)
                val rightGain = (1.0f + pan * 0.48f).coerceIn(0.25f, 1.25f)

                val l = (inputBuffer.short * leftGain).toInt().coerceIn(-32768, 32767).toShort()
                val r = (inputBuffer.short * rightGain).toInt().coerceIn(-32768, 32767).toShort()
                out.putShort(l)
                out.putShort(r)
                for (c in 2 until channelCount) out.putShort(inputBuffer.short)

                phase += phaseInc
                if (phase >= 2.0 * PI) phase -= 2.0 * PI
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            val frames = remaining / (4 * channelCount)
            for (i in 0 until frames) {
                val pan = sin(phase).toFloat() * panDepth
                val leftGain = (1.0f - pan * 0.48f).coerceIn(0.25f, 1.25f)
                val rightGain = (1.0f + pan * 0.48f).coerceIn(0.25f, 1.25f)

                out.putFloat((inputBuffer.float * leftGain).coerceIn(-1f, 1f))
                out.putFloat((inputBuffer.float * rightGain).coerceIn(-1f, 1f))
                for (c in 2 until channelCount) out.putFloat(inputBuffer.float)

                phase += phaseInc
                if (phase >= 2.0 * PI) phase -= 2.0 * PI
            }
        }

        out.flip()
    }
}

// =========================================================================
// 📌 LO-FI CHILL AUDIO PROCESSOR (Warm Low-Pass + Soft Tape Color)
// =========================================================================

@UnstableApi
class LofiAudioProcessor : BaseAudioProcessor() {

    @Volatile var enabled: Boolean = false

    private var encoding: Int = C.ENCODING_PCM_16BIT
    private var channelCount: Int = 2
    private var lpL: Float = 0f
    private var lpR: Float = 0f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioFormat.NOT_SET
        }
        encoding = inputAudioFormat.encoding
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        return inputAudioFormat
    }

    override fun onFlush() {
        lpL = 0f
        lpR = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        if (!enabled) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val alpha = 0.24f // Warm vinyl low-pass rolloff
        if (encoding == C.ENCODING_PCM_16BIT) {
            val frames = remaining / (2 * channelCount)
            for (i in 0 until frames) {
                if (channelCount >= 2) {
                    val rawL = inputBuffer.short / 32768f
                    val rawR = inputBuffer.short / 32768f
                    lpL += alpha * (rawL - lpL)
                    lpR += alpha * (rawR - lpR)
                    val warmL = tanh((lpL * 1.15f).toDouble()).toFloat()
                    val warmR = tanh((lpR * 1.15f).toDouble()).toFloat()
                    out.putShort((warmL * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    out.putShort((warmR * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    for (c in 2 until channelCount) out.putShort(inputBuffer.short)
                } else {
                    val rawM = inputBuffer.short / 32768f
                    lpL += alpha * (rawM - lpL)
                    val warmM = tanh((lpL * 1.15f).toDouble()).toFloat()
                    out.putShort((warmM * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            val frames = remaining / (4 * channelCount)
            for (i in 0 until frames) {
                if (channelCount >= 2) {
                    lpL += alpha * (inputBuffer.float - lpL)
                    lpR += alpha * (inputBuffer.float - lpR)
                    out.putFloat(tanh((lpL * 1.15f).toDouble()).toFloat())
                    out.putFloat(tanh((lpR * 1.15f).toDouble()).toFloat())
                    for (c in 2 until channelCount) out.putFloat(inputBuffer.float)
                } else {
                    lpL += alpha * (inputBuffer.float - lpL)
                    out.putFloat(tanh((lpL * 1.15f).toDouble()).toFloat())
                }
            }
        }

        if (!lpL.isFinite()) lpL = 0f
        if (!lpR.isFinite()) lpR = 0f

        out.flip()
    }
}

// =========================================================================
// 📌 CENTRAL AUDIO EFFECTS & PRO STUDIO EQ MANAGER
// =========================================================================

@UnstableApi
object AudioEffectsManager {
    private const val PREFS_NAME = "melovish_dsp_effects_v2"
    private var prefs: SharedPreferences? = null

    private val ioExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException && BuildConfig.DEBUG) {
            throwable.printStackTrace()
        }
    }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + ioExceptionHandler)

    private var spatialSpeedSaveJob: Job? = null
    private var preampSaveJob: Job? = null
    private var graphicBandSaveJob: Job? = null
    private var parametricSaveJob: Job? = null

    val spatialProcessor = Spatial3DAudioProcessor()
    val lofiProcessor = LofiAudioProcessor()
    val proEqProcessor = ProEqualizerAudioProcessor()
    val visualizerProcessor = VisualizerAudioProcessor()

    var onPlaybackSpeedChangeRequested: ((speed: Float, pitch: Float) -> Unit)? = null

    val isSpatial3DEnabled = mutableStateOf(false)
    val spatialSpeed = mutableFloatStateOf(0.14f)
    val isLofiEnabled = mutableStateOf(false)

    // Phase 3: Pro Studio EQ State
    var isProEqModeActive by mutableStateOf(false)
    var proEqSubMode by mutableStateOf(ProEqMode.GRAPHIC_10)
    var proEqPreampDb by mutableFloatStateOf(0f)
    var isProLimiterEnabled by mutableStateOf(true)
    var selectedProPreset by mutableStateOf("Flat")
    var proEqCurveVersion by mutableIntStateOf(0)
        private set

    val graphic10GainsDb = mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    val parametricBands = mutableStateListOf(
        ParametricBand(0, BiquadFilterType.LOW_SHELF, 80f, 0f, 0.8f, true),
        ParametricBand(1, BiquadFilterType.PEAKING, 250f, 0f, 1.2f, true),
        ParametricBand(2, BiquadFilterType.PEAKING, 1000f, 0f, 1.2f, true),
        ParametricBand(3, BiquadFilterType.PEAKING, 4000f, 0f, 1.2f, true),
        ParametricBand(4, BiquadFilterType.HIGH_SHELF, 10000f, 0f, 0.8f, true)
    )

    val pro10BandPresets: Map<String, List<Float>> = linkedMapOf(
        "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Audiophile" to listOf(1.5f, 1f, 0.5f, 0f, 0f, 0.5f, 1.5f, 2f, 1.5f, 1f),
        "Deep Bass" to listOf(7f, 6f, 4.5f, 2f, 0f, 0f, 0.5f, 1f, 1f, 0.5f),
        "Vocal Clarity" to listOf(-2f, -1.5f, -0.5f, 1.5f, 3.5f, 4.5f, 4f, 2f, 0.5f, -1f),
        "Rock" to listOf(4.5f, 3.5f, 2f, 0.5f, -1f, 0.5f, 2.5f, 3.5f, 4f, 3.5f),
        "Electronic" to listOf(5.5f, 4.5f, 2f, 0f, -1.5f, 1f, 2.5f, 4f, 4.5f, 3f),
        "Acoustic" to listOf(2f, 1.5f, 1f, 0.5f, 1.5f, 2f, 2.5f, 3f, 2f, 1f),
        "Late Night" to listOf(3f, 2f, 1f, 0f, -1f, -1f, 0f, 1f, 1.5f, 1f)
    )

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p

        isSpatial3DEnabled.value = p.getBoolean("spatial_enabled", false)
        spatialSpeed.floatValue = p.getFloat("spatial_speed", 0.14f).coerceIn(0.05f, 0.50f)
        spatialProcessor.enabled = isSpatial3DEnabled.value
        spatialProcessor.speedHz = spatialSpeed.floatValue

        isLofiEnabled.value = p.getBoolean("lofi_enabled", false)
        lofiProcessor.enabled = isLofiEnabled.value

        isProEqModeActive = p.getBoolean("pro_eq_active", false)
        proEqSubMode = try {
            ProEqMode.valueOf(p.getString("pro_eq_submode", ProEqMode.GRAPHIC_10.name) ?: ProEqMode.GRAPHIC_10.name)
        } catch (_: Exception) {
            ProEqMode.GRAPHIC_10
        }
        proEqPreampDb = p.getFloat("pro_eq_preamp", 0f).coerceIn(-12f, 12f)
        isProLimiterEnabled = p.getBoolean("pro_eq_limiter", true)
        selectedProPreset = p.getString("pro_eq_preset", "Flat") ?: "Flat"

        for (i in 0 until 10) {
            val g = p.getFloat("pro_g10_$i", 0f).coerceIn(-15f, 15f)
            graphic10GainsDb[i] = g
            proEqProcessor.updateGraphicBand(i, g)
        }

        val paraJson = p.getString("pro_parametric_bands", null)
        if (!paraJson.isNullOrBlank()) {
            try {
                val arr = JSONArray(paraJson)
                for (i in 0 until minOf(arr.length(), 5)) {
                    val obj = arr.getJSONObject(i)
                    val band = ParametricBand(
                        id = i,
                        type = try { BiquadFilterType.valueOf(obj.getString("type")) } catch (_: Exception) { BiquadFilterType.PEAKING },
                        freqHz = obj.getDouble("freq").toFloat().coerceIn(20f, 20000f),
                        gainDb = obj.getDouble("gain").toFloat().coerceIn(-15f, 15f),
                        q = obj.getDouble("q").toFloat().coerceIn(0.3f, 10f),
                        enabled = obj.optBoolean("enabled", true)
                    )
                    parametricBands[i] = band
                    proEqProcessor.updateParametricBand(band)
                }
            } catch (_: Exception) {}
        }

        proEqProcessor.mode = proEqSubMode
        proEqProcessor.updatePreampDb(proEqPreampDb)
        proEqProcessor.limiterEnabled = isProLimiterEnabled
        proEqProcessor.rebuildAllFilters()
        proEqCurveVersion++
    }

    fun setSpatial3D(enabled: Boolean) {
        isSpatial3DEnabled.value = enabled
        spatialProcessor.enabled = enabled
        ioScope.launch {
            prefs?.edit()?.putBoolean("spatial_enabled", enabled)?.apply()
        }
    }

    fun setSpatialSpeed(speedHz: Float) {
        val clamped = speedHz.coerceIn(0.05f, 0.50f)
        spatialSpeed.floatValue = clamped
        spatialProcessor.speedHz = clamped
        spatialSpeedSaveJob?.cancel()
        spatialSpeedSaveJob = ioScope.launch {
            delay(180L)
            prefs?.edit()?.putFloat("spatial_speed", clamped)?.apply()
        }
    }

    fun setLofiEnabled(enabled: Boolean) {
        isLofiEnabled.value = enabled
        lofiProcessor.enabled = enabled
        ioScope.launch {
            prefs?.edit()?.putBoolean("lofi_enabled", enabled)?.apply()
        }
        if (enabled) {
            onPlaybackSpeedChangeRequested?.invoke(0.83f, 0.88f)
        } else {
            onPlaybackSpeedChangeRequested?.invoke(1.0f, 1.0f)
        }
    }

    fun setProEqActive(active: Boolean, masterEqEnabled: Boolean) {
        isProEqModeActive = active
        proEqProcessor.enabled = active && masterEqEnabled
        proEqCurveVersion++
        ioScope.launch {
            prefs?.edit()?.putBoolean("pro_eq_active", active)?.apply()
        }
    }

    fun syncMasterEqEnabled(masterEqEnabled: Boolean) {
        proEqProcessor.enabled = isProEqModeActive && masterEqEnabled
        proEqCurveVersion++
    }

    fun updateProEqSubMode(newMode: ProEqMode) {
        proEqSubMode = newMode
        proEqProcessor.mode = newMode
        proEqCurveVersion++
        ioScope.launch {
            prefs?.edit()?.putString("pro_eq_submode", newMode.name)?.apply()
        }
    }

    fun setProPreampDb(db: Float) {
        val clamped = db.coerceIn(-12f, 12f)
        proEqPreampDb = clamped
        proEqProcessor.updatePreampDb(clamped)
        proEqCurveVersion++
        preampSaveJob?.cancel()
        preampSaveJob = ioScope.launch {
            delay(180L)
            prefs?.edit()?.putFloat("pro_eq_preamp", clamped)?.apply()
        }
    }

    fun setProLimiter(enabled: Boolean) {
        isProLimiterEnabled = enabled
        proEqProcessor.limiterEnabled = enabled
        ioScope.launch {
            prefs?.edit()?.putBoolean("pro_eq_limiter", enabled)?.apply()
        }
    }

    fun setProGraphicBand(index: Int, gainDb: Float) {
        if (index !in 0 until 10) return
        val clamped = gainDb.coerceIn(-15f, 15f)
        graphic10GainsDb[index] = clamped
        selectedProPreset = "Custom"
        proEqProcessor.updateGraphicBand(index, clamped)
        proEqCurveVersion++
        val snapshot = graphic10GainsDb.toList()
        graphicBandSaveJob?.cancel()
        graphicBandSaveJob = ioScope.launch {
            delay(180L)
            val editor = prefs?.edit()?.putString("pro_eq_preset", "Custom")
            for (i in 0 until minOf(10, snapshot.size)) {
                editor?.putFloat("pro_g10_$i", snapshot[i])
            }
            editor?.apply()
        }
    }

    fun applyPro10Preset(presetName: String) {
        val curve = pro10BandPresets[presetName] ?: pro10BandPresets["Flat"] ?: return
        selectedProPreset = presetName
        for (i in 0 until 10) {
            val g = curve.getOrElse(i) { 0f }
            graphic10GainsDb[i] = g
            proEqProcessor.updateGraphicBand(i, g)
        }
        proEqCurveVersion++
        val snapshot = graphic10GainsDb.toList()
        graphicBandSaveJob?.cancel()
        ioScope.launch {
            val editor = prefs?.edit()?.putString("pro_eq_preset", presetName)
            for (i in 0 until minOf(10, snapshot.size)) {
                editor?.putFloat("pro_g10_$i", snapshot[i])
            }
            editor?.apply()
        }
    }

    fun updateParametricBand(updated: ParametricBand) {
        if (updated.id !in 0 until 5) return
        parametricBands[updated.id] = updated
        proEqProcessor.updateParametricBand(updated)
        proEqCurveVersion++
        saveParametricBandsDebounced(parametricBands.toList())
    }

    fun resetParametricBands() {
        val defaults = listOf(
            ParametricBand(0, BiquadFilterType.LOW_SHELF, 80f, 0f, 0.8f, true),
            ParametricBand(1, BiquadFilterType.PEAKING, 250f, 0f, 1.2f, true),
            ParametricBand(2, BiquadFilterType.PEAKING, 1000f, 0f, 1.2f, true),
            ParametricBand(3, BiquadFilterType.PEAKING, 4000f, 0f, 1.2f, true),
            ParametricBand(4, BiquadFilterType.HIGH_SHELF, 10000f, 0f, 0.8f, true)
        )
        defaults.forEach {
            parametricBands[it.id] = it
            proEqProcessor.updateParametricBand(it)
        }
        proEqCurveVersion++
        saveParametricBandsDebounced(defaults, immediate = true)
    }

    private fun saveParametricBandsDebounced(snapshot: List<ParametricBand>, immediate: Boolean = false) {
        parametricSaveJob?.cancel()
        parametricSaveJob = ioScope.launch {
            if (!immediate) delay(200L)
            val arr = JSONArray()
            snapshot.forEach { b ->
                arr.put(
                    JSONObject().apply {
                        put("type", b.type.name)
                        put("freq", b.freqHz.toDouble())
                        put("gain", b.gainDb.toDouble())
                        put("q", b.q.toDouble())
                        put("enabled", b.enabled)
                    }
                )
            }
            prefs?.edit()?.putString("pro_parametric_bands", arr.toString())?.apply()
        }
    }
}

private fun formatTwoDecimalHz(value: Float): String {
    val hundredths = (value.coerceAtLeast(0f) * 100f).roundToInt()
    val whole = hundredths / 100
    val frac = hundredths % 100
    return buildString(8) {
        append(whole)
        append('.')
        if (frac < 10) append('0')
        append(frac)
        append(" Hz")
    }
}

// =========================================================================
// 📌 CUSTOM AUDIO EFFECTS SETTINGS CARD (Used in SettingsScreen.kt)
// =========================================================================

@UnstableApi
@Composable
fun AudioEffectsSettingsSection(
    manager: MusicManager,
    isDark: Boolean
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        Text("Custom Audio Effects", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("Real-time DSP effects powered by Melovish audio engine.", color = Color(0xFF64748B), fontSize = 12.sp)
        Spacer(modifier = Modifier.height(16.dp))

        // 1. 3D Spatial Audio (8D)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text("🌌", fontSize = 20.sp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("3D Spatial Audio", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Smooth 360° surround panning effect.", color = Color(0xFF64748B), fontSize = 12.sp)
                }
            }
            Switch(
                checked = AudioEffectsManager.isSpatial3DEnabled.value,
                onCheckedChange = {
                    manager.triggerHapticFeedback(false)
                    AudioEffectsManager.setSpatial3D(it)
                },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
            )
        }

        AnimatedVisibility(
            visible = AudioEffectsManager.isSpatial3DEnabled.value,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Rotation Speed", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text(
                        formatTwoDecimalHz(AudioEffectsManager.spatialSpeed.floatValue),
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                MelovishPillSlider(
                    value = AudioEffectsManager.spatialSpeed.floatValue,
                    valueRange = 0.05f..0.45f,
                    onValueChange = { AudioEffectsManager.setSpatialSpeed(it) },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 8
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. Lo-Fi Chill Mode (0.83x speed, 0.88 pitch, warm filter)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text("🌙", fontSize = 20.sp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Lo-Fi Slowed & Warm", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("0.83x speed, warm tape rolloff & chill pitch.", color = Color(0xFF64748B), fontSize = 12.sp)
                }
            }
            Switch(
                checked = AudioEffectsManager.isLofiEnabled.value,
                onCheckedChange = {
                    manager.triggerHapticFeedback(false)
                    AudioEffectsManager.setLofiEnabled(it)
                },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
            )
        }
    }
}

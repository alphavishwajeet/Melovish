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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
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

// Hoisted shapes & DSP helpers (zero per-frame allocations)
private val EffectsCardShape22 = RoundedCornerShape(22.dp)
private val EffectsChipShape12 = RoundedCornerShape(12.dp)
private val EffectsPillShape10 = RoundedCornerShape(10.dp)

private const val DSP_RAMP_STEP = 1f / 256f

private inline fun fastTanh(x: Float): Float {
    if (x >= 3f) return 1f
    if (x <= -3f) return -1f
    val x2 = x * x
    return x * (27f + x2) / (27f + 9f * x2)
}

private inline fun stepRamp(current: Float, target: Float, step: Float = DSP_RAMP_STEP): Float {
    val diff = target - current
    return if (abs(diff) <= step) target else current + if (diff > 0f) step else -step
}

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

enum class SpatialPattern(val label: String) {
    ORBIT_360("360° Orbit"),
    PENDULUM("L–R Pendulum"),
    STAGE_FRONT("Stage Front")
}

enum class AudioVibePreset(val label: String) {
    OFF("Off"),
    CONCERT_8D("8D Concert"),
    MIDNIGHT_LOFI("Midnight Lo-Fi"),
    NIGHTCORE("Nightcore"),
    WIDE_STUDIO("Wide Studio")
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

    @Volatile var peakLinear: Float = 0f
    @Volatile var isClipping: Boolean = false
    private var clipHoldSamples: Int = 0

    @Volatile private var sampleRateHz: Int = 44100
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT

    // Smooth click-free bypass & preamp ramping
    private var currentMix: Float = 0f
    private var currentPreamp: Float = 1.0f
    private var filtersDirty: Boolean = false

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
        currentMix = if (enabled) 1f else 0f
        currentPreamp = preampGainLinear
        rebuildAllFilters()
        return inputAudioFormat
    }

    private fun resetFilters() {
        for (f in graphicFilters) f.reset()
        for (f in parametricFilters) f.reset()
        filtersDirty = false
    }

    override fun onFlush() {
        resetFilters()
        currentMix = if (enabled) 1f else 0f
        currentPreamp = preampGainLinear
        peakLinear = 0f
        isClipping = false
        clipHoldSamples = 0
    }

    override fun onReset() {
        onFlush()
    }

    private inline fun softKneeLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= 0.85f) return x
        val excess = (ax - 0.85f) / 0.15f
        val limited = 0.85f + 0.145f * fastTanh(excess)
        return if (x >= 0f) limited else -limited
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val targetMix = if (enabled) 1f else 0f
        if (targetMix == 0f && currentMix == 0f) {
            if (filtersDirty) resetFilters()
            currentPreamp = preampGainLinear
            out.put(inputBuffer)
            out.flip()
            peakLinear = if (peakLinear < 0.001f) 0f else peakLinear * 0.85f
            isClipping = false
            return
        }

        filtersDirty = true
        val targetPreamp = preampGainLinear
        var curMix = currentMix
        var curPreamp = currentPreamp
        val useLimiter = limiterEnabled
        val isGraphic = mode == ProEqMode.GRAPHIC_10
        var blockPeak = 0f
        var clippedThisBlock = false
        var processedFrames = 0

        if (encoding == C.ENCODING_PCM_16BIT) {
            val frames = remaining / (2 * channelCount)
            processedFrames = frames
            for (frame in 0 until frames) {
                if (curMix != targetMix) curMix = stepRamp(curMix, targetMix)
                if (curPreamp != targetPreamp) curPreamp = stepRamp(curPreamp, targetPreamp, 0.008f)

                if (channelCount >= 2) {
                    val dryL = inputBuffer.short / 32768f
                    val dryR = inputBuffer.short / 32768f
                    var l = dryL * curPreamp
                    var r = dryR * curPreamp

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

                    if (curMix < 1f) {
                        l = dryL + (l - dryL) * curMix
                        r = dryR + (r - dryR) * curMix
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

                    for (c in 2 until channelCount) {
                        out.putShort(inputBuffer.short)
                    }
                } else {
                    val dryM = inputBuffer.short / 32768f
                    var m = dryM * curPreamp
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
                    if (curMix < 1f) {
                        m = dryM + (m - dryM) * curMix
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
                if (curMix != targetMix) curMix = stepRamp(curMix, targetMix)
                if (curPreamp != targetPreamp) curPreamp = stepRamp(curPreamp, targetPreamp, 0.008f)

                if (channelCount >= 2) {
                    val dryL = inputBuffer.float
                    val dryR = inputBuffer.float
                    var l = dryL * curPreamp
                    var r = dryR * curPreamp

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

                    if (curMix < 1f) {
                        l = dryL + (l - dryL) * curMix
                        r = dryR + (r - dryR) * curMix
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
                    val dryM = inputBuffer.float
                    var m = dryM * curPreamp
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
                    if (curMix < 1f) {
                        m = dryM + (m - dryM) * curMix
                    }
                    val rawMax = abs(m)
                    if (rawMax > blockPeak) blockPeak = rawMax
                    if (rawMax > 0.96f) clippedThisBlock = true
                    m = if (useLimiter) softKneeLimit(m) else m.coerceIn(-1f, 1f)
                    out.putFloat(m)
                }
            }
        }

        currentMix = curMix
        currentPreamp = curPreamp
        if (targetMix == 0f && curMix == 0f && filtersDirty) {
            resetFilters()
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
        } else if (bassEnergy != 0f || midEnergy != 0f || overallEnergy != 0f || lpState != 0f) {
            lpState = 0f
            bassEnergy = 0f
            midEnergy = 0f
            overallEnergy = 0f
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }
}

// =========================================================================
// 📌 SPATIAL 3D AUDIO PROCESSOR (Trig-Free Phasor + Click-Free Ramp)
// =========================================================================

@UnstableApi
class Spatial3DAudioProcessor : BaseAudioProcessor() {

    @Volatile var enabled: Boolean = false
    @Volatile var speedHz: Float = 0.14f
    @Volatile var depth: Float = 0.72f
    @Volatile var pattern: SpatialPattern = SpatialPattern.ORBIT_360

    private var sampleRate: Int = 44100
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT

    // Unit-circle phasor state (eliminates per-sample sin()/cos() calls)
    private var phasorCos: Double = 1.0
    private var phasorSin: Double = 0.0
    private var cachedSpeedHz: Float = -1f
    private var cachedSampleRate: Int = -1
    private var cosInc: Double = 1.0
    private var sinInc: Double = 0.0

    // Click-free enable & depth ramping
    private var currentDepth: Float = 0f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        encoding = inputAudioFormat.encoding
        currentDepth = computeTargetDepth()
        updatePhasorIncrementIfNeeded()
        return inputAudioFormat
    }

    override fun onFlush() {
        phasorCos = 1.0
        phasorSin = 0.0
        currentDepth = computeTargetDepth()
    }

    override fun onReset() {
        onFlush()
    }

    private fun computeTargetDepth(): Float {
        if (!enabled) return 0f
        val base = depth.coerceIn(0.05f, 1.0f)
        return if (pattern == SpatialPattern.STAGE_FRONT) base * 0.48f else base
    }

    private fun updatePhasorIncrementIfNeeded() {
        val spd = speedHz.coerceIn(0.05f, 0.50f)
        if (spd != cachedSpeedHz || sampleRate != cachedSampleRate) {
            val phaseInc = (2.0 * PI * spd) / sampleRate
            cosInc = cos(phaseInc)
            sinInc = sin(phaseInc)
            cachedSpeedHz = spd
            cachedSampleRate = sampleRate
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val targetDepth = computeTargetDepth()
        if (channelCount < 2 || (targetDepth == 0f && currentDepth == 0f)) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        updatePhasorIncrementIfNeeded()
        val isOrbit = pattern == SpatialPattern.ORBIT_360
        var pCos = phasorCos
        var pSin = phasorSin
        val cInc = cosInc
        val sInc = sinInc
        var curDepth = currentDepth

        if (encoding == C.ENCODING_PCM_16BIT) {
            val frames = remaining / (2 * channelCount)
            for (i in 0 until frames) {
                if (curDepth != targetDepth) curDepth = stepRamp(curDepth, targetDepth)
                val sinP = pSin.toFloat()
                val pan = sinP * curDepth
                val frontBack = if (isOrbit) {
                    1.0f - ((1.0f - pCos.toFloat()) * 0.09f * curDepth)
                } else {
                    1.0f
                }
                val leftGain = ((1.0f - pan * 0.52f) * frontBack).coerceIn(0.20f, 1.25f)
                val rightGain = ((1.0f + pan * 0.52f) * frontBack).coerceIn(0.20f, 1.25f)

                val l = (inputBuffer.short * leftGain).toInt().coerceIn(-32768, 32767).toShort()
                val r = (inputBuffer.short * rightGain).toInt().coerceIn(-32768, 32767).toShort()
                out.putShort(l)
                out.putShort(r)
                for (c in 2 until channelCount) out.putShort(inputBuffer.short)

                val nextCos = pCos * cInc - pSin * sInc
                val nextSin = pSin * cInc + pCos * sInc
                pCos = nextCos
                pSin = nextSin
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            val frames = remaining / (4 * channelCount)
            for (i in 0 until frames) {
                if (curDepth != targetDepth) curDepth = stepRamp(curDepth, targetDepth)
                val sinP = pSin.toFloat()
                val pan = sinP * curDepth
                val frontBack = if (isOrbit) {
                    1.0f - ((1.0f - pCos.toFloat()) * 0.09f * curDepth)
                } else {
                    1.0f
                }
                val leftGain = ((1.0f - pan * 0.52f) * frontBack).coerceIn(0.20f, 1.25f)
                val rightGain = ((1.0f + pan * 0.52f) * frontBack).coerceIn(0.20f, 1.25f)

                out.putFloat((inputBuffer.float * leftGain).coerceIn(-1f, 1f))
                out.putFloat((inputBuffer.float * rightGain).coerceIn(-1f, 1f))
                for (c in 2 until channelCount) out.putFloat(inputBuffer.float)

                val nextCos = pCos * cInc - pSin * sInc
                val nextSin = pSin * cInc + pCos * sInc
                pCos = nextCos
                pSin = nextSin
            }
        }

        // Renormalize phasor once per buffer so amplitude never drifts
        val mag = hypot(pCos, pSin)
        if (mag > 1e-9 && mag.isFinite()) {
            phasorCos = pCos / mag
            phasorSin = pSin / mag
        } else {
            phasorCos = 1.0
            phasorSin = 0.0
        }
        currentDepth = curDepth

        out.flip()
    }
}

// =========================================================================
// 📌 LO-FI CHILL AUDIO PROCESSOR (Fast Saturation + Click-Free Ramp)
// =========================================================================

@UnstableApi
class LofiAudioProcessor : BaseAudioProcessor() {

    @Volatile var enabled: Boolean = false
    @Volatile var cutoffHz: Float = 4800f
    @Volatile var vinylCrackleEnabled: Boolean = false

    private var sampleRate: Int = 44100
    private var encoding: Int = C.ENCODING_PCM_16BIT
    private var channelCount: Int = 2
    private var lpL: Float = 0f
    private var lpR: Float = 0f
    private var rngState: Int = 0x5A3C9E17
    private var currentMix: Float = 0f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        encoding = inputAudioFormat.encoding
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        currentMix = if (enabled) 1f else 0f
        return inputAudioFormat
    }

    override fun onFlush() {
        lpL = 0f
        lpR = 0f
        currentMix = if (enabled) 1f else 0f
    }

    override fun onReset() {
        onFlush()
    }

    private fun nextVinylNoise(): Float {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        val norm = (x and 0xFFFF) / 32768f - 1f
        val pop = if ((x and 0x7FFF) < 6) norm * 0.032f else 0f
        return norm * 0.0028f + pop
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val targetMix = if (enabled) 1f else 0f
        if (targetMix == 0f && currentMix == 0f) {
            if (lpL != 0f || lpR != 0f) {
                lpL = 0f
                lpR = 0f
            }
            out.put(inputBuffer)
            out.flip()
            return
        }

        val sr = sampleRate.toDouble()
        val fc = cutoffHz.toDouble().coerceIn(2000.0, 12000.0)
        val dt = 1.0 / sr
        val rc = 1.0 / (2.0 * PI * fc)
        val alpha = (dt / (rc + dt)).toFloat().coerceIn(0.05f, 0.96f)
        val bypassFilter = cutoffHz >= 11800f
        val addCrackle = vinylCrackleEnabled
        var curMix = currentMix

        if (encoding == C.ENCODING_PCM_16BIT) {
            val frames = remaining / (2 * channelCount)
            for (i in 0 until frames) {
                if (curMix != targetMix) curMix = stepRamp(curMix, targetMix)
                val crackle = if (addCrackle) nextVinylNoise() else 0f
                if (channelCount >= 2) {
                    val rawL = inputBuffer.short / 32768f
                    val rawR = inputBuffer.short / 32768f
                    val filtL = if (bypassFilter) rawL else { lpL += alpha * (rawL - lpL); lpL }
                    val filtR = if (bypassFilter) rawR else { lpR += alpha * (rawR - lpR); lpR }
                    val wetL = fastTanh((filtL + crackle) * 1.12f)
                    val wetR = fastTanh((filtR + crackle) * 1.12f)
                    val outL = if (curMix < 1f) rawL + (wetL - rawL) * curMix else wetL
                    val outR = if (curMix < 1f) rawR + (wetR - rawR) * curMix else wetR
                    out.putShort((outL * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    out.putShort((outR * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    for (c in 2 until channelCount) out.putShort(inputBuffer.short)
                } else {
                    val rawM = inputBuffer.short / 32768f
                    val filtM = if (bypassFilter) rawM else { lpL += alpha * (rawM - lpL); lpL }
                    val wetM = fastTanh((filtM + crackle) * 1.12f)
                    val outM = if (curMix < 1f) rawM + (wetM - rawM) * curMix else wetM
                    out.putShort((outM * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            val frames = remaining / (4 * channelCount)
            for (i in 0 until frames) {
                if (curMix != targetMix) curMix = stepRamp(curMix, targetMix)
                val crackle = if (addCrackle) nextVinylNoise() else 0f
                if (channelCount >= 2) {
                    val rawL = inputBuffer.float
                    val rawR = inputBuffer.float
                    val filtL = if (bypassFilter) rawL else { lpL += alpha * (rawL - lpL); lpL }
                    val filtR = if (bypassFilter) rawR else { lpR += alpha * (rawR - lpR); lpR }
                    val wetL = fastTanh((filtL + crackle) * 1.12f)
                    val wetR = fastTanh((filtR + crackle) * 1.12f)
                    out.putFloat(if (curMix < 1f) rawL + (wetL - rawL) * curMix else wetL)
                    out.putFloat(if (curMix < 1f) rawR + (wetR - rawR) * curMix else wetR)
                    for (c in 2 until channelCount) out.putFloat(inputBuffer.float)
                } else {
                    val rawM = inputBuffer.float
                    val filtM = if (bypassFilter) rawM else { lpL += alpha * (rawM - lpL); lpL }
                    val wetM = fastTanh((filtM + crackle) * 1.12f)
                    out.putFloat(if (curMix < 1f) rawM + (wetM - rawM) * curMix else wetM)
                }
            }
        }

        currentMix = curMix
        if (!lpL.isFinite() || abs(lpL) < 1e-18f) lpL = 0f
        if (!lpR.isFinite() || abs(lpR) < 1e-18f) lpR = 0f
        if (targetMix == 0f && curMix == 0f) {
            lpL = 0f
            lpR = 0f
        }

        out.flip()
    }
}

// =========================================================================
// 📌 LIVE REAL-TIME SCHROEDER REVERB PROCESSOR (Tail-Safe + Zero Realloc)
// =========================================================================

@UnstableApi
class LiveReverbAudioProcessor : BaseAudioProcessor() {

    @Volatile var preset: StudioReverbPreset = StudioReverbPreset.NONE
    @Volatile var wetMix: Float = 0.28f

    private var sampleRate: Int = 44100
    private var allocatedSampleRate: Int = -1
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT

    private var combsL: Array<FloatArray> = emptyArray()
    private var combsR: Array<FloatArray> = emptyArray()
    private val idxL = IntArray(4)
    private val idxR = IntArray(4)
    private val lpL = FloatArray(4)
    private val lpR = FloatArray(4)

    // Smooth wet ramp + stale tail guard so re-enabling never blasts old-song audio
    private var currentWet: Float = 0f
    private var lastActivePreset: StudioReverbPreset = StudioReverbPreset.ROOM
    private var delayLinesDirty: Boolean = false

    private fun ensureDelayLines(sr: Int) {
        if (allocatedSampleRate == sr && combsL.size == 4 && combsR.size == 4) {
            if (delayLinesDirty) clearDelayLines()
            return
        }
        val scale = sr / 44100f
        val delaysL = intArrayOf(
            (1116 * scale).toInt().coerceAtLeast(64),
            (1188 * scale).toInt().coerceAtLeast(64),
            (1277 * scale).toInt().coerceAtLeast(64),
            (1356 * scale).toInt().coerceAtLeast(64)
        )
        val delaysR = intArrayOf(
            (1139 * scale).toInt().coerceAtLeast(64),
            (1211 * scale).toInt().coerceAtLeast(64),
            (1300 * scale).toInt().coerceAtLeast(64),
            (1379 * scale).toInt().coerceAtLeast(64)
        )
        combsL = Array(4) { FloatArray(delaysL[it]) }
        combsR = Array(4) { FloatArray(delaysR[it]) }
        allocatedSampleRate = sr
        clearDelayLines()
    }

    private fun clearDelayLines() {
        for (c in combsL.indices) combsL[c].fill(0f)
        for (c in combsR.indices) combsR[c].fill(0f)
        idxL.fill(0)
        idxR.fill(0)
        lpL.fill(0f)
        lpR.fill(0f)
        delayLinesDirty = false
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        encoding = inputAudioFormat.encoding
        ensureDelayLines(sampleRate)
        currentWet = if (preset == StudioReverbPreset.NONE) 0f else wetMix.coerceIn(0f, 0.80f)
        return inputAudioFormat
    }

    override fun onFlush() {
        clearDelayLines()
        currentWet = if (preset == StudioReverbPreset.NONE) 0f else wetMix.coerceIn(0f, 0.80f)
    }

    override fun onReset() {
        onFlush()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val activePreset = preset
        if (activePreset != StudioReverbPreset.NONE) {
            lastActivePreset = activePreset
        }
        val targetWet = if (activePreset == StudioReverbPreset.NONE) 0f else wetMix.coerceIn(0f, 0.80f)

        if ((targetWet < 0.005f && currentWet < 0.005f) || combsL.size != 4) {
            currentWet = 0f
            if (delayLinesDirty) clearDelayLines()
            out.put(inputBuffer)
            out.flip()
            return
        }

        delayLinesDirty = true
        val effectivePreset = if (activePreset != StudioReverbPreset.NONE) activePreset else lastActivePreset
        val fb = effectivePreset.roomFeedback
        val damp = effectivePreset.damping
        var curWet = currentWet

        if (encoding == C.ENCODING_PCM_16BIT) {
            val frames = remaining / (2 * channelCount)
            for (f in 0 until frames) {
                if (curWet != targetWet) curWet = stepRamp(curWet, targetWet)
                val dry = 1f - (curWet * 0.42f)

                if (channelCount >= 2) {
                    val inL = inputBuffer.short / 32768f
                    val inR = inputBuffer.short / 32768f
                    val monoIn = (inL + inR) * 0.5f

                    var accL = 0f
                    var accR = 0f
                    for (c in 0 until 4) {
                        val bL = combsL[c]
                        val pL = idxL[c]
                        val dL = bL[pL]
                        val nextLpL = dL * (1f - damp) + lpL[c] * damp
                        lpL[c] = if (abs(nextLpL) < 1e-18f || !nextLpL.isFinite()) 0f else nextLpL
                        bL[pL] = monoIn + lpL[c] * fb
                        idxL[c] = if (pL + 1 >= bL.size) 0 else pL + 1
                        accL += dL

                        val bR = combsR[c]
                        val pR = idxR[c]
                        val dR = bR[pR]
                        val nextLpR = dR * (1f - damp) + lpR[c] * damp
                        lpR[c] = if (abs(nextLpR) < 1e-18f || !nextLpR.isFinite()) 0f else nextLpR
                        bR[pR] = monoIn + lpR[c] * fb
                        idxR[c] = if (pR + 1 >= bR.size) 0 else pR + 1
                        accR += dR
                    }

                    val outL = (inL * dry + (accL * 0.25f) * curWet).coerceIn(-1f, 1f)
                    val outR = (inR * dry + (accR * 0.25f) * curWet).coerceIn(-1f, 1f)
                    out.putShort((outL * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    out.putShort((outR * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    for (c in 2 until channelCount) out.putShort(inputBuffer.short)
                } else {
                    val inM = inputBuffer.short / 32768f
                    var acc = 0f
                    for (c in 0 until 4) {
                        val bL = combsL[c]
                        val pL = idxL[c]
                        val dL = bL[pL]
                        val nextLpL = dL * (1f - damp) + lpL[c] * damp
                        lpL[c] = if (abs(nextLpL) < 1e-18f || !nextLpL.isFinite()) 0f else nextLpL
                        bL[pL] = inM + lpL[c] * fb
                        idxL[c] = if (pL + 1 >= bL.size) 0 else pL + 1
                        acc += dL
                    }
                    val outM = (inM * dry + (acc * 0.25f) * curWet).coerceIn(-1f, 1f)
                    out.putShort((outM * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            val frames = remaining / (4 * channelCount)
            for (f in 0 until frames) {
                if (curWet != targetWet) curWet = stepRamp(curWet, targetWet)
                val dry = 1f - (curWet * 0.42f)

                if (channelCount >= 2) {
                    val inL = inputBuffer.float
                    val inR = inputBuffer.float
                    val monoIn = (inL + inR) * 0.5f

                    var accL = 0f
                    var accR = 0f
                    for (c in 0 until 4) {
                        val bL = combsL[c]
                        val pL = idxL[c]
                        val dL = bL[pL]
                        val nextLpL = dL * (1f - damp) + lpL[c] * damp
                        lpL[c] = if (abs(nextLpL) < 1e-18f || !nextLpL.isFinite()) 0f else nextLpL
                        bL[pL] = monoIn + lpL[c] * fb
                        idxL[c] = if (pL + 1 >= bL.size) 0 else pL + 1
                        accL += dL

                        val bR = combsR[c]
                        val pR = idxR[c]
                        val dR = bR[pR]
                        val nextLpR = dR * (1f - damp) + lpR[c] * damp
                        lpR[c] = if (abs(nextLpR) < 1e-18f || !nextLpR.isFinite()) 0f else nextLpR
                        bR[pR] = monoIn + lpR[c] * fb
                        idxR[c] = if (pR + 1 >= bR.size) 0 else pR + 1
                        accR += dR
                    }

                    out.putFloat((inL * dry + (accL * 0.25f) * curWet).coerceIn(-1f, 1f))
                    out.putFloat((inR * dry + (accR * 0.25f) * curWet).coerceIn(-1f, 1f))
                    for (c in 2 until channelCount) out.putFloat(inputBuffer.float)
                } else {
                    val inM = inputBuffer.float
                    var acc = 0f
                    for (c in 0 until 4) {
                        val bL = combsL[c]
                        val pL = idxL[c]
                        val dL = bL[pL]
                        val nextLpL = dL * (1f - damp) + lpL[c] * damp
                        lpL[c] = if (abs(nextLpL) < 1e-18f || !nextLpL.isFinite()) 0f else nextLpL
                        bL[pL] = inM + lpL[c] * fb
                        idxL[c] = if (pL + 1 >= bL.size) 0 else pL + 1
                        acc += dL
                    }
                    out.putFloat((inM * dry + (acc * 0.25f) * curWet).coerceIn(-1f, 1f))
                }
            }
        }

        currentWet = curWet
        if (targetWet == 0f && curWet == 0f && delayLinesDirty) {
            clearDelayLines()
        }

        out.flip()
    }
}

// =========================================================================
// 📌 STEREO FIELD (MID-SIDE WIDTH + L/R BALANCE) & SMART LOUDNESS LEVELER
// =========================================================================

@UnstableApi
class StereoFieldAudioProcessor : BaseAudioProcessor() {

    @Volatile var stereoFieldEnabled: Boolean = false
    @Volatile var stereoWidth: Float = 1.0f
    @Volatile var balance: Float = 0.0f
    @Volatile var smartLoudnessEnabled: Boolean = false

    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT
    private var envRms: Float = 0.22f
    private var currentGain: Float = 1.0f

    // Click-free parameter ramping
    private var currentWidth: Float = 1.0f
    private var currentLeftBalGain: Float = 1.0f
    private var currentRightBalGain: Float = 1.0f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioFormat.NOT_SET
        }
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        encoding = inputAudioFormat.encoding
        syncRampTargetsImmediate()
        return inputAudioFormat
    }

    private fun syncRampTargetsImmediate() {
        val applyStereo = stereoFieldEnabled
        currentWidth = if (applyStereo) stereoWidth.coerceIn(0f, 1.6f) else 1.0f
        val bal = if (applyStereo) balance.coerceIn(-1f, 1f) else 0f
        currentLeftBalGain = if (bal > 0f) 1f - bal else 1f
        currentRightBalGain = if (bal < 0f) 1f + bal else 1f
    }

    override fun onFlush() {
        envRms = 0.22f
        currentGain = 1.0f
        syncRampTargetsImmediate()
    }

    override fun onReset() {
        onFlush()
    }

    private inline fun softLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= 0.86f) return x
        val excess = (ax - 0.86f) / 0.14f
        val limited = 0.86f + 0.135f * fastTanh(excess)
        return if (x >= 0f) limited else -limited
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val applyStereoTarget = stereoFieldEnabled
        val targetWidth = if (applyStereoTarget) stereoWidth.coerceIn(0f, 1.6f) else 1.0f
        val bal = if (applyStereoTarget) balance.coerceIn(-1f, 1f) else 0f
        val targetLeftBal = if (bal > 0f) 1f - bal else 1f
        val targetRightBal = if (bal < 0f) 1f + bal else 1f
        val applyLoudness = smartLoudnessEnabled

        val stereoActive = abs(targetWidth - 1.0f) >= 0.005f ||
            abs(currentWidth - 1.0f) >= 0.005f ||
            abs(targetLeftBal - 1.0f) >= 0.005f ||
            abs(currentLeftBalGain - 1.0f) >= 0.005f ||
            abs(targetRightBal - 1.0f) >= 0.005f ||
            abs(currentRightBalGain - 1.0f) >= 0.005f

        val loudnessRampingOut = !applyLoudness && abs(currentGain - 1.0f) >= 0.004f

        if (!stereoActive && !applyLoudness && !loudnessRampingOut) {
            currentWidth = 1.0f
            currentLeftBalGain = 1.0f
            currentRightBalGain = 1.0f
            currentGain = 1.0f
            envRms = 0.22f
            out.put(inputBuffer)
            out.flip()
            return
        }

        var curW = currentWidth
        var curLBal = currentLeftBalGain
        var curRBal = currentRightBalGain

        if (encoding == C.ENCODING_PCM_16BIT) {
            val frames = remaining / (2 * channelCount)
            for (i in 0 until frames) {
                if (curW != targetWidth) curW = stepRamp(curW, targetWidth, 0.006f)
                if (curLBal != targetLeftBal) curLBal = stepRamp(curLBal, targetLeftBal)
                if (curRBal != targetRightBal) curRBal = stepRamp(curRBal, targetRightBal)

                if (channelCount >= 2) {
                    var l = inputBuffer.short / 32768f
                    var r = inputBuffer.short / 32768f

                    if (stereoActive) {
                        val mid = (l + r) * 0.5f
                        val side = (l - r) * 0.5f * curW
                        l = (mid + side) * curLBal
                        r = (mid - side) * curRBal
                    }

                    if (applyLoudness) {
                        val sampleEnergy = (l * l + r * r) * 0.5f
                        envRms = envRms * 0.9992f + sampleEnergy * 0.0008f
                        val rms = sqrt(envRms.coerceAtLeast(1e-6f))
                        val targetGain = if (rms > 0.012f) (0.26f / rms).coerceIn(0.80f, 2.05f) else 1.0f
                        val coeff = if (targetGain < currentGain) 0.012f else 0.0008f
                        currentGain += (targetGain - currentGain) * coeff
                        l = softLimit(l * currentGain)
                        r = softLimit(r * currentGain)
                    } else if (loudnessRampingOut) {
                        currentGain = stepRamp(currentGain, 1.0f)
                        l = softLimit(l * currentGain)
                        r = softLimit(r * currentGain)
                    } else {
                        l = softLimit(l)
                        r = softLimit(r)
                    }

                    out.putShort((l * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    out.putShort((r * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    for (c in 2 until channelCount) out.putShort(inputBuffer.short)
                } else {
                    var m = inputBuffer.short / 32768f
                    if (applyLoudness) {
                        envRms = envRms * 0.9992f + (m * m) * 0.0008f
                        val rms = sqrt(envRms.coerceAtLeast(1e-6f))
                        val targetGain = if (rms > 0.012f) (0.26f / rms).coerceIn(0.80f, 2.05f) else 1.0f
                        val coeff = if (targetGain < currentGain) 0.012f else 0.0008f
                        currentGain += (targetGain - currentGain) * coeff
                        m = softLimit(m * currentGain)
                    } else if (loudnessRampingOut) {
                        currentGain = stepRamp(currentGain, 1.0f)
                        m = softLimit(m * currentGain)
                    }
                    out.putShort((m * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            val frames = remaining / (4 * channelCount)
            for (i in 0 until frames) {
                if (curW != targetWidth) curW = stepRamp(curW, targetWidth, 0.006f)
                if (curLBal != targetLeftBal) curLBal = stepRamp(curLBal, targetLeftBal)
                if (curRBal != targetRightBal) curRBal = stepRamp(curRBal, targetRightBal)

                if (channelCount >= 2) {
                    var l = inputBuffer.float
                    var r = inputBuffer.float

                    if (stereoActive) {
                        val mid = (l + r) * 0.5f
                        val side = (l - r) * 0.5f * curW
                        l = (mid + side) * curLBal
                        r = (mid - side) * curRBal
                    }

                    if (applyLoudness) {
                        val sampleEnergy = (l * l + r * r) * 0.5f
                        envRms = envRms * 0.9992f + sampleEnergy * 0.0008f
                        val rms = sqrt(envRms.coerceAtLeast(1e-6f))
                        val targetGain = if (rms > 0.012f) (0.26f / rms).coerceIn(0.80f, 2.05f) else 1.0f
                        val coeff = if (targetGain < currentGain) 0.012f else 0.0008f
                        currentGain += (targetGain - currentGain) * coeff
                        l = softLimit(l * currentGain)
                        r = softLimit(r * currentGain)
                    } else if (loudnessRampingOut) {
                        currentGain = stepRamp(currentGain, 1.0f)
                        l = softLimit(l * currentGain)
                        r = softLimit(r * currentGain)
                    } else {
                        l = softLimit(l)
                        r = softLimit(r)
                    }

                    out.putFloat(l)
                    out.putFloat(r)
                    for (c in 2 until channelCount) out.putFloat(inputBuffer.float)
                } else {
                    var m = inputBuffer.float
                    if (applyLoudness) {
                        envRms = envRms * 0.9992f + (m * m) * 0.0008f
                        val rms = sqrt(envRms.coerceAtLeast(1e-6f))
                        val targetGain = if (rms > 0.012f) (0.26f / rms).coerceIn(0.80f, 2.05f) else 1.0f
                        val coeff = if (targetGain < currentGain) 0.012f else 0.0008f
                        currentGain += (targetGain - currentGain) * coeff
                        m = softLimit(m * currentGain)
                    } else if (loudnessRampingOut) {
                        currentGain = stepRamp(currentGain, 1.0f)
                        m = softLimit(m * currentGain)
                    }
                    out.putFloat(m)
                }
            }
        }

        currentWidth = curW
        currentLeftBalGain = curLBal
        currentRightBalGain = curRBal
        if (!envRms.isFinite()) envRms = 0.22f
        if (!currentGain.isFinite()) currentGain = 1.0f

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

    private var spatialSaveJob: Job? = null
    private var lofiSaveJob: Job? = null
    private var reverbSaveJob: Job? = null
    private var stereoSaveJob: Job? = null
    private var preampSaveJob: Job? = null
    private var graphicBandSaveJob: Job? = null
    private var parametricSaveJob: Job? = null

    val spatialProcessor = Spatial3DAudioProcessor()
    val lofiProcessor = LofiAudioProcessor()
    val reverbProcessor = LiveReverbAudioProcessor()
    val stereoFieldProcessor = StereoFieldAudioProcessor()
    val proEqProcessor = ProEqualizerAudioProcessor()
    val visualizerProcessor = VisualizerAudioProcessor()

    fun allAudioProcessors(): Array<AudioProcessor> = arrayOf(
        proEqProcessor,
        lofiProcessor,
        reverbProcessor,
        spatialProcessor,
        stereoFieldProcessor,
        visualizerProcessor
    )

    var onPlaybackSpeedChangeRequested: ((speed: Float, pitch: Float) -> Unit)? = null

    // 1. 3D Spatial Audio
    val isSpatial3DEnabled = mutableStateOf(false)
    val spatialSpeed = mutableFloatStateOf(0.14f)
    val spatialDepth = mutableFloatStateOf(0.72f)
    val spatialPattern = mutableStateOf(SpatialPattern.ORBIT_360)

    // 2. Lo-Fi Slowed & Warm (also powers Nightcore speed/pitch)
    val isLofiEnabled = mutableStateOf(false)
    val lofiSpeed = mutableFloatStateOf(0.83f)
    val lofiPitch = mutableFloatStateOf(0.88f)
    val isLofiPitchLinked = mutableStateOf(true)
    val lofiWarmthHz = mutableFloatStateOf(4800f)
    val isVinylCrackleEnabled = mutableStateOf(false)

    // 3. Live Reverb
    val isReverbEnabled = mutableStateOf(false)
    val reverbPreset = mutableStateOf(StudioReverbPreset.ROOM)
    val reverbWetMix = mutableFloatStateOf(0.28f)

    // 4. Stereo Field & Smart Loudness
    val isStereoFieldEnabled = mutableStateOf(false)
    val stereoWidth = mutableFloatStateOf(1.0f)
    val stereoBalance = mutableFloatStateOf(0.0f)
    val isSmartLoudnessEnabled = mutableStateOf(false)

    // 5. Quick Vibe Preset Selection
    val activeVibePreset = mutableStateOf<AudioVibePreset?>(null)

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

    fun activeCustomEffectCount(): Int {
        var count = 0
        if (isSpatial3DEnabled.value) count++
        if (isLofiEnabled.value) count++
        if (isReverbEnabled.value) count++
        if (isStereoFieldEnabled.value) count++
        if (isSmartLoudnessEnabled.value) count++
        return count
    }

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p

        isSpatial3DEnabled.value = p.getBoolean("spatial_enabled", false)
        spatialSpeed.floatValue = p.getFloat("spatial_speed", 0.14f).coerceIn(0.05f, 0.50f)
        spatialDepth.floatValue = p.getFloat("spatial_depth", 0.72f).coerceIn(0.10f, 1.0f)
        spatialPattern.value = try {
            SpatialPattern.valueOf(p.getString("spatial_pattern", SpatialPattern.ORBIT_360.name) ?: SpatialPattern.ORBIT_360.name)
        } catch (_: Exception) {
            SpatialPattern.ORBIT_360
        }
        spatialProcessor.enabled = isSpatial3DEnabled.value
        spatialProcessor.speedHz = spatialSpeed.floatValue
        spatialProcessor.depth = spatialDepth.floatValue
        spatialProcessor.pattern = spatialPattern.value

        isLofiEnabled.value = p.getBoolean("lofi_enabled", false)
        lofiSpeed.floatValue = p.getFloat("lofi_speed", 0.83f).coerceIn(0.70f, 1.30f)
        lofiPitch.floatValue = p.getFloat("lofi_pitch", 0.88f).coerceIn(0.75f, 1.25f)
        isLofiPitchLinked.value = p.getBoolean("lofi_pitch_linked", true)
        lofiWarmthHz.floatValue = p.getFloat("lofi_warmth_hz", 4800f).coerceIn(2000f, 12000f)
        isVinylCrackleEnabled.value = p.getBoolean("lofi_vinyl_crackle", false)
        lofiProcessor.enabled = isLofiEnabled.value
        lofiProcessor.cutoffHz = lofiWarmthHz.floatValue
        lofiProcessor.vinylCrackleEnabled = isVinylCrackleEnabled.value

        isReverbEnabled.value = p.getBoolean("reverb_enabled", false)
        reverbPreset.value = try {
            val saved = StudioReverbPreset.valueOf(p.getString("reverb_preset", StudioReverbPreset.ROOM.name) ?: StudioReverbPreset.ROOM.name)
            if (saved == StudioReverbPreset.NONE) StudioReverbPreset.ROOM else saved
        } catch (_: Exception) {
            StudioReverbPreset.ROOM
        }
        reverbWetMix.floatValue = p.getFloat("reverb_wet", 0.28f).coerceIn(0.05f, 0.75f)
        reverbProcessor.preset = if (isReverbEnabled.value) reverbPreset.value else StudioReverbPreset.NONE
        reverbProcessor.wetMix = reverbWetMix.floatValue

        isStereoFieldEnabled.value = p.getBoolean("stereo_field_enabled", false)
        stereoWidth.floatValue = p.getFloat("stereo_width", 1.0f).coerceIn(0f, 1.6f)
        stereoBalance.floatValue = p.getFloat("stereo_balance", 0f).coerceIn(-1f, 1f)
        isSmartLoudnessEnabled.value = p.getBoolean("smart_loudness_enabled", false)
        stereoFieldProcessor.stereoFieldEnabled = isStereoFieldEnabled.value
        stereoFieldProcessor.stereoWidth = stereoWidth.floatValue
        stereoFieldProcessor.balance = stereoBalance.floatValue
        stereoFieldProcessor.smartLoudnessEnabled = isSmartLoudnessEnabled.value

        activeVibePreset.value = try {
            p.getString("active_vibe_preset", null)?.let { AudioVibePreset.valueOf(it) }
        } catch (_: Exception) {
            null
        }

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

    private fun clearCustomVibeTag() {
        if (activeVibePreset.value != null) {
            activeVibePreset.value = null
            ioScope.launch { prefs?.edit()?.remove("active_vibe_preset")?.apply() }
        }
    }

    fun applyVibePreset(preset: AudioVibePreset) {
        activeVibePreset.value = preset
        when (preset) {
            AudioVibePreset.OFF -> {
                resetAllCustomEffects(keepOffSelected = true)
                return
            }
            AudioVibePreset.CONCERT_8D -> {
                isSpatial3DEnabled.value = true
                spatialSpeed.floatValue = 0.14f
                spatialDepth.floatValue = 0.78f
                spatialPattern.value = SpatialPattern.ORBIT_360
                isLofiEnabled.value = false
                isReverbEnabled.value = true
                reverbPreset.value = StudioReverbPreset.HALL
                reverbWetMix.floatValue = 0.26f
                isStereoFieldEnabled.value = true
                stereoWidth.floatValue = 1.25f
                stereoBalance.floatValue = 0f
                isSmartLoudnessEnabled.value = false
            }
            AudioVibePreset.MIDNIGHT_LOFI -> {
                isSpatial3DEnabled.value = false
                isLofiEnabled.value = true
                lofiSpeed.floatValue = 0.83f
                lofiPitch.floatValue = 0.88f
                isLofiPitchLinked.value = true
                lofiWarmthHz.floatValue = 4200f
                isVinylCrackleEnabled.value = true
                isReverbEnabled.value = true
                reverbPreset.value = StudioReverbPreset.LOFI_DREAM
                reverbWetMix.floatValue = 0.32f
                isStereoFieldEnabled.value = false
                isSmartLoudnessEnabled.value = false
            }
            AudioVibePreset.NIGHTCORE -> {
                isSpatial3DEnabled.value = false
                isLofiEnabled.value = true
                lofiSpeed.floatValue = 1.22f
                lofiPitch.floatValue = 1.16f
                isLofiPitchLinked.value = true
                lofiWarmthHz.floatValue = 12000f
                isVinylCrackleEnabled.value = false
                isReverbEnabled.value = false
                isStereoFieldEnabled.value = true
                stereoWidth.floatValue = 1.15f
                stereoBalance.floatValue = 0f
                isSmartLoudnessEnabled.value = false
            }
            AudioVibePreset.WIDE_STUDIO -> {
                isSpatial3DEnabled.value = false
                isLofiEnabled.value = false
                isReverbEnabled.value = true
                reverbPreset.value = StudioReverbPreset.ROOM
                reverbWetMix.floatValue = 0.16f
                isStereoFieldEnabled.value = true
                stereoWidth.floatValue = 1.45f
                stereoBalance.floatValue = 0f
                isSmartLoudnessEnabled.value = true
            }
        }
        syncAllCustomProcessorsAndPersist(preset)
    }

    fun resetAllCustomEffects(keepOffSelected: Boolean = false) {
        activeVibePreset.value = if (keepOffSelected) AudioVibePreset.OFF else null
        isSpatial3DEnabled.value = false
        spatialSpeed.floatValue = 0.14f
        spatialDepth.floatValue = 0.72f
        spatialPattern.value = SpatialPattern.ORBIT_360

        isLofiEnabled.value = false
        lofiSpeed.floatValue = 0.83f
        lofiPitch.floatValue = 0.88f
        isLofiPitchLinked.value = true
        lofiWarmthHz.floatValue = 4800f
        isVinylCrackleEnabled.value = false

        isReverbEnabled.value = false
        reverbPreset.value = StudioReverbPreset.ROOM
        reverbWetMix.floatValue = 0.28f

        isStereoFieldEnabled.value = false
        stereoWidth.floatValue = 1.0f
        stereoBalance.floatValue = 0.0f
        isSmartLoudnessEnabled.value = false

        syncAllCustomProcessorsAndPersist(activeVibePreset.value)
    }

    private fun syncAllCustomProcessorsAndPersist(presetTag: AudioVibePreset?) {
        spatialProcessor.enabled = isSpatial3DEnabled.value
        spatialProcessor.speedHz = spatialSpeed.floatValue
        spatialProcessor.depth = spatialDepth.floatValue
        spatialProcessor.pattern = spatialPattern.value

        lofiProcessor.enabled = isLofiEnabled.value
        lofiProcessor.cutoffHz = lofiWarmthHz.floatValue
        lofiProcessor.vinylCrackleEnabled = isVinylCrackleEnabled.value

        reverbProcessor.preset = if (isReverbEnabled.value) reverbPreset.value else StudioReverbPreset.NONE
        reverbProcessor.wetMix = reverbWetMix.floatValue

        stereoFieldProcessor.stereoFieldEnabled = isStereoFieldEnabled.value
        stereoFieldProcessor.stereoWidth = stereoWidth.floatValue
        stereoFieldProcessor.balance = stereoBalance.floatValue
        stereoFieldProcessor.smartLoudnessEnabled = isSmartLoudnessEnabled.value

        if (isLofiEnabled.value) {
            onPlaybackSpeedChangeRequested?.invoke(lofiSpeed.floatValue, lofiPitch.floatValue)
        } else {
            onPlaybackSpeedChangeRequested?.invoke(1.0f, 1.0f)
        }

        val spEn = isSpatial3DEnabled.value
        val spSpd = spatialSpeed.floatValue
        val spDep = spatialDepth.floatValue
        val spPat = spatialPattern.value.name
        val lfEn = isLofiEnabled.value
        val lfSpd = lofiSpeed.floatValue
        val lfPit = lofiPitch.floatValue
        val lfLnk = isLofiPitchLinked.value
        val lfCut = lofiWarmthHz.floatValue
        val lfCrk = isVinylCrackleEnabled.value
        val rvEn = isReverbEnabled.value
        val rvPre = reverbPreset.value.name
        val rvWet = reverbWetMix.floatValue
        val stEn = isStereoFieldEnabled.value
        val stWid = stereoWidth.floatValue
        val stBal = stereoBalance.floatValue
        val smEn = isSmartLoudnessEnabled.value

        ioScope.launch {
            prefs?.edit()
                ?.putBoolean("spatial_enabled", spEn)
                ?.putFloat("spatial_speed", spSpd)
                ?.putFloat("spatial_depth", spDep)
                ?.putString("spatial_pattern", spPat)
                ?.putBoolean("lofi_enabled", lfEn)
                ?.putFloat("lofi_speed", lfSpd)
                ?.putFloat("lofi_pitch", lfPit)
                ?.putBoolean("lofi_pitch_linked", lfLnk)
                ?.putFloat("lofi_warmth_hz", lfCut)
                ?.putBoolean("lofi_vinyl_crackle", lfCrk)
                ?.putBoolean("reverb_enabled", rvEn)
                ?.putString("reverb_preset", rvPre)
                ?.putFloat("reverb_wet", rvWet)
                ?.putBoolean("stereo_field_enabled", stEn)
                ?.putFloat("stereo_width", stWid)
                ?.putFloat("stereo_balance", stBal)
                ?.putBoolean("smart_loudness_enabled", smEn)
                ?.apply {
                    if (presetTag != null) putString("active_vibe_preset", presetTag.name)
                    else remove("active_vibe_preset")
                }
                ?.apply()
        }
    }

    // --- 3D Spatial Setters ---

    fun setSpatial3D(enabled: Boolean) {
        clearCustomVibeTag()
        isSpatial3DEnabled.value = enabled
        spatialProcessor.enabled = enabled
        ioScope.launch { prefs?.edit()?.putBoolean("spatial_enabled", enabled)?.apply() }
    }

    fun setSpatialSpeed(speedHz: Float) {
        clearCustomVibeTag()
        val clamped = speedHz.coerceIn(0.05f, 0.50f)
        spatialSpeed.floatValue = clamped
        spatialProcessor.speedHz = clamped
        saveSpatialDebounced()
    }

    fun setSpatialDepth(depth: Float) {
        clearCustomVibeTag()
        val clamped = depth.coerceIn(0.10f, 1.0f)
        spatialDepth.floatValue = clamped
        spatialProcessor.depth = clamped
        saveSpatialDebounced()
    }

    fun setSpatialPattern(pattern: SpatialPattern) {
        clearCustomVibeTag()
        spatialPattern.value = pattern
        spatialProcessor.pattern = pattern
        ioScope.launch { prefs?.edit()?.putString("spatial_pattern", pattern.name)?.apply() }
    }

    private fun saveSpatialDebounced() {
        val spd = spatialSpeed.floatValue
        val dep = spatialDepth.floatValue
        spatialSaveJob?.cancel()
        spatialSaveJob = ioScope.launch {
            delay(180L)
            prefs?.edit()
                ?.putFloat("spatial_speed", spd)
                ?.putFloat("spatial_depth", dep)
                ?.apply()
        }
    }

    // --- Lo-Fi & Speed/Pitch Setters ---

    fun setLofiEnabled(enabled: Boolean) {
        clearCustomVibeTag()
        isLofiEnabled.value = enabled
        lofiProcessor.enabled = enabled
        ioScope.launch { prefs?.edit()?.putBoolean("lofi_enabled", enabled)?.apply() }
        if (enabled) {
            onPlaybackSpeedChangeRequested?.invoke(lofiSpeed.floatValue, lofiPitch.floatValue)
        } else {
            onPlaybackSpeedChangeRequested?.invoke(1.0f, 1.0f)
        }
    }

    fun setLofiSpeed(speed: Float) {
        clearCustomVibeTag()
        val clamped = speed.coerceIn(0.70f, 1.30f)
        val delta = clamped - lofiSpeed.floatValue
        lofiSpeed.floatValue = clamped
        if (isLofiPitchLinked.value) {
            lofiPitch.floatValue = (lofiPitch.floatValue + delta * 0.85f).coerceIn(0.75f, 1.25f)
        }
        if (isLofiEnabled.value) {
            onPlaybackSpeedChangeRequested?.invoke(lofiSpeed.floatValue, lofiPitch.floatValue)
        }
        saveLofiDebounced()
    }

    fun setLofiPitch(pitch: Float) {
        clearCustomVibeTag()
        val clamped = pitch.coerceIn(0.75f, 1.25f)
        val delta = clamped - lofiPitch.floatValue
        lofiPitch.floatValue = clamped
        if (isLofiPitchLinked.value) {
            lofiSpeed.floatValue = (lofiSpeed.floatValue + delta * 0.85f).coerceIn(0.70f, 1.30f)
        }
        if (isLofiEnabled.value) {
            onPlaybackSpeedChangeRequested?.invoke(lofiSpeed.floatValue, lofiPitch.floatValue)
        }
        saveLofiDebounced()
    }

    fun setLofiPitchLinked(linked: Boolean) {
        isLofiPitchLinked.value = linked
        ioScope.launch { prefs?.edit()?.putBoolean("lofi_pitch_linked", linked)?.apply() }
    }

    fun setLofiWarmthHz(hz: Float) {
        clearCustomVibeTag()
        val clamped = hz.coerceIn(2000f, 12000f)
        lofiWarmthHz.floatValue = clamped
        lofiProcessor.cutoffHz = clamped
        saveLofiDebounced()
    }

    fun setVinylCrackle(enabled: Boolean) {
        clearCustomVibeTag()
        isVinylCrackleEnabled.value = enabled
        lofiProcessor.vinylCrackleEnabled = enabled
        ioScope.launch { prefs?.edit()?.putBoolean("lofi_vinyl_crackle", enabled)?.apply() }
    }

    private fun saveLofiDebounced() {
        val spd = lofiSpeed.floatValue
        val pit = lofiPitch.floatValue
        val cut = lofiWarmthHz.floatValue
        lofiSaveJob?.cancel()
        lofiSaveJob = ioScope.launch {
            delay(180L)
            prefs?.edit()
                ?.putFloat("lofi_speed", spd)
                ?.putFloat("lofi_pitch", pit)
                ?.putFloat("lofi_warmth_hz", cut)
                ?.apply()
        }
    }

    // --- Live Reverb Setters ---

    fun setReverbEnabled(enabled: Boolean) {
        clearCustomVibeTag()
        isReverbEnabled.value = enabled
        reverbProcessor.preset = if (enabled) reverbPreset.value else StudioReverbPreset.NONE
        ioScope.launch { prefs?.edit()?.putBoolean("reverb_enabled", enabled)?.apply() }
    }

    fun setReverbPreset(preset: StudioReverbPreset) {
        if (preset == StudioReverbPreset.NONE) {
            setReverbEnabled(false)
            return
        }
        clearCustomVibeTag()
        reverbPreset.value = preset
        reverbWetMix.floatValue = preset.defaultWet.coerceIn(0.05f, 0.75f)
        if (isReverbEnabled.value) {
            reverbProcessor.preset = preset
            reverbProcessor.wetMix = reverbWetMix.floatValue
        }
        val wet = reverbWetMix.floatValue
        ioScope.launch {
            prefs?.edit()
                ?.putString("reverb_preset", preset.name)
                ?.putFloat("reverb_wet", wet)
                ?.apply()
        }
    }

    fun setReverbWetMix(wet: Float) {
        clearCustomVibeTag()
        val clamped = wet.coerceIn(0.05f, 0.75f)
        reverbWetMix.floatValue = clamped
        reverbProcessor.wetMix = clamped
        reverbSaveJob?.cancel()
        reverbSaveJob = ioScope.launch {
            delay(180L)
            prefs?.edit()?.putFloat("reverb_wet", clamped)?.apply()
        }
    }

    // --- Stereo Field & Smart Loudness Setters ---

    fun setStereoFieldEnabled(enabled: Boolean) {
        clearCustomVibeTag()
        isStereoFieldEnabled.value = enabled
        stereoFieldProcessor.stereoFieldEnabled = enabled
        ioScope.launch { prefs?.edit()?.putBoolean("stereo_field_enabled", enabled)?.apply() }
    }

    fun setStereoWidth(width: Float) {
        clearCustomVibeTag()
        val clamped = width.coerceIn(0f, 1.6f)
        stereoWidth.floatValue = clamped
        stereoFieldProcessor.stereoWidth = clamped
        saveStereoDebounced()
    }

    fun setStereoBalance(balance: Float) {
        clearCustomVibeTag()
        val clamped = if (abs(balance) < 0.05f) 0f else balance.coerceIn(-1f, 1f)
        stereoBalance.floatValue = clamped
        stereoFieldProcessor.balance = clamped
        saveStereoDebounced()
    }

    fun setSmartLoudness(enabled: Boolean) {
        clearCustomVibeTag()
        isSmartLoudnessEnabled.value = enabled
        stereoFieldProcessor.smartLoudnessEnabled = enabled
        ioScope.launch { prefs?.edit()?.putBoolean("smart_loudness_enabled", enabled)?.apply() }
    }

    private fun saveStereoDebounced() {
        val wid = stereoWidth.floatValue
        val bal = stereoBalance.floatValue
        stereoSaveJob?.cancel()
        stereoSaveJob = ioScope.launch {
            delay(180L)
            prefs?.edit()
                ?.putFloat("stereo_width", wid)
                ?.putFloat("stereo_balance", bal)
                ?.apply()
        }
    }

    // --- Pro EQ Setters ---

    fun setProEqActive(active: Boolean, masterEqEnabled: Boolean) {
        isProEqModeActive = active
        proEqProcessor.enabled = active && masterEqEnabled
        proEqCurveVersion++
        ioScope.launch { prefs?.edit()?.putBoolean("pro_eq_active", active)?.apply() }
    }

    fun syncMasterEqEnabled(masterEqEnabled: Boolean) {
        proEqProcessor.enabled = isProEqModeActive && masterEqEnabled
        proEqCurveVersion++
    }

    fun updateProEqSubMode(newMode: ProEqMode) {
        proEqSubMode = newMode
        proEqProcessor.mode = newMode
        proEqCurveVersion++
        ioScope.launch { prefs?.edit()?.putString("pro_eq_submode", newMode.name)?.apply() }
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
        ioScope.launch { prefs?.edit()?.putBoolean("pro_eq_limiter", enabled)?.apply() }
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

    // --- Full JSON Export / Import (Used by Melovish Backup & Restore) ---

    fun exportToJson(): JSONObject {
        val g10Arr = JSONArray()
        for (i in 0 until minOf(10, graphic10GainsDb.size)) {
            g10Arr.put(graphic10GainsDb[i].toDouble())
        }
        val paraArr = JSONArray()
        parametricBands.forEach { b ->
            paraArr.put(
                JSONObject().apply {
                    put("type", b.type.name)
                    put("freq", b.freqHz.toDouble())
                    put("gain", b.gainDb.toDouble())
                    put("q", b.q.toDouble())
                    put("enabled", b.enabled)
                }
            )
        }
        return JSONObject().apply {
            put("spatial_enabled", isSpatial3DEnabled.value)
            put("spatial_speed", spatialSpeed.floatValue.toDouble())
            put("spatial_depth", spatialDepth.floatValue.toDouble())
            put("spatial_pattern", spatialPattern.value.name)
            put("lofi_enabled", isLofiEnabled.value)
            put("lofi_speed", lofiSpeed.floatValue.toDouble())
            put("lofi_pitch", lofiPitch.floatValue.toDouble())
            put("lofi_pitch_linked", isLofiPitchLinked.value)
            put("lofi_warmth_hz", lofiWarmthHz.floatValue.toDouble())
            put("lofi_vinyl_crackle", isVinylCrackleEnabled.value)
            put("reverb_enabled", isReverbEnabled.value)
            put("reverb_preset", reverbPreset.value.name)
            put("reverb_wet", reverbWetMix.floatValue.toDouble())
            put("stereo_field_enabled", isStereoFieldEnabled.value)
            put("stereo_width", stereoWidth.floatValue.toDouble())
            put("stereo_balance", stereoBalance.floatValue.toDouble())
            put("smart_loudness_enabled", isSmartLoudnessEnabled.value)
            activeVibePreset.value?.let { put("active_vibe_preset", it.name) }
            put("pro_eq_active", isProEqModeActive)
            put("pro_eq_submode", proEqSubMode.name)
            put("pro_eq_preamp", proEqPreampDb.toDouble())
            put("pro_eq_limiter", isProLimiterEnabled)
            put("pro_eq_preset", selectedProPreset)
            put("pro_g10", g10Arr)
            put("pro_parametric_bands", paraArr)
        }
    }

    fun importFromJson(obj: JSONObject, masterEqEnabled: Boolean) {
        isSpatial3DEnabled.value = obj.optBoolean("spatial_enabled", false)
        spatialSpeed.floatValue = obj.optDouble("spatial_speed", 0.14).toFloat().coerceIn(0.05f, 0.50f)
        spatialDepth.floatValue = obj.optDouble("spatial_depth", 0.72).toFloat().coerceIn(0.10f, 1.0f)
        spatialPattern.value = try {
            SpatialPattern.valueOf(obj.optString("spatial_pattern", SpatialPattern.ORBIT_360.name))
        } catch (_: Exception) {
            SpatialPattern.ORBIT_360
        }

        isLofiEnabled.value = obj.optBoolean("lofi_enabled", false)
        lofiSpeed.floatValue = obj.optDouble("lofi_speed", 0.83).toFloat().coerceIn(0.70f, 1.30f)
        lofiPitch.floatValue = obj.optDouble("lofi_pitch", 0.88).toFloat().coerceIn(0.75f, 1.25f)
        isLofiPitchLinked.value = obj.optBoolean("lofi_pitch_linked", true)
        lofiWarmthHz.floatValue = obj.optDouble("lofi_warmth_hz", 4800.0).toFloat().coerceIn(2000f, 12000f)
        isVinylCrackleEnabled.value = obj.optBoolean("lofi_vinyl_crackle", false)

        isReverbEnabled.value = obj.optBoolean("reverb_enabled", false)
        reverbPreset.value = try {
            val p = StudioReverbPreset.valueOf(obj.optString("reverb_preset", StudioReverbPreset.ROOM.name))
            if (p == StudioReverbPreset.NONE) StudioReverbPreset.ROOM else p
        } catch (_: Exception) {
            StudioReverbPreset.ROOM
        }
        reverbWetMix.floatValue = obj.optDouble("reverb_wet", 0.28).toFloat().coerceIn(0.05f, 0.75f)

        isStereoFieldEnabled.value = obj.optBoolean("stereo_field_enabled", false)
        stereoWidth.floatValue = obj.optDouble("stereo_width", 1.0).toFloat().coerceIn(0f, 1.6f)
        stereoBalance.floatValue = obj.optDouble("stereo_balance", 0.0).toFloat().coerceIn(-1f, 1f)
        isSmartLoudnessEnabled.value = obj.optBoolean("smart_loudness_enabled", false)

        val vibeStr = obj.optString("active_vibe_preset", "")
        activeVibePreset.value = try {
            if (vibeStr.isNotBlank()) AudioVibePreset.valueOf(vibeStr) else null
        } catch (_: Exception) {
            null
        }

        syncAllCustomProcessorsAndPersist(activeVibePreset.value)

        isProEqModeActive = obj.optBoolean("pro_eq_active", false)
        proEqSubMode = try {
            ProEqMode.valueOf(obj.optString("pro_eq_submode", ProEqMode.GRAPHIC_10.name))
        } catch (_: Exception) {
            ProEqMode.GRAPHIC_10
        }
        proEqPreampDb = obj.optDouble("pro_eq_preamp", 0.0).toFloat().coerceIn(-12f, 12f)
        isProLimiterEnabled = obj.optBoolean("pro_eq_limiter", true)
        selectedProPreset = obj.optString("pro_eq_preset", "Flat")

        val g10Arr = obj.optJSONArray("pro_g10")
        if (g10Arr != null) {
            for (i in 0 until minOf(10, g10Arr.length())) {
                val g = g10Arr.optDouble(i, 0.0).toFloat().coerceIn(-15f, 15f)
                graphic10GainsDb[i] = g
                proEqProcessor.updateGraphicBand(i, g)
            }
        }

        val paraArr = obj.optJSONArray("pro_parametric_bands")
        if (paraArr != null) {
            for (i in 0 until minOf(5, paraArr.length())) {
                val bObj = paraArr.optJSONObject(i) ?: continue
                val band = ParametricBand(
                    id = i,
                    type = try { BiquadFilterType.valueOf(bObj.optString("type", BiquadFilterType.PEAKING.name)) } catch (_: Exception) { BiquadFilterType.PEAKING },
                    freqHz = bObj.optDouble("freq", 1000.0).toFloat().coerceIn(20f, 20000f),
                    gainDb = bObj.optDouble("gain", 0.0).toFloat().coerceIn(-15f, 15f),
                    q = bObj.optDouble("q", 1.2).toFloat().coerceIn(0.3f, 10f),
                    enabled = bObj.optBoolean("enabled", true)
                )
                parametricBands[i] = band
                proEqProcessor.updateParametricBand(band)
            }
        }

        proEqProcessor.mode = proEqSubMode
        proEqProcessor.updatePreampDb(proEqPreampDb)
        proEqProcessor.limiterEnabled = isProLimiterEnabled
        proEqProcessor.enabled = isProEqModeActive && masterEqEnabled
        proEqProcessor.rebuildAllFilters()
        proEqCurveVersion++

        val gSnapshot = graphic10GainsDb.toList()
        val pSnapshot = parametricBands.toList()
        ioScope.launch {
            val editor = prefs?.edit()
                ?.putBoolean("pro_eq_active", isProEqModeActive)
                ?.putString("pro_eq_submode", proEqSubMode.name)
                ?.putFloat("pro_eq_preamp", proEqPreampDb)
                ?.putBoolean("pro_eq_limiter", isProLimiterEnabled)
                ?.putString("pro_eq_preset", selectedProPreset)
            for (i in 0 until minOf(10, gSnapshot.size)) {
                editor?.putFloat("pro_g10_$i", gSnapshot[i])
            }
            editor?.apply()
        }
        saveParametricBandsDebounced(pSnapshot, immediate = true)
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

private fun formatTwoDecimalX(value: Float): String {
    val hundredths = (value.coerceAtLeast(0f) * 100f).roundToInt()
    val whole = hundredths / 100
    val frac = hundredths % 100
    return buildString(6) {
        append(whole)
        append('.')
        if (frac < 10) append('0')
        append(frac)
        append('x')
    }
}

private fun formatOneDecimalKhz(hz: Float): String {
    val tenths = (hz.coerceAtLeast(0f) / 100f).roundToInt()
    val whole = tenths / 10
    val frac = tenths % 10
    return "$whole.${frac} kHz"
}

// =========================================================================
// 📌 CUSTOM AUDIO EFFECTS SETTINGS CARD (Scoped Leaf Blocks for 120Hz/165Hz+)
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
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF0F172A).copy(alpha = 0.08f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(EffectsCardShape22)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, EffectsCardShape22)
            .padding(18.dp)
    ) {
        AudioEffectsHeaderRow(
            manager = manager,
            isDark = isDark,
            textColor = textColor,
            accent = accent
        )

        Spacer(modifier = Modifier.height(14.dp))

        AudioVibePresetsStrip(
            manager = manager,
            textColor = textColor,
            accent = accent,
            accentBorderBrush = accentBorderBrush,
            glassBorderBrush = glassBorderBrush
        )

        Spacer(modifier = Modifier.height(16.dp))

        LiveReverbEffectBlock(
            manager = manager,
            isDark = isDark,
            textColor = textColor,
            accent = accent,
            accentBorderBrush = accentBorderBrush,
            glassBorderBrush = glassBorderBrush
        )

        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(1.dp).background(dividerColor))

        Spatial3DEffectBlock(
            manager = manager,
            isDark = isDark,
            textColor = textColor,
            accent = accent,
            accentBorderBrush = accentBorderBrush,
            glassBorderBrush = glassBorderBrush
        )

        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(1.dp).background(dividerColor))

        LofiEffectBlock(
            manager = manager,
            isDark = isDark,
            textColor = textColor,
            accent = accent,
            accentBorderBrush = accentBorderBrush,
            glassBorderBrush = glassBorderBrush
        )

        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(1.dp).background(dividerColor))

        StereoFieldEffectBlock(
            manager = manager,
            isDark = isDark,
            textColor = textColor,
            accent = accent
        )

        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(1.dp).background(dividerColor))

        SmartLoudnessEffectBlock(
            manager = manager,
            textColor = textColor,
            accent = accent
        )
    }
}

@UnstableApi
@Composable
private fun AudioEffectsHeaderRow(
    manager: MusicManager,
    isDark: Boolean,
    textColor: Color,
    accent: Color
) {
    val activeCount = AudioEffectsManager.activeCustomEffectCount()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Custom Audio Effects", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("By real Melovish DSP engine", color = Color(0xFF64748B), fontSize = 12.sp)
        }
        if (activeCount > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(EffectsPillShape10)
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$activeCount Active",
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(EffectsPillShape10)
                        .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color(0x120F172A))
                        .clickable {
                            manager.triggerHapticFeedback(true)
                            AudioEffectsManager.resetAllCustomEffects()
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Reset",
                        color = textColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun AudioVibePresetsStrip(
    manager: MusicManager,
    textColor: Color,
    accent: Color,
    accentBorderBrush: Brush,
    glassBorderBrush: Brush
) {
    val vibePresets = remember { AudioVibePreset.values().toList() }
    val activeCount = AudioEffectsManager.activeCustomEffectCount()
    val selectedVibe = AudioEffectsManager.activeVibePreset.value

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(vibePresets, key = { it.name }) { preset ->
            val isSelected = if (preset == AudioVibePreset.OFF) {
                activeCount == 0
            } else {
                selectedVibe == preset
            }
            Box(
                modifier = Modifier
                    .clip(EffectsChipShape12)
                    .background(if (isSelected) accent else Color.Transparent)
                    .border(
                        width = 1.1.dp,
                        brush = if (isSelected) accentBorderBrush else glassBorderBrush,
                        shape = EffectsChipShape12
                    )
                    .clickable {
                        manager.triggerHapticFeedback(false)
                        AudioEffectsManager.applyVibePreset(preset)
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = preset.label,
                    color = if (isSelected) Color.White else textColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@UnstableApi
@Composable
private fun LiveReverbEffectBlock(
    manager: MusicManager,
    isDark: Boolean,
    textColor: Color,
    accent: Color,
    accentBorderBrush: Brush,
    glassBorderBrush: Brush
) {
    val reverbPresets = remember {
        listOf(
            StudioReverbPreset.ROOM,
            StudioReverbPreset.HALL,
            StudioReverbPreset.CAVE,
            StudioReverbPreset.LOFI_DREAM
        )
    }
    val enabled = AudioEffectsManager.isReverbEnabled.value

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text("🏛️", fontSize = 20.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("Live Reverb", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Real-time room, hall & dream ambience.", color = Color(0xFF64748B), fontSize = 12.sp)
            }
        }
        Switch(
            checked = enabled,
            onCheckedChange = {
                manager.triggerHapticFeedback(false)
                AudioEffectsManager.setReverbEnabled(it)
            },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
        )
    }

    AnimatedVisibility(
        visible = enabled,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        val activePreset = AudioEffectsManager.reverbPreset.value
        val wetVal = AudioEffectsManager.reverbWetMix.floatValue

        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(reverbPresets, key = { it.name }) { preset ->
                    val isSel = activePreset == preset
                    Box(
                        modifier = Modifier
                            .clip(EffectsPillShape10)
                            .background(if (isSel) accent.copy(alpha = 0.18f) else Color.Transparent)
                            .border(1.dp, if (isSel) accentBorderBrush else glassBorderBrush, EffectsPillShape10)
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                AudioEffectsManager.setReverbPreset(preset)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = preset.label,
                            color = if (isSel) accent else textColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Wet Mix", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text(
                        "${(wetVal * 100f).roundToInt()}%",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                MelovishPillSlider(
                    value = wetVal,
                    valueRange = 0.05f..0.75f,
                    onValueChange = { AudioEffectsManager.setReverbWetMix(it) },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 8
                )
            }
        }
    }
}

@UnstableApi
@Composable
private fun Spatial3DEffectBlock(
    manager: MusicManager,
    isDark: Boolean,
    textColor: Color,
    accent: Color,
    accentBorderBrush: Brush,
    glassBorderBrush: Brush
) {
    val spatialPatterns = remember { SpatialPattern.values().toList() }
    val enabled = AudioEffectsManager.isSpatial3DEnabled.value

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
            checked = enabled,
            onCheckedChange = {
                manager.triggerHapticFeedback(false)
                AudioEffectsManager.setSpatial3D(it)
            },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
        )
    }

    AnimatedVisibility(
        visible = enabled,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        val activePat = AudioEffectsManager.spatialPattern.value
        val speedVal = AudioEffectsManager.spatialSpeed.floatValue
        val depthVal = AudioEffectsManager.spatialDepth.floatValue

        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                spatialPatterns.forEach { pat ->
                    val isSel = activePat == pat
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(EffectsPillShape10)
                            .background(if (isSel) accent.copy(alpha = 0.18f) else Color.Transparent)
                            .border(
                                1.dp,
                                if (isSel) accentBorderBrush else glassBorderBrush,
                                EffectsPillShape10
                            )
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                AudioEffectsManager.setSpatialPattern(pat)
                            }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = pat.label,
                            color = if (isSel) accent else textColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Rotation Speed", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text(
                        formatTwoDecimalHz(speedVal),
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                MelovishPillSlider(
                    value = speedVal,
                    valueRange = 0.05f..0.50f,
                    onValueChange = { AudioEffectsManager.setSpatialSpeed(it) },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 8
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Orbit Width / Depth", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text(
                        "${(depthVal * 100f).roundToInt()}%",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                MelovishPillSlider(
                    value = depthVal,
                    valueRange = 0.10f..1.0f,
                    onValueChange = { AudioEffectsManager.setSpatialDepth(it) },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 8
                )
            }
        }
    }
}

@UnstableApi
@Composable
private fun LofiEffectBlock(
    manager: MusicManager,
    isDark: Boolean,
    textColor: Color,
    accent: Color,
    accentBorderBrush: Brush,
    glassBorderBrush: Brush
) {
    val enabled = AudioEffectsManager.isLofiEnabled.value
    val speedVal = AudioEffectsManager.lofiSpeed.floatValue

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
                Text(
                    "${formatTwoDecimalX(speedVal)} speed, tape warmth & pitch.",
                    color = Color(0xFF64748B),
                    fontSize = 12.sp
                )
            }
        }
        Switch(
            checked = enabled,
            onCheckedChange = {
                manager.triggerHapticFeedback(false)
                AudioEffectsManager.setLofiEnabled(it)
            },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
        )
    }

    AnimatedVisibility(
        visible = enabled,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        val pitchVal = AudioEffectsManager.lofiPitch.floatValue
        val warmthVal = AudioEffectsManager.lofiWarmthHz.floatValue
        val linked = AudioEffectsManager.isLofiPitchLinked.value
        val crackle = AudioEffectsManager.isVinylCrackleEnabled.value

        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Speed", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text(
                        formatTwoDecimalX(speedVal),
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                MelovishPillSlider(
                    value = speedVal,
                    valueRange = 0.70f..1.30f,
                    onValueChange = { AudioEffectsManager.setLofiSpeed(it) },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 10
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Pitch", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text(
                        formatTwoDecimalX(pitchVal),
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                MelovishPillSlider(
                    value = pitchVal,
                    valueRange = 0.75f..1.25f,
                    onValueChange = { AudioEffectsManager.setLofiPitch(it) },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 10
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tape Warmth (Low-Pass)", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text(
                        formatOneDecimalKhz(warmthVal),
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                MelovishPillSlider(
                    value = warmthVal,
                    valueRange = 2000f..12000f,
                    onValueChange = { AudioEffectsManager.setLofiWarmthHz(it) },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 10
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(EffectsPillShape10)
                        .background(if (linked) accent.copy(alpha = 0.18f) else Color.Transparent)
                        .border(1.dp, if (linked) accentBorderBrush else glassBorderBrush, EffectsPillShape10)
                        .clickable {
                            manager.triggerHapticFeedback(false)
                            AudioEffectsManager.setLofiPitchLinked(!linked)
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (linked) "🔗 Pitch Linked" else "🔓 Pitch Free",
                        color = if (linked) accent else textColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(EffectsPillShape10)
                        .background(if (crackle) accent.copy(alpha = 0.18f) else Color.Transparent)
                        .border(1.dp, if (crackle) accentBorderBrush else glassBorderBrush, EffectsPillShape10)
                        .clickable {
                            manager.triggerHapticFeedback(false)
                            AudioEffectsManager.setVinylCrackle(!crackle)
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (crackle) "💿 Vinyl Crackle ON" else "💿 Vinyl Crackle",
                        color = if (crackle) accent else textColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun StereoFieldEffectBlock(
    manager: MusicManager,
    isDark: Boolean,
    textColor: Color,
    accent: Color
) {
    val enabled = AudioEffectsManager.isStereoFieldEnabled.value

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text("🎧", fontSize = 20.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("Stereo Field & Balance", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Mid-side stereo width & L/R earbud balance.", color = Color(0xFF64748B), fontSize = 12.sp)
            }
        }
        Switch(
            checked = enabled,
            onCheckedChange = {
                manager.triggerHapticFeedback(false)
                AudioEffectsManager.setStereoFieldEnabled(it)
            },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
        )
    }

    AnimatedVisibility(
        visible = enabled,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        val widthVal = AudioEffectsManager.stereoWidth.floatValue
        val widthPct = (widthVal * 100f).roundToInt()
        val bal = AudioEffectsManager.stereoBalance.floatValue
        val balLabel = when {
            abs(bal) < 0.05f -> "Center"
            bal < 0f -> "Left ${(abs(bal) * 100f).roundToInt()}%"
            else -> "Right ${(bal * 100f).roundToInt()}%"
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Stereo Width", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text(
                        text = when {
                            widthPct <= 5 -> "Mono (0%)"
                            widthPct in 95..105 -> "Normal (100%)"
                            else -> "$widthPct%"
                        },
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                MelovishPillSlider(
                    value = widthVal,
                    valueRange = 0f..1.6f,
                    onValueChange = { AudioEffectsManager.setStereoWidth(it) },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 8
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("L / R Balance", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text(balLabel, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(4.dp))
                MelovishPillSlider(
                    value = bal,
                    valueRange = -1f..1f,
                    onValueChange = { AudioEffectsManager.setStereoBalance(it) },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 10
                )
            }
        }
    }
}

@UnstableApi
@Composable
private fun SmartLoudnessEffectBlock(
    manager: MusicManager,
    textColor: Color,
    accent: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text("🎚️", fontSize = 20.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("Smart Loudness", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Balances quiet tracks with soft-knee peak protection.", color = Color(0xFF64748B), fontSize = 12.sp)
            }
        }
        Switch(
            checked = AudioEffectsManager.isSmartLoudnessEnabled.value,
            onCheckedChange = {
                manager.triggerHapticFeedback(false)
                AudioEffectsManager.setSmartLoudness(it)
            },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
        )
    }
}

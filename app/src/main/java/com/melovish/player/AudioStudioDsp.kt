package com.melovish.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

enum class StudioExportFormat(val label: String, val ext: String, val mime: String) {
    M4A("M4A (AAC)", "m4a", "audio/mp4"),
    WAV("WAV (Lossless)", "wav", "audio/wav")
}

enum class StudioFadeCurve(val label: String) {
    LINEAR("Linear"),
    S_CURVE("Smooth S")
}

enum class StudioCutMode(val label: String) {
    KEEP_SELECTION("Keep Selection"),
    REMOVE_MIDDLE("Remove Middle")
}

enum class StudioReverbPreset(val label: String, val wet: Float, val roomSize: Float, val damp: Float) {
    OFF("Off", 0f, 0f, 0f),
    ROOM("Room", 0.24f, 0.52f, 0.45f),
    HALL("Hall", 0.38f, 0.78f, 0.32f),
    CAVE("Cave", 0.52f, 0.90f, 0.20f)
}

enum class StudioVoicePreset(val label: String) {
    NONE("Original"),
    DEEP("Deep"),
    CHIPMUNK("Chipmunk"),
    RADIO("Radio"),
    TELEPHONE("Telephone"),
    ROBOT("Robot")
}

enum class StudioMergeTransition(val label: String) {
    GAPLESS("Gapless"),
    CROSSFADE("Crossfade"),
    SILENCE_GAP("Silence Gap")
}

data class StudioPcmData(
    val samples: FloatArray, // Interleaved stereo float PCM in [-1f, 1f]
    val sampleRate: Int = 44100,
    val channels: Int = 2
) {
    val frameCount: Int get() = samples.size / channels.coerceAtLeast(1)
    val durationMs: Long get() = ((frameCount.toLong() * 1000L) / sampleRate.coerceAtLeast(1))
}

data class StudioFxConfig(
    val gainPercent: Float = 100f,         // 0f..300f
    val autoNormalize: Boolean = false,
    val speed: Float = 1.0f,               // 0.5f..2.0f
    val pitchSemitones: Float = 0f,        // -6f..+6f
    val reverb: StudioReverbPreset = StudioReverbPreset.OFF,
    val voicePreset: StudioVoicePreset = StudioVoicePreset.NONE,
    val stereoWidth: Float = 1.0f,         // 0f (mono) .. 1f (normal) .. 1.8f (wide)
    val pan: Float = 0f,                   // -1f (L) .. 0f (C) .. +1f (R)
    val reverse: Boolean = false,
    val bassBoostDb: Float = 0f            // 0f..12f
)

data class StudioMergeTrack(
    val id: String,
    val song: Song,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = song.duration,
    val volumePercent: Float = 100f
)

data class StudioExportMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val coverBytes: ByteArray?,
    val format: StudioExportFormat = StudioExportFormat.M4A,
    val bitrateKbps: Int = 256,
    val saveAsRingtone: Boolean = false
)

data class StudioExportResult(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long
)

object AudioStudioDsp {

    private const val STUDIO_SAMPLE_RATE = 44100
    private const val STUDIO_CHANNELS = 2

    // =========================================================================
    // 1. EXTRACT ORIGINAL ARTWORK BYTES (Preserves custom or embedded cover art)
    // =========================================================================
    suspend fun extractOriginalCoverBytes(context: Context, song: Song): ByteArray? = withContext(Dispatchers.IO) {
        try {
            if (!song.customCoverPath.isNullOrBlank()) {
                val f = File(song.customCoverPath)
                if (f.exists() && f.canRead()) {
                    return@withContext f.readBytes()
                }
            }
            var retriever: MediaMetadataRetriever? = null
            try {
                retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, song.uri)
                val embedded = retriever.embeddedPicture
                if (embedded != null && embedded.isNotEmpty()) {
                    return@withContext embedded
                }
            } finally {
                try { retriever?.release() } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        null
    }

    // =========================================================================
    // 2. FAST DENSE WAVEFORM EXTRACTOR (1,200 peaks for 1x-16x Pinch-to-Zoom)
    // =========================================================================
    suspend fun extractDenseWaveform(
        context: Context,
        uri: Uri,
        bucketCount: Int = 1200,
        onProgress: (Float) -> Unit = {}
    ): FloatArray = withContext(Dispatchers.IO) {
        val peaks = FloatArray(bucketCount)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)
            val audioTrackIdx = findAudioTrackIndex(extractor)
            if (audioTrackIdx < 0) return@withContext fallbackWaveform(bucketCount)

            extractor.selectTrack(audioTrackIdx)
            val format = extractor.getTrackFormat(audioTrackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext fallbackWaveform(bucketCount)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                180_000_000L
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastReported = 0f

            while (!outputDone) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        val bucketIdx = (((info.presentationTimeUs.coerceAtLeast(0L).toDouble() / durationUs.toDouble()) * bucketCount).toInt())
                            .coerceIn(0, bucketCount - 1)
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val count = shortBuf.remaining()
                        var localMax = 0f
                        val step = max(1, count / 48)
                        var i = 0
                        while (i < count) {
                            val amp = abs(shortBuf.get(i).toInt()) / 32768f
                            if (amp > localMax) localMax = amp
                            i += step
                        }
                        if (localMax > peaks[bucketIdx]) peaks[bucketIdx] = localMax

                        val progress = (info.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)
                        if (progress - lastReported >= 0.05f) {
                            lastReported = progress
                            onProgress(progress)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            // Fill any sparse buckets smoothly & normalize to 0.08..1.0
            var maxPeak = 0.01f
            for (i in peaks.indices) {
                if (peaks[i] > maxPeak) maxPeak = peaks[i]
            }
            for (i in peaks.indices) {
                val norm = (peaks[i] / maxPeak).coerceIn(0f, 1f)
                peaks[i] = if (norm < 0.04f && i > 0 && i < peaks.lastIndex) {
                    ((peaks[i - 1] + peaks[i + 1]) * 0.5f).coerceIn(0.06f, 1f)
                } else {
                    norm.coerceIn(0.06f, 1f)
                }
            }
            onProgress(1f)
            peaks
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            fallbackWaveform(bucketCount)
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun fallbackWaveform(count: Int): FloatArray {
        return FloatArray(count) { i ->
            (0.25f + 0.55f * abs(sin(i * 0.14f) * cos(i * 0.05f))).coerceIn(0.1f, 0.95f)
        }
    }

    // =========================================================================
    // 3. UNIVERSAL AUDIO & VIDEO -> STEREO 44.1kHz FLOAT PCM DECODER
    // =========================================================================
    suspend fun decodeUriToPcm(
        context: Context,
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): StudioPcmData = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)
            val audioTrackIdx = findAudioTrackIndex(extractor)
            require(audioTrackIdx >= 0) { "No audio track found in selected file." }

            extractor.selectTrack(audioTrackIdx)
            val format = extractor.getTrackFormat(audioTrackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Missing audio MIME type")
            var srcSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else STUDIO_SAMPLE_RATE
            var srcChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else STUDIO_CHANNELS
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L) else 180_000_000L

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val chunks = ArrayList<ShortArray>(512)
            var totalShorts = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastProgress = 0f

            while (!outputDone) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val sb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val arr = ShortArray(sb.remaining())
                            sb.get(arr)
                            chunks.add(arr)
                            totalShorts += arr.size

                            val p = (info.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)
                            if (p - lastProgress >= 0.04f) {
                                lastProgress = p
                                onProgress(p)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            // Flatten to stereo float PCM
            val srcFrames = totalShorts / srcChannels.coerceAtLeast(1)
            val stereoRaw = FloatArray(srcFrames * 2)
            var framePtr = 0
            for (chunk in chunks) {
                var i = 0
                while (i + srcChannels <= chunk.size && framePtr < srcFrames) {
                    val left = chunk[i] / 32768f
                    val right = if (srcChannels >= 2) chunk[i + 1] / 32768f else left
                    stereoRaw[framePtr * 2] = left
                    stereoRaw[framePtr * 2 + 1] = right
                    framePtr++
                    i += srcChannels
                }
            }

            val aligned = if (srcSampleRate != STUDIO_SAMPLE_RATE && srcSampleRate > 0) {
                resampleStereo(stereoRaw, srcSampleRate, STUDIO_SAMPLE_RATE)
            } else {
                stereoRaw
            }
            onProgress(1f)
            StudioPcmData(aligned, STUDIO_SAMPLE_RATE, STUDIO_CHANNELS)
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun findAudioTrackIndex(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun resampleStereo(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        val srcFrames = input.size / 2
        if (srcFrames <= 1 || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val dstFrames = (srcFrames / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(dstFrames * 2)
        for (i in 0 until dstFrames) {
            val pos = i * ratio
            val idx0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, srcFrames - 1)
            val frac = (pos - idx0).toFloat()
            out[i * 2] = input[idx0 * 2] + (input[idx1 * 2] - input[idx0 * 2]) * frac
            out[i * 2 + 1] = input[idx0 * 2 + 1] + (input[idx1 * 2 + 1] - input[idx0 * 2 + 1]) * frac
        }
        return out
    }

    // =========================================================================
    // 4. TRIM, CUT (REMOVE MIDDLE), AUTO-TRIM SILENCE & FADES
    // =========================================================================
    fun detectSilenceBounds(pcm: StudioPcmData, thresholdDb: Float = -38f): Pair<Long, Long> {
        val threshold = 10f.pow(thresholdDb / 20f)
        val frames = pcm.frameCount
        if (frames <= 0) return 0L to 0L
        var startFrame = 0
        while (startFrame < frames) {
            val l = abs(pcm.samples[startFrame * 2])
            val r = abs(pcm.samples[startFrame * 2 + 1])
            if (max(l, r) >= threshold) break
            startFrame++
        }
        var endFrame = frames - 1
        while (endFrame > startFrame) {
            val l = abs(pcm.samples[endFrame * 2])
            val r = abs(pcm.samples[endFrame * 2 + 1])
            if (max(l, r) >= threshold) break
            endFrame--
        }
        val startMs = (startFrame.toLong() * 1000L) / pcm.sampleRate
        val endMs = ((endFrame + 1).toLong() * 1000L) / pcm.sampleRate
        return startMs to endMs.coerceAtLeast(startMs + 500L).coerceAtMost(pcm.durationMs)
    }

    fun applyTrimOrCut(
        pcm: StudioPcmData,
        startMs: Long,
        endMs: Long,
        mode: StudioCutMode
    ): StudioPcmData {
        val totalFrames = pcm.frameCount
        val startFrame = ((startMs.coerceAtLeast(0L) * pcm.sampleRate) / 1000L).toInt().coerceIn(0, totalFrames)
        val endFrame = ((endMs.coerceAtLeast(startMs) * pcm.sampleRate) / 1000L).toInt().coerceIn(startFrame, totalFrames)

        return when (mode) {
            StudioCutMode.KEEP_SELECTION -> {
                val len = (endFrame - startFrame).coerceAtLeast(1)
                val out = FloatArray(len * 2)
                System.arraycopy(pcm.samples, startFrame * 2, out, 0, len * 2)
                StudioPcmData(out, pcm.sampleRate, 2)
            }
            StudioCutMode.REMOVE_MIDDLE -> {
                val headFrames = startFrame
                val tailFrames = (totalFrames - endFrame).coerceAtLeast(0)
                val totalOut = (headFrames + tailFrames).coerceAtLeast(1)
                val out = FloatArray(totalOut * 2)
                if (headFrames > 0) {
                    System.arraycopy(pcm.samples, 0, out, 0, headFrames * 2)
                }
                if (tailFrames > 0) {
                    System.arraycopy(pcm.samples, endFrame * 2, out, headFrames * 2, tailFrames * 2)
                }
                // 15ms micro-crossfade at stitch point to guarantee zero pop/click
                val xfade = min(min(headFrames, tailFrames), (pcm.sampleRate * 0.015f).toInt())
                if (xfade > 4) {
                    val stitch = headFrames
                    for (i in 0 until xfade) {
                        val t = i.toFloat() / xfade.toFloat()
                        val idx = (stitch - xfade / 2 + i).coerceIn(0, totalOut - 1)
                        val prevIdx = (idx - 1).coerceIn(0, totalOut - 1)
                        out[idx * 2] = out[prevIdx * 2] * (1f - t) + out[idx * 2] * t
                        out[idx * 2 + 1] = out[prevIdx * 2 + 1] * (1f - t) + out[idx * 2 + 1] * t
                    }
                }
                StudioPcmData(out, pcm.sampleRate, 2)
            }
        }
    }

    fun applyFades(
        pcm: StudioPcmData,
        fadeInSec: Float,
        fadeOutSec: Float,
        curve: StudioFadeCurve
    ): StudioPcmData {
        val frames = pcm.frameCount
        val out = pcm.samples.copyOf()
        val fadeInFrames = (fadeInSec.coerceAtLeast(0f) * pcm.sampleRate).toInt().coerceAtMost(frames / 2)
        val fadeOutFrames = (fadeOutSec.coerceAtLeast(0f) * pcm.sampleRate).toInt().coerceAtMost(frames / 2)

        for (i in 0 until fadeInFrames) {
            val t = i.toFloat() / fadeInFrames.coerceAtLeast(1).toFloat()
            val gain = if (curve == StudioFadeCurve.S_CURVE) {
                (0.5f - 0.5f * cos(PI * t)).toFloat()
            } else {
                t
            }
            out[i * 2] *= gain
            out[i * 2 + 1] *= gain
        }

        for (i in 0 until fadeOutFrames) {
            val t = 1f - (i.toFloat() / fadeOutFrames.coerceAtLeast(1).toFloat())
            val gain = if (curve == StudioFadeCurve.S_CURVE) {
                (0.5f - 0.5f * cos(PI * t)).toFloat()
            } else {
                t
            }
            val frameIdx = frames - fadeOutFrames + i
            out[frameIdx * 2] *= gain
            out[frameIdx * 2 + 1] *= gain
        }

        return StudioPcmData(out, pcm.sampleRate, 2)
    }

    // =========================================================================
    // 5. STUDIO FX CHAIN (Gain, Normalize, Speed/Pitch, Reverb, Voice, Pan, Reverse)
    // =========================================================================
    fun applyFxChain(pcm: StudioPcmData, fx: StudioFxConfig): StudioPcmData {
        var samples = pcm.samples.copyOf()

        // 1. Reverse
        if (fx.reverse) {
            val frames = samples.size / 2
            var l = 0
            var r = frames - 1
            while (l < r) {
                val tmpL = samples[l * 2]
                val tmpR = samples[l * 2 + 1]
                samples[l * 2] = samples[r * 2]
                samples[l * 2 + 1] = samples[r * 2 + 1]
                samples[r * 2] = tmpL
                samples[r * 2 + 1] = tmpR
                l++
                r--
            }
        }

        // 2. Effective Pitch & Speed Resampling (includes Voice Presets)
        val voicePitchSemi = when (fx.voicePreset) {
            StudioVoicePreset.DEEP -> -4.5f
            StudioVoicePreset.CHIPMUNK -> 5.5f
            else -> 0f
        }
        val totalPitchRatio = 2.0.pow(((fx.pitchSemitones + voicePitchSemi) / 12.0))
        val effectiveRateScale = (fx.speed.coerceIn(0.5f, 2.0f) * totalPitchRatio).toFloat().coerceIn(0.45f, 2.4f)
        if (abs(effectiveRateScale - 1.0f) > 0.005f) {
            val srcFrames = samples.size / 2
            val dstFrames = (srcFrames / effectiveRateScale).toInt().coerceAtLeast(1)
            val resampled = FloatArray(dstFrames * 2)
            for (i in 0 until dstFrames) {
                val pos = i * effectiveRateScale
                val i0 = pos.toInt().coerceIn(0, srcFrames - 1)
                val i1 = (i0 + 1).coerceIn(0, srcFrames - 1)
                val frac = pos - i0
                resampled[i * 2] = samples[i0 * 2] + (samples[i1 * 2] - samples[i0 * 2]) * frac
                resampled[i * 2 + 1] = samples[i0 * 2 + 1] + (samples[i1 * 2 + 1] - samples[i0 * 2 + 1]) * frac
            }
            samples = resampled
        }

        // 3. Voice Preset Filters (Radio / Telephone Bandpass, Robot Ring-Mod)
        when (fx.voicePreset) {
            StudioVoicePreset.RADIO -> applySimpleBandpass(samples, pcm.sampleRate, 320f, 3400f)
            StudioVoicePreset.TELEPHONE -> applySimpleBandpass(samples, pcm.sampleRate, 450f, 2600f)
            StudioVoicePreset.ROBOT -> {
                val frames = samples.size / 2
                val modFreq = 58.0
                for (i in 0 until frames) {
                    val carrier = sin(2.0 * PI * modFreq * i / pcm.sampleRate).toFloat()
                    samples[i * 2] *= carrier
                    samples[i * 2 + 1] *= carrier
                }
            }
            else -> {}
        }

        // 4. Bass Boost (Simple low-shelf boost below 140Hz)
        if (fx.bassBoostDb > 0.2f) {
            val boostGain = (10f.pow(fx.bassBoostDb / 20f) - 1f).coerceIn(0f, 3.0f)
            val alpha = (2.0 * PI * 140.0 / pcm.sampleRate).toFloat().coerceIn(0.001f, 0.5f)
            var lpL = 0f
            var lpR = 0f
            val frames = samples.size / 2
            for (i in 0 until frames) {
                lpL += alpha * (samples[i * 2] - lpL)
                lpR += alpha * (samples[i * 2 + 1] - lpR)
                samples[i * 2] += lpL * boostGain
                samples[i * 2 + 1] += lpR * boostGain
            }
        }

        // 5. Algorithmic Schroeder Reverb (Room / Hall / Cave)
        if (fx.reverb != StudioReverbPreset.OFF) {
            applySchroederReverb(samples, pcm.sampleRate, fx.reverb.wet, fx.reverb.roomSize, fx.reverb.damp)
        }

        // 6. Stereo Width & Left/Right Pan
        if (abs(fx.stereoWidth - 1.0f) > 0.01f || abs(fx.pan) > 0.01f) {
            val frames = samples.size / 2
            val width = fx.stereoWidth.coerceIn(0f, 1.8f)
            val panL = if (fx.pan > 0f) 1f - fx.pan else 1f
            val panR = if (fx.pan < 0f) 1f + fx.pan else 1f
            for (i in 0 until frames) {
                val l = samples[i * 2]
                val r = samples[i * 2 + 1]
                val mid = (l + r) * 0.5f
                val side = (l - r) * 0.5f * width
                samples[i * 2] = (mid + side) * panL
                samples[i * 2 + 1] = (mid - side) * panR
            }
        }

        // 7. Manual Gain + Auto-Normalize (-1 dB peak) + Soft-Knee Limiter
        val manualGain = (fx.gainPercent / 100f).coerceIn(0f, 3.0f)
        if (abs(manualGain - 1.0f) > 0.005f) {
            for (i in samples.indices) samples[i] *= manualGain
        }

        if (fx.autoNormalize) {
            var peak = 0.0001f
            for (v in samples) {
                val a = abs(v)
                if (a > peak) peak = a
            }
            val targetPeak = 0.891f // -1.0 dBFS
            val scale = targetPeak / peak
            for (i in samples.indices) samples[i] *= scale
        }

        // Soft-knee limiter to prevent harsh digital clipping
        for (i in samples.indices) {
            val v = samples[i]
            samples[i] = if (abs(v) > 0.92f) {
                tanh(v.toDouble()).toFloat()
            } else {
                v
            }
        }

        return StudioPcmData(samples, pcm.sampleRate, 2)
    }

    private fun applySimpleBandpass(samples: FloatArray, sampleRate: Int, lowCutHz: Float, highCutHz: Float) {
        val hpAlpha = (1.0 / (1.0 + (2.0 * PI * lowCutHz / sampleRate))).toFloat()
        val lpAlpha = (2.0 * PI * highCutHz / sampleRate).toFloat().coerceIn(0.01f, 0.95f)
        var prevInL = 0f; var prevInR = 0f
        var hpL = 0f; var hpR = 0f
        var lpL = 0f; var lpR = 0f
        val frames = samples.size / 2
        for (i in 0 until frames) {
            val inL = samples[i * 2]
            val inR = samples[i * 2 + 1]
            hpL = hpAlpha * (hpL + inL - prevInL)
            hpR = hpAlpha * (hpR + inR - prevInR)
            prevInL = inL; prevInR = inR
            lpL += lpAlpha * (hpL - lpL)
            lpR += lpAlpha * (hpR - lpR)
            samples[i * 2] = lpL
            samples[i * 2 + 1] = lpR
        }
    }

    private fun applySchroederReverb(
        samples: FloatArray,
        sampleRate: Int,
        wet: Float,
        roomSize: Float,
        damp: Float
    ) {
        val frames = samples.size / 2
        val scale = sampleRate / 44100f
        val combDelays = intArrayOf(
            (1116 * scale).toInt(),
            (1188 * scale).toInt(),
            (1277 * scale).toInt(),
            (1356 * scale).toInt()
        )
        val buffersL = Array(4) { FloatArray(combDelays[it].coerceAtLeast(16)) }
        val buffersR = Array(4) { FloatArray((combDelays[it] + 23).coerceAtLeast(16)) }
        val idxL = IntArray(4)
        val idxR = IntArray(4)
        val filterL = FloatArray(4)
        val filterR = FloatArray(4)
        val fb = (0.45f + roomSize * 0.43f).coerceIn(0.4f, 0.88f)
        val dry = 1f - (wet * 0.45f)

        for (i in 0 until frames) {
            val inL = samples[i * 2]
            val inR = samples[i * 2 + 1]
            var accL = 0f
            var accR = 0f
            for (c in 0 until 4) {
                val bL = buffersL[c]
                val outL = bL[idxL[c]]
                filterL[c] = outL * (1f - damp) + filterL[c] * damp
                bL[idxL[c]] = inL + filterL[c] * fb
                idxL[c] = (idxL[c] + 1) % bL.size
                accL += outL

                val bR = buffersR[c]
                val outR = bR[idxR[c]]
                filterR[c] = outR * (1f - damp) + filterR[c] * damp
                bR[idxR[c]] = inR + filterR[c] * fb
                idxR[c] = (idxR[c] + 1) % bR.size
                accR += outR
            }
            samples[i * 2] = inL * dry + (accL * 0.25f) * wet
            samples[i * 2 + 1] = inR * dry + (accR * 0.25f) * wet
        }
    }

    // =========================================================================
    // 6. MULTI-TRACK MERGER (Gapless / Crossfade / Silence Gap) & DUAL MIXER
    // =========================================================================
    suspend fun mergeTracks(
        context: Context,
        tracks: List<StudioMergeTrack>,
        transition: StudioMergeTransition,
        transitionSec: Float,
        onProgress: (Float) -> Unit = {}
    ): StudioPcmData = withContext(Dispatchers.IO) {
        require(tracks.isNotEmpty()) { "Add at least 1 track to merge." }
        val decodedList = ArrayList<StudioPcmData>(tracks.size)
        tracks.forEachIndexed { idx, track ->
            coroutineContext.ensureActive()
            val raw = decodeUriToPcm(context, track.song.uri) { p ->
                onProgress(((idx + p) / tracks.size.toFloat()) * 0.7f)
            }
            var trimmed = applyTrimOrCut(
                raw,
                track.trimStartMs,
                track.trimEndMs.coerceAtMost(raw.durationMs),
                StudioCutMode.KEEP_SELECTION
            )
            if (abs(track.volumePercent - 100f) > 1f) {
                val g = (track.volumePercent / 100f).coerceIn(0f, 2.5f)
                val scaled = trimmed.samples.copyOf()
                for (i in scaled.indices) scaled[i] = tanh((scaled[i] * g).toDouble()).toFloat()
                trimmed = StudioPcmData(scaled, trimmed.sampleRate, 2)
            }
            decodedList.add(trimmed)
        }

        val xfadeFrames = if (transition == StudioMergeTransition.CROSSFADE) {
            (transitionSec.coerceIn(0.5f, 10f) * STUDIO_SAMPLE_RATE).toInt()
        } else 0
        val gapFrames = if (transition == StudioMergeTransition.SILENCE_GAP) {
            (transitionSec.coerceIn(0.2f, 5f) * STUDIO_SAMPLE_RATE).toInt()
        } else 0

        var totalFrames = 0
        decodedList.forEachIndexed { idx, pcm ->
            totalFrames += pcm.frameCount
            if (idx > 0) {
                if (transition == StudioMergeTransition.CROSSFADE) {
                    val actualOverlap = min(xfadeFrames, min(decodedList[idx - 1].frameCount / 2, pcm.frameCount / 2))
                    totalFrames -= actualOverlap
                } else if (transition == StudioMergeTransition.SILENCE_GAP) {
                    totalFrames += gapFrames
                }
            }
        }

        val out = FloatArray(totalFrames.coerceAtLeast(1) * 2)
        var cursorFrame = 0

        decodedList.forEachIndexed { idx, pcm ->
            if (idx == 0) {
                System.arraycopy(pcm.samples, 0, out, 0, pcm.frameCount * 2)
                cursorFrame = pcm.frameCount
            } else {
                when (transition) {
                    StudioMergeTransition.GAPLESS -> {
                        System.arraycopy(pcm.samples, 0, out, cursorFrame * 2, pcm.frameCount * 2)
                        cursorFrame += pcm.frameCount
                    }
                    StudioMergeTransition.SILENCE_GAP -> {
                        cursorFrame += gapFrames
                        System.arraycopy(pcm.samples, 0, out, cursorFrame * 2, pcm.frameCount * 2)
                        cursorFrame += pcm.frameCount
                    }
                    StudioMergeTransition.CROSSFADE -> {
                        val overlap = min(xfadeFrames, min(decodedList[idx - 1].frameCount / 2, pcm.frameCount / 2))
                        val startOverlap = (cursorFrame - overlap).coerceAtLeast(0)
                        for (i in 0 until overlap) {
                            val t = i.toFloat() / overlap.coerceAtLeast(1).toFloat()
                            val outIdx = (startOverlap + i) * 2
                            out[outIdx] = out[outIdx] * (1f - t) + pcm.samples[i * 2] * t
                            out[outIdx + 1] = out[outIdx + 1] * (1f - t) + pcm.samples[i * 2 + 1] * t
                        }
                        val remaining = pcm.frameCount - overlap
                        if (remaining > 0) {
                            System.arraycopy(pcm.samples, overlap * 2, out, cursorFrame * 2, remaining * 2)
                            cursorFrame += remaining
                        }
                    }
                }
            }
            onProgress(0.7f + ((idx + 1f) / decodedList.size.toFloat()) * 0.3f)
        }

        StudioPcmData(out, STUDIO_SAMPLE_RATE, 2)
    }

    fun mixDualTracks(
        pcmA: StudioPcmData,
        pcmB: StudioPcmData,
        volAPercent: Float,
        volBPercent: Float,
        offsetBMs: Long
    ): StudioPcmData {
        val offsetFrames = ((offsetBMs.coerceAtLeast(0L) * STUDIO_SAMPLE_RATE) / 1000L).toInt()
        val totalFrames = max(pcmA.frameCount, offsetFrames + pcmB.frameCount).coerceAtLeast(1)
        val out = FloatArray(totalFrames * 2)
        val gA = (volAPercent / 100f).coerceIn(0f, 2.0f)
        val gB = (volBPercent / 100f).coerceIn(0f, 2.0f)

        for (i in 0 until pcmA.frameCount) {
            out[i * 2] += pcmA.samples[i * 2] * gA
            out[i * 2 + 1] += pcmA.samples[i * 2 + 1] * gA
        }
        for (i in 0 until pcmB.frameCount) {
            val dst = offsetFrames + i
            if (dst < totalFrames) {
                out[dst * 2] += pcmB.samples[i * 2] * gB
                out[dst * 2 + 1] += pcmB.samples[i * 2 + 1] * gB
            }
        }
        for (i in out.indices) {
            if (abs(out[i]) > 0.92f) out[i] = tanh(out[i].toDouble()).toFloat()
        }
        return StudioPcmData(out, STUDIO_SAMPLE_RATE, 2)
    }

    // =========================================================================
    // 7. NATIVE M4A (AAC-LC) & WAV ENCODER + ORIGINAL TAGS & ALBUM ART WRITER
    // =========================================================================
    suspend fun encodeAndSaveToMediaStore(
        context: Context,
        pcm: StudioPcmData,
        meta: StudioExportMetadata,
        onProgress: (Float) -> Unit = {}
    ): StudioExportResult = withContext(Dispatchers.IO) {
        val safeBaseName = meta.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "Melovish_Studio_${System.currentTimeMillis()}" }
        val tempFile = File(context.cacheDir, "studio_export_${System.currentTimeMillis()}.${meta.format.ext}")

        try {
            when (meta.format) {
                StudioExportFormat.WAV -> writeWavFile(pcm, tempFile, onProgress)
                StudioExportFormat.M4A -> encodeM4aAacFile(pcm, tempFile, meta.bitrateKbps * 1000, onProgress)
            }

            // Embed original Title, Artist, Album & Album Art using jaudiotagger
            try {
                val audioFile = AudioFileIO.read(tempFile)
                val tag = audioFile.tagOrCreateAndSetDefault
                tag.setField(FieldKey.TITLE, meta.title)
                if (meta.artist.isNotBlank()) tag.setField(FieldKey.ARTIST, meta.artist)
                if (meta.album.isNotBlank()) tag.setField(FieldKey.ALBUM, meta.album)

                if (meta.coverBytes != null && meta.coverBytes.isNotEmpty()) {
                    val coverTmp = File(context.cacheDir, "studio_art_${System.currentTimeMillis()}.jpg")
                    try {
                        // Normalize artwork to clean JPEG so MP4/WAV headers always accept it
                        val bmp = BitmapFactory.decodeByteArray(meta.coverBytes, 0, meta.coverBytes.size)
                        if (bmp != null) {
                            val bos = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, 92, bos)
                            coverTmp.writeBytes(bos.toByteArray())
                        } else {
                            coverTmp.writeBytes(meta.coverBytes)
                        }
                        val artwork = ArtworkFactory.createArtworkFromFile(coverTmp)
                        tag.deleteArtworkField()
                        tag.setField(artwork)
                    } finally {
                        coverTmp.delete()
                    }
                }
                audioFile.commit()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                e.printStackTrace()
            }

            val displayName = "$safeBaseName.${meta.format.ext}"
            val savedUri = saveFileToMediaStore(context, tempFile, displayName, meta)
            onProgress(1f)
            StudioExportResult(
                uri = savedUri,
                displayName = displayName,
                durationMs = pcm.durationMs,
                sizeBytes = tempFile.length()
            )
        } finally {
            tempFile.delete()
        }
    }

    private fun writeWavFile(pcm: StudioPcmData, outFile: File, onProgress: (Float) -> Unit) {
        val totalPcmBytes = pcm.samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + totalPcmBytes)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(pcm.channels.toShort())
            putInt(pcm.sampleRate)
            putInt(pcm.sampleRate * pcm.channels * 2)
            putShort((pcm.channels * 2).toShort())
            putShort(16)
            put("data".toByteArray())
            putInt(totalPcmBytes)
        }
        FileOutputStream(outFile).use { fos ->
            fos.write(header.array())
            val chunkSize = 8192
            val byteBuf = ByteBuffer.allocate(chunkSize * 2).order(ByteOrder.LITTLE_ENDIAN)
            var idx = 0
            while (idx < pcm.samples.size) {
                byteBuf.clear()
                val end = min(idx + chunkSize, pcm.samples.size)
                for (i in idx until end) {
                    val s = (pcm.samples[i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                    byteBuf.putShort(s)
                }
                fos.write(byteBuf.array(), 0, (end - idx) * 2)
                idx = end
                onProgress((idx.toFloat() / pcm.samples.size.toFloat()) * 0.9f)
            }
        }
    }

    private fun encodeM4aAacFile(
        pcm: StudioPcmData,
        outFile: File,
        bitrateBps: Int,
        onProgress: (Float) -> Unit
    ) {
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, pcm.sampleRate, pcm.channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            }
        }

        val encoder = MediaCodec.createEncoderByType(mime)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var trackIndex = -1

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val info = MediaCodec.BufferInfo()
            val totalSamples = pcm.samples.size
            var sampleOffset = 0
            var framesFed = 0L
            var inputDone = false
            var outputDone = false
            var lastPtsUs = -1L

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (sampleOffset >= totalSamples) {
                            val eosPts = (framesFed * 1_000_000L) / pcm.sampleRate
                            encoder.queueInputBuffer(inIdx, 0, 0, eosPts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val maxSamplesToWrite = min(inBuf.capacity() / 2, totalSamples - sampleOffset)
                            val sb = inBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            for (i in 0 until maxSamplesToWrite) {
                                val s = (pcm.samples[sampleOffset + i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                                sb.put(s)
                            }
                            val ptsUs = (framesFed * 1_000_000L) / pcm.sampleRate
                            encoder.queueInputBuffer(inIdx, 0, maxSamplesToWrite * 2, ptsUs, 0)
                            sampleOffset += maxSamplesToWrite
                            framesFed += (maxSamplesToWrite / pcm.channels)
                            onProgress((sampleOffset.toFloat() / totalSamples.coerceAtLeast(1).toFloat()) * 0.9f)
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            if (info.presentationTimeUs <= lastPtsUs) {
                                info.presentationTimeUs = lastPtsUs + 1L
                            }
                            lastPtsUs = info.presentationTimeUs
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            try { encoder.stop() } catch (_: Exception) {}
            try { encoder.release() } catch (_: Exception) {}
            if (muxerStarted) {
                try { muxer.stop() } catch (_: Exception) {}
            }
            try { muxer.release() } catch (_: Exception) {}
        }
    }

    private fun saveFileToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        meta: StudioExportMetadata
    ): Uri {
        val resolver = context.contentResolver
        val relPath = if (meta.saveAsRingtone) {
            Environment.DIRECTORY_RINGTONES + "/Melovish Studio"
        } else {
            Environment.DIRECTORY_MUSIC + "/Melovish Studio"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.TITLE, meta.title)
                if (meta.artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, meta.artist)
                if (meta.album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, meta.album)
                put(MediaStore.Audio.Media.MIME_TYPE, meta.format.mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                if (meta.saveAsRingtone) put(MediaStore.Audio.Media.IS_RINGTONE, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: error("Failed to create MediaStore entry")
            resolver.openOutputStream(uri, "w")?.use { out ->
                FileInputStream(sourceFile).use { inp -> inp.copyTo(out) }
            }
            val doneValues = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
            resolver.update(uri, doneValues, null, null)
            return uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(
                    if (meta.saveAsRingtone) Environment.DIRECTORY_RINGTONES else Environment.DIRECTORY_MUSIC
                ),
                "Melovish Studio"
            )
            if (!dir.exists()) dir.mkdirs()
            val dst = File(dir, displayName)
            sourceFile.copyTo(dst, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(dst.absolutePath), arrayOf(meta.format.mime), null)
            return Uri.fromFile(dst)
        }
    }
}

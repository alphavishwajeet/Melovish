package com.melovish.player

import android.content.ContentValues
import android.content.Context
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
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.BufferedOutputStream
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
import kotlin.math.sqrt

private inline fun fastStudioTanh(x: Float): Float {
    if (x >= 3f) return 1f
    if (x <= -3f) return -1f
    val x2 = x * x
    return x * (27f + x2) / (27f + 9f * x2)
}

private inline fun softClipStudio(x: Float): Float {
    val ax = abs(x)
    if (ax <= 0.92f) return x
    val excess = (ax - 0.92f) / 0.08f
    val limited = 0.92f + 0.078f * fastStudioTanh(excess)
    return if (x >= 0f) limited else -limited
}

enum class StudioOutputFormat(val label: String, val extension: String, val mimeType: String) {
    MP3_DIRECT("MP3", "mp3", "audio/mpeg"),
    M4A_AAC("M4A (AAC)", "m4a", "audio/mp4"),
    WAV_LOSSLESS("WAV", "wav", "audio/wav")
}

enum class StudioCutMode(val label: String) {
    KEEP_SELECTION("Keep Selection"),
    REMOVE_MIDDLE("Remove Middle")
}

enum class StudioFadeCurve(val label: String) {
    SMOOTH_S("Smooth S-Curve"),
    LINEAR("Linear")
}

enum class StudioReverbPreset(
    val label: String,
    val roomFeedback: Float,
    val damping: Float,
    val defaultWet: Float
) {
    NONE("Off", 0f, 0.5f, 0f),
    ROOM("Room", 0.55f, 0.45f, 0.24f),
    HALL("Hall", 0.78f, 0.30f, 0.38f),
    CAVE("Cave", 0.88f, 0.18f, 0.52f),
    LOFI_DREAM("Lo-Fi Dream", 0.82f, 0.58f, 0.42f)
}

enum class StudioVoicePreset(val label: String) {
    NONE("Original"),
    DEEP("Deep"),
    CHIPMUNK("Chipmunk"),
    RADIO("Radio"),
    TELEPHONE("Telephone"),
    ROBOT("Robot")
}

enum class StudioChannelMode(val label: String) {
    ORIGINAL("Stereo"),
    STEREO_WIDE("Wide Stereo"),
    MONO("Mono")
}

enum class StudioEqPreset(
    val label: String,
    val lowDb: Float,
    val midDb: Float,
    val highDb: Float
) {
    FLAT("Flat", 0f, 0f, 0f),
    BASS_BOOST("Bass Boost", 6.5f, -0.5f, 1.0f),
    VOCAL_CLEAR("Vocal Clear", -2.0f, 5.0f, 2.5f),
    TREBLE_BOOST("Treble Boost", 0f, 1.0f, 6.0f),
    WARM_LOFI("Warm Lo-Fi", 4.0f, 1.5f, -5.5f)
}

enum class StudioMergeTransition(val label: String) {
    GAPLESS("Gapless"),
    CROSSFADE("Crossfade"),
    SILENCE_GAP("Silence Gap")
}

@Immutable
data class StudioFxConfig(
    val cutMode: StudioCutMode = StudioCutMode.KEEP_SELECTION,
    val fadeInSec: Float = 0f,
    val fadeOutSec: Float = 0f,
    val fadeCurve: StudioFadeCurve = StudioFadeCurve.SMOOTH_S,
    val gainMultiplier: Float = 1.0f,
    val autoNormalize: Boolean = false,
    val tempo: Float = 1.0f,
    val pitchSemitones: Float = 0f,
    val reverbPreset: StudioReverbPreset = StudioReverbPreset.NONE,
    val reverbWet: Float = 0.30f,
    val voicePreset: StudioVoicePreset = StudioVoicePreset.NONE,
    val channelMode: StudioChannelMode = StudioChannelMode.ORIGINAL,
    val pan: Float = 0f,
    val eqPreset: StudioEqPreset = StudioEqPreset.FLAT,
    val reverseAudio: Boolean = false
) {
    fun hasAnyProcessing(): Boolean {
        return fadeInSec > 0.01f ||
            fadeOutSec > 0.01f ||
            abs(gainMultiplier - 1.0f) > 0.01f ||
            autoNormalize ||
            abs(tempo - 1.0f) > 0.01f ||
            abs(pitchSemitones) > 0.05f ||
            reverbPreset != StudioReverbPreset.NONE ||
            voicePreset != StudioVoicePreset.NONE ||
            channelMode != StudioChannelMode.ORIGINAL ||
            abs(pan) > 0.01f ||
            eqPreset != StudioEqPreset.FLAT ||
            reverseAudio
    }
}

@Immutable
data class StudioWaveformData(
    val amplitudes: FloatArray = FloatArray(0),
    val tonalBrightness: FloatArray = FloatArray(0)
) {
    val isEmpty: Boolean get() = amplitudes.isEmpty()
    val size: Int get() = amplitudes.size
}

@Immutable
data class StudioMergeItem(
    val uid: Long,
    val song: Song,
    val startMs: Long = 0L,
    val endMs: Long = song.duration.coerceAtLeast(1000L),
    val volume: Float = 1.0f
)

@Immutable
data class StudioExportResult(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long
)

private class DynamicFloatBuffer(initialCapacity: Int = 65536) {
    companion object {
        private const val HARD_MAX_CAPACITY = 150_000_000
        private const val MIN_SAFE_CAPACITY = 16_000_000

        private fun computeHeapSafeMaxCapacity(): Int {
            val maxHeapBytes = Runtime.getRuntime().maxMemory().coerceAtLeast(128L * 1024L * 1024L)
            // Cap a single PCM buffer to ~30% of max app heap to prevent OOM during resize + encode
            val maxFloats = (maxHeapBytes * 3L) / (10L * 4L)
            return maxFloats.coerceIn(MIN_SAFE_CAPACITY.toLong(), HARD_MAX_CAPACITY.toLong()).toInt()
        }
    }

    private val maxCapacity = computeHeapSafeMaxCapacity()

    var data = FloatArray(initialCapacity.coerceIn(1024, maxCapacity))
        private set
    var size = 0
        private set

    fun ensureCapacity(additional: Int): Boolean {
        val neededLong = size.toLong() + additional.toLong()
        if (neededLong > maxCapacity.toLong()) return false
        val needed = neededLong.toInt()
        if (needed > data.size) {
            var newCapLong = data.size.toLong()
            while (newCapLong < neededLong) {
                // Grow 2x while small, then 1.5x for large buffers to avoid sudden OOM spikes
                newCapLong = if (newCapLong < 4_000_000L) {
                    newCapLong * 2L
                } else {
                    newCapLong + (newCapLong ushr 1)
                }
            }
            val finalCap = newCapLong.coerceAtMost(maxCapacity.toLong()).toInt()
            data = data.copyOf(finalCap)
        }
        return true
    }

    fun appendArray(src: FloatArray, srcOffset: Int, length: Int) {
        if (length <= 0) return
        if (!ensureCapacity(length)) return
        System.arraycopy(src, srcOffset, data, size, length)
        size += length
    }

    fun toTrimmedArray(): FloatArray = if (size == data.size) data else data.copyOf(size)
}

object AudioStudioDsp {

    const val STUDIO_SAMPLE_RATE = 44100
    const val STUDIO_CHANNELS = 2
    private const val MAX_EOS_EMPTY_POLLS = 400
    private const val MIN_PACKET_BUF_BYTES = 256 * 1024
    private const val MAX_PACKET_BUF_BYTES = 2 * 1024 * 1024
    private val illegalFileCharsRegex = Regex("""[\\/:*?"<>|]""")

    private fun preferredPacketBufferSize(format: MediaFormat): Int {
        val reported = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            try { format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) } catch (_: Exception) { 0 }
        } else {
            0
        }
        return max(MIN_PACKET_BUF_BYTES, reported).coerceAtMost(MAX_PACKET_BUF_BYTES)
    }

    // =========================================================================
    // 1. RELIABLE SUPER-FAST WAVEFORM EXTRACTION (SEEK + SEQUENTIAL FALLBACK)
    // =========================================================================

    suspend fun extractWaveformData(
        context: Context,
        uri: Uri,
        samplePoints: Int = 148,
        onProgress: (Float) -> Unit = {}
    ): StudioWaveformData = withContext(Dispatchers.IO) {
        val count = samplePoints.coerceIn(96, 240)
        val rawRms = FloatArray(count)
        val rawBrightness = FloatArray(count)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)
            val audioTrackIndex = findAudioTrackIndex(extractor)
            if (audioTrackIndex < 0) return@withContext StudioWaveformData()

            extractor.selectTrack(audioTrackIndex)
            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext StudioWaveformData()
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                180_000_000L
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var validCount = 0

            // Pass 1: Fast seek-sampling across the song
            for (i in 0 until count) {
                coroutineContext.ensureActive()
                val targetUs = ((i.toDouble() / count.toDouble()) * durationUs.toDouble()).toLong()
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                try { codec.flush() } catch (_: Exception) {}

                var framesDecoded = 0
                var rmsAcc = 0f
                var toneAcc = 0f
                var attempts = 0
                var reachedEos = false

                while (framesDecoded < 2 && attempts < 24 && !reachedEos) {
                    attempts++
                    val inIdx = codec.dequeueInputBuffer(4_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                reachedEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 4_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                            attempts--
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                val (rms, brightness) = analyzeChunkEnergyAndTone(
                                    buf = outBuf,
                                    offset = bufferInfo.offset,
                                    sizeBytes = bufferInfo.size,
                                    pcmEncoding = pcmEncoding
                                )
                                rmsAcc += rms
                                toneAcc += brightness
                                framesDecoded++
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                reachedEos = true
                            }
                        }
                    }
                }

                if (framesDecoded > 0) {
                    rawRms[i] = rmsAcc / framesDecoded.toFloat()
                    rawBrightness[i] = toneAcc / framesDecoded.toFloat()
                    if (rawRms[i] > 0.0005f) validCount++
                }

                if (i % 6 == 0 || i == count - 1) {
                    onProgress(((i + 1).toFloat() / count.toFloat()) * 0.92f)
                }
            }

            // Pass 2: Automatic sequential fallback if seek-sampling missed too many points (e.g., unindexed VBR MP3)
            if (validCount < (count * 0.45f).toInt()) {
                val seqRms = FloatArray(count)
                val seqTone = FloatArray(count)
                val seqHits = IntArray(count)

                extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                try { codec.flush() } catch (_: Exception) {}

                var isInputEos = false
                var isOutputEos = false
                var emptyAfterEos = 0

                while (!isOutputEos) {
                    coroutineContext.ensureActive()
                    if (!isInputEos) {
                        val inIdx = codec.dequeueInputBuffer(2_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    isInputEos = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime.coerceAtLeast(0L), 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 2_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            emptyAfterEos = 0
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        }
                        outIdx >= 0 -> {
                            emptyAfterEos = 0
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                val bIdx = ((bufferInfo.presentationTimeUs.toDouble() / durationUs.toDouble()) * count)
                                    .toInt()
                                    .coerceIn(0, count - 1)
                                if (seqHits[bIdx] < 3) {
                                    val (rms, brightness) = analyzeChunkEnergyAndTone(
                                        buf = outBuf,
                                        offset = bufferInfo.offset,
                                        sizeBytes = bufferInfo.size,
                                        pcmEncoding = pcmEncoding
                                    )
                                    seqRms[bIdx] += rms
                                    seqTone[bIdx] += brightness
                                    seqHits[bIdx]++
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                isOutputEos = true
                            }
                        }
                        else -> {
                            if (isInputEos && ++emptyAfterEos >= MAX_EOS_EMPTY_POLLS) {
                                isOutputEos = true
                            }
                        }
                    }
                }

                for (i in 0 until count) {
                    if (seqHits[i] > 0) {
                        rawRms[i] = seqRms[i] / seqHits[i].toFloat()
                        rawBrightness[i] = seqTone[i] / seqHits[i].toFloat()
                    }
                }
            }

            // Smoothly interpolate any isolated empty buckets
            for (i in 0 until count) {
                if (rawRms[i] <= 0.0001f) {
                    val prev = if (i > 0) rawRms[i - 1] else 0f
                    val next = if (i < count - 1) rawRms[i + 1] else prev
                    rawRms[i] = (prev + next) * 0.5f
                    rawBrightness[i] = if (i > 0) rawBrightness[i - 1] else 0.5f
                }
            }

            // Dynamic range normalization so every song shows true intro/verse/chorus contour
            val sorted = rawRms.sortedArray()
            val p05 = sorted[(count * 0.05f).toInt().coerceIn(0, count - 1)]
            val p98 = sorted[(count * 0.98f).toInt().coerceIn(0, count - 1)].coerceAtLeast(0.005f)
            val floor = p05 * 0.65f
            val span = (p98 - floor).coerceAtLeast(0.01f)

            val finalAmps = FloatArray(count)
            val finalTone = FloatArray(count)
            for (i in 0 until count) {
                val norm = ((rawRms[i] - floor) / span).coerceIn(0f, 1f)
                finalAmps[i] = (0.08f + norm.pow(1.32f) * 0.88f).coerceIn(0.06f, 0.96f)
                finalTone[i] = rawBrightness[i].coerceIn(0f, 1f)
            }

            onProgress(1f)
            StudioWaveformData(amplitudes = finalAmps, tonalBrightness = finalTone)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            StudioWaveformData()
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    // Direct indexed ByteBuffer reads (zero ShortBuffer/array wrapper allocations)
    private fun analyzeChunkEnergyAndTone(
        buf: ByteBuffer,
        offset: Int,
        sizeBytes: Int,
        pcmEncoding: Int
    ): Pair<Float, Float> {
        val basePos = offset.coerceAtLeast(0)
        val availBytes = (buf.capacity() - basePos).coerceAtMost(sizeBytes).coerceAtLeast(0)
        if (availBytes < 2) return 0f to 0.5f

        buf.order(ByteOrder.LITTLE_ENDIAN)
        var sumSq = 0.0
        var sumAbs = 0.0
        var sumDiff = 0.0
        var prev = 0f
        var samplesRead = 0

        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val floatCount = (availBytes ushr 2).coerceAtMost(2048)
            val step = max(1, floatCount / 512)
            var i = 0
            while (i < floatCount) {
                val raw = buf.getFloat(basePos + (i shl 2))
                val v = if (raw.isFinite()) raw else 0f
                sumSq += v * v
                sumAbs += abs(v)
                if (samplesRead > 0) sumDiff += abs(v - prev)
                prev = v
                samplesRead++
                i += step
            }
        } else {
            val shortCount = (availBytes ushr 1).coerceAtMost(4096)
            val step = max(1, shortCount / 512)
            val inv = 1f / 32768f
            var i = 0
            while (i < shortCount) {
                val v = buf.getShort(basePos + (i shl 1)) * inv
                sumSq += v * v
                sumAbs += abs(v)
                if (samplesRead > 0) sumDiff += abs(v - prev)
                prev = v
                samplesRead++
                i += step
            }
        }

        if (samplesRead == 0) return 0f to 0.5f
        val rms = sqrt(sumSq / samplesRead).toFloat().coerceIn(0f, 1f)
        val hfRatio = if (sumAbs > 0.001) (sumDiff / sumAbs).toFloat() else 0.5f
        val brightness = ((hfRatio - 0.12f) / 0.85f).coerceIn(0f, 1f)
        return rms to brightness
    }

    fun detectSilenceBounds(
        waveform: StudioWaveformData,
        durationMs: Long,
        threshold: Float = 0.14f
    ): Pair<Long, Long> {
        val amps = waveform.amplitudes
        if (amps.isEmpty() || durationMs <= 1000L) return 0L to durationMs
        val firstNonSilent = amps.indexOfFirst { it > threshold }.coerceAtLeast(0)
        val lastNonSilent = amps.indexOfLast { it > threshold }.let { if (it < 0) amps.lastIndex else it }
        if (lastNonSilent <= firstNonSilent) return 0L to durationMs

        val startMs = ((firstNonSilent.toDouble() / amps.size.toDouble()) * durationMs).toLong()
            .coerceIn(0L, durationMs - 500L)
        val endMs = (((lastNonSilent + 1).toDouble() / amps.size.toDouble()) * durationMs).toLong()
            .coerceIn(startMs + 500L, durationMs)
        return startMs to endMs
    }

    fun getMediaDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    fun getAudioTrackMime(context: Context, uri: Uri): String? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            val idx = findAudioTrackIndex(extractor)
            if (idx >= 0) extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME) else null
        } catch (_: Exception) {
            null
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    fun isMp3Mime(mime: String?): Boolean = mime.equals("audio/mpeg", ignoreCase = true)

    fun isAacMime(mime: String?): Boolean = mime.equals("audio/mp4a-latm", ignoreCase = true)

    // =========================================================================
    // 2. INSTANT LOSSLESS STREAM-COPY FAST PATHS (MP3 & M4A < 0.5 SEC)
    // =========================================================================

    suspend fun streamCopyMp3Ranges(
        context: Context,
        uri: Uri,
        rangesMs: List<Pair<Long, Long>>,
        outFile: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val trackIdx = findAudioTrackIndex(extractor)
            if (trackIdx < 0) return@withContext false
            val fmt = extractor.getTrackFormat(trackIdx)
            if (!isMp3Mime(fmt.getString(MediaFormat.KEY_MIME))) return@withContext false
            extractor.selectTrack(trackIdx)

            val bufSize = preferredPacketBufferSize(fmt)
            val packetBuf = ByteBuffer.allocate(bufSize)
            val rawBytes = ByteArray(bufSize)
            val totalSpanMs = rangesMs.sumOf { (it.second - it.first).coerceAtLeast(1L) }.coerceAtLeast(1L)
            var doneMs = 0L
            var writtenAny = false
            var lastProgressEmit = 0f

            BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
                for ((startMs, endMs) in rangesMs) {
                    if (endMs <= startMs) continue
                    val startUs = startMs.coerceAtLeast(0L) * 1000L
                    val endUs = endMs * 1000L
                    extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                    while (true) {
                        coroutineContext.ensureActive()
                        packetBuf.clear()
                        val sampleSize = extractor.readSampleData(packetBuf, 0)
                        if (sampleSize < 0) break
                        val ptsUs = extractor.sampleTime
                        if (ptsUs > endUs) break
                        if (ptsUs >= startUs - 30_000L) {
                            packetBuf.position(0)
                            packetBuf.get(rawBytes, 0, sampleSize)
                            out.write(rawBytes, 0, sampleSize)
                            writtenAny = true
                        }
                        val localMs = ((ptsUs - startUs) / 1000L).coerceIn(0L, endMs - startMs)
                        val p = ((doneMs + localMs).toFloat() / totalSpanMs.toFloat()).coerceIn(0f, 1f)
                        if (p - lastProgressEmit >= 0.02f || p >= 0.99f) {
                            lastProgressEmit = p
                            onProgress(p)
                        }
                        if (!extractor.advance()) break
                    }
                    doneMs += (endMs - startMs)
                }
                out.flush()
            }
            if (writtenAny) onProgress(1f)
            writtenAny
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            false
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    suspend fun streamMergeMp3Items(
        context: Context,
        items: List<StudioMergeItem>,
        outFile: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext false
        var packetBuf = ByteBuffer.allocate(MIN_PACKET_BUF_BYTES)
        var rawBytes = ByteArray(MIN_PACKET_BUF_BYTES)
        var writtenAny = false
        var lastProgressEmit = 0f

        try {
            BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
                items.forEachIndexed { idx, item ->
                    val extractor = MediaExtractor()
                    try {
                        extractor.setDataSource(context, item.song.uri, null)
                        val trackIdx = findAudioTrackIndex(extractor)
                        if (trackIdx < 0) return@withContext false
                        val fmt = extractor.getTrackFormat(trackIdx)
                        if (!isMp3Mime(fmt.getString(MediaFormat.KEY_MIME))) return@withContext false
                        extractor.selectTrack(trackIdx)

                        val neededSize = preferredPacketBufferSize(fmt)
                        if (neededSize > packetBuf.capacity()) {
                            packetBuf = ByteBuffer.allocate(neededSize)
                            rawBytes = ByteArray(neededSize)
                        }

                        val startUs = item.startMs.coerceAtLeast(0L) * 1000L
                        val endUs = item.endMs * 1000L
                        val spanUs = (endUs - startUs).coerceAtLeast(1L)
                        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                        while (true) {
                            coroutineContext.ensureActive()
                            packetBuf.clear()
                            val sampleSize = extractor.readSampleData(packetBuf, 0)
                            if (sampleSize < 0) break
                            val ptsUs = extractor.sampleTime
                            if (ptsUs > endUs) break
                            if (ptsUs >= startUs - 30_000L) {
                                packetBuf.position(0)
                                packetBuf.get(rawBytes, 0, sampleSize)
                                out.write(rawBytes, 0, sampleSize)
                                writtenAny = true
                            }
                            val frac = ((ptsUs - startUs).toFloat() / spanUs.toFloat()).coerceIn(0f, 1f)
                            val p = ((idx + frac) / items.size.toFloat()).coerceIn(0f, 1f)
                            if (p - lastProgressEmit >= 0.02f || p >= 0.99f) {
                                lastProgressEmit = p
                                onProgress(p)
                            }
                            if (!extractor.advance()) break
                        }
                    } finally {
                        try { extractor.release() } catch (_: Exception) {}
                    }
                }
                out.flush()
            }
            if (writtenAny) onProgress(1f)
            writtenAny
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            false
        }
    }

    suspend fun streamCopyM4aTrim(
        context: Context,
        uri: Uri,
        startMs: Long,
        endMs: Long,
        outFile: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            extractor.setDataSource(context, uri, null)
            val trackIdx = findAudioTrackIndex(extractor)
            if (trackIdx < 0) return@withContext false
            val fmt = extractor.getTrackFormat(trackIdx)
            if (!isAacMime(fmt.getString(MediaFormat.KEY_MIME))) return@withContext false
            extractor.selectTrack(trackIdx)

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrack = muxer.addTrack(fmt)
            muxer.start()
            muxerStarted = true

            val startUs = startMs.coerceAtLeast(0L) * 1000L
            val endUs = endMs * 1000L
            val spanUs = (endUs - startUs).coerceAtLeast(1L)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val buf = ByteBuffer.allocate(preferredPacketBufferSize(fmt))
            val info = MediaCodec.BufferInfo()
            var basePtsUs = -1L
            var writtenAny = false
            var lastProgressEmit = 0f

            while (true) {
                coroutineContext.ensureActive()
                buf.clear()
                val sampleSize = extractor.readSampleData(buf, 0)
                if (sampleSize < 0) break
                val ptsUs = extractor.sampleTime
                if (ptsUs > endUs) break
                if (ptsUs >= startUs - 30_000L) {
                    if (basePtsUs < 0L) basePtsUs = ptsUs
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = (ptsUs - basePtsUs).coerceAtLeast(0L)
                    // Map MediaExtractor flags cleanly so SAMPLE_FLAG_PARTIAL_FRAME never becomes BUFFER_FLAG_END_OF_STREAM
                    info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(outTrack, buf, info)
                    writtenAny = true
                }
                val p = ((ptsUs - startUs).toFloat() / spanUs.toFloat()).coerceIn(0f, 1f)
                if (p - lastProgressEmit >= 0.02f || p >= 0.99f) {
                    lastProgressEmit = p
                    onProgress(p)
                }
                if (!extractor.advance()) break
            }
            if (writtenAny) onProgress(1f)
            writtenAny
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            false
        } finally {
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    // =========================================================================
    // 3. FAST BULK PCM DECODER TO STEREO 44.1 kHz FLOAT PCM (ZERO CHUNK CHURN)
    // =========================================================================

    suspend fun decodeToStereoFloatPcm(
        context: Context,
        uri: Uri,
        targetSampleRate: Int = STUDIO_SAMPLE_RATE,
        startMs: Long = 0L,
        endMs: Long = Long.MAX_VALUE,
        onProgress: (Float) -> Unit = {}
    ): FloatArray = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)
            val audioTrackIdx = findAudioTrackIndex(extractor)
            if (audioTrackIdx < 0) return@withContext FloatArray(0)

            extractor.selectTrack(audioTrackIdx)
            val format = extractor.getTrackFormat(audioTrackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext FloatArray(0)
            var srcSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                targetSampleRate
            }
            var srcChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                2
            }
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                180_000_000L
            }

            val startUs = (startMs.coerceAtLeast(0L)) * 1000L
            val endUs = if (endMs == Long.MAX_VALUE) Long.MAX_VALUE else endMs * 1000L
            val spanUs = ((if (endUs == Long.MAX_VALUE) durationUs else min(endUs, durationUs)) - startUs).coerceAtLeast(1L)

            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val estFrames = ((spanUs / 1_000_000.0) * targetSampleRate).toInt().coerceIn(44100, targetSampleRate * 600)
            val outBuffer = DynamicFloatBuffer(estFrames * 2)
            val bufferInfo = MediaCodec.BufferInfo()
            var isInputEos = false
            var isOutputEos = false
            var emptyAfterEos = 0
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var scratchStereo = FloatArray(16384)
            var lastProgressEmit = 0f

            while (!isOutputEos) {
                coroutineContext.ensureActive()

                if (!isInputEos) {
                    val inIdx = codec.dequeueInputBuffer(1_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            val sampleTime = extractor.sampleTime
                            if (sampleSize < 0 || (endUs != Long.MAX_VALUE && sampleTime > endUs + 200_000L)) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                isInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 1_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        emptyAfterEos = 0
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIdx >= 0 -> {
                        emptyAfterEos = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val chunkPtsUs = bufferInfo.presentationTimeUs
                            if (chunkPtsUs >= startUs - 50_000L && (endUs == Long.MAX_VALUE || chunkPtsUs <= endUs)) {
                                val stereoLen = readBufferToStereoFloatsInto(
                                    buf = outBuf,
                                    offset = bufferInfo.offset,
                                    sizeBytes = bufferInfo.size,
                                    channels = srcChannels,
                                    pcmEncoding = pcmEncoding,
                                    scratchStereo = scratchStereo
                                ) { newArr -> scratchStereo = newArr }

                                val chunkArr: FloatArray
                                val chunkLen: Int
                                if (srcSampleRate != targetSampleRate && srcSampleRate > 0) {
                                    chunkArr = resampleStereoSlice(scratchStereo, stereoLen, srcSampleRate, targetSampleRate)
                                    chunkLen = chunkArr.size
                                } else {
                                    chunkArr = scratchStereo
                                    chunkLen = stereoLen
                                }

                                val chunkFrames = chunkLen / 2
                                val chunkDurationUs = (chunkFrames.toDouble() / targetSampleRate.toDouble() * 1_000_000.0).toLong()
                                val trimLeadingFrames = if (chunkPtsUs < startUs) {
                                    (((startUs - chunkPtsUs).toDouble() / 1_000_000.0) * targetSampleRate).toInt()
                                        .coerceIn(0, chunkFrames)
                                } else 0

                                val trimTrailingFrames = if (endUs != Long.MAX_VALUE && chunkPtsUs + chunkDurationUs > endUs) {
                                    (((chunkPtsUs + chunkDurationUs - endUs).toDouble() / 1_000_000.0) * targetSampleRate).toInt()
                                        .coerceIn(0, chunkFrames)
                                } else 0

                                val keepStart = trimLeadingFrames * 2
                                val keepLen = (chunkLen - trimTrailingFrames * 2 - keepStart).coerceAtLeast(0)
                                if (keepLen > 0) {
                                    outBuffer.appendArray(chunkArr, keepStart, keepLen)
                                }
                            }
                            val progress = ((chunkPtsUs - startUs).toFloat() / spanUs.toFloat()).coerceIn(0f, 1f)
                            if (progress - lastProgressEmit >= 0.02f || progress >= 0.99f) {
                                lastProgressEmit = progress
                                onProgress(progress)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            isOutputEos = true
                        }
                    }
                    else -> {
                        if (isInputEos && ++emptyAfterEos >= MAX_EOS_EMPTY_POLLS) {
                            isOutputEos = true
                        }
                    }
                }
            }
            onProgress(1f)
            outBuffer.toTrimmedArray()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            FloatArray(0)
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

    private inline fun readBufferToStereoFloatsInto(
        buf: ByteBuffer,
        offset: Int,
        sizeBytes: Int,
        channels: Int,
        pcmEncoding: Int,
        scratchStereo: FloatArray,
        onResizeStereo: (FloatArray) -> Unit
    ): Int {
        val basePos = offset.coerceAtLeast(0)
        val availBytes = (buf.capacity() - basePos).coerceAtMost(sizeBytes).coerceAtLeast(0)
        val safeChannels = channels.coerceAtLeast(1)
        buf.order(ByteOrder.LITTLE_ENDIAN)

        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val totalFrames = availBytes / (4 * safeChannels)
            val needed = totalFrames * 2
            var stereo = scratchStereo
            if (stereo.size < needed) {
                stereo = FloatArray(needed)
                onResizeStereo(stereo)
            }
            for (f in 0 until totalFrames) {
                val frameBytePos = basePos + f * safeChannels * 4
                val rawL = buf.getFloat(frameBytePos)
                val rawR = if (safeChannels >= 2) buf.getFloat(frameBytePos + 4) else rawL
                stereo[f * 2] = if (rawL.isFinite()) rawL else 0f
                stereo[f * 2 + 1] = if (rawR.isFinite()) rawR else 0f
            }
            return needed
        }

        val totalShorts = availBytes ushr 1
        val inv = 1f / 32768f
        if (safeChannels == 2) {
            val alignedShorts = totalShorts and 1.inv()
            var stereo = scratchStereo
            if (stereo.size < alignedShorts) {
                stereo = FloatArray(alignedShorts)
                onResizeStereo(stereo)
            }
            for (i in 0 until alignedShorts) {
                stereo[i] = buf.getShort(basePos + (i shl 1)) * inv
            }
            return alignedShorts
        }

        val totalFrames = totalShorts / safeChannels
        val needed = totalFrames * 2
        var stereo = scratchStereo
        if (stereo.size < needed) {
            stereo = FloatArray(needed)
            onResizeStereo(stereo)
        }
        for (f in 0 until totalFrames) {
            val baseSample = f * safeChannels
            val l = buf.getShort(basePos + (baseSample shl 1)) * inv
            val r = if (safeChannels >= 2) buf.getShort(basePos + ((baseSample + 1) shl 1)) * inv else l
            stereo[f * 2] = l
            stereo[f * 2 + 1] = r
        }
        return needed
    }

    private fun resampleStereoSlice(input: FloatArray, inputLen: Int, srcRate: Int, dstRate: Int): FloatArray {
        val safeLen = inputLen.coerceIn(0, input.size)
        if (safeLen < 2 || srcRate == dstRate || srcRate <= 0 || dstRate <= 0) {
            return if (safeLen == input.size) input else input.copyOf(safeLen)
        }
        val srcFrames = safeLen / 2
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val dstFrames = (srcFrames / ratio).roundToInt().coerceAtLeast(1)
        val output = FloatArray(dstFrames * 2)

        for (i in 0 until dstFrames) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceAtMost(srcFrames - 1)
            val frac = (srcPos - idx0).toFloat()
            output[i * 2] = input[idx0 * 2] * (1f - frac) + input[idx1 * 2] * frac
            output[i * 2 + 1] = input[idx0 * 2 + 1] * (1f - frac) + input[idx1 * 2 + 1] * frac
        }
        return output
    }

    fun resampleStereo(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        return resampleStereoSlice(input, input.size, srcRate, dstRate)
    }

    // =========================================================================
    // 4. STUDIO DSP CHAIN (CUT, INSERT, REVERSE, FADE, TEMPO/PITCH, EQ, REVERB)
    // =========================================================================

    fun removeMiddleWithMicroCrossfade(
        fullPcm: FloatArray,
        sampleRate: Int,
        cutStartMs: Long,
        cutEndMs: Long
    ): FloatArray {
        val totalFrames = fullPcm.size / 2
        val startFrame = ((cutStartMs / 1000.0) * sampleRate).toInt().coerceIn(0, totalFrames)
        val endFrame = ((cutEndMs / 1000.0) * sampleRate).toInt().coerceIn(startFrame, totalFrames)
        val headFrames = startFrame
        val tailFrames = totalFrames - endFrame
        if (headFrames + tailFrames <= 0) return FloatArray(0)

        val xfadeFrames = min((sampleRate * 0.015f).toInt(), min(headFrames, tailFrames))
        val outFrames = headFrames + tailFrames - xfadeFrames
        val out = FloatArray(outFrames * 2)

        val headPlainEnd = headFrames - xfadeFrames
        if (headPlainEnd > 0) {
            System.arraycopy(fullPcm, 0, out, 0, headPlainEnd * 2)
        }
        for (i in 0 until xfadeFrames) {
            val t = i.toFloat() / xfadeFrames.coerceAtLeast(1).toFloat()
            val hIdx = (headPlainEnd + i) * 2
            val tIdx = (endFrame + i) * 2
            val oIdx = (headPlainEnd + i) * 2
            out[oIdx] = fullPcm[hIdx] * (1f - t) + fullPcm[tIdx] * t
            out[oIdx + 1] = fullPcm[hIdx + 1] * (1f - t) + fullPcm[tIdx + 1] * t
        }
        val tailRemaining = tailFrames - xfadeFrames
        if (tailRemaining > 0) {
            System.arraycopy(
                fullPcm,
                (endFrame + xfadeFrames) * 2,
                out,
                (headPlainEnd + xfadeFrames) * 2,
                tailRemaining * 2
            )
        }
        return out
    }

    fun generateSilencePcm(durationMs: Long, sampleRate: Int = STUDIO_SAMPLE_RATE): FloatArray {
        val frames = ((durationMs.coerceAtLeast(10L) / 1000.0) * sampleRate).toInt()
        return FloatArray(frames * 2)
    }

    fun insertPcmAtTimestamp(
        basePcm: FloatArray,
        insertPcm: FloatArray,
        timestampMs: Long,
        spliceMode: Boolean,
        sampleRate: Int = STUDIO_SAMPLE_RATE
    ): FloatArray {
        val baseFrames = basePcm.size / 2
        val insertFrames = insertPcm.size / 2
        val insertFrame = ((timestampMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt().coerceIn(0, baseFrames)

        return if (spliceMode) {
            val out = FloatArray((baseFrames + insertFrames) * 2)
            System.arraycopy(basePcm, 0, out, 0, insertFrame * 2)
            System.arraycopy(insertPcm, 0, out, insertFrame * 2, insertFrames * 2)
            val tail = baseFrames - insertFrame
            if (tail > 0) {
                System.arraycopy(basePcm, insertFrame * 2, out, (insertFrame + insertFrames) * 2, tail * 2)
            }
            out
        } else {
            val outFrames = max(baseFrames, insertFrame + insertFrames)
            val out = FloatArray(outFrames * 2)
            System.arraycopy(basePcm, 0, out, 0, basePcm.size)
            for (i in 0 until insertFrames) {
                val dst = (insertFrame + i) * 2
                out[dst] = softClipStudio(out[dst] + insertPcm[i * 2])
                out[dst + 1] = softClipStudio(out[dst + 1] + insertPcm[i * 2 + 1])
            }
            out
        }
    }

    fun applyFullFxChain(
        inputPcm: FloatArray,
        fx: StudioFxConfig,
        sampleRate: Int = STUDIO_SAMPLE_RATE
    ): FloatArray {
        if (inputPcm.isEmpty() || !fx.hasAnyProcessing()) return inputPcm
        var pcm = inputPcm.copyOf()

        if (fx.reverseAudio) {
            reverseStereoInPlace(pcm)
        }

        val voicePitchShift = when (fx.voicePreset) {
            StudioVoicePreset.DEEP -> -5f
            StudioVoicePreset.CHIPMUNK -> 7f
            else -> 0f
        }
        val totalPitch = (fx.pitchSemitones + voicePitchShift).coerceIn(-12f, 12f)
        val tempo = fx.tempo.coerceIn(0.5f, 2.0f)

        if (abs(tempo - 1.0f) > 0.01f || abs(totalPitch) > 0.05f) {
            pcm = applyTempoAndPitch(pcm, sampleRate, tempo, totalPitch)
        }

        if (fx.eqPreset != StudioEqPreset.FLAT) {
            applyThreeBandEqInPlace(pcm, sampleRate, fx.eqPreset)
        }

        if (fx.voicePreset == StudioVoicePreset.RADIO ||
            fx.voicePreset == StudioVoicePreset.TELEPHONE ||
            fx.voicePreset == StudioVoicePreset.ROBOT
        ) {
            applyVoiceFilterInPlace(pcm, sampleRate, fx.voicePreset)
        }

        if (fx.channelMode != StudioChannelMode.ORIGINAL || abs(fx.pan) > 0.01f) {
            applyChannelAndPanInPlace(pcm, fx.channelMode, fx.pan)
        }

        if (fx.reverbPreset != StudioReverbPreset.NONE && fx.reverbWet > 0.01f) {
            applySchroederReverbInPlace(pcm, sampleRate, fx.reverbPreset, fx.reverbWet.coerceIn(0f, 0.85f))
        }

        if (fx.fadeInSec > 0.01f || fx.fadeOutSec > 0.01f) {
            applyFadeInPlace(pcm, sampleRate, fx.fadeInSec, fx.fadeOutSec, fx.fadeCurve)
        }

        applyGainNormalizeAndLimitInPlace(pcm, fx.gainMultiplier, fx.autoNormalize)
        return pcm
    }

    private fun reverseStereoInPlace(pcm: FloatArray) {
        val frames = pcm.size / 2
        var l = 0
        var r = frames - 1
        while (l < r) {
            val l0 = pcm[l * 2]
            val l1 = pcm[l * 2 + 1]
            pcm[l * 2] = pcm[r * 2]
            pcm[l * 2 + 1] = pcm[r * 2 + 1]
            pcm[r * 2] = l0
            pcm[r * 2 + 1] = l1
            l++
            r--
        }
    }

    private fun applyFadeInPlace(
        pcm: FloatArray,
        sampleRate: Int,
        fadeInSec: Float,
        fadeOutSec: Float,
        curve: StudioFadeCurve
    ) {
        val frames = pcm.size / 2
        val inFrames = (fadeInSec * sampleRate).toInt().coerceIn(0, frames)
        val outFrames = (fadeOutSec * sampleRate).toInt().coerceIn(0, frames)

        for (i in 0 until inFrames) {
            val t = i.toFloat() / inFrames.coerceAtLeast(1).toFloat()
            val gain = if (curve == StudioFadeCurve.SMOOTH_S) (0.5f - 0.5f * cos(t * PI).toFloat()) else t
            pcm[i * 2] *= gain
            pcm[i * 2 + 1] *= gain
        }

        val outStart = (frames - outFrames).coerceAtLeast(0)
        for (i in 0 until outFrames) {
            val t = 1f - (i.toFloat() / outFrames.coerceAtLeast(1).toFloat())
            val gain = if (curve == StudioFadeCurve.SMOOTH_S) (0.5f - 0.5f * cos(t * PI).toFloat()) else t
            val idx = (outStart + i) * 2
            pcm[idx] *= gain
            pcm[idx + 1] *= gain
        }
    }

    private fun applyTempoAndPitch(
        pcm: FloatArray,
        sampleRate: Int,
        tempo: Float,
        pitchSemitones: Float
    ): FloatArray {
        val pitchFactor = 2.0.pow(pitchSemitones / 12.0)
        val stretchSpeed = (tempo.toDouble() / pitchFactor).coerceIn(0.25, 4.0)
        val stretched = if (abs(stretchSpeed - 1.0) > 0.005) {
            olaTimeStretch(pcm, sampleRate, stretchSpeed)
        } else {
            pcm
        }

        return if (abs(pitchFactor - 1.0) > 0.005) {
            val virtualRate = (sampleRate * pitchFactor).roundToInt().coerceIn(8000, 192000)
            resampleStereo(stretched, virtualRate, sampleRate)
        } else {
            stretched
        }
    }

    private fun olaTimeStretch(input: FloatArray, sampleRate: Int, speedFactor: Double): FloatArray {
        val srcFrames = input.size / 2
        val windowFrames = (sampleRate * 0.040).toInt().coerceIn(512, 2048)
        val synthesisHop = windowFrames / 2
        val analysisHop = (synthesisHop * speedFactor).roundToInt().coerceAtLeast(1)

        if (srcFrames <= windowFrames) return input
        val numWindows = ((srcFrames - windowFrames) / analysisHop) + 1
        val outFrames = (numWindows - 1) * synthesisHop + windowFrames
        val out = FloatArray(outFrames * 2)
        val norm = FloatArray(outFrames)

        val hann = FloatArray(windowFrames) { n ->
            (0.5 * (1.0 - cos(2.0 * PI * n / (windowFrames - 1)))).toFloat()
        }

        for (w in 0 until numWindows) {
            val inStart = w * analysisHop
            val outStart = w * synthesisHop
            for (n in 0 until windowFrames) {
                val srcF = inStart + n
                val dstF = outStart + n
                if (srcF < srcFrames && dstF < outFrames) {
                    val win = hann[n]
                    out[dstF * 2] += input[srcF * 2] * win
                    out[dstF * 2 + 1] += input[srcF * 2 + 1] * win
                    norm[dstF] += win
                }
            }
        }

        for (f in 0 until outFrames) {
            val d = norm[f]
            if (d > 0.001f) {
                out[f * 2] /= d
                out[f * 2 + 1] /= d
            }
        }
        return out
    }

    private fun applyChannelAndPanInPlace(pcm: FloatArray, mode: StudioChannelMode, pan: Float) {
        val frames = pcm.size / 2
        val clampedPan = pan.coerceIn(-1f, 1f)
        val leftGain = if (clampedPan > 0f) 1f - clampedPan else 1f
        val rightGain = if (clampedPan < 0f) 1f + clampedPan else 1f

        for (i in 0 until frames) {
            var l = pcm[i * 2]
            var r = pcm[i * 2 + 1]
            when (mode) {
                StudioChannelMode.MONO -> {
                    val m = (l + r) * 0.5f
                    l = m
                    r = m
                }
                StudioChannelMode.STEREO_WIDE -> {
                    val mid = (l + r) * 0.5f
                    val side = (l - r) * 0.5f * 1.45f
                    l = mid + side
                    r = mid - side
                }
                StudioChannelMode.ORIGINAL -> {}
            }
            pcm[i * 2] = l * leftGain
            pcm[i * 2 + 1] = r * rightGain
        }
    }

    private fun applyThreeBandEqInPlace(pcm: FloatArray, sampleRate: Int, preset: StudioEqPreset) {
        if (abs(preset.lowDb) > 0.1f) {
            applyBiquadPeakingInPlace(pcm, sampleRate, 110f, 0.7f, preset.lowDb)
        }
        if (abs(preset.midDb) > 0.1f) {
            applyBiquadPeakingInPlace(pcm, sampleRate, 1200f, 0.9f, preset.midDb)
        }
        if (abs(preset.highDb) > 0.1f) {
            applyBiquadPeakingInPlace(pcm, sampleRate, 8500f, 0.7f, preset.highDb)
        }
    }

    private fun applyBiquadPeakingInPlace(
        pcm: FloatArray,
        sampleRate: Int,
        freqHz: Float,
        q: Float,
        gainDb: Float
    ) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRate
        val alpha = sin(w0) / (2.0 * q)
        val cosW0 = cos(w0)

        val b0 = (1.0 + alpha * a)
        val b1 = (-2.0 * cosW0)
        val b2 = (1.0 - alpha * a)
        val a0 = (1.0 + alpha / a)
        val a1 = (-2.0 * cosW0)
        val a2 = (1.0 - alpha / a)

        val nb0 = (b0 / a0).toFloat()
        val nb1 = (b1 / a0).toFloat()
        val nb2 = (b2 / a0).toFloat()
        val na1 = (a1 / a0).toFloat()
        val na2 = (a2 / a0).toFloat()

        var x1L = 0f; var x2L = 0f; var y1L = 0f; var y2L = 0f
        var x1R = 0f; var x2R = 0f; var y1R = 0f; var y2R = 0f
        val frames = pcm.size / 2

        for (i in 0 until frames) {
            val rawInL = pcm[i * 2]
            val inL = if (abs(rawInL) < 1e-18f || !rawInL.isFinite()) 0f else rawInL
            val rawOutL = nb0 * inL + nb1 * x1L + nb2 * x2L - na1 * y1L - na2 * y2L
            val outL = if (!rawOutL.isFinite() || abs(rawOutL) < 1e-18f) 0f else rawOutL
            x2L = x1L; x1L = inL; y2L = y1L; y1L = outL
            pcm[i * 2] = outL

            val rawInR = pcm[i * 2 + 1]
            val inR = if (abs(rawInR) < 1e-18f || !rawInR.isFinite()) 0f else rawInR
            val rawOutR = nb0 * inR + nb1 * x1R + nb2 * x2R - na1 * y1R - na2 * y2R
            val outR = if (!rawOutR.isFinite() || abs(rawOutR) < 1e-18f) 0f else rawOutR
            x2R = x1R; x1R = inR; y2R = y1R; y1R = outR
            pcm[i * 2 + 1] = outR
        }
    }

    private fun applyVoiceFilterInPlace(pcm: FloatArray, sampleRate: Int, preset: StudioVoicePreset) {
        val frames = pcm.size / 2
        when (preset) {
            StudioVoicePreset.TELEPHONE -> {
                applyBiquadPeakingInPlace(pcm, sampleRate, 200f, 0.7f, -14f)
                applyBiquadPeakingInPlace(pcm, sampleRate, 1600f, 1.1f, 7f)
                applyBiquadPeakingInPlace(pcm, sampleRate, 6000f, 0.7f, -14f)
            }
            StudioVoicePreset.RADIO -> {
                applyBiquadPeakingInPlace(pcm, sampleRate, 140f, 0.7f, -9f)
                applyBiquadPeakingInPlace(pcm, sampleRate, 2400f, 1.0f, 5f)
                for (i in 0 until frames) {
                    pcm[i * 2] = fastStudioTanh(pcm[i * 2] * 1.45f)
                    pcm[i * 2 + 1] = fastStudioTanh(pcm[i * 2 + 1] * 1.45f)
                }
            }
            StudioVoicePreset.ROBOT -> {
                // Trig-free unit-circle phasor for 55 Hz ring modulation (periodic renormalization prevents drift)
                val modFreq = 55.0
                val phaseInc = (2.0 * PI * modFreq) / sampleRate.coerceAtLeast(8000)
                val cosInc = cos(phaseInc)
                val sinInc = sin(phaseInc)
                var pCos = 1.0
                var pSin = 0.0
                for (i in 0 until frames) {
                    val mod = 0.45f + 0.55f * pSin.toFloat()
                    pcm[i * 2] *= mod
                    pcm[i * 2 + 1] *= mod
                    val nextCos = pCos * cosInc - pSin * sinInc
                    val nextSin = pSin * cosInc + pCos * sinInc
                    pCos = nextCos
                    pSin = nextSin
                    if ((i and 0x3FFF) == 0x3FFF) {
                        val invMag = 1.0 / sqrt(pCos * pCos + pSin * pSin).coerceAtLeast(1e-9)
                        pCos *= invMag
                        pSin *= invMag
                    }
                }
            }
            else -> {}
        }
    }

    private fun applySchroederReverbInPlace(
        pcm: FloatArray,
        sampleRate: Int,
        preset: StudioReverbPreset,
        wetMix: Float
    ) {
        val scale = sampleRate / 44100f
        val combDelaysL = intArrayOf(
            (1116 * scale).toInt(),
            (1188 * scale).toInt(),
            (1277 * scale).toInt(),
            (1356 * scale).toInt()
        )
        val combDelaysR = intArrayOf(
            (1139 * scale).toInt(),
            (1211 * scale).toInt(),
            (1300 * scale).toInt(),
            (1379 * scale).toInt()
        )

        val combsL = Array(4) { FloatArray(combDelaysL[it].coerceAtLeast(64)) }
        val combsR = Array(4) { FloatArray(combDelaysR[it].coerceAtLeast(64)) }
        val idxL = IntArray(4)
        val idxR = IntArray(4)
        val lpL = FloatArray(4)
        val lpR = FloatArray(4)

        val fb = preset.roomFeedback
        val damp = preset.damping
        val dry = 1f - (wetMix * 0.45f)
        val frames = pcm.size / 2

        for (f in 0 until frames) {
            val inL = pcm[f * 2]
            val inR = pcm[f * 2 + 1]
            val monoIn = (inL + inR) * 0.5f

            var accL = 0f
            var accR = 0f

            for (c in 0 until 4) {
                val bufL = combsL[c]
                val pL = idxL[c]
                val delayedL = bufL[pL]
                val nextLpL = delayedL * (1f - damp) + lpL[c] * damp
                lpL[c] = if (abs(nextLpL) < 1e-18f || !nextLpL.isFinite()) 0f else nextLpL
                bufL[pL] = monoIn + lpL[c] * fb
                idxL[c] = if (pL + 1 >= bufL.size) 0 else pL + 1
                accL += delayedL

                val bufR = combsR[c]
                val pR = idxR[c]
                val delayedR = bufR[pR]
                val nextLpR = delayedR * (1f - damp) + lpR[c] * damp
                lpR[c] = if (abs(nextLpR) < 1e-18f || !nextLpR.isFinite()) 0f else nextLpR
                bufR[pR] = monoIn + lpR[c] * fb
                idxR[c] = if (pR + 1 >= bufR.size) 0 else pR + 1
                accR += delayedR
            }

            pcm[f * 2] = inL * dry + (accL * 0.25f) * wetMix
            pcm[f * 2 + 1] = inR * dry + (accR * 0.25f) * wetMix
        }
    }

    private fun applyGainNormalizeAndLimitInPlace(
        pcm: FloatArray,
        gainMultiplier: Float,
        autoNormalize: Boolean
    ) {
        var normScale = 1.0f
        if (autoNormalize) {
            var peak = 0.0001f
            for (s in pcm) {
                val a = abs(s)
                if (a > peak) peak = a
            }
            normScale = (0.89f / peak).coerceIn(0.25f, 4.0f)
        }

        val totalGain = (gainMultiplier * normScale).coerceIn(0f, 6.0f)
        val applyGain = abs(totalGain - 1.0f) >= 0.001f
        for (i in pcm.indices) {
            val raw = pcm[i]
            val v = if (!raw.isFinite()) 0f else if (applyGain) raw * totalGain else raw
            pcm[i] = softClipStudio(v)
        }
    }

    // =========================================================================
    // 5. SINGLE-ALLOCATION MERGER & DUAL-TRACK MIXER
    // =========================================================================

    fun mergePcmTracks(
        tracks: List<FloatArray>,
        sampleRate: Int,
        transition: StudioMergeTransition,
        transitionSec: Float
    ): FloatArray {
        val valid = tracks.filter { it.isNotEmpty() }
        if (valid.isEmpty()) return FloatArray(0)
        if (valid.size == 1) return valid.first()

        val transFrames = (transitionSec.coerceIn(0f, 10f) * sampleRate).toInt()

        return when (transition) {
            StudioMergeTransition.GAPLESS -> {
                val totalSamples = valid.sumOf { it.size }
                val out = FloatArray(totalSamples)
                var writePos = 0
                for (track in valid) {
                    System.arraycopy(track, 0, out, writePos, track.size)
                    writePos += track.size
                }
                out
            }

            StudioMergeTransition.SILENCE_GAP -> {
                val gapSamples = transFrames * 2
                val totalSamples = valid.sumOf { it.size } + (valid.size - 1) * gapSamples
                val out = FloatArray(totalSamples)
                var writePos = 0
                for (idx in valid.indices) {
                    val track = valid[idx]
                    System.arraycopy(track, 0, out, writePos, track.size)
                    writePos += track.size
                    if (idx < valid.lastIndex) writePos += gapSamples
                }
                out
            }

            StudioMergeTransition.CROSSFADE -> {
                val overlaps = IntArray(valid.size)
                var totalFrames = valid[0].size / 2
                for (idx in 1 until valid.size) {
                    val f2 = valid[idx].size / 2
                    val ov = min(transFrames, min(totalFrames, f2))
                    overlaps[idx] = ov
                    totalFrames += (f2 - ov)
                }

                val out = FloatArray(totalFrames * 2)
                val first = valid[0]
                System.arraycopy(first, 0, out, 0, first.size)
                var curFrames = first.size / 2

                for (idx in 1 until valid.size) {
                    val next = valid[idx]
                    val f2 = next.size / 2
                    val overlap = overlaps[idx]
                    val overlapStart = curFrames - overlap

                    for (i in 0 until overlap) {
                        val t = i.toFloat() / overlap.coerceAtLeast(1).toFloat()
                        val gOut = cos(t * PI * 0.5).toFloat()
                        val gIn = sin(t * PI * 0.5).toFloat()
                        val oIdx = (overlapStart + i) * 2
                        val nIdx = i * 2
                        out[oIdx] = out[oIdx] * gOut + next[nIdx] * gIn
                        out[oIdx + 1] = out[oIdx + 1] * gOut + next[nIdx + 1] * gIn
                    }

                    val tail2 = f2 - overlap
                    if (tail2 > 0) {
                        System.arraycopy(next, overlap * 2, out, curFrames * 2, tail2 * 2)
                    }
                    curFrames += tail2
                }
                out
            }
        }
    }

    fun mixTwoPcmTracks(
        base: FloatArray,
        baseVolume: Float,
        overlay: FloatArray,
        overlayVolume: Float,
        offsetMs: Long,
        sampleRate: Int = STUDIO_SAMPLE_RATE
    ): FloatArray {
        val baseFrames = base.size / 2
        val overlayFrames = overlay.size / 2
        val offsetFrames = ((offsetMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt()
        val outFrames = max(baseFrames, offsetFrames + overlayFrames)
        val out = FloatArray(outFrames * 2)

        for (i in 0 until baseFrames) {
            out[i * 2] = base[i * 2] * baseVolume
            out[i * 2 + 1] = base[i * 2 + 1] * baseVolume
        }
        for (i in 0 until overlayFrames) {
            val dst = (offsetFrames + i) * 2
            val l = out[dst] + overlay[i * 2] * overlayVolume
            val r = out[dst + 1] + overlay[i * 2 + 1] * overlayVolume
            out[dst] = softClipStudio(l)
            out[dst + 1] = softClipStudio(r)
        }
        return out
    }

    // =========================================================================
    // 6. FAST BULK M4A (AAC) & WAV (LOSSLESS) ENCODERS
    // =========================================================================

    suspend fun encodePcmToM4a(
        pcm: FloatArray,
        sampleRate: Int,
        bitrateKbps: Int,
        outFile: File,
        onProgress: (Float) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, STUDIO_CHANNELS).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps.coerceIn(64, 320) * 1000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
            setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var trackIndex = -1

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val totalSamples = pcm.size
            var sampleOffset = 0
            var inputEos = false
            var outputEos = false
            var emptyAfterEos = 0
            var framesPresented = 0L
            var scratchShorts = ShortArray(16384)
            var lastProgressEmit = 0f

            while (!outputEos) {
                coroutineContext.ensureActive()

                if (!inputEos) {
                    val inIdx = encoder.dequeueInputBuffer(1_000L)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            if (sampleOffset >= totalSamples) {
                                val ptsUs = (framesPresented * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputEos = true
                            } else {
                                val maxShorts = inBuf.capacity() / 2
                                val count = min(maxShorts, totalSamples - sampleOffset)
                                val alignedCount = count - (count % 2)
                                if (scratchShorts.size < alignedCount) {
                                    scratchShorts = ShortArray(alignedCount)
                                }
                                for (i in 0 until alignedCount) {
                                    val clamped = pcm[sampleOffset + i].coerceIn(-1f, 1f)
                                    scratchShorts[i] = (clamped * 32767f).toInt().toShort()
                                }
                                inBuf.asShortBuffer().put(scratchShorts, 0, alignedCount)
                                val ptsUs = (framesPresented * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, alignedCount * 2, ptsUs, 0)
                                sampleOffset += alignedCount
                                framesPresented += (alignedCount / 2)

                                val p = (sampleOffset.toFloat() / totalSamples.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                                if (p - lastProgressEmit >= 0.02f || p >= 0.99f) {
                                    lastProgressEmit = p
                                    onProgress(p)
                                }
                            }
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 1_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        emptyAfterEos = 0
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        emptyAfterEos = 0
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            muxerStarted
                        ) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputEos = true
                        }
                    }
                    else -> {
                        if (inputEos && ++emptyAfterEos >= MAX_EOS_EMPTY_POLLS) {
                            outputEos = true
                        }
                    }
                }
            }
            onProgress(1f)
        } finally {
            try { encoder.stop() } catch (_: Exception) {}
            try { encoder.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer.stop() } catch (_: Exception) {}
            try { muxer.release() } catch (_: Exception) {}
        }
    }

    suspend fun encodePcmToWav(
        pcm: FloatArray,
        sampleRate: Int,
        outFile: File,
        onProgress: (Float) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val dataSizeBytes = (pcm.size.toLong() * 2L).coerceAtMost(Int.MAX_VALUE.toLong() - 44L).toInt()
        val byteRate = sampleRate * STUDIO_CHANNELS * 2

        BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataSizeBytes)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16)
                putShort(1)
                putShort(STUDIO_CHANNELS.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort((STUDIO_CHANNELS * 2).toShort())
                putShort(16)
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataSizeBytes)
            }
            out.write(header.array())

            val chunkSamples = 16384
            val chunkBytes = ByteArray(chunkSamples * 2)
            var offset = 0
            var lastProgressEmit = 0f
            val totalSamples = pcm.size.coerceAtLeast(1)

            while (offset < pcm.size) {
                coroutineContext.ensureActive()
                val n = min(chunkSamples, pcm.size - offset)
                for (i in 0 until n) {
                    val s = (pcm[offset + i].coerceIn(-1f, 1f) * 32767f).toInt()
                    chunkBytes[i * 2] = (s and 0xFF).toByte()
                    chunkBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                }
                out.write(chunkBytes, 0, n * 2)
                offset += n
                val p = (offset.toFloat() / totalSamples.toFloat()).coerceIn(0f, 1f)
                if (p - lastProgressEmit >= 0.02f || p >= 0.99f) {
                    lastProgressEmit = p
                    onProgress(p)
                }
            }
            out.flush()
        }
        onProgress(1f)
    }

    // =========================================================================
    // 7. ORIGINAL ARTWORK & METADATA EMBEDDING + MEDIASTORE EXPORT
    // =========================================================================

    fun extractCoverArtworkBytes(context: Context, song: Song?): ByteArray? {
        if (song == null) return null
        if (!song.customCoverPath.isNullOrBlank()) {
            val f = File(song.customCoverPath)
            if (f.exists() && f.canRead()) {
                try { return f.readBytes() } catch (_: Exception) {}
            }
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, song.uri)
            retriever.embeddedPicture
        } catch (_: Exception) {
            try {
                if (song.path.isNotBlank()) {
                    retriever.setDataSource(song.path)
                    retriever.embeddedPicture
                } else null
            } catch (_: Exception) {
                null
            }
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    fun embedTagsAndArtwork(
        context: Context,
        audioFile: File,
        title: String,
        artist: String,
        album: String,
        artworkBytes: ByteArray?
    ) {
        if (!audioFile.exists() || audioFile.extension.equals("wav", ignoreCase = true)) return
        var tempArtFile: File? = null
        try {
            val af = AudioFileIO.read(audioFile)
            val tag = af.tagOrCreateAndSetDefault
            if (title.isNotBlank()) tag.setField(FieldKey.TITLE, title)
            if (artist.isNotBlank()) tag.setField(FieldKey.ARTIST, artist)
            if (album.isNotBlank()) tag.setField(FieldKey.ALBUM, album)

            if (artworkBytes != null && artworkBytes.isNotEmpty()) {
                tempArtFile = File(context.cacheDir, "studio_art_${System.currentTimeMillis()}.jpg")
                tempArtFile.writeBytes(artworkBytes)
                val artwork = ArtworkFactory.createArtworkFromFile(tempArtFile)
                tag.deleteArtworkField()
                tag.setField(artwork)
            }
            af.commit()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
        } finally {
            try { tempArtFile?.delete() } catch (_: Exception) {}
        }
    }

    suspend fun saveToMediaStore(
        context: Context,
        tempFile: File,
        originalTitle: String,
        artist: String,
        album: String,
        format: StudioOutputFormat,
        durationMs: Long,
        isRingtone: Boolean = false
    ): Uri? = withContext(Dispatchers.IO) {
        val cleanName = illegalFileCharsRegex.replace(originalTitle, "_")
            .trim()
            .ifBlank { "Melovish_Edit_${System.currentTimeMillis()}" }
        val fileName = "$cleanName.${format.extension}"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relDir = if (isRingtone) {
                "${Environment.DIRECTORY_RINGTONES}/Melovish Studio"
            } else {
                "${Environment.DIRECTORY_MUSIC}/Melovish Studio"
            }
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.TITLE, originalTitle.ifBlank { cleanName })
                if (artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, artist)
                if (album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, album)
                put(MediaStore.Audio.Media.MIME_TYPE, format.mimeType)
                put(MediaStore.Audio.Media.DURATION, durationMs)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relDir)
                put(MediaStore.Audio.Media.IS_MUSIC, if (isRingtone) 0 else 1)
                put(MediaStore.Audio.Media.IS_RINGTONE, if (isRingtone) 1 else 0)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }

            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val insertedUri = context.contentResolver.insert(collection, values) ?: return@withContext null
            try {
                val outStream = context.contentResolver.openOutputStream(insertedUri)
                    ?: throw IllegalStateException("Failed to open MediaStore output stream")
                outStream.use { out ->
                    FileInputStream(tempFile).use { inp -> inp.copyTo(out) }
                }
                val doneValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(insertedUri, doneValues, null, null)
                insertedUri
            } catch (e: Exception) {
                try { context.contentResolver.delete(insertedUri, null, null) } catch (_: Exception) {}
                if (e is CancellationException) throw e
                null
            }
        } else {
            @Suppress("DEPRECATION")
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (isRingtone) Environment.DIRECTORY_RINGTONES else Environment.DIRECTORY_MUSIC
            )
            val studioDir = File(baseDir, "Melovish Studio").apply { if (!exists()) mkdirs() }
            var destFile = File(studioDir, fileName)
            var suffix = 1
            while (destFile.exists()) {
                destFile = File(studioDir, "${cleanName}_$suffix.${format.extension}")
                suffix++
            }
            tempFile.copyTo(destFile, overwrite = true)

            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DATA, destFile.absolutePath)
                put(MediaStore.Audio.Media.DISPLAY_NAME, destFile.name)
                put(MediaStore.Audio.Media.TITLE, originalTitle.ifBlank { cleanName })
                if (artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, artist)
                if (album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, album)
                put(MediaStore.Audio.Media.MIME_TYPE, format.mimeType)
                put(MediaStore.Audio.Media.DURATION, durationMs)
                put(MediaStore.Audio.Media.IS_MUSIC, if (isRingtone) 0 else 1)
                put(MediaStore.Audio.Media.IS_RINGTONE, if (isRingtone) 1 else 0)
            }
            val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(format.mimeType), null)
            uri ?: Uri.fromFile(destFile)
        }
    }

    fun estimateExportSizeBytes(
        durationMs: Long,
        format: StudioOutputFormat,
        bitrateKbps: Int,
        sampleRate: Int = STUDIO_SAMPLE_RATE
    ): Long {
        val sec = (durationMs.coerceAtLeast(1000L)) / 1000.0
        return when (format) {
            StudioOutputFormat.MP3_DIRECT -> ((bitrateKbps * 1000.0 / 8.0) * sec).toLong() + 16384L
            StudioOutputFormat.M4A_AAC -> ((bitrateKbps * 1000.0 / 8.0) * sec).toLong() + 8192L
            StudioOutputFormat.WAV_LOSSLESS -> (sampleRate * STUDIO_CHANNELS * 2 * sec).toLong() + 44L
        }
    }
}

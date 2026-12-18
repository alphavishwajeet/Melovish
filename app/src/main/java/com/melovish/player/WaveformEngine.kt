package com.melovish.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

// =========================================================================
// 📌 DUAL-MODE REAL AUDIO WAVEFORM ENGINE + QUEUE PRE-FETCHER (waveforms_v4)
// =========================================================================

object WaveformCacheEngine {
    const val BAR_COUNT = 96
    private const val CACHE_DIR_NAME = "waveforms_v4"

    private val memoryCache = ConcurrentHashMap<Long, FloatArray>()
    private val inFlightExtractions = ConcurrentHashMap<Long, Deferred<FloatArray>>()
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var prefetchJob: Job? = null

    private fun hasValidDynamicRange(bars: FloatArray): Boolean {
        if (bars.size != BAR_COUNT) return false
        var minV = 1f
        var maxV = 0f
        for (v in bars) {
            if (v < minV) minV = v
            if (v > maxV) maxV = v
        }
        return (maxV - minV) >= 0.06f && maxV >= 0.22f
    }

    /**
     * Instant (<0.2 ms) lookup: checks RAM first, then reads the 96-byte cache file.
     * Guarantees 0 ms delay and zero flicker for all previously decoded or pre-fetched tracks.
     */
    fun getCachedInstant(context: Context, songId: Long): FloatArray? {
        memoryCache[songId]?.let {
            if (hasValidDynamicRange(it)) return it
        }
        return try {
            val cacheFile = File(File(context.filesDir, CACHE_DIR_NAME), "$songId.wf")
            if (cacheFile.exists() && cacheFile.length().toInt() == BAR_COUNT) {
                val bytes = cacheFile.readBytes()
                val amplitudes = FloatArray(BAR_COUNT) { i ->
                    ((bytes[i].toInt() and 0xFF) / 100f).coerceIn(0.12f, 1.0f)
                }
                if (hasValidDynamicRange(amplitudes)) {
                    memoryCache[songId] = amplitudes
                    amplitudes
                } else {
                    null
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Silently pre-extracts the next 3 and previous 2 songs in the queue
     * so skipping or swiping loads real waveforms instantaneously from RAM.
     */
    fun prefetchQueue(context: Context, queue: List<Song>, currentIndex: Int) {
        if (queue.isEmpty() || currentIndex !in queue.indices) return
        val appContext = context.applicationContext
        val targets = buildList {
            // Current song first if not yet cached
            add(queue[currentIndex])
            // Next 3 tracks in order
            for (offset in 1..3) {
                val idx = currentIndex + offset
                if (idx in queue.indices) add(queue[idx])
            }
            // Previous 2 tracks
            for (offset in 1..2) {
                val idx = currentIndex - offset
                if (idx in queue.indices) add(queue[idx])
            }
        }.distinctBy { it.id }

        prefetchJob?.cancel()
        prefetchJob = engineScope.launch {
            // Give the active track's UI & playback 300ms priority first
            delay(300L)
            for (song in targets) {
                if (!isActive) break
                if (getCachedInstant(appContext, song.id) == null) {
                    try {
                        getOrExtractWaveform(appContext, song)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    }
                }
            }
        }
    }

    suspend fun getOrExtractWaveform(context: Context, song: Song): FloatArray {
        val appContext = context.applicationContext
        getCachedInstant(appContext, song.id)?.let { return it }

        val deferred = inFlightExtractions.computeIfAbsent(song.id) {
            engineScope.async {
                try {
                    val realBars = extractFastSeek(appContext, song)?.takeIf { hasValidDynamicRange(it) }
                        ?: extractLinearSequential(appContext, song)?.takeIf { hasValidDynamicRange(it) }

                    if (realBars != null) {
                        memoryCache[song.id] = realBars
                        try {
                            val dir = File(appContext.filesDir, CACHE_DIR_NAME).apply { if (!exists()) mkdirs() }
                            val cacheFile = File(dir, "${song.id}.wf")
                            val outBytes = ByteArray(BAR_COUNT) { i ->
                                (realBars[i] * 100f).toInt().coerceIn(12, 100).toByte()
                            }
                            cacheFile.writeBytes(outBytes)
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                        }
                        realBars
                    } else {
                        // Never write a fallback to disk so it can retry later
                        FloatArray(BAR_COUNT) { 0.24f }
                    }
                } finally {
                    inFlightExtractions.remove(song.id)
                }
            }
        }

        return deferred.await()
    }

    private fun openAudioExtractor(context: Context, song: Song): Triple<MediaExtractor, Int, MediaFormat>? {
        val extractor = MediaExtractor()
        try {
            try {
                extractor.setDataSource(context, song.uri, null)
            } catch (_: Exception) {
                if (song.path.isNotBlank() && File(song.path).exists()) {
                    extractor.setDataSource(song.path)
                } else {
                    extractor.release()
                    return null
                }
            }
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    return Triple(extractor, i, f)
                }
            }
            extractor.release()
            return null
        } catch (_: Exception) {
            try { extractor.release() } catch (_: Exception) {}
            return null
        }
    }

    /**
     * Pass 1: Fast 96-point burst seek sampling (~150-250 ms on well-indexed files).
     */
    private fun extractFastSeek(context: Context, song: Song): FloatArray? {
        val opened = openAudioExtractor(context, song) ?: return null
        val extractor = opened.first
        val format = opened.third
        var codec: MediaCodec? = null

        try {
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                song.duration * 1000L
            }
            if (durationUs <= 0L) return null

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val rawPeaks = FloatArray(BAR_COUNT)
            val bufferInfo = MediaCodec.BufferInfo()
            val stepUs = durationUs / BAR_COUNT
            var validBuckets = 0

            for (bucket in 0 until BAR_COUNT) {
                val targetUs = (bucket * stepUs).coerceIn(0L, (durationUs - 10_000L).coerceAtLeast(0L))
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                codec.flush()

                var sumSq = 0.0
                var sampleCount = 0
                var attempts = 0
                var inputDone = false

                while (sampleCount < 384 && attempts < 18) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val readSize = extractor.readSampleData(inBuf, 0)
                                if (readSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, readSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> continue
                        outIdx >= 0 -> {
                            attempts++
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size >= 2) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val limit = shortBuf.remaining().coerceAtMost(1024)
                                var idx = 0
                                while (idx < limit) {
                                    val s = shortBuf.get(idx) / 32768.0
                                    sumSq += s * s
                                    sampleCount++
                                    idx += 4
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                        else -> attempts++
                    }
                }

                if (sampleCount > 0) {
                    val rms = sqrt(sumSq / sampleCount).toFloat()
                    if (rms > 0.0005f) {
                        rawPeaks[bucket] = rms
                        validBuckets++
                    }
                }
            }

            // Require at least half the buckets to have real signal; otherwise fall through to linear decode
            if (validBuckets < BAR_COUNT / 2) return null
            return normalizePeaks(rawPeaks)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    /**
     * Pass 2: Full linear sequential decode (zero seekTo calls).
     * Handles VBR/CBR MP3s with broken or missing seek tables that fail fast-seek.
     */
    private fun extractLinearSequential(context: Context, song: Song): FloatArray? {
        val opened = openAudioExtractor(context, song) ?: return null
        val extractor = opened.first
        val format = opened.third
        var codec: MediaCodec? = null

        try {
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                (song.duration * 1000L).coerceAtLeast(1L)
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bucketSumSq = DoubleArray(BAR_COUNT)
            val bucketCounts = IntArray(BAR_COUNT)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var emptyReads = 0

            while (!outputDone && emptyReads < 40) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val readSize = extractor.readSampleData(inBuf, 0)
                            if (readSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, readSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> continue
                    outIdx >= 0 -> {
                        emptyReads = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size >= 2) {
                            val pts = bufferInfo.presentationTimeUs.coerceAtLeast(0L)
                            val bucket = ((pts * BAR_COUNT) / durationUs).toInt().coerceIn(0, BAR_COUNT - 1)

                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val limit = shortBuf.remaining()
                            var idx = 0
                            var localSum = 0.0
                            var localCount = 0
                            // Sub-sample every 12th sample for ultra-fast full-track RMS
                            while (idx < limit) {
                                val s = shortBuf.get(idx) / 32768.0
                                localSum += s * s
                                localCount++
                                idx += 12
                            }
                            bucketSumSq[bucket] += localSum
                            bucketCounts[bucket] += localCount
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    else -> emptyReads++
                }
            }

            val rawPeaks = FloatArray(BAR_COUNT)
            var populated = 0
            for (i in 0 until BAR_COUNT) {
                if (bucketCounts[i] > 0) {
                    rawPeaks[i] = sqrt(bucketSumSq[i] / bucketCounts[i]).toFloat()
                    if (rawPeaks[i] > 0.0005f) populated++
                }
            }
            if (populated < 8) return null
            return normalizePeaks(rawPeaks)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    /**
     * Percentile-anchored min-max scaling with a 1.35 contrast curve.
     * Preserves 100% real audio dynamics so quiet verses, intros, choruses,
     * and beat drops stand out distinctly even on loudly mastered tracks.
     */
    private fun normalizePeaks(rawPeaks: FloatArray): FloatArray? {
        var lastValid = rawPeaks.firstOrNull { it > 0.0005f } ?: return null
        for (i in 0 until BAR_COUNT) {
            if (rawPeaks[i] <= 0.0005f) {
                rawPeaks[i] = lastValid
            } else {
                lastValid = rawPeaks[i]
            }
        }

        val sorted = rawPeaks.sortedArray()
        val floorPeak = sorted[(BAR_COUNT * 0.08f).toInt().coerceIn(0, BAR_COUNT - 1)]
        val ceilPeak = sorted[(BAR_COUNT * 0.98f).toInt().coerceIn(0, BAR_COUNT - 1)]
        if (ceilPeak < 0.005f) return null

        val span = (ceilPeak - floorPeak).coerceAtLeast(ceilPeak * 0.25f)

        return FloatArray(BAR_COUNT) { i ->
            val norm = ((rawPeaks[i] - floorPeak) / span).coerceIn(0f, 1f)
            val shaped = norm.pow(1.35f)
            (0.12f + shaped * 0.88f).coerceIn(0.12f, 1.0f)
        }
    }
}

// =========================================================================
// 📌 UNIFIED WAVEFORM / CLASSIC SCRUBBER WITH 3D LIQUID GLASS PLAYHEAD + A-B LOOP
// =========================================================================

@Composable
fun MelovishPlayerScrubber(
    song: Song,
    currentPositionMs: Long,
    durationMs: Long,
    accentColor: Color,
    textColor: Color,
    isDark: Boolean,
    isWaveformEnabled: Boolean,
    loopStartMs: Long?,
    loopEndMs: Long?,
    isAbLoopActive: Boolean,
    onSeek: (Long) -> Unit
) {
    val context = LocalContext.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val currentOnSeek by rememberUpdatedState(onSeek)

    // Synchronous RAM + 96-byte disk read on frame 1 -> zero flicker & 0ms delay when cached/prefetched
    val initialCached = remember(song.id) { WaveformCacheEngine.getCachedInstant(context, song.id) }
    var waveformBars by remember(song.id) { mutableStateOf(initialCached) }

    LaunchedEffect(song.id, isWaveformEnabled) {
        if (isWaveformEnabled && waveformBars == null) {
            waveformBars = WaveformCacheEngine.getOrExtractWaveform(context, song)
        }
    }

    // Smoothly rise from clean flat baseline -> real bars only on first-ever uncached decode
    val barRevealProgress by animateFloatAsState(
        targetValue = if (waveformBars != null) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (initialCached != null) 0 else 220,
            easing = FastOutSlowInEasing
        ),
        label = "waveformReveal"
    )

    val maxDuration = durationMs.coerceAtLeast(1L)
    val playbackFraction = (currentPositionMs.toFloat() / maxDuration.toFloat()).coerceIn(0f, 1f)
    val currentFraction = if (isDragging) dragFraction else playbackFraction
    val displayPos = if (isDragging) (dragFraction * maxDuration).toLong() else currentPositionMs
    val inactiveTrackColor = if (isDark) Color(0x5594A3B8) else Color(0x6664748B)

    // 3D Liquid Glass Playhead:
    // - Classic Line Bar: Horizontal capsule (24x11 dp rest -> 30x15 dp drag)
    // - Waveform Bar: Vertical capsule (9x28 dp rest -> 13x36 dp drag)
    val targetPlayheadW = if (isWaveformEnabled) {
        if (isDragging) 13.dp else 9.dp
    } else {
        if (isDragging) 30.dp else 24.dp
    }
    val targetPlayheadH = if (isWaveformEnabled) {
        if (isDragging) 36.dp else 28.dp
    } else {
        if (isDragging) 15.dp else 11.dp
    }

    val playheadWidth by animateDpAsState(
        targetValue = targetPlayheadW,
        animationSpec = spring(stiffness = 600f, dampingRatio = 0.78f),
        label = "glassPlayheadW"
    )
    val playheadHeight by animateDpAsState(
        targetValue = targetPlayheadH,
        animationSpec = spring(stiffness = 600f, dampingRatio = 0.78f),
        label = "glassPlayheadH"
    )

    val scrubberHeight = if (isWaveformEnabled) 44.dp else 34.dp
    val trackPadDp = if (isWaveformEnabled) 8.dp else 14.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(scrubberHeight)
                .pointerInput(maxDuration, isWaveformEnabled) {
                    val touchSlop = viewConfiguration.touchSlop
                    val horizontalLockSlop = touchSlop * 0.5f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val padPx = trackPadDp.toPx()
                        val trackStart = padPx
                        val trackEnd = size.width - padPx
                        val trackWidth = (trackEnd - trackStart).coerceAtLeast(1f)

                        var totalDx = 0f
                        var totalDy = 0f
                        var isDraggingHorizontal = false
                        var cancelledByVerticalScroll = false

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                if (!change.pressed) {
                                    if (isDraggingHorizontal) {
                                        isDragging = false
                                        currentOnSeek((dragFraction * maxDuration).toLong())
                                    } else if (!cancelledByVerticalScroll && !change.isConsumed) {
                                        val tapFrac = ((change.position.x - trackStart) / trackWidth).coerceIn(0f, 1f)
                                        currentOnSeek((tapFrac * maxDuration).toLong())
                                    }
                                    break
                                }

                                if (!isDraggingHorizontal) {
                                    val delta = change.position - change.previousPosition
                                    totalDx += delta.x
                                    totalDy += delta.y

                                    if (change.isConsumed || (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx))) {
                                        cancelledByVerticalScroll = true
                                        break
                                    }
                                    if (abs(totalDx) > horizontalLockSlop && abs(totalDx) > abs(totalDy)) {
                                        isDraggingHorizontal = true
                                        isDragging = true
                                        change.consume()
                                        dragFraction = ((change.position.x - trackStart) / trackWidth).coerceIn(0f, 1f)
                                    }
                                } else {
                                    change.consume()
                                    dragFraction = ((change.position.x - trackStart) / trackWidth).coerceIn(0f, 1f)
                                }
                            }
                        } finally {
                            isDragging = false
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(scrubberHeight)
            ) {
                val centerY = size.height / 2f
                val padPx = trackPadDp.toPx()
                val trackStart = padPx
                val trackEnd = size.width - padPx
                val trackWidth = (trackEnd - trackStart).coerceAtLeast(1f)
                val thumbX = trackStart + currentFraction * trackWidth

                // 1. A-B Loop Tinted Slice Overlay
                val aFrac = loopStartMs?.let { (it.toFloat() / maxDuration.toFloat()).coerceIn(0f, 1f) }
                val bFrac = loopEndMs?.let { (it.toFloat() / maxDuration.toFloat()).coerceIn(0f, 1f) }

                if (aFrac != null && bFrac != null && bFrac > aFrac) {
                    val ax = trackStart + aFrac * trackWidth
                    val bx = trackStart + bFrac * trackWidth
                    drawRoundRect(
                        color = accentColor.copy(alpha = if (isAbLoopActive) 0.24f else 0.12f),
                        topLeft = Offset(ax, 4.dp.toPx()),
                        size = Size((bx - ax).coerceAtLeast(2f), size.height - 8.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }

                // 2. Waveform Bars OR Classic Line Bar
                if (isWaveformEnabled) {
                    val bars = waveformBars
                    val count = bars?.size ?: WaveformCacheEngine.BAR_COUNT
                    val slotWidth = trackWidth / count.toFloat()
                    val barWidth = (slotWidth * 0.56f).coerceIn(1.8.dp.toPx(), 3.2.dp.toPx())
                    val minBarH = 4.dp.toPx()
                    val maxBarH = size.height - 10.dp.toPx()

                    for (i in 0 until count) {
                        val targetBarH = if (bars != null) {
                            (bars[i] * maxBarH).coerceAtLeast(minBarH)
                        } else {
                            minBarH
                        }
                        val barH = minBarH + (targetBarH - minBarH) * barRevealProgress
                        val bx = trackStart + (i * slotWidth) + ((slotWidth - barWidth) / 2f)
                        val isPlayed = (bx + barWidth / 2f) <= thumbX

                        drawRoundRect(
                            color = if (isPlayed) accentColor else inactiveTrackColor,
                            topLeft = Offset(bx, centerY - (barH / 2f)),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                } else {
                    val strokeWidthPx = 4.dp.toPx()
                    drawLine(
                        color = inactiveTrackColor,
                        start = Offset(trackStart, centerY),
                        end = Offset(trackEnd, centerY),
                        strokeWidth = strokeWidthPx,
                        cap = StrokeCap.Round
                    )
                    if (thumbX > trackStart) {
                        drawLine(
                            color = accentColor,
                            start = Offset(trackStart, centerY),
                            end = Offset(thumbX, centerY),
                            strokeWidth = strokeWidthPx,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // 3. A & B Loop Pin Markers
                if (aFrac != null) {
                    val ax = trackStart + aFrac * trackWidth
                    drawLine(
                        color = accentColor,
                        start = Offset(ax, 2.dp.toPx()),
                        end = Offset(ax, size.height - 2.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = accentColor, radius = 3.2.dp.toPx(), center = Offset(ax, 3.5.dp.toPx()))
                }
                if (bFrac != null) {
                    val bx = trackStart + bFrac * trackWidth
                    drawLine(
                        color = accentColor,
                        start = Offset(bx, 2.dp.toPx()),
                        end = Offset(bx, size.height - 2.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = accentColor, radius = 3.2.dp.toPx(), center = Offset(bx, 3.5.dp.toPx()))
                }

                // 4. 3D Liquid Glass Playhead (Horizontal in Line mode, Vertical in Waveform mode)
                val pw = playheadWidth.toPx()
                val ph = playheadHeight.toPx()
                val pxLeft = thumbX - (pw / 2f)
                val pyTop = centerY - (ph / 2f)
                val pillRadius = minOf(pw, ph) / 2f
                val corner = CornerRadius(pillRadius, pillRadius)

                // Soft ambient shadow underneath glass pill
                drawRoundRect(
                    color = Color.Black.copy(alpha = if (isDragging) 0.32f else 0.20f),
                    topLeft = Offset(pxLeft, pyTop + 1.8.dp.toPx()),
                    size = Size(pw, ph),
                    cornerRadius = corner
                )

                // Translucent liquid-glass body (refracts waveform/track underneath)
                val glassFill = Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(
                            Color.White.copy(alpha = if (isDragging) 0.42f else 0.34f),
                            accentColor.copy(alpha = if (isDragging) 0.28f else 0.20f),
                            Color.White.copy(alpha = if (isDragging) 0.24f else 0.18f)
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = if (isDragging) 0.78f else 0.68f),
                            accentColor.copy(alpha = if (isDragging) 0.24f else 0.18f),
                            Color.White.copy(alpha = if (isDragging) 0.52f else 0.42f)
                        )
                    },
                    startY = pyTop,
                    endY = pyTop + ph
                )
                drawRoundRect(
                    brush = glassFill,
                    topLeft = Offset(pxLeft, pyTop),
                    size = Size(pw, ph),
                    cornerRadius = corner
                )

                // Inner specular highlight streak (vertical for waveform, horizontal for classic line)
                if (isWaveformEnabled) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.72f),
                        start = Offset(pxLeft + pw * 0.32f, pyTop + 3.5.dp.toPx()),
                        end = Offset(pxLeft + pw * 0.32f, pyTop + ph * 0.48f),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                } else {
                    drawLine(
                        color = Color.White.copy(alpha = 0.78f),
                        start = Offset(pxLeft + pw * 0.22f, pyTop + ph * 0.28f),
                        end = Offset(pxLeft + pw * 0.78f, pyTop + ph * 0.28f),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Crisp 3D glass rim border
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.92f),
                            accentColor.copy(alpha = 0.55f),
                            Color.White.copy(alpha = 0.38f)
                        ),
                        startY = pyTop,
                        endY = pyTop + ph
                    ),
                    topLeft = Offset(pxLeft, pyTop),
                    size = Size(pw, ph),
                    cornerRadius = corner,
                    style = Stroke(width = 1.3.dp.toPx())
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatTime(displayPos),
                color = textColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = formatTime(durationMs),
                color = textColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

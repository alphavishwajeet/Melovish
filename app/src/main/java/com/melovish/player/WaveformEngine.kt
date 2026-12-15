package com.melovish.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

// =========================================================================
// 📌 REAL AUDIO WAVEFORM EXTRACTOR & DISK CACHE (filesDir/waveforms_v2/{id}.wf)
// =========================================================================

object WaveformCacheEngine {
    const val BAR_COUNT = 96
    private val memoryCache = ConcurrentHashMap<Long, FloatArray>()

    fun getCachedInstant(songId: Long): FloatArray? = memoryCache[songId]

    fun buildPreviewBars(songId: Long): FloatArray = buildDeterministicFallback(songId)

    private fun hasValidDynamicRange(bars: FloatArray): Boolean {
        if (bars.size != BAR_COUNT) return false
        var minV = 1f
        var maxV = 0f
        for (v in bars) {
            if (v < minV) minV = v
            if (v > maxV) maxV = v
        }
        return (maxV - minV) >= 0.08f && maxV >= 0.25f
    }

    suspend fun getOrExtractWaveform(context: Context, song: Song): FloatArray = withContext(Dispatchers.IO) {
        memoryCache[song.id]?.let {
            if (hasValidDynamicRange(it)) return@withContext it
        }

        val dir = File(context.filesDir, "waveforms_v2").apply { if (!exists()) mkdirs() }
        val cacheFile = File(dir, "${song.id}.wf")

        if (cacheFile.exists() && cacheFile.length().toInt() == BAR_COUNT) {
            try {
                val bytes = cacheFile.readBytes()
                val amplitudes = FloatArray(BAR_COUNT) { i ->
                    ((bytes[i].toInt() and 0xFF) / 100f).coerceIn(0.12f, 1.0f)
                }
                if (hasValidDynamicRange(amplitudes)) {
                    memoryCache[song.id] = amplitudes
                    return@withContext amplitudes
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }

        val extracted = extractWaveformFromAudio(context, song)?.takeIf { hasValidDynamicRange(it) }
            ?: buildDeterministicFallback(song.id)

        memoryCache[song.id] = extracted

        try {
            val outBytes = ByteArray(BAR_COUNT) { i ->
                (extracted[i] * 100f).toInt().coerceIn(12, 100).toByte()
            }
            cacheFile.writeBytes(outBytes)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }

        extracted
    }

    private fun extractWaveformFromAudio(context: Context, song: Song): FloatArray? {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        try {
            extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, song.uri, null)
            } catch (_: Exception) {
                if (song.path.isNotBlank() && File(song.path).exists()) {
                    extractor.setDataSource(song.path)
                } else {
                    return null
                }
            }

            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex == -1 || format == null) return null

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                song.duration * 1000L
            }
            if (durationUs <= 0L) return null

            extractor.selectTrack(audioTrackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val rawPeaks = FloatArray(BAR_COUNT)
            val bufferInfo = MediaCodec.BufferInfo()
            val stepUs = durationUs / BAR_COUNT
            var validSamplesCount = 0

            // Reliable burst-sampling at 96 evenly-spaced timestamps across the track
            for (bucket in 0 until BAR_COUNT) {
                val targetUs = (bucket * stepUs).coerceIn(0L, (durationUs - 10_000L).coerceAtLeast(0L))
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                codec.flush()

                var sumSq = 0.0
                var sampleCount = 0
                var attempts = 0
                var inputDone = false

                while (sampleCount < 512 && attempts < 24) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(15_000L)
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

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 15_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            // Cold codec warm-up format change; do not burn an attempt
                            continue
                        }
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
                                    idx += 2
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                        else -> {
                            attempts++
                        }
                    }
                }

                if (sampleCount > 0) {
                    val rms = sqrt(sumSq / sampleCount).toFloat()
                    if (rms > 0.0005f) {
                        rawPeaks[bucket] = rms
                        validSamplesCount++
                    }
                }
            }

            if (validSamplesCount < BAR_COUNT / 3) return null

            // Fill any empty buckets from neighbors
            var lastValid = rawPeaks.firstOrNull { it > 0.0005f } ?: return null
            for (i in 0 until BAR_COUNT) {
                if (rawPeaks[i] <= 0.0005f) {
                    rawPeaks[i] = lastValid
                } else {
                    lastValid = rawPeaks[i]
                }
            }

            val maxPeak = rawPeaks.maxOrNull() ?: return null
            if (maxPeak < 0.008f) return null

            return FloatArray(BAR_COUNT) { i ->
                val boosted = sqrt((rawPeaks[i] / maxPeak).coerceIn(0f, 1f))
                (0.14f + boosted * 0.86f).coerceIn(0.14f, 1.0f)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor?.release() } catch (_: Exception) {}
        }
    }

    private fun buildDeterministicFallback(songId: Long): FloatArray {
        val seed = (songId xor (songId ushr 17)).toInt()
        return FloatArray(BAR_COUNT) { i ->
            val t = i.toFloat() / BAR_COUNT.toFloat()
            val env = sin(t * Math.PI).toFloat().coerceIn(0.25f, 1f)
            val wave1 = abs(sin((i * 0.37f) + (seed % 19))).toFloat()
            val wave2 = abs(sin((i * 0.83f) + (seed % 31))).toFloat() * 0.45f
            (0.16f + (env * (wave1 * 0.65f + wave2 * 0.35f)) * 0.84f).coerceIn(0.14f, 0.98f)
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

    val previewBars = remember(song.id) { WaveformCacheEngine.buildPreviewBars(song.id) }
    var waveformBars by remember(song.id) {
        mutableStateOf(WaveformCacheEngine.getCachedInstant(song.id))
    }

    LaunchedEffect(song.id, isWaveformEnabled) {
        if (isWaveformEnabled) {
            val cached = WaveformCacheEngine.getCachedInstant(song.id)
            if (cached != null) {
                waveformBars = cached
            } else {
                waveformBars = WaveformCacheEngine.getOrExtractWaveform(context, song)
            }
        }
    }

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
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isDragging = true
                        val padPx = trackPadDp.toPx()
                        val trackStart = padPx
                        val trackEnd = size.width - padPx
                        val trackWidth = (trackEnd - trackStart).coerceAtLeast(1f)

                        dragFraction = ((down.position.x - trackStart) / trackWidth).coerceIn(0f, 1f)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (change.pressed) {
                                change.consume()
                                dragFraction = ((change.position.x - trackStart) / trackWidth).coerceIn(0f, 1f)
                            } else {
                                isDragging = false
                                onSeek((dragFraction * maxDuration).toLong())
                                break
                            }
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
                    val bars = waveformBars ?: previewBars
                    val count = bars.size
                    val slotWidth = trackWidth / count.toFloat()
                    val barWidth = (slotWidth * 0.56f).coerceIn(1.8.dp.toPx(), 3.2.dp.toPx())
                    val maxBarH = size.height - 10.dp.toPx()

                    for (i in 0 until count) {
                        val amp = bars[i]
                        val barH = (amp * maxBarH).coerceAtLeast(4.dp.toPx())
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

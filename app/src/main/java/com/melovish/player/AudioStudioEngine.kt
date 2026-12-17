package com.melovish.player

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.RingtoneManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.pow

enum class StudioTab(val label: String) {
    TRIM("Trim"),
    FX("FX"),
    MERGE("Merge"),
    MIXER("Mixer")
}

private data class StudioUndoSnapshot(
    val trimStartMs: Long,
    val trimEndMs: Long,
    val fxConfig: StudioFxConfig,
    val splitMarkers: List<Long>
)

class AudioStudioEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Navigation & Active Source
    var activeTab by mutableStateOf(StudioTab.TRIM)
    var activeSong by mutableStateOf<Song?>(null)
        private set
    var externalSourceUri by mutableStateOf<Uri?>(null)
        private set
    var externalSourceTitle by mutableStateOf("")
        private set
    var sourceDurationMs by mutableLongStateOf(0L)
        private set

    // High-Res Waveform State
    var waveformPeaks by mutableStateOf(FloatArray(0))
        private set
    var isLoadingWaveform by mutableStateOf(false)
        private set
    var waveformLoadProgress by mutableFloatStateOf(0f)
        private set

    // Trim, Cut, Split & Insert State
    var trimStartMs by mutableLongStateOf(0L)
    var trimEndMs by mutableLongStateOf(0L)
    val splitMarkersMs = mutableStateListOf<Long>()
    var fxConfig by mutableStateOf(StudioFxConfig())

    var insertClipSong by mutableStateOf<Song?>(null)
    var insertSilenceMs by mutableLongStateOf(0L)
    var insertTimestampMs by mutableLongStateOf(0L)
    var insertSpliceMode by mutableStateOf(true)

    // Undo / Redo History
    private val undoStack = mutableListOf<StudioUndoSnapshot>()
    private val redoStack = mutableListOf<StudioUndoSnapshot>()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    // Isolated Preview Player
    private var previewPlayer: MediaPlayer? = null
    private var previewPollJob: Job? = null
    var isPreviewPlaying by mutableStateOf(false)
        private set
    var isPreviewLooping by mutableStateOf(true)
    var previewPositionMs by mutableLongStateOf(0L)
        private set

    // Merge Tab State
    val mergeItems = mutableStateListOf<StudioMergeItem>()
    var mergeTransition by mutableStateOf(StudioMergeTransition.CROSSFADE)
    var mergeTransitionSec by mutableFloatStateOf(2.5f)
    var mergeArtworkIndex by mutableIntStateOf(0)
    private var nextMergeUid = 1L

    // Dual-Track Mixer Tab State
    var mixerBaseSong by mutableStateOf<Song?>(null)
    var mixerOverlaySong by mutableStateOf<Song?>(null)
    var mixerBaseVolume by mutableFloatStateOf(1.0f)
    var mixerOverlayVolume by mutableFloatStateOf(0.75f)
    var mixerOffsetMs by mutableLongStateOf(0L)

    // Export / Compression State
    var outputTitle by mutableStateOf("")
    var outputFormat by mutableStateOf(StudioOutputFormat.M4A_AAC)
    var outputBitrateKbps by mutableIntStateOf(256)
    var isExporting by mutableStateOf(false)
        private set
    var exportProgress by mutableFloatStateOf(0f)
        private set
    var exportStatusText by mutableStateOf("")
        private set
    var lastExportResult by mutableStateOf<StudioExportResult?>(null)
    var lastExportError by mutableStateOf<String?>(null)
    var lastBatchExportCount by mutableIntStateOf(0)

    private var waveformJob: Job? = null
    private var exportJob: Job? = null

    val activeSourceUri: Uri?
        get() = externalSourceUri ?: activeSong?.uri

    val activeDisplayTitle: String
        get() = when {
            externalSourceUri != null -> externalSourceTitle.ifBlank { "Extracted Audio" }
            activeSong != null -> activeSong!!.title
            else -> "No Track Selected"
        }

    val activeDisplayArtist: String
        get() = when {
            externalSourceUri != null -> "Video Extract"
            activeSong != null -> activeSong!!.artist.ifBlank { "Unknown Artist" }
            else -> ""
        }

    // =========================================================================
    // 1. LOADING TRACKS & VIDEO-TO-AUDIO
    // =========================================================================

    fun loadSong(song: Song) {
        stopPreview()
        activeSong = song
        externalSourceUri = null
        externalSourceTitle = ""
        val dur = song.duration.coerceAtLeast(1000L)
        sourceDurationMs = dur
        trimStartMs = 0L
        trimEndMs = dur
        insertTimestampMs = 0L
        splitMarkersMs.clear()
        fxConfig = StudioFxConfig()
        outputTitle = song.title
        clearHistory()
        if (mixerBaseSong == null) mixerBaseSong = song
        loadWaveformForUri(song.uri)
    }

    fun loadExternalMedia(uri: Uri) {
        stopPreview()
        activeSong = null
        externalSourceUri = uri
        val resolvedName = resolveFileNameFromUri(uri)
            .substringBeforeLast('.')
            .ifBlank { "Extracted Audio" }
        externalSourceTitle = resolvedName
        outputTitle = resolvedName
        splitMarkersMs.clear()
        fxConfig = StudioFxConfig()
        clearHistory()

        waveformJob?.cancel()
        waveformJob = scope.launch {
            isLoadingWaveform = true
            waveformLoadProgress = 0f
            val dur = withContext(Dispatchers.IO) {
                AudioStudioDsp.getMediaDurationMs(context, uri)
            }.coerceAtLeast(1000L)
            sourceDurationMs = dur
            trimStartMs = 0L
            trimEndMs = dur
            insertTimestampMs = 0L
            loadWaveformSuspend(uri)
        }
    }

    private fun loadWaveformForUri(uri: Uri) {
        waveformJob?.cancel()
        waveformJob = scope.launch {
            loadWaveformSuspend(uri)
        }
    }

    private suspend fun loadWaveformSuspend(uri: Uri) {
        isLoadingWaveform = true
        waveformLoadProgress = 0f
        waveformPeaks = FloatArray(0)
        try {
            val peaks = AudioStudioDsp.extractWaveformPeaks(
                context = context,
                uri = uri,
                targetBuckets = 960,
                onProgress = { p -> waveformLoadProgress = p }
            )
            waveformPeaks = peaks
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        } finally {
            isLoadingWaveform = false
        }
    }

    private fun resolveFileNameFromUri(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            } ?: uri.lastPathSegment ?: "Audio"
        } catch (_: Exception) {
            uri.lastPathSegment ?: "Audio"
        }
    }

    // =========================================================================
    // 2. EDIT ACTIONS & UNDO / REDO
    // =========================================================================

    fun pushUndoState() {
        undoStack.add(
            StudioUndoSnapshot(
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                fxConfig = fxConfig,
                splitMarkers = splitMarkersMs.toList()
            )
        )
        if (undoStack.size > 25) undoStack.removeAt(0)
        redoStack.clear()
        syncUndoFlags()
    }

    fun undo() {
        val snap = undoStack.removeLastOrNull() ?: return
        redoStack.add(
            StudioUndoSnapshot(trimStartMs, trimEndMs, fxConfig, splitMarkersMs.toList())
        )
        applySnapshot(snap)
        syncUndoFlags()
    }

    fun redo() {
        val snap = redoStack.removeLastOrNull() ?: return
        undoStack.add(
            StudioUndoSnapshot(trimStartMs, trimEndMs, fxConfig, splitMarkersMs.toList())
        )
        applySnapshot(snap)
        syncUndoFlags()
    }

    private fun applySnapshot(snap: StudioUndoSnapshot) {
        trimStartMs = snap.trimStartMs
        trimEndMs = snap.trimEndMs
        fxConfig = snap.fxConfig
        splitMarkersMs.clear()
        splitMarkersMs.addAll(snap.splitMarkers)
    }

    private fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
        syncUndoFlags()
    }

    private fun syncUndoFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    fun updateTrimRange(startMs: Long, endMs: Long) {
        val dur = sourceDurationMs.coerceAtLeast(1000L)
        val safeStart = startMs.coerceIn(0L, (dur - 250L).coerceAtLeast(0L))
        val safeEnd = endMs.coerceIn((safeStart + 250L).coerceAtMost(dur), dur)
        trimStartMs = safeStart
        trimEndMs = safeEnd
    }

    fun nudgeStart(deltaMs: Long) {
        pushUndoState()
        updateTrimRange(trimStartMs + deltaMs, trimEndMs)
    }

    fun nudgeEnd(deltaMs: Long) {
        pushUndoState()
        updateTrimRange(trimStartMs, trimEndMs + deltaMs)
    }

    fun autoTrimSilence(): Boolean {
        if (waveformPeaks.isEmpty() || sourceDurationMs <= 1000L) return false
        pushUndoState()
        val (s, e) = AudioStudioDsp.detectSilenceBounds(waveformPeaks, sourceDurationMs)
        updateTrimRange(s, e)
        return true
    }

    fun addSplitMarker(ms: Long) {
        val clamped = ms.coerceIn(500L, (sourceDurationMs - 500L).coerceAtLeast(500L))
        if (splitMarkersMs.any { abs(it - clamped) < 500L }) return
        pushUndoState()
        splitMarkersMs.add(clamped)
        splitMarkersMs.sort()
    }

    fun removeSplitMarker(ms: Long) {
        pushUndoState()
        splitMarkersMs.remove(ms)
    }

    fun splitByEqualParts(parts: Int) {
        if (parts < 2 || sourceDurationMs < 2000L) return
        pushUndoState()
        splitMarkersMs.clear()
        val step = sourceDurationMs / parts
        for (i in 1 until parts) {
            splitMarkersMs.add(step * i)
        }
    }

    fun updateFx(transform: (StudioFxConfig) -> StudioFxConfig) {
        val next = transform(fxConfig)
        if (next != fxConfig) {
            fxConfig = next
            applyLivePreviewParams()
        }
    }

    fun resetFx() {
        pushUndoState()
        fxConfig = StudioFxConfig(cutMode = fxConfig.cutMode)
        applyLivePreviewParams()
    }

    // =========================================================================
    // 3. ISOLATED PREVIEW PLAYER
    // =========================================================================

    fun togglePreview() {
        if (isPreviewPlaying) {
            pausePreview()
        } else {
            startPreview()
        }
    }

    private fun startPreview() {
        val uri = activeSourceUri ?: return
        try {
            if (previewPlayer == null) {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(context, uri)
                    prepare()
                    setOnCompletionListener {
                        if (isPreviewLooping) {
                            val startTarget = if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) trimStartMs else 0L
                            seekTo(startTarget.toInt())
                            start()
                        } else {
                            isPreviewPlaying = false
                        }
                    }
                }
                previewPlayer = mp
            }

            val mp = previewPlayer ?: return
            applyLivePreviewParams()

            val startTarget = if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) {
                if (previewPositionMs in trimStartMs until (trimEndMs - 150L)) previewPositionMs else trimStartMs
            } else {
                if (previewPositionMs in 0L until (sourceDurationMs - 150L)) previewPositionMs else 0L
            }
            mp.seekTo(startTarget.toInt())
            mp.start()
            isPreviewPlaying = true
            startPreviewPoller()
        } catch (e: Exception) {
            e.printStackTrace()
            stopPreview()
        }
    }

    private fun applyLivePreviewParams() {
        val mp = previewPlayer ?: return
        try {
            val vol = fxConfig.gainMultiplier.coerceIn(0f, 1f)
            val leftVol = if (fxConfig.pan > 0f) vol * (1f - fxConfig.pan) else vol
            val rightVol = if (fxConfig.pan < 0f) vol * (1f + fxConfig.pan) else vol
            mp.setVolume(leftVol.coerceIn(0f, 1f), rightVol.coerceIn(0f, 1f))

            val pitchFactor = 2.0.pow(fxConfig.pitchSemitones / 12.0).toFloat().coerceIn(0.5f, 2.0f)
            val params = PlaybackParams()
                .setSpeed(fxConfig.tempo.coerceIn(0.5f, 2.0f))
                .setPitch(pitchFactor)
            mp.playbackParams = params
        } catch (_: Exception) {}
    }

    private fun startPreviewPoller() {
        previewPollJob?.cancel()
        previewPollJob = scope.launch {
            while (isActive && isPreviewPlaying) {
                val mp = previewPlayer ?: break
                try {
                    val pos = mp.currentPosition.toLong()
                    previewPositionMs = pos

                    if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) {
                        if (pos >= trimEndMs) {
                            if (isPreviewLooping) {
                                mp.seekTo(trimStartMs.toInt())
                            } else {
                                pausePreview()
                                previewPositionMs = trimStartMs
                            }
                        }
                    } else {
                        // REMOVE_MIDDLE preview skips smoothly over [trimStartMs..trimEndMs]
                        if (pos in trimStartMs until trimEndMs && trimEndMs < sourceDurationMs - 100L) {
                            mp.seekTo(trimEndMs.toInt())
                        }
                    }
                } catch (_: Exception) {
                    break
                }
                delay(40L)
            }
        }
    }

    fun seekPreview(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, sourceDurationMs.coerceAtLeast(1L))
        previewPositionMs = clamped
        try {
            previewPlayer?.seekTo(clamped.toInt())
        } catch (_: Exception) {}
    }

    fun pausePreview() {
        previewPollJob?.cancel()
        try {
            if (previewPlayer?.isPlaying == true) previewPlayer?.pause()
        } catch (_: Exception) {}
        isPreviewPlaying = false
    }

    fun stopPreview() {
        previewPollJob?.cancel()
        try { previewPlayer?.stop() } catch (_: Exception) {}
        try { previewPlayer?.release() } catch (_: Exception) {}
        previewPlayer = null
        isPreviewPlaying = false
        previewPositionMs = trimStartMs
    }

    // =========================================================================
    // 4. MERGE QUEUE MANAGEMENT
    // =========================================================================

    fun addMergeSong(song: Song) {
        val item = StudioMergeItem(
            uid = nextMergeUid++,
            song = song,
            startMs = 0L,
            endMs = song.duration.coerceAtLeast(1000L),
            volume = 1.0f
        )
        mergeItems.add(item)
        if (mergeItems.size == 1) {
            mergeArtworkIndex = 0
            outputTitle = song.title
        }
    }

    fun removeMergeItem(uid: Long) {
        val idx = mergeItems.indexOfFirst { it.uid == uid }
        if (idx >= 0) {
            mergeItems.removeAt(idx)
            if (mergeArtworkIndex >= mergeItems.size) {
                mergeArtworkIndex = (mergeItems.size - 1).coerceAtLeast(0)
            }
        }
    }

    fun moveMergeItem(fromIdx: Int, toIdx: Int) {
        if (fromIdx !in mergeItems.indices || toIdx !in mergeItems.indices || fromIdx == toIdx) return
        val item = mergeItems.removeAt(fromIdx)
        mergeItems.add(toIdx, item)
        if (mergeArtworkIndex == fromIdx) mergeArtworkIndex = toIdx
    }

    fun updateMergeItem(uid: Long, transform: (StudioMergeItem) -> StudioMergeItem) {
        val idx = mergeItems.indexOfFirst { it.uid == uid }
        if (idx >= 0) {
            mergeItems[idx] = transform(mergeItems[idx])
        }
    }

    // =========================================================================
    // 5. DURATION & SIZE ESTIMATION
    // =========================================================================

    fun estimatedOutputDurationMs(): Long {
        return when (activeTab) {
            StudioTab.TRIM, StudioTab.FX -> {
                val baseMs = if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) {
                    (trimEndMs - trimStartMs).coerceAtLeast(250L)
                } else {
                    (sourceDurationMs - (trimEndMs - trimStartMs)).coerceAtLeast(250L)
                }
                val insertExtra = if (insertSpliceMode) {
                    if (insertSilenceMs > 0L) insertSilenceMs else (insertClipSong?.duration ?: 0L)
                } else 0L
                ((baseMs + insertExtra) / fxConfig.tempo.coerceIn(0.5f, 2.0f)).toLong().coerceAtLeast(250L)
            }
            StudioTab.MERGE -> {
                if (mergeItems.isEmpty()) return 0L
                val totalRaw = mergeItems.sumOf { (it.endMs - it.startMs).coerceAtLeast(250L) }
                val transitions = (mergeItems.size - 1).coerceAtLeast(0)
                val transMs = (mergeTransitionSec * 1000L).toLong()
                when (mergeTransition) {
                    StudioMergeTransition.GAPLESS -> totalRaw
                    StudioMergeTransition.SILENCE_GAP -> totalRaw + (transitions * transMs)
                    StudioMergeTransition.CROSSFADE -> (totalRaw - (transitions * transMs)).coerceAtLeast(500L)
                }
            }
            StudioTab.MIXER -> {
                val d1 = mixerBaseSong?.duration ?: 0L
                val d2 = (mixerOverlaySong?.duration ?: 0L) + mixerOffsetMs
                maxOf(d1, d2)
            }
        }
    }

    fun estimatedOutputSizeBytes(): Long {
        return AudioStudioDsp.estimateExportSizeBytes(
            durationMs = estimatedOutputDurationMs(),
            format = outputFormat,
            bitrateKbps = outputBitrateKbps
        )
    }

    // =========================================================================
    // 6. EXPORT PIPELINES (ORIGINAL NAME + ALBUM ART PRESERVED)
    // =========================================================================

    fun cancelExport() {
        exportJob?.cancel()
        isExporting = false
        exportProgress = 0f
        exportStatusText = ""
    }

    fun exportTrimOrFx(isRingtone: Boolean = false) {
        val uri = activeSourceUri ?: return
        val song = activeSong
        val targetTitle = outputTitle.trim().ifBlank { activeDisplayTitle }
        val artist = activeDisplayArtist
        val album = extractAlbumTag(uri)

        startExportJob {
            exportStatusText = "Decoding audio..."
            val rawPcm = if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) {
                AudioStudioDsp.decodeToStereoFloatPcm(
                    context = context,
                    uri = uri,
                    startMs = trimStartMs,
                    endMs = trimEndMs,
                    onProgress = { exportProgress = it * 0.40f }
                )
            } else {
                val full = AudioStudioDsp.decodeToStereoFloatPcm(
                    context = context,
                    uri = uri,
                    onProgress = { exportProgress = it * 0.35f }
                )
                exportStatusText = "Removing middle section..."
                AudioStudioDsp.removeMiddleWithMicroCrossfade(
                    fullPcm = full,
                    sampleRate = AudioStudioDsp.STUDIO_SAMPLE_RATE,
                    cutStartMs = trimStartMs,
                    cutEndMs = trimEndMs
                )
            }

            if (rawPcm.isEmpty()) error("Could not decode audio stream.")

            // Optional Insert Audio / Silence
            var workingPcm = rawPcm
            if (insertSilenceMs > 0L) {
                exportStatusText = "Inserting silence..."
                val silence = AudioStudioDsp.generateSilencePcm(insertSilenceMs)
                val relTs = (insertTimestampMs - if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) trimStartMs else 0L)
                    .coerceAtLeast(0L)
                workingPcm = AudioStudioDsp.insertPcmAtTimestamp(workingPcm, silence, relTs, insertSpliceMode)
            } else if (insertClipSong != null) {
                exportStatusText = "Inserting clip..."
                val clipPcm = AudioStudioDsp.decodeToStereoFloatPcm(context, insertClipSong!!.uri)
                if (clipPcm.isNotEmpty()) {
                    val relTs = (insertTimestampMs - if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) trimStartMs else 0L)
                        .coerceAtLeast(0L)
                    workingPcm = AudioStudioDsp.insertPcmAtTimestamp(workingPcm, clipPcm, relTs, insertSpliceMode)
                }
            }

            exportStatusText = "Applying Studio DSP..."
            exportProgress = 0.50f
            val processed = withContext(Dispatchers.Default) {
                AudioStudioDsp.applyFullFxChain(workingPcm, fxConfig)
            }

            val artworkBytes = withContext(Dispatchers.IO) {
                AudioStudioDsp.extractCoverArtworkBytes(context, song)
            }

            encodeTagAndSave(
                pcm = processed,
                title = targetTitle,
                artist = artist,
                album = album,
                artworkBytes = artworkBytes,
                isRingtone = isRingtone
            )
        }
    }

    fun exportSplitTracks() {
        val uri = activeSourceUri ?: return
        if (splitMarkersMs.isEmpty()) return
        val song = activeSong
        val baseTitle = outputTitle.trim().ifBlank { activeDisplayTitle }
        val artist = activeDisplayArtist
        val album = extractAlbumTag(uri)
        val sortedPoints = (listOf(0L) + splitMarkersMs.sorted() + listOf(sourceDurationMs)).distinct()

        startExportJob {
            val artworkBytes = withContext(Dispatchers.IO) {
                AudioStudioDsp.extractCoverArtworkBytes(context, song)
            }
            val totalParts = (sortedPoints.size - 1).coerceAtLeast(1)
            var lastSaved: StudioExportResult? = null
            var savedCount = 0

            for (i in 0 until totalParts) {
                val segStart = sortedPoints[i]
                val segEnd = sortedPoints[i + 1]
                if (segEnd - segStart < 250L) continue

                exportStatusText = "Exporting part ${i + 1} of $totalParts..."
                val partPcm = AudioStudioDsp.decodeToStereoFloatPcm(
                    context = context,
                    uri = uri,
                    startMs = segStart,
                    endMs = segEnd,
                    onProgress = { p ->
                        exportProgress = ((i + p * 0.5f) / totalParts.toFloat()).coerceIn(0f, 1f)
                    }
                )
                if (partPcm.isEmpty()) continue

                val processed = withContext(Dispatchers.Default) {
                    AudioStudioDsp.applyFullFxChain(partPcm, fxConfig)
                }

                lastSaved = encodeTagAndSave(
                    pcm = processed,
                    title = "$baseTitle (Part ${i + 1})",
                    artist = artist,
                    album = album,
                    artworkBytes = artworkBytes,
                    isRingtone = false,
                    progressBase = (i + 0.5f) / totalParts.toFloat(),
                    progressSpan = 0.5f / totalParts.toFloat()
                )
                savedCount++
            }

            lastBatchExportCount = savedCount
            lastSaved ?: error("No split segments could be exported.")
        }
    }

    fun exportMergedTracks(isRingtone: Boolean = false) {
        if (mergeItems.size < 2) return
        val itemsSnapshot = mergeItems.toList()
        val artSong = itemsSnapshot.getOrNull(mergeArtworkIndex)?.song ?: itemsSnapshot.first().song
        val targetTitle = outputTitle.trim().ifBlank { itemsSnapshot.first().song.title }
        val artist = itemsSnapshot.first().song.artist.ifBlank { "Melovish Studio" }
        val album = extractAlbumTag(artSong.uri)

        startExportJob {
            val decodedTracks = mutableListOf<FloatArray>()
            itemsSnapshot.forEachIndexed { idx, item ->
                exportStatusText = "Decoding ${idx + 1}/${itemsSnapshot.size}: ${item.song.title}"
                val pcm = AudioStudioDsp.decodeToStereoFloatPcm(
                    context = context,
                    uri = item.song.uri,
                    startMs = item.startMs,
                    endMs = item.endMs,
                    onProgress = { p ->
                        exportProgress = ((idx + p) / itemsSnapshot.size.toFloat()) * 0.55f
                    }
                )
                if (pcm.isNotEmpty()) {
                    if (abs(item.volume - 1.0f) > 0.01f) {
                        for (i in pcm.indices) pcm[i] *= item.volume
                    }
                    decodedTracks.add(pcm)
                }
            }

            if (decodedTracks.isEmpty()) error("Failed to decode tracks for merge.")

            exportStatusText = "Stitching tracks (${mergeTransition.label})..."
            exportProgress = 0.62f
            val merged = withContext(Dispatchers.Default) {
                AudioStudioDsp.mergePcmTracks(
                    tracks = decodedTracks,
                    sampleRate = AudioStudioDsp.STUDIO_SAMPLE_RATE,
                    transition = mergeTransition,
                    transitionSec = mergeTransitionSec
                )
            }

            val artworkBytes = withContext(Dispatchers.IO) {
                AudioStudioDsp.extractCoverArtworkBytes(context, artSong)
            }

            encodeTagAndSave(
                pcm = merged,
                title = targetTitle,
                artist = artist,
                album = album,
                artworkBytes = artworkBytes,
                isRingtone = isRingtone,
                progressBase = 0.65f,
                progressSpan = 0.35f
            )
        }
    }

    fun exportMixedTracks(isRingtone: Boolean = false) {
        val baseSong = mixerBaseSong ?: return
        val overlaySong = mixerOverlaySong ?: return
        val targetTitle = outputTitle.trim().ifBlank { baseSong.title }
        val artist = baseSong.artist.ifBlank { "Melovish Studio" }
        val album = extractAlbumTag(baseSong.uri)

        startExportJob {
            exportStatusText = "Decoding Track 1: ${baseSong.title}"
            val pcm1 = AudioStudioDsp.decodeToStereoFloatPcm(
                context = context,
                uri = baseSong.uri,
                onProgress = { exportProgress = it * 0.30f }
            )
            exportStatusText = "Decoding Track 2: ${overlaySong.title}"
            val pcm2 = AudioStudioDsp.decodeToStereoFloatPcm(
                context = context,
                uri = overlaySong.uri,
                onProgress = { exportProgress = 0.30f + it * 0.30f }
            )
            if (pcm1.isEmpty() || pcm2.isEmpty()) error("Could not decode tracks for mixing.")

            exportStatusText = "Mixing dual tracks..."
            exportProgress = 0.65f
            val mixed = withContext(Dispatchers.Default) {
                AudioStudioDsp.mixTwoPcmTracks(
                    base = pcm1,
                    baseVolume = mixerBaseVolume,
                    overlay = pcm2,
                    overlayVolume = mixerOverlayVolume,
                    offsetMs = mixerOffsetMs
                )
            }

            val artworkBytes = withContext(Dispatchers.IO) {
                AudioStudioDsp.extractCoverArtworkBytes(context, baseSong)
            }

            encodeTagAndSave(
                pcm = mixed,
                title = targetTitle,
                artist = artist,
                album = album,
                artworkBytes = artworkBytes,
                isRingtone = isRingtone,
                progressBase = 0.68f,
                progressSpan = 0.32f
            )
        }
    }

    private fun startExportJob(block: suspend () -> StudioExportResult) {
        if (isExporting) return
        pausePreview()
        lastExportError = null
        lastExportResult = null
        lastBatchExportCount = 0
        isExporting = true
        exportProgress = 0f

        exportJob = scope.launch {
            try {
                val res = block()
                exportProgress = 1f
                exportStatusText = "Saved!"
                lastExportResult = res
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    lastExportError = e.message ?: "Export failed."
                }
            } finally {
                isExporting = false
            }
        }
    }

    private suspend fun encodeTagAndSave(
        pcm: FloatArray,
        title: String,
        artist: String,
        album: String,
        artworkBytes: ByteArray?,
        isRingtone: Boolean,
        progressBase: Float = 0.55f,
        progressSpan: Float = 0.45f
    ): StudioExportResult {
        val durationMs = ((pcm.size / 2).toDouble() / AudioStudioDsp.STUDIO_SAMPLE_RATE.toDouble() * 1000.0)
            .toLong()
            .coerceAtLeast(250L)

        val tempFile = File(context.cacheDir, "melovish_studio_${System.currentTimeMillis()}.${outputFormat.extension}")
        try {
            exportStatusText = "Encoding ${outputFormat.label}..."
            when (outputFormat) {
                StudioOutputFormat.M4A_AAC -> AudioStudioDsp.encodePcmToM4a(
                    pcm = pcm,
                    sampleRate = AudioStudioDsp.STUDIO_SAMPLE_RATE,
                    bitrateKbps = outputBitrateKbps,
                    outFile = tempFile,
                    onProgress = { p -> exportProgress = (progressBase + p * progressSpan * 0.85f).coerceIn(0f, 0.96f) }
                )
                StudioOutputFormat.WAV_LOSSLESS -> AudioStudioDsp.encodePcmToWav(
                    pcm = pcm,
                    sampleRate = AudioStudioDsp.STUDIO_SAMPLE_RATE,
                    outFile = tempFile,
                    onProgress = { p -> exportProgress = (progressBase + p * progressSpan * 0.85f).coerceIn(0f, 0.96f) }
                )
            }

            exportStatusText = "Embedding original album art & tags..."
            withContext(Dispatchers.IO) {
                AudioStudioDsp.embedTagsAndArtwork(
                    context = context,
                    audioFile = tempFile,
                    title = title,
                    artist = artist,
                    album = album,
                    artworkBytes = artworkBytes
                )
            }

            exportStatusText = "Saving to Music/Melovish Studio..."
            val savedUri = AudioStudioDsp.saveToMediaStore(
                context = context,
                tempFile = tempFile,
                originalTitle = title,
                artist = artist,
                album = album,
                format = outputFormat,
                durationMs = durationMs,
                isRingtone = isRingtone
            ) ?: error("Failed to write exported file to MediaStore.")

            return StudioExportResult(
                uri = savedUri,
                displayName = "$title.${outputFormat.extension}",
                sizeBytes = tempFile.length(),
                durationMs = durationMs
            )
        } finally {
            try { tempFile.delete() } catch (_: Exception) {}
        }
    }

    private fun extractAlbumTag(uri: Uri): String {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: ""
        } catch (_: Exception) {
            ""
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    // =========================================================================
    // 7. DEFAULT & CONTACT RINGTONE ASSIGNMENT
    // =========================================================================

    fun setAsDefaultRingtone(audioUri: Uri): Boolean {
        return try {
            if (!Settings.System.canWrite(context)) {
                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                false
            } else {
                RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, audioUri)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun assignRingtoneToContact(contactUri: Uri, audioUri: Uri): Boolean {
        return try {
            val values = ContentValues().apply {
                put(ContactsContract.Contacts.CUSTOM_RINGTONE, audioUri.toString())
            }
            context.contentResolver.update(contactUri, values, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun release() {
        stopPreview()
        waveformJob?.cancel()
        exportJob?.cancel()
        scope.cancel()
    }
}

package com.melovish.player

import android.content.Context
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@UnstableApi
class AudioStudioEngine(
    private val context: Context,
    private val manager: MusicManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Active studio tab: 0 = Trim & Split, 1 = FX, 2 = Merge, 3 = Mixer
    var selectedTab by mutableIntStateOf(0)

    // Source track being edited (or imported video/audio)
    var activeSong by mutableStateOf<Song?>(null)
        private set
    var activeSourceUri by mutableStateOf<Uri?>(null)
        private set
    var activeSourceLabel by mutableStateOf("No track selected")
        private set
    var activeSourceDurationMs by mutableLongStateOf(0L)
        private set
    var activeCoverBytes by mutableStateOf<ByteArray?>(null)
        private set

    // Dense 1,200-bar waveform + pinch-to-zoom state (1f..16f)
    var waveformPeaks by mutableStateOf(FloatArray(0))
        private set
    var isLoadingWaveform by mutableStateOf(false)
        private set
    var waveformProgress by mutableFloatStateOf(0f)
        private set
    var zoomScale by mutableFloatStateOf(1f)
    var panFraction by mutableFloatStateOf(0f) // Start position in [0f .. 1f - 1f/zoomScale]

    // Trim, Cut & Split state
    var trimStartMs by mutableLongStateOf(0L)
    var trimEndMs by mutableLongStateOf(0L)
    var cutMode by mutableStateOf(StudioCutMode.KEEP_SELECTION)
    var fadeInSec by mutableFloatStateOf(0f)
    var fadeOutSec by mutableFloatStateOf(0f)
    var fadeCurve by mutableStateOf(StudioFadeCurve.S_CURVE)
    val splitMarkersMs = mutableStateListOf<Long>()

    // Undo stack for selection/trim/marker edits
    private data class TrimSnapshot(
        val startMs: Long,
        val endMs: Long,
        val cutMode: StudioCutMode,
        val fadeIn: Float,
        val fadeOut: Float,
        val markers: List<Long>
    )
    private val undoStack = ArrayDeque<TrimSnapshot>()
    var canUndo by mutableStateOf(false)
        private set

    // Studio FX state
    var fxConfig by mutableStateOf(StudioFxConfig())
        private set

    // Multi-track Merger state
    val mergeTracks = mutableStateListOf<StudioMergeTrack>()
    var mergeTransition by mutableStateOf(StudioMergeTransition.CROSSFADE)
    var mergeTransitionSec by mutableFloatStateOf(2.5f)
    var mergeCoverSourceIndex by mutableIntStateOf(0)

    // Dual-track Mixer state
    var mixerTrackA by mutableStateOf<Song?>(null)
        private set
    var mixerTrackB by mutableStateOf<Song?>(null)
        private set
    var mixerVolA by mutableFloatStateOf(100f)
    var mixerVolB by mutableFloatStateOf(75f)
    var mixerOffsetBMs by mutableLongStateOf(0L)

    // Export & Compression state
    var exportTitle by mutableStateOf("")
    var exportFormat by mutableStateOf(StudioExportFormat.M4A)
    var exportBitrateKbps by mutableIntStateOf(256)
    var saveAsRingtone by mutableStateOf(false)
    var isProcessing by mutableStateOf(false)
        private set
    var processingLabel by mutableStateOf("")
        private set
    var processingProgress by mutableFloatStateOf(0f)
        private set
    var lastExportResult by mutableStateOf<StudioExportResult?>(null)
        private set

    // Isolated Preview Player state (never touches MusicManager's queue)
    private var mediaPlayer: MediaPlayer? = null
    private var previewPosJob: Job? = null
    var isPreviewPlaying by mutableStateOf(false)
        private set
    var previewPositionMs by mutableLongStateOf(0L)
        private set
    var isPreviewLooping by mutableStateOf(true)

    private var waveformJob: Job? = null

    init {
        val seedSong = manager.currentSong ?: manager.allSongs.firstOrNull()
        if (seedSong != null) {
            loadSongForEditing(seedSong)
        }
        val initialMerge = manager.allSongs.take(2).mapIndexed { i, s ->
            StudioMergeTrack(
                id = UUID.randomUUID().toString(),
                song = s,
                trimStartMs = 0L,
                trimEndMs = s.duration,
                volumePercent = 100f
            )
        }
        mergeTracks.addAll(initialMerge)
        if (manager.allSongs.size >= 2) {
            mixerTrackA = manager.allSongs[0]
            mixerTrackB = manager.allSongs[1]
        } else if (manager.allSongs.size == 1) {
            mixerTrackA = manager.allSongs[0]
        }
    }

    fun pushUndoSnapshot() {
        undoStack.addLast(
            TrimSnapshot(
                startMs = trimStartMs,
                endMs = trimEndMs,
                cutMode = cutMode,
                fadeIn = fadeInSec,
                fadeOut = fadeOutSec,
                markers = splitMarkersMs.toList()
            )
        )
        if (undoStack.size > 20) undoStack.removeFirst()
        canUndo = undoStack.isNotEmpty()
    }

    fun undoEdit() {
        val snap = undoStack.removeLastOrNull() ?: return
        canUndo = undoStack.isNotEmpty()
        trimStartMs = snap.startMs
        trimEndMs = snap.endMs.coerceAtLeast(trimStartMs + 200L)
        cutMode = snap.cutMode
        fadeInSec = snap.fadeIn
        fadeOutSec = snap.fadeOut
        splitMarkersMs.clear()
        splitMarkersMs.addAll(snap.markers)
        manager.triggerHapticFeedback(false)
    }

    fun loadSongForEditing(song: Song) {
        stopPreview()
        activeSong = song
        activeSourceUri = song.uri
        activeSourceLabel = "${song.audioFormat} • ${song.sampleRateHz / 1000}kHz"
        activeSourceDurationMs = song.duration.coerceAtLeast(1000L)
        trimStartMs = 0L
        trimEndMs = activeSourceDurationMs
        zoomScale = 1f
        panFraction = 0f
        splitMarkersMs.clear()
        undoStack.clear()
        canUndo = false
        exportTitle = song.title
        lastExportResult = null

        scope.launch {
            activeCoverBytes = AudioStudioDsp.extractOriginalCoverBytes(context, song)
        }
        loadWaveformForUri(song.uri)
    }

    fun loadExternalUri(uri: Uri, displayTitle: String, durationMs: Long) {
        stopPreview()
        activeSong = null
        activeSourceUri = uri
        activeSourceLabel = "Extracted Media • 44.1kHz"
        activeSourceDurationMs = durationMs.coerceAtLeast(1000L)
        trimStartMs = 0L
        trimEndMs = activeSourceDurationMs
        zoomScale = 1f
        panFraction = 0f
        splitMarkersMs.clear()
        undoStack.clear()
        canUndo = false
        activeCoverBytes = null
        exportTitle = displayTitle.substringBeforeLast(".").ifBlank { "Extracted Audio" }
        lastExportResult = null

        loadWaveformForUri(uri)
    }

    private fun loadWaveformForUri(uri: Uri) {
        waveformJob?.cancel()
        isLoadingWaveform = true
        waveformProgress = 0f
        waveformJob = scope.launch {
            val peaks = AudioStudioDsp.extractDenseWaveform(context, uri, 1200) { p ->
                waveformProgress = p
            }
            waveformPeaks = peaks
            isLoadingWaveform = false
        }
    }

    fun setZoom(newScale: Float, newPan: Float = panFraction) {
        val clampedScale = newScale.coerceIn(1f, 16f)
        zoomScale = clampedScale
        val maxPan = (1f - (1f / clampedScale)).coerceAtLeast(0f)
        panFraction = newPan.coerceIn(0f, maxPan)
    }

    fun resetZoom() {
        zoomScale = 1f
        panFraction = 0f
    }

    fun nudgeStart(deltaMs: Long) {
        pushUndoSnapshot()
        val next = (trimStartMs + deltaMs).coerceIn(0L, (trimEndMs - 200L).coerceAtLeast(0L))
        trimStartMs = next
        clampPanToStart(next)
    }

    fun nudgeEnd(deltaMs: Long) {
        pushUndoSnapshot()
        val next = (trimEndMs + deltaMs).coerceIn((trimStartMs + 200L).coerceAtMost(activeSourceDurationMs), activeSourceDurationMs)
        trimEndMs = next
    }

    private fun clampPanToStart(targetMs: Long) {
        if (zoomScale <= 1f || activeSourceDurationMs <= 0L) return
        val targetFrac = targetMs.toFloat() / activeSourceDurationMs.toFloat()
        val span = 1f / zoomScale
        val maxPan = (1f - span).coerceAtLeast(0f)
        if (targetFrac < panFraction) {
            panFraction = targetFrac.coerceIn(0f, maxPan)
        } else if (targetFrac > panFraction + span) {
            panFraction = (targetFrac - span).coerceIn(0f, maxPan)
        }
    }

    fun addSplitMarkerAtCurrent() {
        val pos = previewPositionMs.coerceIn(trimStartMs + 250L, (trimEndMs - 250L).coerceAtLeast(trimStartMs + 500L))
        if (splitMarkersMs.none { kotlin.math.abs(it - pos) < 400L }) {
            pushUndoSnapshot()
            splitMarkersMs.add(pos)
            splitMarkersMs.sort()
            manager.triggerHapticFeedback(true)
            Toast.makeText(context, "Split marker added at ${formatMillisPrecise(pos)}", Toast.LENGTH_SHORT).show()
        }
    }

    fun clearSplitMarkers() {
        if (splitMarkersMs.isNotEmpty()) {
            pushUndoSnapshot()
            splitMarkersMs.clear()
        }
    }

    fun autoTrimSilence() {
        val uri = activeSourceUri ?: return
        if (isProcessing) return
        isProcessing = true
        processingLabel = "Scanning silence..."
        processingProgress = 0.25f

        scope.launch {
            try {
                pushUndoSnapshot()
                val pcm = withContext(Dispatchers.IO) {
                    AudioStudioDsp.decodeUriToPcm(context, uri) { p ->
                        processingProgress = 0.25f + p * 0.65f
                    }
                }
                val (sMs, eMs) = withContext(Dispatchers.Default) {
                    AudioStudioDsp.detectSilenceBounds(pcm)
                }
                trimStartMs = sMs
                trimEndMs = eMs
                processingProgress = 1f
                manager.triggerHapticFeedback(true)
                Toast.makeText(
                    context,
                    "Trimmed silence: ${formatMillisPrecise(sMs)} → ${formatMillisPrecise(eMs)}",
                    Toast.LENGTH_SHORT
                ).show()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Toast.makeText(context, "Could not scan silence", Toast.LENGTH_SHORT).show()
            } finally {
                isProcessing = false
                processingLabel = ""
            }
        }
    }

    fun updateFx(transform: (StudioFxConfig) -> StudioFxConfig) {
        fxConfig = transform(fxConfig)
    }

    fun resetFx() {
        fxConfig = StudioFxConfig()
        manager.triggerHapticFeedback(false)
    }

    fun addMergeSong(song: Song) {
        mergeTracks.add(
            StudioMergeTrack(
                id = UUID.randomUUID().toString(),
                song = song,
                trimStartMs = 0L,
                trimEndMs = song.duration,
                volumePercent = 100f
            )
        )
        if (mergeTracks.size == 1) {
            exportTitle = song.title
            mergeCoverSourceIndex = 0
            scope.launch {
                activeCoverBytes = AudioStudioDsp.extractOriginalCoverBytes(context, song)
            }
        }
    }

    fun removeMergeTrack(index: Int) {
        if (index in mergeTracks.indices) {
            mergeTracks.removeAt(index)
            if (mergeCoverSourceIndex >= mergeTracks.size) {
                mergeCoverSourceIndex = 0
            }
        }
    }

    fun moveMergeTrack(from: Int, to: Int) {
        if (from in mergeTracks.indices && to in mergeTracks.indices && from != to) {
            val item = mergeTracks.removeAt(from)
            mergeTracks.add(to, item)
        }
    }

    fun selectMergeCoverFromTrack(index: Int) {
        if (index in mergeTracks.indices) {
            mergeCoverSourceIndex = index
            val chosenSong = mergeTracks[index].song
            exportTitle = chosenSong.title
            manager.triggerHapticFeedback(false)
            scope.launch {
                activeCoverBytes = AudioStudioDsp.extractOriginalCoverBytes(context, chosenSong)
            }
        }
    }

    fun setMixerA(song: Song) {
        mixerTrackA = song
        exportTitle = song.title
        scope.launch {
            activeCoverBytes = AudioStudioDsp.extractOriginalCoverBytes(context, song)
        }
    }

    fun setMixerB(song: Song) {
        mixerTrackB = song
    }

    fun estimateCompressedBytes(): Long {
        val durationSec = when (selectedTab) {
            2 -> mergeTracks.sumOf { (it.trimEndMs - it.trimStartMs).coerceAtLeast(0L) } / 1000.0
            3 -> {
                val aSec = (mixerTrackA?.duration ?: 0L) / 1000.0
                val bSec = ((mixerTrackB?.duration ?: 0L) + mixerOffsetBMs.coerceAtLeast(0L)) / 1000.0
                kotlin.math.max(aSec, bSec)
            }
            else -> {
                val spanMs = when (cutMode) {
                    StudioCutMode.KEEP_SELECTION -> (trimEndMs - trimStartMs).coerceAtLeast(0L)
                    StudioCutMode.REMOVE_MIDDLE -> (activeSourceDurationMs - (trimEndMs - trimStartMs)).coerceAtLeast(0L)
                }
                val speedDiv = fxConfig.speed.coerceIn(0.5f, 2.0f).toDouble()
                (spanMs / 1000.0) / speedDiv
            }
        }
        return when (exportFormat) {
            StudioExportFormat.WAV -> (durationSec * 44100 * 2 * 2).toLong()
            StudioExportFormat.M4A -> ((durationSec * exportBitrateKbps * 1000.0) / 8.0).toLong()
        }
    }

    fun togglePreview() {
        if (isPreviewPlaying) {
            stopPreview()
            return
        }
        val uri = when (selectedTab) {
            2 -> mergeTracks.firstOrNull()?.song?.uri
            3 -> mixerTrackA?.uri
            else -> activeSourceUri
        } ?: return

        try {
            stopPreview()
            val mp = MediaPlayer().apply {
                setDataSource(context, uri)
                prepare()
                val startMs = if (selectedTab == 0) trimStartMs.coerceAtLeast(0L) else 0L
                seekTo(startMs.toInt())
                start()
            }
            mediaPlayer = mp
            isPreviewPlaying = true
            previewPositionMs = if (selectedTab == 0) trimStartMs else 0L

            previewPosJob = scope.launch {
                while (isPreviewPlaying) {
                    val cur = try { mp.currentPosition.toLong() } catch (_: Exception) { break }
                    previewPositionMs = cur
                    if (selectedTab == 0 && cur >= trimEndMs) {
                        if (isPreviewLooping) {
                            try { mp.seekTo(trimStartMs.toInt()) } catch (_: Exception) {}
                        } else {
                            stopPreview()
                            break
                        }
                    }
                    delay(50L)
                }
            }
        } catch (_: Exception) {
            stopPreview()
        }
    }

    fun stopPreview() {
        previewPosJob?.cancel()
        previewPosJob = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {}
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        isPreviewPlaying = false
    }

    fun exportStudioOutput(onFinished: (StudioExportResult) -> Unit = {}) {
        if (isProcessing) return
        stopPreview()
        isProcessing = true
        processingProgress = 0.05f
        lastExportResult = null

        val baseTitle = exportTitle.trim().ifBlank {
            when (selectedTab) {
                2 -> mergeTracks.firstOrNull()?.song?.title ?: "Merged Track"
                3 -> mixerTrackA?.title ?: "Mixed Track"
                else -> activeSong?.title ?: "Edited Track"
            }
        }
        val artistTag = when (selectedTab) {
            2 -> mergeTracks.firstOrNull()?.song?.artist ?: activeSong?.artist ?: ""
            3 -> mixerTrackA?.artist ?: activeSong?.artist ?: ""
            else -> activeSong?.artist ?: ""
        }
        val albumTag = when (selectedTab) {
            2 -> mergeTracks.firstOrNull()?.song?.album ?: activeSong?.album ?: ""
            3 -> mixerTrackA?.album ?: activeSong?.album ?: ""
            else -> activeSong?.album ?: ""
        }

        scope.launch {
            try {
                val finalPcm = when (selectedTab) {
                    2 -> {
                        require(mergeTracks.isNotEmpty()) { "Select at least 1 track to merge." }
                        processingLabel = "Decoding & merging tracks..."
                        val merged = AudioStudioDsp.mergeTracks(
                            context = context,
                            tracks = mergeTracks.toList(),
                            transition = mergeTransition,
                            transitionSec = mergeTransitionSec
                        ) { p -> processingProgress = 0.05f + p * 0.50f }
                        processingLabel = "Applying studio FX & fades..."
                        val faded = AudioStudioDsp.applyFades(merged, fadeInSec, fadeOutSec, fadeCurve)
                        AudioStudioDsp.applyFxChain(faded, fxConfig)
                    }
                    3 -> {
                        val songA = mixerTrackA ?: error("Select Track A first.")
                        val songB = mixerTrackB ?: error("Select Track B first.")
                        processingLabel = "Decoding tracks for mix..."
                        val pcmA = AudioStudioDsp.decodeUriToPcm(context, songA.uri) { p ->
                            processingProgress = 0.05f + p * 0.25f
                        }
                        val pcmB = AudioStudioDsp.decodeUriToPcm(context, songB.uri) { p ->
                            processingProgress = 0.30f + p * 0.25f
                        }
                        processingLabel = "Mixing audio layers..."
                        val mixed = AudioStudioDsp.mixDualTracks(pcmA, pcmB, mixerVolA, mixerVolB, mixerOffsetBMs)
                        val faded = AudioStudioDsp.applyFades(mixed, fadeInSec, fadeOutSec, fadeCurve)
                        AudioStudioDsp.applyFxChain(faded, fxConfig)
                    }
                    else -> {
                        val srcUri = activeSourceUri ?: error("Select a track first.")
                        processingLabel = "Decoding audio stream..."
                        val decoded = AudioStudioDsp.decodeUriToPcm(context, srcUri) { p ->
                            processingProgress = 0.05f + p * 0.35f
                        }
                        processingLabel = "Trimming & shaping audio..."
                        val trimmed = AudioStudioDsp.applyTrimOrCut(decoded, trimStartMs, trimEndMs, cutMode)
                        val faded = AudioStudioDsp.applyFades(trimmed, fadeInSec, fadeOutSec, fadeCurve)
                        processingProgress = 0.55f
                        AudioStudioDsp.applyFxChain(faded, fxConfig)
                    }
                }

                processingLabel = "Encoding ${exportFormat.label} & saving..."
                val result = AudioStudioDsp.encodeAndSaveToMediaStore(
                    context = context,
                    pcm = finalPcm,
                    meta = StudioExportMetadata(
                        title = baseTitle,
                        artist = artistTag,
                        album = albumTag,
                        coverBytes = activeCoverBytes,
                        format = exportFormat,
                        bitrateKbps = exportBitrateKbps,
                        saveAsRingtone = saveAsRingtone
                    )
                ) { p ->
                    processingProgress = 0.65f + p * 0.35f
                }

                if (saveAsRingtone) {
                    applyUriAsRingtone(result.uri)
                }

                lastExportResult = result
                manager.triggerHapticFeedback(true)
                manager.scanStorage()
                Toast.makeText(context, "Saved: ${result.displayName}", Toast.LENGTH_SHORT).show()
                onFinished(result)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Toast.makeText(context, e.message ?: "Export failed", Toast.LENGTH_LONG).show()
            } finally {
                isProcessing = false
                processingLabel = ""
                processingProgress = 0f
            }
        }
    }

    private fun applyUriAsRingtone(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(context)) {
            Toast.makeText(context, "Saved to Ringtones. Allow Modify System Settings to set default ringtone.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
            Toast.makeText(context, "Set as default ringtone!", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {}
    }

    fun playSavedResultInMelovish(result: StudioExportResult) {
        stopPreview()
        val matched = manager.allSongs.find { it.uri == result.uri || it.title.equals(result.displayName.substringBeforeLast("."), ignoreCase = true) }
        if (matched != null) {
            manager.playSong(matched, manager.getSortedSongs(), "Melovish Studio")
        } else {
            val fallbackSong = Song(
                id = System.currentTimeMillis(),
                title = result.displayName.substringBeforeLast("."),
                artist = activeSong?.artist ?: "",
                album = activeSong?.album ?: "Melovish Studio",
                albumId = 0L,
                duration = result.durationMs,
                size = result.sizeBytes,
                uri = result.uri,
                path = "",
                folderName = "Melovish Studio"
            )
            manager.playSong(fallbackSong, listOf(fallbackSong), "Melovish Studio")
        }
    }

    fun release() {
        waveformJob?.cancel()
        stopPreview()
    }
}

fun formatMillisPrecise(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val tenths = (safe % 1000L) / 100L
    return String.format(java.util.Locale.US, "%02d:%02d.%d", mins, secs, tenths)
}

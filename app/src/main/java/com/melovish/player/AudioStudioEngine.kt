package com.melovish.player

import android.content.ComponentCallbacks2
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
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

class AudioStudioEngine(context: Context) {

    companion object {
        private val waveformCache = LinkedHashMap<String, StudioWaveformData>(24, 0.75f, true)
        private val tempFilePrefixes = arrayOf(
            "melovish_fast_",
            "melovish_studio_",
            "melovish_split_",
            "melovish_merge_",
            "studio_art_"
        )

        init {
            MelovishApp.registerTrimMemoryListener { level ->
                trimWaveformCache(level)
            }
        }

        @Synchronized
        private fun getCachedWaveform(key: String): StudioWaveformData? = waveformCache[key]

        @Synchronized
        private fun putCachedWaveform(key: String, data: StudioWaveformData) {
            if (data.isEmpty) return
            waveformCache[key] = data
            if (waveformCache.size > 24) {
                val firstKey = waveformCache.entries.firstOrNull()?.key
                if (firstKey != null) waveformCache.remove(firstKey)
            }
        }

        @Synchronized
        fun trimWaveformCache(level: Int) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE
            ) {
                waveformCache.clear()
            }
        }
    }

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException && BuildConfig.DEBUG) {
            throwable.printStackTrace()
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)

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
    var isSourceMp3 by mutableStateOf(false)
        private set
    var isSourceAac by mutableStateOf(false)
        private set

    // Real Dynamic + Tonal Waveform State
    var waveformData by mutableStateOf(StudioWaveformData())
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
    private var isPreviewPrepared: Boolean = false
    private var previewSessionToken: Int = 0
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
    @Volatile private var waveformSessionToken: Int = 0
    @Volatile private var exportSessionToken: Int = 0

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

    private fun postWaveformProgress(value: Float, token: Int) {
        if (token != waveformSessionToken) return
        val clamped = value.coerceIn(0f, 1f)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            waveformLoadProgress = clamped
        } else {
            mainHandler.post {
                if (token == waveformSessionToken) {
                    waveformLoadProgress = clamped
                }
            }
        }
    }

    private fun postExportProgress(value: Float, token: Int) {
        if (token != exportSessionToken) return
        val clamped = value.coerceIn(0f, 1f)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            exportProgress = clamped
        } else {
            mainHandler.post {
                if (token == exportSessionToken) {
                    exportProgress = clamped
                }
            }
        }
    }

    private fun seekMediaPlayerAccurate(mp: MediaPlayer, targetMs: Long) {
        val safeMs = targetMs.coerceAtLeast(0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mp.seekTo(safeMs, MediaPlayer.SEEK_CLOSEST)
        } else {
            mp.seekTo(safeMs.toInt())
        }
    }

    private fun pruneStaleStudioTempFiles() {
        try {
            val cutoffMs = System.currentTimeMillis() - (6L * 60L * 60L * 1000L)
            appContext.cacheDir.listFiles { file ->
                file.isFile && tempFilePrefixes.any { prefix -> file.name.startsWith(prefix) }
            }?.forEach { file ->
                if (file.lastModified() < cutoffMs) {
                    try { file.delete() } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}
    }

    fun isDirectMp3Available(): Boolean {
        return when (activeTab) {
            StudioTab.TRIM, StudioTab.FX -> {
                isSourceMp3 &&
                    !fxConfig.hasAnyProcessing() &&
                    insertClipSong == null &&
                    insertSilenceMs == 0L
            }
            StudioTab.MERGE -> {
                mergeItems.size >= 2 &&
                    mergeTransition == StudioMergeTransition.GAPLESS &&
                    mergeItems.all { item ->
                        abs(item.volume - 1.0f) < 0.01f &&
                            (item.song.path.endsWith(".mp3", ignoreCase = true) ||
                                item.song.audioFormat.equals("MP3", ignoreCase = true))
                    }
            }
            StudioTab.MIXER -> false
        }
    }

    fun directMp3UnavailableReason(): String? {
        if (isDirectMp3Available()) return null
        return when (activeTab) {
            StudioTab.MIXER -> "MP3 Direct is for lossless trim/merge. Dual-track Mixer exports as M4A or WAV."
            StudioTab.MERGE -> "MP3 Direct requires all MP3 tracks with Gapless mode & 100% volume. Using M4A (AAC) instead."
            StudioTab.TRIM, StudioTab.FX -> {
                if (!isSourceMp3) {
                    "Source file is not MP3. Use M4A (AAC) or WAV for re-encoding."
                } else {
                    "Baked FX / Fades / Insert require M4A (AAC) or WAV encoding."
                }
            }
        }
    }

    // =========================================================================
    // 1. LOADING TRACKS & VIDEO-TO-AUDIO
    // =========================================================================

    private fun resetTransientSourceState() {
        insertClipSong = null
        insertSilenceMs = 0L
        insertTimestampMs = 0L
        insertSpliceMode = true
        lastExportError = null
        lastExportResult = null
        lastBatchExportCount = 0
        splitMarkersMs.clear()
        fxConfig = StudioFxConfig()
        clearHistory()
    }

    fun loadSong(song: Song) {
        stopPreview()
        resetTransientSourceState()
        activeSong = song
        externalSourceUri = null
        externalSourceTitle = ""
        val hasKnownDur = song.duration > 0L
        val dur = song.duration.coerceAtLeast(1000L)
        sourceDurationMs = dur
        trimStartMs = 0L
        trimEndMs = dur
        outputTitle = song.title
        if (mixerBaseSong == null) mixerBaseSong = song

        val looksMp3 = song.path.endsWith(".mp3", ignoreCase = true) ||
            song.audioFormat.equals("MP3", ignoreCase = true)
        isSourceMp3 = looksMp3
        isSourceAac = song.path.endsWith(".m4a", ignoreCase = true) ||
            song.path.endsWith(".aac", ignoreCase = true) ||
            song.audioFormat.equals("M4A", ignoreCase = true) ||
            song.audioFormat.equals("AAC", ignoreCase = true)

        outputFormat = if (looksMp3) StudioOutputFormat.MP3_DIRECT else StudioOutputFormat.M4A_AAC
        loadWaveformAndMimeForUri(song.uri, resolveDurationIfMissing = !hasKnownDur)
    }

    fun loadExternalMedia(uri: Uri) {
        stopPreview()
        resetTransientSourceState()
        activeSong = null
        externalSourceUri = uri
        externalSourceTitle = "Extracted Audio"
        outputTitle = "Extracted Audio"

        waveformJob?.cancel()
        val token = ++waveformSessionToken
        waveformJob = scope.launch {
            isLoadingWaveform = true
            waveformLoadProgress = 0f
            val (resolvedName, dur, mime) = withContext(Dispatchers.IO) {
                val name = resolveFileNameFromUri(uri)
                    .substringBeforeLast('.')
                    .ifBlank { "Extracted Audio" }
                val duration = AudioStudioDsp.getMediaDurationMs(appContext, uri)
                val trackMime = AudioStudioDsp.getAudioTrackMime(appContext, uri)
                Triple(name, duration, trackMime)
            }
            if (token != waveformSessionToken) return@launch
            externalSourceTitle = resolvedName
            outputTitle = resolvedName
            sourceDurationMs = dur.coerceAtLeast(1000L)
            trimStartMs = 0L
            trimEndMs = sourceDurationMs
            insertTimestampMs = 0L
            isSourceMp3 = AudioStudioDsp.isMp3Mime(mime)
            isSourceAac = AudioStudioDsp.isAacMime(mime)
            outputFormat = if (isSourceMp3) StudioOutputFormat.MP3_DIRECT else StudioOutputFormat.M4A_AAC
            loadWaveformSuspend(uri, token)
        }
    }

    private fun loadWaveformAndMimeForUri(uri: Uri, resolveDurationIfMissing: Boolean = false) {
        waveformJob?.cancel()
        val token = ++waveformSessionToken
        waveformJob = scope.launch {
            val (mime, probedDur) = withContext(Dispatchers.IO) {
                val m = AudioStudioDsp.getAudioTrackMime(appContext, uri)
                val d = if (resolveDurationIfMissing) AudioStudioDsp.getMediaDurationMs(appContext, uri) else 0L
                m to d
            }
            if (token != waveformSessionToken) return@launch
            if (mime != null) {
                isSourceMp3 = AudioStudioDsp.isMp3Mime(mime)
                isSourceAac = AudioStudioDsp.isAacMime(mime)
            }
            if (resolveDurationIfMissing && probedDur > 1000L) {
                val oldDur = sourceDurationMs
                sourceDurationMs = probedDur
                if (trimEndMs == oldDur) {
                    trimEndMs = probedDur
                }
            }
            loadWaveformSuspend(uri, token)
        }
    }

    private suspend fun loadWaveformSuspend(uri: Uri, token: Int) {
        val cacheKey = uri.toString()
        val cached = getCachedWaveform(cacheKey)
        if (cached != null) {
            if (token == waveformSessionToken) {
                waveformData = cached
                waveformLoadProgress = 1f
                isLoadingWaveform = false
            }
            return
        }

        isLoadingWaveform = true
        waveformLoadProgress = 0f
        waveformData = StudioWaveformData()
        try {
            val extracted = AudioStudioDsp.extractWaveformData(
                context = appContext,
                uri = uri,
                samplePoints = 180,
                onProgress = { p -> postWaveformProgress(p, token) }
            )
            if (token == waveformSessionToken) {
                waveformData = extracted
                putCachedWaveform(cacheKey, extracted)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        } finally {
            if (token == waveformSessionToken) {
                isLoadingWaveform = false
            }
        }
    }

    private fun resolveFileNameFromUri(uri: Uri): String {
        return try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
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
        if (waveformData.isEmpty || sourceDurationMs <= 1000L) return false
        pushUndoState()
        val (s, e) = AudioStudioDsp.detectSilenceBounds(waveformData, sourceDurationMs)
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
            applyLivePreviewParams(applyPlaybackParams = isPreviewPlaying)
        }
    }

    fun resetFx() {
        pushUndoState()
        fxConfig = StudioFxConfig(cutMode = fxConfig.cutMode)
        applyLivePreviewParams(applyPlaybackParams = isPreviewPlaying)
    }

    // =========================================================================
    // 3. ISOLATED PREVIEW PLAYER (Non-Blocking prepareAsync + Frame-Accurate Seek)
    // =========================================================================

    @OptIn(UnstableApi::class)
    private fun pauseMainPlayerIfPlaying() {
        try {
            val main = MusicManager.activeInstance
            if (main != null && (main.isPlaying || main.player.isPlaying)) {
                main.togglePlayPause()
            }
        } catch (_: Exception) {}
    }

    fun togglePreview() {
        if (isPreviewPlaying) {
            pausePreview()
        } else {
            startPreview()
        }
    }

    private fun startPreview() {
        val uri = activeSourceUri ?: return
        pauseMainPlayerIfPlaying()

        val existing = previewPlayer
        if (existing != null && isPreviewPrepared) {
            beginPreparedPreview(existing)
            return
        }

        // Tear down any unprepared or stale instance before creating a fresh one
        stopPreview()
        val sessionToken = ++previewSessionToken

        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setOnPreparedListener { preparedMp ->
                    if (sessionToken != previewSessionToken || previewPlayer !== preparedMp) {
                        try { preparedMp.release() } catch (_: Exception) {}
                        return@setOnPreparedListener
                    }
                    isPreviewPrepared = true
                    beginPreparedPreview(preparedMp)
                }
                setOnCompletionListener { completedMp ->
                    if (sessionToken != previewSessionToken || previewPlayer !== completedMp) return@setOnCompletionListener
                    if (isPreviewLooping) {
                        val startTarget = if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) trimStartMs else 0L
                        try {
                            seekMediaPlayerAccurate(completedMp, startTarget)
                            completedMp.start()
                        } catch (_: Exception) {
                            isPreviewPlaying = false
                        }
                    } else {
                        isPreviewPlaying = false
                    }
                }
                setOnErrorListener { errorMp, _, _ ->
                    if (sessionToken == previewSessionToken && previewPlayer === errorMp) {
                        stopPreview()
                    }
                    true
                }
                setDataSource(appContext, uri)
                prepareAsync()
            }
            previewPlayer = mp
            isPreviewPrepared = false
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) e.printStackTrace()
            stopPreview()
        }
    }

    private fun beginPreparedPreview(mp: MediaPlayer) {
        try {
            val startTarget = if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) {
                if (previewPositionMs in trimStartMs until (trimEndMs - 150L)) previewPositionMs else trimStartMs
            } else {
                val cur = if (previewPositionMs in 0L until (sourceDurationMs - 150L)) previewPositionMs else 0L
                if (cur in trimStartMs until trimEndMs) {
                    if (trimStartMs > 0L) 0L else trimEndMs.coerceAtMost(sourceDurationMs)
                } else {
                    cur
                }
            }
            seekMediaPlayerAccurate(mp, startTarget)
            applyLivePreviewParams(applyPlaybackParams = true)
            if (!mp.isPlaying) {
                mp.start()
            }
            isPreviewPlaying = true
            startPreviewPoller()
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) e.printStackTrace()
            stopPreview()
        }
    }

    private fun applyLivePreviewParams(applyPlaybackParams: Boolean = false) {
        val mp = previewPlayer ?: return
        if (!isPreviewPrepared) return
        try {
            val vol = fxConfig.gainMultiplier.coerceIn(0f, 1f)
            val leftVol = if (fxConfig.pan > 0f) vol * (1f - fxConfig.pan) else vol
            val rightVol = if (fxConfig.pan < 0f) vol * (1f + fxConfig.pan) else vol
            mp.setVolume(leftVol.coerceIn(0f, 1f), rightVol.coerceIn(0f, 1f))

            if (applyPlaybackParams) {
                val pitchFactor = 2.0.pow(fxConfig.pitchSemitones / 12.0).toFloat().coerceIn(0.5f, 2.0f)
                val params = PlaybackParams()
                    .setSpeed(fxConfig.tempo.coerceIn(0.5f, 2.0f))
                    .setPitch(pitchFactor)
                mp.playbackParams = params
            }
        } catch (_: Exception) {}
    }

    private fun startPreviewPoller() {
        previewPollJob?.cancel()
        previewPollJob = scope.launch {
            while (isActive && isPreviewPlaying) {
                val mp = previewPlayer ?: break
                if (!isPreviewPrepared) break
                try {
                    val pos = mp.currentPosition.toLong()
                    previewPositionMs = pos

                    if (fxConfig.cutMode == StudioCutMode.KEEP_SELECTION) {
                        if (pos >= trimEndMs) {
                            if (isPreviewLooping) {
                                seekMediaPlayerAccurate(mp, trimStartMs)
                            } else {
                                pausePreview()
                                previewPositionMs = trimStartMs
                            }
                        }
                    } else if (pos in trimStartMs until trimEndMs) {
                        if (trimEndMs < sourceDurationMs - 100L) {
                            seekMediaPlayerAccurate(mp, trimEndMs)
                        } else if (isPreviewLooping) {
                            val loopBack = if (trimStartMs > 0L) 0L else trimEndMs
                            seekMediaPlayerAccurate(mp, loopBack)
                        } else {
                            pausePreview()
                            previewPositionMs = 0L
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
        if (!isPreviewPrepared) return
        try {
            previewPlayer?.let { seekMediaPlayerAccurate(it, clamped) }
        } catch (_: Exception) {}
    }

    fun pausePreview() {
        previewPollJob?.cancel()
        try {
            if (isPreviewPrepared && previewPlayer?.isPlaying == true) {
                previewPlayer?.pause()
            }
        } catch (_: Exception) {}
        isPreviewPlaying = false
    }

    fun stopPreview() {
        previewSessionToken++
        previewPollJob?.cancel()
        previewPollJob = null
        val mp = previewPlayer
        previewPlayer = null
        isPreviewPrepared = false
        isPreviewPlaying = false
        previewPositionMs = trimStartMs
        if (mp != null) {
            try { mp.stop() } catch (_: Exception) {}
            try { mp.release() } catch (_: Exception) {}
        }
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
            when {
                mergeItems.isEmpty() -> mergeArtworkIndex = 0
                idx < mergeArtworkIndex -> mergeArtworkIndex--
                mergeArtworkIndex >= mergeItems.size -> mergeArtworkIndex = mergeItems.lastIndex
            }
        }
    }

    fun moveMergeItem(fromIdx: Int, toIdx: Int) {
        if (fromIdx !in mergeItems.indices || toIdx !in mergeItems.indices || fromIdx == toIdx) return
        val item = mergeItems.removeAt(fromIdx)
        mergeItems.add(toIdx, item)
        mergeArtworkIndex = when {
            mergeArtworkIndex == fromIdx -> toIdx
            fromIdx < mergeArtworkIndex && mergeArtworkIndex <= toIdx -> mergeArtworkIndex - 1
            toIdx <= mergeArtworkIndex && mergeArtworkIndex < fromIdx -> mergeArtworkIndex + 1
            else -> mergeArtworkIndex
        }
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
        val effectiveFmt = if (outputFormat == StudioOutputFormat.MP3_DIRECT && !isDirectMp3Available()) {
            StudioOutputFormat.M4A_AAC
        } else {
            outputFormat
        }
        return AudioStudioDsp.estimateExportSizeBytes(
            durationMs = estimatedOutputDurationMs(),
            format = effectiveFmt,
            bitrateKbps = outputBitrateKbps
        )
    }

    // =========================================================================
    // 6. FAST EXPORT PIPELINES (HEAP-SCOPED PCM + INSTANT STREAM-COPY)
    // =========================================================================

    fun cancelExport() {
        exportSessionToken++
        exportJob?.cancel()
        exportJob = null
        isExporting = false
        exportProgress = 0f
        exportStatusText = ""
    }

    fun exportTrimOrFx(isRingtone: Boolean = false) {
        val uri = activeSourceUri ?: return
        val song = activeSong
        val targetTitle = outputTitle.trim().ifBlank { activeDisplayTitle }
        val artist = activeDisplayArtist
        val noFxOrInsert = !fxConfig.hasAnyProcessing() && insertClipSong == null && insertSilenceMs == 0L
        val fxSnapshot = fxConfig
        val startSnap = trimStartMs
        val endSnap = trimEndMs
        val durSnap = sourceDurationMs
        val insertClipSnap = insertClipSong
        val insertSilenceSnap = insertSilenceMs
        val insertTsSnap = insertTimestampMs
        val insertSpliceSnap = insertSpliceMode
        val bitrateSnap = outputBitrateKbps
        val srcMp3Snap = isSourceMp3
        val srcAacSnap = isSourceAac

        val chosenFormat = if (outputFormat == StudioOutputFormat.MP3_DIRECT && !isDirectMp3Available()) {
            StudioOutputFormat.M4A_AAC
        } else {
            outputFormat
        }

        startExportJob { token ->
            val (album, artworkBytes) = withContext(Dispatchers.IO) {
                val alb = song?.album?.takeIf { it.isNotBlank() } ?: extractAlbumTag(uri)
                val art = AudioStudioDsp.extractCoverArtworkBytes(appContext, song)
                alb to art
            }

            // FAST PATH 1: Instant Lossless MP3 Frame Slicing (< 0.5s)
            if (chosenFormat == StudioOutputFormat.MP3_DIRECT && srcMp3Snap && noFxOrInsert) {
                val ranges = if (fxSnapshot.cutMode == StudioCutMode.KEEP_SELECTION) {
                    listOf(startSnap to endSnap)
                } else {
                    listOf(0L to startSnap, endSnap to durSnap).filter { it.second - it.first > 100L }
                }
                val fastDurMs = ranges.sumOf { (it.second - it.first).coerceAtLeast(0L) }.coerceAtLeast(250L)
                val tempMp3 = File(appContext.cacheDir, "melovish_fast_${System.currentTimeMillis()}.mp3")
                try {
                    exportStatusText = "Fast lossless MP3 slicing..."
                    val ok = AudioStudioDsp.streamCopyMp3Ranges(
                        context = appContext,
                        uri = uri,
                        rangesMs = ranges,
                        outFile = tempMp3,
                        onProgress = { postExportProgress(it * 0.85f, token) }
                    )
                    if (ok && tempMp3.length() > 0L) {
                        return@startExportJob finalizeFileWithTagsAndSave(
                            tempFile = tempMp3,
                            format = StudioOutputFormat.MP3_DIRECT,
                            title = targetTitle,
                            artist = artist,
                            album = album,
                            artworkBytes = artworkBytes,
                            durationMs = fastDurMs,
                            isRingtone = isRingtone,
                            token = token
                        )
                    }
                } finally {
                    try { tempMp3.delete() } catch (_: Exception) {}
                }
            }

            // FAST PATH 2: Instant Lossless M4A Stream-Copy Trim (< 0.5s)
            if (chosenFormat == StudioOutputFormat.M4A_AAC &&
                srcAacSnap &&
                noFxOrInsert &&
                fxSnapshot.cutMode == StudioCutMode.KEEP_SELECTION
            ) {
                val tempM4a = File(appContext.cacheDir, "melovish_fast_${System.currentTimeMillis()}.m4a")
                try {
                    exportStatusText = "Fast lossless M4A trim..."
                    val ok = AudioStudioDsp.streamCopyM4aTrim(
                        context = appContext,
                        uri = uri,
                        startMs = startSnap,
                        endMs = endSnap,
                        outFile = tempM4a,
                        onProgress = { postExportProgress(it * 0.85f, token) }
                    )
                    if (ok && tempM4a.length() > 0L) {
                        return@startExportJob finalizeFileWithTagsAndSave(
                            tempFile = tempM4a,
                            format = StudioOutputFormat.M4A_AAC,
                            title = targetTitle,
                            artist = artist,
                            album = album,
                            artworkBytes = artworkBytes,
                            durationMs = (endSnap - startSnap).coerceAtLeast(250L),
                            isRingtone = isRingtone,
                            token = token
                        )
                    }
                } finally {
                    try { tempM4a.delete() } catch (_: Exception) {}
                }
            }

            // FULL DSP PATH (Isolated helper ensures source/intermediate PCM buffers are GC-eligible before encoding)
            val processed = decodeAndProcessTrimPcm(
                uri = uri,
                fxSnapshot = fxSnapshot,
                startSnap = startSnap,
                endSnap = endSnap,
                insertClipSnap = insertClipSnap,
                insertSilenceSnap = insertSilenceSnap,
                insertTsSnap = insertTsSnap,
                insertSpliceSnap = insertSpliceSnap,
                token = token
            )

            encodeTagAndSave(
                pcm = processed,
                format = chosenFormat,
                bitrateKbps = bitrateSnap,
                title = targetTitle,
                artist = artist,
                album = album,
                artworkBytes = artworkBytes,
                isRingtone = isRingtone,
                token = token
            )
        }
    }

    private suspend fun decodeAndProcessTrimPcm(
        uri: Uri,
        fxSnapshot: StudioFxConfig,
        startSnap: Long,
        endSnap: Long,
        insertClipSnap: Song?,
        insertSilenceSnap: Long,
        insertTsSnap: Long,
        insertSpliceSnap: Boolean,
        token: Int
    ): FloatArray {
        exportStatusText = "Decoding audio..."
        var workingPcm = if (fxSnapshot.cutMode == StudioCutMode.KEEP_SELECTION) {
            AudioStudioDsp.decodeToStereoFloatPcm(
                context = appContext,
                uri = uri,
                startMs = startSnap,
                endMs = endSnap,
                onProgress = { postExportProgress(it * 0.42f, token) }
            )
        } else {
            val full = AudioStudioDsp.decodeToStereoFloatPcm(
                context = appContext,
                uri = uri,
                onProgress = { postExportProgress(it * 0.36f, token) }
            )
            exportStatusText = "Removing middle section..."
            withContext(Dispatchers.Default) {
                AudioStudioDsp.removeMiddleWithMicroCrossfade(
                    fullPcm = full,
                    sampleRate = AudioStudioDsp.STUDIO_SAMPLE_RATE,
                    cutStartMs = startSnap,
                    cutEndMs = endSnap
                )
            }
        }

        if (workingPcm.isEmpty()) error("Could not decode audio stream.")

        if (insertSilenceSnap > 0L) {
            exportStatusText = "Inserting silence..."
            val prev = workingPcm
            workingPcm = withContext(Dispatchers.Default) {
                val silence = AudioStudioDsp.generateSilencePcm(insertSilenceSnap)
                val relTs = (insertTsSnap - if (fxSnapshot.cutMode == StudioCutMode.KEEP_SELECTION) startSnap else 0L)
                    .coerceAtLeast(0L)
                AudioStudioDsp.insertPcmAtTimestamp(prev, silence, relTs, insertSpliceSnap)
            }
        } else if (insertClipSnap != null) {
            exportStatusText = "Inserting clip..."
            val clipPcm = AudioStudioDsp.decodeToStereoFloatPcm(appContext, insertClipSnap.uri)
            if (clipPcm.isNotEmpty()) {
                val prev = workingPcm
                workingPcm = withContext(Dispatchers.Default) {
                    val relTs = (insertTsSnap - if (fxSnapshot.cutMode == StudioCutMode.KEEP_SELECTION) startSnap else 0L)
                        .coerceAtLeast(0L)
                    AudioStudioDsp.insertPcmAtTimestamp(prev, clipPcm, relTs, insertSpliceSnap)
                }
            }
        }

        exportStatusText = "Applying Studio DSP..."
        postExportProgress(0.50f, token)
        return withContext(Dispatchers.Default) {
            AudioStudioDsp.applyFullFxChain(workingPcm, fxSnapshot)
        }
    }

    fun exportSplitTracks() {
        val uri = activeSourceUri ?: return
        if (splitMarkersMs.isEmpty()) return
        val song = activeSong
        val baseTitle = outputTitle.trim().ifBlank { activeDisplayTitle }
        val artist = activeDisplayArtist
        val sortedPoints = (listOf(0L) + splitMarkersMs.sorted() + listOf(sourceDurationMs)).distinct()
        val fxSnapshot = fxConfig
        val bitrateSnap = outputBitrateKbps
        val srcMp3Snap = isSourceMp3
        val chosenFormat = if (outputFormat == StudioOutputFormat.MP3_DIRECT && !isDirectMp3Available()) {
            StudioOutputFormat.M4A_AAC
        } else {
            outputFormat
        }
        val noFx = !fxSnapshot.hasAnyProcessing()

        startExportJob { token ->
            val (album, artworkBytes) = withContext(Dispatchers.IO) {
                val alb = song?.album?.takeIf { it.isNotBlank() } ?: extractAlbumTag(uri)
                val art = AudioStudioDsp.extractCoverArtworkBytes(appContext, song)
                alb to art
            }
            val totalParts = (sortedPoints.size - 1).coerceAtLeast(1)
            var lastSaved: StudioExportResult? = null
            var savedCount = 0

            for (i in 0 until totalParts) {
                val segStart = sortedPoints[i]
                val segEnd = sortedPoints[i + 1]
                if (segEnd - segStart < 250L) continue
                val partTitle = "$baseTitle (Part ${i + 1})"

                exportStatusText = "Exporting part ${i + 1} of $totalParts..."

                if (chosenFormat == StudioOutputFormat.MP3_DIRECT && srcMp3Snap && noFx) {
                    val tempMp3 = File(appContext.cacheDir, "melovish_split_${System.currentTimeMillis()}_$i.mp3")
                    try {
                        val ok = AudioStudioDsp.streamCopyMp3Ranges(
                            context = appContext,
                            uri = uri,
                            rangesMs = listOf(segStart to segEnd),
                            outFile = tempMp3,
                            onProgress = { p -> postExportProgress(((i + p) / totalParts.toFloat()).coerceIn(0f, 1f), token) }
                        )
                        if (ok && tempMp3.length() > 0L) {
                            lastSaved = finalizeFileWithTagsAndSave(
                                tempFile = tempMp3,
                                format = StudioOutputFormat.MP3_DIRECT,
                                title = partTitle,
                                artist = artist,
                                album = album,
                                artworkBytes = artworkBytes,
                                durationMs = segEnd - segStart,
                                isRingtone = false,
                                token = token
                            )
                            savedCount++
                            continue
                        }
                    } finally {
                        try { tempMp3.delete() } catch (_: Exception) {}
                    }
                }

                val processed = decodeAndProcessSegmentPcm(
                    uri = uri,
                    segStart = segStart,
                    segEnd = segEnd,
                    fxSnapshot = fxSnapshot,
                    partIndex = i,
                    totalParts = totalParts,
                    token = token
                ) ?: continue

                lastSaved = encodeTagAndSave(
                    pcm = processed,
                    format = if (chosenFormat == StudioOutputFormat.MP3_DIRECT) StudioOutputFormat.M4A_AAC else chosenFormat,
                    bitrateKbps = bitrateSnap,
                    title = partTitle,
                    artist = artist,
                    album = album,
                    artworkBytes = artworkBytes,
                    isRingtone = false,
                    progressBase = (i + 0.5f) / totalParts.toFloat(),
                    progressSpan = 0.5f / totalParts.toFloat(),
                    token = token
                )
                savedCount++
            }

            lastBatchExportCount = savedCount
            lastSaved ?: error("No split segments could be exported.")
        }
    }

    private suspend fun decodeAndProcessSegmentPcm(
        uri: Uri,
        segStart: Long,
        segEnd: Long,
        fxSnapshot: StudioFxConfig,
        partIndex: Int,
        totalParts: Int,
        token: Int
    ): FloatArray? {
        val partPcm = AudioStudioDsp.decodeToStereoFloatPcm(
            context = appContext,
            uri = uri,
            startMs = segStart,
            endMs = segEnd,
            onProgress = { p ->
                postExportProgress(((partIndex + p * 0.5f) / totalParts.toFloat()).coerceIn(0f, 1f), token)
            }
        )
        if (partPcm.isEmpty()) return null
        return withContext(Dispatchers.Default) {
            AudioStudioDsp.applyFullFxChain(partPcm, fxSnapshot)
        }
    }

    fun exportMergedTracks(isRingtone: Boolean = false) {
        if (mergeItems.size < 2) return
        val itemsSnapshot = mergeItems.toList()
        val artSong = itemsSnapshot.getOrNull(mergeArtworkIndex)?.song ?: itemsSnapshot.first().song
        val targetTitle = outputTitle.trim().ifBlank { itemsSnapshot.first().song.title }
        val artist = itemsSnapshot.first().song.artist.ifBlank { "Melovish Studio" }
        val transitionSnap = mergeTransition
        val transitionSecSnap = mergeTransitionSec
        val bitrateSnap = outputBitrateKbps
        val canFastMp3 = outputFormat == StudioOutputFormat.MP3_DIRECT && isDirectMp3Available()
        val chosenFormat = if (outputFormat == StudioOutputFormat.MP3_DIRECT && !canFastMp3) {
            StudioOutputFormat.M4A_AAC
        } else {
            outputFormat
        }
        val fastMergeDurMs = itemsSnapshot.sumOf { (it.endMs - it.startMs).coerceAtLeast(250L) }.coerceAtLeast(250L)

        startExportJob { token ->
            val (album, artworkBytes) = withContext(Dispatchers.IO) {
                val alb = artSong.album.takeIf { it.isNotBlank() } ?: extractAlbumTag(artSong.uri)
                val art = AudioStudioDsp.extractCoverArtworkBytes(appContext, artSong)
                alb to art
            }

            if (canFastMp3) {
                val tempMp3 = File(appContext.cacheDir, "melovish_merge_${System.currentTimeMillis()}.mp3")
                try {
                    exportStatusText = "Fast lossless MP3 merge..."
                    val ok = AudioStudioDsp.streamMergeMp3Items(
                        context = appContext,
                        items = itemsSnapshot,
                        outFile = tempMp3,
                        onProgress = { postExportProgress(it * 0.85f, token) }
                    )
                    if (ok && tempMp3.length() > 0L) {
                        return@startExportJob finalizeFileWithTagsAndSave(
                            tempFile = tempMp3,
                            format = StudioOutputFormat.MP3_DIRECT,
                            title = targetTitle,
                            artist = artist,
                            album = album,
                            artworkBytes = artworkBytes,
                            durationMs = fastMergeDurMs,
                            isRingtone = isRingtone,
                            token = token
                        )
                    }
                } finally {
                    try { tempMp3.delete() } catch (_: Exception) {}
                }
            }

            // Isolated decode + merge step so decodedTracks list is released before AAC/WAV encoding
            val merged = decodeAndMergePcm(itemsSnapshot, transitionSnap, transitionSecSnap, token)

            encodeTagAndSave(
                pcm = merged,
                format = if (chosenFormat == StudioOutputFormat.MP3_DIRECT) StudioOutputFormat.M4A_AAC else chosenFormat,
                bitrateKbps = bitrateSnap,
                title = targetTitle,
                artist = artist,
                album = album,
                artworkBytes = artworkBytes,
                isRingtone = isRingtone,
                progressBase = 0.65f,
                progressSpan = 0.35f,
                token = token
            )
        }
    }

    private suspend fun decodeAndMergePcm(
        itemsSnapshot: List<StudioMergeItem>,
        transitionSnap: StudioMergeTransition,
        transitionSecSnap: Float,
        token: Int
    ): FloatArray {
        val decodedTracks = ArrayList<FloatArray>(itemsSnapshot.size)
        itemsSnapshot.forEachIndexed { idx, item ->
            exportStatusText = "Decoding ${idx + 1}/${itemsSnapshot.size}: ${item.song.title}"
            val pcm = AudioStudioDsp.decodeToStereoFloatPcm(
                context = appContext,
                uri = item.song.uri,
                startMs = item.startMs,
                endMs = item.endMs,
                onProgress = { p ->
                    postExportProgress(((idx + p) / itemsSnapshot.size.toFloat()) * 0.55f, token)
                }
            )
            if (pcm.isNotEmpty()) {
                if (abs(item.volume - 1.0f) > 0.01f) {
                    withContext(Dispatchers.Default) {
                        for (i in pcm.indices) pcm[i] *= item.volume
                    }
                }
                decodedTracks.add(pcm)
            }
        }

        if (decodedTracks.isEmpty()) error("Failed to decode tracks for merge.")

        exportStatusText = "Stitching tracks (${transitionSnap.label})..."
        postExportProgress(0.62f, token)
        val merged = withContext(Dispatchers.Default) {
            AudioStudioDsp.mergePcmTracks(
                tracks = decodedTracks,
                sampleRate = AudioStudioDsp.STUDIO_SAMPLE_RATE,
                transition = transitionSnap,
                transitionSec = transitionSecSnap
            )
        }
        decodedTracks.clear()
        return merged
    }

    fun exportMixedTracks(isRingtone: Boolean = false) {
        val baseSong = mixerBaseSong ?: return
        val overlaySong = mixerOverlaySong ?: return
        val targetTitle = outputTitle.trim().ifBlank { baseSong.title }
        val artist = baseSong.artist.ifBlank { "Melovish Studio" }
        val baseVolSnap = mixerBaseVolume
        val overlayVolSnap = mixerOverlayVolume
        val offsetSnap = mixerOffsetMs
        val bitrateSnap = outputBitrateKbps
        val chosenFormat = if (outputFormat == StudioOutputFormat.MP3_DIRECT) {
            StudioOutputFormat.M4A_AAC
        } else {
            outputFormat
        }

        startExportJob { token ->
            // Isolated decode + mix step so pcm1 & pcm2 become GC-eligible before AAC/WAV encoding
            val mixed = decodeAndMixPcm(
                baseSong = baseSong,
                overlaySong = overlaySong,
                baseVolSnap = baseVolSnap,
                overlayVolSnap = overlayVolSnap,
                offsetSnap = offsetSnap,
                token = token
            )

            val (album, artworkBytes) = withContext(Dispatchers.IO) {
                val alb = baseSong.album.takeIf { it.isNotBlank() } ?: extractAlbumTag(baseSong.uri)
                val art = AudioStudioDsp.extractCoverArtworkBytes(appContext, baseSong)
                alb to art
            }

            encodeTagAndSave(
                pcm = mixed,
                format = chosenFormat,
                bitrateKbps = bitrateSnap,
                title = targetTitle,
                artist = artist,
                album = album,
                artworkBytes = artworkBytes,
                isRingtone = isRingtone,
                progressBase = 0.68f,
                progressSpan = 0.32f,
                token = token
            )
        }
    }

    private suspend fun decodeAndMixPcm(
        baseSong: Song,
        overlaySong: Song,
        baseVolSnap: Float,
        overlayVolSnap: Float,
        offsetSnap: Long,
        token: Int
    ): FloatArray {
        exportStatusText = "Decoding Track 1: ${baseSong.title}"
        val pcm1 = AudioStudioDsp.decodeToStereoFloatPcm(
            context = appContext,
            uri = baseSong.uri,
            onProgress = { postExportProgress(it * 0.30f, token) }
        )
        exportStatusText = "Decoding Track 2: ${overlaySong.title}"
        val pcm2 = AudioStudioDsp.decodeToStereoFloatPcm(
            context = appContext,
            uri = overlaySong.uri,
            onProgress = { postExportProgress(0.30f + it * 0.30f, token) }
        )
        if (pcm1.isEmpty() || pcm2.isEmpty()) error("Could not decode tracks for mixing.")

        exportStatusText = "Mixing dual tracks..."
        postExportProgress(0.65f, token)
        return withContext(Dispatchers.Default) {
            AudioStudioDsp.mixTwoPcmTracks(
                base = pcm1,
                baseVolume = baseVolSnap,
                overlay = pcm2,
                overlayVolume = overlayVolSnap,
                offsetMs = offsetSnap
            )
        }
    }

    private fun startExportJob(block: suspend (token: Int) -> StudioExportResult) {
        if (isExporting) return
        pausePreview()
        lastExportError = null
        lastExportResult = null
        lastBatchExportCount = 0
        isExporting = true
        exportProgress = 0f
        val token = ++exportSessionToken

        exportJob = scope.launch {
            try {
                withContext(Dispatchers.IO) { pruneStaleStudioTempFiles() }
                val res = block(token)
                if (token == exportSessionToken) {
                    exportProgress = 1f
                    exportStatusText = "Saved!"
                    lastExportResult = res
                }
            } catch (e: Exception) {
                if (e !is CancellationException && token == exportSessionToken) {
                    lastExportError = e.message ?: "Export failed."
                }
            } finally {
                if (token == exportSessionToken) {
                    isExporting = false
                    exportJob = null
                }
            }
        }
    }

    private suspend fun finalizeFileWithTagsAndSave(
        tempFile: File,
        format: StudioOutputFormat,
        title: String,
        artist: String,
        album: String,
        artworkBytes: ByteArray?,
        durationMs: Long,
        isRingtone: Boolean,
        token: Int
    ): StudioExportResult {
        exportStatusText = "Embedding original album art & tags..."
        postExportProgress(0.90f, token)
        withContext(Dispatchers.IO) {
            AudioStudioDsp.embedTagsAndArtwork(
                context = appContext,
                audioFile = tempFile,
                title = title,
                artist = artist,
                album = album,
                artworkBytes = artworkBytes
            )
        }

        exportStatusText = "Saving to Music/Melovish Studio..."
        postExportProgress(0.96f, token)
        val savedUri = AudioStudioDsp.saveToMediaStore(
            context = appContext,
            tempFile = tempFile,
            originalTitle = title,
            artist = artist,
            album = album,
            format = format,
            durationMs = durationMs,
            isRingtone = isRingtone
        ) ?: error("Failed to write exported file to MediaStore.")

        return StudioExportResult(
            uri = savedUri,
            displayName = "$title.${format.extension}",
            sizeBytes = tempFile.length(),
            durationMs = durationMs
        )
    }

    private suspend fun encodeTagAndSave(
        pcm: FloatArray,
        format: StudioOutputFormat,
        bitrateKbps: Int = outputBitrateKbps,
        title: String,
        artist: String,
        album: String,
        artworkBytes: ByteArray?,
        isRingtone: Boolean,
        progressBase: Float = 0.55f,
        progressSpan: Float = 0.45f,
        token: Int
    ): StudioExportResult {
        val safeFmt = if (format == StudioOutputFormat.MP3_DIRECT) StudioOutputFormat.M4A_AAC else format
        val durationMs = ((pcm.size / 2).toDouble() / AudioStudioDsp.STUDIO_SAMPLE_RATE.toDouble() * 1000.0)
            .toLong()
            .coerceAtLeast(250L)

        val tempFile = File(appContext.cacheDir, "melovish_studio_${System.currentTimeMillis()}.${safeFmt.extension}")
        try {
            exportStatusText = "Encoding ${safeFmt.label}..."
            when (safeFmt) {
                StudioOutputFormat.M4A_AAC -> AudioStudioDsp.encodePcmToM4a(
                    pcm = pcm,
                    sampleRate = AudioStudioDsp.STUDIO_SAMPLE_RATE,
                    bitrateKbps = bitrateKbps,
                    outFile = tempFile,
                    onProgress = { p ->
                        postExportProgress((progressBase + p * progressSpan * 0.85f).coerceIn(0f, 0.94f), token)
                    }
                )
                StudioOutputFormat.WAV_LOSSLESS -> AudioStudioDsp.encodePcmToWav(
                    pcm = pcm,
                    sampleRate = AudioStudioDsp.STUDIO_SAMPLE_RATE,
                    outFile = tempFile,
                    onProgress = { p ->
                        postExportProgress((progressBase + p * progressSpan * 0.85f).coerceIn(0f, 0.94f), token)
                    }
                )
                StudioOutputFormat.MP3_DIRECT -> {}
            }

            return finalizeFileWithTagsAndSave(
                tempFile = tempFile,
                format = safeFmt,
                title = title,
                artist = artist,
                album = album,
                artworkBytes = artworkBytes,
                durationMs = durationMs,
                isRingtone = isRingtone,
                token = token
            )
        } finally {
            try { tempFile.delete() } catch (_: Exception) {}
        }
    }

    private fun extractAlbumTag(uri: Uri): String {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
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
            if (!Settings.System.canWrite(appContext)) {
                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:${appContext.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
                false
            } else {
                RingtoneManager.setActualDefaultRingtoneUri(appContext, RingtoneManager.TYPE_RINGTONE, audioUri)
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
            appContext.contentResolver.update(contactUri, values, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun release() {
        waveformSessionToken++
        exportSessionToken++
        stopPreview()
        waveformJob?.cancel()
        exportJob?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
    }
}

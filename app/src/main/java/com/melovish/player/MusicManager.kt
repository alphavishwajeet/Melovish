package com.melovish.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.media.RingtoneManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.provider.Settings
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import kotlinx.collections.immutable.toImmutableList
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

enum class GridViewMode {
    LIST, GRID_2, GRID_3, GRID_4, HERO_GRID
}

enum class MusicPlayerLayout(val label: String) {
    CLASSIC("Classic"),
    GLASS("Glass"),
    EDGE("Edge"),
    VINYL("Vinyl"),
    RETRO("Retro"),
    FLOATING("Floating"),
    MINIMAL("Minimal")
}

private fun parseMusicPlayerLayout(raw: String?): MusicPlayerLayout {
    if (raw.isNullOrBlank()) return MusicPlayerLayout.CLASSIC
    if (raw == "FULL_BLEED") return MusicPlayerLayout.EDGE
    return try {
        MusicPlayerLayout.valueOf(raw)
    } catch (_: Exception) {
        MusicPlayerLayout.CLASSIC
    }
}

data class PendingTagWrite(
    val song: Song,
    val newTitle: String,
    val newArtist: String,
    val newAlbum: String,
    val newDate: String,
    val customCoverUri: Uri?
)

@UnstableApi
class MusicManager(val context: Context) {

    companion object {
        @Volatile
        var activeInstance: MusicManager? = null
            private set

        private const val MAX_CONSECUTIVE_PLAYBACK_ERRORS = 5
        private const val MAX_NEGATIVE_ART_CACHE = 10_000

        private val SPEAKER_NAME_KEYWORDS = listOf(
            "speaker", "soundbar", "boom", "jbl", "bose", "marshall",
            "stone", "srs-", "flip", "charge", "xtreme", "partybox",
            "car", "auto", "home", "echo", "nest", "soundcore", "tribit", "megaboom"
        )
    }

    private var attachedActivity: MainActivity? = null
    private var pendingStorageWrite: PendingTagWrite? = null
    private var pendingDeleteSongs: List<Song> = emptyList()

    // Phase 4: Bulk Renamer & 1-Tap Undo State
    var isBulkRenaming by mutableStateOf(false)
    var canUndoLastRename by mutableStateOf(false)
    private var lastUndoBatch: List<UndoRenameEntry> = emptyList()
    private var pendingBatchRenamePlans: List<BulkRenamePlan> = emptyList()
    private var pendingBatchRenameMode: BulkRenameMode = BulkRenameMode.TITLE_FILE_ID3
    private var pendingUndoExecution: Boolean = false

    // Activity Result Launchers for scoped storage write & delete operations
    var writeRequestLauncher: ActivityResultLauncher<IntentSenderRequest>? = null
    var deleteRequestLauncher: ActivityResultLauncher<IntentSenderRequest>? = null

    fun attachActivity(activity: MainActivity) {
        attachedActivity = activity
    }

    fun detachActivity() {
        attachedActivity = null
        writeRequestLauncher = null
        deleteRequestLauncher = null
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException && BuildConfig.DEBUG) {
            throwable.printStackTrace()
        }
    }

    val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private val mainHandler = Handler(Looper.getMainLooper())
    val prefs: SharedPreferences = context.getSharedPreferences("melovish_prefs_v15", Context.MODE_PRIVATE)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Volatile
    private var isReleased = false
    private var isContentObserverRegistered = false
    private var isAudioDeviceCallbackRegistered = false

    // Debounced preference write jobs for continuous sliders & seekbar drags
    private var glassOpacitySaveJob: Job? = null
    private var eqBandSaveJob: Job? = null
    private var bassBoostSaveJob: Job? = null
    private var virtualizerSaveJob: Job? = null
    private var volumeBoostSaveJob: Job? = null
    private var monoBalanceSaveJob: Job? = null
    private var playbackSpeedSaveJob: Job? = null
    private var savePositionJob: Job? = null

    // O(1) song index + bounded artwork decoder concurrency + negative art miss cache
    private val songByIdMap = ConcurrentHashMap<Long, Song>()
    private val noArtSongIds = ConcurrentHashMap.newKeySet<Long>()
    private val artDecodeSemaphore = Semaphore(4)

    // Cached Glass Border Brush (avoids per-recomposition Brush allocations)
    private var cachedGlassBrushKey: Long = Long.MIN_VALUE
    private var cachedGlassBrush: Brush? = null

    fun getSongById(songId: Long): Song? = songByIdMap[songId]

    private fun rebuildSongIndex(songs: List<Song>) {
        songByIdMap.clear()
        for (s in songs) {
            songByIdMap[s.id] = s
        }
    }

    // Haptics service
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    var isHapticsEnabled by mutableStateOf(prefs.getBoolean("haptics_enabled", true))

    fun triggerHapticFeedback(isStrong: Boolean = false) {
        if (!isHapticsEnabled) return
        try {
            val actView = attachedActivity?.window?.decorView
            if (actView != null) {
                val constant = if (isStrong) {
                    HapticFeedbackConstants.LONG_PRESS
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        HapticFeedbackConstants.KEYBOARD_TAP
                    } else {
                        HapticFeedbackConstants.VIRTUAL_KEY
                    }
                }
                actView.performHapticFeedback(constant)
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = VibrationEffect.createPredefined(
                    if (isStrong) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK
                )
                vibrator?.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(
                    VibrationEffect.createOneShot(if (isStrong) 25L else 12L, if (isStrong) 180 else 100)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(if (isStrong) 20L else 10L)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }

    fun toggleHaptics(enabled: Boolean) {
        isHapticsEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("haptics_enabled", enabled).apply()
        }
        if (enabled) triggerHapticFeedback(true)
    }

    private val channelMixingAudioProcessor = ChannelMixingAudioProcessor()

    var isLosslessEnabled by mutableStateOf(prefs.getBoolean("lossless", true))

    private val renderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean
        ): AudioSink {
            return DefaultAudioSink.Builder(context)
                .setAudioProcessors(
                    arrayOf(
                        channelMixingAudioProcessor,
                        *AudioEffectsManager.allAudioProcessors()
                    )
                )
                .setEnableFloatOutput(true)
                .setEnableAudioTrackPlaybackParams(true)
                .build()
        }
    }

    var isAlwaysPlay by mutableStateOf(prefs.getBoolean("always_play_enabled", false))

    // Unified Audio Focus & Call/Interruption Auto-Resume Engine
    private var shouldResumeAfterInterruption = false
    private var isDucked = false
    private var callEndMonitorJob: Job? = null

    // Seamless Click-Free Audio Output Switcher & Queue Transition Guards
    private var isSwitchingAudioOutput = false
    private var outputSwitchJob: Job? = null
    private var isPreparingQueue = false
    private var suppressNextTransitionForSongId: Long = -1L

    // ReplayGain target linear volume (preserved across fades & focus gain)
    private var currentReplayGainVolume: Float = 1.0f

    private fun targetPlaybackVolume(): Float {
        return when {
            isDucked -> 0.25f
            isVolumeNormalized -> currentReplayGainVolume.coerceIn(0.25f, 1.0f)
            else -> 1.0f
        }
    }

    // Consecutive Playback Error Circuit Breaker & Idle-Aware Position Tracker
    private var consecutivePlaybackErrors = 0
    private var positionTrackerJob: Job? = null

    private fun isPhoneCallActive(): Boolean {
        return try {
            val mode = audioManager.mode
            mode == AudioManager.MODE_RINGTONE ||
                mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION
        } catch (_: Exception) {
            false
        }
    }

    private fun startCallEndMonitor() {
        callEndMonitorJob?.cancel()
        callEndMonitorJob = managerScope.launch {
            var sawCallMode = isPhoneCallActive()
            if (!sawCallMode) {
                repeat(4) {
                    delay(200L)
                    if (isPhoneCallActive()) {
                        sawCallMode = true
                        return@repeat
                    }
                }
            }
            if (!sawCallMode) {
                shouldResumeAfterInterruption = false
                return@launch
            }
            while (isActive && shouldResumeAfterInterruption && isPhoneCallActive()) {
                delay(450L)
            }
            if (shouldResumeAfterInterruption && !isAlwaysPlay && currentSong != null) {
                delay(650L)
                if (shouldResumeAfterInterruption && !isPhoneCallActive() && !player.isPlaying) {
                    shouldResumeAfterInterruption = false
                    requestAppAudioFocus()
                    player.play()
                    isPlaying = true
                    startPositionTracker()
                    updateNotification()
                }
            }
        }
    }

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (isAlwaysPlay || isReleased) return@OnAudioFocusChangeListener

        mainHandler.post {
            if (isReleased) return@post
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    if (player.isPlaying || isPlaying) {
                        shouldResumeAfterInterruption = true
                        player.pause()
                        isPlaying = false
                        stopPositionTracker()
                        updateNotification()
                        if (isPhoneCallActive()) {
                            startCallEndMonitor()
                        }
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    if (player.isPlaying) {
                        isDucked = true
                        player.volume = 0.25f
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    callEndMonitorJob?.cancel()
                    if (isDucked) {
                        isDucked = false
                        if (isVolumeNormalized) applyVolumeNormalization() else player.volume = 1.0f
                    }
                    if (!isAlwaysPlay && shouldResumeAfterInterruption && currentSong != null) {
                        shouldResumeAfterInterruption = false
                        if (!player.isPlaying) {
                            player.play()
                            isPlaying = true
                            startPositionTracker()
                            updateNotification()
                        }
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS -> {
                    val wasPlayingBeforeLoss = player.isPlaying || isPlaying
                    if (wasPlayingBeforeLoss) {
                        player.pause()
                        isPlaying = false
                        stopPositionTracker()
                        updateNotification()
                        shouldResumeAfterInterruption = true
                        startCallEndMonitor()
                    }
                }
            }
        }
    }

    private val audioFocusRequest: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAcceptsDelayedFocusGain(true)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(audioFocusChangeListener, mainHandler)
            .build()
    } else {
        null
    }

    private fun requestAppAudioFocus(): Boolean {
        if (isAlwaysPlay) return true
        return try {
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                audioManager.requestAudioFocus(audioFocusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
            result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } catch (_: Exception) {
            true
        }
    }

    private fun abandonAppAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                audioManager.abandonAudioFocusRequest(audioFocusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(audioFocusChangeListener)
            }
        } catch (_: Exception) {}
    }

    // handleAudioFocus = false so ExoPlayer never fights our unified AudioFocusRequest
    val player: ExoPlayer = ExoPlayer.Builder(context, renderersFactory)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
                .build(),
            false
        )
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .setHandleAudioBecomingNoisy(true)
        .build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }

    var mediaSession: MediaSession? = null
        private set

    private var boundAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var savedBassBand0Level: Int = prefs.getInt("eq_band_0", 0)

    var currentSong by mutableStateOf<Song?>(null)
    var isPlaying by mutableStateOf(false)
    var currentPosition by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var isPersistPlaybackSpeed by mutableStateOf(prefs.getBoolean("persist_playback_speed", false))
    var playbackSpeed by mutableFloatStateOf(
        if (prefs.getBoolean("persist_playback_speed", false)) {
            prefs.getFloat("saved_playback_speed", 1.0f).coerceIn(0.25f, 3.0f)
        } else {
            1.0f
        }
    )
    var repeatModeState by mutableIntStateOf(prefs.getInt("saved_repeat_mode", Player.REPEAT_MODE_ALL))
    var isShuffleOn by mutableStateOf(prefs.getBoolean("saved_shuffle_on", false))
    private var isShuffleFromTopButton: Boolean = prefs.getBoolean("saved_shuffle_from_top_button", false)
    private var originalSequentialQueue: List<Song> = emptyList()
    var currentSectionName by mutableStateOf("All Songs")
    var currentVolume by mutableFloatStateOf(0.7f)

    // Settings states (preloaded once so SettingsScreen never blocks Main on SharedPreferences)
    var isHeadsetAutoResumeEnabled by mutableStateOf(prefs.getBoolean("headset_auto_resume", false))
    var minDurationFilterSeconds by mutableIntStateOf(prefs.getInt("min_duration_filter_sec", 0))
    var rememberedMinDurationSec by mutableIntStateOf(prefs.getInt("saved_min_duration_sec", 15).coerceIn(1, 180))
    var isAnimatedBackgroundEnabled by mutableStateOf(prefs.getBoolean("animated_background_enabled", true))
    var isCompactNavMorphEnabled by mutableStateOf(prefs.getBoolean("compact_nav_morph_enabled", false))
    var isPagerTransitionEnabled by mutableStateOf(prefs.getBoolean("pager_transition_enabled", true))
    var rememberedCustomTransition by mutableStateOf(
        try {
            val saved = prefs.getString("pager_transition_custom_saved", PagerTransitionEffect.SLIDE.name)
            PagerTransitionEffect.valueOf(saved ?: PagerTransitionEffect.SLIDE.name)
        } catch (_: Exception) {
            PagerTransitionEffect.SLIDE
        }
    )
    var isVolumeBoostEnabled by mutableStateOf(prefs.getBoolean("vol_boost_enabled", false))
    var rememberedVolumeBoostLevel by mutableFloatStateOf(
        prefs.getFloat("saved_vol_boost_level", 120f).coerceIn(100f, 200f)
    )

    var isMusicPlayerLayoutsEnabled by mutableStateOf(prefs.getBoolean("music_player_layouts_enabled", true))
        private set
    private var rememberedCustomPlayerLayout: MusicPlayerLayout = parseMusicPlayerLayout(
        prefs.getString(
            "music_player_layout_custom_saved",
            prefs.getString("music_player_layout", MusicPlayerLayout.CLASSIC.name)
        )
    )
    var musicPlayerLayout by mutableStateOf(
        if (prefs.getBoolean("music_player_layouts_enabled", true)) {
            parseMusicPlayerLayout(prefs.getString("music_player_layout", MusicPlayerLayout.CLASSIC.name))
        } else {
            MusicPlayerLayout.CLASSIC
        }
    )
        private set
    var defaultStartupTab by mutableStateOf(prefs.getString("default_startup_tab", "home") ?: "home")

    // Phase 2: Waveform Seekbar, Reactive Glow, A-B Loop, Shake-to-Extend, Shuffle Blacklist
    var isWaveformSeekbarEnabled by mutableStateOf(prefs.getBoolean("waveform_seekbar_enabled", true))
    var isReactiveGlowEnabled by mutableStateOf(prefs.getBoolean("reactive_glow_enabled", true))

    var abLoopStartMs by mutableStateOf<Long?>(null)
    var abLoopEndMs by mutableStateOf<Long?>(null)
    var isAbLoopActive by mutableStateOf(false)

    var isShakeToExtendEnabled by mutableStateOf(prefs.getBoolean("shake_to_extend_sleep", true))
    var shakeExtendMinutes by mutableIntStateOf(prefs.getInt("shake_extend_minutes", 15).coerceIn(15, 60))

    val shuffleBlacklistedSongIds = mutableStateListOf<Long>()
    val shuffleBlacklistedFolders = mutableStateListOf<String>()

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private var isShakeListenerRegistered = false
    private var lastShakeTimestamp = 0L

    private val shakeSensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || isReleased || !isShakeToExtendEnabled || sleepTimerRemainingSeconds <= 0) return
            val gx = event.values[0] / SensorManager.GRAVITY_EARTH
            val gy = event.values[1] / SensorManager.GRAVITY_EARTH
            val gz = event.values[2] / SensorManager.GRAVITY_EARTH
            val gForce = sqrt(gx * gx + gy * gy + gz * gz)
            if (gForce > 2.35f) {
                val now = System.currentTimeMillis()
                if (now - lastShakeTimestamp > 1600L) {
                    lastShakeTimestamp = now
                    mainHandler.post {
                        if (!isReleased && sleepTimerRemainingSeconds > 0) {
                            sleepTimerRemainingSeconds += (shakeExtendMinutes * 60)
                            player.volume = targetPlaybackVolume()
                            triggerHapticFeedback(true)
                            Toast.makeText(
                                context,
                                "Sleep timer extended +${shakeExtendMinutes}m",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private fun registerShakeSensor() {
        if (!isShakeToExtendEnabled || isShakeListenerRegistered || isReleased) return
        try {
            val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (accel != null) {
                sensorManager?.registerListener(shakeSensorListener, accel, SensorManager.SENSOR_DELAY_UI)
                isShakeListenerRegistered = true
            }
        } catch (_: Exception) {}
    }

    private fun unregisterShakeSensor() {
        if (!isShakeListenerRegistered) return
        try {
            sensorManager?.unregisterListener(shakeSensorListener)
        } catch (_: Exception) {}
        isShakeListenerRegistered = false
    }

    // Lazy ReplayGain cache per songId
    private val replayGainCache = ConcurrentHashMap<Long, Float>()

    var sleepTimerRemainingSeconds by mutableIntStateOf(0)
    private var sleepTimerJob: Job? = null
    private var fadeJob: Job? = null
    private var isFadingOutForCrossfade = false

    var isScanningStorage by mutableStateOf(false)
    var isInitialLoading by mutableStateOf(true)
    private var hasPendingScanRequest = false
    private var pendingForceScanRefresh = false

    // Lightweight version counters so Compose remember() keys never copy full lists on every frame
    var libraryVersion by mutableIntStateOf(0)
        private set
    var historyVersion by mutableIntStateOf(0)
        private set
    var queueVersion by mutableIntStateOf(0)
        private set
    var backupRestoreVersion by mutableIntStateOf(0)
        private set

    // Persistent total song count to avoid the 250-to-full number jump on cold start
    var totalSongsCount by mutableIntStateOf(prefs.getInt("total_library_song_count", 0))

    // Debounced automatic MediaStore real-time observation
    private var mediaStoreObserverDebounceJob: Job? = null
    private val mediaStoreObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            if (isReleased) return
            mediaStoreObserverDebounceJob?.cancel()
            mediaStoreObserverDebounceJob = managerScope.launch {
                delay(1000L)
                scanStorage()
            }
        }
    }

    val allSongs = mutableStateListOf<Song>()
    val rawStorageSongs = mutableStateListOf<Song>()
    val playbackQueue = mutableStateListOf<Song>()
    val historySongs = mutableStateListOf<Song>()
    val customPlaylists = mutableStateListOf<Playlist>()
    val hiddenFolders = mutableStateListOf<String>()
    val hiddenAudioIds = mutableStateListOf<Long>()
    val folderColors = mutableStateMapOf<String, Long>()
    val parsedArtistsList = mutableStateListOf<ArtistItem>()
    val filteredSortOrders = mutableStateMapOf<String, String>()

    // Single Reactive Source of Truth for Favorites (O(1) lookup, never wiped by stale queue snapshots)
    val favoriteSongIdsMap = mutableStateMapOf<Long, Boolean>()

    fun isSongFavorite(songId: Long): Boolean {
        return favoriteSongIdsMap[songId] == true
    }

    // View Modes
    private fun parseGridViewMode(saved: String?): GridViewMode {
        return try {
            if (saved == null || saved == "DETAILED_LIST") GridViewMode.LIST
            else GridViewMode.valueOf(saved)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            GridViewMode.LIST
        }
    }

    var homeViewMode by mutableStateOf(parseGridViewMode(prefs.getString("pref_view_home", GridViewMode.LIST.name)))
    var libraryFoldersViewMode by mutableStateOf(parseGridViewMode(prefs.getString("pref_view_library_folders", GridViewMode.LIST.name)))
    var folderInnerViewMode by mutableStateOf(parseGridViewMode(prefs.getString("pref_view_folder_inner", GridViewMode.LIST.name)))
    var artistsViewMode by mutableStateOf(parseGridViewMode(prefs.getString("pref_view_artists", GridViewMode.LIST.name)))
    var artistInnerViewMode by mutableStateOf(parseGridViewMode(prefs.getString("pref_view_artist_inner", GridViewMode.LIST.name)))
    var playlistInnerViewMode by mutableStateOf(parseGridViewMode(prefs.getString("pref_view_playlist_inner", GridViewMode.LIST.name)))
    var filteredSongsViewMode by mutableStateOf(parseGridViewMode(prefs.getString("pref_view_filtered_songs", GridViewMode.LIST.name)))

    // Sort Orders
    var currentSortOrder by mutableStateOf(
        try {
            SongSortOrder.valueOf(prefs.getString("saved_song_sort", SongSortOrder.A_TO_Z.name) ?: SongSortOrder.A_TO_Z.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            SongSortOrder.A_TO_Z
        }
    )

    var currentFolderSortOrder by mutableStateOf(
        try {
            FolderSortOrder.valueOf(prefs.getString("saved_folder_sort", FolderSortOrder.A_TO_Z.name) ?: FolderSortOrder.A_TO_Z.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            FolderSortOrder.A_TO_Z
        }
    )

    var folderInnerSortOrder by mutableStateOf(
        try {
            SongSortOrder.valueOf(prefs.getString("folder_inner_sort", SongSortOrder.A_TO_Z.name) ?: SongSortOrder.A_TO_Z.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            SongSortOrder.A_TO_Z
        }
    )

    var artistsSortOrder by mutableStateOf(
        try {
            ArtistSortOrder.valueOf(prefs.getString("pref_sort_artists", ArtistSortOrder.NAME_A_TO_Z.name) ?: ArtistSortOrder.NAME_A_TO_Z.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ArtistSortOrder.NAME_A_TO_Z
        }
    )

    var artistInnerSortOrder by mutableStateOf(
        try {
            SongSortOrder.valueOf(prefs.getString("pref_sort_artist_inner", SongSortOrder.A_TO_Z.name) ?: SongSortOrder.A_TO_Z.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            SongSortOrder.A_TO_Z
        }
    )

    var playlistInnerSortOrder by mutableStateOf(
        try {
            SongSortOrder.valueOf(prefs.getString("playlist_inner_sort", SongSortOrder.A_TO_Z.name) ?: SongSortOrder.A_TO_Z.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            SongSortOrder.A_TO_Z
        }
    )

    // =========================================================================
    // THEME & SPECULAR FROSTED GLASS ENGINE
    // =========================================================================

    var themeMode by mutableStateOf(prefs.getString("theme_mode", "System") ?: "System")
    var isDarkMode by mutableStateOf(false)

    var darkThemeSubStyle by mutableStateOf(
        try {
            DarkThemeSubStyle.valueOf(
                prefs.getString("pref_dark_sub_style", DarkThemeSubStyle.AMOLED_BLACK.name)
                    ?: DarkThemeSubStyle.AMOLED_BLACK.name
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            DarkThemeSubStyle.AMOLED_BLACK
        }
    )

    var lightThemeSubStyle by mutableStateOf(
        try {
            LightThemeSubStyle.valueOf(prefs.getString("pref_light_sub_style", LightThemeSubStyle.WHITE.name) ?: LightThemeSubStyle.WHITE.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            LightThemeSubStyle.WHITE
        }
    )

    var customFrostedHueColor by mutableStateOf(Color(prefs.getInt("pref_light_custom_hue", 0xFFE2E8F0.toInt())))
    var customDarkFrostedHueColor by mutableStateOf(Color(prefs.getInt("pref_dark_custom_hue", 0xFF2D1B36.toInt())))

    var isFrostedGlassEnabled by mutableStateOf(prefs.getBoolean("pref_frosted_enabled", true))
    var frostedGlassOpacity by mutableFloatStateOf(prefs.getFloat("pref_frosted_opacity", 0.45f).coerceIn(0.0f, 1.0f))

    fun setDarkSubStyle(style: DarkThemeSubStyle) {
        darkThemeSubStyle = style
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_dark_sub_style", style.name).apply()
        }
    }

    fun setLightSubStyle(style: LightThemeSubStyle) {
        lightThemeSubStyle = style
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_light_sub_style", style.name).apply()
        }
    }

    fun setCustomFrostedHue(color: Color) {
        customFrostedHueColor = color
        lightThemeSubStyle = LightThemeSubStyle.CUSTOM
        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putInt("pref_light_custom_hue", color.toArgb())
                .putString("pref_light_sub_style", LightThemeSubStyle.CUSTOM.name)
                .apply()
        }
    }

    fun setCustomDarkFrostedHue(color: Color) {
        customDarkFrostedHueColor = color
        darkThemeSubStyle = DarkThemeSubStyle.CUSTOM
        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putInt("pref_dark_custom_hue", color.toArgb())
                .putString("pref_dark_sub_style", DarkThemeSubStyle.CUSTOM.name)
                .apply()
        }
    }

    fun toggleFrostedGlass(enabled: Boolean) {
        isFrostedGlassEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("pref_frosted_enabled", enabled).apply()
        }
        MelovishWidgetStore.syncFromManager(context, this)
    }

    fun updateFrostedGlassOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.0f, 1.0f)
        frostedGlassOpacity = clamped
        glassOpacitySaveJob?.cancel()
        glassOpacitySaveJob = managerScope.launch(Dispatchers.IO) {
            delay(160L)
            prefs.edit().putFloat("pref_frosted_opacity", clamped).apply()
            withContext(Dispatchers.Main.immediate) {
                MelovishWidgetStore.syncFromManager(context, this@MusicManager)
            }
        }
    }

    fun getContrastingTextColor(backgroundColor: Color): Color {
        val r = backgroundColor.red
        val g = backgroundColor.green
        val b = backgroundColor.blue
        val luminance = 0.299 * r + 0.587 * g + 0.114 * b
        return if (luminance > 0.55) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    }

    fun getCurrentBackgroundColor(): Color {
        return if (isDarkMode) {
            when (darkThemeSubStyle) {
                DarkThemeSubStyle.AMOLED_BLACK -> Color(0xFF000000)
                DarkThemeSubStyle.BLUISH -> Color(0xFF0A0F1D)
                DarkThemeSubStyle.EMERALD_GREEN -> Color(0xFF122B16)
                DarkThemeSubStyle.OLIVE_EMBER -> Color(0xFF282712)
                DarkThemeSubStyle.MIDNIGHT_WINE -> Color(0xFF2B1419)
                DarkThemeSubStyle.CUSTOM -> {
                    val hsv = FloatArray(3)
                    android.graphics.Color.colorToHSV(customDarkFrostedHueColor.toArgb(), hsv)
                    val darkSat = (hsv[1] * 0.75f).coerceIn(0.20f, 0.85f)
                    val darkVal = 0.20f
                    Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], darkSat, darkVal)))
                }
            }
        } else {
            when (lightThemeSubStyle) {
                LightThemeSubStyle.WHITE -> Color(0xFFF8FAFC)
                LightThemeSubStyle.CREAM -> Color(0xFFFBF8F2)
                LightThemeSubStyle.MINT_FROST -> Color(0xFFC7F9E5)
                LightThemeSubStyle.BUTTER_CREAM -> Color(0xFFF8F2C8)
                LightThemeSubStyle.LILAC_FROST -> Color(0xFFE7D4FA)
                LightThemeSubStyle.CUSTOM -> {
                    val hsv = FloatArray(3)
                    android.graphics.Color.colorToHSV(customFrostedHueColor.toArgb(), hsv)
                    val softSat = (hsv[1] * 0.20f).coerceIn(0.03f, 0.25f)
                    val softVal = 0.96f
                    Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], softSat, softVal)))
                }
            }
        }
    }

    fun getCurrentSurfaceColor(): Color {
        if (!isFrostedGlassEnabled) {
            return if (isDarkMode) {
                when (darkThemeSubStyle) {
                    DarkThemeSubStyle.AMOLED_BLACK -> Color(0xFF000000)
                    DarkThemeSubStyle.BLUISH -> Color(0xFF131B2E)
                    else -> Color(0xFF08080C)
                }
            } else {
                when (lightThemeSubStyle) {
                    LightThemeSubStyle.CREAM -> Color(0xFFF5EFE6)
                    else -> Color.White
                }
            }
        }

        val baseAlpha = (0.20f + (frostedGlassOpacity * 0.75f)).coerceIn(0.15f, 0.95f)

        return if (isDarkMode) {
            Color.Black.copy(alpha = baseAlpha)
        } else {
            when (lightThemeSubStyle) {
                LightThemeSubStyle.CREAM -> Color(0xFFFFFBF5).copy(alpha = baseAlpha)
                else -> Color.White.copy(alpha = baseAlpha)
            }
        }
    }

    fun getCurrentDialogColor(): Color {
        if (!isFrostedGlassEnabled) {
            return if (isDarkMode) {
                when (darkThemeSubStyle) {
                    DarkThemeSubStyle.AMOLED_BLACK -> Color(0xFF000000)
                    DarkThemeSubStyle.BLUISH -> Color(0xFF131B2E)
                    else -> Color(0xFF0A0A10)
                }
            } else {
                when (lightThemeSubStyle) {
                    LightThemeSubStyle.CREAM -> Color(0xFFFAF5ED)
                    else -> Color.White
                }
            }
        }

        val dialogAlpha = (0.40f + (frostedGlassOpacity * 0.55f)).coerceIn(0.40f, 0.98f)
        return if (isDarkMode) {
            Color.Black.copy(alpha = dialogAlpha)
        } else {
            when (lightThemeSubStyle) {
                LightThemeSubStyle.CREAM -> Color(0xFFFAF6EE).copy(alpha = dialogAlpha)
                else -> Color.White.copy(alpha = dialogAlpha)
            }
        }
    }

    fun getGlassBorderBrush(): Brush {
        val frosted = isFrostedGlassEnabled
        val dark = isDarkMode
        val opacity = frostedGlassOpacity
        val key = (if (frosted) 1L else 0L) or
            ((if (dark) 1L else 0L) shl 1) or
            (opacity.toRawBits().toLong() shl 2)

        val cached = cachedGlassBrush
        if (cached != null && cachedGlassBrushKey == key) return cached

        val built = if (!frosted) {
            val fallback = if (dark) Color(0x33FFFFFF) else Color(0xFFE2E8F0)
            Brush.linearGradient(listOf(fallback, fallback))
        } else {
            val topAlpha = (0.35f + (1f - opacity) * 0.45f).coerceIn(0.25f, 0.85f)
            val botAlpha = (0.08f + opacity * 0.20f).coerceIn(0.06f, 0.35f)
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = topAlpha),
                    Color.White.copy(alpha = botAlpha)
                ),
                start = Offset(0f, 0f),
                end = Offset(400f, 800f)
            )
        }
        cachedGlassBrushKey = key
        cachedGlassBrush = built
        return built
    }

    fun getCurrentTextColor(): Color {
        return if (isDarkMode) {
            Color(0xFFF8FAFC)
        } else {
            Color(0xFF0F172A)
        }
    }

    fun getCurrentBorderColor(): Color {
        if (!isFrostedGlassEnabled) {
            return if (isDarkMode) {
                if (darkThemeSubStyle == DarkThemeSubStyle.AMOLED_BLACK) Color(0x33FFFFFF) else Color(0x22FFFFFF)
            } else {
                Color(0xFFE2E8F0)
            }
        }
        val borderAlpha = (0.25f + (frostedGlassOpacity * 0.40f)).coerceIn(0.18f, 0.70f)
        return Color.White.copy(alpha = borderAlpha)
    }

    var accentColor by mutableStateOf(Color(prefs.getInt("accent_color", 0xFF00B4D8.toInt())))
    val userSavedColorPresets = mutableStateListOf<Color>()

    var pagerTransitionEffect by mutableStateOf(
        try {
            PagerTransitionEffect.valueOf(
                prefs.getString("pager_transition_effect", PagerTransitionEffect.SLIDE.name)
                    ?: PagerTransitionEffect.SLIDE.name
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            PagerTransitionEffect.SLIDE
        }
    )

    var isColorfulPlayer by mutableStateOf(prefs.getBoolean("colorful_player", true))
    var isResumeFirstOnly by mutableStateOf(prefs.getBoolean("resume_first", false))
    var isFadeOnStart by mutableStateOf(prefs.getBoolean("fade_start", false))
    var isSilenceTrimmingEnabled by mutableStateOf(prefs.getBoolean("silence_trimming", false))
    var isCrossfadeEnabled by mutableStateOf(prefs.getBoolean("crossfade_enabled", false))
    var crossfadeDuration by mutableFloatStateOf(prefs.getFloat("crossfade_duration", 2.0f))

    var isVolumeNormalized by mutableStateOf(prefs.getBoolean("vol_norm", false))
    var volumeBoostLevel by mutableFloatStateOf(prefs.getFloat("vol_boost", 100f))
    var isMonoAudio by mutableStateOf(prefs.getBoolean("mono", false))
    var monoChannelBalance by mutableFloatStateOf(prefs.getFloat("mono_channel_balance", 0f).coerceIn(-1f, 1f))
        private set

    var userSelectedAudioOutput by mutableStateOf("Auto")
    var effectiveAudioOutput by mutableStateOf("Phone")

    var isEqEnabled by mutableStateOf(prefs.getBoolean("eq_enabled", true))
    var eqBandsCount by mutableIntStateOf(5)
    val eqBandLevels = mutableStateMapOf<Int, Int>()
    val eqCenterFreqs = mutableStateMapOf<Int, Int>()
    var eqMinLevel by mutableIntStateOf(-1500)
    var eqMaxLevel by mutableIntStateOf(1500)
    val eqPresetNames = mutableStateListOf<String>()
    var selectedEqPreset by mutableStateOf(prefs.getString("selected_eq_preset", "Original") ?: "Original")

    val standardPresetCurves = mapOf(
        "Original" to listOf(0, 0, 0, 0, 0),
        "Flat" to listOf(0, 0, 0, 0, 0),
        "Rock" to listOf(500, 300, -100, 200, 500),
        "Pop" to listOf(-100, 200, 500, 200, -100),
        "Jazz" to listOf(400, 200, -200, 200, 400),
        "Classical" to listOf(500, 300, -100, 200, 400),
        "Hip Hop" to listOf(600, 400, 0, 200, 400),
        "Dance" to listOf(500, 100, 200, 400, 200),
        "Bass Boost" to listOf(800, 500, 200, 0, 0),
        "Vocal Boost" to listOf(-300, 100, 600, 300, -200)
    )

    var bassBoostPercent by mutableIntStateOf(prefs.getInt("bass_boost", 50))
    var virtualizerPercent by mutableIntStateOf(prefs.getInt("virtualizer", 30))
    var isStopBass by mutableStateOf(prefs.getBoolean("stop_bass", false))
    var isRemoveVocals by mutableStateOf(prefs.getBoolean("remove_vocals", false))

    var profileName by mutableStateOf(prefs.getString("prof_name", "Bharat Bhushan") ?: "Bharat Bhushan")
    var profileEmail by mutableStateOf(prefs.getString("prof_email", "") ?: "")
    var profileImagePath by mutableStateOf(prefs.getString("prof_image_path", null))

    // Balanced Memory-Safe Artwork Cache (~10% heap, paired with Coil 15% = 25% total ceiling)
    private val maxCacheSize = (Runtime.getRuntime().maxMemory() / 1024 / 10).toInt().coerceIn(8 * 1024, 48 * 1024)
    private val memoryCache = object : LruCache<Long, Bitmap>(maxCacheSize) {
        override fun sizeOf(key: Long, bitmap: Bitmap): Int = (bitmap.byteCount / 1024).coerceAtLeast(1)
    }

    private val trimMemoryListener: (Int) -> Unit = { level ->
        if (!isReleased) {
            trimMemory(level)
        }
    }

    fun trimMemory(level: Int) {
        try {
            when {
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                    level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
                    memoryCache.evictAll()
                    if (replayGainCache.size > 512) replayGainCache.clear()
                    if (noArtSongIds.size > MAX_NEGATIVE_ART_CACHE) noArtSongIds.clear()
                }
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                    level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                    memoryCache.trimToSize((maxCacheSize / 4).coerceAtLeast(1024))
                }
            }
        } catch (_: Exception) {}
    }

    private fun isExternalAudioSink(dev: AudioDeviceInfo): Boolean {
        if (!dev.isSink) return false
        return dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            dev.type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            dev.type == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
            dev.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && dev.type == AudioDeviceInfo.TYPE_USB_HEADSET) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }

    private fun isBluetoothSpeakerDevice(dev: AudioDeviceInfo): Boolean {
        if (!dev.isSink) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER) {
            return true
        }
        if (dev.type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            dev.type == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
            dev.type == AudioDeviceInfo.TYPE_USB_DEVICE
        ) {
            return true
        }
        if (dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) {
            val name = dev.productName?.toString()?.lowercase(Locale.ENGLISH) ?: ""
            return SPEAKER_NAME_KEYWORDS.any { name.contains(it) }
        }
        return false
    }

    private fun isBudsOrHeadphonesDevice(dev: AudioDeviceInfo): Boolean {
        if (!dev.isSink) return false
        if (dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && dev.type == AudioDeviceInfo.TYPE_USB_HEADSET) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        ) {
            return true
        }
        if (dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) {
            return !isBluetoothSpeakerDevice(dev)
        }
        return false
    }

    private var hasInitializedAudioCallback = false
    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (isReleased) return
            val hasNewExternalSink = addedDevices?.any { isExternalAudioSink(it) } == true
            if (hasInitializedAudioCallback && hasNewExternalSink) {
                userSelectedAudioOutput = "Auto"
            }
            syncDeviceVolume()
            updateDeviceRoutingAndHighlight(isUserTap = false)

            if (hasInitializedAudioCallback && isHeadsetAutoResumeEnabled && hasNewExternalSink) {
                if (currentSong != null && !player.isPlaying) {
                    managerScope.launch {
                        delay(350L)
                        if (!isReleased && !player.isPlaying && currentSong != null) {
                            shouldResumeAfterInterruption = false
                            requestAppAudioFocus()
                            player.play()
                            isPlaying = true
                            startPositionTracker()
                            updateNotification()
                        }
                    }
                }
            }
            hasInitializedAudioCallback = true
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (isReleased) return
            val removedExternal = removedDevices?.any { isExternalAudioSink(it) } == true
            if (removedExternal) {
                val remainingOutputs = try {
                    audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                } catch (_: Exception) {
                    emptyArray()
                }
                val hasAnyExternal = remainingOutputs.any { isExternalAudioSink(it) }
                val hasBuds = remainingOutputs.any { isBudsOrHeadphonesDevice(it) }
                val hasSpeaker = remainingOutputs.any { isBluetoothSpeakerDevice(it) }

                when (userSelectedAudioOutput) {
                    "Buds" -> if (!hasBuds) userSelectedAudioOutput = "Auto"
                    "Speaker" -> if (!hasSpeaker) userSelectedAudioOutput = "Auto"
                    "Phone" -> if (!hasAnyExternal) userSelectedAudioOutput = "Auto"
                }
            }
            syncDeviceVolume()
            updateDeviceRoutingAndHighlight(isUserTap = false)
        }
    }

    private var mediaActionReceiver: BroadcastReceiver? = null

    init {
        activeInstance = this
        MelovishApp.registerTrimMemoryListener(trimMemoryListener)
        AudioEffectsManager.init(context)
        ListeningStatsManager.ensureStarted(context)
        MelovishExtendedStatsEngine.init(context)
        PerDeviceEqManager.init(context)
        MelovishMultiQueueManager.init(context)
        AudioEffectsManager.syncMasterEqEnabled(isEqEnabled)
        player.repeatMode = repeatModeState
        player.shuffleModeEnabled = false
        player.skipSilenceEnabled = isSilenceTrimmingEnabled
        initDefaultEqualizerState()
        initMediaSession()
        createNotificationChannel()
        setupBroadcastReceiver()
        loadPreferences()
        loadColorPresets()
        setupPlayerListener()
        syncDeviceVolume()
        applyChannelMixing()
        registerAudioDeviceCallback()
        updateDeviceRoutingAndHighlight()

        // Real-time automatic file change listener via MediaStore ContentObserver
        try {
            val audioUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            context.contentResolver.registerContentObserver(audioUri, true, mediaStoreObserver)
            isContentObserverRegistered = true
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) e.printStackTrace()
        }

        AudioEffectsManager.onPlaybackSpeedChangeRequested = { speed, pitch ->
            if (!isReleased) {
                try {
                    playbackSpeed = speed
                    player.playbackParameters = PlaybackParameters(speed, pitch)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if (BuildConfig.DEBUG) e.printStackTrace()
                }
            }
        }

        if (AudioEffectsManager.isLofiEnabled.value) {
            val spd = AudioEffectsManager.lofiSpeed.floatValue
            val pit = AudioEffectsManager.lofiPitch.floatValue
            playbackSpeed = spd
            player.playbackParameters = PlaybackParameters(spd, pit)
        } else if (isPersistPlaybackSpeed && playbackSpeed != 1.0f) {
            player.playbackParameters = PlaybackParameters(playbackSpeed, 1.0f)
        }

        managerScope.launch(Dispatchers.IO) {
            loadInstantCacheAsync()
        }
    }

    // =========================================================================
    // PHASE 2 & 3 SETTINGS, A-B LOOP, SHAKE-TO-EXTEND & SHUFFLE BLACKLIST
    // =========================================================================

    fun toggleWaveformSeekbar(enabled: Boolean) {
        isWaveformSeekbarEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("waveform_seekbar_enabled", enabled).apply()
        }
    }

    fun toggleReactiveGlow(enabled: Boolean) {
        isReactiveGlowEnabled = enabled
        AudioEffectsManager.visualizerProcessor.enabled = enabled && isPlaying
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("reactive_glow_enabled", enabled).apply()
        }
    }

    fun setAbLoopPointA() {
        val pos = currentPosition.coerceAtLeast(0L)
        abLoopStartMs = pos
        if (abLoopEndMs != null && abLoopEndMs!! <= pos + 300L) {
            abLoopEndMs = null
            isAbLoopActive = false
        }
    }

    fun setAbLoopPointB() {
        val start = abLoopStartMs ?: 0L
        if (abLoopStartMs == null) abLoopStartMs = 0L
        val end = currentPosition.coerceAtLeast(start + 500L).coerceAtMost(duration.coerceAtLeast(start + 500L))
        abLoopEndMs = end
        isAbLoopActive = true
        if (currentPosition >= end) {
            seekTo(start)
        }
    }

    fun toggleAbLoopActive() {
        val a = abLoopStartMs
        val b = abLoopEndMs
        if (a != null && b != null && b > a) {
            isAbLoopActive = !isAbLoopActive
        }
    }

    fun clearAbLoop() {
        abLoopStartMs = null
        abLoopEndMs = null
        isAbLoopActive = false
    }

    fun toggleShakeToExtend(enabled: Boolean) {
        isShakeToExtendEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("shake_to_extend_sleep", enabled).apply()
        }
        if (enabled && sleepTimerRemainingSeconds > 0) {
            registerShakeSensor()
        } else if (!enabled) {
            unregisterShakeSensor()
        }
    }

    fun setShakeExtendDuration(minutes: Int) {
        val clamped = minutes.coerceIn(15, 60)
        shakeExtendMinutes = clamped
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putInt("shake_extend_minutes", clamped).apply()
        }
    }

    fun isSongBlacklistedInShuffle(song: Song): Boolean {
        return song.id in shuffleBlacklistedSongIds || song.folderName in shuffleBlacklistedFolders
    }

    fun toggleShuffleBlacklistSong(songId: Long) {
        if (songId in shuffleBlacklistedSongIds) {
            shuffleBlacklistedSongIds.remove(songId)
        } else {
            shuffleBlacklistedSongIds.add(songId)
        }
        val snapshot = shuffleBlacklistedSongIds.map { it.toString() }.toSet()
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putStringSet("shuffle_blacklist_songs", snapshot).apply()
        }
    }

    fun toggleShuffleBlacklistFolder(folderName: String) {
        if (folderName in shuffleBlacklistedFolders) {
            shuffleBlacklistedFolders.remove(folderName)
        } else {
            shuffleBlacklistedFolders.add(folderName)
        }
        val snapshot = shuffleBlacklistedFolders.toSet()
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putStringSet("shuffle_blacklist_folders", snapshot).apply()
        }
    }

    private fun filterShuffleCandidates(source: List<Song>, keepSong: Song? = null): List<Song> {
        val allowed = source.filter { it.id == keepSong?.id || !isSongBlacklistedInShuffle(it) }
        return if (allowed.isNotEmpty()) allowed else source
    }

    fun setProEqModeActive(active: Boolean) {
        AudioEffectsManager.setProEqActive(active, isEqEnabled)
        try {
            equalizer?.enabled = isEqEnabled && !active
        } catch (_: Exception) {}
        PerDeviceEqManager.notifyManualEqAdjusted(context, this)
    }

    // =========================================================================
    // NEW SETTINGS TOGGLES & PREFERENCES
    // =========================================================================

    fun toggleSilenceTrimming(enabled: Boolean) {
        isSilenceTrimmingEnabled = enabled
        try {
            player.skipSilenceEnabled = enabled
        } catch (_: Exception) {}
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("silence_trimming", enabled).apply()
        }
    }

    fun toggleHeadsetAutoResume(enabled: Boolean) {
        isHeadsetAutoResumeEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("headset_auto_resume", enabled).apply()
        }
    }

    fun togglePersistPlaybackSpeed(enabled: Boolean) {
        isPersistPlaybackSpeed = enabled
        val speedSnapshot = playbackSpeed
        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putBoolean("persist_playback_speed", enabled)
                .putFloat("saved_playback_speed", speedSnapshot)
                .apply()
        }
    }

    fun resetPlaybackSpeed() {
        playbackSpeed = 1.0f
        if (!AudioEffectsManager.isLofiEnabled.value) {
            player.playbackParameters = PlaybackParameters(1.0f, 1.0f)
        }
        playbackSpeedSaveJob?.cancel()
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putFloat("saved_playback_speed", 1.0f).apply()
        }
    }

    fun toggleAnimatedBackground(enabled: Boolean) {
        isAnimatedBackgroundEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("animated_background_enabled", enabled).apply()
        }
    }

    fun toggleCompactNavMorph(enabled: Boolean) {
        isCompactNavMorphEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("compact_nav_morph_enabled", enabled).apply()
        }
    }

    fun togglePagerTransitionEnabled(enabled: Boolean) {
        isPagerTransitionEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("pager_transition_enabled", enabled).apply()
        }
        if (enabled) {
            setPagerTransition(rememberedCustomTransition)
        } else {
            setPagerTransition(PagerTransitionEffect.SLIDE)
        }
    }

    fun selectCustomPagerTransition(effect: PagerTransitionEffect) {
        rememberedCustomTransition = effect
        isPagerTransitionEnabled = true
        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putBoolean("pager_transition_enabled", true)
                .putString("pager_transition_custom_saved", effect.name)
                .apply()
        }
        setPagerTransition(effect)
    }

    fun toggleVolumeBoostEnabled(enabled: Boolean) {
        isVolumeBoostEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("vol_boost_enabled", enabled).apply()
        }
        if (enabled) {
            setVolumeBoost(rememberedVolumeBoostLevel)
        } else {
            setVolumeBoost(100f)
        }
    }

    fun updateVolumeBoostSlider(level: Float) {
        val clamped = level.coerceIn(100f, 200f)
        rememberedVolumeBoostLevel = clamped
        volumeBoostLevel = clamped
        applySmoothVolumeBoost(clamped)
        volumeBoostSaveJob?.cancel()
        volumeBoostSaveJob = managerScope.launch(Dispatchers.IO) {
            delay(180L)
            prefs.edit()
                .putFloat("saved_vol_boost_level", clamped)
                .putFloat("vol_boost", clamped)
                .apply()
        }
    }

    fun saveRememberedMinDurationSec(seconds: Int) {
        val clamped = seconds.coerceIn(1, 180)
        rememberedMinDurationSec = clamped
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putInt("saved_min_duration_sec", clamped).apply()
        }
    }

    fun toggleMusicPlayerLayouts(enabled: Boolean) {
        isMusicPlayerLayoutsEnabled = enabled
        val targetLayout = if (enabled) rememberedCustomPlayerLayout else MusicPlayerLayout.CLASSIC
        musicPlayerLayout = targetLayout
        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putBoolean("music_player_layouts_enabled", enabled)
                .putString("music_player_layout", targetLayout.name)
                .apply()
        }
    }

    @JvmName("updateMusicPlayerLayout")
    fun setMusicPlayerLayout(layout: MusicPlayerLayout) {
        rememberedCustomPlayerLayout = layout
        if (!isMusicPlayerLayoutsEnabled) {
            isMusicPlayerLayoutsEnabled = true
        }
        musicPlayerLayout = layout
        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putBoolean("music_player_layouts_enabled", true)
                .putString("music_player_layout", layout.name)
                .putString("music_player_layout_custom_saved", layout.name)
                .apply()
        }
    }

    fun setStartupTab(tab: String) {
        defaultStartupTab = tab
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("default_startup_tab", tab).apply()
        }
    }

    fun setMinDurationFilter(seconds: Int) {
        minDurationFilterSeconds = seconds.coerceAtLeast(0)
        val filterVal = minDurationFilterSeconds
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putInt("min_duration_filter_sec", filterVal).apply()
        }
        applyVisibilityFiltersToCatalog()
    }

    private fun applyVisibilityFiltersToCatalog() {
        val hiddenFoldersSet = hiddenFolders.toHashSet()
        val hiddenAudioSet = hiddenAudioIds.toHashSet()
        val minMs = minDurationFilterSeconds * 1000L
        val filtered = rawStorageSongs.filter {
            it.folderName !in hiddenFoldersSet &&
                it.id !in hiddenAudioSet &&
                (minMs <= 0L || it.duration >= minMs)
        }
        allSongs.clear()
        allSongs.addAll(filtered)
        rebuildSongIndex(filtered)
        libraryVersion++
        totalSongsCount = filtered.size
        refreshHistory()
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putInt("total_library_song_count", filtered.size).apply()
            persistSongsCache(filtered)
        }
        refreshArtistsInBackground()
    }

    private fun initDefaultEqualizerState() {
        eqPresetNames.clear()
        eqPresetNames.addAll(standardPresetCurves.keys)

        eqBandsCount = 5
        eqCenterFreqs[0] = 60
        eqCenterFreqs[1] = 230
        eqCenterFreqs[2] = 910
        eqCenterFreqs[3] = 3600
        eqCenterFreqs[4] = 14000

        for (i in 0 until 5) {
            eqBandLevels[i] = prefs.getInt("eq_band_$i", 0)
        }
        savedBassBand0Level = eqBandLevels[0] ?: 0
    }

    private fun initMediaSession() {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            mediaSession = MediaSession.Builder(context, player)
                .setSessionActivity(pendingIntent)
                .build()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                MediaPlaybackService.NOTIF_CHANNEL_ID,
                "Playback Controls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Music playback controls and lockscreen carousel"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun registerAudioDeviceCallback() {
        try {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
            isAudioDeviceCallbackRegistered = true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
        }
    }

    private fun setupBroadcastReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (isReleased) return
                when (intent?.action) {
                    "ACTION_PLAY" -> if (!isPlaying) togglePlayPause()
                    "ACTION_PAUSE" -> if (isPlaying) togglePlayPause()
                    "ACTION_NEXT" -> playNext()
                    "ACTION_PREV" -> playPrevious()
                }
            }
        }
        mediaActionReceiver = receiver
        val filter = IntentFilter().apply {
            addAction("ACTION_PLAY")
            addAction("ACTION_PAUSE")
            addAction("ACTION_NEXT")
            addAction("ACTION_PREV")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
        }
    }

    private fun setupPlayerListener() {
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (!isReleased && audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
                    bindHardwareAudioEffects(audioSessionId)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (isReleased || isSwitchingAudioOutput) return
                isPlaying = playing
                AudioEffectsManager.visualizerProcessor.enabled = playing && isReactiveGlowEnabled
                ListeningStatsManager.onPlaybackStateChanged(playing)
                if (playing) {
                    consecutivePlaybackErrors = 0
                    shouldResumeAfterInterruption = false
                    callEndMonitorJob?.cancel()
                    if (!isPreparingQueue) {
                        startPositionTracker()
                    }
                    if (isFadeOnStart && !isCrossfadeEnabled && player.currentPosition <= 1200L) {
                        triggerFadeIn(1000L)
                    }
                } else {
                    stopPositionTracker()
                }
                updateNotification()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (isReleased) return
                if (state == Player.STATE_READY) {
                    consecutivePlaybackErrors = 0
                    if (player.duration > 0L) {
                        duration = player.duration
                    }
                    val sessionId = player.audioSessionId
                    if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
                        bindHardwareAudioEffects(sessionId)
                    }
                    if (!isSwitchingAudioOutput) {
                        updateNotification()
                        updateDeviceRoutingAndHighlight()
                    }
                } else if (state == Player.STATE_ENDED && !isSwitchingAudioOutput) {
                    playNext()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (isReleased || isSwitchingAudioOutput) return
                val mediaIdLong = mediaItem?.mediaId?.toLongOrNull()
                val currentUri = mediaItem?.localConfiguration?.uri
                val matched = (if (mediaIdLong != null) songByIdMap[mediaIdLong] else null)
                    ?: playbackQueue.find { it.uri == currentUri }
                    ?: allSongs.find { it.uri == currentUri }
                if (matched != null) {
                    // Suppress duplicate transition fired immediately by playSong() so playCount never doubles & initialPositionMs isn't wiped
                    if (matched.id == suppressNextTransitionForSongId &&
                        reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                    ) {
                        suppressNextTransitionForSongId = -1L
                        return
                    }
                    suppressNextTransitionForSongId = -1L

                    val song = (songByIdMap[matched.id] ?: matched)
                        .copy(isFavorite = isSongFavorite(matched.id))
                    if (currentSong?.id != song.id) clearAbLoop()
                    currentSong = song
                    currentPosition = 0L
                    duration = song.duration
                    saveSongPosition(song.id, 0L)
                    recordSongPlayed(song)
                    updateNotification()
                    applyVolumeNormalization()

                    fadeJob?.cancel()
                    isFadingOutForCrossfade = false
                    if (isCrossfadeEnabled) {
                        val fadeMs = (crossfadeDuration * 1000).toLong().coerceIn(1000L, 12000L)
                        triggerFadeIn(fadeMs)
                    } else if (isFadeOnStart) {
                        triggerFadeIn(1200L)
                    } else {
                        player.volume = targetPlaybackVolume()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isReleased) return
                if (BuildConfig.DEBUG) error.printStackTrace()
                consecutivePlaybackErrors++
                managerScope.launch(Dispatchers.Main.immediate) {
                    if (consecutivePlaybackErrors <= MAX_CONSECUTIVE_PLAYBACK_ERRORS && playbackQueue.size > 1) {
                        Toast.makeText(context, "Track unplayable, skipping...", Toast.LENGTH_SHORT).show()
                        playNext()
                    } else {
                        consecutivePlaybackErrors = 0
                        isPlaying = false
                        stopPositionTracker()
                        try { player.pause() } catch (_: Exception) {}
                        updateNotification()
                        Toast.makeText(context, "Unable to play selected audio file", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    fun bindHardwareAudioEffects(sessionId: Int) {
        if (isReleased || sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        if (boundAudioSessionId == sessionId && equalizer != null) {
            updateAudioEffectsState()
            return
        }

        try {
            releaseAudioEffects()
            boundAudioSessionId = sessionId

            equalizer = Equalizer(0, sessionId).apply {
                enabled = isEqEnabled && !AudioEffectsManager.isProEqModeActive
                val range = bandLevelRange
                if (range != null && range.size >= 2) {
                    eqMinLevel = range[0].toInt()
                    eqMaxLevel = range[1].toInt()
                }
                eqBandsCount = numberOfBands.toInt().coerceAtLeast(1)
                for (i in 0 until eqBandsCount) {
                    val freq = getCenterFreq(i.toShort()) / 1000
                    if (freq > 0) eqCenterFreqs[i] = freq
                    val level = eqBandLevels[i] ?: 0
                    setBandLevel(i.toShort(), level.coerceIn(eqMinLevel, eqMaxLevel).toShort())
                }
            }

            bassBoost = BassBoost(0, sessionId).apply {
                enabled = !isStopBass && isEqEnabled
                setStrength((bassBoostPercent * 10).toShort().coerceIn(0, 1000))
            }

            virtualizer = Virtualizer(0, sessionId).apply {
                enabled = isEqEnabled
                setStrength((virtualizerPercent * 10).toShort().coerceIn(0, 1000))
            }

            loudnessEnhancer = LoudnessEnhancer(sessionId).apply {
                applySmoothVolumeBoost(volumeBoostLevel)
            }

            AudioEffectsManager.syncMasterEqEnabled(isEqEnabled)
            applyVolumeNormalization()
            applyChannelMixing()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
        }
    }

    private fun updateAudioEffectsState() {
        try {
            equalizer?.enabled = isEqEnabled && !AudioEffectsManager.isProEqModeActive
            for (i in 0 until eqBandsCount) {
                val lvl = eqBandLevels[i] ?: 0
                equalizer?.setBandLevel(i.toShort(), lvl.coerceIn(eqMinLevel, eqMaxLevel).toShort())
            }

            bassBoost?.enabled = !isStopBass && isEqEnabled
            bassBoost?.setStrength((bassBoostPercent * 10).toShort().coerceIn(0, 1000))

            virtualizer?.enabled = isEqEnabled
            virtualizer?.setStrength((virtualizerPercent * 10).toShort().coerceIn(0, 1000))

            AudioEffectsManager.syncMasterEqEnabled(isEqEnabled)
            applySmoothVolumeBoost(volumeBoostLevel)
            applyVolumeNormalization()
            applyChannelMixing()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
        }
    }

    private fun releaseAudioEffects() {
        try { equalizer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        try { virtualizer?.release() } catch (_: Exception) {}
        try { loudnessEnhancer?.release() } catch (_: Exception) {}
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        boundAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    fun attachAudioEffects() {
        val sessionId = if (boundAudioSessionId != C.AUDIO_SESSION_ID_UNSET && boundAudioSessionId != 0) {
            boundAudioSessionId
        } else {
            player.audioSessionId
        }
        if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
            bindHardwareAudioEffects(sessionId)
        }
    }

    fun setEqBandLevel(band: Int, level: Int) {
        eqBandLevels[band] = level
        if (band == 0) savedBassBand0Level = level
        selectedEqPreset = "Custom"
        if (!isEqEnabled) {
            isEqEnabled = true
            managerScope.launch(Dispatchers.IO) {
                prefs.edit().putBoolean("eq_enabled", true).apply()
            }
        }
        try {
            equalizer?.enabled = !AudioEffectsManager.isProEqModeActive
            equalizer?.setBandLevel(band.toShort(), level.coerceIn(eqMinLevel, eqMaxLevel).toShort())
        } catch (_: Exception) {}

        val levelsSnapshot = IntArray(eqBandsCount) { i -> eqBandLevels[i] ?: 0 }
        eqBandSaveJob?.cancel()
        eqBandSaveJob = managerScope.launch(Dispatchers.IO) {
            delay(180L)
            val editor = prefs.edit().putString("selected_eq_preset", "Custom")
            for (i in levelsSnapshot.indices) {
                editor.putInt("eq_band_$i", levelsSnapshot[i])
            }
            editor.apply()
            withContext(Dispatchers.Main.immediate) {
                PerDeviceEqManager.notifyManualEqAdjusted(context, this@MusicManager)
            }
        }
    }

    fun applyEqPreset(presetName: String) {
        selectedEqPreset = presetName
        if (!isEqEnabled) {
            isEqEnabled = true
            managerScope.launch(Dispatchers.IO) {
                prefs.edit().putBoolean("eq_enabled", true).apply()
            }
        }
        val curve = standardPresetCurves[presetName] ?: standardPresetCurves["Flat"] ?: listOf(0, 0, 0, 0, 0)
        for (i in 0 until eqBandsCount) {
            val lvl = if (i < curve.size) curve[i] else 0
            eqBandLevels[i] = lvl
            if (i == 0) savedBassBand0Level = lvl
            try {
                equalizer?.enabled = !AudioEffectsManager.isProEqModeActive
                equalizer?.setBandLevel(i.toShort(), lvl.coerceIn(eqMinLevel, eqMaxLevel).toShort())
            } catch (_: Exception) {}
        }
        val bandCountSnapshot = eqBandsCount
        eqBandSaveJob?.cancel()
        managerScope.launch(Dispatchers.IO) {
            val editor = prefs.edit().putString("selected_eq_preset", presetName)
            for (i in 0 until bandCountSnapshot) {
                val lvl = if (i < curve.size) curve[i] else 0
                editor.putInt("eq_band_$i", lvl)
            }
            editor.apply()
        }
        PerDeviceEqManager.notifyManualEqAdjusted(context, this)
    }

    fun toggleEqualizer(enabled: Boolean) {
        isEqEnabled = enabled
        AudioEffectsManager.syncMasterEqEnabled(enabled)
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("eq_enabled", enabled).apply()
        }
        try {
            equalizer?.enabled = enabled && !AudioEffectsManager.isProEqModeActive
            bassBoost?.enabled = !isStopBass && enabled
            virtualizer?.enabled = enabled
        } catch (_: Exception) {}
        PerDeviceEqManager.notifyManualEqAdjusted(context, this)
    }

    fun setBassBoost(percent: Int) {
        bassBoostPercent = percent
        if (!isEqEnabled) {
            isEqEnabled = true
            AudioEffectsManager.syncMasterEqEnabled(true)
            managerScope.launch(Dispatchers.IO) {
                prefs.edit().putBoolean("eq_enabled", true).apply()
            }
        }
        try {
            bassBoost?.enabled = !isStopBass
            bassBoost?.setStrength((percent * 10).toShort().coerceIn(0, 1000))
        } catch (_: Exception) {}

        bassBoostSaveJob?.cancel()
        bassBoostSaveJob = managerScope.launch(Dispatchers.IO) {
            delay(180L)
            prefs.edit().putInt("bass_boost", percent).apply()
            withContext(Dispatchers.Main.immediate) {
                PerDeviceEqManager.notifyManualEqAdjusted(context, this@MusicManager)
            }
        }
    }

    fun setVirtualizer(percent: Int) {
        virtualizerPercent = percent
        if (!isEqEnabled) {
            isEqEnabled = true
            AudioEffectsManager.syncMasterEqEnabled(true)
            managerScope.launch(Dispatchers.IO) {
                prefs.edit().putBoolean("eq_enabled", true).apply()
            }
        }
        try {
            virtualizer?.enabled = true
            virtualizer?.setStrength((percent * 10).toShort().coerceIn(0, 1000))
        } catch (_: Exception) {}

        virtualizerSaveJob?.cancel()
        virtualizerSaveJob = managerScope.launch(Dispatchers.IO) {
            delay(180L)
            prefs.edit().putInt("virtualizer", percent).apply()
            withContext(Dispatchers.Main.immediate) {
                PerDeviceEqManager.notifyManualEqAdjusted(context, this@MusicManager)
            }
        }
    }

    fun toggleStopBass(stop: Boolean) {
        isStopBass = stop
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("stop_bass", stop).apply()
        }
        try {
            bassBoost?.enabled = !stop && isEqEnabled
            if (stop && eqBandsCount > 0) {
                equalizer?.setBandLevel(0.toShort(), eqMinLevel.toShort())
                eqBandLevels[0] = eqMinLevel
            } else if (!stop && eqBandsCount > 0) {
                val restored = savedBassBand0Level.coerceIn(eqMinLevel, eqMaxLevel)
                equalizer?.setBandLevel(0.toShort(), restored.toShort())
                eqBandLevels[0] = restored
            }
        } catch (_: Exception) {}
    }

    fun toggleRemoveVocals(remove: Boolean) {
        isRemoveVocals = remove
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("remove_vocals", remove).apply()
        }
        applyChannelMixing()

        if (remove && isEqEnabled && eqBandsCount >= 3) {
            val midBand = eqBandsCount / 2
            try {
                equalizer?.setBandLevel(midBand.toShort(), (eqMinLevel * 0.7f).toInt().toShort())
            } catch (_: Exception) {}
        } else if (!remove && isEqEnabled && eqBandsCount >= 3) {
            val midBand = eqBandsCount / 2
            val saved = eqBandLevels[midBand] ?: 0
            try {
                equalizer?.setBandLevel(midBand.toShort(), saved.toShort())
            } catch (_: Exception) {}
        }
    }

    private fun applySmoothVolumeBoost(level: Float) {
        if (loudnessEnhancer == null) {
            val sId = if (boundAudioSessionId != C.AUDIO_SESSION_ID_UNSET && boundAudioSessionId != 0) {
                boundAudioSessionId
            } else {
                player.audioSessionId
            }
            if (sId != C.AUDIO_SESSION_ID_UNSET && sId != 0) {
                try {
                    loudnessEnhancer = LoudnessEnhancer(sId)
                } catch (_: Exception) {}
            }
        }

        if (level <= 100f) {
            try {
                loudnessEnhancer?.setTargetGain(0)
                loudnessEnhancer?.enabled = false
            } catch (_: Exception) {}
            if (isVolumeNormalized) {
                applyVolumeNormalization()
            }
            return
        }

        val boostFactor = ((level - 100f) / 100f).coerceIn(0f, 1f)
        val cleanGainMb = (ln(1.0 + (boostFactor * 1.718)) * 850.0).toInt().coerceIn(0, 950)

        try {
            loudnessEnhancer?.setTargetGain(cleanGainMb)
            loudnessEnhancer?.enabled = true
        } catch (_: Exception) {}
    }

    fun setVolumeBoost(level: Float) {
        volumeBoostLevel = level
        applySmoothVolumeBoost(level)
        volumeBoostSaveJob?.cancel()
        volumeBoostSaveJob = managerScope.launch(Dispatchers.IO) {
            delay(180L)
            prefs.edit().putFloat("vol_boost", level).apply()
        }
    }

    fun toggleVolumeNormalization(enabled: Boolean) {
        isVolumeNormalized = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("vol_norm", enabled).apply()
        }
        applyVolumeNormalization()
    }

    private fun applyVolumeNormalization() {
        val song = currentSong
        if (!isVolumeNormalized || song == null) {
            currentReplayGainVolume = 1.0f
            if (volumeBoostLevel <= 100f) {
                try { loudnessEnhancer?.enabled = false } catch (_: Exception) {}
            }
            if (!isDucked) player.volume = 1.0f
            return
        }

        val cachedDb = replayGainCache[song.id]
        if (cachedDb != null) {
            applyReplayGainDb(cachedDb)
            return
        }

        managerScope.launch(Dispatchers.IO) {
            val parsedDb = readReplayGainDbFromFile(song)
            replayGainCache[song.id] = parsedDb
            withContext(Dispatchers.Main.immediate) {
                if (!isReleased && currentSong?.id == song.id && isVolumeNormalized) {
                    applyReplayGainDb(parsedDb)
                }
            }
        }
    }

    private fun readReplayGainDbFromFile(song: Song): Float {
        try {
            val file = File(song.path)
            if (file.exists() && file.canRead()) {
                val audioFile = AudioFileIO.read(file)
                val tag = audioFile.tag
                if (tag != null) {
                    val fields = tag.fields
                    while (fields.hasNext()) {
                        val field = fields.next()
                        val str = field.toString()
                        if (str.contains("REPLAYGAIN_TRACK_GAIN", ignoreCase = true)) {
                            val match = Regex("""([+-]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE).find(str)
                            val parsed = match?.groupValues?.getOrNull(1)?.toFloatOrNull()
                            if (parsed != null) return parsed.coerceIn(-12f, 12f)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        return 0.0f
    }

    private fun applyReplayGainDb(targetDb: Float) {
        if (targetDb < -0.05f) {
            val linear = 10f.pow(targetDb / 20f).coerceIn(0.25f, 1.0f)
            currentReplayGainVolume = linear
            if (!isDucked) player.volume = linear
            try {
                if (volumeBoostLevel <= 100f) {
                    loudnessEnhancer?.setTargetGain(0)
                    loudnessEnhancer?.enabled = false
                }
            } catch (_: Exception) {}
        } else if (targetDb > 0.05f) {
            currentReplayGainVolume = 1.0f
            if (!isDucked) player.volume = 1.0f
            val baseGain = (targetDb * 80).toInt().coerceIn(0, 600)
            try {
                if (volumeBoostLevel <= 100f) {
                    loudnessEnhancer?.setTargetGain(baseGain)
                    loudnessEnhancer?.enabled = true
                }
            } catch (_: Exception) {}
        } else {
            currentReplayGainVolume = 1.0f
            if (!isDucked) player.volume = 1.0f
            try {
                if (volumeBoostLevel <= 100f) {
                    loudnessEnhancer?.setTargetGain(0)
                    loudnessEnhancer?.enabled = false
                }
            } catch (_: Exception) {}
        }
    }

    fun toggleLosslessAudio(enabled: Boolean) {
        isLosslessEnabled = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("lossless", enabled).apply()
        }
        val spatialization = if (enabled) {
            C.SPATIALIZATION_BEHAVIOR_AUTO
        } else {
            C.SPATIALIZATION_BEHAVIOR_NEVER
        }
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .setSpatializationBehavior(spatialization)
                .build(),
            false
        )
    }

    fun toggleMonoAudio(enabled: Boolean) {
        isMonoAudio = enabled
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("mono", enabled).apply()
        }
        applyChannelMixing()
    }

    @JvmName("updateMonoChannelBalance")
    fun setMonoChannelBalance(balance: Float) {
        val clamped = balance.coerceIn(-1f, 1f)
        monoChannelBalance = clamped
        applyChannelMixing()
        monoBalanceSaveJob?.cancel()
        monoBalanceSaveJob = managerScope.launch(Dispatchers.IO) {
            delay(180L)
            prefs.edit().putFloat("mono_channel_balance", clamped).apply()
        }
    }

    private fun applyChannelMixing() {
        try {
            val matrix = when {
                isRemoveVocals -> {
                    ChannelMixingMatrix(2, 2, floatArrayOf(0.707f, -0.707f, -0.707f, 0.707f))
                }
                isMonoAudio -> {
                    val leftGain = 1f - monoChannelBalance.coerceIn(0f, 1f)
                    val rightGain = 1f + monoChannelBalance.coerceIn(-1f, 0f)
                    ChannelMixingMatrix(
                        2,
                        2,
                        floatArrayOf(
                            0.5f * leftGain, 0.5f * rightGain,
                            0.5f * leftGain, 0.5f * rightGain
                        )
                    )
                }
                else -> {
                    ChannelMixingMatrix(2, 2, floatArrayOf(1.0f, 0.0f, 0.0f, 1.0f))
                }
            }
            channelMixingAudioProcessor.putChannelMixingMatrix(matrix)
        } catch (_: Exception) {}
    }

    private fun applyPreferredAudioDeviceSeamlessly(targetDevice: AudioDeviceInfo?, forceFlush: Boolean) {
        if (!forceFlush || (!player.isPlaying && !isPlaying)) {
            player.setPreferredAudioDevice(targetDevice)
            return
        }

        outputSwitchJob?.cancel()
        isSwitchingAudioOutput = true
        val savedIndex = player.currentMediaItemIndex.coerceAtLeast(0)
        val savedPos = player.currentPosition.coerceAtLeast(currentPosition)
        val resumeVol = targetPlaybackVolume()

        outputSwitchJob = managerScope.launch {
            try {
                player.volume = 0f
                player.stop()
                player.setPreferredAudioDevice(targetDevice)
                if (savedIndex in 0 until player.mediaItemCount) {
                    player.seekTo(savedIndex, savedPos)
                } else {
                    player.seekTo(savedPos)
                }
                player.prepare()
                player.play()

                var waitedMs = 0L
                while (isActive && player.playbackState != Player.STATE_READY && waitedMs < 250L) {
                    delay(10L)
                    waitedMs += 10L
                }

                val steps = 4
                for (i in 1..steps) {
                    delay(20L)
                    player.volume = resumeVol * (i.toFloat() / steps)
                }
                player.volume = targetPlaybackVolume()
            } finally {
                isSwitchingAudioOutput = false
                if (!isReleased) {
                    isPlaying = player.isPlaying
                    if (isPlaying) startPositionTracker() else stopPositionTracker()
                    updateNotification()
                }
            }
        }
    }

    fun setAudioOutputRouting(output: String) {
        userSelectedAudioOutput = output
        updateDeviceRoutingAndHighlight(isUserTap = true)
    }

    fun updateDeviceRoutingAndHighlight(isUserTap: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            effectiveAudioOutput = "Phone"
            return
        }

        try {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val builtInSpeaker = outputs.find { it.isSink && it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            val budsDevice = outputs.find { isBudsOrHeadphonesDevice(it) }
            val speakerDevice = outputs.find { isBluetoothSpeakerDevice(it) }
            val anyBluetoothOrExternal = outputs.find {
                it.isSink && (
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
                    )
            }

            when (userSelectedAudioOutput) {
                "Phone" -> {
                    effectiveAudioOutput = "Phone"
                    applyPreferredAudioDeviceSeamlessly(builtInSpeaker, forceFlush = isUserTap)
                }
                "Buds" -> {
                    val target = budsDevice ?: anyBluetoothOrExternal
                    if (target != null) {
                        effectiveAudioOutput = "Buds"
                        applyPreferredAudioDeviceSeamlessly(target, forceFlush = isUserTap)
                    } else {
                        userSelectedAudioOutput = "Auto"
                        effectiveAudioOutput = if (speakerDevice != null) "Speaker" else "Phone"
                        applyPreferredAudioDeviceSeamlessly(null, forceFlush = false)
                        if (isUserTap) {
                            Toast.makeText(context, "No headphones or buds connected", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                "Speaker" -> {
                    val target = speakerDevice ?: anyBluetoothOrExternal
                    if (target != null) {
                        effectiveAudioOutput = "Speaker"
                        applyPreferredAudioDeviceSeamlessly(target, forceFlush = isUserTap)
                    } else {
                        userSelectedAudioOutput = "Auto"
                        effectiveAudioOutput = if (budsDevice != null) "Buds" else "Phone"
                        applyPreferredAudioDeviceSeamlessly(null, forceFlush = false)
                        if (isUserTap) {
                            Toast.makeText(context, "No Bluetooth or external speaker connected", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                else -> {
                    effectiveAudioOutput = when {
                        budsDevice != null -> "Buds"
                        speakerDevice != null -> "Speaker"
                        else -> "Phone"
                    }
                    applyPreferredAudioDeviceSeamlessly(null, forceFlush = isUserTap)
                }
            }

            PerDeviceEqManager.onAudioOutputChanged(context, this, showToast = true)
            MelovishWidgetStore.syncFromManager(context, this)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
        }
    }

    fun toggleAlwaysPlay(enabled: Boolean) {
        isAlwaysPlay = enabled
        if (enabled) {
            shouldResumeAfterInterruption = false
            callEndMonitorJob?.cancel()
            abandonAppAudioFocus()
        } else if (player.isPlaying) {
            requestAppAudioFocus()
        }
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("always_play_enabled", enabled).apply()
        }
    }
// --- END OF PART 1 (Append Part 2 directly below this line) ---
    // View Modes
    fun updateHomeViewMode(mode: GridViewMode) {
        homeViewMode = mode
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_view_home", mode.name).apply()
        }
    }

    fun cycleNextHomeViewMode() {
        val modes = GridViewMode.values()
        val nextIdx = (homeViewMode.ordinal + 1) % modes.size
        updateHomeViewMode(modes[nextIdx])
    }

    fun updateLibraryFoldersViewMode(mode: GridViewMode) {
        libraryFoldersViewMode = mode
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_view_library_folders", mode.name).apply()
        }
    }

    fun cycleNextLibraryFoldersViewMode() {
        val modes = GridViewMode.values()
        val nextIdx = (libraryFoldersViewMode.ordinal + 1) % modes.size
        updateLibraryFoldersViewMode(modes[nextIdx])
    }

    fun updateFolderInnerViewMode(mode: GridViewMode) {
        folderInnerViewMode = mode
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_view_folder_inner", mode.name).apply()
        }
    }

    fun cycleNextFolderInnerViewMode() {
        val modes = GridViewMode.values()
        val nextIdx = (folderInnerViewMode.ordinal + 1) % modes.size
        updateFolderInnerViewMode(modes[nextIdx])
    }

    fun updateArtistsViewMode(mode: GridViewMode) {
        artistsViewMode = mode
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_view_artists", mode.name).apply()
        }
    }

    fun cycleNextArtistsViewMode() {
        val modes = GridViewMode.values()
        val nextIdx = (artistsViewMode.ordinal + 1) % modes.size
        updateArtistsViewMode(modes[nextIdx])
    }

    fun updateArtistInnerViewMode(mode: GridViewMode) {
        artistInnerViewMode = mode
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_view_artist_inner", mode.name).apply()
        }
    }

    fun cycleNextArtistInnerViewMode() {
        val modes = GridViewMode.values()
        val nextIdx = (artistInnerViewMode.ordinal + 1) % modes.size
        updateArtistInnerViewMode(modes[nextIdx])
    }

    fun updatePlaylistInnerViewMode(mode: GridViewMode) {
        playlistInnerViewMode = mode
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_view_playlist_inner", mode.name).apply()
        }
    }

    fun cycleNextPlaylistInnerViewMode() {
        val modes = GridViewMode.values()
        val nextIdx = (playlistInnerViewMode.ordinal + 1) % modes.size
        updatePlaylistInnerViewMode(modes[nextIdx])
    }

    fun updateFilteredSongsViewMode(mode: GridViewMode) {
        filteredSongsViewMode = mode
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_view_filtered_songs", mode.name).apply()
        }
    }

    fun cycleNextFilteredSongsViewMode() {
        val modes = GridViewMode.values()
        val nextIdx = (filteredSongsViewMode.ordinal + 1) % modes.size
        updateFilteredSongsViewMode(modes[nextIdx])
    }

    // Sort Orders
    fun setPersistentSongSort(order: SongSortOrder) {
        currentSortOrder = order
        val songsSnapshot = allSongs.toList()
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("saved_song_sort", order.name).apply()
            persistSongsCache(songsSnapshot)
        }
    }

    fun setPersistentFolderSort(order: FolderSortOrder) {
        currentFolderSortOrder = order
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("saved_folder_sort", order.name).apply()
        }
    }

    fun setPersistentFolderInnerSort(order: SongSortOrder) {
        folderInnerSortOrder = order
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("folder_inner_sort", order.name).apply()
        }
    }

    fun setPersistentArtistsSort(order: ArtistSortOrder) {
        artistsSortOrder = order
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_sort_artists", order.name).apply()
        }
    }

    fun setPersistentArtistInnerSort(order: SongSortOrder) {
        artistInnerSortOrder = order
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pref_sort_artist_inner", order.name).apply()
        }
    }

    fun setPersistentPlaylistInnerSort(order: SongSortOrder) {
        playlistInnerSortOrder = order
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("playlist_inner_sort", order.name).apply()
        }
    }

    fun getFilteredSortOrder(collectionKey: String): String {
        return filteredSortOrders[collectionKey] ?: "DEFAULT"
    }

    fun setFilteredSortOrder(collectionKey: String, sortKey: String) {
        filteredSortOrders[collectionKey] = sortKey
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("filtered_sort_$collectionKey", sortKey).apply()
        }
    }

    fun getSortedArtists(): List<ArtistItem> {
        return when (artistsSortOrder) {
            ArtistSortOrder.NAME_A_TO_Z -> parsedArtistsList.sortedBy { it.name.lowercase(Locale.getDefault()) }
            ArtistSortOrder.NAME_Z_TO_A -> parsedArtistsList.sortedByDescending { it.name.lowercase(Locale.getDefault()) }
            ArtistSortOrder.MOST_TRACKS -> parsedArtistsList.sortedByDescending { it.songs.size }
            ArtistSortOrder.FEWEST_TRACKS -> parsedArtistsList.sortedBy { it.songs.size }
            ArtistSortOrder.MOST_PLAYED -> parsedArtistsList.sortedWith(
                compareByDescending<ArtistItem> { a -> a.songs.sumOf { songByIdMap[it.id]?.playCount ?: it.playCount } }
                    .thenBy { it.name.lowercase(Locale.getDefault()) }
            )
            ArtistSortOrder.LEAST_PLAYED -> parsedArtistsList.sortedWith(
                compareBy<ArtistItem> { a -> a.songs.sumOf { songByIdMap[it.id]?.playCount ?: it.playCount } }
                    .thenBy { it.name.lowercase(Locale.getDefault()) }
            )
        }
    }

    fun setPagerTransition(effect: PagerTransitionEffect) {
        pagerTransitionEffect = effect
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("pager_transition_effect", effect.name).apply()
        }
    }

    fun triggerFadeIn(durationMs: Long = 1000L) {
        fadeJob?.cancel()
        fadeJob = managerScope.launch {
            player.volume = 0f
            val steps = 25
            val stepDelay = (durationMs / steps).coerceAtLeast(15L)
            for (i in 1..steps) {
                delay(stepDelay)
                player.volume = targetPlaybackVolume() * (i.toFloat() / steps)
            }
            player.volume = targetPlaybackVolume()
        }
    }

    private fun startCrossfadeOut(fadeDurationMs: Long) {
        fadeJob?.cancel()
        fadeJob = managerScope.launch {
            val steps = 20
            val stepDelay = (fadeDurationMs / steps).coerceAtLeast(20L)
            val initialVol = player.volume
            for (i in steps downTo 0) {
                player.volume = initialVol * (i.toFloat() / steps)
                delay(stepDelay)
            }
            player.volume = 0f
        }
    }

    private fun cancelActiveCrossfadeAndRestoreVolume() {
        if (isFadingOutForCrossfade || fadeJob?.isActive == true) {
            fadeJob?.cancel()
            isFadingOutForCrossfade = false
            player.volume = targetPlaybackVolume()
        }
    }

    private fun startPositionTracker() {
        if (positionTrackerJob?.isActive == true) return
        positionTrackerJob = managerScope.launch {
            var saveTickCounter = 0
            var widgetTickCounter = 0
            while (isActive && isPlaying) {
                if (!isSwitchingAudioOutput && !isPreparingQueue) {
                    val p = player.currentPosition.coerceAtLeast(0L)
                    currentPosition = p

                    // Phase 2: A-B Section Loop Check
                    val a = abLoopStartMs
                    val b = abLoopEndMs
                    if (isAbLoopActive && a != null && b != null && b > a && p >= b) {
                        player.seekTo(a)
                        currentPosition = a
                    }

                    saveTickCounter++
                    if (saveTickCounter >= 25) {
                        saveTickCounter = 0
                        currentSong?.let { song ->
                            saveSongPosition(song.id, p)
                        }
                    }

                    // Coalesced ~6s live widget progress & timestamp sync while playing
                    widgetTickCounter++
                    if (widgetTickCounter >= 50) {
                        widgetTickCounter = 0
                        MelovishWidgetStore.syncFromManager(context, this@MusicManager)
                    }

                    if (duration > 0L && !isAbLoopActive) {
                        val remainingMs = duration - p

                        if (isCrossfadeEnabled) {
                            val fadeWindowMs = (crossfadeDuration * 1000).toLong().coerceIn(1000L, 12000L)
                            val canAdvance = player.hasNextMediaItem() ||
                                (repeatModeState == Player.REPEAT_MODE_ALL && playbackQueue.size > 1)
                            if (canAdvance && remainingMs in 1..fadeWindowMs && !isFadingOutForCrossfade) {
                                isFadingOutForCrossfade = true
                                startCrossfadeOut(fadeWindowMs)
                            } else if (isFadingOutForCrossfade && remainingMs > fadeWindowMs + 400L) {
                                cancelActiveCrossfadeAndRestoreVolume()
                            }
                            if (canAdvance && remainingMs <= 250L) {
                                playNext()
                            }
                        }
                    }
                }
                delay(120L)
            }
        }
    }

    private fun stopPositionTracker() {
        positionTrackerJob?.cancel()
        positionTrackerJob = null
    }

    private fun syncDeviceVolume() {
        try {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f)
            val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
            currentVolume = (cur / max).coerceIn(0f, 1f)
        } catch (_: Exception) {
            currentVolume = 0.7f
        }
    }

    fun setHardwareVolume(volFraction: Float) {
        currentVolume = volFraction.coerceIn(0f, 1f)
        try {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (currentVolume * max).toInt(), 0)
        } catch (_: Exception) {}
    }

    // Instant Startup Cache Engine - Preserves exact sort layout on boot
    private suspend fun loadInstantCacheAsync() = withContext(Dispatchers.IO) {
        try {
            val cachedJson = prefs.getString("cached_songs_catalog", null)
            if (cachedJson.isNullOrBlank()) {
                withContext(Dispatchers.Main.immediate) { isInitialLoading = false }
                return@withContext
            }

            val arr = JSONArray(cachedJson)
            val list = ArrayList<Song>(arr.length())
            val cachedFavIds = ArrayList<Long>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.getLong("id")
                val isFav = o.optBoolean("isFavorite", false) || prefs.getBoolean("fav_$id", false)
                if (isFav) cachedFavIds.add(id)
                list.add(
                    Song(
                        id = id,
                        title = o.getString("title"),
                        artist = o.getString("artist"),
                        album = o.getString("album"),
                        albumId = o.getLong("albumId"),
                        duration = o.getLong("duration"),
                        size = o.getLong("size"),
                        uri = Uri.parse(o.getString("uri")),
                        path = o.getString("path"),
                        folderName = o.getString("folderName"),
                        releaseDate = o.optString("releaseDate", ""),
                        playCount = o.optInt("playCount", 0),
                        lastPlayed = o.optLong("lastPlayed", 0L),
                        isFavorite = isFav,
                        customCoverPath = o.optString("customCoverPath", null).takeIf { !it.isNullOrBlank() },
                        audioFormat = o.optString("audioFormat", "MP3"),
                        sampleRateHz = o.optInt("sampleRateHz", 44100),
                        bitDepth = o.optInt("bitDepth", 16),
                        replayGainTrackDb = 0.0f,
                        replayGainAlbumDb = 0.0f
                    )
                )
            }
            if (list.isNotEmpty()) {
                ArtistDataManager.init(context)
                val preParsedArtists = withContext(Dispatchers.Default) {
                    ArtistParsingEngine.parseAndGroupArtists(list)
                }

                withContext(Dispatchers.Main.immediate) {
                    cachedFavIds.forEach { favoriteSongIdsMap[it] = true }
                    val syncedList = list.map { s ->
                        val fav = isSongFavorite(s.id)
                        if (s.isFavorite == fav) s else s.copy(isFavorite = fav)
                    }
                    allSongs.clear()
                    allSongs.addAll(syncedList)
                    rawStorageSongs.clear()
                    rawStorageSongs.addAll(syncedList)
                    rebuildSongIndex(syncedList)
                    libraryVersion++
                    refreshHistory()
                    parsedArtistsList.clear()
                    parsedArtistsList.addAll(preParsedArtists)
                    isInitialLoading = false
                }
            } else {
                withContext(Dispatchers.Main.immediate) { isInitialLoading = false }
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            try {
                prefs.edit().remove("cached_songs_catalog").apply()
            } catch (_: Exception) {}
            withContext(Dispatchers.Main.immediate) { isInitialLoading = false }
        } finally {
            withContext(Dispatchers.Main.immediate) {
                if (!isReleased) scanStorage()
            }
        }
    }

    private fun persistSongsCache(songs: List<Song>) {
        val sortOrderSnapshot = currentSortOrder
        val listSnapshot = songs.toList()
        managerScope.launch(Dispatchers.IO) {
            try {
                val arr = JSONArray()
                val sortedSnapshot = when (sortOrderSnapshot) {
                    SongSortOrder.A_TO_Z -> listSnapshot.sortedBy { it.title.lowercase(Locale.getDefault()) }
                    SongSortOrder.Z_TO_A -> listSnapshot.sortedByDescending { it.title.lowercase(Locale.getDefault()) }
                    SongSortOrder.NEWEST -> listSnapshot.sortedByDescending { it.id }
                    SongSortOrder.OLDEST -> listSnapshot.sortedBy { it.id }
                    SongSortOrder.ARTIST -> listSnapshot.sortedBy { it.artist.lowercase(Locale.getDefault()) }
                    SongSortOrder.DURATION -> listSnapshot.sortedByDescending { it.duration }
                    SongSortOrder.FILE_SIZE -> listSnapshot.sortedByDescending { it.size }
                    SongSortOrder.MOST_PLAYED -> listSnapshot.sortedWith(
                        compareByDescending<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) }
                    )
                }

                sortedSnapshot.take(250).forEach { s ->
                    val o = JSONObject().apply {
                        put("id", s.id)
                        put("title", s.title)
                        put("artist", s.artist)
                        put("album", s.album)
                        put("albumId", s.albumId)
                        put("duration", s.duration)
                        put("size", s.size)
                        put("uri", s.uri.toString())
                        put("path", s.path)
                        put("folderName", s.folderName)
                        put("releaseDate", s.releaseDate)
                        put("playCount", s.playCount)
                        put("lastPlayed", s.lastPlayed)
                        put("isFavorite", s.isFavorite)
                        put("customCoverPath", s.customCoverPath ?: "")
                        put("audioFormat", s.audioFormat)
                        put("sampleRateHz", s.sampleRateHz)
                        put("bitDepth", s.bitDepth)
                    }
                    arr.put(o)
                }
                prefs.edit().putString("cached_songs_catalog", arr.toString()).apply()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }

    // Background Threaded Artist Sync
    fun refreshArtistsInBackground() {
        val songsSnapshot = allSongs.toList()
        managerScope.launch(Dispatchers.Default) {
            ArtistDataManager.init(context)
            val parsed = ArtistParsingEngine.parseAndGroupArtists(songsSnapshot)
            withContext(Dispatchers.Main.immediate) {
                if (!isReleased) {
                    parsedArtistsList.clear()
                    parsedArtistsList.addAll(parsed)
                }
            }
        }
    }

    fun scanStorage(forceRefresh: Boolean = false) {
        if (isReleased) return
        val audioPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            android.Manifest.permission.READ_MEDIA_AUDIO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(context, audioPerm) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            isInitialLoading = false
            return
        }
        if (isScanningStorage) {
            hasPendingScanRequest = true
            if (forceRefresh) pendingForceScanRefresh = true
            return
        }
        isScanningStorage = true

        // Snapshot mutable state lists on Main before switching to IO
        val hiddenFoldersSet = hiddenFolders.toHashSet()
        val hiddenAudioSet = hiddenAudioIds.toHashSet()
        val minMs = minDurationFilterSeconds * 1000L
        val playlistsSnapshot = customPlaylists.toList()
        val favIdsSnapshot = favoriteSongIdsMap.keys.toHashSet()
        playlistsSnapshot.find { it.name == "Favorites" }?.songIds?.forEach { favIdsSnapshot.add(it) }

        managerScope.launch(Dispatchers.IO) {
            try {
                val songList = ArrayList<Song>(4500)
                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }

                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.ALBUM_ID,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.SIZE,
                    MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.DATE_ADDED
                )

                val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
                val sortOrder = "${MediaStore.Audio.Media._ID} DESC"
                val allPrefsSnapshot = prefs.all

                context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val displayCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                    val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val rawName = cursor.getString(displayCol) ?: "Unknown Track"
                        val dotIndex = rawName.lastIndexOf('.')
                        val cleanTitle = if (dotIndex > 0) rawName.substring(0, dotIndex) else rawName
                        val rawArtist = cursor.getString(artistCol)
                        val artist = if (rawArtist.isNullOrBlank() || rawArtist.contains("unknown", ignoreCase = true)) "" else rawArtist
                        val album = cursor.getString(albumCol) ?: "Single"
                        val albumId = cursor.getLong(albumIdCol)
                        val durationMs = cursor.getLong(durationCol)
                        val fileSizeBytes = cursor.getLong(sizeCol)
                        val fullPath = cursor.getString(dataCol) ?: ""
                        val dateAddedSecs = cursor.getLong(dateCol)

                        val lastSlash = fullPath.lastIndexOf(File.separatorChar)
                        val parentFolder = if (lastSlash > 0) {
                            val prevSlash = fullPath.lastIndexOf(File.separatorChar, lastSlash - 1)
                            if (prevSlash >= 0) fullPath.substring(prevSlash + 1, lastSlash) else "Storage"
                        } else {
                            "Storage"
                        }

                        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

                        val playCount = (allPrefsSnapshot["play_count_$id"] as? Int) ?: 0
                        val lastPlayed = (allPrefsSnapshot["last_played_$id"] as? Long) ?: 0L
                        val isFav = ((allPrefsSnapshot["fav_$id"] as? Boolean) == true) || (id in favIdsSnapshot)
                        val customCover = allPrefsSnapshot["custom_cover_$id"] as? String

                        val customTitle = (allPrefsSnapshot["custom_title_$id"] as? String) ?: cleanTitle
                        val customArtist = (allPrefsSnapshot["custom_artist_$id"] as? String) ?: artist
                        val customAlbum = (allPrefsSnapshot["custom_album_$id"] as? String) ?: album

                        val defaultTimestampMillis = if (dateAddedSecs > 0L) dateAddedSecs * 1000L else System.currentTimeMillis()
                        val customDate = (allPrefsSnapshot["custom_date_$id"] as? String) ?: defaultTimestampMillis.toString()

                        val ext = if (dotIndex > 0 && dotIndex < rawName.length - 1) {
                            rawName.substring(dotIndex + 1).uppercase(Locale.getDefault())
                        } else {
                            "MP3"
                        }

                        val format = when (ext) {
                            "FLAC" -> "FLAC"
                            "WAV" -> "WAV"
                            "M4A", "ALAC" -> "ALAC"
                            "DSF", "DFF" -> "DSD"
                            else -> "MP3"
                        }
                        val sampleRate = if (format in listOf("FLAC", "WAV", "DSD")) 96000 else 44100
                        val bitDepth = if (format in listOf("FLAC", "WAV", "DSD")) 24 else 16

                        songList.add(
                            Song(
                                id = id,
                                title = customTitle,
                                artist = customArtist,
                                album = customAlbum,
                                albumId = albumId,
                                duration = durationMs,
                                size = fileSizeBytes,
                                uri = uri,
                                path = fullPath,
                                folderName = parentFolder,
                                releaseDate = customDate,
                                playCount = playCount,
                                lastPlayed = lastPlayed,
                                isFavorite = isFav,
                                customCoverPath = customCover,
                                audioFormat = format,
                                sampleRateHz = sampleRate,
                                bitDepth = bitDepth,
                                replayGainTrackDb = 0.0f,
                                replayGainAlbumDb = 0.0f
                            )
                        )
                    }
                }

                val visibleSongs = songList.filter {
                    it.folderName !in hiddenFoldersSet &&
                        it.id !in hiddenAudioSet &&
                        (minMs <= 0L || it.duration >= minMs)
                }

                val updatedPlaylists = playlistsSnapshot.map { pl ->
                    if (pl.isFolderPinned && !pl.folderName.isNullOrBlank()) {
                        val currentFolderSongIds = visibleSongs
                            .filter { it.folderName.equals(pl.folderName, ignoreCase = true) }
                            .map { it.id }
                            .toImmutableList()
                        pl.copy(songIds = currentFolderSongIds)
                    } else {
                        pl
                    }
                }

                withContext(Dispatchers.Main.immediate) {
                    if (isReleased) return@withContext
                    if (forceRefresh) {
                        favoriteSongIdsMap.clear()
                    }
                    for (s in songList) {
                        if (s.isFavorite) favoriteSongIdsMap[s.id] = true
                    }
                    val listHasChanged = forceRefresh ||
                        allSongs.size != visibleSongs.size ||
                        allSongs.size == 250 ||
                        (allSongs.isNotEmpty() && visibleSongs.isNotEmpty() && allSongs.first().id != visibleSongs.first().id)

                    rawStorageSongs.clear()
                    rawStorageSongs.addAll(songList)
                    if (listHasChanged || allSongs.isEmpty() || visibleSongs.size > allSongs.size) {
                        allSongs.clear()
                        allSongs.addAll(visibleSongs)
                        rebuildSongIndex(visibleSongs)
                        if (forceRefresh) {
                            // Also refresh active track & queue entries with restored playCount/favorites/metadata
                            currentSong?.id?.let { cid ->
                                songByIdMap[cid]?.let { currentSong = it }
                            }
                            if (playbackQueue.isNotEmpty()) {
                                for (i in playbackQueue.indices) {
                                    songByIdMap[playbackQueue[i].id]?.let { playbackQueue[i] = it }
                                }
                                queueVersion++
                            }
                        }
                        libraryVersion++
                    } else if (songByIdMap.size != allSongs.size) {
                        rebuildSongIndex(allSongs)
                    }
                    totalSongsCount = visibleSongs.size
                    refreshHistory()
                    customPlaylists.clear()
                    customPlaylists.addAll(updatedPlaylists)
                    isInitialLoading = false
                }

                savePlaylists()
                persistSongsCache(visibleSongs)
                prefs.edit().putInt("total_library_song_count", visibleSongs.size).apply()

                ArtistDataManager.init(context)
                val parsed = withContext(Dispatchers.Default) {
                    ArtistParsingEngine.parseAndGroupArtists(visibleSongs)
                }
                withContext(Dispatchers.Main.immediate) {
                    if (!isReleased) {
                        parsedArtistsList.clear()
                        parsedArtistsList.addAll(parsed)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
            } finally {
                withContext(Dispatchers.Main.immediate) {
                    isScanningStorage = false
                    if (!isReleased && hasPendingScanRequest) {
                        val shouldForce = pendingForceScanRefresh
                        hasPendingScanRequest = false
                        pendingForceScanRefresh = false
                        scanStorage(forceRefresh = shouldForce)
                    }
                }
            }
        }
    }

    fun getSortedSongs(): List<Song> {
        return when (currentSortOrder) {
            SongSortOrder.A_TO_Z -> allSongs.sortedBy { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.Z_TO_A -> allSongs.sortedByDescending { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.NEWEST -> allSongs.sortedByDescending { it.id }
            SongSortOrder.OLDEST -> allSongs.sortedBy { it.id }
            SongSortOrder.ARTIST -> allSongs.sortedBy { it.artist.lowercase(Locale.getDefault()) }
            SongSortOrder.DURATION -> allSongs.sortedByDescending { it.duration }
            SongSortOrder.FILE_SIZE -> allSongs.sortedByDescending { it.size }
            SongSortOrder.MOST_PLAYED -> allSongs.sortedWith(
                compareByDescending<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) }
            )
        }
    }

    fun getSortedFolders(): List<String> {
        val grouped = allSongs.groupBy { it.folderName }
        return when (currentFolderSortOrder) {
            FolderSortOrder.A_TO_Z -> grouped.keys.sortedBy { it.lowercase(Locale.getDefault()) }
            FolderSortOrder.Z_TO_A -> grouped.keys.sortedByDescending { it.lowercase(Locale.getDefault()) }
            FolderSortOrder.LATEST -> grouped.keys.sortedByDescending { folder -> grouped[folder]?.maxOfOrNull { it.id } ?: 0L }
            FolderSortOrder.OLDEST -> grouped.keys.sortedBy { folder -> grouped[folder]?.minOfOrNull { it.id } ?: 0L }
            FolderSortOrder.MOST_PLAYED -> grouped.keys.sortedByDescending { folder -> grouped[folder]?.sumOf { it.playCount } ?: 0 }
            FolderSortOrder.LARGEST_SIZE -> grouped.keys.sortedByDescending { folder -> grouped[folder]?.sumOf { it.size } ?: 0L }
            FolderSortOrder.MOST_SONGS -> grouped.keys.sortedByDescending { folder -> grouped[folder]?.size ?: 0 }
        }
    }

    private fun buildMediaItem(s: Song): MediaItem {
        return MediaItem.Builder()
            .setUri(s.uri)
            .setMediaId(s.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(s.title)
                    .setArtist(s.artist)
                    .setAlbumTitle(s.album)
                    .build()
            )
            .build()
    }

    private var saveQueueStateJob: Job? = null
    private var playSongPrepareJob: Job? = null

    private fun saveLastQueueState(section: String, activeQueue: List<Song>) {
        val activeSnapshot = activeQueue.take(500).toList()
        val origSnapshot = (if (originalSequentialQueue.isNotEmpty()) originalSequentialQueue else activeQueue).take(500).toList()
        saveQueueStateJob?.cancel()
        saveQueueStateJob = managerScope.launch(Dispatchers.IO) {
            val activeIdsSnapshot = activeSnapshot.joinToString(",") { it.id.toString() }
            val origIdsSnapshot = origSnapshot.joinToString(",") { it.id.toString() }
            prefs.edit()
                .putString("last_queue_section", section)
                .putString("last_queue_song_ids", activeIdsSnapshot)
                .putString("last_original_queue_song_ids", origIdsSnapshot)
                .apply()
        }
    }

    fun playShuffled(queue: List<Song>, section: String) {
        if (queue.isEmpty() || isReleased) return
        originalSequentialQueue = queue.toList()
        val eligible = filterShuffleCandidates(queue)
        val shuffledQueue = eligible.shuffled()
        setShuffleEnabled(true, fromTopButton = true)
        playSong(
            song = shuffledQueue.first(),
            queue = shuffledQueue,
            section = section,
            preserveShuffleState = true,
            isAlreadyShuffled = true
        )
    }

    fun playSong(
        song: Song,
        queue: List<Song>,
        section: String,
        initialPositionMs: Long = 0L,
        preserveShuffleState: Boolean = false,
        isAlreadyShuffled: Boolean = false,
        autoPlay: Boolean = true,
        recordPlay: Boolean = true
    ) {
        if (isReleased) return
        if (!preserveShuffleState && isShuffleFromTopButton) {
            setShuffleEnabled(false, fromTopButton = false)
        }

        val liveSong = (songByIdMap[song.id] ?: song)
            .copy(isFavorite = isSongFavorite(song.id))

        if (!isAlreadyShuffled) {
            originalSequentialQueue = queue.toList()
        }

        val effectiveQueue = if (isShuffleOn && !isAlreadyShuffled && queue.size > 1) {
            val eligibleRest = filterShuffleCandidates(queue, keepSong = liveSong).filter { it.id != liveSong.id }
            listOf(liveSong) + eligibleRest.shuffled()
        } else {
            queue
        }

        val targetIndex = effectiveQueue.indexOfFirst { it.id == liveSong.id }.coerceAtLeast(0)

        val isSameQueue = currentSectionName == section &&
            playbackQueue.size == effectiveQueue.size &&
            player.mediaItemCount == effectiveQueue.size &&
            playbackQueue.indices.all { i -> playbackQueue[i].id == effectiveQueue[i].id }

        // Multi-Queue Lock Protection + Last-6 Archive BEFORE mutating currentSong/currentPosition/playbackQueue
        if (!isSameQueue) {
            MelovishMultiQueueManager.onBeforeQueueReplaced(context, this, effectiveQueue, section)
        }

        cancelActiveCrossfadeAndRestoreVolume()
        if (currentSong?.id != liveSong.id) {
            clearAbLoop()
        }
        consecutivePlaybackErrors = 0
        currentSong = liveSong
        currentPosition = initialPositionMs
        duration = liveSong.duration
        isPlaying = autoPlay
        shouldResumeAfterInterruption = false
        callEndMonitorJob?.cancel()
        player.shuffleModeEnabled = false

        if (autoPlay) {
            requestAppAudioFocus()
        } else {
            stopPositionTracker()
        }

        currentSectionName = section
        saveLastQueueState(section, effectiveQueue)
        saveSongPosition(liveSong.id, initialPositionMs, immediate = true)
        if (isWaveformSeekbarEnabled) {
            WaveformCacheEngine.prefetchQueue(context, effectiveQueue, targetIndex)
        }

        if (isSameQueue && targetIndex in 0 until player.mediaItemCount) {
            playSongPrepareJob?.cancel()
            isPreparingQueue = false
            suppressNextTransitionForSongId = liveSong.id
            MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
            player.seekTo(targetIndex, initialPositionMs)
            if (autoPlay) {
                if (!player.isPlaying) player.play()
                startPositionTracker()
            } else {
                if (player.isPlaying) player.pause()
            }
            if (recordPlay) recordSongPlayed(liveSong)
            applyVolumeNormalization()
            updateNotification()
            return
        }

        playbackQueue.clear()
        playbackQueue.addAll(effectiveQueue)
        queueVersion++
        MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)

        playSongPrepareJob?.cancel()
        isPreparingQueue = true
        playSongPrepareJob = managerScope.launch(Dispatchers.Default) {
            val mediaItems = effectiveQueue.map { buildMediaItem(it) }

            withContext(Dispatchers.Main.immediate) {
                if (isReleased) return@withContext
                suppressNextTransitionForSongId = liveSong.id
                player.setMediaItems(mediaItems, targetIndex, initialPositionMs)
                player.prepare()
                isPreparingQueue = false

                if (AudioEffectsManager.isLofiEnabled.value) {
                    val spd = AudioEffectsManager.lofiSpeed.floatValue
                    val pit = AudioEffectsManager.lofiPitch.floatValue
                    playbackSpeed = spd
                    player.playbackParameters = PlaybackParameters(spd, pit)
                } else if (isPersistPlaybackSpeed) {
                    player.playbackParameters = PlaybackParameters(playbackSpeed, 1.0f)
                } else {
                    playbackSpeed = 1.0f
                    player.playbackParameters = PlaybackParameters(1.0f, 1.0f)
                }

                if (autoPlay) {
                    if (isFadeOnStart && !isCrossfadeEnabled) {
                        triggerFadeIn(1000L)
                    } else {
                        player.volume = targetPlaybackVolume()
                    }
                    player.play()
                    startPositionTracker()
                } else {
                    player.pause()
                    player.volume = targetPlaybackVolume()
                }
                if (recordPlay) recordSongPlayed(liveSong)
                applyVolumeNormalization()
                updateNotification()
            }
        }
    }

    // Seamless in-place reorder of ExoPlayer around the currently playing item
    private fun syncPlayerQueueSeamlessly(newQueue: List<Song>) {
        val activeSong = currentSong ?: return
        val newCurIdx = newQueue.indexOfFirst { it.id == activeSong.id }
        if (newCurIdx == -1) return

        val oldCurIdx = player.currentMediaItemIndex
        val wasPlaying = player.isPlaying

        try {
            if (oldCurIdx in 0 until player.mediaItemCount) {
                if (oldCurIdx + 1 < player.mediaItemCount) {
                    player.removeMediaItems(oldCurIdx + 1, player.mediaItemCount)
                }
                if (oldCurIdx > 0) {
                    player.removeMediaItems(0, oldCurIdx)
                }
                val beforeItems = newQueue.subList(0, newCurIdx).map { buildMediaItem(it) }
                val afterItems = newQueue.subList(newCurIdx + 1, newQueue.size).map { buildMediaItem(it) }
                if (beforeItems.isNotEmpty()) {
                    player.addMediaItems(0, beforeItems)
                }
                if (afterItems.isNotEmpty()) {
                    player.addMediaItems(afterItems)
                }
            }
            if (wasPlaying && !player.isPlaying) {
                player.play()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
        }

        playbackQueue.clear()
        playbackQueue.addAll(newQueue)
        queueVersion++
        saveLastQueueState(currentSectionName, newQueue)
        MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
        MelovishWidgetStore.syncFromManager(context, this)
    }

    // Queue Item Moving: preserves uninterrupted playback and current track selection
    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex in playbackQueue.indices && toIndex in playbackQueue.indices && fromIndex != toIndex) {
            val currentActiveSong = currentSong
            val isPlayingOriginal = player.isPlaying

            val moved = playbackQueue.removeAt(fromIndex)
            playbackQueue.add(toIndex, moved)
            queueVersion++

            try {
                player.moveMediaItem(fromIndex, toIndex)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }

            if (currentActiveSong != null) {
                currentSong = currentActiveSong
                if (isPlayingOriginal && !player.isPlaying) {
                    player.play()
                }
            }
            saveLastQueueState(currentSectionName, playbackQueue)
            MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
            MelovishWidgetStore.syncFromManager(context, this)
        }
    }

    // Queue Utilities: Swipe-to-Remove, Undo Insert, Clear Upcoming, Deduplicate & Shuffle Upcoming
    fun removeQueueItem(index: Int): Song? {
        if (index !in playbackQueue.indices) return null
        val removed = playbackQueue[index]
        if (removed.id == currentSong?.id) return null
        try {
            if (index < player.mediaItemCount) {
                player.removeMediaItem(index)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        playbackQueue.removeAt(index)
        queueVersion++
        saveLastQueueState(currentSectionName, playbackQueue)
        MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
        MelovishWidgetStore.syncFromManager(context, this)
        return removed
    }

    fun insertQueueItem(index: Int, song: Song) {
        val safeIndex = index.coerceIn(0, playbackQueue.size)
        playbackQueue.add(safeIndex, song)
        queueVersion++
        try {
            player.addMediaItem(safeIndex.coerceIn(0, player.mediaItemCount), buildMediaItem(song))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        saveLastQueueState(currentSectionName, playbackQueue)
        MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
        MelovishWidgetStore.syncFromManager(context, this)
    }

    fun clearUpcomingQueue(): Int {
        val curIdx = playbackQueue.indexOfFirst { it.id == currentSong?.id }
        if (curIdx == -1 || curIdx >= playbackQueue.lastIndex) return 0
        val removeStart = curIdx + 1
        val removedCount = playbackQueue.size - removeStart
        try {
            if (removeStart < player.mediaItemCount) {
                player.removeMediaItems(removeStart, player.mediaItemCount)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        while (playbackQueue.size > removeStart) {
            playbackQueue.removeAt(playbackQueue.lastIndex)
        }
        queueVersion++
        saveLastQueueState(currentSectionName, playbackQueue)
        MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
        MelovishWidgetStore.syncFromManager(context, this)
        return removedCount
    }

    fun removeDuplicateQueueItems(): Int {
        if (playbackQueue.size <= 1) return 0
        val curIdx = playbackQueue.indexOfFirst { it.id == currentSong?.id }
        val seenIds = HashSet<Long>()
        if (curIdx in playbackQueue.indices) {
            seenIds.add(playbackQueue[curIdx].id)
        }
        val indicesToRemove = mutableListOf<Int>()
        for (i in playbackQueue.indices) {
            if (i == curIdx) continue
            val id = playbackQueue[i].id
            if (!seenIds.add(id)) {
                indicesToRemove.add(i)
            }
        }
        for (idx in indicesToRemove.asReversed()) {
            try {
                if (idx < player.mediaItemCount) {
                    player.removeMediaItem(idx)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
            if (idx in playbackQueue.indices) {
                playbackQueue.removeAt(idx)
            }
        }
        if (indicesToRemove.isNotEmpty()) {
            queueVersion++
            saveLastQueueState(currentSectionName, playbackQueue)
            MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
            MelovishWidgetStore.syncFromManager(context, this)
        }
        return indicesToRemove.size
    }

    fun shuffleUpcomingQueue(): Int {
        val curIdx = playbackQueue.indexOfFirst { it.id == currentSong?.id }
        val startIdx = if (curIdx == -1) 0 else curIdx + 1
        if (startIdx >= playbackQueue.lastIndex) return 0
        val upcoming = playbackQueue.subList(startIdx, playbackQueue.size).toList().shuffled()
        try {
            if (startIdx < player.mediaItemCount) {
                player.removeMediaItems(startIdx, player.mediaItemCount)
            }
            player.addMediaItems(upcoming.map { buildMediaItem(it) })
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        while (playbackQueue.size > startIdx) {
            playbackQueue.removeAt(playbackQueue.lastIndex)
        }
        playbackQueue.addAll(upcoming)
        queueVersion++
        saveLastQueueState(currentSectionName, playbackQueue)
        MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
        MelovishWidgetStore.syncFromManager(context, this)
        return upcoming.size
    }

    fun playNextInQueue(song: Song) {
        playSongsNextInQueue(listOf(song))
    }

    fun playSongsNextInQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        if (playbackQueue.isEmpty()) {
            playSong(songs.first(), songs, currentSectionName)
            Toast.makeText(context, "Playing ${songs.size} track(s)", Toast.LENGTH_SHORT).show()
            return
        }
        val currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)
        val targetIndex = (currentIndex + 1).coerceAtMost(playbackQueue.size)
        val mediaItems = songs.map { buildMediaItem(it) }
        playbackQueue.addAll(targetIndex, songs)
        queueVersion++
        try {
            player.addMediaItems(targetIndex, mediaItems)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        saveLastQueueState(currentSectionName, playbackQueue)
        MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
        MelovishWidgetStore.syncFromManager(context, this)
        val msg = if (songs.size == 1) "Will play next: ${songs.first().title}" else "${songs.size} tracks queued to play next"
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun addSongsToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        if (playbackQueue.isEmpty()) {
            playSong(songs.first(), songs, currentSectionName)
            Toast.makeText(context, "Playing ${songs.size} track(s)", Toast.LENGTH_SHORT).show()
            return
        }
        val mediaItems = songs.map { buildMediaItem(it) }
        playbackQueue.addAll(songs)
        queueVersion++
        try {
            player.addMediaItems(mediaItems)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        saveLastQueueState(currentSectionName, playbackQueue)
        MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
        MelovishWidgetStore.syncFromManager(context, this)
        val msg = if (songs.size == 1) "Added to queue: ${songs.first().title}" else "Added ${songs.size} tracks to queue"
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun setAsRingtone(song: Song) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.System.canWrite(context)) {
                Toast.makeText(context, "Please allow permission to write system settings", Toast.LENGTH_LONG).show()
                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:" + context.packageName)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                return
            }
        }
        managerScope.launch(Dispatchers.IO) {
            val ok = try {
                RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, song.uri)
                true
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                false
            }
            withContext(Dispatchers.Main.immediate) {
                Toast.makeText(
                    context,
                    if (ok) "Set as default ringtone!" else "Could not set ringtone",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun togglePlayPause() {
        if (isReleased) return
        outputSwitchJob?.cancel()
        isSwitchingAudioOutput = false
        if (player.isPlaying) {
            shouldResumeAfterInterruption = false
            callEndMonitorJob?.cancel()
            currentSong?.let { saveSongPosition(it.id, player.currentPosition, immediate = true) }
            player.pause()
            isPlaying = false
            stopPositionTracker()
        } else {
            shouldResumeAfterInterruption = false
            callEndMonitorJob?.cancel()
            requestAppAudioFocus()
            if (isFadeOnStart && player.currentPosition <= 1200L) triggerFadeIn(1000L)
            player.play()
            isPlaying = true
            startPositionTracker()
        }
        updateNotification()
    }

    fun playNext() {
        if (isReleased) return
        shouldResumeAfterInterruption = false
        callEndMonitorJob?.cancel()
        cancelActiveCrossfadeAndRestoreVolume()
        clearAbLoop()
        if (player.hasNextMediaItem()) {
            val nextIdx = player.nextMediaItemIndex
            if (nextIdx in playbackQueue.indices) {
                val nextSong = playbackQueue[nextIdx]
                currentSong = nextSong.copy(isFavorite = isSongFavorite(nextSong.id))
                currentPosition = 0L
                duration = nextSong.duration
            }
            player.seekToNextMediaItem()
        } else if (repeatModeState == Player.REPEAT_MODE_ALL && playbackQueue.isNotEmpty()) {
            val firstSong = playbackQueue.first()
            currentSong = firstSong.copy(isFavorite = isSongFavorite(firstSong.id))
            currentPosition = 0L
            duration = firstSong.duration
            player.seekTo(0, 0L)
        }
        if (isWaveformSeekbarEnabled) {
            val activeIdx = playbackQueue.indexOfFirst { it.id == currentSong?.id }
            if (activeIdx != -1) {
                WaveformCacheEngine.prefetchQueue(context, playbackQueue.toList(), activeIdx)
            }
        }
        updateNotification()
    }

    fun playPrevious() {
        if (isReleased) return
        shouldResumeAfterInterruption = false
        callEndMonitorJob?.cancel()
        cancelActiveCrossfadeAndRestoreVolume()
        if (player.currentPosition > 3000L || !player.hasPreviousMediaItem()) {
            currentPosition = 0L
            player.seekTo(0L)
        } else {
            clearAbLoop()
            val prevIdx = player.previousMediaItemIndex
            if (prevIdx in playbackQueue.indices) {
                val prevSong = playbackQueue[prevIdx]
                currentSong = prevSong.copy(isFavorite = isSongFavorite(prevSong.id))
                currentPosition = 0L
                duration = prevSong.duration
            }
            player.seekToPreviousMediaItem()
        }
        if (isWaveformSeekbarEnabled) {
            val activeIdx = playbackQueue.indexOfFirst { it.id == currentSong?.id }
            if (activeIdx != -1) {
                WaveformCacheEngine.prefetchQueue(context, playbackQueue.toList(), activeIdx)
            }
        }
        updateNotification()
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        cancelActiveCrossfadeAndRestoreVolume()
        val maxDur = maxOf(
            duration,
            currentSong?.duration ?: 0L,
            player.duration.coerceAtLeast(0L)
        )
        currentPosition = if (maxDur > 0L) positionMs.coerceIn(0L, maxDur) else positionMs.coerceAtLeast(0L)
        player.seekTo(currentPosition)
        currentSong?.let { saveSongPosition(it.id, currentPosition) }
        MelovishWidgetStore.syncFromManager(context, this)
    }

    fun toggleRepeat() {
        repeatModeState = when (repeatModeState) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
        player.repeatMode = repeatModeState
        val modeToSave = repeatModeState
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putInt("saved_repeat_mode", modeToSave).apply()
        }
        MelovishWidgetStore.syncFromManager(context, this)
    }

    fun toggleShuffle() {
        val newShuffle = !isShuffleOn
        isShuffleOn = newShuffle
        isShuffleFromTopButton = false
        player.shuffleModeEnabled = false

        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putBoolean("saved_shuffle_on", newShuffle)
                .putBoolean("saved_shuffle_from_top_button", false)
                .apply()
        }

        val activeSong = currentSong
        if (activeSong != null && playbackQueue.size > 1) {
            if (newShuffle) {
                if (originalSequentialQueue.isEmpty()) {
                    originalSequentialQueue = playbackQueue.toList()
                }
                val eligible = filterShuffleCandidates(originalSequentialQueue, keepSong = activeSong)
                val rest = eligible.filter { it.id != activeSong.id }.shuffled()
                val newQueue = listOf(activeSong) + rest
                syncPlayerQueueSeamlessly(newQueue)
            } else {
                val restored = if (originalSequentialQueue.isNotEmpty() && originalSequentialQueue.any { it.id == activeSong.id }) {
                    originalSequentialQueue
                } else {
                    playbackQueue.sortedBy { it.title.lowercase(Locale.getDefault()) }
                }
                syncPlayerQueueSeamlessly(restored)
            }
        } else {
            MelovishWidgetStore.syncFromManager(context, this)
        }
    }

    fun setShuffleEnabled(enabled: Boolean, fromTopButton: Boolean = false) {
        isShuffleOn = enabled
        isShuffleFromTopButton = if (enabled) fromTopButton else false
        player.shuffleModeEnabled = false
        val fromTopSnapshot = isShuffleFromTopButton
        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putBoolean("saved_shuffle_on", enabled)
                .putBoolean("saved_shuffle_from_top_button", fromTopSnapshot)
                .apply()
        }
        MelovishWidgetStore.syncFromManager(context, this)
    }

    private fun syncFavoriteStateInMemory(songId: Long, isFav: Boolean) {
        if (isFav) {
            favoriteSongIdsMap[songId] = true
        } else {
            favoriteSongIdsMap.remove(songId)
        }

        for (i in allSongs.indices) {
            if (allSongs[i].id == songId && allSongs[i].isFavorite != isFav) {
                val updated = allSongs[i].copy(isFavorite = isFav)
                allSongs[i] = updated
                songByIdMap[songId] = updated
            }
        }
        for (i in rawStorageSongs.indices) {
            if (rawStorageSongs[i].id == songId && rawStorageSongs[i].isFavorite != isFav) {
                rawStorageSongs[i] = rawStorageSongs[i].copy(isFavorite = isFav)
            }
        }
        var queueChanged = false
        for (i in playbackQueue.indices) {
            if (playbackQueue[i].id == songId && playbackQueue[i].isFavorite != isFav) {
                playbackQueue[i] = playbackQueue[i].copy(isFavorite = isFav)
                queueChanged = true
            }
        }
        if (originalSequentialQueue.any { it.id == songId && it.isFavorite != isFav }) {
            originalSequentialQueue = originalSequentialQueue.map { s ->
                if (s.id == songId) s.copy(isFavorite = isFav) else s
            }
        }
        var historyChanged = false
        for (i in historySongs.indices) {
            if (historySongs[i].id == songId && historySongs[i].isFavorite != isFav) {
                historySongs[i] = historySongs[i].copy(isFavorite = isFav)
                historyChanged = true
            }
        }
        if (currentSong?.id == songId && currentSong?.isFavorite != isFav) {
            currentSong = currentSong?.copy(isFavorite = isFav)
        }

        libraryVersion++
        if (queueChanged) queueVersion++
        if (historyChanged) historyVersion++

        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("fav_$songId", isFav).apply()
        }
    }

    fun toggleFavorite(song: Song) {
        val updatedFav = !isSongFavorite(song.id)
        syncFavoriteStateInMemory(song.id, updatedFav)

        val favIndex = customPlaylists.indexOfFirst { it.name == "Favorites" }
        if (favIndex == -1) {
            val newFav = Playlist(
                id = "fav_01",
                name = "Favorites",
                songIds = if (updatedFav) listOf(song.id).toImmutableList() else emptyList<Long>().toImmutableList()
            )
            customPlaylists.add(newFav)
        } else {
            val existing = customPlaylists[favIndex]
            val mutableIds = existing.songIds.toMutableList()
            if (updatedFav) {
                if (song.id !in mutableIds) mutableIds.add(song.id)
            } else {
                mutableIds.remove(song.id)
            }
            customPlaylists[favIndex] = existing.copy(songIds = mutableIds.toImmutableList())
        }
        savePlaylists()
        MelovishWidgetStore.syncFromManager(context, this)
    }

    fun setMagneticSpeed(targetSpeed: Float): Float {
        val anchors = floatArrayOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f)
        val snapThreshold = 0.02f
        var finalSpeed = targetSpeed

        for (anchor in anchors) {
            if (abs(targetSpeed - anchor) <= snapThreshold) {
                finalSpeed = anchor
                break
            }
        }
        playbackSpeed = finalSpeed
        player.playbackParameters = PlaybackParameters(finalSpeed)
        playbackSpeedSaveJob?.cancel()
        playbackSpeedSaveJob = managerScope.launch(Dispatchers.IO) {
            delay(180L)
            prefs.edit().putFloat("saved_playback_speed", finalSpeed).apply()
        }
        return finalSpeed
    }

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            sleepTimerRemainingSeconds = 0
            unregisterShakeSensor()
            player.volume = targetPlaybackVolume()
            return
        }
        sleepTimerRemainingSeconds = minutes * 60
        startSleepTimerCountdown()
    }

    fun endSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerRemainingSeconds = 0
        unregisterShakeSensor()
        player.volume = targetPlaybackVolume()
        Toast.makeText(context, "Sleep timer turned off", Toast.LENGTH_SHORT).show()
    }

    fun setSleepTimerToEndOfTrack() {
        val remainingMs = (duration - currentPosition).coerceAtLeast(0L)
        val remainingSecs = (remainingMs / 1000).toInt().coerceAtLeast(1)
        sleepTimerJob?.cancel()
        sleepTimerRemainingSeconds = remainingSecs
        startSleepTimerCountdown()
    }

    private fun startSleepTimerCountdown() {
        if (isShakeToExtendEnabled) registerShakeSensor()
        sleepTimerJob = managerScope.launch {
            try {
                while (isActive && sleepTimerRemainingSeconds > 0) {
                    delay(1000L)
                    sleepTimerRemainingSeconds--
                    if (sleepTimerRemainingSeconds in 1..10) {
                        val fadeFraction = (sleepTimerRemainingSeconds / 10f).coerceIn(0.05f, 1.0f)
                        player.volume = targetPlaybackVolume() * fadeFraction
                    }
                }
                player.pause()
                isPlaying = false
                stopPositionTracker()
                player.volume = targetPlaybackVolume()
                updateNotification()
            } finally {
                unregisterShakeSensor()
            }
        }
    }

    // =========================================================================
    // LYRICS LOADING & SAVING (.lrc + Embedded ID3 + Custom Prefs)
    // =========================================================================

    suspend fun loadLyricsForSong(song: Song): String? = withContext(Dispatchers.IO) {
        val customSaved = prefs.getString("custom_lyrics_${song.id}", null)
        if (!customSaved.isNullOrBlank()) return@withContext customSaved

        try {
            if (song.path.isNotBlank()) {
                val audioFile = File(song.path)
                val baseName = audioFile.nameWithoutExtension
                val lrcFile = File(audioFile.parentFile, "$baseName.lrc")
                if (lrcFile.exists() && lrcFile.canRead()) {
                    val text = lrcFile.readText(Charsets.UTF_8).trim()
                    if (text.isNotBlank()) return@withContext text
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }

        try {
            if (song.path.isNotBlank()) {
                val audioFile = File(song.path)
                if (audioFile.exists() && audioFile.canRead()) {
                    val parsed = AudioFileIO.read(audioFile)
                    val embedded = parsed.tag?.getFirst(FieldKey.LYRICS)?.trim()
                    if (!embedded.isNullOrBlank()) return@withContext embedded
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }

        null
    }

    fun saveCustomLyrics(songId: Long, lyrics: String) {
        managerScope.launch(Dispatchers.IO) {
            if (lyrics.isBlank()) {
                prefs.edit().remove("custom_lyrics_$songId").apply()
            } else {
                prefs.edit().putString("custom_lyrics_$songId", lyrics).apply()
            }
        }
    }

    fun saveSongPosition(songId: Long, positionMs: Long, immediate: Boolean = false) {
        savePositionJob?.cancel()
        savePositionJob = managerScope.launch(Dispatchers.IO) {
            if (!immediate) delay(250L)
            prefs.edit()
                .putLong("last_pos_$songId", positionMs)
                .putLong("last_active_song_id", songId)
                .apply()
        }
    }

    fun getSavedPosition(songId: Long): Long {
        return prefs.getLong("last_pos_$songId", 0L)
    }

    fun resumeLastPlayed(indexOffset: Int = 0) {
        if (isReleased) return
        val lastSavedId = prefs.getLong("last_active_song_id", -1L)

        val savedShuffle = prefs.getBoolean("saved_shuffle_on", false)
        val savedFromTop = prefs.getBoolean("saved_shuffle_from_top_button", false)
        val savedRepeat = prefs.getInt("saved_repeat_mode", Player.REPEAT_MODE_ALL)

        val savedIdsStr = prefs.getString("last_queue_song_ids", null)
        val restoredActiveQueue = if (!savedIdsStr.isNullOrBlank()) {
            savedIdsStr.split(",").mapNotNull { it.toLongOrNull()?.let { id -> songByIdMap[id] } }
        } else {
            emptyList()
        }

        val savedOrigIdsStr = prefs.getString("last_original_queue_song_ids", null)
        val restoredOriginalQueue = if (!savedOrigIdsStr.isNullOrBlank()) {
            savedOrigIdsStr.split(",").mapNotNull { it.toLongOrNull()?.let { id -> songByIdMap[id] } }
        } else {
            emptyList()
        }

        val baseSequentialQueue = if (restoredOriginalQueue.isNotEmpty()) {
            restoredOriginalQueue
        } else {
            getSortedSongs()
        }
        originalSequentialQueue = baseSequentialQueue

        val activeQueue = if (savedShuffle) {
            if (restoredActiveQueue.isNotEmpty()) restoredActiveQueue else filterShuffleCandidates(baseSequentialQueue).shuffled()
        } else {
            if (restoredOriginalQueue.isNotEmpty()) restoredOriginalQueue
            else if (restoredActiveQueue.isNotEmpty()) restoredActiveQueue
            else baseSequentialQueue
        }

        val baseCandidate = activeQueue.find { it.id == lastSavedId }
            ?: songByIdMap[lastSavedId]
            ?: historySongs.firstOrNull()
            ?: allSongs.firstOrNull()
            ?: return

        val candidate = if (indexOffset != 0 && activeQueue.size > 1) {
            val baseIdx = activeQueue.indexOfFirst { it.id == baseCandidate.id }.coerceAtLeast(0)
            val targetIdx = ((baseIdx + indexOffset) % activeQueue.size + activeQueue.size) % activeQueue.size
            activeQueue[targetIdx]
        } else {
            baseCandidate
        }

        val restoredSection = prefs.getString("last_queue_section", "All Songs") ?: "All Songs"
        val startPosition = if (indexOffset == 0 && isResumeFirstOnly) {
            getSavedPosition(candidate.id)
        } else {
            0L
        }

        isShuffleOn = savedShuffle
        isShuffleFromTopButton = savedFromTop
        repeatModeState = savedRepeat
        player.shuffleModeEnabled = false
        player.repeatMode = savedRepeat

        playSong(
            song = candidate,
            queue = activeQueue,
            section = restoredSection,
            initialPositionMs = startPosition,
            preserveShuffleState = true,
            isAlreadyShuffled = true
        )
    }

    fun createPlaylist(name: String): Playlist {
        val newPl = Playlist(
            id = System.currentTimeMillis().toString(),
            name = name,
            songIds = emptyList<Long>().toImmutableList()
        )
        customPlaylists.add(newPl)
        savePlaylists()
        return newPl
    }

    fun createPlaylistAndAddSong(name: String, songId: Long): Playlist {
        val newPl = Playlist(
            id = System.currentTimeMillis().toString(),
            name = name,
            songIds = listOf(songId).toImmutableList()
        )
        customPlaylists.add(newPl)
        if (name == "Favorites") {
            syncFavoriteStateInMemory(songId, true)
        }
        savePlaylists()
        return newPl
    }

    fun createPlaylistAndAddSongs(name: String, songIds: List<Long>): Playlist {
        val uniqueIds = songIds.distinct()
        val newPl = Playlist(
            id = System.currentTimeMillis().toString(),
            name = name,
            songIds = uniqueIds.toImmutableList()
        )
        customPlaylists.add(newPl)
        if (name == "Favorites") {
            uniqueIds.forEach { syncFavoriteStateInMemory(it, true) }
        }
        savePlaylists()
        return newPl
    }

    fun pinFolderAsPlaylist(folderName: String) {
        if (customPlaylists.any { it.folderName == folderName }) return
        val songsInFolder = allSongs.filter { it.folderName == folderName }.map { it.id }.toImmutableList()
        val newPl = Playlist(
            id = "folder_${System.currentTimeMillis()}",
            name = folderName,
            songIds = songsInFolder,
            isFolderPinned = true,
            folderName = folderName,
            icon = "📁",
            iconColorHex = getFolderColor(folderName).toArgb().toLong()
        )
        customPlaylists.add(newPl)
        savePlaylists()
    }

    fun pinFoldersAsPlaylists(folderNames: List<String>): Int {
        if (folderNames.isEmpty()) return 0
        val existingFolders = customPlaylists.mapNotNull { it.folderName?.lowercase(Locale.getDefault()) }.toHashSet()
        var addedCount = 0
        val baseTime = System.currentTimeMillis()
        folderNames.forEachIndexed { idx, folderName ->
            if (existingFolders.add(folderName.lowercase(Locale.getDefault()))) {
                val songsInFolder = allSongs.filter { it.folderName == folderName }.map { it.id }.toImmutableList()
                customPlaylists.add(
                    Playlist(
                        id = "folder_${baseTime}_$idx",
                        name = folderName,
                        songIds = songsInFolder,
                        isFolderPinned = true,
                        folderName = folderName,
                        icon = "📁",
                        iconColorHex = getFolderColor(folderName).toArgb().toLong()
                    )
                )
                addedCount++
            }
        }
        if (addedCount > 0) savePlaylists()
        return addedCount
    }

    fun removePlaylist(playlist: Playlist) {
        if (playlist.name == "Favorites") {
            playlist.songIds.forEach { syncFavoriteStateInMemory(it, false) }
        }
        customPlaylists.removeAll { it.id == playlist.id }
        savePlaylists()
    }

    fun addSongToPlaylist(songId: Long, playlist: Playlist) {
        val index = customPlaylists.indexOfFirst { it.id == playlist.id }
        if (index != -1 && songId !in playlist.songIds) {
            val updated = playlist.copy(songIds = (playlist.songIds + songId).toImmutableList())
            customPlaylists[index] = updated
            if (playlist.name == "Favorites") {
                syncFavoriteStateInMemory(songId, true)
            }
            savePlaylists()
        }
    }

    fun addSongsToPlaylist(songIds: List<Long>, playlist: Playlist) {
        val index = customPlaylists.indexOfFirst { it.id == playlist.id }
        if (index != -1 && songIds.isNotEmpty()) {
            val existing = customPlaylists[index]
            val merged = (existing.songIds + songIds).distinct().toImmutableList()
            customPlaylists[index] = existing.copy(songIds = merged)
            if (playlist.name == "Favorites") {
                songIds.forEach { syncFavoriteStateInMemory(it, true) }
            }
            savePlaylists()
        }
    }

    fun removeSongFromPlaylist(songId: Long, playlist: Playlist) {
        val index = customPlaylists.indexOfFirst { it.id == playlist.id }
        if (index != -1 && songId in playlist.songIds) {
            val updated = playlist.copy(songIds = (playlist.songIds - songId).toImmutableList())
            customPlaylists[index] = updated
            if (playlist.name == "Favorites") {
                syncFavoriteStateInMemory(songId, false)
            }
            savePlaylists()
        }
    }

    fun shufflePlaylist(playlist: Playlist) {
        val songIdSet = playlist.songIds.toHashSet()
        val songs = allSongs.filter { it.id in songIdSet }
        if (songs.isNotEmpty()) {
            playShuffled(songs, playlist.name)
        }
    }

    fun updateFolderColorOnly(folderName: String, colorHex: Long) {
        folderColors[folderName] = colorHex
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putLong("folder_color_$folderName", colorHex).apply()
        }
    }

    fun updatePlaylistColorOnly(playlist: Playlist, colorHex: Long) {
        val index = customPlaylists.indexOfFirst { it.id == playlist.id }
        if (index != -1) {
            customPlaylists[index] = playlist.copy(iconColorHex = colorHex)
            savePlaylists()
        }
    }

    // Pure O(1) in-memory lookup (folderColors preloaded in loadPreferences -> zero SharedPreferences I/O on scroll)
    fun getFolderColor(folderName: String): Color {
        val defaultMustard = 0xFFF59E0B
        val hex = folderColors[folderName] ?: defaultMustard
        return Color(hex)
    }

    fun savePlaylists() {
        val playlistsSnapshot = customPlaylists.toList()
        managerScope.launch(Dispatchers.IO) {
            try {
                val arr = JSONArray()
                for (pl in playlistsSnapshot) {
                    val obj = JSONObject().apply {
                        put("id", pl.id)
                        put("name", pl.name)
                        put("isFolder", pl.isFolderPinned)
                        put("folderName", pl.folderName ?: "")
                        put("icon", pl.icon)
                        put("iconColorHex", pl.iconColorHex)
                        val idsArr = JSONArray()
                        pl.songIds.forEach { idsArr.put(it) }
                        put("songIds", idsArr)
                    }
                    arr.put(obj)
                }
                prefs.edit().putString("custom_playlists", arr.toString()).apply()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }

    fun reorderCustomPlaylists(newList: List<Playlist>) {
        customPlaylists.clear()
        customPlaylists.addAll(newList)
        savePlaylists()
    }

    // =========================================================================
    // PHASE 4: BULK RENAMER & 1-TAP UNDO STORAGE ENGINE
    // =========================================================================

    fun requestBatchRename(plans: List<BulkRenamePlan>, mode: BulkRenameMode) {
        if (plans.isEmpty() || isBulkRenaming) return
        pendingBatchRenamePlans = plans
        pendingBatchRenameMode = mode
        pendingUndoExecution = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val launcher = writeRequestLauncher
                if (launcher != null) {
                    val uris = plans.map { it.song.uri }
                    val pendingIntent = MediaStore.createWriteRequest(context.contentResolver, uris)
                    launcher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                    return
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
            }
        }
        executeBatchRenameInternal()
    }

    fun undoLastBulkRename() {
        if (lastUndoBatch.isEmpty() || isBulkRenaming) return
        pendingUndoExecution = true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val launcher = writeRequestLauncher
                if (launcher != null) {
                    val uris = lastUndoBatch.map { Uri.parse(it.uriString) }
                    val pendingIntent = MediaStore.createWriteRequest(context.contentResolver, uris)
                    launcher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                    return
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
            }
        }
        executeUndoBatchInternal()
    }

    private fun executeBatchRenameInternal() {
        val plans = pendingBatchRenamePlans
        val mode = pendingBatchRenameMode
        pendingBatchRenamePlans = emptyList()
        if (plans.isEmpty()) return

        isBulkRenaming = true
        managerScope.launch(Dispatchers.IO) {
            val undoLog = ArrayList<UndoRenameEntry>(plans.size)
            val updatedSongsMap = HashMap<Long, Song>(plans.size)
            val pathsToScan = ArrayList<String>(plans.size)
            val editor = prefs.edit()
            var successCount = 0

            try {
                for (plan in plans) {
                    val song = plan.song
                    undoLog.add(
                        UndoRenameEntry(
                            songId = song.id,
                            oldTitle = song.title,
                            oldArtist = song.artist,
                            oldPath = song.path,
                            uriString = song.uri.toString()
                        )
                    )

                    var finalPath = song.path
                    val origFile = File(song.path)
                    val ext = origFile.extension.ifBlank { "mp3" }
                    val targetFileName = "${plan.newFileNameNoExt}.$ext"

                    // 1. Update embedded ID3 tags via safe temp scratchpad (always deleted in finally)
                    val tempFile = File(context.cacheDir, "bulk_tag_${song.id}_${System.currentTimeMillis()}.$ext")
                    try {
                        context.contentResolver.openInputStream(song.uri)?.use { input ->
                            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                        }
                        if (tempFile.exists() && tempFile.length() > 0L) {
                            val audioFile = AudioFileIO.read(tempFile)
                            val tag = audioFile.tagOrCreateAndSetDefault
                            tag.setField(FieldKey.TITLE, plan.newTitle)
                            if (plan.newArtist.isNotBlank()) {
                                tag.setField(FieldKey.ARTIST, plan.newArtist)
                            }
                            audioFile.commit()
                            context.contentResolver.openOutputStream(song.uri, "wt")?.use { out ->
                                FileInputStream(tempFile).use { inp -> inp.copyTo(out) }
                            }
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    } finally {
                        try { if (tempFile.exists()) tempFile.delete() } catch (_: Exception) {}
                    }

                    // 2. Rename physical file if requested
                    if (mode == BulkRenameMode.TITLE_FILE_ID3) {
                        try {
                            if (origFile.exists() && origFile.name != targetFileName && origFile.canWrite()) {
                                val renamedFile = File(origFile.parentFile, targetFileName)
                                if (!renamedFile.exists() && origFile.renameTo(renamedFile)) {
                                    finalPath = renamedFile.absolutePath
                                }
                            }
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                        }
                    }

                    // 3. Update MediaStore metadata
                    try {
                        val cv = ContentValues().apply {
                            put(MediaStore.Audio.Media.TITLE, plan.newTitle)
                            if (plan.newArtist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, plan.newArtist)
                            if (mode == BulkRenameMode.TITLE_FILE_ID3) {
                                put(MediaStore.Audio.Media.DISPLAY_NAME, targetFileName)
                                if (finalPath != song.path) put(MediaStore.Audio.Media.DATA, finalPath)
                            }
                        }
                        context.contentResolver.update(song.uri, cv, null, null)
                        pathsToScan.add(finalPath)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    }

                    editor.putString("custom_title_${song.id}", plan.newTitle)
                    editor.putString("custom_artist_${song.id}", plan.newArtist)

                    updatedSongsMap[song.id] = song.copy(
                        title = plan.newTitle,
                        artist = plan.newArtist,
                        path = finalPath
                    )
                    successCount++
                }
                editor.apply()

                if (pathsToScan.isNotEmpty()) {
                    try {
                        MediaScannerConnection.scanFile(context, pathsToScan.toTypedArray(), null, null)
                    } catch (_: Exception) {}
                }

                withContext(Dispatchers.Main.immediate) {
                    applyUpdatedSongsToLists(updatedSongsMap)
                    lastUndoBatch = undoLog
                    canUndoLastRename = undoLog.isNotEmpty()
                    updateNotification()
                    Toast.makeText(context, "Renamed $successCount track(s) successfully!", Toast.LENGTH_SHORT).show()
                }
                refreshArtistsInBackground()
            } finally {
                withContext(Dispatchers.Main.immediate) {
                    isBulkRenaming = false
                }
            }
        }
    }

    private fun executeUndoBatchInternal() {
        val batch = lastUndoBatch
        pendingUndoExecution = false
        if (batch.isEmpty()) return

        // Snapshot lookup map on Main before moving to Dispatchers.IO
        val existingById = HashMap<Long, Song>(allSongs.size + rawStorageSongs.size)
        rawStorageSongs.forEach { existingById[it.id] = it }
        allSongs.forEach { existingById[it.id] = it }

        isBulkRenaming = true
        managerScope.launch(Dispatchers.IO) {
            val updatedSongsMap = HashMap<Long, Song>(batch.size)
            val pathsToScan = ArrayList<String>(batch.size)
            val editor = prefs.edit()

            try {
                for (entry in batch) {
                    val existing = existingById[entry.songId] ?: continue
                    val uri = Uri.parse(entry.uriString)
                    val curFile = File(existing.path)
                    val oldFile = File(entry.oldPath)
                    var restoredPath = existing.path

                    val ext = curFile.extension.ifBlank { "mp3" }
                    val tempFile = File(context.cacheDir, "undo_tag_${entry.songId}_${System.currentTimeMillis()}.$ext")
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                        }
                        if (tempFile.exists() && tempFile.length() > 0L) {
                            val audioFile = AudioFileIO.read(tempFile)
                            val tag = audioFile.tagOrCreateAndSetDefault
                            tag.setField(FieldKey.TITLE, entry.oldTitle)
                            tag.setField(FieldKey.ARTIST, entry.oldArtist)
                            audioFile.commit()
                            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                                FileInputStream(tempFile).use { inp -> inp.copyTo(out) }
                            }
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    } finally {
                        try { if (tempFile.exists()) tempFile.delete() } catch (_: Exception) {}
                    }

                    try {
                        if (curFile.exists() && curFile.absolutePath != oldFile.absolutePath && curFile.canWrite()) {
                            if (!oldFile.exists() && curFile.renameTo(oldFile)) {
                                restoredPath = oldFile.absolutePath
                            }
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    }

                    try {
                        val cv = ContentValues().apply {
                            put(MediaStore.Audio.Media.TITLE, entry.oldTitle)
                            put(MediaStore.Audio.Media.ARTIST, entry.oldArtist)
                            put(MediaStore.Audio.Media.DISPLAY_NAME, oldFile.name)
                            if (restoredPath != existing.path) put(MediaStore.Audio.Media.DATA, restoredPath)
                        }
                        context.contentResolver.update(uri, cv, null, null)
                        pathsToScan.add(restoredPath)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    }

                    editor.putString("custom_title_${entry.songId}", entry.oldTitle)
                    editor.putString("custom_artist_${entry.songId}", entry.oldArtist)
                    updatedSongsMap[entry.songId] = existing.copy(
                        title = entry.oldTitle,
                        artist = entry.oldArtist,
                        path = restoredPath
                    )
                }
                editor.apply()

                if (pathsToScan.isNotEmpty()) {
                    try {
                        MediaScannerConnection.scanFile(context, pathsToScan.toTypedArray(), null, null)
                    } catch (_: Exception) {}
                }

                withContext(Dispatchers.Main.immediate) {
                    applyUpdatedSongsToLists(updatedSongsMap)
                    lastUndoBatch = emptyList()
                    canUndoLastRename = false
                    updateNotification()
                    Toast.makeText(context, "Reverted ${batch.size} track(s)!", Toast.LENGTH_SHORT).show()
                }
                refreshArtistsInBackground()
            } finally {
                withContext(Dispatchers.Main.immediate) {
                    isBulkRenaming = false
                }
            }
        }
    }

    private fun applyUpdatedSongsToLists(updatedMap: Map<Long, Song>) {
        if (updatedMap.isEmpty()) return
        for (i in allSongs.indices) {
            updatedMap[allSongs[i].id]?.let {
                val synced = it.copy(isFavorite = isSongFavorite(it.id))
                allSongs[i] = synced
                songByIdMap[synced.id] = synced
            }
        }
        for (i in rawStorageSongs.indices) {
            updatedMap[rawStorageSongs[i].id]?.let { rawStorageSongs[i] = it.copy(isFavorite = isSongFavorite(it.id)) }
        }
        for (i in playbackQueue.indices) {
            updatedMap[playbackQueue[i].id]?.let { playbackQueue[i] = it.copy(isFavorite = isSongFavorite(it.id)) }
        }
        currentSong?.id?.let { cid ->
            updatedMap[cid]?.let { currentSong = it.copy(isFavorite = isSongFavorite(it.id)) }
        }
        libraryVersion++
        queueVersion++
        refreshHistory()
    }

    fun requestFileWritePermissionAndSave(
        song: Song,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newDate: String,
        customCoverUri: Uri?
    ) {
        pendingStorageWrite = PendingTagWrite(song, newTitle, newArtist, newAlbum, newDate, customCoverUri)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val writePendingIntent = MediaStore.createWriteRequest(
                    context.contentResolver,
                    listOf(song.uri)
                )
                val intentSenderRequest = IntentSenderRequest.Builder(writePendingIntent.intentSender).build()
                val launcher = writeRequestLauncher
                if (launcher != null) {
                    launcher.launch(intentSenderRequest)
                } else {
                    executePendingStorageWrite()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
                executePendingStorageWrite()
            }
        } else {
            executePendingStorageWrite()
        }
    }

    fun executePendingStorageWrite() {
        if (pendingUndoExecution) {
            executeUndoBatchInternal()
            return
        }
        if (pendingBatchRenamePlans.isNotEmpty()) {
            executeBatchRenameInternal()
            return
        }

        val task = pendingStorageWrite ?: return
        pendingStorageWrite = null

        managerScope.launch(Dispatchers.IO) {
            var coverPath = task.song.customCoverPath

            if (task.customCoverUri != null) {
                try {
                    val targetFile = File(context.filesDir, "cover_${task.song.id}.jpg")
                    context.contentResolver.openInputStream(task.customCoverUri)?.use { inputStream ->
                        FileOutputStream(targetFile).use { outputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                    coverPath = targetFile.absolutePath

                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(targetFile.absolutePath, boundsOpts)
                    var inSample = 1
                    while ((boundsOpts.outWidth / (inSample * 2)) >= 256 &&
                        (boundsOpts.outHeight / (inSample * 2)) >= 256
                    ) {
                        inSample *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = inSample.coerceAtLeast(1)
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val bmp = BitmapFactory.decodeFile(targetFile.absolutePath, decodeOpts)
                    noArtSongIds.remove(task.song.id)
                    if (bmp != null) memoryCache.put(task.song.id, bmp)
                    prefs.edit().putString("custom_cover_${task.song.id}", targetFile.absolutePath).apply()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if (BuildConfig.DEBUG) e.printStackTrace()
                }
            }

            var finalPath = task.song.path
            var fileUpdatedOnDisk = false
            val releaseDateMillis = task.newDate.toLongOrNull()

            val origFile = File(task.song.path)
            val ext = origFile.extension.ifBlank { "mp3" }
            val tempScratchpad = File(context.cacheDir, "tag_edit_${System.currentTimeMillis()}.$ext")
            try {
                context.contentResolver.openInputStream(task.song.uri)?.use { input ->
                    FileOutputStream(tempScratchpad).use { output ->
                        input.copyTo(output)
                    }
                }

                if (tempScratchpad.exists() && tempScratchpad.length() > 0L) {
                    val audioFile = AudioFileIO.read(tempScratchpad)
                    val tag = audioFile.tagOrCreateAndSetDefault

                    tag.setField(FieldKey.TITLE, task.newTitle)
                    tag.setField(FieldKey.ARTIST, task.newArtist)
                    tag.setField(FieldKey.ALBUM, task.newAlbum)

                    if (releaseDateMillis != null && releaseDateMillis > 0L) {
                        val yearStr = SimpleDateFormat("yyyy", Locale.ENGLISH).format(releaseDateMillis)
                        val fullDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(releaseDateMillis)
                        tag.setField(FieldKey.YEAR, yearStr)
                        tag.setField(FieldKey.RECORD_LABEL, fullDateStr)
                    }

                    if (coverPath != null && File(coverPath).exists()) {
                        val artwork = ArtworkFactory.createArtworkFromFile(File(coverPath))
                        tag.deleteArtworkField()
                        tag.setField(artwork)
                    }

                    audioFile.commit()

                    context.contentResolver.openOutputStream(task.song.uri, "wt")?.use { targetOutStream ->
                        FileInputStream(tempScratchpad).use { scratchpadIn ->
                            scratchpadIn.copyTo(targetOutStream)
                        }
                    }
                    fileUpdatedOnDisk = true
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
            } finally {
                try { if (tempScratchpad.exists()) tempScratchpad.delete() } catch (_: Exception) {}
            }

            val sanitizedTitle = task.newTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
            val fileExt = origFile.extension
            val newFileName = if (fileExt.isNotBlank()) "$sanitizedTitle.$fileExt" else sanitizedTitle

            try {
                if (origFile.exists() && origFile.name != newFileName && origFile.canWrite()) {
                    val renamedFile = File(origFile.parentFile, newFileName)
                    if (origFile.renameTo(renamedFile)) {
                        finalPath = renamedFile.absolutePath
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
            }

            try {
                val diskFile = File(finalPath)
                if (diskFile.exists() && releaseDateMillis != null && releaseDateMillis > 0L) {
                    diskFile.setLastModified(releaseDateMillis)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
            }

            try {
                val cv = ContentValues().apply {
                    put(MediaStore.Audio.Media.TITLE, task.newTitle)
                    put(MediaStore.Audio.Media.ARTIST, task.newArtist)
                    put(MediaStore.Audio.Media.ALBUM, task.newAlbum)
                    put(MediaStore.Audio.Media.DISPLAY_NAME, newFileName)
                    if (finalPath != task.song.path) {
                        put(MediaStore.Audio.Media.DATA, finalPath)
                    }
                    if (releaseDateMillis != null && releaseDateMillis > 0L) {
                        val yearInt = SimpleDateFormat("yyyy", Locale.ENGLISH).format(releaseDateMillis).toIntOrNull()
                        if (yearInt != null) put(MediaStore.Audio.Media.YEAR, yearInt)
                        put(MediaStore.Audio.Media.DATE_MODIFIED, releaseDateMillis / 1000L)
                    }
                }
                context.contentResolver.update(task.song.uri, cv, null, null)
                MediaScannerConnection.scanFile(context, arrayOf(finalPath), null, null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
            }

            prefs.edit()
                .putString("custom_title_${task.song.id}", task.newTitle)
                .putString("custom_artist_${task.song.id}", task.newArtist)
                .putString("custom_album_${task.song.id}", task.newAlbum)
                .putString("custom_date_${task.song.id}", task.newDate)
                .apply()

            withContext(Dispatchers.Main.immediate) {
                val updated = task.song.copy(
                    title = task.newTitle,
                    artist = task.newArtist,
                    album = task.newAlbum,
                    releaseDate = task.newDate,
                    path = finalPath,
                    customCoverPath = coverPath,
                    isFavorite = isSongFavorite(task.song.id)
                )
                val index = allSongs.indexOfFirst { it.id == task.song.id }
                if (index != -1) {
                    allSongs[index] = updated
                    songByIdMap[updated.id] = updated
                }
                val rawIdx = rawStorageSongs.indexOfFirst { it.id == task.song.id }
                if (rawIdx != -1) rawStorageSongs[rawIdx] = updated
                val qIdx = playbackQueue.indexOfFirst { it.id == task.song.id }
                if (qIdx != -1) playbackQueue[qIdx] = updated
                if (currentSong?.id == task.song.id) currentSong = updated
                libraryVersion++
                queueVersion++
                updateNotification()
                Toast.makeText(
                    context,
                    if (fileUpdatedOnDisk) "Tags & physical file updated on storage!" else "Metadata updated in app",
                    Toast.LENGTH_SHORT
                ).show()
            }

            refreshArtistsInBackground()
        }
    }

    fun clearPendingStorageWrite() {
        pendingStorageWrite = null
        pendingBatchRenamePlans = emptyList()
        pendingUndoExecution = false
    }

    fun updateSongMetadata(
        song: Song,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newDate: String,
        customCoverUri: Uri?
    ) {
        requestFileWritePermissionAndSave(song, newTitle, newArtist, newAlbum, newDate, customCoverUri)
    }

    private fun recordSongPlayed(song: Song) {
        val baseSong = songByIdMap[song.id] ?: song
        val updatedCount = baseSong.playCount + 1
        val updatedTime = System.currentTimeMillis()
        val liveFav = isSongFavorite(song.id)
        val updated = baseSong.copy(
            playCount = updatedCount,
            lastPlayed = updatedTime,
            isFavorite = liveFav
        )

        val songIdx = allSongs.indexOfFirst { it.id == song.id }
        if (songIdx != -1) {
            allSongs[songIdx] = updated
            songByIdMap[song.id] = updated
        }
        val rawIdx = rawStorageSongs.indexOfFirst { it.id == song.id }
        if (rawIdx != -1) rawStorageSongs[rawIdx] = updated
        for (i in playbackQueue.indices) {
            if (playbackQueue[i].id == song.id) playbackQueue[i] = updated
        }
        if (currentSong?.id == song.id) currentSong = updated
        libraryVersion++

        // O(1) main-thread Recently Played promotion (zero full-library sort on every track change)
        val existingHistIdx = historySongs.indexOfFirst { it.id == song.id }
        if (existingHistIdx != -1) {
            historySongs.removeAt(existingHistIdx)
        }
        historySongs.add(0, updated)
        if (historySongs.size > 999) {
            historySongs.removeAt(historySongs.lastIndex)
        }
        historyVersion++

        MelovishExtendedStatsEngine.recordTrackPlay(context, song.id)

        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putInt("play_count_${song.id}", updatedCount)
                .putLong("last_played_${song.id}", updatedTime)
                .apply()
        }
    }

    private fun refreshHistory() {
        historySongs.clear()
        historySongs.addAll(
            allSongs.filter { it.lastPlayed > 0L }
                .sortedByDescending { it.lastPlayed }
                .take(999)
        )
        historyVersion++
    }

    fun clearHistory() {
        val idsToClear = historySongs.map { it.id }
        managerScope.launch(Dispatchers.IO) {
            val editor = prefs.edit()
            idsToClear.forEach { songId ->
                editor.remove("last_played_$songId")
            }
            editor.apply()
            withContext(Dispatchers.Main.immediate) {
                val reset = allSongs.map { it.copy(lastPlayed = 0L) }
                allSongs.clear()
                allSongs.addAll(reset)
                rebuildSongIndex(reset)
                val resetRaw = rawStorageSongs.map { it.copy(lastPlayed = 0L) }
                rawStorageSongs.clear()
                rawStorageSongs.addAll(resetRaw)
                historySongs.clear()
                libraryVersion++
                historyVersion++
                Toast.makeText(context, "Playback history cleared", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun getMostPlayedSongs(): List<Song> {
        return allSongs.filter { it.playCount > 0 }
            .sortedByDescending { it.playCount }
            .take(999)
    }

    fun savePermanentProfile(name: String, email: String, imageUri: Uri?) {
        profileName = name
        profileEmail = email
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("prof_name", name).putString("prof_email", email).apply()

            if (imageUri != null) {
                try {
                    val targetFile = File(context.filesDir, "user_avatar.jpg")
                    context.contentResolver.openInputStream(imageUri)?.use { inputStream ->
                        FileOutputStream(targetFile).use { outputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                    prefs.edit().putString("prof_image_path", targetFile.absolutePath).apply()
                    withContext(Dispatchers.Main.immediate) {
                        profileImagePath = targetFile.absolutePath
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
            }
        }
    }

    fun savePermanentProfileFromPath(name: String, email: String, imageFilePath: String?) {
        profileName = name
        profileEmail = email
        if (!imageFilePath.isNullOrBlank()) {
            profileImagePath = imageFilePath
        }
        managerScope.launch(Dispatchers.IO) {
            val editor = prefs.edit()
                .putString("prof_name", name)
                .putString("prof_email", email)
            if (!imageFilePath.isNullOrBlank()) {
                editor.putString("prof_image_path", imageFilePath)
            }
            editor.apply()
        }
    }

    fun updateAccent(color: Color) {
        accentColor = color
        val argb = color.toArgb()
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putInt("accent_color", argb).apply()
        }
        MelovishWidgetStore.syncFromManager(context, this)
    }

    fun addColorPreset(color: Color) {
        if (userSavedColorPresets.size >= 10) userSavedColorPresets.removeAt(0)
        if (color !in userSavedColorPresets) {
            userSavedColorPresets.add(color)
            saveColorPresets()
        }
    }

    private fun saveColorPresets() {
        val snapshot = userSavedColorPresets.map { it.toArgb() }
        managerScope.launch(Dispatchers.IO) {
            val arr = JSONArray()
            snapshot.forEach { arr.put(it) }
            prefs.edit().putString("user_color_presets", arr.toString()).apply()
        }
    }

    private fun loadColorPresets() {
        val str = prefs.getString("user_color_presets", null)
        userSavedColorPresets.clear()
        if (str != null) {
            try {
                val arr = JSONArray(str)
                for (i in 0 until arr.length()) userSavedColorPresets.add(Color(arr.getInt(i)))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
        if (userSavedColorPresets.isEmpty()) {
            listOf(
                Color(0xFFF59E0B), Color(0xFF00B4D8), Color(0xFF10B981), Color(0xFF39FF14), Color(0xFFFF2A85),
                Color(0xFFEF4444), Color(0xFF8B5CF6), Color(0xFF3B82F6), Color(0xFFFF6B35), Color(0xFFFFCC00)
            ).forEach { userSavedColorPresets.add(it) }
        }
    }

    fun setTheme(mode: String) {
        themeMode = mode
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putString("theme_mode", mode).apply()
        }
        MelovishWidgetStore.syncFromManager(context, this)
    }

    fun toggleHideFolder(folder: String) {
        if (folder in hiddenFolders) hiddenFolders.remove(folder) else hiddenFolders.add(folder)
        val snapshot = hiddenFolders.toSet()
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putStringSet("hidden_folders", snapshot).apply()
        }
        applyVisibilityFiltersToCatalog()
    }

    private var hideAudioSyncJob: Job? = null
    private var hasPendingHideAudioSync = false

    fun toggleHideAudio(songId: Long) {
        if (songId in hiddenAudioIds) {
            hiddenAudioIds.remove(songId)
        } else {
            hiddenAudioIds.add(songId)
        }
        hasPendingHideAudioSync = true
        val snapshot = hiddenAudioIds.map { it.toString() }.toSet()
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putStringSet("hidden_audio", snapshot).apply()
        }
        hideAudioSyncJob?.cancel()
        hideAudioSyncJob = managerScope.launch {
            delay(700L)
            flushPendingHideAudioSync()
        }
    }

    fun flushPendingHideAudioSync() {
        hideAudioSyncJob?.cancel()
        hideAudioSyncJob = null
        if (!hasPendingHideAudioSync) return
        hasPendingHideAudioSync = false
        applyVisibilityFiltersToCatalog()
    }

    fun hideAudioList(songIds: List<Long>) {
        if (songIds.isEmpty()) return
        val idSet = songIds.toHashSet()
        songIds.forEach { id ->
            if (id !in hiddenAudioIds) hiddenAudioIds.add(id)
            songByIdMap.remove(id)
        }
        allSongs.removeAll { it.id in idSet }
        libraryVersion++
        totalSongsCount = allSongs.size
        val snapshot = hiddenAudioIds.map { it.toString() }.toSet()
        val countSnapshot = totalSongsCount
        managerScope.launch(Dispatchers.IO) {
            prefs.edit()
                .putStringSet("hidden_audio", snapshot)
                .putInt("total_library_song_count", countSnapshot)
                .apply()
        }
        refreshHistory()
        refreshArtistsInBackground()
        Toast.makeText(context, "Hidden ${songIds.size} track(s)", Toast.LENGTH_SHORT).show()
    }

    // Scoped Storage Reliable Deletion (Android 11+ & Legacy)
    fun requestDeleteSongs(songs: List<Song>) {
        if (songs.isEmpty()) return
        pendingDeleteSongs = songs

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val launcher = deleteRequestLauncher
                if (launcher != null) {
                    val uris = songs.map { it.uri }
                    val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, uris)
                    launcher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                    return
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
            }
        }

        executeDirectDelete(songs)
    }

    fun onDeletePermissionGranted() {
        val deleted = pendingDeleteSongs
        pendingDeleteSongs = emptyList()
        if (deleted.isEmpty()) return
        removeDeletedSongsFromMemory(deleted)
        Toast.makeText(context, "Deleted ${deleted.size} track(s) from device", Toast.LENGTH_SHORT).show()
    }

    fun clearPendingDelete() {
        pendingDeleteSongs = emptyList()
    }

    private fun executeDirectDelete(songs: List<Song>) {
        pendingDeleteSongs = emptyList()
        val targets = songs.toList()
        managerScope.launch(Dispatchers.IO) {
            val successfullyDeleted = mutableListOf<Song>()
            targets.forEach { song ->
                try {
                    val file = File(song.path)
                    if (file.exists()) file.delete()
                    context.contentResolver.delete(song.uri, null, null)
                    successfullyDeleted.add(song)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
            }
            if (successfullyDeleted.isNotEmpty()) {
                withContext(Dispatchers.Main.immediate) {
                    removeDeletedSongsFromMemory(successfullyDeleted)
                    Toast.makeText(context, "Deleted ${successfullyDeleted.size} track(s)", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun removeDeletedSongsFromMemory(deletedSongs: List<Song>) {
        val deletedIds = deletedSongs.map { it.id }.toHashSet()
        val wasCurrentDeleted = currentSong?.id in deletedIds

        deletedIds.forEach { id ->
            favoriteSongIdsMap.remove(id)
            songByIdMap.remove(id)
            noArtSongIds.remove(id)
            memoryCache.remove(id)
        }

        // Keep ExoPlayer media items strictly synchronized with playbackQueue indices
        for (i in playbackQueue.lastIndex downTo 0) {
            if (playbackQueue[i].id in deletedIds) {
                if (!wasCurrentDeleted) {
                    try {
                        if (i < player.mediaItemCount) player.removeMediaItem(i)
                    } catch (_: Exception) {}
                }
                playbackQueue.removeAt(i)
            }
        }

        allSongs.removeAll { it.id in deletedIds }
        rawStorageSongs.removeAll { it.id in deletedIds }
        historySongs.removeAll { it.id in deletedIds }
        originalSequentialQueue = originalSequentialQueue.filter { it.id !in deletedIds }

        // Prune deleted song IDs from playlists so track counts stay exact
        var playlistsModified = false
        for (i in customPlaylists.indices) {
            val pl = customPlaylists[i]
            if (pl.songIds.any { it in deletedIds }) {
                customPlaylists[i] = pl.copy(songIds = pl.songIds.filter { it !in deletedIds }.toImmutableList())
                playlistsModified = true
            }
        }
        if (playlistsModified) savePlaylists()

        libraryVersion++
        queueVersion++
        historyVersion++

        if (wasCurrentDeleted) {
            if (playbackQueue.isNotEmpty()) {
                playSong(playbackQueue.first(), playbackQueue.toList(), currentSectionName)
            } else {
                player.stop()
                player.clearMediaItems()
                currentSong = null
                isPlaying = false
                stopPositionTracker()
            }
        } else {
            saveLastQueueState(currentSectionName, playbackQueue)
            MelovishMultiQueueManager.syncActiveQueueFromManager(context, this)
        }

        totalSongsCount = allSongs.size
        val countSnapshot = totalSongsCount
        managerScope.launch(Dispatchers.IO) {
            prefs.edit().putInt("total_library_song_count", countSnapshot).apply()
        }
        refreshArtistsInBackground()
        MelovishWidgetStore.syncFromManager(context, this)
    }

    fun deleteSongFromDevice(song: Song): Boolean {
        requestDeleteSongs(listOf(song))
        return true
    }

    // =========================================================================
    // INSTANT LIVE SETTINGS RELOAD AFTER BACKUP IMPORT (ZERO RESTART REQUIRED)
    // =========================================================================

    fun reloadAllSettingsFromPrefs(triggerScan: Boolean = true) {
        // 1. Theme, Frosted Glass & Accent
        themeMode = prefs.getString("theme_mode", "System") ?: "System"
        darkThemeSubStyle = try {
            DarkThemeSubStyle.valueOf(
                prefs.getString("pref_dark_sub_style", DarkThemeSubStyle.AMOLED_BLACK.name)
                    ?: DarkThemeSubStyle.AMOLED_BLACK.name
            )
        } catch (_: Exception) {
            DarkThemeSubStyle.AMOLED_BLACK
        }
        lightThemeSubStyle = try {
            LightThemeSubStyle.valueOf(
                prefs.getString("pref_light_sub_style", LightThemeSubStyle.WHITE.name)
                    ?: LightThemeSubStyle.WHITE.name
            )
        } catch (_: Exception) {
            LightThemeSubStyle.WHITE
        }
        customFrostedHueColor = Color(prefs.getInt("pref_light_custom_hue", 0xFFE2E8F0.toInt()))
        customDarkFrostedHueColor = Color(prefs.getInt("pref_dark_custom_hue", 0xFF2D1B36.toInt()))
        isFrostedGlassEnabled = prefs.getBoolean("pref_frosted_enabled", true)
        frostedGlassOpacity = prefs.getFloat("pref_frosted_opacity", 0.45f).coerceIn(0.0f, 1.0f)
        accentColor = Color(prefs.getInt("accent_color", 0xFF00B4D8.toInt()))
        cachedGlassBrush = null
        cachedGlassBrushKey = Long.MIN_VALUE

        // 2. Player Appearance & Navigation
        isColorfulPlayer = prefs.getBoolean("colorful_player", true)
        isAnimatedBackgroundEnabled = prefs.getBoolean("animated_background_enabled", true)
        isCompactNavMorphEnabled = prefs.getBoolean("compact_nav_morph_enabled", false)
        isPagerTransitionEnabled = prefs.getBoolean("pager_transition_enabled", true)
        rememberedCustomTransition = try {
            PagerTransitionEffect.valueOf(
                prefs.getString("pager_transition_custom_saved", PagerTransitionEffect.SLIDE.name)
                    ?: PagerTransitionEffect.SLIDE.name
            )
        } catch (_: Exception) {
            PagerTransitionEffect.SLIDE
        }
        pagerTransitionEffect = try {
            PagerTransitionEffect.valueOf(
                prefs.getString("pager_transition_effect", PagerTransitionEffect.SLIDE.name)
                    ?: PagerTransitionEffect.SLIDE.name
            )
        } catch (_: Exception) {
            PagerTransitionEffect.SLIDE
        }
        isMusicPlayerLayoutsEnabled = prefs.getBoolean("music_player_layouts_enabled", true)
        rememberedCustomPlayerLayout = parseMusicPlayerLayout(
            prefs.getString(
                "music_player_layout_custom_saved",
                prefs.getString("music_player_layout", MusicPlayerLayout.CLASSIC.name)
            )
        )
        musicPlayerLayout = if (isMusicPlayerLayoutsEnabled) {
            parseMusicPlayerLayout(prefs.getString("music_player_layout", MusicPlayerLayout.CLASSIC.name))
        } else {
            MusicPlayerLayout.CLASSIC
        }
        defaultStartupTab = prefs.getString("default_startup_tab", "home") ?: "home"
        isWaveformSeekbarEnabled = prefs.getBoolean("waveform_seekbar_enabled", true)
        isReactiveGlowEnabled = prefs.getBoolean("reactive_glow_enabled", true)

        // 3. View & Sort Modes
        homeViewMode = parseGridViewMode(prefs.getString("pref_view_home", GridViewMode.LIST.name))
        libraryFoldersViewMode = parseGridViewMode(prefs.getString("pref_view_library_folders", GridViewMode.LIST.name))
        folderInnerViewMode = parseGridViewMode(prefs.getString("pref_view_folder_inner", GridViewMode.LIST.name))
        artistsViewMode = parseGridViewMode(prefs.getString("pref_view_artists", GridViewMode.LIST.name))
        artistInnerViewMode = parseGridViewMode(prefs.getString("pref_view_artist_inner", GridViewMode.LIST.name))
        playlistInnerViewMode = parseGridViewMode(prefs.getString("pref_view_playlist_inner", GridViewMode.LIST.name))
        filteredSongsViewMode = parseGridViewMode(prefs.getString("pref_view_filtered_songs", GridViewMode.LIST.name))

        currentSortOrder = try {
            SongSortOrder.valueOf(prefs.getString("saved_song_sort", SongSortOrder.A_TO_Z.name) ?: SongSortOrder.A_TO_Z.name)
        } catch (_: Exception) { SongSortOrder.A_TO_Z }
        currentFolderSortOrder = try {
            FolderSortOrder.valueOf(prefs.getString("saved_folder_sort", FolderSortOrder.A_TO_Z.name) ?: FolderSortOrder.A_TO_Z.name)
        } catch (_: Exception) { FolderSortOrder.A_TO_Z }
        folderInnerSortOrder = try {
            SongSortOrder.valueOf(prefs.getString("folder_inner_sort", SongSortOrder.A_TO_Z.name) ?: SongSortOrder.A_TO_Z.name)
        } catch (_: Exception) { SongSortOrder.A_TO_Z }
        artistsSortOrder = try {
            ArtistSortOrder.valueOf(prefs.getString("pref_sort_artists", ArtistSortOrder.NAME_A_TO_Z.name) ?: ArtistSortOrder.NAME_A_TO_Z.name)
        } catch (_: Exception) { ArtistSortOrder.NAME_A_TO_Z }
        artistInnerSortOrder = try {
            SongSortOrder.valueOf(prefs.getString("pref_sort_artist_inner", SongSortOrder.A_TO_Z.name) ?: SongSortOrder.A_TO_Z.name)
        } catch (_: Exception) { SongSortOrder.A_TO_Z }
        playlistInnerSortOrder = try {
            SongSortOrder.valueOf(prefs.getString("playlist_inner_sort", SongSortOrder.A_TO_Z.name) ?: SongSortOrder.A_TO_Z.name)
        } catch (_: Exception) { SongSortOrder.A_TO_Z }

        // 4. Playback, Audio, Haptics & Filter Toggles
        isHapticsEnabled = prefs.getBoolean("haptics_enabled", true)
        isLosslessEnabled = prefs.getBoolean("lossless", true)
        isAlwaysPlay = prefs.getBoolean("always_play_enabled", false)
        isHeadsetAutoResumeEnabled = prefs.getBoolean("headset_auto_resume", false)
        minDurationFilterSeconds = prefs.getInt("min_duration_filter_sec", 0)
        rememberedMinDurationSec = prefs.getInt("saved_min_duration_sec", 15).coerceIn(1, 180)
        isResumeFirstOnly = prefs.getBoolean("resume_first", false)
        isFadeOnStart = prefs.getBoolean("fade_start", false)
        isSilenceTrimmingEnabled = prefs.getBoolean("silence_trimming", false)
        isCrossfadeEnabled = prefs.getBoolean("crossfade_enabled", false)
        crossfadeDuration = prefs.getFloat("crossfade_duration", 2.0f)
        isShakeToExtendEnabled = prefs.getBoolean("shake_to_extend_sleep", true)
        shakeExtendMinutes = prefs.getInt("shake_extend_minutes", 15).coerceIn(15, 60)

        isPersistPlaybackSpeed = prefs.getBoolean("persist_playback_speed", false)
        playbackSpeed = if (isPersistPlaybackSpeed) {
            prefs.getFloat("saved_playback_speed", 1.0f).coerceIn(0.25f, 3.0f)
        } else {
            1.0f
        }
        repeatModeState = prefs.getInt("saved_repeat_mode", Player.REPEAT_MODE_ALL)
        isShuffleOn = prefs.getBoolean("saved_shuffle_on", false)
        isShuffleFromTopButton = prefs.getBoolean("saved_shuffle_from_top_button", false)

        // 5. Audio DSP & Hardware Equalizer
        isVolumeNormalized = prefs.getBoolean("vol_norm", false)
        isVolumeBoostEnabled = prefs.getBoolean("vol_boost_enabled", false)
        rememberedVolumeBoostLevel = prefs.getFloat("saved_vol_boost_level", 120f).coerceIn(100f, 200f)
        volumeBoostLevel = prefs.getFloat("vol_boost", 100f)
        isMonoAudio = prefs.getBoolean("mono", false)
        monoChannelBalance = prefs.getFloat("mono_channel_balance", 0f).coerceIn(-1f, 1f)
        isEqEnabled = prefs.getBoolean("eq_enabled", true)
        selectedEqPreset = prefs.getString("selected_eq_preset", "Original") ?: "Original"
        for (i in 0 until eqBandsCount) {
            eqBandLevels[i] = prefs.getInt("eq_band_$i", 0)
        }
        savedBassBand0Level = eqBandLevels[0] ?: 0
        bassBoostPercent = prefs.getInt("bass_boost", 50)
        virtualizerPercent = prefs.getInt("virtualizer", 30)
        isStopBass = prefs.getBoolean("stop_bass", false)
        isRemoveVocals = prefs.getBoolean("remove_vocals", false)

        // 6. Profile, Folder Colors, Hidden/Blacklist Lists & Color Presets
        profileName = prefs.getString("prof_name", "Bharat Bhushan") ?: "Bharat Bhushan"
        profileEmail = prefs.getString("prof_email", "") ?: ""
        profileImagePath = prefs.getString("prof_image_path", null)
        loadPreferences()
        loadColorPresets()

        // 7. Apply live engine side-effects immediately
        try {
            player.repeatMode = repeatModeState
            player.skipSilenceEnabled = isSilenceTrimmingEnabled
            if (!AudioEffectsManager.isLofiEnabled.value) {
                player.playbackParameters = PlaybackParameters(playbackSpeed, 1.0f)
            }
            val spatialization = if (isLosslessEnabled) {
                C.SPATIALIZATION_BEHAVIOR_AUTO
            } else {
                C.SPATIALIZATION_BEHAVIOR_NEVER
            }
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .setSpatializationBehavior(spatialization)
                    .build(),
                false
            )
            AudioEffectsManager.visualizerProcessor.enabled = isPlaying && isReactiveGlowEnabled
        } catch (_: Exception) {}

        updateAudioEffectsState()
        backupRestoreVersion++
        if (triggerScan) {
            scanStorage(forceRefresh = true)
        }
        MelovishWidgetStore.syncFromManager(context, this)
    }

    // =========================================================================
    // JSON BACKUP & RESTORE ENGINE (Includes Phase 2 & 4 Settings + Rules)
    // =========================================================================

    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())

        val settingsObj = JSONObject().apply {
            put("theme_mode", themeMode)
            put("dark_sub_style", darkThemeSubStyle.name)
            put("light_sub_style", lightThemeSubStyle.name)
            put("accent_color", accentColor.toArgb())
            put("frosted_enabled", isFrostedGlassEnabled)
            put("frosted_opacity", frostedGlassOpacity.toDouble())
            put("colorful_player", isColorfulPlayer)
            put("animated_background_enabled", isAnimatedBackgroundEnabled)
            put("compact_nav_morph_enabled", isCompactNavMorphEnabled)
            put("music_player_layouts_enabled", isMusicPlayerLayoutsEnabled)
            put("music_player_layout", rememberedCustomPlayerLayout.name)
            put("waveform_seekbar_enabled", isWaveformSeekbarEnabled)
            put("reactive_glow_enabled", isReactiveGlowEnabled)
            put("shake_to_extend_sleep", isShakeToExtendEnabled)
            put("shake_extend_minutes", shakeExtendMinutes)
            put("default_startup_tab", defaultStartupTab)
            put("min_duration_filter_sec", minDurationFilterSeconds)
            put("headset_auto_resume", isHeadsetAutoResumeEnabled)
            put("persist_playback_speed", isPersistPlaybackSpeed)
            put("saved_playback_speed", playbackSpeed.toDouble())
            put("haptics_enabled", isHapticsEnabled)
            put("mono_channel_balance", monoChannelBalance.toDouble())
            put("prof_name", profileName)
            put("prof_email", profileEmail)
        }
        root.put("settings", settingsObj)

        val playlistsArr = JSONArray()
        customPlaylists.toList().forEach { pl ->
            val plObj = JSONObject().apply {
                put("id", pl.id)
                put("name", pl.name)
                put("isFolder", pl.isFolderPinned)
                put("folderName", pl.folderName ?: "")
                put("icon", pl.icon)
                put("iconColorHex", pl.iconColorHex)
                val ids = JSONArray()
                pl.songIds.forEach { ids.put(it) }
                put("songIds", ids)
            }
            playlistsArr.put(plObj)
        }
        root.put("playlists", playlistsArr)

        val hiddenFoldersArr = JSONArray()
        hiddenFolders.toList().forEach { hiddenFoldersArr.put(it) }
        root.put("hiddenFolders", hiddenFoldersArr)

        val hiddenAudioArr = JSONArray()
        hiddenAudioIds.toList().forEach { hiddenAudioArr.put(it) }
        root.put("hiddenAudioIds", hiddenAudioArr)

        val blFoldersArr = JSONArray()
        shuffleBlacklistedFolders.toList().forEach { blFoldersArr.put(it) }
        root.put("shuffleBlacklistFolders", blFoldersArr)

        val blSongsArr = JSONArray()
        shuffleBlacklistedSongIds.toList().forEach { blSongsArr.put(it) }
        root.put("shuffleBlacklistSongs", blSongsArr)

        val folderColorsObj = JSONObject()
        folderColors.toMap().forEach { (k, v) -> folderColorsObj.put(k, v) }
        root.put("folderColors", folderColorsObj)

        val songStatsObj = JSONObject()
        rawStorageSongs.toList().forEach { s ->
            val isFav = isSongFavorite(s.id) || s.isFavorite
            if (s.playCount > 0 || isFav) {
                songStatsObj.put(
                    s.id.toString(),
                    JSONObject().apply {
                        put("playCount", s.playCount)
                        put("isFavorite", isFav)
                    }
                )
            }
        }
        root.put("songStats", songStatsObj)

        val artistsObj = JSONObject().apply {
            val aliases = JSONObject()
            ArtistDataManager.artistAliases.forEach { (k, v) -> aliases.put(k, v) }
            put("aliases", aliases)

            val pinned = JSONArray()
            ArtistDataManager.pinnedArtists.forEach { pinned.put(it) }
            put("pinned", pinned)

            val hidden = JSONArray()
            ArtistDataManager.hiddenArtists.forEach { hidden.put(it) }
            put("hidden", hidden)

            val custom = JSONArray()
            ArtistDataManager.manuallyCreatedArtists.forEach { custom.put(it) }
            put("custom", custom)

            put("minSongs", ArtistDataManager.minSongsForArtist)
            put("groupOthers", ArtistDataManager.groupSmallArtistsIntoOthers)

            val delims = JSONArray()
            ArtistDataManager.splitDelimiters.forEach { delims.put(it) }
            put("delimiters", delims)

            val prot = JSONArray()
            ArtistDataManager.protectedArtists.forEach { prot.put(it) }
            put("protectedArtists", prot)
        }
        root.put("artists", artistsObj)

        return root.toString(2)
    }

    fun importBackupJson(jsonString: String): Boolean {
        return try {
            val root = JSONObject(jsonString)

            root.optJSONObject("settings")?.let { s ->
                s.optString("theme_mode").takeIf { it.isNotBlank() }?.let { setTheme(it) }
                s.optString("dark_sub_style").takeIf { it.isNotBlank() }?.let {
                    try { setDarkSubStyle(DarkThemeSubStyle.valueOf(it)) } catch (_: Exception) {}
                }
                s.optString("light_sub_style").takeIf { it.isNotBlank() }?.let {
                    try { setLightSubStyle(LightThemeSubStyle.valueOf(it)) } catch (_: Exception) {}
                }
                if (s.has("accent_color")) updateAccent(Color(s.getInt("accent_color")))
                if (s.has("frosted_enabled")) toggleFrostedGlass(s.getBoolean("frosted_enabled"))
                if (s.has("frosted_opacity")) updateFrostedGlassOpacity(s.getDouble("frosted_opacity").toFloat())
                if (s.has("colorful_player")) {
                    val colorful = s.getBoolean("colorful_player")
                    isColorfulPlayer = colorful
                    managerScope.launch(Dispatchers.IO) {
                        prefs.edit().putBoolean("colorful_player", colorful).apply()
                    }
                }
                if (s.has("animated_background_enabled")) {
                    toggleAnimatedBackground(s.getBoolean("animated_background_enabled"))
                }
                if (s.has("compact_nav_morph_enabled")) {
                    toggleCompactNavMorph(s.getBoolean("compact_nav_morph_enabled"))
                }
                s.optString("music_player_layout").takeIf { it.isNotBlank() }?.let {
                    setMusicPlayerLayout(parseMusicPlayerLayout(it))
                }
                if (s.has("music_player_layouts_enabled")) {
                    toggleMusicPlayerLayouts(s.getBoolean("music_player_layouts_enabled"))
                }
                if (s.has("waveform_seekbar_enabled")) toggleWaveformSeekbar(s.getBoolean("waveform_seekbar_enabled"))
                if (s.has("reactive_glow_enabled")) toggleReactiveGlow(s.getBoolean("reactive_glow_enabled"))
                if (s.has("shake_to_extend_sleep")) toggleShakeToExtend(s.getBoolean("shake_to_extend_sleep"))
                if (s.has("shake_extend_minutes")) setShakeExtendDuration(s.getInt("shake_extend_minutes"))
                s.optString("default_startup_tab").takeIf { it.isNotBlank() }?.let { setStartupTab(it) }
                if (s.has("min_duration_filter_sec")) setMinDurationFilter(s.getInt("min_duration_filter_sec"))
                if (s.has("headset_auto_resume")) toggleHeadsetAutoResume(s.getBoolean("headset_auto_resume"))
                if (s.has("persist_playback_speed")) togglePersistPlaybackSpeed(s.getBoolean("persist_playback_speed"))
                if (s.has("haptics_enabled")) toggleHaptics(s.getBoolean("haptics_enabled"))
                if (s.has("mono_channel_balance")) setMonoChannelBalance(s.getDouble("mono_channel_balance").toFloat())
                s.optString("prof_name").takeIf { it.isNotBlank() }?.let { name ->
                    savePermanentProfile(name, s.optString("prof_email", ""), null)
                }
            }

            root.optJSONArray("playlists")?.let { arr ->
                val restored = mutableListOf<Playlist>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val idsArr = obj.getJSONArray("songIds")
                    val ids = ArrayList<Long>()
                    for (j in 0 until idsArr.length()) ids.add(idsArr.getLong(j))
                    restored.add(
                        Playlist(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            songIds = ids.toImmutableList(),
                            isFolderPinned = obj.optBoolean("isFolder", false),
                            folderName = obj.optString("folderName", null).takeIf { !it.isNullOrBlank() },
                            icon = obj.optString("icon", "📁"),
                            iconColorHex = obj.optLong("iconColorHex", 0xFFF59E0B)
                        )
                    )
                }
                customPlaylists.clear()
                customPlaylists.addAll(restored)
                restored.find { it.name == "Favorites" }?.songIds?.forEach { favoriteSongIdsMap[it] = true }
                savePlaylists()
            }

            val restoredHiddenFolders = root.optJSONArray("hiddenFolders")?.let { arr ->
                val list = ArrayList<String>(arr.length())
                for (i in 0 until arr.length()) list.add(arr.getString(i))
                hiddenFolders.clear()
                hiddenFolders.addAll(list)
                list.toSet()
            }

            val restoredHiddenAudio = root.optJSONArray("hiddenAudioIds")?.let { arr ->
                val list = ArrayList<Long>(arr.length())
                for (i in 0 until arr.length()) list.add(arr.getLong(i))
                hiddenAudioIds.clear()
                hiddenAudioIds.addAll(list)
                list.map { it.toString() }.toSet()
            }

            val restoredBlFolders = root.optJSONArray("shuffleBlacklistFolders")?.let { arr ->
                val list = ArrayList<String>(arr.length())
                for (i in 0 until arr.length()) list.add(arr.getString(i))
                shuffleBlacklistedFolders.clear()
                shuffleBlacklistedFolders.addAll(list)
                list.toSet()
            }

            val restoredBlSongs = root.optJSONArray("shuffleBlacklistSongs")?.let { arr ->
                val list = ArrayList<Long>(arr.length())
                for (i in 0 until arr.length()) list.add(arr.getLong(i))
                shuffleBlacklistedSongIds.clear()
                shuffleBlacklistedSongIds.addAll(list)
                list.map { it.toString() }.toSet()
            }

            val restoredFolderColors = root.optJSONObject("folderColors")?.let { fc ->
                val map = HashMap<String, Long>()
                fc.keys().forEach { key ->
                    val col = fc.getLong(key)
                    folderColors[key] = col
                    map[key] = col
                }
                map
            }

            val restoredStats = root.optJSONObject("songStats")?.let { stats ->
                val map = HashMap<String, Pair<Int, Boolean>>()
                stats.keys().forEach { idKey ->
                    val st = stats.getJSONObject(idKey)
                    val fav = st.optBoolean("isFavorite", false)
                    map[idKey] = st.optInt("playCount", 0) to fav
                    if (fav) idKey.toLongOrNull()?.let { favoriteSongIdsMap[it] = true }
                }
                map
            }

            managerScope.launch(Dispatchers.IO) {
                val editor = prefs.edit()
                restoredHiddenFolders?.let { editor.putStringSet("hidden_folders", it) }
                restoredHiddenAudio?.let { editor.putStringSet("hidden_audio", it) }
                restoredBlFolders?.let { editor.putStringSet("shuffle_blacklist_folders", it) }
                restoredBlSongs?.let { editor.putStringSet("shuffle_blacklist_songs", it) }
                restoredFolderColors?.forEach { (k, v) -> editor.putLong("folder_color_$k", v) }
                restoredStats?.forEach { (idKey, pair) ->
                    editor.putInt("play_count_$idKey", pair.first)
                    editor.putBoolean("fav_$idKey", pair.second)
                }
                editor.apply()
            }

            root.optJSONObject("artists")?.let { a ->
                ArtistDataManager.init(context)
                a.optJSONObject("aliases")?.let { al ->
                    ArtistDataManager.artistAliases.clear()
                    al.keys().forEach { k -> ArtistDataManager.artistAliases[k] = al.getString(k) }
                }
                a.optJSONArray("pinned")?.let { pin ->
                    ArtistDataManager.pinnedArtists.clear()
                    for (i in 0 until pin.length()) ArtistDataManager.pinnedArtists.add(pin.getString(i))
                }
                a.optJSONArray("hidden")?.let { hid ->
                    ArtistDataManager.hiddenArtists.clear()
                    for (i in 0 until hid.length()) ArtistDataManager.hiddenArtists.add(hid.getString(i))
                }
                a.optJSONArray("custom")?.let { cus ->
                    ArtistDataManager.manuallyCreatedArtists.clear()
                    for (i in 0 until cus.length()) ArtistDataManager.manuallyCreatedArtists.add(cus.getString(i))
                }
                if (a.has("minSongs")) ArtistDataManager.minSongsForArtist = a.getInt("minSongs").coerceIn(1, 20)
                if (a.has("groupOthers")) ArtistDataManager.groupSmallArtistsIntoOthers = a.getBoolean("groupOthers")
                a.optJSONArray("delimiters")?.let { d ->
                    ArtistDataManager.splitDelimiters.clear()
                    for (i in 0 until d.length()) ArtistDataManager.splitDelimiters.add(d.getString(i))
                }
                a.optJSONArray("protectedArtists")?.let { p ->
                    ArtistDataManager.protectedArtists.clear()
                    for (i in 0 until p.length()) ArtistDataManager.protectedArtists.add(p.getString(i))
                }
                ArtistDataManager.saveData()
            }

            scanStorage(forceRefresh = true)
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
            false
        }
    }

    fun getCachedAlbumArt(songId: Long): Bitmap? {
        val bmp = memoryCache.get(songId)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun hasConfirmedNoAlbumArt(songId: Long): Boolean = songId in noArtSongIds

    fun getAlbumArtUri(song: Song): Uri? {
        if (song.customCoverPath != null && File(song.customCoverPath).exists()) {
            return Uri.fromFile(File(song.customCoverPath))
        }
        return song.uri
    }

    // Ultra-Fast Hardware-Safe Track-Exclusive Artwork Decoder (Negative-Cached + Bounded Concurrency)
    suspend fun loadAlbumArtAsync(song: Song): Bitmap? = withContext(Dispatchers.IO) {
        val cached = memoryCache.get(song.id)
        if (cached != null && !cached.isRecycled) return@withContext cached
        if (song.customCoverPath == null && song.id in noArtSongIds) return@withContext null

        artDecodeSemaphore.withPermit {
            val rechecked = memoryCache.get(song.id)
            if (rechecked != null && !rechecked.isRecycled) return@withPermit rechecked
            if (song.customCoverPath == null && song.id in noArtSongIds) return@withPermit null

            var resultBitmap: Bitmap? = null
            val targetSizePx = 256

            if (song.customCoverPath != null) {
                val file = File(song.customCoverPath)
                if (file.exists()) {
                    try {
                        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)

                        var inSample = 1
                        while ((boundsOpts.outWidth / (inSample * 2)) >= targetSizePx &&
                            (boundsOpts.outHeight / (inSample * 2)) >= targetSizePx
                        ) {
                            inSample *= 2
                        }

                        val decodeOpts = BitmapFactory.Options().apply {
                            inSampleSize = inSample.coerceAtLeast(1)
                            inPreferredConfig = Bitmap.Config.RGB_565
                            inDither = true
                        }
                        resultBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    }
                }
            }

            var uriReadSucceeded = false
            if (resultBitmap == null) {
                var retriever: MediaMetadataRetriever? = null
                try {
                    retriever = MediaMetadataRetriever()
                    retriever.setDataSource(context, song.uri)
                    uriReadSucceeded = true
                    val rawBytes = retriever.embeddedPicture
                    if (rawBytes != null && rawBytes.isNotEmpty()) {
                        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)

                        var inSample = 1
                        while ((boundsOpts.outWidth / (inSample * 2)) >= targetSizePx &&
                            (boundsOpts.outHeight / (inSample * 2)) >= targetSizePx
                        ) {
                            inSample *= 2
                        }

                        val decodeOpts = BitmapFactory.Options().apply {
                            inSampleSize = inSample.coerceAtLeast(1)
                            inPreferredConfig = Bitmap.Config.RGB_565
                            inDither = true
                        }
                        resultBitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                } finally {
                    try { retriever?.release() } catch (_: Exception) {}
                }
            }

            // Only fall back to file path when the ContentResolver URI source failed
            if (resultBitmap == null && !uriReadSucceeded && song.path.isNotBlank()) {
                val localFile = File(song.path)
                if (localFile.exists() && localFile.canRead()) {
                    var retriever: MediaMetadataRetriever? = null
                    try {
                        retriever = MediaMetadataRetriever()
                        retriever.setDataSource(localFile.absolutePath)
                        val rawBytes = retriever.embeddedPicture
                        if (rawBytes != null && rawBytes.isNotEmpty()) {
                            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)

                            var inSample = 1
                            while ((boundsOpts.outWidth / (inSample * 2)) >= targetSizePx &&
                                (boundsOpts.outHeight / (inSample * 2)) >= targetSizePx
                            ) {
                                inSample *= 2
                            }

                            val decodeOpts = BitmapFactory.Options().apply {
                                inSampleSize = inSample.coerceAtLeast(1)
                                inPreferredConfig = Bitmap.Config.RGB_565
                                inDither = true
                            }
                            resultBitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                    } finally {
                        try { retriever?.release() } catch (_: Exception) {}
                    }
                }
            }

            val finalBmp = resultBitmap
            if (finalBmp != null && !finalBmp.isRecycled) {
                noArtSongIds.remove(song.id)
                memoryCache.put(song.id, finalBmp)
                finalBmp
            } else {
                if (noArtSongIds.size < MAX_NEGATIVE_ART_CACHE) {
                    noArtSongIds.add(song.id)
                }
                null
            }
        }
    }

    fun updateNotification() {
        if (isReleased) return
        MelovishWidgetStore.syncFromManager(context, this)

        val song = currentSong ?: return
        val session = mediaSession ?: return

        // Single-dispatch path: let MediaPlaybackService handle active foreground/notification updates
        if (MediaPlaybackService.syncNotificationFromManager(context, this)) {
            return
        }

        // Direct fallback only when paused and service is not currently running
        val art = getCachedAlbumArt(song.id)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val prevIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, MediaPlaybackService::class.java).apply { action = MediaPlaybackService.ACTION_PREV },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val playPauseIntent = PendingIntent.getService(
            context,
            2,
            Intent(context, MediaPlaybackService::class.java).apply {
                action = if (isPlaying) MediaPlaybackService.ACTION_PAUSE else MediaPlaybackService.ACTION_PLAY
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val nextIntent = PendingIntent.getService(
            context,
            3,
            Intent(context, MediaPlaybackService::class.java).apply { action = MediaPlaybackService.ACTION_NEXT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseTitle = if (isPlaying) "Pause" else "Play"

        val mediaStyle = MediaStyleNotificationHelper.MediaStyle(session)
            .setShowActionsInCompactView(0, 1, 2)

        val builder = NotificationCompat.Builder(context, MediaPlaybackService.NOTIF_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(song.title)
            .setContentText(if (song.artist.isNotBlank()) song.artist else "Unknown Artist")
            .setSubText(song.album)
            .setContentIntent(contentPendingIntent)
            .setStyle(mediaStyle)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOngoing(isPlaying)
            .addAction(android.R.drawable.ic_media_previous, "Previous", prevIntent)
            .addAction(playPauseIcon, playPauseTitle, playPauseIntent)
            .addAction(android.R.drawable.ic_media_next, "Next", nextIntent)

        if (art != null && !art.isRecycled) {
            builder.setLargeIcon(art)
        }

        try {
            notificationManager.notify(MediaPlaybackService.NOTIF_ID, builder.build())
        } catch (e: SecurityException) {
            if (BuildConfig.DEBUG) e.printStackTrace()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) e.printStackTrace()
        }
    }

    private fun loadPreferences() {
        hiddenFolders.clear()
        hiddenFolders.addAll(prefs.getStringSet("hidden_folders", emptySet()) ?: emptySet())
        hiddenAudioIds.clear()
        hiddenAudioIds.addAll(
            prefs.getStringSet("hidden_audio", emptySet())?.mapNotNull { it.toLongOrNull() } ?: emptyList()
        )
        shuffleBlacklistedFolders.clear()
        shuffleBlacklistedFolders.addAll(prefs.getStringSet("shuffle_blacklist_folders", emptySet()) ?: emptySet())
        shuffleBlacklistedSongIds.clear()
        shuffleBlacklistedSongIds.addAll(
            prefs.getStringSet("shuffle_blacklist_songs", emptySet())?.mapNotNull { it.toLongOrNull() } ?: emptyList()
        )

        // Preload custom folder colors, filtered sorts & saved favorite IDs once (O(1) memory reads)
        folderColors.clear()
        filteredSortOrders.clear()
        favoriteSongIdsMap.clear()
        try {
            val allEntries = prefs.all
            for ((key, value) in allEntries) {
                if (key.startsWith("folder_color_") && value is Long) {
                    val folderName = key.removePrefix("folder_color_")
                    if (folderName.isNotEmpty()) {
                        folderColors[folderName] = value
                    }
                } else if (key.startsWith("filtered_sort_") && value is String) {
                    val colKey = key.removePrefix("filtered_sort_")
                    if (colKey.isNotEmpty()) {
                        filteredSortOrders[colKey] = value
                    }
                } else if (key.startsWith("fav_") && value == true) {
                    key.removePrefix("fav_").toLongOrNull()?.let { sid ->
                        favoriteSongIdsMap[sid] = true
                    }
                }
            }
        } catch (_: Exception) {}

        val plJson = prefs.getString("custom_playlists", null)
        customPlaylists.clear()
        if (plJson != null) {
            try {
                val arr = JSONArray(plJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    val name = obj.getString("name")
                    val isFolder = obj.optBoolean("isFolder", false)
                    val folderName = obj.optString("folderName", null)
                    val icon = obj.optString("icon", "📁")
                    val iconColorHex = obj.optLong("iconColorHex", 0xFFF59E0B)
                    val idsArr = obj.getJSONArray("songIds")
                    val songIds = ArrayList<Long>()
                    for (j in 0 until idsArr.length()) {
                        songIds.add(idsArr.getLong(j))
                    }
                    customPlaylists.add(
                        Playlist(
                            id = id,
                            name = name,
                            songIds = songIds.toImmutableList(),
                            isFolderPinned = isFolder,
                            folderName = folderName,
                            icon = icon,
                            iconColorHex = iconColorHex
                        )
                    )
                    if (name == "Favorites") {
                        songIds.forEach { sid -> favoriteSongIdsMap[sid] = true }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        stopPositionTracker()
        sleepTimerJob?.cancel()
        fadeJob?.cancel()
        callEndMonitorJob?.cancel()
        outputSwitchJob?.cancel()
        mediaStoreObserverDebounceJob?.cancel()
        playSongPrepareJob?.cancel()
        hideAudioSyncJob?.cancel()
        savePositionJob?.cancel()
        glassOpacitySaveJob?.cancel()
        eqBandSaveJob?.cancel()
        bassBoostSaveJob?.cancel()
        virtualizerSaveJob?.cancel()
        volumeBoostSaveJob?.cancel()
        monoBalanceSaveJob?.cancel()
        playbackSpeedSaveJob?.cancel()
        unregisterShakeSensor()
        AudioEffectsManager.onPlaybackSpeedChangeRequested = null
        ListeningStatsManager.onPlaybackStateChanged(false)
        mainHandler.removeCallbacksAndMessages(null)

        if (isContentObserverRegistered) {
            try { context.contentResolver.unregisterContentObserver(mediaStoreObserver) } catch (_: Exception) {}
            isContentObserverRegistered = false
        }
        if (isAudioDeviceCallbackRegistered) {
            try { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) } catch (_: Exception) {}
            isAudioDeviceCallbackRegistered = false
        }
        mediaActionReceiver?.let { receiver ->
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
            mediaActionReceiver = null
        }

        releaseAudioEffects()
        abandonAppAudioFocus()
        try { mediaSession?.release() } catch (_: Exception) {}
        mediaSession = null
        try { player.release() } catch (_: Exception) {}

        detachActivity()
        memoryCache.evictAll()
        if (activeInstance === this) {
            activeInstance = null
        }
        managerScope.cancel()
    }
}

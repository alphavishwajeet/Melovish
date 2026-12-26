package com.melovish.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.MediaStyleNotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@UnstableApi
class MediaPlaybackService : MediaSessionService() {

    companion object {
        const val NOTIF_CHANNEL_ID = "melovish_playback_channel_v2"
        const val NOTIF_ID = 1001
        const val ACTION_PLAY = "com.melovish.player.ACTION_PLAY"
        const val ACTION_PAUSE = "com.melovish.player.ACTION_PAUSE"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.melovish.player.ACTION_TOGGLE_PLAY_PAUSE"
        const val ACTION_NEXT = "com.melovish.player.ACTION_NEXT"
        const val ACTION_PREV = "com.melovish.player.ACTION_PREV"
        const val ACTION_TOGGLE_FAVORITE = "com.melovish.player.ACTION_TOGGLE_FAVORITE"
        const val ACTION_TOGGLE_SHUFFLE = "com.melovish.player.ACTION_TOGGLE_SHUFFLE"
        const val ACTION_TOGGLE_REPEAT = "com.melovish.player.ACTION_TOGGLE_REPEAT"
        const val ACTION_PLAY_TRACK = "com.melovish.player.ACTION_PLAY_TRACK"
        const val ACTION_VOLUME_UP = "com.melovish.player.ACTION_VOLUME_UP"
        const val ACTION_VOLUME_DOWN = "com.melovish.player.ACTION_VOLUME_DOWN"
        const val EXTRA_SONG_ID = "com.melovish.player.EXTRA_SONG_ID"

        private val WIDGET_MEDIA_ACTIONS = setOf(
            ACTION_PLAY,
            ACTION_PAUSE,
            ACTION_TOGGLE_PLAY_PAUSE,
            ACTION_NEXT,
            ACTION_PREV,
            ACTION_TOGGLE_FAVORITE,
            ACTION_TOGGLE_SHUFFLE,
            ACTION_TOGGLE_REPEAT,
            ACTION_PLAY_TRACK
        )

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        private var activeService: MediaPlaybackService? = null

        fun start(context: Context) {
            val running = activeService
            val manager = MusicManager.activeInstance
            if (running != null && isServiceRunning && manager != null && manager.currentSong != null) {
                running.startForegroundNotification(manager, forceStartForeground = !running.isForegroundActive)
                return
            }

            try {
                val appContext = context.applicationContext
                val intent = Intent(appContext, MediaPlaybackService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appContext.startForegroundService(intent)
                } else {
                    appContext.startService(intent)
                }
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) e.printStackTrace()
            }
        }

        /**
         * Single-dispatch notification updater called by MusicManager.
         * Returns true if the active service handled promotion/update directly without extra Intent IPC.
         */
        fun syncNotificationFromManager(context: Context, manager: MusicManager): Boolean {
            val running = activeService
            if (running != null && isServiceRunning) {
                running.startForegroundNotification(
                    manager = manager,
                    forceStartForeground = manager.isPlaying && !running.isForegroundActive
                )
                return true
            }
            if (manager.isPlaying) {
                start(context)
                return true
            }
            return false
        }
    }

    private var musicManager: MusicManager? = null
    private var isForegroundActive: Boolean = false
    private var coldStartActionJob: Job? = null
    private var cachedNotificationManager: NotificationManager? = null
    private var cachedAudioManager: AudioManager? = null

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        activeService = this
        cachedNotificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        cachedAudioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        createNotificationChannel()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        if (musicManager == null) {
            musicManager = MusicManager.activeInstance ?: MusicManager(applicationContext)
        }
        return musicManager?.mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        val manager = musicManager ?: MusicManager.activeInstance ?: MusicManager(applicationContext).also {
            musicManager = it
        }

        // Guard Android 14/15 system null-intent restarts after process death:
        // never call startForeground() when nothing is playing.
        if (intent == null) {
            if (manager.currentSong != null && (manager.isPlaying || manager.isAlwaysPlay)) {
                startForegroundNotification(manager, forceStartForeground = !isForegroundActive)
                return START_STICKY
            }
            stopSelf()
            return START_NOT_STICKY
        }

        val action = intent.action
        val extraSongId = intent.getLongExtra(EXTRA_SONG_ID, -1L)

        // Volume adjustments work immediately even before playback starts
        if (action == ACTION_VOLUME_UP || action == ACTION_VOLUME_DOWN) {
            adjustMusicVolume(raise = action == ACTION_VOLUME_UP)
            MelovishWidgetStore.syncFromManager(applicationContext, manager)
            if (manager.currentSong != null) {
                startForegroundNotification(manager, forceStartForeground = !isForegroundActive)
                return if (manager.isPlaying || manager.isAlwaysPlay) START_STICKY else START_NOT_STICKY
            } else {
                if (!isForegroundActive) {
                    if (promoteToForegroundSafely(buildFallbackNotification())) {
                        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
                    }
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }

        val isWidgetMediaCommand = action != null && action in WIDGET_MEDIA_ACTIONS

        // Cold-start path (after phone reboot or app swipe-kill):
        // Promote immediately for Android 8-15 compliance, wait for cache, then execute 1-tap play.
        if (isWidgetMediaCommand && (manager.currentSong == null || manager.allSongs.isEmpty())) {
            if (!isForegroundActive) {
                if (promoteToForegroundSafely(buildFallbackNotification())) {
                    isForegroundActive = true
                }
            }
            coldStartActionJob?.cancel()
            coldStartActionJob = manager.managerScope.launch {
                var waitedMs = 0L
                while (isActive && manager.allSongs.isEmpty() && waitedMs < 4000L) {
                    delay(40L)
                    waitedMs += 40L
                }

                if (manager.allSongs.isEmpty()) {
                    MelovishWidgetStore.requestAllWidgetsRefresh(applicationContext)
                    isForegroundActive = false
                    try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
                    stopSelf()
                    return@launch
                }

                executeCommand(manager, action, extraSongId)
                delay(120L)
                startForegroundNotification(manager, forceStartForeground = manager.isPlaying || manager.isAlwaysPlay)
                MelovishWidgetStore.syncFromManager(applicationContext, manager)
            }
            return START_NOT_STICKY
        }

        if (action != null) {
            executeCommand(manager, action, extraSongId)
        }

        startForegroundNotification(
            manager = manager,
            forceStartForeground = !isForegroundActive && (manager.isPlaying || manager.isAlwaysPlay || action == null)
        )
        return if (manager.isPlaying || manager.isAlwaysPlay) START_STICKY else START_NOT_STICKY
    }

    private fun executeCommand(manager: MusicManager, action: String?, extraSongId: Long) {
        when (action) {
            ACTION_PLAY -> {
                if (MelovishWidgetPresetStore.consumeAndPlayPendingSource(applicationContext, manager)) {
                    return
                }
                if (manager.currentSong == null) {
                    manager.resumeLastPlayed()
                } else if (!manager.isPlaying) {
                    manager.togglePlayPause()
                }
            }
            ACTION_PAUSE -> {
                if (manager.isPlaying) manager.togglePlayPause()
            }
            ACTION_TOGGLE_PLAY_PAUSE -> {
                if (MelovishWidgetPresetStore.consumeAndPlayPendingSource(applicationContext, manager)) {
                    return
                }
                if (manager.currentSong == null) {
                    manager.resumeLastPlayed()
                } else {
                    manager.togglePlayPause()
                }
            }
            ACTION_NEXT -> {
                if (manager.currentSong == null) {
                    manager.resumeLastPlayed(indexOffset = 1)
                } else {
                    manager.playNext()
                }
            }
            ACTION_PREV -> {
                if (manager.currentSong == null) {
                    manager.resumeLastPlayed(indexOffset = -1)
                } else {
                    manager.playPrevious()
                }
            }
            ACTION_TOGGLE_FAVORITE -> {
                val target = manager.currentSong
                    ?: manager.allSongs.find { it.id == MelovishWidgetStore.loadSnapshot(applicationContext).songId }
                if (target != null) {
                    manager.toggleFavorite(target)
                }
            }
            ACTION_TOGGLE_SHUFFLE -> manager.toggleShuffle()
            ACTION_TOGGLE_REPEAT -> manager.toggleRepeat()
            ACTION_PLAY_TRACK -> {
                if (extraSongId > 0L) {
                    val target = manager.playbackQueue.find { it.id == extraSongId }
                        ?: manager.allSongs.find { it.id == extraSongId }
                    if (target != null) {
                        val queue = when {
                            manager.playbackQueue.any { it.id == extraSongId } -> manager.playbackQueue.toList()
                            manager.isSongFavorite(extraSongId) -> manager.allSongs.filter { manager.isSongFavorite(it.id) }.ifEmpty { listOf(target) }
                            else -> manager.getSortedSongs().ifEmpty { listOf(target) }
                        }
                        manager.playSong(target, queue, manager.currentSectionName)
                    } else if (manager.currentSong == null) {
                        manager.resumeLastPlayed()
                    }
                }
            }
        }
    }

    private fun adjustMusicVolume(raise: Boolean) {
        try {
            val am = cachedAudioManager ?: (getSystemService(Context.AUDIO_SERVICE) as? AudioManager) ?: return
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                0
            )
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f)
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
            musicManager?.currentVolume = (cur / max).coerceIn(0f, 1f)
        } catch (_: Exception) {}
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val manager = musicManager ?: MusicManager.activeInstance
        if (manager != null) {
            if (manager.isAlwaysPlay && manager.currentSong != null && manager.isPlaying) {
                startForegroundNotification(manager, forceStartForeground = true)
                return
            } else {
                try {
                    if (manager.player.isPlaying) {
                        manager.player.pause()
                    }
                    manager.isPlaying = false
                } catch (_: Exception) {}
                MelovishWidgetStore.syncFromManager(applicationContext, manager)
                isForegroundActive = false
                try {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } catch (_: Exception) {}
                stopSelf()
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    fun startForegroundNotification(
        manager: MusicManager,
        forceStartForeground: Boolean = true
    ) {
        val song = manager.currentSong
        val session = manager.mediaSession

        if (song == null || session == null) {
            if (forceStartForeground && !isForegroundActive) {
                promoteToForegroundSafely(buildFallbackNotification())
            }
            isForegroundActive = false
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: Exception) {}
            stopSelf()
            return
        }

        val notification = buildPlaybackNotification(manager, song, session)

        if (manager.isPlaying || manager.isAlwaysPlay) {
            if (!isForegroundActive || forceStartForeground) {
                val promoted = promoteToForegroundSafely(notification)
                if (promoted) {
                    isForegroundActive = true
                } else {
                    postNotificationSafely(notification)
                }
            } else {
                postNotificationSafely(notification)
            }
        } else {
            if (forceStartForeground && !isForegroundActive) {
                // Fulfill startForegroundService() contract first, then immediately detach so user can swipe away paused notification.
                if (promoteToForegroundSafely(notification)) {
                    try {
                        stopForeground(STOP_FOREGROUND_DETACH)
                    } catch (_: Exception) {}
                }
                isForegroundActive = false
                postNotificationSafely(notification)
            } else {
                if (isForegroundActive) {
                    try {
                        stopForeground(STOP_FOREGROUND_DETACH)
                    } catch (_: Exception) {}
                    isForegroundActive = false
                }
                postNotificationSafely(notification)
            }
        }
    }

    private fun buildPlaybackNotification(
        manager: MusicManager,
        song: Song,
        session: MediaSession
    ): Notification {
        val art = manager.getCachedAlbumArt(song.id)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val prevIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MediaPlaybackService::class.java).apply { action = ACTION_PREV },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val playPauseIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, MediaPlaybackService::class.java).apply {
                action = if (manager.isPlaying) ACTION_PAUSE else ACTION_PLAY
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val nextIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, MediaPlaybackService::class.java).apply { action = ACTION_NEXT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val playPauseIcon = if (manager.isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val playPauseTitle = if (manager.isPlaying) "Pause" else "Play"

        val mediaStyle = MediaStyleNotificationHelper.MediaStyle(session)
            .setShowActionsInCompactView(0, 1, 2)

        val builder = NotificationCompat.Builder(this, NOTIF_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(song.title)
            .setContentText(if (song.artist.isNotBlank()) song.artist else "Unknown Artist")
            .setSubText(song.album)
            .setContentIntent(contentPendingIntent)
            .setStyle(mediaStyle)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOngoing(manager.isPlaying)
            .addAction(android.R.drawable.ic_media_previous, "Previous", prevIntent)
            .addAction(playPauseIcon, playPauseTitle, playPauseIntent)
            .addAction(android.R.drawable.ic_media_next, "Next", nextIntent)

        if (art != null && !art.isRecycled) {
            builder.setLargeIcon(art)
        }

        return builder.build()
    }

    private fun buildFallbackNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, NOTIF_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Melovish")
            .setContentText("Starting audio playback...")
            .setContentIntent(contentPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOngoing(false)
            .build()
    }

    private fun promoteToForegroundSafely(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
            true
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) e.printStackTrace()
            false
        }
    }

    private fun postNotificationSafely(notification: Notification) {
        try {
            val nm = cachedNotificationManager ?: (getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
            nm?.notify(NOTIF_ID, notification)
        } catch (e: SecurityException) {
            if (BuildConfig.DEBUG) e.printStackTrace()
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) e.printStackTrace()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIF_CHANNEL_ID,
                "Playback Controls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Music playback controls and lockscreen carousel"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            val manager = cachedNotificationManager ?: getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        coldStartActionJob?.cancel()
        coldStartActionJob = null
        if (activeService === this) {
            activeService = null
        }
        isServiceRunning = false
        isForegroundActive = false
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        super.onDestroy()
    }
}

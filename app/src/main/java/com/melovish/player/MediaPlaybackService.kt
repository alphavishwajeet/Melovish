package com.melovish.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.MediaStyleNotificationHelper

@UnstableApi
class MediaPlaybackService : MediaSessionService() {

    companion object {
        const val NOTIF_CHANNEL_ID = "melovish_playback_channel_v2"
        const val NOTIF_ID = 1001
        const val ACTION_PLAY = "com.melovish.player.ACTION_PLAY"
        const val ACTION_PAUSE = "com.melovish.player.ACTION_PAUSE"
        const val ACTION_NEXT = "com.melovish.player.ACTION_NEXT"
        const val ACTION_PREV = "com.melovish.player.ACTION_PREV"

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        fun start(context: Context) {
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
    }

    private var musicManager: MusicManager? = null
    private var isForegroundActive: Boolean = false

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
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

        when (intent?.action) {
            ACTION_PLAY -> if (!manager.isPlaying) manager.togglePlayPause()
            ACTION_PAUSE -> if (manager.isPlaying) manager.togglePlayPause()
            ACTION_NEXT -> manager.playNext()
            ACTION_PREV -> manager.playPrevious()
        }

        startForegroundNotification(manager, forceStartForeground = !isForegroundActive)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val manager = musicManager ?: MusicManager.activeInstance
        if (manager != null) {
            if (manager.isAlwaysPlay && manager.currentSong != null && manager.isPlaying) {
                // "Always play": keep foreground media service alive (stopWithTask="false" in Manifest)
                startForegroundNotification(manager, forceStartForeground = true)
                return
            } else {
                // Standard behavior: pause playback, clear notification, and shut down service cleanly
                try {
                    if (manager.player.isPlaying) {
                        manager.player.pause()
                    }
                    manager.isPlaying = false
                } catch (_: Exception) {}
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
            // Satisfy Android 8+ startForegroundService() contract even if state is empty, then stop cleanly
            if (forceStartForeground) {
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

        if (manager.isPlaying || manager.isAlwaysPlay || forceStartForeground) {
            val promoted = promoteToForegroundSafely(notification)
            if (promoted) {
                isForegroundActive = true
                // If paused (and not Always Play), detach foreground after promoting so notification is swipeable
                if (!manager.isPlaying && !manager.isAlwaysPlay) {
                    try {
                        stopForeground(STOP_FOREGROUND_DETACH)
                        isForegroundActive = false
                    } catch (_: Exception) {}
                    postNotificationSafely(notification)
                }
            } else {
                postNotificationSafely(notification)
            }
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
            .setContentText("Preparing audio playback...")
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
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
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
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        isForegroundActive = false
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        super.onDestroy()
    }
}

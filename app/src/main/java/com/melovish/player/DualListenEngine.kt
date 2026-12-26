package com.melovish.player

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Always-active real-time PCM L/R channel router & mono mixer with click-free gain ramping.
 * Shared by DualListenEngine (Friend Mode) and MusicManager (Mono Audio L/R balance).
 */
@UnstableApi
class StereoPanAudioProcessor(
    initialMixToMono: Boolean = false,
    initialLeftGain: Float = 1f,
    initialRightGain: Float = 1f
) : BaseAudioProcessor() {

    companion object {
        private const val RAMP_STEP = 1f / 64f
    }

    @Volatile
    var mixToMono: Boolean = initialMixToMono

    @Volatile
    var leftGain: Float = initialLeftGain.coerceIn(0f, 1f)

    @Volatile
    var rightGain: Float = initialRightGain.coerceIn(0f, 1f)

    private var currentLeftGain: Float = leftGain
    private var currentRightGain: Float = rightGain

    fun setChannelRouting(mono: Boolean, left: Float, right: Float) {
        mixToMono = mono
        leftGain = left.coerceIn(0f, 1f)
        rightGain = right.coerceIn(0f, 1f)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        val channels = inputAudioFormat.channelCount
        if (channels != 1 && channels != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        // Always output 2-channel stereo so isActive() remains true and mono tracks can pan strictly L or R
        return AudioProcessor.AudioFormat(
            inputAudioFormat.sampleRate,
            2,
            encoding
        )
    }

    override fun onFlush() {
        currentLeftGain = leftGain
        currentRightGain = rightGain
    }

    override fun onReset() {
        currentLeftGain = leftGain
        currentRightGain = rightGain
    }

    private fun stepGain(current: Float, target: Float): Float {
        val diff = target - current
        return if (abs(diff) <= RAMP_STEP) target else current + if (diff > 0f) RAMP_STEP else -RAMP_STEP
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        var position = inputBuffer.position()
        val limit = inputBuffer.limit()
        val inputChannels = inputAudioFormat.channelCount
        val encoding = inputAudioFormat.encoding
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameCount = (limit - position) / (inputChannels * bytesPerSample)
        if (frameCount <= 0) return

        val outputSize = frameCount * 2 * bytesPerSample
        val out = replaceOutputBuffer(outputSize)

        val mono = mixToMono
        val targetL = leftGain
        val targetR = rightGain
        var curL = currentLeftGain
        var curR = currentRightGain
        val needsRamp = (curL != targetL) || (curR != targetR)

        if (encoding == C.ENCODING_PCM_16BIT) {
            if (inputChannels == 2) {
                if (!needsRamp) {
                    while (position + 4 <= limit) {
                        val rawL = inputBuffer.getShort(position).toFloat()
                        val rawR = inputBuffer.getShort(position + 2).toFloat()
                        val srcL: Float
                        val srcR: Float
                        if (mono) {
                            val m = (rawL + rawR) * 0.5f
                            srcL = m
                            srcR = m
                        } else {
                            srcL = rawL
                            srcR = rawR
                        }
                        val outL = (srcL * targetL).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        val outR = (srcR * targetR).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        out.putShort(outL)
                        out.putShort(outR)
                        position += 4
                    }
                } else {
                    while (position + 4 <= limit) {
                        curL = stepGain(curL, targetL)
                        curR = stepGain(curR, targetR)
                        val rawL = inputBuffer.getShort(position).toFloat()
                        val rawR = inputBuffer.getShort(position + 2).toFloat()
                        val srcL: Float
                        val srcR: Float
                        if (mono) {
                            val m = (rawL + rawR) * 0.5f
                            srcL = m
                            srcR = m
                        } else {
                            srcL = rawL
                            srcR = rawR
                        }
                        val outL = (srcL * curL).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        val outR = (srcR * curR).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        out.putShort(outL)
                        out.putShort(outR)
                        position += 4
                    }
                }
            } else {
                if (!needsRamp) {
                    while (position + 2 <= limit) {
                        val m = inputBuffer.getShort(position).toFloat()
                        val outL = (m * targetL).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        val outR = (m * targetR).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        out.putShort(outL)
                        out.putShort(outR)
                        position += 2
                    }
                } else {
                    while (position + 2 <= limit) {
                        curL = stepGain(curL, targetL)
                        curR = stepGain(curR, targetR)
                        val m = inputBuffer.getShort(position).toFloat()
                        val outL = (m * curL).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        val outR = (m * curR).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        out.putShort(outL)
                        out.putShort(outR)
                        position += 2
                    }
                }
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            if (inputChannels == 2) {
                if (!needsRamp) {
                    while (position + 8 <= limit) {
                        val rawL = inputBuffer.getFloat(position).let { if (it.isFinite()) it else 0f }
                        val rawR = inputBuffer.getFloat(position + 4).let { if (it.isFinite()) it else 0f }
                        val srcL: Float
                        val srcR: Float
                        if (mono) {
                            val m = (rawL + rawR) * 0.5f
                            srcL = m
                            srcR = m
                        } else {
                            srcL = rawL
                            srcR = rawR
                        }
                        out.putFloat((srcL * targetL).coerceIn(-1f, 1f))
                        out.putFloat((srcR * targetR).coerceIn(-1f, 1f))
                        position += 8
                    }
                } else {
                    while (position + 8 <= limit) {
                        curL = stepGain(curL, targetL)
                        curR = stepGain(curR, targetR)
                        val rawL = inputBuffer.getFloat(position).let { if (it.isFinite()) it else 0f }
                        val rawR = inputBuffer.getFloat(position + 4).let { if (it.isFinite()) it else 0f }
                        val srcL: Float
                        val srcR: Float
                        if (mono) {
                            val m = (rawL + rawR) * 0.5f
                            srcL = m
                            srcR = m
                        } else {
                            srcL = rawL
                            srcR = rawR
                        }
                        out.putFloat((srcL * curL).coerceIn(-1f, 1f))
                        out.putFloat((srcR * curR).coerceIn(-1f, 1f))
                        position += 8
                    }
                }
            } else {
                if (!needsRamp) {
                    while (position + 4 <= limit) {
                        val m = inputBuffer.getFloat(position).let { if (it.isFinite()) it else 0f }
                        out.putFloat((m * targetL).coerceIn(-1f, 1f))
                        out.putFloat((m * targetR).coerceIn(-1f, 1f))
                        position += 4
                    }
                } else {
                    while (position + 4 <= limit) {
                        curL = stepGain(curL, targetL)
                        curR = stepGain(curR, targetR)
                        val m = inputBuffer.getFloat(position).let { if (it.isFinite()) it else 0f }
                        out.putFloat((m * curL).coerceIn(-1f, 1f))
                        out.putFloat((m * curR).coerceIn(-1f, 1f))
                        position += 4
                    }
                }
            }
        }

        currentLeftGain = curL
        currentRightGain = curR
        inputBuffer.position(position)
        out.flip()
    }
}

enum class EarbudChannel {
    LEFT, RIGHT
}

@UnstableApi
class DualDeckController(
    context: Context,
    initialChannel: EarbudChannel,
    private val engineScope: CoroutineScope? = null,
    private val onPlaybackStateChanged: ((Boolean) -> Unit)? = null
) {
    companion object {
        private const val MAX_CONSECUTIVE_ERRORS = 5
        private const val LARGE_QUEUE_ASYNC_THRESHOLD = 150
    }

    private val stereoPanProcessor = StereoPanAudioProcessor(
        initialMixToMono = true,
        initialLeftGain = if (initialChannel == EarbudChannel.LEFT) 1f else 0f,
        initialRightGain = if (initialChannel == EarbudChannel.RIGHT) 1f else 0f
    )

    var channel by mutableStateOf(initialChannel)
        private set

    var currentSong by mutableStateOf<Song?>(null)
    var sourceLabel by mutableStateOf("Tap Pick Music")
    var isPlaying by mutableStateOf(false)
    var currentPosition by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var volume by mutableFloatStateOf(0.85f)
    var isShuffleOn by mutableStateOf(false)
    var isRepeatOne by mutableStateOf(false)

    val queue = mutableStateListOf<Song>()
    private var originalQueue: List<Song> = emptyList()
    private var duckMultiplier: Float = 1.0f
    private var consecutiveErrors: Int = 0
    private var loadQueueJob: Job? = null
    private var shuffleJob: Job? = null
    @Volatile
    private var isReleased: Boolean = false

    private val renderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean
        ): AudioSink {
            return DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(stereoPanProcessor))
                .setEnableFloatOutput(false)
                .build()
        }
    }

    val player: ExoPlayer = ExoPlayer.Builder(context, renderersFactory)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_NEVER)
                .build(),
            false
        )
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .setHandleAudioBecomingNoisy(true)
        .build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = this@DualDeckController.volume
        }

    init {
        applyPan(initialChannel)
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                if (isReleased) return
                isPlaying = playing
                if (playing) {
                    consecutiveErrors = 0
                }
                onPlaybackStateChanged?.invoke(playing)
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (isReleased) return
                if (state == Player.STATE_READY) {
                    consecutiveErrors = 0
                    if (player.duration > 0L) {
                        duration = player.duration
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (isReleased) return
                val mediaIdLong = mediaItem?.mediaId?.toLongOrNull()
                val uri = mediaItem?.localConfiguration?.uri
                val matched = (if (mediaIdLong != null) queue.find { it.id == mediaIdLong } else null)
                    ?: queue.find { it.uri == uri }
                if (matched != null) {
                    currentSong = matched
                    currentPosition = 0L
                    duration = matched.duration.coerceAtLeast(1L)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isReleased) return
                if (BuildConfig.DEBUG) error.printStackTrace()
                consecutiveErrors++
                if (consecutiveErrors <= MAX_CONSECUTIVE_ERRORS &&
                    queue.size > 1 &&
                    player.hasNextMediaItem()
                ) {
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                } else {
                    consecutiveErrors = 0
                    try { player.pause() } catch (_: Exception) {}
                    isPlaying = false
                    onPlaybackStateChanged?.invoke(false)
                }
            }
        })
    }

    @JvmName("updateChannel")
    fun setChannel(newChannel: EarbudChannel) {
        channel = newChannel
        applyPan(newChannel)
    }

    private fun applyPan(target: EarbudChannel) {
        if (target == EarbudChannel.LEFT) {
            stereoPanProcessor.setChannelRouting(mono = true, left = 1f, right = 0f)
        } else {
            stereoPanProcessor.setChannelRouting(mono = true, left = 0f, right = 1f)
        }
    }

    internal fun setDuckingMultiplier(multiplier: Float) {
        if (isReleased) return
        duckMultiplier = multiplier.coerceIn(0.1f, 1.0f)
        player.volume = (volume * duckMultiplier).coerceIn(0f, 1f)
    }

    private fun buildMediaItem(song: Song): MediaItem {
        return MediaItem.Builder()
            .setUri(song.uri)
            .setMediaId(song.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .build()
            )
            .build()
    }

    fun loadAndPlay(
        songs: List<Song>,
        startSong: Song = songs.first(),
        label: String,
        shuffle: Boolean = false
    ) {
        if (isReleased || songs.isEmpty()) return
        loadQueueJob?.cancel()
        shuffleJob?.cancel()
        consecutiveErrors = 0
        originalQueue = songs.toList()
        isShuffleOn = shuffle
        sourceLabel = label

        val effectiveQueue = if (shuffle && songs.size > 1) {
            val rest = songs.filter { it.id != startSong.id }.shuffled()
            listOf(startSong) + rest
        } else {
            songs.toList()
        }

        val startIdx = effectiveQueue.indexOfFirst { it.id == startSong.id }.coerceAtLeast(0)

        queue.clear()
        queue.addAll(effectiveQueue)
        currentSong = effectiveQueue[startIdx]
        currentPosition = 0L
        duration = effectiveQueue[startIdx].duration.coerceAtLeast(1L)
        isPlaying = true
        onPlaybackStateChanged?.invoke(true)

        val applyToPlayer: (List<MediaItem>) -> Unit = { mediaItems ->
            if (!isReleased) {
                player.setMediaItems(mediaItems, startIdx, 0L)
                player.repeatMode = if (isRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
                player.volume = (volume * duckMultiplier).coerceIn(0f, 1f)
                applyPan(channel)
                player.prepare()
                player.play()
            }
        }

        val scope = engineScope
        if (scope != null && effectiveQueue.size > LARGE_QUEUE_ASYNC_THRESHOLD) {
            loadQueueJob = scope.launch(Dispatchers.Default) {
                val mediaItems = effectiveQueue.map { buildMediaItem(it) }
                withContext(Dispatchers.Main.immediate) {
                    applyToPlayer(mediaItems)
                }
            }
        } else {
            applyToPlayer(effectiveQueue.map { buildMediaItem(it) })
        }
    }

    fun togglePlayPause() {
        if (isReleased || currentSong == null) return
        if (player.isPlaying) {
            player.pause()
            isPlaying = false
            onPlaybackStateChanged?.invoke(false)
        } else {
            onPlaybackStateChanged?.invoke(true)
            player.play()
            isPlaying = true
        }
    }

    fun pause() {
        loadQueueJob?.cancel()
        shuffleJob?.cancel()
        if (!isReleased && player.isPlaying) {
            player.pause()
        }
        isPlaying = false
        onPlaybackStateChanged?.invoke(false)
    }

    fun play() {
        if (!isReleased && currentSong != null && !player.isPlaying) {
            onPlaybackStateChanged?.invoke(true)
            player.play()
            isPlaying = true
        }
    }

    fun playNext() {
        if (isReleased || queue.isEmpty()) return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else {
            player.seekTo(0, 0L)
        }
        val idx = player.currentMediaItemIndex
        if (idx in queue.indices) {
            currentSong = queue[idx]
            currentPosition = 0L
            duration = queue[idx].duration.coerceAtLeast(1L)
        }
    }

    fun playPrevious() {
        if (isReleased || queue.isEmpty()) return
        if (player.currentPosition > 3000L || !player.hasPreviousMediaItem()) {
            player.seekTo(0L)
            currentPosition = 0L
        } else {
            player.seekToPreviousMediaItem()
            val idx = player.currentMediaItemIndex
            if (idx in queue.indices) {
                currentSong = queue[idx]
                currentPosition = 0L
                duration = queue[idx].duration.coerceAtLeast(1L)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        val clamped = positionMs.coerceIn(0L, duration.coerceAtLeast(1L))
        currentPosition = clamped
        player.seekTo(clamped)
    }

    fun updateVolume(newVol: Float) {
        val clamped = newVol.coerceIn(0f, 1f)
        volume = clamped
        if (!isReleased) {
            player.volume = (clamped * duckMultiplier).coerceIn(0f, 1f)
        }
    }

    fun toggleRepeatOne() {
        isRepeatOne = !isRepeatOne
        if (!isReleased) {
            player.repeatMode = if (isRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
        }
    }

    fun toggleShuffle() {
        if (isReleased) return
        val active = currentSong ?: return
        if (queue.size <= 1) {
            isShuffleOn = !isShuffleOn
            return
        }
        shuffleJob?.cancel()
        isShuffleOn = !isShuffleOn
        val newQueue = if (isShuffleOn) {
            val rest = originalQueue.filter { it.id != active.id }.shuffled()
            listOf(active) + rest
        } else {
            if (originalQueue.any { it.id == active.id }) originalQueue else queue.toList()
        }
        val newCurIdx = newQueue.indexOfFirst { it.id == active.id }.coerceAtLeast(0)

        queue.clear()
        queue.addAll(newQueue)

        val applyReorder: (List<MediaItem>, List<MediaItem>) -> Unit = { beforeItems, afterItems ->
            if (!isReleased && currentSong?.id == active.id) {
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
                        if (beforeItems.isNotEmpty()) player.addMediaItems(0, beforeItems)
                        if (afterItems.isNotEmpty()) player.addMediaItems(afterItems)
                    }
                    if (wasPlaying && !player.isPlaying) player.play()
                } catch (_: Exception) {}
            }
        }

        val scope = engineScope
        if (scope != null && newQueue.size > LARGE_QUEUE_ASYNC_THRESHOLD) {
            shuffleJob = scope.launch(Dispatchers.Default) {
                val beforeItems = newQueue.subList(0, newCurIdx).map { buildMediaItem(it) }
                val afterItems = newQueue.subList(newCurIdx + 1, newQueue.size).map { buildMediaItem(it) }
                withContext(Dispatchers.Main.immediate) {
                    applyReorder(beforeItems, afterItems)
                }
            }
        } else {
            val beforeItems = newQueue.subList(0, newCurIdx).map { buildMediaItem(it) }
            val afterItems = newQueue.subList(newCurIdx + 1, newQueue.size).map { buildMediaItem(it) }
            applyReorder(beforeItems, afterItems)
        }
    }

    fun syncPosition() {
        if (!isReleased && player.isPlaying) {
            currentPosition = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0L) duration = player.duration
        }
    }

    fun release() {
        isReleased = true
        loadQueueJob?.cancel()
        loadQueueJob = null
        shuffleJob?.cancel()
        shuffleJob = null
        try {
            player.stop()
            player.release()
        } catch (_: Exception) {}
        isPlaying = false
    }
}

@UnstableApi
object DualListenEngine {
    private val exceptionHandler = CoroutineExceptionHandler { _, t ->
        if (t !is CancellationException && BuildConfig.DEBUG) t.printStackTrace()
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private val mainHandler = Handler(Looper.getMainLooper())

    var topDeck by mutableStateOf<DualDeckController?>(null)
        private set
    var bottomDeck by mutableStateOf<DualDeckController?>(null)
        private set

    var isChannelsSwapped by mutableStateOf(false)
        private set
    var isTopDeckFlipped by mutableStateOf(false)

    private var tickerJob: Job? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var shouldResumeTopAfterFocusLoss: Boolean = false
    private var shouldResumeBottomAfterFocusLoss: Boolean = false
    private var isRestoringFocusPlayback: Boolean = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        mainHandler.post {
            val t = topDeck
            val b = bottomDeck
            if (t == null && b == null) return@post

            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    shouldResumeTopAfterFocusLoss = t?.isPlaying == true || t?.player?.isPlaying == true
                    shouldResumeBottomAfterFocusLoss = b?.isPlaying == true || b?.player?.isPlaying == true
                    t?.pause()
                    b?.pause()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    t?.setDuckingMultiplier(0.25f)
                    b?.setDuckingMultiplier(0.25f)
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    hasAudioFocus = true
                    t?.setDuckingMultiplier(1.0f)
                    b?.setDuckingMultiplier(1.0f)

                    val resumeTop = shouldResumeTopAfterFocusLoss
                    val resumeBottom = shouldResumeBottomAfterFocusLoss
                    shouldResumeTopAfterFocusLoss = false
                    shouldResumeBottomAfterFocusLoss = false

                    if (resumeTop || resumeBottom) {
                        isRestoringFocusPlayback = true
                        try {
                            if (resumeTop) t?.play()
                            if (resumeBottom) b?.play()
                        } finally {
                            isRestoringFocusPlayback = false
                        }
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS -> {
                    shouldResumeTopAfterFocusLoss = false
                    shouldResumeBottomAfterFocusLoss = false
                    hasAudioFocus = false
                    t?.setDuckingMultiplier(1.0f)
                    b?.setDuckingMultiplier(1.0f)
                    t?.pause()
                    b?.pause()
                    stopTicker()
                }
            }
        }
    }

    private fun initAudioFocus(appContext: Context) {
        if (audioManager != null) return
        audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAcceptsDelayedFocusGain(true)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                .build()
        }
    }

    private fun requestDualAudioFocus() {
        // Pause primary Melovish player cleanly if active so main player & Friend Mode never overlap
        try {
            val mainManager = MusicManager.activeInstance
            if (mainManager != null && (mainManager.isPlaying || mainManager.player.isPlaying)) {
                mainManager.togglePlayPause()
            }
        } catch (_: Exception) {}

        if (hasAudioFocus) return
        val am = audioManager ?: return
        try {
            val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                am.requestAudioFocus(audioFocusRequest!!)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
            hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        } catch (_: Exception) {}
    }

    private fun abandonDualAudioFocus() {
        if (!hasAudioFocus) return
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                am.abandonAudioFocusRequest(audioFocusRequest!!)
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        } catch (_: Exception) {}
        hasAudioFocus = false
    }

    private fun handleDeckStateChanged(startedPlaying: Boolean) {
        if (startedPlaying) {
            if (!isRestoringFocusPlayback) {
                shouldResumeTopAfterFocusLoss = false
                shouldResumeBottomAfterFocusLoss = false
            }
            requestDualAudioFocus()
            startTicker()
        } else {
            val anyPlaying = (topDeck?.isPlaying == true) ||
                (bottomDeck?.isPlaying == true) ||
                (topDeck?.player?.isPlaying == true) ||
                (bottomDeck?.player?.isPlaying == true)
            if (!anyPlaying) {
                stopTicker()
                if (!shouldResumeTopAfterFocusLoss && !shouldResumeBottomAfterFocusLoss) {
                    abandonDualAudioFocus()
                }
            }
        }
    }

    fun ensureInitialized(context: Context) {
        val appContext = context.applicationContext
        initAudioFocus(appContext)
        if (topDeck == null) {
            topDeck = DualDeckController(
                context = appContext,
                initialChannel = if (isChannelsSwapped) EarbudChannel.RIGHT else EarbudChannel.LEFT,
                engineScope = scope,
                onPlaybackStateChanged = ::handleDeckStateChanged
            )
        }
        if (bottomDeck == null) {
            bottomDeck = DualDeckController(
                context = appContext,
                initialChannel = if (isChannelsSwapped) EarbudChannel.LEFT else EarbudChannel.RIGHT,
                engineScope = scope,
                onPlaybackStateChanged = ::handleDeckStateChanged
            )
        }
        val anyPlaying = (topDeck?.isPlaying == true) || (bottomDeck?.isPlaying == true)
        if (anyPlaying) startTicker()
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                val t = topDeck
                val b = bottomDeck
                val anyPlaying = (t?.isPlaying == true) || (b?.isPlaying == true) ||
                    (t?.player?.isPlaying == true) || (b?.player?.isPlaying == true)
                if (!anyPlaying) break
                t?.syncPosition()
                b?.syncPosition()
                delay(200L)
            }
            tickerJob = null
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    fun swapChannels() {
        isChannelsSwapped = !isChannelsSwapped
        topDeck?.setChannel(if (isChannelsSwapped) EarbudChannel.RIGHT else EarbudChannel.LEFT)
        bottomDeck?.setChannel(if (isChannelsSwapped) EarbudChannel.LEFT else EarbudChannel.RIGHT)
    }

    fun togglePlayPauseBoth() {
        val t = topDeck
        val b = bottomDeck
        val anyPlaying = (t?.isPlaying == true) || (b?.isPlaying == true)
        if (anyPlaying) {
            shouldResumeTopAfterFocusLoss = false
            shouldResumeBottomAfterFocusLoss = false
            t?.pause()
            b?.pause()
        } else {
            t?.play()
            b?.play()
        }
    }

    fun pauseAll() {
        shouldResumeTopAfterFocusLoss = false
        shouldResumeBottomAfterFocusLoss = false
        topDeck?.pause()
        bottomDeck?.pause()
        stopTicker()
        abandonDualAudioFocus()
    }

    fun releaseAll() {
        shouldResumeTopAfterFocusLoss = false
        shouldResumeBottomAfterFocusLoss = false
        isRestoringFocusPlayback = false
        mainHandler.removeCallbacksAndMessages(null)
        stopTicker()
        abandonDualAudioFocus()
        topDeck?.release()
        bottomDeck?.release()
        topDeck = null
        bottomDeck = null
    }
}

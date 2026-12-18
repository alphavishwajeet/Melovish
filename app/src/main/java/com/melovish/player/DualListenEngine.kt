package com.melovish.player

import android.content.Context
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
import kotlinx.coroutines.launch
import java.nio.ByteBuffer

/**
 * Always-active real-time PCM L/R channel router & mono mixer.
 * Shared by DualListenEngine (Friend Mode) and MusicManager (Mono Audio L/R balance).
 */
@UnstableApi
class StereoPanAudioProcessor(
    initialMixToMono: Boolean = false,
    initialLeftGain: Float = 1f,
    initialRightGain: Float = 1f
) : BaseAudioProcessor() {

    @Volatile
    var mixToMono: Boolean = initialMixToMono

    @Volatile
    var leftGain: Float = initialLeftGain.coerceIn(0f, 1f)

    @Volatile
    var rightGain: Float = initialRightGain.coerceIn(0f, 1f)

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
        val lGain = leftGain
        val rGain = rightGain

        if (encoding == C.ENCODING_PCM_16BIT) {
            if (inputChannels == 2) {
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
                    val outL = (srcL * lGain).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    val outR = (srcR * rGain).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    out.putShort(outL)
                    out.putShort(outR)
                    position += 4
                }
            } else {
                while (position + 2 <= limit) {
                    val m = inputBuffer.getShort(position).toFloat()
                    val outL = (m * lGain).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    val outR = (m * rGain).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    out.putShort(outL)
                    out.putShort(outR)
                    position += 2
                }
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            if (inputChannels == 2) {
                while (position + 8 <= limit) {
                    val rawL = inputBuffer.getFloat(position)
                    val rawR = inputBuffer.getFloat(position + 4)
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
                    out.putFloat((srcL * lGain).coerceIn(-1f, 1f))
                    out.putFloat((srcR * rGain).coerceIn(-1f, 1f))
                    position += 8
                }
            } else {
                while (position + 4 <= limit) {
                    val m = inputBuffer.getFloat(position)
                    out.putFloat((m * lGain).coerceIn(-1f, 1f))
                    out.putFloat((m * rGain).coerceIn(-1f, 1f))
                    position += 4
                }
            }
        }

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
    initialChannel: EarbudChannel
) {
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
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && player.duration > 0L) {
                    duration = player.duration
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val uri = mediaItem?.localConfiguration?.uri
                val matched = queue.find { it.uri == uri }
                if (matched != null) {
                    currentSong = matched
                    currentPosition = 0L
                    duration = matched.duration.coerceAtLeast(1L)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                error.printStackTrace()
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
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
        if (songs.isEmpty()) return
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

        val mediaItems = effectiveQueue.map { buildMediaItem(it) }
        player.setMediaItems(mediaItems, startIdx, 0L)
        player.repeatMode = if (isRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
        player.volume = volume
        applyPan(channel)
        player.prepare()
        player.play()
        isPlaying = true
    }

    fun togglePlayPause() {
        if (currentSong == null) return
        if (player.isPlaying) {
            player.pause()
            isPlaying = false
        } else {
            player.play()
            isPlaying = true
        }
    }

    fun pause() {
        if (player.isPlaying) {
            player.pause()
        }
        isPlaying = false
    }

    fun play() {
        if (currentSong != null && !player.isPlaying) {
            player.play()
            isPlaying = true
        }
    }

    fun playNext() {
        if (queue.isEmpty()) return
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
        if (queue.isEmpty()) return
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
        val clamped = positionMs.coerceIn(0L, duration.coerceAtLeast(1L))
        currentPosition = clamped
        player.seekTo(clamped)
    }

    fun updateVolume(newVol: Float) {
        val clamped = newVol.coerceIn(0f, 1f)
        volume = clamped
        player.volume = clamped
    }

    fun toggleRepeatOne() {
        isRepeatOne = !isRepeatOne
        player.repeatMode = if (isRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
    }

    fun toggleShuffle() {
        val active = currentSong ?: return
        if (queue.size <= 1) {
            isShuffleOn = !isShuffleOn
            return
        }
        isShuffleOn = !isShuffleOn
        val newQueue = if (isShuffleOn) {
            val rest = originalQueue.filter { it.id != active.id }.shuffled()
            listOf(active) + rest
        } else {
            if (originalQueue.any { it.id == active.id }) originalQueue else queue.toList()
        }
        val newCurIdx = newQueue.indexOfFirst { it.id == active.id }.coerceAtLeast(0)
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
                if (beforeItems.isNotEmpty()) player.addMediaItems(0, beforeItems)
                if (afterItems.isNotEmpty()) player.addMediaItems(afterItems)
            }
            if (wasPlaying && !player.isPlaying) player.play()
        } catch (_: Exception) {}

        queue.clear()
        queue.addAll(newQueue)
    }

    fun syncPosition() {
        if (player.isPlaying) {
            currentPosition = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0L) duration = player.duration
        }
    }

    fun release() {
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
        if (t !is CancellationException) t.printStackTrace()
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)

    var topDeck by mutableStateOf<DualDeckController?>(null)
        private set
    var bottomDeck by mutableStateOf<DualDeckController?>(null)
        private set

    var isChannelsSwapped by mutableStateOf(false)
        private set
    var isTopDeckFlipped by mutableStateOf(false)

    private var tickerJob: Job? = null

    fun ensureInitialized(context: Context) {
        val appContext = context.applicationContext
        if (topDeck == null) {
            topDeck = DualDeckController(
                appContext,
                if (isChannelsSwapped) EarbudChannel.RIGHT else EarbudChannel.LEFT
            )
        }
        if (bottomDeck == null) {
            bottomDeck = DualDeckController(
                appContext,
                if (isChannelsSwapped) EarbudChannel.LEFT else EarbudChannel.RIGHT
            )
        }
        startTicker()
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (true) {
                topDeck?.syncPosition()
                bottomDeck?.syncPosition()
                delay(200L)
            }
        }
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
            t?.pause()
            b?.pause()
        } else {
            t?.play()
            b?.play()
        }
    }

    fun pauseAll() {
        topDeck?.pause()
        bottomDeck?.pause()
    }

    fun releaseAll() {
        tickerJob?.cancel()
        tickerJob = null
        topDeck?.release()
        bottomDeck?.release()
        topDeck = null
        bottomDeck = null
    }
}

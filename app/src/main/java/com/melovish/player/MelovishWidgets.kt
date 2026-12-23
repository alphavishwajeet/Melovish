package com.melovish.player

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image as GlanceImage
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment as GlanceAlignment
import androidx.glance.layout.Box as GlanceBox
import androidx.glance.layout.Column as GlanceColumn
import androidx.glance.layout.ContentScale as GlanceContentScale
import androidx.glance.layout.Row as GlanceRow
import androidx.glance.layout.Spacer as GlanceSpacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight as GlanceFontWeight
import androidx.glance.text.Text as GlanceText
import androidx.glance.text.TextStyle as GlanceTextStyle
import androidx.glance.unit.ColorProvider
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

// =========================================================================
// 📌 WIDGET CONFIGURATION ENUMS & SNAPSHOT MODELS
// =========================================================================

enum class WidgetPresetTemplate(val label: String, val subtitle: String) {
    MINIMAL_ART("Minimal Art", "Clean artwork & core controls"),
    SPLIT_CONTROLS("Split Controls", "Balanced cover + metadata"),
    VINYL_GLASS("Vinyl Glass", "Circular disc art + glow card"),
    QUEUE_CARD("Queue Card", "Full controls + mini queue")
}

enum class WidgetArtSize(val label: String, val baseDp: Int) {
    SMALL("Small", 46),
    MEDIUM("Medium", 66),
    LARGE("Large", 92),
    FULL_BLEED("Full Art", 124)
}

enum class WidgetCornerStyle(val label: String, val radiusDp: Int) {
    SHARP("Sharp", 12),
    ROUNDED("Rounded", 22),
    PILL("Liquid Pill", 30)
}

enum class WidgetThemeMode(val label: String) {
    MATCH_APP("Match App"),
    ALWAYS_DARK("Always Dark"),
    ALWAYS_LIGHT("Always Light"),
    ALBUM_ART_TINT("Album Tint")
}

@Immutable
data class WidgetTrackEntry(
    val id: Long,
    val title: String,
    val artist: String
)

@Immutable
data class WidgetCustomConfig(
    val preset: WidgetPresetTemplate = WidgetPresetTemplate.SPLIT_CONTROLS,
    val artSize: WidgetArtSize = WidgetArtSize.MEDIUM,
    val artScale: Float = 1.0f,
    val glassOpacity: Float = 0.72f,
    val cornerStyle: WidgetCornerStyle = WidgetCornerStyle.ROUNDED,
    val themeMode: WidgetThemeMode = WidgetThemeMode.MATCH_APP,
    val showFavorite: Boolean = true,
    val showShuffle: Boolean = true,
    val showRepeat: Boolean = false,
    val showProgressBar: Boolean = true,
    val showMiniQueue: Boolean = true
)

@Immutable
data class MelovishWidgetSnapshot(
    val songId: Long = -1L,
    val title: String = "Melovish",
    val artist: String = "Tap to start listening",
    val isPlaying: Boolean = false,
    val isFavorite: Boolean = false,
    val isShuffleOn: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val progressFraction: Float = 0f,
    val isDarkMode: Boolean = true,
    val accentArgb: Int = 0xFF00B4D8.toInt(),
    val frostedOpacity: Float = 0.55f,
    val artTintArgb: Int = 0xFF1E293B.toInt(),
    val showFavoritesTabIn4x4: Boolean = false,
    val upNextTracks: List<WidgetTrackEntry> = emptyList(),
    val favoriteTracks: List<WidgetTrackEntry> = emptyList()
)

// =========================================================================
// 📌 EVENT-DRIVEN WIDGET STATE STORE & COALESCED SYNC (ZERO POLLING)
// =========================================================================

@UnstableApi
object MelovishWidgetStore {
    private const val PREFS_NAME = "melovish_widgets_v1"
    private const val ART_FILE_NAME = "melovish_widget_art.jpg"

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException && BuildConfig.DEBUG) {
            throwable.printStackTrace()
        }
    }
    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var syncJob: Job? = null
    @Volatile private var lastArtSongId: Long = -999L
    @Volatile private var lastArtTintArgb: Int = 0xFF1E293B.toInt()

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun loadCustomConfig(context: Context): WidgetCustomConfig {
        val p = prefs(context)
        val preset = try {
            WidgetPresetTemplate.valueOf(p.getString("cfg_preset", WidgetPresetTemplate.SPLIT_CONTROLS.name)!!)
        } catch (_: Exception) {
            WidgetPresetTemplate.SPLIT_CONTROLS
        }
        val artSize = try {
            WidgetArtSize.valueOf(p.getString("cfg_art_size", WidgetArtSize.MEDIUM.name)!!)
        } catch (_: Exception) {
            WidgetArtSize.MEDIUM
        }
        val corner = try {
            WidgetCornerStyle.valueOf(p.getString("cfg_corner", WidgetCornerStyle.ROUNDED.name)!!)
        } catch (_: Exception) {
            WidgetCornerStyle.ROUNDED
        }
        val theme = try {
            WidgetThemeMode.valueOf(p.getString("cfg_theme", WidgetThemeMode.MATCH_APP.name)!!)
        } catch (_: Exception) {
            WidgetThemeMode.MATCH_APP
        }
        return WidgetCustomConfig(
            preset = preset,
            artSize = artSize,
            artScale = p.getFloat("cfg_art_scale", 1.0f).coerceIn(0.65f, 1.35f),
            glassOpacity = p.getFloat("cfg_opacity", 0.72f).coerceIn(0.15f, 1.0f),
            cornerStyle = corner,
            themeMode = theme,
            showFavorite = p.getBoolean("cfg_fav", true),
            showShuffle = p.getBoolean("cfg_shuffle", true),
            showRepeat = p.getBoolean("cfg_repeat", false),
            showProgressBar = p.getBoolean("cfg_progress", true),
            showMiniQueue = p.getBoolean("cfg_queue", true)
        )
    }

    fun saveCustomConfig(context: Context, config: WidgetCustomConfig) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit()
            .putString("cfg_preset", config.preset.name)
            .putString("cfg_art_size", config.artSize.name)
            .putFloat("cfg_art_scale", config.artScale)
            .putFloat("cfg_opacity", config.glassOpacity)
            .putString("cfg_corner", config.cornerStyle.name)
            .putString("cfg_theme", config.themeMode.name)
            .putBoolean("cfg_fav", config.showFavorite)
            .putBoolean("cfg_shuffle", config.showShuffle)
            .putBoolean("cfg_repeat", config.showRepeat)
            .putBoolean("cfg_progress", config.showProgressBar)
            .putBoolean("cfg_queue", config.showMiniQueue)
            .apply()
        requestAllWidgetsRefresh(appCtx)
    }

    fun loadSnapshot(context: Context): MelovishWidgetSnapshot {
        val p = prefs(context)
        val upNext = parseTrackEntries(p.getString("snap_up_next", null))
        val favs = parseTrackEntries(p.getString("snap_favs", null))
        return MelovishWidgetSnapshot(
            songId = p.getLong("snap_song_id", -1L),
            title = p.getString("snap_title", "Melovish") ?: "Melovish",
            artist = p.getString("snap_artist", "Tap to start listening") ?: "Tap to start listening",
            isPlaying = p.getBoolean("snap_playing", false),
            isFavorite = p.getBoolean("snap_fav", false),
            isShuffleOn = p.getBoolean("snap_shuffle", false),
            repeatMode = p.getInt("snap_repeat", Player.REPEAT_MODE_ALL),
            progressFraction = p.getFloat("snap_progress", 0f).coerceIn(0f, 1f),
            isDarkMode = p.getBoolean("snap_dark", true),
            accentArgb = p.getInt("snap_accent", 0xFF00B4D8.toInt()),
            frostedOpacity = p.getFloat("snap_frost", 0.55f).coerceIn(0.1f, 1.0f),
            artTintArgb = p.getInt("snap_art_tint", 0xFF1E293B.toInt()),
            showFavoritesTabIn4x4 = p.getBoolean("snap_4x4_fav_tab", false),
            upNextTracks = upNext,
            favoriteTracks = favs
        )
    }

    fun toggle4x4Tab(context: Context) {
        val appCtx = context.applicationContext
        val p = prefs(appCtx)
        val next = !p.getBoolean("snap_4x4_fav_tab", false)
        p.edit().putBoolean("snap_4x4_fav_tab", next).apply()
        requestAllWidgetsRefresh(appCtx)
    }

    fun loadArtBitmap(context: Context): Bitmap? {
        return try {
            val file = File(context.applicationContext.filesDir, ART_FILE_NAME)
            if (!file.exists() || file.length() <= 0L) return null
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Event-driven, coalesced widget refresh.
     * Snapshots Compose state on Main caller, writes compact art & JSON on Dispatchers.IO.
     */
    fun syncFromManager(context: Context, manager: MusicManager) {
        val appCtx = context.applicationContext
        val song = manager.currentSong
        val isPlaying = manager.isPlaying
        val isFav = song?.isFavorite == true
        val isShuffle = manager.isShuffleOn
        val repeatMode = manager.repeatModeState
        val dur = (song?.duration ?: manager.duration).coerceAtLeast(1L)
        val progress = (manager.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        val isDark = manager.isDarkMode
        val accentArgb = manager.accentColor.toArgb()
        val frostedOpacity = manager.frostedGlassOpacity

        val queueSnap = manager.playbackQueue.toList()
        val curIdx = if (song != null) queueSnap.indexOfFirst { it.id == song.id } else -1
        val upNextList = if (curIdx != -1 && curIdx + 1 < queueSnap.size) {
            queueSnap.subList(curIdx + 1, (curIdx + 5).coerceAtMost(queueSnap.size))
                .map { WidgetTrackEntry(it.id, it.title, it.artist.ifBlank { "Unknown" }) }
        } else {
            queueSnap.take(4).map { WidgetTrackEntry(it.id, it.title, it.artist.ifBlank { "Unknown" }) }
        }

        val favList = manager.allSongs
            .asSequence()
            .filter { it.isFavorite }
            .take(4)
            .map { WidgetTrackEntry(it.id, it.title, it.artist.ifBlank { "Unknown" }) }
            .toList()

        val cachedArt = song?.let { manager.getCachedAlbumArt(it.id) }

        syncJob?.cancel()
        syncJob = widgetScope.launch {
            delay(60L)
            var tintArgb = lastArtTintArgb

            if (song != null && song.id != lastArtSongId) {
                val artBmp = cachedArt ?: manager.loadAlbumArtAsync(song)
                val artFile = File(appCtx.filesDir, ART_FILE_NAME)
                if (artBmp != null && !artBmp.isRecycled) {
                    tintArgb = extractCompactTintArgb(artBmp, isDark)
                    lastArtTintArgb = tintArgb
                    writeCompactWidgetArt(artBmp, artFile)
                } else {
                    tintArgb = if (isDark) 0xFF1E293B.toInt() else 0xFFE2E8F0.toInt()
                    lastArtTintArgb = tintArgb
                    try { if (artFile.exists()) artFile.delete() } catch (_: Exception) {}
                }
                lastArtSongId = song.id
            } else if (song == null && lastArtSongId != -1L) {
                lastArtSongId = -1L
                val artFile = File(appCtx.filesDir, ART_FILE_NAME)
                try { if (artFile.exists()) artFile.delete() } catch (_: Exception) {}
            }

            prefs(appCtx).edit()
                .putLong("snap_song_id", song?.id ?: -1L)
                .putString("snap_title", song?.title ?: "Melovish")
                .putString("snap_artist", song?.artist?.ifBlank { "Unknown Artist" } ?: "Tap to start listening")
                .putBoolean("snap_playing", isPlaying)
                .putBoolean("snap_fav", isFav)
                .putBoolean("snap_shuffle", isShuffle)
                .putInt("snap_repeat", repeatMode)
                .putFloat("snap_progress", progress)
                .putBoolean("snap_dark", isDark)
                .putInt("snap_accent", accentArgb)
                .putFloat("snap_frost", frostedOpacity)
                .putInt("snap_art_tint", tintArgb)
                .putString("snap_up_next", serializeTrackEntries(upNextList))
                .putString("snap_favs", serializeTrackEntries(favList))
                .apply()

            updateAllGlanceWidgets(appCtx)
        }
    }

    fun requestAllWidgetsRefresh(context: Context) {
        val appCtx = context.applicationContext
        widgetScope.launch {
            updateAllGlanceWidgets(appCtx)
        }
    }

    private suspend fun updateAllGlanceWidgets(context: Context) {
        try { MelovishWidget4x1().updateAll(context) } catch (_: Exception) {}
        try { MelovishWidget4x2().updateAll(context) } catch (_: Exception) {}
        try { MelovishWidget4x4().updateAll(context) } catch (_: Exception) {}
        try { MelovishWidgetCustom().updateAll(context) } catch (_: Exception) {}
    }

    private fun writeCompactWidgetArt(source: Bitmap, outFile: File) {
        var scaled: Bitmap? = null
        try {
            scaled = if (source.width > 180 || source.height > 180) {
                Bitmap.createScaledBitmap(source, 180, 180, true)
            } else {
                source
            }
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
        } catch (_: Exception) {
        } finally {
            if (scaled != null && scaled !== source && !scaled.isRecycled) {
                try { scaled.recycle() } catch (_: Exception) {}
            }
        }
    }

    private fun extractCompactTintArgb(bmp: Bitmap, isDark: Boolean): Int {
        var tiny: Bitmap? = null
        return try {
            tiny = Bitmap.createScaledBitmap(bmp, 8, 8, false)
            var r = 0L; var g = 0L; var b = 0L; var c = 0
            for (x in 0 until tiny.width) {
                for (y in 0 until tiny.height) {
                    val px = tiny.getPixel(x, y)
                    r += android.graphics.Color.red(px)
                    g += android.graphics.Color.green(px)
                    b += android.graphics.Color.blue(px)
                    c++
                }
            }
            val avg = android.graphics.Color.rgb((r / c).toInt(), (g / c).toInt(), (b / c).toInt())
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(avg, hsv)
            hsv[1] = hsv[1].coerceIn(0.25f, 0.72f)
            hsv[2] = if (isDark) 0.24f else 0.92f
            android.graphics.Color.HSVToColor(hsv)
        } catch (_: Exception) {
            if (isDark) 0xFF141926.toInt() else 0xFFF1F5F9.toInt()
        } finally {
            if (tiny != null && tiny !== bmp && !tiny.isRecycled) {
                try { tiny.recycle() } catch (_: Exception) {}
            }
        }
    }

    private fun serializeTrackEntries(entries: List<WidgetTrackEntry>): String {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("t", e.title)
                    put("a", e.artist)
                }
            )
        }
        return arr.toString()
    }

    private fun parseTrackEntries(raw: String?): List<WidgetTrackEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<WidgetTrackEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    WidgetTrackEntry(
                        id = o.optLong("id", -1L),
                        title = o.optString("t", ""),
                        artist = o.optString("a", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
}

// =========================================================================
// 📌 GLANCE ACTION CALLBACKS (ROUTES CLEANLY TO LIVE MUSICMANAGER / SERVICE)
// =========================================================================

@UnstableApi
class MelovishWidgetActionCallback : ActionCallback {
    companion object {
        val KEY_ACTION = ActionParameters.Key<String>("melovish_widget_action")
        val KEY_SONG_ID = ActionParameters.Key<Long>("melovish_widget_song_id")

        const val ACT_PLAY_PAUSE = "play_pause"
        const val ACT_NEXT = "next"
        const val ACT_PREV = "prev"
        const val ACT_FAVORITE = "favorite"
        const val ACT_SHUFFLE = "shuffle"
        const val ACT_REPEAT = "repeat"
        const val ACT_TOGGLE_4X4_TAB = "toggle_4x4_tab"
        const val ACT_PLAY_TRACK = "play_track"
    }

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val action = parameters[KEY_ACTION] ?: return

        if (action == ACT_TOGGLE_4X4_TAB) {
            MelovishWidgetStore.toggle4x4Tab(context)
            return
        }

        val manager = MusicManager.activeInstance
        if (manager != null) {
            withContext(Dispatchers.Main.immediate) {
                when (action) {
                    ACT_PLAY_PAUSE -> {
                        if (manager.currentSong != null) manager.togglePlayPause()
                        else manager.resumeLastPlayed()
                    }
                    ACT_NEXT -> manager.playNext()
                    ACT_PREV -> manager.playPrevious()
                    ACT_FAVORITE -> manager.currentSong?.let { manager.toggleFavorite(it) }
                    ACT_SHUFFLE -> manager.toggleShuffle()
                    ACT_REPEAT -> manager.toggleRepeat()
                    ACT_PLAY_TRACK -> {
                        val targetId = parameters[KEY_SONG_ID] ?: -1L
                        val target = manager.playbackQueue.find { it.id == targetId }
                            ?: manager.allSongs.find { it.id == targetId }
                        if (target != null) {
                            val queue = if (manager.playbackQueue.any { it.id == targetId }) {
                                manager.playbackQueue.toList()
                            } else {
                                manager.allSongs.filter { it.isFavorite }.ifEmpty { listOf(target) }
                            }
                            manager.playSong(target, queue, manager.currentSectionName)
                        }
                    }
                }
            }
            MelovishWidgetStore.syncFromManager(context, manager)
        } else {
            // App process cold: route media actions or open MainActivity gracefully
            val serviceAction = when (action) {
                ACT_PLAY_PAUSE -> MediaPlaybackService.ACTION_PLAY
                ACT_NEXT -> MediaPlaybackService.ACTION_NEXT
                ACT_PREV -> MediaPlaybackService.ACTION_PREV
                else -> null
            }
            if (serviceAction != null) {
                try {
                    val svc = Intent(context, MediaPlaybackService::class.java).apply {
                        this.action = serviceAction
                    }
                    ContextCompat.startForegroundService(context, svc)
                } catch (_: Exception) {
                    launchMainApp(context)
                }
            } else {
                launchMainApp(context)
            }
        }
    }

    private fun launchMainApp(context: Context) {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }
}

// =========================================================================
// 📌 SHARED GLANCE FROSTED GLASS PALETTE & PRIMITIVES
// =========================================================================

@Immutable
private data class WidgetResolvedTheme(
    val bgColor: Color,
    val surfaceColor: Color,
    val borderTint: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color
)

private fun resolveWidgetTheme(
    snapshot: MelovishWidgetSnapshot,
    themeMode: WidgetThemeMode,
    opacityOverride: Float? = null
): WidgetResolvedTheme {
    val opacity = (opacityOverride ?: (0.56f + snapshot.frostedOpacity * 0.38f)).coerceIn(0.20f, 0.98f)
    val accent = Color(snapshot.accentArgb)
    val effectiveDark = when (themeMode) {
        WidgetThemeMode.MATCH_APP -> snapshot.isDarkMode
        WidgetThemeMode.ALWAYS_DARK -> true
        WidgetThemeMode.ALWAYS_LIGHT -> false
        WidgetThemeMode.ALBUM_ART_TINT -> snapshot.isDarkMode
    }

    val bgBase = when (themeMode) {
        WidgetThemeMode.ALBUM_ART_TINT -> Color(snapshot.artTintArgb)
        else -> if (effectiveDark) Color(0xFF0B1120) else Color(0xFFF8FAFC)
    }

    val surface = if (effectiveDark) {
        Color.White.copy(alpha = (0.11f + (1f - opacity) * 0.06f).coerceIn(0.08f, 0.22f))
    } else {
        Color.Black.copy(alpha = 0.06f)
    }

    val border = if (effectiveDark) {
        Color.White.copy(alpha = 0.22f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }

    return WidgetResolvedTheme(
        bgColor = bgBase.copy(alpha = opacity),
        surfaceColor = surface,
        borderTint = border,
        textPrimary = if (effectiveDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
        textSecondary = if (effectiveDark) Color(0xFFCBD5E1) else Color(0xFF475569),
        accent = accent
    )
}

@UnstableApi
@Composable
private fun GlanceAlbumArtTile(
    artBitmap: Bitmap?,
    sizeDp: Dp,
    cornerDp: Dp,
    fallbackBg: Color
) {
    GlanceBox(
        modifier = GlanceModifier
            .size(sizeDp)
            .cornerRadius(cornerDp)
            .background(fallbackBg)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = GlanceAlignment.Center
    ) {
        if (artBitmap != null && !artBitmap.isRecycled) {
            GlanceImage(
                provider = ImageProvider(artBitmap),
                contentDescription = "Album Art",
                contentScale = GlanceContentScale.Crop,
                modifier = GlanceModifier.fillMaxSize().cornerRadius(cornerDp)
            )
        } else {
            GlanceImage(
                provider = ImageProvider(R.drawable.app_logo),
                contentDescription = "Melovish",
                contentScale = GlanceContentScale.Crop,
                modifier = GlanceModifier.fillMaxSize().cornerRadius(cornerDp)
            )
        }
    }
}

@UnstableApi
@Composable
private fun GlanceTransportButton(
    symbol: String,
    action: String,
    bgColor: Color,
    fgColor: Color,
    sizeDp: Dp = 36.dp,
    fontSp: Float = 15f
) {
    GlanceBox(
        modifier = GlanceModifier
            .size(sizeDp)
            .cornerRadius(sizeDp / 2)
            .background(bgColor)
            .clickable(
                actionRunCallback<MelovishWidgetActionCallback>(
                    actionParametersOf(MelovishWidgetActionCallback.KEY_ACTION to action)
                )
            ),
        contentAlignment = GlanceAlignment.Center
    ) {
        GlanceText(
            text = symbol,
            style = GlanceTextStyle(
                color = ColorProvider(fgColor),
                fontSize = fontSp.sp,
                fontWeight = GlanceFontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun GlanceProgressBar(
    fraction: Float,
    accent: Color,
    trackColor: Color
) {
    val filledSegments = (fraction.coerceIn(0f, 1f) * 20f).roundToInt().coerceIn(0, 20)
    GlanceRow(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(4.dp)
            .cornerRadius(2.dp)
            .background(trackColor),
        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
    ) {
        for (i in 0 until 20) {
            GlanceBox(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .background(if (i < filledSegments) accent else Color.Transparent)
            ) {}
        }
    }
}

// =========================================================================
// 📌 WIDGET 1: 4×1 COMPACT FROSTED GLASS PILL
// =========================================================================

@UnstableApi
class MelovishWidget4x1 : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetStore.loadSnapshot(context)
        val art = MelovishWidgetStore.loadArtBitmap(context)
        val theme = resolveWidgetTheme(snap, WidgetThemeMode.MATCH_APP)

        provideContent {
            GlanceBox(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(26.dp)
                    .background(theme.borderTint)
                    .padding(1.2.dp)
            ) {
                GlanceRow(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(25.dp)
                        .background(theme.bgColor)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    GlanceAlbumArtTile(
                        artBitmap = art,
                        sizeDp = 46.dp,
                        cornerDp = 14.dp,
                        fallbackBg = theme.surfaceColor
                    )

                    GlanceSpacer(GlanceModifier.width(10.dp))

                    GlanceColumn(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(actionStartActivity<MainActivity>()),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceText(
                            text = snap.title,
                            style = GlanceTextStyle(
                                color = ColorProvider(theme.textPrimary),
                                fontSize = 13.5.sp,
                                fontWeight = GlanceFontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        GlanceText(
                            text = snap.artist,
                            style = GlanceTextStyle(
                                color = ColorProvider(theme.accent),
                                fontSize = 11.sp,
                                fontWeight = GlanceFontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }

                    GlanceSpacer(GlanceModifier.width(6.dp))

                    GlanceTransportButton(
                        symbol = "⏮",
                        action = MelovishWidgetActionCallback.ACT_PREV,
                        bgColor = theme.surfaceColor,
                        fgColor = theme.textPrimary,
                        sizeDp = 34.dp,
                        fontSp = 13f
                    )
                    GlanceSpacer(GlanceModifier.width(6.dp))
                    GlanceTransportButton(
                        symbol = if (snap.isPlaying) "⏸" else "▶",
                        action = MelovishWidgetActionCallback.ACT_PLAY_PAUSE,
                        bgColor = theme.accent,
                        fgColor = Color.White,
                        sizeDp = 38.dp,
                        fontSp = 15f
                    )
                    GlanceSpacer(GlanceModifier.width(6.dp))
                    GlanceTransportButton(
                        symbol = "⏭",
                        action = MelovishWidgetActionCallback.ACT_NEXT,
                        bgColor = theme.surfaceColor,
                        fgColor = theme.textPrimary,
                        sizeDp = 34.dp,
                        fontSp = 13f
                    )
                }
            }
        }
    }
}

@UnstableApi
class MelovishWidget4x1Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x1()
}

// =========================================================================
// 📌 WIDGET 2: 4×2 ALBUM ART + PROGRESS + CONTROLS GLASS CARD
// =========================================================================

@UnstableApi
class MelovishWidget4x2 : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetStore.loadSnapshot(context)
        val art = MelovishWidgetStore.loadArtBitmap(context)
        val theme = resolveWidgetTheme(snap, WidgetThemeMode.MATCH_APP)

        provideContent {
            GlanceBox(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(26.dp)
                    .background(theme.borderTint)
                    .padding(1.2.dp)
            ) {
                GlanceColumn(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(25.dp)
                        .background(theme.bgColor)
                        .padding(14.dp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    GlanceRow(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceAlbumArtTile(
                            artBitmap = art,
                            sizeDp = 74.dp,
                            cornerDp = 18.dp,
                            fallbackBg = theme.surfaceColor
                        )

                        GlanceSpacer(GlanceModifier.width(12.dp))

                        GlanceColumn(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .clickable(actionStartActivity<MainActivity>())
                        ) {
                            GlanceText(
                                text = "MELOVISH",
                                style = GlanceTextStyle(
                                    color = ColorProvider(theme.accent),
                                    fontSize = 9.5.sp,
                                    fontWeight = GlanceFontWeight.Bold
                                ),
                                maxLines = 1
                            )
                            GlanceSpacer(GlanceModifier.height(2.dp))
                            GlanceText(
                                text = snap.title,
                                style = GlanceTextStyle(
                                    color = ColorProvider(theme.textPrimary),
                                    fontSize = 15.5.sp,
                                    fontWeight = GlanceFontWeight.Bold
                                ),
                                maxLines = 1
                            )
                            GlanceText(
                                text = snap.artist,
                                style = GlanceTextStyle(
                                    color = ColorProvider(theme.textSecondary),
                                    fontSize = 12.sp,
                                    fontWeight = GlanceFontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            GlanceSpacer(GlanceModifier.height(8.dp))
                            GlanceProgressBar(
                                fraction = snap.progressFraction,
                                accent = theme.accent,
                                trackColor = theme.surfaceColor
                            )
                        }
                    }

                    GlanceSpacer(GlanceModifier.height(12.dp))

                    GlanceRow(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(18.dp)
                            .background(theme.surfaceColor)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceTransportButton(
                            symbol = if (snap.isFavorite) "❤" else "♡",
                            action = MelovishWidgetActionCallback.ACT_FAVORITE,
                            bgColor = Color.Transparent,
                            fgColor = if (snap.isFavorite) Color(0xFFFF2A55) else theme.textSecondary,
                            sizeDp = 34.dp,
                            fontSp = 16f
                        )
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        GlanceTransportButton(
                            symbol = "⏮",
                            action = MelovishWidgetActionCallback.ACT_PREV,
                            bgColor = Color.Transparent,
                            fgColor = theme.textPrimary,
                            sizeDp = 36.dp,
                            fontSp = 15f
                        )
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        GlanceTransportButton(
                            symbol = if (snap.isPlaying) "⏸" else "▶",
                            action = MelovishWidgetActionCallback.ACT_PLAY_PAUSE,
                            bgColor = theme.accent,
                            fgColor = Color.White,
                            sizeDp = 42.dp,
                            fontSp = 16f
                        )
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        GlanceTransportButton(
                            symbol = "⏭",
                            action = MelovishWidgetActionCallback.ACT_NEXT,
                            bgColor = Color.Transparent,
                            fgColor = theme.textPrimary,
                            sizeDp = 36.dp,
                            fontSp = 15f
                        )
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        GlanceTransportButton(
                            symbol = "🔀",
                            action = MelovishWidgetActionCallback.ACT_SHUFFLE,
                            bgColor = Color.Transparent,
                            fgColor = if (snap.isShuffleOn) theme.accent else theme.textSecondary,
                            sizeDp = 34.dp,
                            fontSp = 14f
                        )
                    }
                }
            }
        }
    }
}

@UnstableApi
class MelovishWidget4x2Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x2()
}

// =========================================================================
// 📌 WIDGET 3: 4×4 STUDIO GLASS HUB (ART + CONTROLS + MINI QUEUE / FAVS)
// =========================================================================

@UnstableApi
class MelovishWidget4x4 : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetStore.loadSnapshot(context)
        val art = MelovishWidgetStore.loadArtBitmap(context)
        val theme = resolveWidgetTheme(snap, WidgetThemeMode.MATCH_APP)
        val activeList = if (snap.showFavoritesTabIn4x4) snap.favoriteTracks else snap.upNextTracks

        provideContent {
            GlanceBox(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(28.dp)
                    .background(theme.borderTint)
                    .padding(1.2.dp)
            ) {
                GlanceColumn(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(27.dp)
                        .background(theme.bgColor)
                        .padding(14.dp)
                ) {
                    // Header: Large Album Art + Title/Artist + Progress
                    GlanceRow(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceAlbumArtTile(
                            artBitmap = art,
                            sizeDp = 86.dp,
                            cornerDp = 20.dp,
                            fallbackBg = theme.surfaceColor
                        )
                        GlanceSpacer(GlanceModifier.width(12.dp))
                        GlanceColumn(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .clickable(actionStartActivity<MainActivity>())
                        ) {
                            GlanceText(
                                text = "MELOVISH STUDIO",
                                style = GlanceTextStyle(
                                    color = ColorProvider(theme.accent),
                                    fontSize = 10.sp,
                                    fontWeight = GlanceFontWeight.Bold
                                ),
                                maxLines = 1
                            )
                            GlanceSpacer(GlanceModifier.height(3.dp))
                            GlanceText(
                                text = snap.title,
                                style = GlanceTextStyle(
                                    color = ColorProvider(theme.textPrimary),
                                    fontSize = 16.sp,
                                    fontWeight = GlanceFontWeight.Bold
                                ),
                                maxLines = 1
                            )
                            GlanceText(
                                text = snap.artist,
                                style = GlanceTextStyle(
                                    color = ColorProvider(theme.textSecondary),
                                    fontSize = 12.sp,
                                    fontWeight = GlanceFontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            GlanceSpacer(GlanceModifier.height(10.dp))
                            GlanceProgressBar(
                                fraction = snap.progressFraction,
                                accent = theme.accent,
                                trackColor = theme.surfaceColor
                            )
                        }
                    }

                    GlanceSpacer(GlanceModifier.height(12.dp))

                    // Full Transport Capsule
                    GlanceRow(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(20.dp)
                            .background(theme.surfaceColor)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceTransportButton(
                            symbol = if (snap.isFavorite) "❤" else "♡",
                            action = MelovishWidgetActionCallback.ACT_FAVORITE,
                            bgColor = Color.Transparent,
                            fgColor = if (snap.isFavorite) Color(0xFFFF2A55) else theme.textSecondary,
                            sizeDp = 34.dp,
                            fontSp = 16f
                        )
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        GlanceTransportButton(
                            symbol = "⏮",
                            action = MelovishWidgetActionCallback.ACT_PREV,
                            bgColor = Color.Transparent,
                            fgColor = theme.textPrimary,
                            sizeDp = 36.dp,
                            fontSp = 15f
                        )
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        GlanceTransportButton(
                            symbol = if (snap.isPlaying) "⏸" else "▶",
                            action = MelovishWidgetActionCallback.ACT_PLAY_PAUSE,
                            bgColor = theme.accent,
                            fgColor = Color.White,
                            sizeDp = 44.dp,
                            fontSp = 16f
                        )
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        GlanceTransportButton(
                            symbol = "⏭",
                            action = MelovishWidgetActionCallback.ACT_NEXT,
                            bgColor = Color.Transparent,
                            fgColor = theme.textPrimary,
                            sizeDp = 36.dp,
                            fontSp = 15f
                        )
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        GlanceTransportButton(
                            symbol = if (snap.repeatMode == Player.REPEAT_MODE_ONE) "🔂" else "🔁",
                            action = MelovishWidgetActionCallback.ACT_REPEAT,
                            bgColor = Color.Transparent,
                            fgColor = if (snap.repeatMode != Player.REPEAT_MODE_OFF) theme.accent else theme.textSecondary,
                            sizeDp = 34.dp,
                            fontSp = 14f
                        )
                    }

                    GlanceSpacer(GlanceModifier.height(12.dp))

                    // Interactive Queue / Favourites Switcher Header
                    GlanceRow(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceText(
                            text = if (snap.showFavoritesTabIn4x4) "❤ Favourites" else "≡ Up Next Queue",
                            style = GlanceTextStyle(
                                color = ColorProvider(theme.textPrimary),
                                fontSize = 12.5.sp,
                                fontWeight = GlanceFontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        GlanceBox(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(theme.accent.copy(alpha = 0.22f))
                                .clickable(
                                    actionRunCallback<MelovishWidgetActionCallback>(
                                        actionParametersOf(
                                            MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_TOGGLE_4X4_TAB
                                        )
                                    )
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            GlanceText(
                                text = if (snap.showFavoritesTabIn4x4) "Show Queue ⇄" else "Favourites ⇄",
                                style = GlanceTextStyle(
                                    color = ColorProvider(theme.accent),
                                    fontSize = 10.5.sp,
                                    fontWeight = GlanceFontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    GlanceSpacer(GlanceModifier.height(8.dp))

                    // Interactive Track Rows (Tap to Play Directly)
                    if (activeList.isEmpty()) {
                        GlanceBox(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .defaultWeight()
                                .cornerRadius(14.dp)
                                .background(theme.surfaceColor)
                                .clickable(actionStartActivity<MainActivity>()),
                            contentAlignment = GlanceAlignment.Center
                        ) {
                            GlanceText(
                                text = if (snap.showFavoritesTabIn4x4) "No favourite songs yet" else "Open Melovish to build queue",
                                style = GlanceTextStyle(
                                    color = ColorProvider(theme.textSecondary),
                                    fontSize = 11.5.sp
                                ),
                                maxLines = 1
                            )
                        }
                    } else {
                        GlanceColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                            activeList.take(3).forEachIndexed { idx, track ->
                                GlanceRow(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .cornerRadius(12.dp)
                                        .background(theme.surfaceColor)
                                        .clickable(
                                            actionRunCallback<MelovishWidgetActionCallback>(
                                                actionParametersOf(
                                                    MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_PLAY_TRACK,
                                                    MelovishWidgetActionCallback.KEY_SONG_ID to track.id
                                                )
                                            )
                                        )
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                                ) {
                                    GlanceText(
                                        text = "▶",
                                        style = GlanceTextStyle(
                                            color = ColorProvider(theme.accent),
                                            fontSize = 11.sp,
                                            fontWeight = GlanceFontWeight.Bold
                                        )
                                    )
                                    GlanceSpacer(GlanceModifier.width(8.dp))
                                    GlanceColumn(modifier = GlanceModifier.defaultWeight()) {
                                        GlanceText(
                                            text = track.title,
                                            style = GlanceTextStyle(
                                                color = ColorProvider(theme.textPrimary),
                                                fontSize = 12.sp,
                                                fontWeight = GlanceFontWeight.Bold
                                            ),
                                            maxLines = 1
                                        )
                                        GlanceText(
                                            text = track.artist,
                                            style = GlanceTextStyle(
                                                color = ColorProvider(theme.textSecondary),
                                                fontSize = 10.sp
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (idx < 2) GlanceSpacer(GlanceModifier.height(6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@UnstableApi
class MelovishWidget4x4Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x4()
}

// =========================================================================
// 📌 WIDGET 4: CUSTOM CONFIGURABLE RESIZABLE WIDGET (OPTION A + OPTION B)
// =========================================================================

@UnstableApi
class MelovishWidgetCustom : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetStore.loadSnapshot(context)
        val cfg = MelovishWidgetStore.loadCustomConfig(context)
        val art = MelovishWidgetStore.loadArtBitmap(context)
        val theme = resolveWidgetTheme(snap, cfg.themeMode, opacityOverride = cfg.glassOpacity)
        val cornerDp = cfg.cornerStyle.radiusDp.dp

        provideContent {
            val widgetSize = LocalSize.current
            val isCompactHeight = widgetSize.height < 115.dp
            val isTallHeight = widgetSize.height >= 210.dp
            val computedArtDp = ((cfg.artSize.baseDp * cfg.artScale).roundToInt())
                .coerceIn(40, if (isCompactHeight) 56 else 132)
                .dp
            val artCornerDp = when (cfg.preset) {
                WidgetPresetTemplate.VINYL_GLASS -> computedArtDp / 2
                else -> (cfg.cornerStyle.radiusDp - 6).coerceAtLeast(8).dp
            }

            GlanceBox(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(cornerDp)
                    .background(theme.borderTint)
                    .padding(1.2.dp)
            ) {
                GlanceBox(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius((cfg.cornerStyle.radiusDp - 1).coerceAtLeast(8).dp)
                        .background(theme.bgColor)
                        .padding(if (isCompactHeight) 8.dp else 13.dp)
                ) {
                    if (isCompactHeight) {
                        // Adapts cleanly when resized down to 4x1
                        GlanceRow(
                            modifier = GlanceModifier.fillMaxSize(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            GlanceAlbumArtTile(art, computedArtDp.coerceAtMost(48.dp), artCornerDp, theme.surfaceColor)
                            GlanceSpacer(GlanceModifier.width(10.dp))
                            GlanceColumn(
                                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())
                            ) {
                                GlanceText(
                                    text = snap.title,
                                    style = GlanceTextStyle(ColorProvider(theme.textPrimary), 13.5.sp, GlanceFontWeight.Bold),
                                    maxLines = 1
                                )
                                GlanceText(
                                    text = snap.artist,
                                    style = GlanceTextStyle(ColorProvider(theme.accent), 11.sp),
                                    maxLines = 1
                                )
                            }
                            GlanceSpacer(GlanceModifier.width(6.dp))
                            GlanceTransportButton("⏮", MelovishWidgetActionCallback.ACT_PREV, theme.surfaceColor, theme.textPrimary, 32.dp, 12f)
                            GlanceSpacer(GlanceModifier.width(5.dp))
                            GlanceTransportButton(
                                if (snap.isPlaying) "⏸" else "▶",
                                MelovishWidgetActionCallback.ACT_PLAY_PAUSE,
                                theme.accent,
                                Color.White,
                                36.dp,
                                14f
                            )
                            GlanceSpacer(GlanceModifier.width(5.dp))
                            GlanceTransportButton("⏭", MelovishWidgetActionCallback.ACT_NEXT, theme.surfaceColor, theme.textPrimary, 32.dp, 12f)
                        }
                    } else {
                        GlanceColumn(
                            modifier = GlanceModifier.fillMaxSize(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            GlanceRow(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                            ) {
                                GlanceAlbumArtTile(art, computedArtDp, artCornerDp, theme.surfaceColor)
                                GlanceSpacer(GlanceModifier.width(12.dp))
                                GlanceColumn(
                                    modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())
                                ) {
                                    GlanceText(
                                        text = snap.title,
                                        style = GlanceTextStyle(ColorProvider(theme.textPrimary), 15.5.sp, GlanceFontWeight.Bold),
                                        maxLines = 1
                                    )
                                    GlanceText(
                                        text = snap.artist,
                                        style = GlanceTextStyle(ColorProvider(theme.textSecondary), 12.sp),
                                        maxLines = 1
                                    )
                                    if (cfg.showProgressBar) {
                                        GlanceSpacer(GlanceModifier.height(8.dp))
                                        GlanceProgressBar(snap.progressFraction, theme.accent, theme.surfaceColor)
                                    }
                                }
                            }

                            GlanceSpacer(GlanceModifier.height(10.dp))

                            GlanceRow(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .cornerRadius(18.dp)
                                    .background(theme.surfaceColor)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                            ) {
                                if (cfg.showFavorite) {
                                    GlanceTransportButton(
                                        symbol = if (snap.isFavorite) "❤" else "♡",
                                        action = MelovishWidgetActionCallback.ACT_FAVORITE,
                                        bgColor = Color.Transparent,
                                        fgColor = if (snap.isFavorite) Color(0xFFFF2A55) else theme.textSecondary,
                                        sizeDp = 32.dp,
                                        fontSp = 15f
                                    )
                                    GlanceSpacer(GlanceModifier.defaultWeight())
                                }
                                GlanceTransportButton("⏮", MelovishWidgetActionCallback.ACT_PREV, Color.Transparent, theme.textPrimary, 34.dp, 14f)
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                GlanceTransportButton(
                                    if (snap.isPlaying) "⏸" else "▶",
                                    MelovishWidgetActionCallback.ACT_PLAY_PAUSE,
                                    theme.accent,
                                    Color.White,
                                    40.dp,
                                    15f
                                )
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                GlanceTransportButton("⏭", MelovishWidgetActionCallback.ACT_NEXT, Color.Transparent, theme.textPrimary, 34.dp, 14f)
                                if (cfg.showShuffle) {
                                    GlanceSpacer(GlanceModifier.defaultWeight())
                                    GlanceTransportButton(
                                        "🔀",
                                        MelovishWidgetActionCallback.ACT_SHUFFLE,
                                        Color.Transparent,
                                        if (snap.isShuffleOn) theme.accent else theme.textSecondary,
                                        32.dp,
                                        13f
                                    )
                                }
                                if (cfg.showRepeat) {
                                    GlanceSpacer(GlanceModifier.defaultWeight())
                                    GlanceTransportButton(
                                        if (snap.repeatMode == Player.REPEAT_MODE_ONE) "🔂" else "🔁",
                                        MelovishWidgetActionCallback.ACT_REPEAT,
                                        Color.Transparent,
                                        if (snap.repeatMode != Player.REPEAT_MODE_OFF) theme.accent else theme.textSecondary,
                                        32.dp,
                                        13f
                                    )
                                }
                            }

                            if (isTallHeight && (cfg.showMiniQueue || cfg.preset == WidgetPresetTemplate.QUEUE_CARD) && snap.upNextTracks.isNotEmpty()) {
                                GlanceSpacer(GlanceModifier.height(10.dp))
                                GlanceText(
                                    text = "Up Next",
                                    style = GlanceTextStyle(ColorProvider(theme.accent), 11.sp, GlanceFontWeight.Bold),
                                    maxLines = 1
                                )
                                GlanceSpacer(GlanceModifier.height(5.dp))
                                snap.upNextTracks.take(2).forEachIndexed { idx, tr ->
                                    GlanceRow(
                                        modifier = GlanceModifier
                                            .fillMaxWidth()
                                            .cornerRadius(10.dp)
                                            .background(theme.surfaceColor)
                                            .clickable(
                                                actionRunCallback<MelovishWidgetActionCallback>(
                                                    actionParametersOf(
                                                        MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_PLAY_TRACK,
                                                        MelovishWidgetActionCallback.KEY_SONG_ID to tr.id
                                                    )
                                                )
                                            )
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                                    ) {
                                        GlanceText("▶ ", style = GlanceTextStyle(ColorProvider(theme.accent), 10.sp))
                                        GlanceText(
                                            text = "${tr.title} • ${tr.artist}",
                                            style = GlanceTextStyle(ColorProvider(theme.textPrimary), 11.5.sp, GlanceFontWeight.Medium),
                                            maxLines = 1
                                        )
                                    }
                                    if (idx == 0) GlanceSpacer(GlanceModifier.height(5.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@UnstableApi
class MelovishWidgetCustomReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidgetCustom()
}

// =========================================================================
// 📌 IN-APP WIDGET STUDIO CUSTOMIZER SCREEN (PRESETS + LIVE PREVIEW)
// =========================================================================

@UnstableApi
@Composable
fun WidgetStudioCustomizerScreen(
    manager: MusicManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    var config by remember { mutableStateOf(MelovishWidgetStore.loadCustomConfig(context)) }
    val activeSong = manager.currentSong
    var previewArt by remember(activeSong?.id) {
        mutableStateOf(activeSong?.let { manager.getCachedAlbumArt(it.id) })
    }
    LaunchedEffect(activeSong?.id) {
        if (activeSong != null && (previewArt == null || previewArt?.isRecycled == true)) {
            previewArt = manager.loadAlbumArtAsync(activeSong)
        }
    }
    val safePreviewArt = previewArt?.takeIf { !it.isRecycled }

    fun updateConfig(newCfg: WidgetCustomConfig) {
        config = newCfg
        MelovishWidgetStore.saveCustomConfig(context, newCfg)
    }

    fun applyPresetTemplate(preset: WidgetPresetTemplate) {
        val next = when (preset) {
            WidgetPresetTemplate.MINIMAL_ART -> config.copy(
                preset = preset,
                artSize = WidgetArtSize.SMALL,
                artScale = 1.0f,
                showFavorite = false,
                showShuffle = false,
                showRepeat = false,
                showProgressBar = false,
                showMiniQueue = false
            )
            WidgetPresetTemplate.SPLIT_CONTROLS -> config.copy(
                preset = preset,
                artSize = WidgetArtSize.MEDIUM,
                artScale = 1.0f,
                showFavorite = true,
                showShuffle = true,
                showRepeat = false,
                showProgressBar = true,
                showMiniQueue = false
            )
            WidgetPresetTemplate.VINYL_GLASS -> config.copy(
                preset = preset,
                artSize = WidgetArtSize.LARGE,
                artScale = 1.05f,
                cornerStyle = WidgetCornerStyle.PILL,
                showFavorite = true,
                showShuffle = true,
                showRepeat = false,
                showProgressBar = true,
                showMiniQueue = false
            )
            WidgetPresetTemplate.QUEUE_CARD -> config.copy(
                preset = preset,
                artSize = WidgetArtSize.MEDIUM,
                artScale = 1.0f,
                showFavorite = true,
                showShuffle = true,
                showRepeat = true,
                showProgressBar = true,
                showMiniQueue = true
            )
        }
        updateConfig(next)
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassBackButton(
                isDark = isDark,
                onClick = {
                    manager.triggerHapticFeedback(false)
                    onBack()
                }
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text("Home Screen Widgets", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("Customize your Melovish Glass Custom Widget live", color = Color(0xFF64748B), fontSize = 12.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 130.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Real-Time Liquid Glass Widget Preview Card
            item(key = "widget_live_preview") {
                val previewDark = when (config.themeMode) {
                    WidgetThemeMode.MATCH_APP -> isDark
                    WidgetThemeMode.ALWAYS_DARK -> true
                    WidgetThemeMode.ALWAYS_LIGHT -> false
                    WidgetThemeMode.ALBUM_ART_TINT -> isDark
                }
                val previewBg = when (config.themeMode) {
                    WidgetThemeMode.ALBUM_ART_TINT -> accent.copy(alpha = (config.glassOpacity * 0.42f).coerceIn(0.18f, 0.55f))
                    else -> if (previewDark) Color(0xFF0B1120).copy(alpha = config.glassOpacity)
                    else Color(0xFFF8FAFC).copy(alpha = config.glassOpacity)
                }
                val previewText = if (previewDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                val previewSub = if (previewDark) Color(0xFFCBD5E1) else Color(0xFF475569)
                val previewCorner = RoundedCornerShape(config.cornerStyle.radiusDp.dp)
                val artSizeDp = (config.artSize.baseDp * config.artScale).roundToInt().coerceIn(42, 118).dp
                val artShape = if (config.preset == WidgetPresetTemplate.VINYL_GLASS) CircleShape
                else RoundedCornerShape((config.cornerStyle.radiusDp - 6).coerceAtLeast(8).dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(16.dp, previewCorner, spotColor = accent.copy(alpha = 0.28f))
                        .clip(previewCorner)
                        .background(previewBg)
                        .border(1.3.dp, glassBorderBrush, previewCorner)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(artSizeDp)
                                .clip(artShape)
                                .background(Color(0xFF1E293B))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), artShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (safePreviewArt != null) {
                                Image(
                                    bitmap = safePreviewArt.asImageBitmap(),
                                    contentDescription = "Preview Art",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("🎵", fontSize = 26.sp)
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LIVE PREVIEW",
                                color = accent,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = activeSong?.title ?: "Midnight Melodies",
                                color = previewText,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeSong?.artist?.ifBlank { "Melovish Studio" } ?: "Melovish Studio",
                                color = previewSub,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (config.showProgressBar) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(previewSub.copy(alpha = 0.25f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.58f)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(accent)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (previewDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.05f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (config.showFavorite) {
                            Text("❤", color = Color(0xFFFF2A55), fontSize = 15.sp)
                        }
                        Text("⏮", color = previewText, fontSize = 16.sp)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (manager.isPlaying) "⏸" else "▶", color = Color.White, fontSize = 15.sp)
                        }
                        Text("⏭", color = previewText, fontSize = 16.sp)
                        if (config.showShuffle) {
                            Text("🔀", color = accent, fontSize = 14.sp)
                        }
                        if (config.showRepeat) {
                            Text("🔁", color = accent, fontSize = 14.sp)
                        }
                    }

                    AnimatedVisibility(
                        visible = config.showMiniQueue,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Up Next", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            val previewQueue = manager.playbackQueue.take(2)
                            if (previewQueue.isEmpty()) {
                                Text("Queue tracks appear here when resized tall", color = previewSub, fontSize = 11.sp)
                            } else {
                                previewQueue.forEach { qSong ->
                                    Text(
                                        text = "▶ ${qSong.title}",
                                        color = previewText,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Option B: 4 Instant Preset Templates
            item(key = "widget_presets") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Preset Layouts", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WidgetPresetTemplate.values().toList(), key = { it.name }) { preset ->
                            val isSel = config.preset == preset
                            Column(
                                modifier = Modifier
                                    .width(136.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSel) accent.copy(alpha = 0.20f) else cardBg)
                                    .border(
                                        1.2.dp,
                                        if (isSel) accentBorderBrush else glassBorderBrush,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .pressScale()
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        applyPresetTemplate(preset)
                                    }
                                    .padding(12.dp)
                            ) {
                                Text(preset.label, color = if (isSel) accent else textColor, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(preset.subtitle, color = Color(0xFF64748B), fontSize = 10.5.sp, maxLines = 2)
                            }
                        }
                    }
                }
            }

            // 3. Option A: Album Art Size + Continuous Scale & Glass Opacity Sliders
            item(key = "widget_art_and_glass") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("Album Art & Glass Style", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)

                    LiquidGlassSegmentedBar(
                        items = WidgetArtSize.values().map { it.label },
                        selectedIndex = WidgetArtSize.values().indexOf(config.artSize).coerceAtLeast(0),
                        onItemSelected = { idx ->
                            updateConfig(config.copy(artSize = WidgetArtSize.values()[idx]))
                        },
                        manager = manager,
                        height = 40.dp,
                        cornerRadius = 20.dp,
                        fontSize = 11.5.sp
                    )

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Fine Art Scale", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${(config.artScale * 100).roundToInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        MelovishPillSlider(
                            value = config.artScale,
                            valueRange = 0.65f..1.35f,
                            onValueChange = { v ->
                                val snapped = (v * 20f).roundToInt() / 20f
                                if (snapped != config.artScale) updateConfig(config.copy(artScale = snapped))
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 10
                        )
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Frosted Glass Opacity", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${(config.glassOpacity * 100).roundToInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        MelovishPillSlider(
                            value = config.glassOpacity,
                            valueRange = 0.15f..1.0f,
                            onValueChange = { v ->
                                val snapped = (v * 20f).roundToInt() / 20f
                                if (snapped != config.glassOpacity) updateConfig(config.copy(glassOpacity = snapped))
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 10
                        )
                    }

                    Text("Corner Radius", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    LiquidGlassSegmentedBar(
                        items = WidgetCornerStyle.values().map { it.label },
                        selectedIndex = WidgetCornerStyle.values().indexOf(config.cornerStyle).coerceAtLeast(0),
                        onItemSelected = { idx ->
                            updateConfig(config.copy(cornerStyle = WidgetCornerStyle.values()[idx]))
                        },
                        manager = manager,
                        height = 38.dp,
                        cornerRadius = 19.dp,
                        fontSize = 11.5.sp
                    )

                    Text("Widget Theme Mode", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    LiquidGlassSegmentedBar(
                        items = WidgetThemeMode.values().map { it.label },
                        selectedIndex = WidgetThemeMode.values().indexOf(config.themeMode).coerceAtLeast(0),
                        onItemSelected = { idx ->
                            updateConfig(config.copy(themeMode = WidgetThemeMode.values()[idx]))
                        },
                        manager = manager,
                        height = 38.dp,
                        cornerRadius = 19.dp,
                        fontSize = 10.5.sp
                    )
                }
            }

            // 4. Button & Element Toggles
            item(key = "widget_toggles") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Visible Controls", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    SettingSwitchRow("❤", "Favourite Button", "Like or unlike active track from home screen", config.showFavorite, textColor, accent) {
                        manager.triggerHapticFeedback(false)
                        updateConfig(config.copy(showFavorite = it))
                    }
                    SettingSwitchRow("🔀", "Shuffle Button", "Toggle shuffle right on the widget", config.showShuffle, textColor, accent) {
                        manager.triggerHapticFeedback(false)
                        updateConfig(config.copy(showShuffle = it))
                    }
                    SettingSwitchRow("🔁", "Repeat Button", "Cycle repeat all / one / off", config.showRepeat, textColor, accent) {
                        manager.triggerHapticFeedback(false)
                        updateConfig(config.copy(showRepeat = it))
                    }
                    SettingSwitchRow("━", "Progress Bar", "Accent progress bar under track info", config.showProgressBar, textColor, accent) {
                        manager.triggerHapticFeedback(false)
                        updateConfig(config.copy(showProgressBar = it))
                    }
                    SettingSwitchRow("≡", "Mini Up-Next Queue", "Show clickable queue rows when resized tall", config.showMiniQueue, textColor, accent) {
                        manager.triggerHapticFeedback(false)
                        updateConfig(config.copy(showMiniQueue = it))
                    }
                }
            }

            // 5. Available Home Screen Widgets Guide + Sync Now Button
            item(key = "widget_available_info") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("4 Available Melovish Widgets", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "• Melovish 4×1 — Compact Frosted Pill\n• Melovish 4×2 — Album Art + Controls Card\n• Melovish 4×4 — Studio Hub with Queue & Favourites\n• Melovish Custom — Resizable widget controlled by this screen",
                        color = Color(0xFF64748B),
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            MelovishWidgetStore.syncFromManager(context, manager)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp).pressScale()
                    ) {
                        Text("Refresh All Home Screen Widgets", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

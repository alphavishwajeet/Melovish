package com.melovish.player

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.os.UserManager
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.layout.Alignment as GlanceAlignment
import androidx.glance.layout.Box as GlanceBox
import androidx.glance.layout.Column as GlanceColumn
import androidx.glance.layout.ContentScale as GlanceContentScale
import androidx.glance.layout.Row as GlanceRow
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

// =========================================================================
// 📌 REACTIVE GLANCE STATE KEYS (GUARANTEES INSTANT PLAY/PAUSE RECOMPOSITION)
// =========================================================================

internal object WidgetGlanceStateKeys {
    val REV = longPreferencesKey("mw_rev")
    val SONG_ID = longPreferencesKey("mw_song_id")
    val IS_PLAYING = booleanPreferencesKey("mw_is_playing")
    val IS_FAV = booleanPreferencesKey("mw_is_fav")
    val IS_SHUFFLE = booleanPreferencesKey("mw_is_shuffle")
    val REPEAT_MODE = intPreferencesKey("mw_repeat_mode")
    val POSITION_MS = longPreferencesKey("mw_pos_ms")
    val DURATION_MS = longPreferencesKey("mw_dur_ms")
    val PROGRESS = floatPreferencesKey("mw_progress")
}

// =========================================================================
// 📌 DIRECT-BOOT & STORAGE SAFETY GUARD
// =========================================================================

internal fun isWidgetStorageUnlocked(context: Context): Boolean {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val um = context.applicationContext.getSystemService(Context.USER_SERVICE) as? UserManager
            um?.isUserUnlocked ?: true
        } else {
            true
        }
    } catch (_: Throwable) {
        false
    }
}

internal fun safeWidgetPrefs(context: Context, name: String): SharedPreferences? {
    if (!isWidgetStorageUnlocked(context)) return null
    return try {
        context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    } catch (_: Throwable) {
        null
    }
}

// =========================================================================
// 📌 MELOVISH WIDGET ENGINE v6 — ENUMS & PER-WIDGET CONFIGURATION MODEL
// =========================================================================

enum class WidgetSlotKind(val shortLabel: String, val displayName: String) {
    BAR_4X1("4×1 BAR", "4×1 Glass Bar"),
    CARD_4X2("4×2 CARD", "4×2 Glass Card"),
    POSTER_4X6("4×6 POSTER", "4×6 Hero Poster"),
    CUSTOM("CUSTOM", "Custom Resizable")
}

enum class WidgetLayoutTemplate(val label: String, val subtitle: String) {
    EDGE_ART_CARD("Edge Art Card", "Symmetrical cover & bold control deck"),
    LIQUID_PILL("Liquid Pill", "Sleek compact 4×1 horizontal bar"),
    HERO_POSTER("Hero Poster", "Big upper-half art & deck below (4×6)"),
    MINIMAL_STACK("Minimal Stack", "Clean centered typography & controls")
}

enum class WidgetArtFitMode(val label: String) {
    FRAMED_SYMMETRY("Framed Symmetry"),
    EDGE_TO_EDGE("Edge-to-Edge")
}

enum class WidgetArtShapeMode(val label: String) {
    ROUNDED("Rounded"),
    CIRCLE("Vinyl Disc"),
    FLUSH("Flush")
}

enum class WidgetSurfaceStyle(val label: String) {
    FLAT_MINIMAL("Flat Minimal"),
    LIQUID_GLASS("Liquid Glass"),
    SCULPTED_3D("3D Sculpted"),
    FROSTED_DIALOG("Frosted Dialog")
}

enum class WidgetBackdropMode(val label: String) {
    WALLPAPER_THROUGH("Wallpaper Through"),
    BLURRED_ART("Blurred Art"),
    AMBIENT_ORBS("Ambient Orbs")
}

enum class WidgetTintMode(val label: String) {
    PURE_GLASS("Pure Glass"),
    ALBUM_AURA("Album Aura"),
    APP_ACCENT("App Accent"),
    CUSTOM_COLOR("Custom Colour")
}

enum class WidgetContrastMode(val label: String) {
    AUTO("Auto"),
    LIGHT_TEXT("Light Text"),
    DARK_TEXT("Dark Text")
}

enum class WidgetControlStyle(val label: String, val subtitle: String) {
    MELOVISH_GLASS("Glass Glow", "Frosted disc & soft halo"),
    NEO_CAPSULE("Neo Capsule", "Wide pill play & sharp skips"),
    RING_HALO("Ring Halo", "Luminous rim & sleek icons"),
    SOLID_STUDIO("Solid Studio", "Bold studio disc & chevrons"),
    MINIMAL_PURE("Minimal Pure", "Frameless clean vectors")
}

enum class WidgetProgressStyle(val label: String) {
    SLEEK_PILL("Sleek Pill"),
    GLASS_ORB("Glass Orb"),
    WAVEFORM_BARS("Waveform"),
    VOLUME_PILL("Volume")
}

enum class WidgetSourceType(val label: String) {
    ACTIVE_QUEUE("Active Queue"),
    SAVED_QUEUE("Saved Queue"),
    FOLDER("Folder"),
    PLAYLIST("Playlist"),
    FAVORITES("Favourites"),
    ALL_SONGS("All Songs")
}

@Immutable
data class WidgetTrackEntry(
    val id: Long,
    val title: String,
    val artist: String
)

@Immutable
data class PlacedWidgetEntry(
    val appWidgetId: Int,
    val slotKind: WidgetSlotKind,
    val config: WidgetInstanceConfig
)

@Immutable
data class WidgetInstanceConfig(
    val layout: WidgetLayoutTemplate = WidgetLayoutTemplate.EDGE_ART_CARD,
    val artFitMode: WidgetArtFitMode = WidgetArtFitMode.FRAMED_SYMMETRY,
    val artShape: WidgetArtShapeMode = WidgetArtShapeMode.ROUNDED,
    val surfaceStyle: WidgetSurfaceStyle = WidgetSurfaceStyle.FROSTED_DIALOG,
    val backdropMode: WidgetBackdropMode = WidgetBackdropMode.BLURRED_ART,
    val artBlurStrength: Float = 0.68f,
    val surfaceOpacity: Float = 0.56f,
    val tintMode: WidgetTintMode = WidgetTintMode.ALBUM_AURA,
    val customTintArgb: Int = 0xFF7C3AED.toInt(),
    val tintIntensity: Float = 0.50f,
    val contrastMode: WidgetContrastMode = WidgetContrastMode.AUTO,
    val cornerRadiusDp: Int = 26,
    val widthPercent: Int = 100,
    val heightPercent: Int = 100,
    val innerPaddingDp: Int = 12,
    val artScale: Float = 1.0f,
    val titleFontSp: Int = 16,
    val playButtonSizeDp: Int = 46,
    val actionButtonSizeDp: Int = 32,
    val controlStyle: WidgetControlStyle = WidgetControlStyle.MELOVISH_GLASS,
    val progressStyle: WidgetProgressStyle = WidgetProgressStyle.SLEEK_PILL,
    val progressOpacity: Float = 0.85f,
    val showArtwork: Boolean = true,
    val showSourcePill: Boolean = true,
    val showProgressBar: Boolean = true,
    val showTimestamps: Boolean = true,
    val showFavorite: Boolean = true,
    val showShuffleRepeat: Boolean = true,
    val showOutputPill: Boolean = false,
    val showVolumeControls: Boolean = false,
    val showMiniQueue: Boolean = true,
    val sourceType: WidgetSourceType = WidgetSourceType.ACTIVE_QUEUE,
    val sourceValue: String = "",
    val sourceDisplayLabel: String = "Queue",
    val shuffleOnPlay: Boolean = false
) {
    fun shortSourceChip(): String {
        return when (sourceType) {
            WidgetSourceType.ACTIVE_QUEUE -> "Queue"
            WidgetSourceType.SAVED_QUEUE -> sourceDisplayLabel.ifBlank { "Saved Queue" }
            WidgetSourceType.FAVORITES -> "Favourites"
            WidgetSourceType.ALL_SONGS -> "All Songs"
            WidgetSourceType.FOLDER -> sourceDisplayLabel.ifBlank { sourceValue.ifBlank { "Folder" } }
            WidgetSourceType.PLAYLIST -> sourceDisplayLabel.ifBlank { sourceValue.ifBlank { "Playlist" } }
        }
    }
}

@Immutable
data class MelovishWidgetSnapshot(
    val songId: Long = -1L,
    val title: String = "Melovish",
    val artist: String = "Tap play to start listening",
    val sectionName: String = "NOW PLAYING",
    val isPlaying: Boolean = false,
    val isFavorite: Boolean = false,
    val isShuffleOn: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progressFraction: Float = 0f,
    val isDarkMode: Boolean = true,
    val accentArgb: Int = 0xFF7C3AED.toInt(),
    val frostedOpacity: Float = 0.52f,
    val artPrimaryArgb: Int = 0xFF1E293B.toInt(),
    val artSecondaryArgb: Int = 0xFF334155.toInt(),
    val artGlowArgb: Int = 0xFF00B4D8.toInt(),
    val outputDeviceLabel: String = "Phone",
    val volumeFraction: Float = 0.65f,
    val upNextTracks: List<WidgetTrackEntry> = emptyList(),
    val favoriteTracks: List<WidgetTrackEntry> = emptyList()
)

internal fun formatWidgetTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}

internal fun formatWidgetRemaining(posMs: Long, durMs: Long): String {
    if (durMs <= 0L) return "-0:00"
    val rem = (durMs - posMs).coerceAtLeast(0L)
    return "-${formatWidgetTime(rem)}"
}

// =========================================================================
// 📌 PURE-FRACTIONAL SHARED LAYOUT SPEC (SINGLE-BOX CENTERED TOUCH RIPPLE)
// =========================================================================

internal enum class WidgetVectorGlyph {
    PLAY, PAUSE, PREV, NEXT, HEART_ON, HEART_OFF, SHUFFLE, REPEAT, REPEAT_ONE, VOL_DOWN, VOL_UP, AUDIO_OUTPUT
}

@Immutable
internal data class ResolvedWidgetPalette(
    val isDarkTextSurface: Boolean,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val tintColor: Color,
    val pillBg: Color,
    val trackBgArgb: Int,
    val playBgArgb: Int?,
    val playFgArgb: Int,
    val playRingArgb: Int?,
    val playGlowArgb: Int?,
    val isPlayCapsule: Boolean
)

@Immutable
internal data class UnifiedCardSpec(
    val effectiveLayout: WidgetLayoutTemplate,
    val showFavOnPill: Boolean,
    val showVolOnHero: Boolean,
    val showQueueOnHero: Boolean,
    val queueCountOnHero: Int,
    val edgeArtSlots: Int,
    val edgeTotalSlots: Int
)

internal fun resolveUnifiedCardSpec(
    cardWDp: Float,
    cardHDp: Float,
    cfg: WidgetInstanceConfig,
    snap: MelovishWidgetSnapshot
): UnifiedCardSpec {
    val aspect = (cardWDp / cardHDp.coerceAtLeast(1f)).coerceIn(0.42f, 5.5f)
    val effectiveLayout = when {
        (cardHDp < 88f || aspect >= 3.1f) && cfg.layout != WidgetLayoutTemplate.MINIMAL_STACK -> WidgetLayoutTemplate.LIQUID_PILL
        else -> cfg.layout
    }
    val showFavPill = cfg.showFavorite && aspect >= 3.0f
    val showVolHero = effectiveLayout == WidgetLayoutTemplate.HERO_POSTER && cfg.showVolumeControls && aspect <= 1.05f && cardHDp >= 245f
    val showQueueHero = effectiveLayout == WidgetLayoutTemplate.HERO_POSTER && cfg.showMiniQueue && snap.upNextTracks.isNotEmpty() && aspect <= 0.98f && cardHDp >= 280f
    val queueCount = if (showQueueHero) {
        if (cardHDp >= 340f && !showVolHero) snap.upNextTracks.size.coerceAtMost(2) else 1
    } else 0

    // Every transport button permanently owns 1 single slot -> 1 clean centered ripple on every tap
    val naturalArtFrac = (cardHDp / cardWDp.coerceAtLeast(1f)).coerceIn(0.22f, 0.48f)
    val edgeArtSlots: Int
    val edgeTotalSlots: Int
    if (!cfg.showArtwork) {
        edgeArtSlots = 0
        edgeTotalSlots = if (cfg.showShuffleRepeat) 5 else 3
    } else if (cfg.showShuffleRepeat) {
        edgeArtSlots = when {
            naturalArtFrac >= 0.405f -> 4 // 4/9 = 44.4% (Standard 4×2)
            naturalArtFrac >= 0.33f -> 3  // 3/8 = 37.5% (Wide 5×2)
            else -> 2                     // 2/7 = 28.6% (Ultra-wide)
        }
        edgeTotalSlots = edgeArtSlots + 5
    } else {
        edgeArtSlots = if (naturalArtFrac >= 0.32f) 2 else 1 // 2/5 = 40.0% or 1/4 = 25.0%
        edgeTotalSlots = edgeArtSlots + 3
    }

    return UnifiedCardSpec(
        effectiveLayout = effectiveLayout,
        showFavOnPill = showFavPill,
        showVolOnHero = showVolHero,
        showQueueOnHero = showQueueHero,
        queueCountOnHero = queueCount,
        edgeArtSlots = edgeArtSlots,
        edgeTotalSlots = edgeTotalSlots
    )
}

// =========================================================================
// 📌 CRYSTAL-CLEAR NATIVE-DPI UNIFIED CANVAS RENDERER (ZERO HERO BLUR!)
// =========================================================================

internal object MelovishWidgetRenderer {

    // KB-bounded caches sized for native-DPI cards, trimmed aggressively under memory pressure
    private val staticCardCache = object : LruCache<String, Bitmap>(12288) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val plateCache = object : LruCache<String, Bitmap>(6144) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val heroArtCache = object : LruCache<String, Bitmap>(4096) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val blurredBackdropCache = object : LruCache<String, Bitmap>(512) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val glyphCache = object : LruCache<String, Bitmap>(2048) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val boldTypeface: Typeface = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.SANS_SERIF, 800, false)
        } else {
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    } catch (_: Throwable) {
        Typeface.DEFAULT_BOLD
    }

    private val semiBoldTypeface: Typeface = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.SANS_SERIF, 600, false)
        } else {
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    } catch (_: Throwable) {
        Typeface.SANS_SERIF
    }

    private val regularTypeface: Typeface = try {
        Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    } catch (_: Throwable) {
        Typeface.DEFAULT
    }

    init {
        try {
            MelovishApp.registerTrimMemoryListener { level ->
                trimMemory(level)
            }
        } catch (_: Throwable) {}
    }

    fun clearArtCaches() {
        try {
            staticCardCache.evictAll()
            plateCache.evictAll()
            heroArtCache.evictAll()
            blurredBackdropCache.evictAll()
        } catch (_: Throwable) {}
    }

    fun trimMemory(level: Int) {
        try {
            when {
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                    level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
                    staticCardCache.evictAll()
                    plateCache.evictAll()
                    heroArtCache.evictAll()
                    blurredBackdropCache.evictAll()
                    glyphCache.evictAll()
                }
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                    level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                    staticCardCache.trimToSize(2048)
                    plateCache.trimToSize(1024)
                    heroArtCache.trimToSize(768)
                    blurredBackdropCache.trimToSize(128)
                    glyphCache.trimToSize(768)
                }
            }
        } catch (_: Throwable) {}
    }

    private fun safeFallbackBitmap(): Bitmap {
        return Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    }

    private fun quantizeGlyphPx(px: Float): Int {
        return ((ceil(px.toDouble()).toInt() + 7) / 8 * 8).coerceIn(48, 224)
    }

    fun resolveTintArgb(cfg: WidgetInstanceConfig, snap: MelovishWidgetSnapshot): Int {
        return when (cfg.tintMode) {
            WidgetTintMode.PURE_GLASS -> if (snap.isDarkMode) 0xFFCBD5E1.toInt() else 0xFF64748B.toInt()
            WidgetTintMode.ALBUM_AURA -> snap.artGlowArgb
            WidgetTintMode.APP_ACCENT -> snap.accentArgb
            WidgetTintMode.CUSTOM_COLOR -> cfg.customTintArgb
        }
    }

    private fun ensureContrastSafeAccent(argb: Int, isDarkSurface: Boolean): Int {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        if (isDarkSurface) {
            hsv[2] = hsv[2].coerceAtLeast(0.84f)
            if (hsv[0] in 210f..275f) {
                hsv[1] = hsv[1].coerceAtMost(0.76f)
                hsv[2] = hsv[2].coerceAtLeast(0.92f)
            }
        } else {
            hsv[2] = hsv[2].coerceAtMost(0.50f)
            hsv[1] = hsv[1].coerceAtLeast(0.60f)
        }
        return AndroidColor.HSVToColor(hsv)
    }

    fun resolvePalette(cfg: WidgetInstanceConfig, snap: MelovishWidgetSnapshot): ResolvedWidgetPalette {
        val tintArgb = resolveTintArgb(cfg, snap)
        val tintCol = Color(tintArgb)

        val autoDarkSurface = when {
            cfg.backdropMode == WidgetBackdropMode.BLURRED_ART -> true
            cfg.tintMode == WidgetTintMode.CUSTOM_COLOR && cfg.tintIntensity >= 0.45f -> luminance(tintArgb) < 0.56f
            cfg.surfaceStyle == WidgetSurfaceStyle.FLAT_MINIMAL && !snap.isDarkMode -> false
            cfg.surfaceStyle == WidgetSurfaceStyle.FROSTED_DIALOG && !snap.isDarkMode && cfg.backdropMode == WidgetBackdropMode.WALLPAPER_THROUGH -> false
            else -> snap.isDarkMode
        }

        val isDarkSurface = when (cfg.contrastMode) {
            WidgetContrastMode.LIGHT_TEXT -> true
            WidgetContrastMode.DARK_TEXT -> false
            WidgetContrastMode.AUTO -> autoDarkSurface
        }

        val textPrimary = if (isDarkSurface) Color(0xFFF8FAFC) else Color(0xFF0F172A)
        val textSecondary = if (isDarkSurface) Color(0xDCE2E8F0) else Color(0xD4334155)
        val rawAccentArgb = when (cfg.tintMode) {
            WidgetTintMode.PURE_GLASS -> if (isDarkSurface) 0xFFFFFFFF.toInt() else 0xFF0F172A.toInt()
            WidgetTintMode.ALBUM_AURA -> snap.artGlowArgb
            WidgetTintMode.APP_ACCENT -> snap.accentArgb
            WidgetTintMode.CUSTOM_COLOR -> tintArgb
        }
        val safeAccentArgb = if (cfg.tintMode == WidgetTintMode.PURE_GLASS) {
            rawAccentArgb
        } else {
            ensureContrastSafeAccent(rawAccentArgb, isDarkSurface)
        }
        val accent = Color(safeAccentArgb)
        val accentIsBright = luminance(safeAccentArgb) > 0.60f

        val playBg: Int?
        val playFg: Int
        val playRing: Int?
        val playGlow: Int?
        var isCapsule = false

        when (cfg.controlStyle) {
            WidgetControlStyle.MELOVISH_GLASS -> {
                playBg = withAlpha(safeAccentArgb, 0.90f)
                playFg = if (accentIsBright) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()
                playRing = withAlpha(AndroidColor.WHITE, 0.72f)
                playGlow = safeAccentArgb
            }
            WidgetControlStyle.NEO_CAPSULE -> {
                isCapsule = true
                playBg = if (isDarkSurface) 0xF2FFFFFF.toInt() else 0xEE0F172A.toInt()
                playFg = if (isDarkSurface) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()
                playRing = withAlpha(safeAccentArgb, 0.75f)
                playGlow = safeAccentArgb
            }
            WidgetControlStyle.RING_HALO -> {
                playBg = if (isDarkSurface) 0x26FFFFFF else 0x180F172A
                playFg = if (isDarkSurface) 0xFFFFFFFF.toInt() else 0xFF0F172A.toInt()
                playRing = safeAccentArgb
                playGlow = withAlpha(safeAccentArgb, 0.72f)
            }
            WidgetControlStyle.SOLID_STUDIO -> {
                playBg = safeAccentArgb
                playFg = if (accentIsBright) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()
                playRing = null
                playGlow = null
            }
            WidgetControlStyle.MINIMAL_PURE -> {
                playBg = null
                playFg = textPrimary.toArgb()
                playRing = null
                playGlow = null
            }
        }

        return ResolvedWidgetPalette(
            isDarkTextSurface = isDarkSurface,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            accent = accent,
            tintColor = tintCol,
            pillBg = if (isDarkSurface) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f),
            trackBgArgb = if (isDarkSurface) 0x4DFFFFFF else 0x380F172A,
            playBgArgb = playBg,
            playFgArgb = playFg,
            playRingArgb = playRing,
            playGlowArgb = playGlow,
            isPlayCapsule = isCapsule
        )
    }

    /**
     * Native-DPI Crystal-Clear Unified Renderer:
     * Renders at true device screen density (bounded safely inside Android's 6*W*H RemoteViews
     * memory cap) and returns an immutable Bitmap for fast zero-copy ashmem Binder transfer.
     */
    fun renderUnifiedCard(
        cardWDp: Float,
        cardHDp: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        artBitmap: Bitmap?,
        displayDensity: Float = 2.75f,
        maxBudgetPx: Float = 860_000f,
        isStudioPreview: Boolean = false
    ): Bitmap {
        return try {
            val safeWDp = cardWDp.coerceIn(110f, 640f)
            val safeHDp = cardHDp.coerceIn(36f, 680f)
            val aspect = (safeWDp / safeHDp).coerceIn(0.42f, 5.5f)

            val targetDensity = displayDensity.coerceIn(2.0f, 3.25f)
            val maxSide = if (isStudioPreview) 1080 else 1040
            val capArea = if (isStudioPreview) 760_000f else maxBudgetPx.coerceIn(260_000f, 920_000f)

            var w = (safeWDp * targetDensity).roundToInt().coerceIn(240, maxSide)
            var h = (safeHDp * targetDensity).roundToInt().coerceIn(88, maxSide)
            val area = w.toFloat() * h.toFloat()
            if (area > capArea) {
                val scale = sqrt(capArea / area)
                w = (w * scale).roundToInt().coerceIn(240, maxSide)
                h = (h * scale).roundToInt().coerceIn(88, maxSide)
            }

            val spec = resolveUnifiedCardSpec(safeWDp, safeHDp, cfg, snap)
            val palette = resolvePalette(cfg, snap)
            val safeArt = artBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }

            val refW: Float
            val refH: Float
            when (spec.effectiveLayout) {
                WidgetLayoutTemplate.LIQUID_PILL -> { refW = 310f; refH = 74f }
                WidgetLayoutTemplate.HERO_POSTER -> { refW = 270f; refH = 340f }
                WidgetLayoutTemplate.MINIMAL_STACK -> { refW = 300f; refH = 152f }
                else -> { refW = 310f; refH = 160f }
            }
            val unit = minOf(h / refH, w / refW).coerceAtLeast(0.55f)
            val cornerPx = (cfg.cornerRadiusDp.coerceIn(6, 36) * unit).coerceIn(8f, minOf(w, h) * 0.49f)

            val artToken = safeArt?.let { "${snap.songId}_${System.identityHashCode(it)}" } ?: "none"
            val upNextToken = if (spec.showQueueOnHero) {
                snap.upNextTracks.take(spec.queueCountOnHero).joinToString(",") { "${it.id}:${it.title}" }
            } else ""

            val staticKey = buildString(160) {
                append("v6|").append(w).append('|').append(h).append('|').append(spec.effectiveLayout.ordinal)
                append('|').append(spec.edgeArtSlots).append('|').append(spec.edgeTotalSlots)
                append('|').append(cfg.artFitMode.ordinal).append('|').append(cfg.artShape.ordinal)
                append('|').append(cfg.surfaceStyle.ordinal).append('|').append(cfg.backdropMode.ordinal)
                append('|').append((cfg.artBlurStrength * 100f).roundToInt())
                append('|').append((cfg.surfaceOpacity * 100f).roundToInt())
                append('|').append(cfg.tintMode.ordinal).append('|').append(cfg.customTintArgb)
                append('|').append((cfg.tintIntensity * 100f).roundToInt())
                append('|').append(cfg.contrastMode.ordinal).append('|').append(cfg.cornerRadiusDp)
                append('|').append(cfg.innerPaddingDp).append('|').append((cfg.artScale * 100f).roundToInt())
                append('|').append(cfg.titleFontSp).append('|').append(cfg.playButtonSizeDp)
                append('|').append(cfg.actionButtonSizeDp).append('|').append(cfg.showArtwork)
                append('|').append(cfg.showSourcePill).append('|').append(cfg.showOutputPill)
                append('|').append(cfg.showFavorite).append('|').append(cfg.showProgressBar)
                append('|').append(cfg.showTimestamps).append('|').append(cfg.shortSourceChip())
                append('|').append(snap.songId).append('|').append(snap.title).append('|').append(snap.artist)
                append('|').append(snap.outputDeviceLabel).append('|').append(snap.isDarkMode)
                append('|').append(snap.accentArgb).append('|').append(snap.artPrimaryArgb)
                append('|').append(snap.artSecondaryArgb).append('|').append(snap.artGlowArgb)
                append('|').append(artToken).append('|').append(spec.showVolOnHero)
                append('|').append(spec.queueCountOnHero).append('|').append(upNextToken)
            }

            var staticLayer = staticCardCache.get(staticKey)?.takeIf { !it.isRecycled && it.width == w && it.height == h }
            if (staticLayer == null) {
                staticLayer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val sc = AndroidCanvas(staticLayer)
                val plate = renderSurfacePlate(w, h, cornerPx, cfg, snap, safeArt)
                sc.drawBitmap(plate, 0f, 0f, null)

                when (spec.effectiveLayout) {
                    WidgetLayoutTemplate.LIQUID_PILL -> drawLiquidPillStatic(sc, w, h, unit, cornerPx, cfg, snap, safeArt, palette, spec)
                    WidgetLayoutTemplate.HERO_POSTER -> drawHeroPosterStatic(sc, w, h, unit, cornerPx, cfg, snap, safeArt, palette, spec)
                    WidgetLayoutTemplate.MINIMAL_STACK -> drawMinimalStackStatic(sc, w, h, unit, cfg, snap, palette)
                    else -> drawEdgeArtCardStatic(sc, w, h, unit, cornerPx, cfg, snap, safeArt, palette, spec)
                }
                staticCardCache.put(staticKey, staticLayer)
            }

            val work = staticLayer.copy(Bitmap.Config.ARGB_8888, true) ?: staticLayer
            val dc = AndroidCanvas(work)
            when (spec.effectiveLayout) {
                WidgetLayoutTemplate.LIQUID_PILL -> drawLiquidPillDynamic(dc, w, h, unit, cfg, snap, palette, spec)
                WidgetLayoutTemplate.HERO_POSTER -> drawHeroPosterDynamic(dc, w, h, unit, cfg, snap, palette, spec)
                WidgetLayoutTemplate.MINIMAL_STACK -> drawMinimalStackDynamic(dc, w, h, unit, cfg, snap, palette)
                else -> drawEdgeArtCardDynamic(dc, w, h, unit, cfg, snap, palette, spec)
            }

            // Produce an immutable Bitmap for RemoteViews so Android uses zero-copy ashmem Binder transfer
            if (!isStudioPreview) {
                val immutable = try {
                    work.copy(Bitmap.Config.ARGB_8888, false)
                } catch (_: Throwable) {
                    null
                }
                if (immutable != null && immutable !== work) {
                    if (work !== staticLayer && !work.isRecycled) {
                        try { work.recycle() } catch (_: Throwable) {}
                    }
                    immutable
                } else {
                    work
                }
            } else {
                work
            }
        } catch (_: OutOfMemoryError) {
            clearArtCaches()
            safeFallbackBitmap()
        } catch (_: Throwable) {
            safeFallbackBitmap()
        }
    }

    // ---------------------------------------------------------------------
    // 1. EDGE ART CARD (3 Equal Vertical Bands + Seamless Edge-to-Edge Fade)
    // ---------------------------------------------------------------------

    private fun edgeDeckLeftPx(w: Int, spec: UnifiedCardSpec): Float {
        return w * (spec.edgeArtSlots.toFloat() / spec.edgeTotalSlots.coerceAtLeast(1).toFloat())
    }

    private fun drawEdgeArtCardStatic(
        c: AndroidCanvas,
        w: Int,
        h: Int,
        unit: Float,
        cornerPx: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        safeArt: Bitmap?,
        palette: ResolvedWidgetPalette,
        spec: UnifiedCardSpec
    ) {
        val pad = (cfg.innerPaddingDp * unit).coerceIn(4f, minOf(w, h) * 0.14f)
        val deckLeft = edgeDeckLeftPx(w, spec)
        val slotW = w.toFloat() / spec.edgeTotalSlots.coerceAtLeast(1).toFloat()
        val isEdge = cfg.artFitMode == WidgetArtFitMode.EDGE_TO_EDGE

        if (cfg.showArtwork && spec.edgeArtSlots > 0) {
            if (isEdge) {
                val fadeW = (deckLeft + pad * 0.90f).coerceIn(h * 0.72f, w * 0.56f).roundToInt().coerceAtLeast(60)
                val sideBmp = renderEdgeSideArt(
                    artBitmap = safeArt,
                    widthPx = fadeW,
                    heightPx = h,
                    leftCornerPx = cornerPx,
                    accentArgb = palette.accent.toArgb()
                )
                c.drawBitmap(sideBmp, null, RectF(0f, 0f, fadeW.toFloat(), h.toFloat()), bitmapPaint)
            } else {
                val availH = (h - pad * 2f).coerceAtLeast(24f)
                val maxArtW = (deckLeft - pad * 1.35f).coerceAtLeast(24f)
                val maxSide = minOf(availH, maxArtW).coerceAtLeast(24f)
                val side = (maxSide * cfg.artScale).coerceIn(24f, maxSide)
                val artLeft = ((deckLeft - side) * 0.5f).coerceIn(pad * 0.6f, (deckLeft - side).coerceAtLeast(0f))
                val artTop = (h - side) * 0.5f
                drawAlbumArtOnCanvas(
                    c = c,
                    art = safeArt,
                    rect = RectF(artLeft, artTop, artLeft + side, artTop + side),
                    shape = cfg.artShape,
                    cardCornerPx = cornerPx,
                    unit = unit,
                    accentArgb = palette.accent.toArgb()
                )
            }
        }

        val textLeft = if (cfg.showArtwork) deckLeft + pad * 0.30f else pad
        val textRight = if (cfg.showFavorite) (w - slotW - pad * 0.12f) else (w - pad)
        val textMaxW = (textRight - textLeft).coerceAtLeast(30f)

        val topZoneTop = pad * 0.55f
        val topZoneBottom = h * 0.38f
        val showSrc = cfg.showSourcePill && h >= 100f
        val showArtist = h >= 76f

        val srcSize = (9.4f * unit).coerceIn(10f, 38f)
        val titleSize = (cfg.titleFontSp * 1.05f * unit).coerceIn(14f, 76f)
        val artistSize = ((cfg.titleFontSp - 3.5f) * 1.01f * unit).coerceIn(11f, 52f)

        val srcP = makeTextPaint(palette.accent.toArgb(), srcSize, boldTypeface, unit, palette.isDarkTextSurface)
        val titleP = makeTextPaint(palette.textPrimary.toArgb(), titleSize, boldTypeface, unit, palette.isDarkTextSurface)
        val artistP = makeTextPaint(palette.textSecondary.toArgb(), artistSize, regularTypeface, unit, palette.isDarkTextSurface)

        val lineGap = 2.8f * unit
        val blockH = (if (showSrc) textHeight(srcP) + lineGap * 0.6f else 0f) +
            textHeight(titleP) +
            (if (showArtist) lineGap + textHeight(artistP) else 0f)
        var y = topZoneTop + ((topZoneBottom - topZoneTop) - blockH).coerceAtLeast(0f) * 0.45f

        if (showSrc) {
            drawEllipsizedText(c, "▶ ${cfg.shortSourceChip().uppercase()}", textLeft, y, textMaxW, srcP)
            y += textHeight(srcP) + lineGap * 0.6f
        }
        drawEllipsizedText(c, snap.title, textLeft, y, textMaxW, titleP)
        y += textHeight(titleP) + lineGap
        if (showArtist) {
            drawEllipsizedText(c, snap.artist, textLeft, y, textMaxW, artistP)
        }
    }

    private fun drawEdgeArtCardDynamic(
        c: AndroidCanvas,
        w: Int,
        h: Int,
        unit: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        palette: ResolvedWidgetPalette,
        spec: UnifiedCardSpec
    ) {
        val pad = (cfg.innerPaddingDp * unit).coerceIn(4f, minOf(w, h) * 0.14f)
        val deckLeft = edgeDeckLeftPx(w, spec)
        val deckW = (w - deckLeft).coerceAtLeast(40f)
        val slotW = w.toFloat() / spec.edgeTotalSlots.coerceAtLeast(1).toFloat()

        val barCenterY = h * 0.50f
        val ctrlTop = h * 0.6667f
        val ctrlH = (h - ctrlTop).coerceAtLeast(22f)
        val ctrlCenterY = ctrlTop + ctrlH * 0.50f

        val btnCount = if (cfg.showShuffleRepeat) 5 else 3
        val cs = computeProportionalControlsPx(cfg, palette.isPlayCapsule, deckW, ctrlH * 0.90f, btnCount, unit)

        if (cfg.showFavorite) {
            val heartSz = cs.heartPx.coerceAtMost(h * 0.28f)
            val heartGlyph = if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF
            val heartTint = if (snap.isFavorite) 0xFFFF2A55.toInt() else palette.textSecondary.toArgb()
            val gPx = quantizeGlyphPx(heartSz)
            val heartBmp = renderControlGlyph(
                glyph = heartGlyph,
                controlStyle = cfg.controlStyle,
                tintArgb = heartTint,
                widthPx = gPx,
                heightPx = gPx,
                glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null
            )
            val heartCx = w - slotW * 0.50f
            stampCentered(c, heartBmp, heartCx, h * 0.185f, heartSz, heartSz)
        }

        if (cfg.showProgressBar) {
            val barLeft = if (cfg.showArtwork) deckLeft + pad * 0.30f else pad
            val barRight = w - pad
            val barH = (if (cfg.progressStyle == WidgetProgressStyle.WAVEFORM_BARS) 14f else 10f) * unit
            val barTop = barCenterY - barH * 0.5f
            if (barRight > barLeft + 20f) {
                drawProgressBarDirect(
                    c = c,
                    rect = RectF(barLeft, barTop, barRight, barTop + barH),
                    progressStyle = cfg.progressStyle,
                    fraction = snap.progressFraction,
                    accentArgb = palette.accent.toArgb(),
                    trackArgb = palette.trackBgArgb,
                    barOpacity = cfg.progressOpacity,
                    isDark = palette.isDarkTextSurface,
                    seed = snap.songId
                )
                val spaceBelowBar = (ctrlCenterY - cs.playHPx * 0.5f) - (barTop + barH)
                if (cfg.showTimestamps && spaceBelowBar >= 11f * unit) {
                    val tsSize = (8.8f * unit).coerceIn(9f, 34f)
                    val tsP = makeTextPaint(palette.textSecondary.toArgb(), tsSize, semiBoldTypeface, unit, palette.isDarkTextSurface)
                    val tsY = barTop + barH + 2f * unit
                    val barW = barRight - barLeft
                    drawEllipsizedText(c, formatWidgetTime(snap.positionMs), barLeft, tsY, barW * 0.48f, tsP)
                    val remText = formatWidgetRemaining(snap.positionMs, snap.durationMs)
                    val remW = tsP.measureText(remText)
                    drawEllipsizedText(c, remText, (barRight - remW).coerceAtLeast(barLeft + barW * 0.5f), tsY, barW * 0.48f, tsP)
                }
            }
        }

        drawTransportControlRow(
            c = c,
            left = deckLeft,
            right = w.toFloat(),
            centerY = ctrlCenterY,
            showShuffleRepeat = cfg.showShuffleRepeat,
            cs = cs,
            cfg = cfg,
            snap = snap,
            palette = palette
        )
    }

    // ---------------------------------------------------------------------
    // 2. LIQUID PILL (4×1 Slim Bar — Native DPI + Seamless Edge-to-Edge Fade)
    // ---------------------------------------------------------------------

    private fun drawLiquidPillStatic(
        c: AndroidCanvas,
        w: Int,
        h: Int,
        unit: Float,
        cornerPx: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        safeArt: Bitmap?,
        palette: ResolvedWidgetPalette,
        spec: UnifiedCardSpec
    ) {
        val pad = (cfg.innerPaddingDp * 0.72f * unit).coerceIn(4f, h * 0.16f)
        val btnCount = if (spec.showFavOnPill) 4 else 3
        val totalSlots = 4 + btnCount
        val splitX = w * (4f / totalSlots.toFloat())
        val isEdge = cfg.artFitMode == WidgetArtFitMode.EDGE_TO_EDGE

        var textLeft = pad
        if (cfg.showArtwork) {
            if (isEdge) {
                val fadeW = (h * 1.25f).coerceIn(h * 0.85f, splitX * 0.58f).roundToInt().coerceAtLeast(48)
                val sideBmp = renderEdgeSideArt(
                    artBitmap = safeArt,
                    widthPx = fadeW,
                    heightPx = h,
                    leftCornerPx = cornerPx,
                    accentArgb = palette.accent.toArgb()
                )
                c.drawBitmap(sideBmp, null, RectF(0f, 0f, fadeW.toFloat(), h.toFloat()), bitmapPaint)
                textLeft = fadeW * 0.78f
            } else {
                val availH = (h - pad * 2f).coerceAtLeast(22f)
                val side = (availH * cfg.artScale).coerceIn(22f, availH)
                val artTop = (h - side) * 0.5f
                drawAlbumArtOnCanvas(
                    c = c,
                    art = safeArt,
                    rect = RectF(pad, artTop, pad + side, artTop + side),
                    shape = cfg.artShape,
                    cardCornerPx = cornerPx,
                    unit = unit,
                    accentArgb = palette.accent.toArgb()
                )
                textLeft = pad + side + pad * 0.9f
            }
        }

        val textMaxW = (splitX - textLeft - pad * 0.35f).coerceAtLeast(30f)
        val titleSize = (cfg.titleFontSp * 0.96f * unit).coerceIn(13f, 60f)
        val artistSize = ((cfg.titleFontSp - 4f) * 0.94f * unit).coerceIn(10f, 44f)
        val titleP = makeTextPaint(palette.textPrimary.toArgb(), titleSize, boldTypeface, unit, palette.isDarkTextSurface)
        val artistP = makeTextPaint(palette.textSecondary.toArgb(), artistSize, regularTypeface, unit, palette.isDarkTextSurface)

        val showBar = cfg.showProgressBar && h >= 76f
        val barReserve = if (showBar) 10f * unit else 0f
        val availTextH = (h - pad * 2f - barReserve).coerceAtLeast(20f)
        val showArtist = availTextH >= textHeight(titleP) + textHeight(artistP) + 2f * unit

        val blockH = textHeight(titleP) + (if (showArtist) 2.5f * unit + textHeight(artistP) else 0f)
        var y = pad + (availTextH - blockH).coerceAtLeast(0f) * 0.5f
        drawEllipsizedText(c, snap.title, textLeft, y, textMaxW, titleP)
        if (showArtist) {
            y += textHeight(titleP) + 2.5f * unit
            val sub = if (cfg.showSourcePill && cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                "${cfg.shortSourceChip()} • ${snap.artist}"
            } else snap.artist
            drawEllipsizedText(c, sub, textLeft, y, textMaxW, artistP)
        }
    }

    private fun drawLiquidPillDynamic(
        c: AndroidCanvas,
        w: Int,
        h: Int,
        unit: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        palette: ResolvedWidgetPalette,
        spec: UnifiedCardSpec
    ) {
        val pad = (cfg.innerPaddingDp * 0.72f * unit).coerceIn(4f, h * 0.16f)
        val btnCount = if (spec.showFavOnPill) 4 else 3
        val totalSlots = 4 + btnCount
        val splitX = w * (4f / totalSlots.toFloat())
        val ctrlW = (w - splitX).coerceAtLeast(48f)
        val ctrlH = (h - pad * 1.4f).coerceAtLeast(24f)
        val cy = h * 0.5f
        val isEdge = cfg.artFitMode == WidgetArtFitMode.EDGE_TO_EDGE

        val cs = computeProportionalControlsPx(cfg, palette.isPlayCapsule, ctrlW, ctrlH, btnCount, unit)

        if (cfg.showProgressBar && h >= 76f) {
            val barLeft = if (!cfg.showArtwork) {
                pad
            } else if (isEdge) {
                (h * 1.25f).coerceIn(h * 0.85f, splitX * 0.58f) * 0.78f
            } else {
                pad + ((h - pad * 2f) * cfg.artScale).coerceIn(22f, h - pad * 2f) + pad * 0.9f
            }
            val barRight = splitX - pad * 0.45f
            if (barRight - barLeft > 24f) {
                val barH = 5.5f * unit
                val barTop = h - pad - barH
                drawProgressBarDirect(
                    c = c,
                    rect = RectF(barLeft, barTop, barRight, barTop + barH),
                    progressStyle = cfg.progressStyle,
                    fraction = snap.progressFraction,
                    accentArgb = palette.accent.toArgb(),
                    trackArgb = palette.trackBgArgb,
                    barOpacity = cfg.progressOpacity,
                    isDark = palette.isDarkTextSurface,
                    seed = snap.songId
                )
            }
        }

        val slotW = (w - splitX) / btnCount.toFloat()
        val primaryArgb = palette.textPrimary.toArgb()
        val playGlyph = if (snap.isPlaying) WidgetVectorGlyph.PAUSE else WidgetVectorGlyph.PLAY

        val secPx = quantizeGlyphPx(cs.secondaryPx)
        val skipPx = quantizeGlyphPx(cs.skipPx)
        val playWPx = quantizeGlyphPx(cs.playWPx)
        val playHPx = quantizeGlyphPx(cs.playHPx)

        var idx = 0
        if (spec.showFavOnPill) {
            val cx = splitX + (idx + 0.5f) * slotW
            val heartTint = if (snap.isFavorite) 0xFFFF2A55.toInt() else palette.textSecondary.toArgb()
            val heartBmp = renderControlGlyph(
                if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
                cfg.controlStyle, heartTint, secPx, secPx,
                glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null
            )
            stampCentered(c, heartBmp, cx, cy, cs.secondaryPx, cs.secondaryPx)
            idx++
        }
        val prevBmp = renderControlGlyph(WidgetVectorGlyph.PREV, cfg.controlStyle, primaryArgb, skipPx, skipPx)
        stampCentered(c, prevBmp, splitX + (idx + 0.5f) * slotW, cy, cs.skipPx, cs.skipPx)
        idx++

        val playBmp = renderControlGlyph(
            playGlyph, cfg.controlStyle, palette.playFgArgb,
            widthPx = playWPx, heightPx = playHPx,
            bgArgb = palette.playBgArgb, ringArgb = palette.playRingArgb,
            glowArgb = palette.playGlowArgb, isCapsule = palette.isPlayCapsule
        )
        stampCentered(c, playBmp, splitX + (idx + 0.5f) * slotW, cy, cs.playWPx, cs.playHPx)
        idx++

        val nextBmp = renderControlGlyph(WidgetVectorGlyph.NEXT, cfg.controlStyle, primaryArgb, skipPx, skipPx)
        stampCentered(c, nextBmp, splitX + (idx + 0.5f) * slotW, cy, cs.skipPx, cs.skipPx)
    }

    // ---------------------------------------------------------------------
    // 3. HERO POSTER (4×6 Tall — Crystal-Clear Native HD Cover & Crisp Deck)
    // ---------------------------------------------------------------------

    private fun drawHeroPosterStatic(
        c: AndroidCanvas,
        w: Int,
        h: Int,
        unit: Float,
        cornerPx: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        safeArt: Bitmap?,
        palette: ResolvedWidgetPalette,
        spec: UnifiedCardSpec
    ) {
        val pad = (cfg.innerPaddingDp * unit).coerceIn(6f, w * 0.08f)
        val isEdge = cfg.artFitMode == WidgetArtFitMode.EDGE_TO_EDGE
        val artH = if (cfg.showArtwork) h * 0.50f else 0f

        if (cfg.showArtwork && artH > 20f) {
            if (isEdge) {
                val heroBmp = renderEdgeHeroArt(
                    artBitmap = safeArt,
                    widthPx = w,
                    heightPx = artH.roundToInt().coerceAtLeast(60),
                    topCornerPx = cornerPx,
                    accentArgb = palette.accent.toArgb()
                )
                c.drawBitmap(heroBmp, null, RectF(0f, 0f, w.toFloat(), artH), bitmapPaint)
                val pillH = 22f * unit
                val pillP = makeTextPaint(0xFFFFFFFF.toInt(), (9.5f * unit).coerceIn(10f, 36f), boldTypeface, unit, true)
                if (cfg.showSourcePill) {
                    drawHeroBadgePill(c, "▶ ${cfg.shortSourceChip()}", pad, pad * 0.85f, pillH, pillP, alignRight = false, maxW = w * 0.48f)
                }
                if (cfg.showOutputPill) {
                    drawHeroBadgePill(c, snap.outputDeviceLabel, w - pad, pad * 0.85f, pillH, pillP, alignRight = true, maxW = w * 0.36f)
                }
            } else {
                val maxBoxW = (w - pad * 2f).coerceAtLeast(40f)
                val maxBoxH = (artH - pad * 1.4f).coerceAtLeast(40f)
                val maxSide = minOf(maxBoxW, maxBoxH)
                val side = (maxSide * cfg.artScale).coerceIn(36f, maxSide)
                val artLeft = (w - side) * 0.5f
                val artTop = pad + (artH - pad - side).coerceAtLeast(0f) * 0.5f
                drawAlbumArtOnCanvas(
                    c = c,
                    art = safeArt,
                    rect = RectF(artLeft, artTop, artLeft + side, artTop + side),
                    shape = cfg.artShape,
                    cardCornerPx = cornerPx,
                    unit = unit,
                    accentArgb = palette.accent.toArgb()
                )
            }
        }

        val deckTop = artH
        val deckH = (h - deckTop).coerceAtLeast(60f)
        val bands = 2 + (if (spec.showVolOnHero) 1 else 0) + spec.queueCountOnHero
        val bandH = deckH / bands.toFloat()

        val titleZoneTop = deckTop + pad * 0.35f
        val titleZoneH = bandH * 0.62f
        val textRight = if (cfg.showFavorite) (w * 0.80f - pad * 0.25f) else (w - pad)
        val textMaxW = (textRight - pad).coerceAtLeast(40f)

        val showDeckSrc = cfg.showSourcePill && (!cfg.showArtwork || !isEdge)
        val srcP = makeTextPaint(palette.accent.toArgb(), (9.5f * unit).coerceIn(10f, 36f), boldTypeface, unit, palette.isDarkTextSurface)
        val titleP = makeTextPaint(palette.textPrimary.toArgb(), (cfg.titleFontSp * 1.04f * unit).coerceIn(14f, 76f), boldTypeface, unit, palette.isDarkTextSurface)
        val artistP = makeTextPaint(palette.textSecondary.toArgb(), ((cfg.titleFontSp - 4f) * 1.0f * unit).coerceIn(11f, 52f), regularTypeface, unit, palette.isDarkTextSurface)

        val gap = 3f * unit
        val blockH = (if (showDeckSrc) textHeight(srcP) + gap else 0f) + textHeight(titleP) + gap + textHeight(artistP)
        var ty = titleZoneTop + (titleZoneH - blockH).coerceAtLeast(0f) * 0.5f
        if (showDeckSrc) {
            drawEllipsizedText(c, "▶ ${cfg.shortSourceChip().uppercase()}", pad, ty, textMaxW, srcP)
            ty += textHeight(srcP) + gap
        }
        drawEllipsizedText(c, snap.title, pad, ty, textMaxW, titleP)
        ty += textHeight(titleP) + gap
        drawEllipsizedText(c, snap.artist, pad, ty, textMaxW, artistP)

        if (spec.showQueueOnHero && spec.queueCountOnHero > 0) {
            val queueStartBand = 2 + (if (spec.showVolOnHero) 1 else 0)
            val pillBgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.pillBg.toArgb() }
            val qAccentP = makeTextPaint(palette.accent.toArgb(), (10f * unit).coerceIn(10f, 36f), boldTypeface, unit, palette.isDarkTextSurface)
            val qTextP = makeTextPaint(palette.textPrimary.toArgb(), (10.5f * unit).coerceIn(10f, 38f), semiBoldTypeface, unit, palette.isDarkTextSurface)
            val tracks = snap.upNextTracks.take(spec.queueCountOnHero)
            tracks.forEachIndexed { idx, tr ->
                val bTop = deckTop + (queueStartBand + idx) * bandH
                val pillRect = RectF(pad, bTop + bandH * 0.14f, w - pad, bTop + bandH * 0.84f)
                val pr = (10f * unit).coerceAtMost(pillRect.height() * 0.45f)
                c.drawRoundRect(pillRect, pr, pr, pillBgP)
                val innerPad = 9f * unit
                val textY = pillRect.centerY() - textHeight(qTextP) * 0.5f
                drawEllipsizedText(c, "▶", pillRect.left + innerPad, textY, 14f * unit, qAccentP)
                val label = "${tr.title} • ${tr.artist}"
                drawEllipsizedText(c, label, pillRect.left + innerPad + 13f * unit, textY, (pillRect.width() - innerPad * 2f - 14f * unit).coerceAtLeast(24f), qTextP)
            }
        }
    }

    private fun drawHeroPosterDynamic(
        c: AndroidCanvas,
        w: Int,
        h: Int,
        unit: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        palette: ResolvedWidgetPalette,
        spec: UnifiedCardSpec
    ) {
        val pad = (cfg.innerPaddingDp * unit).coerceIn(6f, w * 0.08f)
        val artH = if (cfg.showArtwork) h * 0.50f else 0f
        val deckTop = artH
        val deckH = (h - deckTop).coerceAtLeast(60f)
        val bands = 2 + (if (spec.showVolOnHero) 1 else 0) + spec.queueCountOnHero
        val bandH = deckH / bands.toFloat()

        val titleZoneTop = deckTop + pad * 0.35f
        val titleZoneH = bandH * 0.62f
        val ctrlBandTop = deckTop + bandH
        val ctrlBandH = bandH
        val btnCount = if (cfg.showShuffleRepeat) 5 else 3
        val cs = computeProportionalControlsPx(cfg, palette.isPlayCapsule, w.toFloat(), ctrlBandH * 0.86f, btnCount, unit)

        if (cfg.showFavorite) {
            val heartSz = cs.heartPx.coerceAtMost(titleZoneH * 0.85f)
            val heartTint = if (snap.isFavorite) 0xFFFF2A55.toInt() else palette.textSecondary.toArgb()
            val gPx = quantizeGlyphPx(heartSz)
            val heartBmp = renderControlGlyph(
                if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
                cfg.controlStyle, heartTint, gPx, gPx,
                bgArgb = palette.pillBg.toArgb(),
                glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null
            )
            stampCentered(c, heartBmp, w * 0.90f, titleZoneTop + titleZoneH * 0.50f, heartSz, heartSz)
        }

        if (cfg.showProgressBar) {
            val barZoneTop = titleZoneTop + titleZoneH + 2f * unit
            val barH = (if (cfg.progressStyle == WidgetProgressStyle.WAVEFORM_BARS) 14f else 9.5f) * unit
            drawProgressBarDirect(
                c = c,
                rect = RectF(pad, barZoneTop, w - pad, barZoneTop + barH),
                progressStyle = cfg.progressStyle,
                fraction = snap.progressFraction,
                accentArgb = palette.accent.toArgb(),
                trackArgb = palette.trackBgArgb,
                barOpacity = cfg.progressOpacity,
                isDark = palette.isDarkTextSurface,
                seed = snap.songId
            )
            if (cfg.showTimestamps) {
                val tsSize = (8.8f * unit).coerceIn(9f, 34f)
                val tsP = makeTextPaint(palette.textSecondary.toArgb(), tsSize, semiBoldTypeface, unit, palette.isDarkTextSurface)
                val tsY = barZoneTop + barH + 2.5f * unit
                val barW = (w - pad * 2f).coerceAtLeast(40f)
                drawEllipsizedText(c, formatWidgetTime(snap.positionMs), pad, tsY, barW * 0.45f, tsP)
                val rem = formatWidgetRemaining(snap.positionMs, snap.durationMs)
                val remW = tsP.measureText(rem)
                drawEllipsizedText(c, rem, (w - pad - remW).coerceAtLeast(pad + barW * 0.5f), tsY, barW * 0.45f, tsP)
            }
        }

        drawTransportControlRow(
            c = c,
            left = 0f,
            right = w.toFloat(),
            centerY = ctrlBandTop + ctrlBandH * 0.50f,
            showShuffleRepeat = cfg.showShuffleRepeat,
            cs = cs,
            cfg = cfg,
            snap = snap,
            palette = palette
        )

        if (spec.showVolOnHero) {
            val volTop = deckTop + bandH * 2f
            val volCy = volTop + bandH * 0.50f
            val btnSz = (24f * unit).coerceAtMost(bandH * 0.78f)
            val vPx = quantizeGlyphPx(btnSz)
            val downBmp = renderControlGlyph(WidgetVectorGlyph.VOL_DOWN, cfg.controlStyle, palette.textSecondary.toArgb(), vPx, vPx, bgArgb = palette.pillBg.toArgb())
            val upBmp = renderControlGlyph(WidgetVectorGlyph.VOL_UP, cfg.controlStyle, palette.textSecondary.toArgb(), vPx, vPx, bgArgb = palette.pillBg.toArgb())
            stampCentered(c, downBmp, w * 0.10f, volCy, btnSz, btnSz)
            stampCentered(c, upBmp, w * 0.90f, volCy, btnSz, btnSz)

            val vBarLeft = w * 0.20f
            val vBarRight = w * 0.80f
            val vBarH = 8.5f * unit
            drawProgressBarDirect(
                c = c,
                rect = RectF(vBarLeft, volCy - vBarH * 0.5f, vBarRight, volCy + vBarH * 0.5f),
                progressStyle = WidgetProgressStyle.VOLUME_PILL,
                fraction = snap.volumeFraction,
                accentArgb = palette.accent.toArgb(),
                trackArgb = palette.trackBgArgb,
                barOpacity = cfg.progressOpacity,
                isDark = palette.isDarkTextSurface,
                seed = 7L
            )
        }
    }

    // ---------------------------------------------------------------------
    // 4. MINIMAL STACK (3 Equal Vertical Bands -> Native Crisp Vectors)
    // ---------------------------------------------------------------------

    private fun drawMinimalStackStatic(
        c: AndroidCanvas,
        w: Int,
        h: Int,
        unit: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        palette: ResolvedWidgetPalette
    ) {
        val pad = (cfg.innerPaddingDp * unit).coerceIn(5f, minOf(w, h) * 0.14f)
        val innerW = (w - pad * 2f).coerceAtLeast(40f)
        val topZoneBottom = h * 0.39f

        val showSrc = cfg.showSourcePill && h >= 100f
        val showArtist = h >= 72f

        val srcP = makeTextPaint(palette.accent.toArgb(), (9.5f * unit).coerceIn(10f, 36f), boldTypeface, unit, palette.isDarkTextSurface)
        val titleP = makeTextPaint(palette.textPrimary.toArgb(), (cfg.titleFontSp * 1.10f * unit).coerceIn(14f, 76f), boldTypeface, unit, palette.isDarkTextSurface)
        val artistP = makeTextPaint(palette.textSecondary.toArgb(), ((cfg.titleFontSp - 4f) * 1.0f * unit).coerceIn(11f, 52f), regularTypeface, unit, palette.isDarkTextSurface)

        val gap = 3.0f * unit
        val blockH = (if (showSrc) textHeight(srcP) + gap * 0.7f else 0f) +
            textHeight(titleP) +
            (if (showArtist) gap + textHeight(artistP) else 0f)
        var y = pad * 0.55f + ((topZoneBottom - pad * 0.55f) - blockH).coerceAtLeast(0f) * 0.5f

        if (showSrc) {
            drawCenteredEllipsizedText(c, "▶ ${cfg.shortSourceChip().uppercase()}", w * 0.5f, y, innerW, srcP)
            y += textHeight(srcP) + gap * 0.7f
        }
        drawCenteredEllipsizedText(c, snap.title, w * 0.5f, y, innerW, titleP)
        if (showArtist) {
            y += textHeight(titleP) + gap
            drawCenteredEllipsizedText(c, snap.artist, w * 0.5f, y, innerW, artistP)
        }
    }

    private fun drawMinimalStackDynamic(
        c: AndroidCanvas,
        w: Int,
        h: Int,
        unit: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        palette: ResolvedWidgetPalette
    ) {
        val pad = (cfg.innerPaddingDp * unit).coerceIn(5f, minOf(w, h) * 0.14f)

        if (cfg.showProgressBar) {
            val barH = (if (cfg.progressStyle == WidgetProgressStyle.WAVEFORM_BARS) 14f else 9.5f) * unit
            val barCy = h * 0.50f
            drawProgressBarDirect(
                c = c,
                rect = RectF(pad, barCy - barH * 0.5f, w - pad, barCy + barH * 0.5f),
                progressStyle = cfg.progressStyle,
                fraction = snap.progressFraction,
                accentArgb = palette.accent.toArgb(),
                trackArgb = palette.trackBgArgb,
                barOpacity = cfg.progressOpacity,
                isDark = palette.isDarkTextSurface,
                seed = snap.songId
            )
        }

        val ctrlTop = h * 0.6667f
        val ctrlH = (h - ctrlTop).coerceAtLeast(22f)
        val ctrlCy = ctrlTop + ctrlH * 0.50f
        val btnCount = 3 + (if (cfg.showFavorite) 1 else 0) + (if (cfg.showShuffleRepeat) 1 else 0)
        val cs = computeProportionalControlsPx(cfg, palette.isPlayCapsule, w.toFloat(), ctrlH * 0.90f, btnCount, unit)

        val slotW = w.toFloat() / btnCount.toFloat()
        val primaryArgb = palette.textPrimary.toArgb()
        val secondaryArgb = palette.textSecondary.toArgb()
        val accentArgb = palette.accent.toArgb()
        val playGlyph = if (snap.isPlaying) WidgetVectorGlyph.PAUSE else WidgetVectorGlyph.PLAY

        val secPx = quantizeGlyphPx(cs.secondaryPx)
        val skipPx = quantizeGlyphPx(cs.skipPx)
        val playWPx = quantizeGlyphPx(cs.playWPx)
        val playHPx = quantizeGlyphPx(cs.playHPx)

        var idx = 0
        if (cfg.showFavorite) {
            val heartTint = if (snap.isFavorite) 0xFFFF2A55.toInt() else secondaryArgb
            val heartBmp = renderControlGlyph(
                if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
                cfg.controlStyle, heartTint, secPx, secPx,
                glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null
            )
            stampCentered(c, heartBmp, (idx + 0.5f) * slotW, ctrlCy, cs.secondaryPx, cs.secondaryPx)
            idx++
        }
        val prevBmp = renderControlGlyph(WidgetVectorGlyph.PREV, cfg.controlStyle, primaryArgb, skipPx, skipPx)
        stampCentered(c, prevBmp, (idx + 0.5f) * slotW, ctrlCy, cs.skipPx, cs.skipPx)
        idx++

        val playBmp = renderControlGlyph(
            playGlyph, cfg.controlStyle, palette.playFgArgb,
            widthPx = playWPx, heightPx = playHPx,
            bgArgb = palette.playBgArgb, ringArgb = palette.playRingArgb,
            glowArgb = palette.playGlowArgb, isCapsule = palette.isPlayCapsule
        )
        stampCentered(c, playBmp, (idx + 0.5f) * slotW, ctrlCy, cs.playWPx, cs.playHPx)
        idx++

        val nextBmp = renderControlGlyph(WidgetVectorGlyph.NEXT, cfg.controlStyle, primaryArgb, skipPx, skipPx)
        stampCentered(c, nextBmp, (idx + 0.5f) * slotW, ctrlCy, cs.skipPx, cs.skipPx)
        idx++

        if (cfg.showShuffleRepeat) {
            val shufBmp = renderControlGlyph(WidgetVectorGlyph.SHUFFLE, cfg.controlStyle, if (snap.isShuffleOn) accentArgb else secondaryArgb, secPx, secPx)
            stampCentered(c, shufBmp, (idx + 0.5f) * slotW, ctrlCy, cs.secondaryPx, cs.secondaryPx)
        }
    }

    // ---------------------------------------------------------------------
    // SHARED PIXEL-PRECISION DRAWING HELPERS
    // ---------------------------------------------------------------------

    private data class ControlSizesPx(
        val playWPx: Float,
        val playHPx: Float,
        val skipPx: Float,
        val secondaryPx: Float,
        val heartPx: Float
    )

    private fun computeProportionalControlsPx(
        cfg: WidgetInstanceConfig,
        isCapsule: Boolean,
        availW: Float,
        availH: Float,
        btnCount: Int,
        unit: Float
    ): ControlSizesPx {
        val basePlayH = cfg.playButtonSizeDp.coerceIn(30, 66) * unit
        val capsuleRatio = if (isCapsule) 1.38f else 1.0f
        val basePlayW = basePlayH * capsuleRatio
        val baseSkip = (cfg.actionButtonSizeDp.coerceIn(22, 44) * unit).coerceAtMost(basePlayH * 0.80f)
        val baseSec = (baseSkip * 0.82f).coerceAtLeast(14f * unit)
        val minGap = 4.5f * unit

        val safeCount = btnCount.coerceIn(3, 5)
        val extras = (safeCount - 3).coerceAtLeast(0)
        val desiredTotalW = basePlayW + (baseSkip * 2f) + (baseSec * extras) + (minGap * (safeCount - 1))

        val widthScale = (availW / desiredTotalW.coerceAtLeast(1f)).coerceAtMost(1f)
        val heightScale = (availH / basePlayH.coerceAtLeast(1f)).coerceAtMost(1f)
        val slotWidthCap = ((availW / safeCount.toFloat()) * 0.94f) / basePlayW.coerceAtLeast(1f)
        val scale = minOf(widthScale, heightScale, slotWidthCap.coerceAtMost(1f)).coerceIn(0.38f, 1f)

        val playH = (basePlayH * scale).coerceAtLeast(18f)
        return ControlSizesPx(
            playWPx = playH * capsuleRatio,
            playHPx = playH,
            skipPx = (baseSkip * scale).coerceAtLeast(13f),
            secondaryPx = (baseSec * scale).coerceAtLeast(12f),
            heartPx = (baseSkip * 0.90f * scale).coerceIn(15f, (playH * 0.86f).coerceAtLeast(15f))
        )
    }

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    private fun stampCentered(c: AndroidCanvas, bmp: Bitmap, cx: Float, cy: Float, w: Float, h: Float) {
        if (bmp.isRecycled) return
        c.drawBitmap(bmp, null, RectF(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f), bitmapPaint)
    }

    private fun drawTransportControlRow(
        c: AndroidCanvas,
        left: Float,
        right: Float,
        centerY: Float,
        showShuffleRepeat: Boolean,
        cs: ControlSizesPx,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        palette: ResolvedWidgetPalette
    ) {
        val count = if (showShuffleRepeat) 5 else 3
        val slotW = ((right - left).coerceAtLeast(30f)) / count.toFloat()
        val primaryArgb = palette.textPrimary.toArgb()
        val secondaryArgb = palette.textSecondary.toArgb()
        val accentArgb = palette.accent.toArgb()
        val playGlyph = if (snap.isPlaying) WidgetVectorGlyph.PAUSE else WidgetVectorGlyph.PLAY
        val repeatGlyph = if (snap.repeatMode == Player.REPEAT_MODE_ONE) WidgetVectorGlyph.REPEAT_ONE else WidgetVectorGlyph.REPEAT

        val secPx = quantizeGlyphPx(cs.secondaryPx)
        val skipPx = quantizeGlyphPx(cs.skipPx)
        val playWPx = quantizeGlyphPx(cs.playWPx)
        val playHPx = quantizeGlyphPx(cs.playHPx)

        var idx = 0
        if (showShuffleRepeat) {
            val shufBmp = renderControlGlyph(WidgetVectorGlyph.SHUFFLE, cfg.controlStyle, if (snap.isShuffleOn) accentArgb else secondaryArgb, secPx, secPx)
            stampCentered(c, shufBmp, left + (idx + 0.5f) * slotW, centerY, cs.secondaryPx, cs.secondaryPx)
            idx++
        }
        val prevBmp = renderControlGlyph(WidgetVectorGlyph.PREV, cfg.controlStyle, primaryArgb, skipPx, skipPx)
        stampCentered(c, prevBmp, left + (idx + 0.5f) * slotW, centerY, cs.skipPx, cs.skipPx)
        idx++

        val playBmp = renderControlGlyph(
            playGlyph, cfg.controlStyle, palette.playFgArgb,
            widthPx = playWPx, heightPx = playHPx,
            bgArgb = palette.playBgArgb, ringArgb = palette.playRingArgb,
            glowArgb = palette.playGlowArgb, isCapsule = palette.isPlayCapsule
        )
        stampCentered(c, playBmp, left + (idx + 0.5f) * slotW, centerY, cs.playWPx, cs.playHPx)
        idx++

        val nextBmp = renderControlGlyph(WidgetVectorGlyph.NEXT, cfg.controlStyle, primaryArgb, skipPx, skipPx)
        stampCentered(c, nextBmp, left + (idx + 0.5f) * slotW, centerY, cs.skipPx, cs.skipPx)
        idx++

        if (showShuffleRepeat) {
            val repBmp = renderControlGlyph(repeatGlyph, cfg.controlStyle, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryArgb, secPx, secPx)
            stampCentered(c, repBmp, left + (idx + 0.5f) * slotW, centerY, cs.secondaryPx, cs.secondaryPx)
        }
    }

    private fun drawAlbumArtOnCanvas(
        c: AndroidCanvas,
        art: Bitmap?,
        rect: RectF,
        shape: WidgetArtShapeMode,
        cardCornerPx: Float,
        unit: Float,
        accentArgb: Int
    ) {
        val minSide = minOf(rect.width(), rect.height()).coerceAtLeast(16f)
        val radius = when (shape) {
            WidgetArtShapeMode.CIRCLE -> minSide * 0.5f
            WidgetArtShapeMode.FLUSH -> (cardCornerPx - 4f * unit).coerceIn(4f, minSide * 0.45f)
            WidgetArtShapeMode.ROUNDED -> (cardCornerPx - 9f * unit).coerceIn(8f * unit, minSide * 0.36f)
        }

        val shadowRect = RectF(rect.left + 1f * unit, rect.top + 3.5f * unit, rect.right + 1f * unit, rect.bottom + 4.5f * unit)
        val shadowP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x44000000 }
        if (shape == WidgetArtShapeMode.CIRCLE) {
            c.drawOval(shadowRect, shadowP)
        } else {
            c.drawRoundRect(shadowRect, radius, radius, shadowP)
        }

        val clipPath = AndroidPath().apply {
            if (shape == WidgetArtShapeMode.CIRCLE) addOval(rect, AndroidPath.Direction.CW)
            else addRoundRect(rect, radius, radius, AndroidPath.Direction.CW)
        }

        c.save()
        c.clipPath(clipPath)
        if (art != null && !art.isRecycled && art.width > 0 && art.height > 0) {
            val src = centerCropRect(art.width, art.height, rect.width().roundToInt(), rect.height().roundToInt(), 0.5f)
            c.drawBitmap(art, src, rect, bitmapPaint)
        } else {
            val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    withAlpha(accentArgb, 0.85f), 0xFF0F172A.toInt(), Shader.TileMode.CLAMP
                )
            }
            c.drawRect(rect, bgP)
            val noteP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xE6FFFFFF.toInt()
                textSize = minSide * 0.42f
                textAlign = Paint.Align.CENTER
            }
            val fm = noteP.fontMetrics
            c.drawText("♪", rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) * 0.5f, noteP)
        }

        if (shape == WidgetArtShapeMode.CIRCLE) {
            val cx = rect.centerX()
            val cy = rect.centerY()
            val grooveP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.0f * unit).coerceIn(1f, 3f)
                color = 0x26FFFFFF
            }
            c.drawCircle(cx, cy, minSide * 0.36f, grooveP)

            val hubBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x7A0F172A }
            c.drawCircle(cx, cy, minSide * 0.145f, hubBg)

            val hubRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.3f * unit).coerceIn(1.2f, 3.6f)
                color = 0x80FFFFFF.toInt()
            }
            c.drawCircle(cx, cy, minSide * 0.145f, hubRim)

            val spindleHole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD9F8FAFC.toInt() }
            c.drawCircle(cx, cy, minSide * 0.055f, spindleHole)
        }
        c.restore()

        val rimP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.25f * unit).coerceIn(1.2f, 3.4f)
            color = 0x48FFFFFF
        }
        c.drawPath(clipPath, rimP)
    }

    private fun drawHeroBadgePill(
        c: AndroidCanvas,
        text: String,
        anchorX: Float,
        topY: Float,
        pillH: Float,
        paint: TextPaint,
        alignRight: Boolean,
        maxW: Float
    ) {
        val hPad = pillH * 0.45f
        val clipped = TextUtils.ellipsize(text, paint, (maxW - hPad * 2f).coerceAtLeast(24f), TextUtils.TruncateAt.END).toString()
        val textW = paint.measureText(clipped)
        val pillW = (textW + hPad * 2f).coerceAtMost(maxW)
        val left = if (alignRight) anchorX - pillW else anchorX
        val rect = RectF(left, topY, left + pillW, topY + pillH)
        val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8A000000.toInt() }
        c.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, bgP)
        val ty = rect.centerY() - textHeight(paint) * 0.5f
        c.drawText(clipped, left + hPad, ty - paint.fontMetrics.ascent, paint)
    }

    private fun drawProgressBarDirect(
        c: AndroidCanvas,
        rect: RectF,
        progressStyle: WidgetProgressStyle,
        fraction: Float,
        accentArgb: Int,
        trackArgb: Int,
        barOpacity: Float,
        isDark: Boolean,
        seed: Long
    ) {
        val w = rect.width().coerceAtLeast(20f)
        val h = rect.height().coerceAtLeast(6f)
        val cy = rect.centerY()
        val frac = fraction.coerceIn(0f, 1f)
        val op = barOpacity.coerceIn(0.15f, 1f)
        val effAccent = withAlpha(accentArgb, op)
        val effTrack = withAlpha(trackArgb, (op * 0.42f).coerceIn(0.08f, 0.55f))

        when (progressStyle) {
            WidgetProgressStyle.WAVEFORM_BARS -> {
                val count = 30
                val gap = (w * 0.012f).coerceIn(2f, 6.5f)
                val barW = ((w - gap * (count - 1)) / count).coerceAtLeast(2f)
                val filledCount = (frac * count).roundToInt()
                val activeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = effAccent }
                val inactiveP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = effTrack }
                var s = abs((seed * 31L + 7L).toInt())
                for (i in 0 until count) {
                    s = (s * 1103515245 + 12345) and 0x7fffffff
                    val amp = 0.26f + ((s % 72) / 100f)
                    val bh = (h * amp).coerceAtLeast(4f)
                    val x = rect.left + i * (barW + gap)
                    c.drawRoundRect(
                        RectF(x, cy - bh * 0.5f, x + barW, cy + bh * 0.5f),
                        barW * 0.5f, barW * 0.5f,
                        if (i <= filledCount) activeP else inactiveP
                    )
                }
            }
            WidgetProgressStyle.GLASS_ORB -> {
                val padX = h * 0.45f
                val trackH = (h * 0.44f).coerceAtLeast(4f)
                val usableW = (w - padX * 2f).coerceAtLeast(10f)
                val startX = rect.left + padX
                val orbX = startX + usableW * frac

                val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = effTrack }
                c.drawRoundRect(RectF(startX, cy - trackH * 0.5f, rect.right - padX, cy + trackH * 0.5f), trackH * 0.5f, trackH * 0.5f, trackP)

                val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(startX, cy, orbX.coerceAtLeast(startX + 2f), cy, effAccent, withAlpha(AndroidColor.WHITE, op * 0.94f), Shader.TileMode.CLAMP)
                }
                c.drawRoundRect(RectF(startX, cy - trackH * 0.5f, orbX, cy + trackH * 0.5f), trackH * 0.5f, trackH * 0.5f, fillP)

                val orbR = h * 0.44f
                val orbBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(if (isDark) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt(), (op * 0.92f).coerceAtLeast(0.4f))
                }
                val orbRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (h * 0.16f).coerceIn(2f, 5f)
                    color = withAlpha(AndroidColor.WHITE, op)
                }
                c.drawCircle(orbX, cy, orbR, orbBg)
                c.drawCircle(orbX, cy, orbR, orbRim)
            }
            WidgetProgressStyle.SLEEK_PILL, WidgetProgressStyle.VOLUME_PILL -> {
                val barH = (h * 0.62f).coerceAtLeast(4.5f)
                val fillEnd = rect.left + w * frac

                val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = effTrack }
                c.drawRoundRect(RectF(rect.left, cy - barH * 0.5f, rect.right, cy + barH * 0.5f), barH * 0.5f, barH * 0.5f, trackP)

                if (fillEnd > rect.left + 2f) {
                    val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            rect.left, cy, fillEnd, cy,
                            effAccent,
                            withAlpha(AndroidColor.WHITE, (op * 0.92f).coerceIn(0.25f, 1f)),
                            Shader.TileMode.CLAMP
                        )
                    }
                    c.drawRoundRect(RectF(rect.left, cy - barH * 0.5f, fillEnd, cy + barH * 0.5f), barH * 0.5f, barH * 0.5f, fillP)
                }
            }
        }
    }

    private fun makeTextPaint(
        colorArgb: Int,
        sizePx: Float,
        tf: Typeface,
        unit: Float,
        isDarkSurface: Boolean = true
    ): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            color = colorArgb
            textSize = sizePx
            typeface = tf
            hinting = Paint.HINTING_ON
            val sr = (1.1f * unit).coerceIn(1.2f, 3.8f)
            val sy = (0.55f * unit).coerceIn(0.6f, 2.0f)
            setShadowLayer(sr, 0f, sy, if (isDarkSurface) 0x55000000 else 0x33FFFFFF)
        }
    }

    private fun textHeight(paint: TextPaint): Float {
        val fm = paint.fontMetrics
        return (fm.descent - fm.ascent).coerceAtLeast(1f)
    }

    private fun drawEllipsizedText(c: AndroidCanvas, text: String, x: Float, topY: Float, maxW: Float, paint: TextPaint) {
        if (text.isEmpty() || maxW <= 4f) return
        val out = TextUtils.ellipsize(text, paint, maxW, TextUtils.TruncateAt.END).toString()
        c.drawText(out, x, topY - paint.fontMetrics.ascent, paint)
    }

    private fun drawCenteredEllipsizedText(c: AndroidCanvas, text: String, centerX: Float, topY: Float, maxW: Float, paint: TextPaint) {
        if (text.isEmpty() || maxW <= 4f) return
        val out = TextUtils.ellipsize(text, paint, maxW, TextUtils.TruncateAt.END).toString()
        val tw = paint.measureText(out)
        c.drawText(out, centerX - tw * 0.5f, topY - paint.fontMetrics.ascent, paint)
    }

    // ---------------------------------------------------------------------
    // NATIVE-DPI SURFACE PLATE, EDGE-TO-EDGE ART & CRISP VECTOR GLYPHS
    // ---------------------------------------------------------------------

    fun renderSurfacePlate(
        widthPx: Int,
        heightPx: Int,
        cornerRadiusPx: Float,
        cfg: WidgetInstanceConfig,
        snap: MelovishWidgetSnapshot,
        artBitmap: Bitmap?
    ): Bitmap {
        return try {
            val w = widthPx.coerceIn(120, 1080)
            val h = heightPx.coerceIn(56, 1080)
            val r = cornerRadiusPx.coerceIn(6f, minOf(w, h) * 0.49f)
            val safeArt = artBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }

            val palette = resolvePalette(cfg, snap)
            val dark = palette.isDarkTextSurface
            val opacity = cfg.surfaceOpacity.coerceIn(0f, 1f)
            val tintIntensity = cfg.tintIntensity.coerceIn(0f, 1f)
            val tintArgb = resolveTintArgb(cfg, snap)

            val artToken = if (cfg.backdropMode == WidgetBackdropMode.BLURRED_ART && safeArt != null) {
                "${snap.songId}_${System.identityHashCode(safeArt)}"
            } else {
                "noart"
            }
            val cacheKey = buildString(96) {
                append(w).append('|').append(h).append('|').append(r.roundToInt())
                append('|').append(cfg.surfaceStyle.ordinal).append('|').append(cfg.backdropMode.ordinal)
                append('|').append((cfg.artBlurStrength.coerceIn(0f, 1f) * 100f).roundToInt())
                append('|').append((opacity * 100f).roundToInt())
                append('|').append(cfg.tintMode.ordinal).append('|').append(tintArgb)
                append('|').append((tintIntensity * 100f).roundToInt())
                append('|').append(dark).append('|').append(snap.artPrimaryArgb).append('|').append(snap.artSecondaryArgb)
                append('|').append(artToken)
            }

            plateCache.get(cacheKey)?.takeIf { !it.isRecycled && it.width == w && it.height == h }?.let { return it }

            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bmp)
            val strokeInset = (minOf(w, h) * 0.006f).coerceIn(1.5f, 4f)
            val rect = RectF(strokeInset, strokeInset, w - strokeInset, h - strokeInset)
            val clipPath = AndroidPath().apply {
                addRoundRect(rect, r, r, AndroidPath.Direction.CW)
            }

            canvas.save()
            canvas.clipPath(clipPath)

            when (cfg.backdropMode) {
                WidgetBackdropMode.BLURRED_ART -> {
                    if (safeArt != null) {
                        val blurRad = (cfg.artBlurStrength.coerceIn(0f, 1f) * 14f).roundToInt().coerceIn(0, 14)
                        val blurred = createFastBlurredBackdrop(safeArt, blurRad)
                        if (!blurred.isRecycled && blurred.width > 0 && blurred.height > 0) {
                            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
                                alpha = ((0.35f + opacity * 0.65f).coerceIn(0.25f, 1f) * 255f).roundToInt()
                            }
                            val srcRect = centerCropRect(blurred.width, blurred.height, w, h, 0.5f)
                            canvas.drawBitmap(blurred, srcRect, rect, artPaint)
                        }
                        val scrimAlpha = (0.24f + opacity * 0.34f).coerceIn(0.18f, 0.72f)
                        val scrimColor = if (dark) 0xFF070B14.toInt() else 0xFFF8FAFC.toInt()
                        canvas.drawRect(rect, Paint().apply { color = withAlpha(scrimColor, scrimAlpha) })
                    } else {
                        val fallbackBase = if (dark) 0xFF0F172A.toInt() else 0xFFF8FAFC.toInt()
                        canvas.drawRect(rect, Paint().apply { color = withAlpha(fallbackBase, (0.28f + opacity * 0.68f).coerceIn(0.10f, 0.98f)) })
                    }
                }
                WidgetBackdropMode.AMBIENT_ORBS -> {
                    val baseFill = if (dark) 0xFF0B101D.toInt() else 0xFFF8FAFC.toInt()
                    val baseAlpha = (0.14f + opacity * 0.80f).coerceIn(0.06f, 0.96f)
                    canvas.drawRect(rect, Paint().apply { color = withAlpha(baseFill, baseAlpha) })

                    val orb1Color = if (cfg.tintMode == WidgetTintMode.PURE_GLASS) snap.artPrimaryArgb else tintArgb
                    val orb2Color = if (cfg.tintMode == WidgetTintMode.CUSTOM_COLOR) shiftHue(tintArgb, 38f) else snap.artSecondaryArgb
                    val orbAlpha = (0.20f + tintIntensity * 0.44f).coerceIn(0.12f, 0.68f)

                    val r1 = (maxOf(w, h) * 0.68f).coerceAtLeast(10f)
                    val orb1 = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                        shader = RadialGradient(
                            w * 0.18f, h * 0.22f, r1,
                            intArrayOf(withAlpha(orb1Color, orbAlpha), AndroidColor.TRANSPARENT),
                            floatArrayOf(0f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(w * 0.18f, h * 0.22f, r1, orb1)

                    val r2 = (maxOf(w, h) * 0.64f).coerceAtLeast(10f)
                    val orb2 = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                        shader = RadialGradient(
                            w * 0.84f, h * 0.80f, r2,
                            intArrayOf(withAlpha(orb2Color, orbAlpha * 0.88f), AndroidColor.TRANSPARENT),
                            floatArrayOf(0f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(w * 0.84f, h * 0.80f, r2, orb2)
                }
                WidgetBackdropMode.WALLPAPER_THROUGH -> {
                    val baseColor = if (dark) 0xFF0B1120.toInt() else 0xFFFFFFFF.toInt()
                    val fillAlpha = when (cfg.surfaceStyle) {
                        WidgetSurfaceStyle.FLAT_MINIMAL -> opacity
                        WidgetSurfaceStyle.FROSTED_DIALOG -> (opacity * 0.88f).coerceIn(0f, 0.96f)
                        WidgetSurfaceStyle.LIQUID_GLASS -> (opacity * 0.66f).coerceIn(0f, 0.92f)
                        WidgetSurfaceStyle.SCULPTED_3D -> (opacity * 0.78f).coerceIn(0f, 0.95f)
                    }
                    if (fillAlpha > 0.01f) {
                        canvas.drawRect(rect, Paint().apply { color = withAlpha(baseColor, fillAlpha) })
                    }
                }
            }

            if (cfg.tintMode != WidgetTintMode.PURE_GLASS && tintIntensity > 0.02f) {
                val topTintAlpha = when (cfg.surfaceStyle) {
                    WidgetSurfaceStyle.FROSTED_DIALOG -> (0.10f + tintIntensity * (if (dark) 0.44f else 0.36f)).coerceIn(0.05f, 0.78f)
                    WidgetSurfaceStyle.FLAT_MINIMAL -> (0.12f + tintIntensity * 0.68f).coerceIn(0.08f, 0.92f)
                    else -> (0.08f + tintIntensity * 0.46f).coerceIn(0.05f, 0.72f)
                }
                val botTintAlpha = if (cfg.surfaceStyle == WidgetSurfaceStyle.FLAT_MINIMAL) topTintAlpha * 0.86f else topTintAlpha * 0.24f
                val washPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        withAlpha(tintArgb, topTintAlpha),
                        withAlpha(tintArgb, botTintAlpha),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(rect, r, r, washPaint)
            }

            when (cfg.surfaceStyle) {
                WidgetSurfaceStyle.FLAT_MINIMAL -> Unit
                WidgetSurfaceStyle.LIQUID_GLASS -> {
                    val topSheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, h * 0.56f,
                            intArrayOf(
                                withAlpha(AndroidColor.WHITE, if (dark) 0.26f else 0.46f),
                                withAlpha(AndroidColor.WHITE, if (dark) 0.06f else 0.14f),
                                AndroidColor.TRANSPARENT
                            ),
                            floatArrayOf(0f, 0.42f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRoundRect(rect, r, r, topSheen)
                }
                WidgetSurfaceStyle.SCULPTED_3D -> {
                    val depthSheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, 0f, w.toFloat(), h.toFloat(),
                            intArrayOf(
                                withAlpha(AndroidColor.WHITE, if (dark) 0.30f else 0.55f),
                                AndroidColor.TRANSPARENT,
                                withAlpha(0xFF000000.toInt(), if (dark) 0.34f else 0.16f)
                            ),
                            floatArrayOf(0f, 0.48f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRoundRect(rect, r, r, depthSheen)

                    val innerBevel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = (minOf(w, h) * 0.018f).coerceIn(2.5f, 8f)
                        shader = LinearGradient(
                            0f, 0f, 0f, h.toFloat(),
                            withAlpha(AndroidColor.WHITE, if (dark) 0.44f else 0.78f),
                            withAlpha(0xFF000000.toInt(), if (dark) 0.32f else 0.12f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    val innerRect = RectF(rect.left + 3.5f, rect.top + 3.5f, rect.right - 3.5f, rect.bottom - 3.5f)
                    canvas.drawRoundRect(innerRect, (r - 3.5f).coerceAtLeast(4f), (r - 3.5f).coerceAtLeast(4f), innerBevel)
                }
                WidgetSurfaceStyle.FROSTED_DIALOG -> {
                    val frostVeil = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, 0f, w.toFloat(), h.toFloat(),
                            withAlpha(AndroidColor.WHITE, if (dark) 0.14f else 0.36f),
                            withAlpha(AndroidColor.WHITE, if (dark) 0.03f else 0.10f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRoundRect(rect, r, r, frostVeil)
                }
            }

            canvas.restore()

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = when (cfg.surfaceStyle) {
                    WidgetSurfaceStyle.FLAT_MINIMAL -> (minOf(w, h) * 0.008f).coerceIn(1.6f, 3.4f)
                    WidgetSurfaceStyle.SCULPTED_3D -> (minOf(w, h) * 0.013f).coerceIn(2.4f, 5.5f)
                    else -> (minOf(w, h) * 0.010f).coerceIn(2.0f, 4.4f)
                }
                shader = when (cfg.surfaceStyle) {
                    WidgetSurfaceStyle.FLAT_MINIMAL -> LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        withAlpha(if (dark) AndroidColor.WHITE else 0xFF0F172A.toInt(), if (dark) 0.20f else 0.14f),
                        withAlpha(if (dark) AndroidColor.WHITE else 0xFF0F172A.toInt(), if (dark) 0.10f else 0.08f),
                        Shader.TileMode.CLAMP
                    )
                    WidgetSurfaceStyle.FROSTED_DIALOG -> {
                        val cTop = if (cfg.tintMode != WidgetTintMode.PURE_GLASS) {
                            withAlpha(tintArgb, if (dark) 0.62f else 0.50f)
                        } else {
                            withAlpha(AndroidColor.WHITE, if (dark) 0.42f else 0.85f)
                        }
                        val cBot = withAlpha(AndroidColor.WHITE, if (dark) 0.22f else 0.72f)
                        LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), cTop, cBot, Shader.TileMode.CLAMP)
                    }
                    else -> LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        withAlpha(AndroidColor.WHITE, if (dark) 0.65f else 0.90f),
                        withAlpha(if (cfg.tintMode != WidgetTintMode.PURE_GLASS) tintArgb else AndroidColor.WHITE, if (dark) 0.30f else 0.42f),
                        Shader.TileMode.CLAMP
                    )
                }
            }
            canvas.drawRoundRect(rect, r, r, borderPaint)

            plateCache.put(cacheKey, bmp)
            bmp
        } catch (_: Throwable) {
            safeFallbackBitmap()
        }
    }

    fun renderEdgeSideArt(
        artBitmap: Bitmap?,
        widthPx: Int,
        heightPx: Int,
        leftCornerPx: Float,
        accentArgb: Int
    ): Bitmap {
        return try {
            val w = widthPx.coerceIn(48, 720)
            val h = heightPx.coerceIn(48, 720)
            val safeCorner = leftCornerPx.coerceIn(0f, minOf(w, h) * 0.49f)
            val safeArt = artBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
            val artToken = safeArt?.let { "${System.identityHashCode(it)}_${it.width}x${it.height}" } ?: "none_$accentArgb"
            val cacheKey = "side_v2|$w|$h|${safeCorner.roundToInt()}|$artToken"

            heroArtCache.get(cacheKey)?.takeIf { !it.isRecycled && it.width == w && it.height == h }?.let { return it }

            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = AndroidCanvas(bmp)
            val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val radii = floatArrayOf(safeCorner, safeCorner, 0f, 0f, 0f, 0f, safeCorner, safeCorner)
            val clip = AndroidPath().apply { addRoundRect(rect, radii, AndroidPath.Direction.CW) }

            c.save()
            c.clipPath(clip)
            if (safeArt != null) {
                val src = centerCropRect(safeArt.width, safeArt.height, w, h, verticalBias = 0.36f)
                c.drawBitmap(safeArt, src, rect, bitmapPaint)
            } else {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        withAlpha(accentArgb, 0.88f),
                        0xFF0F172A.toInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                c.drawRect(rect, p)
            }
            c.restore()

            val fadeStart = w * 0.54f
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(
                    fadeStart, 0f, w.toFloat(), 0f,
                    intArrayOf(0xFFFFFFFF.toInt(), 0xCCFFFFFF.toInt(), 0x42FFFFFF, 0x00000000),
                    floatArrayOf(0f, 0.44f, 0.80f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawRect(fadeStart, 0f, w.toFloat(), h.toFloat(), maskPaint)

            heroArtCache.put(cacheKey, bmp)
            bmp
        } catch (_: Throwable) {
            safeFallbackBitmap()
        }
    }

    fun renderEdgeHeroArt(
        artBitmap: Bitmap?,
        widthPx: Int,
        heightPx: Int,
        topCornerPx: Float,
        accentArgb: Int
    ): Bitmap {
        return try {
            val w = widthPx.coerceIn(110, 1080)
            val h = heightPx.coerceIn(72, 720)
            val safeCorner = topCornerPx.coerceIn(0f, minOf(w, h) * 0.46f)
            val safeArt = artBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
            val artToken = safeArt?.let { "${System.identityHashCode(it)}_${it.width}x${it.height}" } ?: "none_$accentArgb"
            val cacheKey = "hero_v4|$w|$h|${safeCorner.roundToInt()}|$artToken"

            heroArtCache.get(cacheKey)?.takeIf { !it.isRecycled && it.width == w && it.height == h }?.let { return it }

            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = AndroidCanvas(bmp)
            val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val radii = floatArrayOf(safeCorner, safeCorner, safeCorner, safeCorner, 0f, 0f, 0f, 0f)
            val clip = AndroidPath().apply { addRoundRect(rect, radii, AndroidPath.Direction.CW) }

            c.save()
            c.clipPath(clip)
            if (safeArt != null) {
                val src = centerCropRect(safeArt.width, safeArt.height, w, h, verticalBias = 0.28f)
                c.drawBitmap(safeArt, src, rect, bitmapPaint)
            } else {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        withAlpha(accentArgb, 0.85f),
                        0xFF0F172A.toInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                c.drawRect(rect, p)
            }
            c.restore()

            val fadeStart = h * 0.62f
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(
                    0f, fadeStart, 0f, h.toFloat(),
                    intArrayOf(0xFFFFFFFF.toInt(), 0xCCFFFFFF.toInt(), 0x45FFFFFF, 0x00000000),
                    floatArrayOf(0f, 0.42f, 0.78f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawRect(0f, fadeStart, w.toFloat(), h.toFloat(), maskPaint)

            heroArtCache.put(cacheKey, bmp)
            bmp
        } catch (_: Throwable) {
            safeFallbackBitmap()
        }
    }

    fun renderControlGlyph(
        glyph: WidgetVectorGlyph,
        controlStyle: WidgetControlStyle,
        tintArgb: Int,
        widthPx: Int = 96,
        heightPx: Int = 96,
        bgArgb: Int? = null,
        ringArgb: Int? = null,
        glowArgb: Int? = null,
        isCapsule: Boolean = false
    ): Bitmap {
        return try {
            val w = widthPx.coerceIn(48, 224)
            val h = heightPx.coerceIn(48, 224)
            val cacheKey = "${glyph.ordinal}|${controlStyle.ordinal}|$tintArgb|$w|$h|${bgArgb ?: 0}|${ringArgb ?: 0}|${glowArgb ?: 0}|$isCapsule"
            glyphCache.get(cacheKey)?.takeIf { !it.isRecycled && it.width == w && it.height == h }?.let { return it }

            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = AndroidCanvas(bmp)
            val cx = w * 0.5f
            val cy = h * 0.5f
            val minDim = minOf(w, h).toFloat()

            if (glowArgb != null) {
                val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, (minDim * 0.50f).coerceAtLeast(4f),
                        intArrayOf(withAlpha(glowArgb, 0.48f), AndroidColor.TRANSPARENT),
                        floatArrayOf(0.25f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                c.drawCircle(cx, cy, minDim * 0.50f, gp)
            }

            val pad = minDim * 0.08f
            val pillRect = RectF(pad, pad, w - pad, h - pad)
            val pillRad = minDim * 0.44f

            if (bgArgb != null) {
                val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = bgArgb
                    this.style = Paint.Style.FILL
                }
                if (isCapsule && w > h) {
                    c.drawRoundRect(pillRect, pillRad, pillRad, bp)
                } else {
                    c.drawCircle(cx, cy, minDim * 0.42f, bp)
                }
            }

            if (ringArgb != null) {
                val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ringArgb
                    this.style = Paint.Style.STROKE
                    strokeWidth = if (controlStyle == WidgetControlStyle.RING_HALO) minDim * 0.06f else minDim * 0.036f
                }
                if (isCapsule && w > h) {
                    c.drawRoundRect(pillRect, pillRad, pillRad, rp)
                } else {
                    c.drawCircle(cx, cy, minDim * 0.42f, rp)
                }
            }

            val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tintArgb
                this.style = Paint.Style.FILL
            }
            val strokeWidthRatio = when (controlStyle) {
                WidgetControlStyle.RING_HALO, WidgetControlStyle.MINIMAL_PURE -> 0.072f
                WidgetControlStyle.SOLID_STUDIO, WidgetControlStyle.NEO_CAPSULE -> 0.10f
                else -> 0.085f
            }
            val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tintArgb
                this.style = Paint.Style.STROKE
                strokeWidth = minDim * strokeWidthRatio
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }

            val iconScale = if (bgArgb != null || ringArgb != null) 0.48f else 0.64f
            val iw = minDim * iconScale
            val ih = minDim * iconScale
            val left = cx - iw * 0.5f
            val top = cy - ih * 0.5f

            when (glyph) {
                WidgetVectorGlyph.PLAY -> {
                    val p = AndroidPath().apply {
                        moveTo(left + iw * 0.22f, top + ih * 0.10f)
                        lineTo(left + iw * 0.90f, top + ih * 0.50f)
                        lineTo(left + iw * 0.22f, top + ih * 0.90f)
                        close()
                    }
                    c.drawPath(p, if (controlStyle == WidgetControlStyle.RING_HALO) strokeP else fillP)
                }
                WidgetVectorGlyph.PAUSE -> {
                    val barW = iw * 0.24f
                    val br = barW * 0.45f
                    c.drawRoundRect(RectF(left + iw * 0.18f, top + ih * 0.14f, left + iw * 0.18f + barW, top + ih * 0.86f), br, br, fillP)
                    c.drawRoundRect(RectF(left + iw * 0.82f - barW, top + ih * 0.14f, left + iw * 0.82f, top + ih * 0.86f), br, br, fillP)
                }
                WidgetVectorGlyph.PREV -> {
                    when (controlStyle) {
                        WidgetControlStyle.SOLID_STUDIO, WidgetControlStyle.NEO_CAPSULE -> {
                            val barW = iw * 0.15f
                            c.drawRoundRect(RectF(left + iw * 0.10f, top + ih * 0.18f, left + iw * 0.10f + barW, top + ih * 0.82f), barW / 2f, barW / 2f, fillP)
                            val tri = AndroidPath().apply {
                                moveTo(left + iw * 0.88f, top + ih * 0.16f)
                                lineTo(left + iw * 0.28f, top + ih * 0.50f)
                                lineTo(left + iw * 0.88f, top + ih * 0.84f)
                                close()
                            }
                            c.drawPath(tri, fillP)
                        }
                        WidgetControlStyle.MINIMAL_PURE -> {
                            c.drawLine(left + iw * 0.16f, top + ih * 0.22f, left + iw * 0.16f, top + ih * 0.78f, strokeP)
                            c.drawLine(left + iw * 0.78f, top + ih * 0.20f, left + iw * 0.36f, cy, strokeP)
                            c.drawLine(left + iw * 0.36f, cy, left + iw * 0.78f, top + ih * 0.80f, strokeP)
                        }
                        else -> {
                            val t1 = AndroidPath().apply {
                                moveTo(left + iw * 0.52f, top + ih * 0.18f)
                                lineTo(left + iw * 0.08f, cy)
                                lineTo(left + iw * 0.52f, top + ih * 0.82f)
                                close()
                            }
                            val t2 = AndroidPath().apply {
                                moveTo(left + iw * 0.92f, top + ih * 0.18f)
                                lineTo(left + iw * 0.48f, cy)
                                lineTo(left + iw * 0.92f, top + ih * 0.82f)
                                close()
                            }
                            c.drawPath(t1, fillP)
                            c.drawPath(t2, fillP)
                        }
                    }
                }
                WidgetVectorGlyph.NEXT -> {
                    when (controlStyle) {
                        WidgetControlStyle.SOLID_STUDIO, WidgetControlStyle.NEO_CAPSULE -> {
                            val barW = iw * 0.15f
                            c.drawRoundRect(RectF(left + iw * 0.90f - barW, top + ih * 0.18f, left + iw * 0.90f, top + ih * 0.82f), barW / 2f, barW / 2f, fillP)
                            val tri = AndroidPath().apply {
                                moveTo(left + iw * 0.12f, top + ih * 0.16f)
                                lineTo(left + iw * 0.72f, top + ih * 0.50f)
                                lineTo(left + iw * 0.12f, top + ih * 0.84f)
                                close()
                            }
                            c.drawPath(tri, fillP)
                        }
                        WidgetControlStyle.MINIMAL_PURE -> {
                            c.drawLine(left + iw * 0.84f, top + ih * 0.22f, left + iw * 0.84f, top + ih * 0.78f, strokeP)
                            c.drawLine(left + iw * 0.22f, top + ih * 0.20f, left + iw * 0.64f, cy, strokeP)
                            c.drawLine(left + iw * 0.64f, cy, left + iw * 0.22f, top + ih * 0.80f, strokeP)
                        }
                        else -> {
                            val t1 = AndroidPath().apply {
                                moveTo(left + iw * 0.08f, top + ih * 0.18f)
                                lineTo(left + iw * 0.52f, cy)
                                lineTo(left + iw * 0.08f, top + ih * 0.82f)
                                close()
                            }
                            val t2 = AndroidPath().apply {
                                moveTo(left + iw * 0.48f, top + ih * 0.18f)
                                lineTo(left + iw * 0.92f, cy)
                                lineTo(left + iw * 0.48f, top + ih * 0.82f)
                                close()
                            }
                            c.drawPath(t1, fillP)
                            c.drawPath(t2, fillP)
                        }
                    }
                }
                WidgetVectorGlyph.HEART_ON, WidgetVectorGlyph.HEART_OFF -> {
                    val hp = AndroidPath().apply {
                        moveTo(left + iw * 0.50f, top + ih * 0.88f)
                        cubicTo(left + iw * 0.12f, top + ih * 0.62f, left + iw * 0.04f, top + ih * 0.42f, left + iw * 0.04f, top + ih * 0.28f)
                        cubicTo(left + iw * 0.04f, top + ih * 0.12f, left + iw * 0.18f, top + ih * 0.06f, left + iw * 0.30f, top + ih * 0.06f)
                        cubicTo(left + iw * 0.40f, top + ih * 0.06f, left + iw * 0.46f, top + ih * 0.14f, left + iw * 0.50f, top + ih * 0.22f)
                        cubicTo(left + iw * 0.54f, top + ih * 0.14f, left + iw * 0.60f, top + ih * 0.06f, left + iw * 0.70f, top + ih * 0.06f)
                        cubicTo(left + iw * 0.82f, top + ih * 0.06f, left + iw * 0.96f, top + ih * 0.12f, left + iw * 0.96f, top + ih * 0.28f)
                        cubicTo(left + iw * 0.96f, top + ih * 0.42f, left + iw * 0.88f, top + ih * 0.62f, left + iw * 0.50f, top + ih * 0.88f)
                        close()
                    }
                    c.drawPath(hp, if (glyph == WidgetVectorGlyph.HEART_ON) fillP else strokeP)
                }
                WidgetVectorGlyph.SHUFFLE -> {
                    strokeP.strokeWidth = minDim * 0.072f
                    val p1 = AndroidPath().apply {
                        moveTo(left + iw * 0.10f, top + ih * 0.28f)
                        lineTo(left + iw * 0.34f, top + ih * 0.28f)
                        lineTo(left + iw * 0.66f, top + ih * 0.72f)
                        lineTo(left + iw * 0.88f, top + ih * 0.72f)
                    }
                    val p2 = AndroidPath().apply {
                        moveTo(left + iw * 0.10f, top + ih * 0.72f)
                        lineTo(left + iw * 0.34f, top + ih * 0.72f)
                        lineTo(left + iw * 0.66f, top + ih * 0.28f)
                        lineTo(left + iw * 0.88f, top + ih * 0.28f)
                    }
                    c.drawPath(p1, strokeP)
                    c.drawPath(p2, strokeP)
                    c.drawLine(left + iw * 0.76f, top + ih * 0.16f, left + iw * 0.90f, top + ih * 0.28f, strokeP)
                    c.drawLine(left + iw * 0.76f, top + ih * 0.40f, left + iw * 0.90f, top + ih * 0.28f, strokeP)
                    c.drawLine(left + iw * 0.76f, top + ih * 0.60f, left + iw * 0.90f, top + ih * 0.72f, strokeP)
                    c.drawLine(left + iw * 0.76f, top + ih * 0.84f, left + iw * 0.90f, top + ih * 0.72f, strokeP)
                }
                WidgetVectorGlyph.REPEAT, WidgetVectorGlyph.REPEAT_ONE -> {
                    strokeP.strokeWidth = minDim * 0.072f
                    val p1 = AndroidPath().apply {
                        moveTo(left + iw * 0.18f, top + ih * 0.52f)
                        lineTo(left + iw * 0.18f, top + ih * 0.28f)
                        lineTo(left + iw * 0.82f, top + ih * 0.28f)
                    }
                    val p2 = AndroidPath().apply {
                        moveTo(left + iw * 0.82f, top + ih * 0.48f)
                        lineTo(left + iw * 0.82f, top + ih * 0.72f)
                        lineTo(left + iw * 0.18f, top + ih * 0.72f)
                    }
                    c.drawPath(p1, strokeP)
                    c.drawPath(p2, strokeP)
                    c.drawLine(left + iw * 0.70f, top + ih * 0.16f, left + iw * 0.85f, top + ih * 0.28f, strokeP)
                    c.drawLine(left + iw * 0.70f, top + ih * 0.40f, left + iw * 0.85f, top + ih * 0.28f, strokeP)
                    c.drawLine(left + iw * 0.30f, top + ih * 0.60f, left + iw * 0.15f, top + ih * 0.72f, strokeP)
                    c.drawLine(left + iw * 0.30f, top + ih * 0.84f, left + iw * 0.15f, top + ih * 0.72f, strokeP)
                    if (glyph == WidgetVectorGlyph.REPEAT_ONE) {
                        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = tintArgb
                            textSize = ih * 0.38f
                            textAlign = Paint.Align.CENTER
                            isFakeBoldText = true
                        }
                        c.drawText("1", cx, cy + ih * 0.14f, tp)
                    }
                }
                WidgetVectorGlyph.VOL_DOWN -> {
                    strokeP.strokeWidth = minDim * 0.088f
                    c.drawLine(left + iw * 0.18f, cy, left + iw * 0.82f, cy, strokeP)
                }
                WidgetVectorGlyph.VOL_UP -> {
                    strokeP.strokeWidth = minDim * 0.088f
                    c.drawLine(left + iw * 0.18f, cy, left + iw * 0.82f, cy, strokeP)
                    c.drawLine(cx, top + ih * 0.18f, cx, top + ih * 0.82f, strokeP)
                }
                WidgetVectorGlyph.AUDIO_OUTPUT -> {
                    strokeP.strokeWidth = minDim * 0.072f
                    c.drawArc(RectF(left + iw * 0.12f, top + ih * 0.12f, left + iw * 0.88f, top + ih * 0.88f), 145f, 250f, false, strokeP)
                    c.drawArc(RectF(left + iw * 0.28f, top + ih * 0.28f, left + iw * 0.72f, top + ih * 0.72f), 150f, 240f, false, strokeP)
                    val tri = AndroidPath().apply {
                        moveTo(cx, top + ih * 0.56f)
                        lineTo(left + iw * 0.32f, top + ih * 0.88f)
                        lineTo(left + iw * 0.68f, top + ih * 0.88f)
                        close()
                    }
                    c.drawPath(tri, fillP)
                }
            }

            glyphCache.put(cacheKey, bmp)
            bmp
        } catch (_: Throwable) {
            safeFallbackBitmap()
        }
    }

    private fun createFastBlurredBackdrop(source: Bitmap, radius: Int): Bitmap {
        val blurKey = "${System.identityHashCode(source)}|${source.width}x${source.height}|$radius"
        blurredBackdropCache.get(blurKey)?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }?.let { return it }

        val tinyW = 72
        val tinyH = 72
        val scaled = try {
            Bitmap.createScaledBitmap(source, tinyW, tinyH, true)
        } catch (_: Throwable) {
            return source
        }
        if (radius <= 0) {
            blurredBackdropCache.put(blurKey, scaled)
            return scaled
        }
        return try {
            val out = scaled.copy(Bitmap.Config.ARGB_8888, true) ?: run {
                blurredBackdropCache.put(blurKey, scaled)
                return scaled
            }
            if (scaled !== source && !scaled.isRecycled) {
                try { scaled.recycle() } catch (_: Throwable) {}
            }
            val pixels = IntArray(tinyW * tinyH)
            out.getPixels(pixels, 0, tinyW, 0, 0, tinyW, tinyH)
            val temp = IntArray(tinyW * tinyH)
            val passes = if (radius >= 8) 3 else 2
            val r = (radius / 2).coerceIn(1, 7)
            repeat(passes) {
                boxBlurHorizontal(pixels, temp, tinyW, tinyH, r)
                boxBlurVertical(temp, pixels, tinyW, tinyH, r)
            }
            out.setPixels(pixels, 0, tinyW, 0, 0, tinyW, tinyH)
            blurredBackdropCache.put(blurKey, out)
            out
        } catch (_: Throwable) {
            blurredBackdropCache.put(blurKey, scaled)
            scaled
        }
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = (r * 2) + 1
        for (y in 0 until h) {
            val row = y * w
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val px = src[row + i.coerceIn(0, w - 1)]
                sr += (px shr 16) and 0xFF
                sg += (px shr 8) and 0xFF
                sb += px and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val outPx = src[row + (x - r).coerceIn(0, w - 1)]
                val inPx = src[row + (x + r + 1).coerceIn(0, w - 1)]
                sr += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                sg += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                sb += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = (r * 2) + 1
        for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val px = src[i.coerceIn(0, h - 1) * w + x]
                sr += (px shr 16) and 0xFF
                sg += (px shr 8) and 0xFF
                sb += px and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val outPx = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inPx = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                sr += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                sg += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                sb += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }

    private fun centerCropRect(
        srcW: Int,
        srcH: Int,
        dstW: Int,
        dstH: Int,
        verticalBias: Float = 0.5f
    ): Rect {
        val safeSrcW = srcW.coerceAtLeast(1)
        val safeSrcH = srcH.coerceAtLeast(1)
        val srcRatio = safeSrcW.toFloat() / safeSrcH
        val dstRatio = dstW.coerceAtLeast(1).toFloat() / dstH.coerceAtLeast(1)
        return if (srcRatio > dstRatio) {
            val cropW = (safeSrcH * dstRatio).roundToInt().coerceIn(1, safeSrcW)
            val left = (safeSrcW - cropW) / 2
            Rect(left, 0, left + cropW, safeSrcH)
        } else {
            val cropH = (safeSrcW / dstRatio).roundToInt().coerceIn(1, safeSrcH)
            val maxTop = (safeSrcH - cropH).coerceAtLeast(0)
            val top = (maxTop * verticalBias.coerceIn(0f, 1f)).roundToInt().coerceIn(0, maxTop)
            Rect(0, top, safeSrcW, top + cropH)
        }
    }

    private fun shiftHue(argb: Int, deltaDeg: Float): Int {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        hsv[0] = (hsv[0] + deltaDeg) % 360f
        return AndroidColor.HSVToColor(hsv)
    }

    private fun luminance(argb: Int): Float {
        val r = AndroidColor.red(argb) / 255f
        val g = AndroidColor.green(argb) / 255f
        val b = AndroidColor.blue(argb) / 255f
        return (0.299f * r + 0.587f * g + 0.114f * b)
    }

    fun withAlpha(argb: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (argb and 0x00FFFFFF)
    }
}

// =========================================================================
// 📌 PER-WIDGET INSTANCE STORE + INDEPENDENT SOURCE TRACKS & SMART SWITCHING
// =========================================================================

@UnstableApi
object MelovishWidgetPresetStore {
    private const val PREFS_NAME = "melovish_widget_instances_v3"
    const val ACTION_WIDGET_PINNED = "com.melovish.player.ACTION_WIDGET_PINNED"

    private fun prefs(context: Context): SharedPreferences? = safeWidgetPrefs(context, PREFS_NAME)

    private fun safeAppWidgetManager(context: Context): AppWidgetManager? {
        return try {
            AppWidgetManager.getInstance(context.applicationContext)
        } catch (_: Throwable) {
            null
        }
    }

    fun defaultConfigForSlot(slot: WidgetSlotKind): WidgetInstanceConfig {
        return when (slot) {
            WidgetSlotKind.BAR_4X1 -> WidgetInstanceConfig(
                layout = WidgetLayoutTemplate.LIQUID_PILL,
                artFitMode = WidgetArtFitMode.FRAMED_SYMMETRY,
                artShape = WidgetArtShapeMode.CIRCLE,
                surfaceStyle = WidgetSurfaceStyle.FROSTED_DIALOG,
                backdropMode = WidgetBackdropMode.BLURRED_ART,
                surfaceOpacity = 0.52f,
                cornerRadiusDp = 30,
                innerPaddingDp = 8,
                titleFontSp = 15,
                playButtonSizeDp = 42,
                actionButtonSizeDp = 30,
                showSourcePill = false,
                showProgressBar = true,
                showTimestamps = false,
                showShuffleRepeat = false,
                showFavorite = false,
                showMiniQueue = false
            )
            WidgetSlotKind.CARD_4X2 -> WidgetInstanceConfig(
                layout = WidgetLayoutTemplate.EDGE_ART_CARD,
                artFitMode = WidgetArtFitMode.FRAMED_SYMMETRY,
                artShape = WidgetArtShapeMode.ROUNDED,
                surfaceStyle = WidgetSurfaceStyle.FROSTED_DIALOG,
                backdropMode = WidgetBackdropMode.BLURRED_ART,
                surfaceOpacity = 0.56f,
                cornerRadiusDp = 26,
                innerPaddingDp = 12,
                titleFontSp = 16,
                playButtonSizeDp = 46,
                actionButtonSizeDp = 32,
                showSourcePill = true,
                showProgressBar = true,
                showTimestamps = true,
                showShuffleRepeat = true,
                showFavorite = true,
                showMiniQueue = false
            )
            WidgetSlotKind.POSTER_4X6 -> WidgetInstanceConfig(
                layout = WidgetLayoutTemplate.HERO_POSTER,
                artFitMode = WidgetArtFitMode.EDGE_TO_EDGE,
                artShape = WidgetArtShapeMode.FLUSH,
                surfaceStyle = WidgetSurfaceStyle.FROSTED_DIALOG,
                backdropMode = WidgetBackdropMode.BLURRED_ART,
                surfaceOpacity = 0.62f,
                cornerRadiusDp = 28,
                innerPaddingDp = 14,
                titleFontSp = 19,
                playButtonSizeDp = 54,
                actionButtonSizeDp = 34,
                showSourcePill = true,
                showProgressBar = true,
                showTimestamps = true,
                showShuffleRepeat = true,
                showFavorite = true,
                showVolumeControls = false,
                showMiniQueue = true
            )
            WidgetSlotKind.CUSTOM -> WidgetInstanceConfig(
                layout = WidgetLayoutTemplate.EDGE_ART_CARD,
                artFitMode = WidgetArtFitMode.FRAMED_SYMMETRY,
                artShape = WidgetArtShapeMode.ROUNDED,
                surfaceStyle = WidgetSurfaceStyle.LIQUID_GLASS,
                backdropMode = WidgetBackdropMode.BLURRED_ART,
                surfaceOpacity = 0.54f,
                cornerRadiusDp = 26,
                innerPaddingDp = 12,
                titleFontSp = 16,
                playButtonSizeDp = 46,
                actionButtonSizeDp = 32
            )
        }
    }

    fun applyStarterTemplate(base: WidgetInstanceConfig, template: WidgetLayoutTemplate): WidgetInstanceConfig {
        return when (template) {
            WidgetLayoutTemplate.EDGE_ART_CARD -> base.copy(
                layout = template,
                artFitMode = WidgetArtFitMode.FRAMED_SYMMETRY,
                artShape = WidgetArtShapeMode.ROUNDED,
                titleFontSp = 16,
                playButtonSizeDp = 46,
                actionButtonSizeDp = 32,
                showArtwork = true,
                showProgressBar = true,
                showMiniQueue = false
            )
            WidgetLayoutTemplate.LIQUID_PILL -> base.copy(
                layout = template,
                artFitMode = WidgetArtFitMode.FRAMED_SYMMETRY,
                artShape = WidgetArtShapeMode.CIRCLE,
                cornerRadiusDp = 32,
                innerPaddingDp = 8,
                titleFontSp = 15,
                playButtonSizeDp = 42,
                actionButtonSizeDp = 30,
                showArtwork = true,
                showTimestamps = false,
                showMiniQueue = false
            )
            WidgetLayoutTemplate.HERO_POSTER -> base.copy(
                layout = template,
                artFitMode = WidgetArtFitMode.EDGE_TO_EDGE,
                artShape = WidgetArtShapeMode.FLUSH,
                cornerRadiusDp = 28,
                innerPaddingDp = 14,
                titleFontSp = 19,
                playButtonSizeDp = 54,
                actionButtonSizeDp = 34,
                showArtwork = true,
                showProgressBar = true,
                showTimestamps = true,
                showFavorite = true,
                showMiniQueue = true
            )
            WidgetLayoutTemplate.MINIMAL_STACK -> base.copy(
                layout = template,
                surfaceStyle = WidgetSurfaceStyle.FLAT_MINIMAL,
                backdropMode = WidgetBackdropMode.WALLPAPER_THROUGH,
                titleFontSp = 18,
                playButtonSizeDp = 48,
                actionButtonSizeDp = 32,
                showArtwork = false,
                showProgressBar = true,
                showMiniQueue = false
            )
        }
    }

    fun loadWidgetConfig(context: Context, appWidgetId: Int, fallbackSlot: WidgetSlotKind): WidgetInstanceConfig {
        val p = prefs(context) ?: return defaultConfigForSlot(fallbackSlot)
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val raw = try { p.getString("widget_cfg_$appWidgetId", null) } catch (_: Throwable) { null }
            if (!raw.isNullOrBlank()) {
                return deserializeConfig(raw, defaultConfigForSlot(fallbackSlot))
            }
            val pendingRaw = try { p.getString("pending_pin_cfg", null) } catch (_: Throwable) { null }
            val pendingSlot = try { p.getString("pending_pin_slot", null) } catch (_: Throwable) { null }
            val pendingTs = try { p.getLong("pending_pin_ts", 0L) } catch (_: Throwable) { 0L }
            if (!pendingRaw.isNullOrBlank() &&
                pendingSlot == fallbackSlot.name &&
                (System.currentTimeMillis() - pendingTs) < 25_000L
            ) {
                try {
                    p.edit()
                        .putString("widget_cfg_$appWidgetId", pendingRaw)
                        .remove("pending_pin_cfg")
                        .remove("pending_pin_slot")
                        .remove("pending_pin_ts")
                        .apply()
                } catch (_: Throwable) {}
                return deserializeConfig(pendingRaw, defaultConfigForSlot(fallbackSlot))
            }
        }
        return defaultConfigForSlot(fallbackSlot)
    }

    fun saveWidgetConfig(context: Context, appWidgetId: Int, config: WidgetInstanceConfig) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val appCtx = context.applicationContext
        try {
            prefs(appCtx)?.edit()?.putString("widget_cfg_$appWidgetId", serializeConfig(config))?.apply()
        } catch (_: Throwable) {}
        MelovishWidgetStore.refreshWidgetSourceTracksAsync(appCtx, appWidgetId, config)
        MelovishWidgetStore.requestAllWidgetsRefresh(appCtx)
    }

    fun deleteWidgetConfig(context: Context, appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        try {
            prefs(context)?.edit()
                ?.remove("widget_cfg_$appWidgetId")
                ?.remove("widget_tracks_$appWidgetId")
                ?.apply()
        } catch (_: Throwable) {}
    }

    fun saveWidgetTracks(context: Context, appWidgetId: Int, tracks: List<WidgetTrackEntry>) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        try {
            val arr = JSONArray()
            for (t in tracks) {
                arr.put(JSONObject().apply { put("id", t.id); put("t", t.title); put("a", t.artist) })
            }
            prefs(context)?.edit()?.putString("widget_tracks_$appWidgetId", arr.toString())?.apply()
        } catch (_: Throwable) {}
    }

    fun loadWidgetTracks(context: Context, appWidgetId: Int): List<WidgetTrackEntry> {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return emptyList()
        val raw = try { prefs(context)?.getString("widget_tracks_$appWidgetId", null) } catch (_: Throwable) { null }
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<WidgetTrackEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(WidgetTrackEntry(o.optLong("id", -1L), o.optString("t", ""), o.optString("a", "")))
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun resolveSourceQueueSongs(
        context: Context,
        manager: MusicManager,
        cfg: WidgetInstanceConfig
    ): Pair<String, List<Song>> {
        return try {
            val allSnap = manager.allSongs.toList()
            val byId = allSnap.associateBy { it.id }
            when (cfg.sourceType) {
                WidgetSourceType.ACTIVE_QUEUE -> {
                    manager.currentSectionName.ifBlank { "Queue" } to manager.playbackQueue.toList()
                }
                WidgetSourceType.SAVED_QUEUE -> {
                    MelovishMultiQueueManager.init(context)
                    val slot = MelovishMultiQueueManager.queues.find { it.id == cfg.sourceValue }
                        ?: MelovishMultiQueueManager.queues.find { it.name.equals(cfg.sourceDisplayLabel, ignoreCase = true) }
                    if (slot != null && slot.songIds.isNotEmpty()) {
                        slot.sectionName.ifBlank { slot.name } to slot.songIds.mapNotNull { byId[it] }
                    } else {
                        val rec = MelovishMultiQueueManager.recentQueues.find { it.id == cfg.sourceValue }
                            ?: MelovishMultiQueueManager.recentQueues.find { it.label.equals(cfg.sourceDisplayLabel, ignoreCase = true) }
                        if (rec != null && rec.songIds.isNotEmpty()) {
                            rec.label to rec.songIds.mapNotNull { byId[it] }
                        } else {
                            cfg.shortSourceChip() to emptyList()
                        }
                    }
                }
                WidgetSourceType.FOLDER -> {
                    val f = cfg.sourceValue
                    f.ifBlank { "Folder" } to allSnap.filter { it.folderName.equals(f, ignoreCase = true) }
                }
                WidgetSourceType.PLAYLIST -> {
                    val pl = manager.customPlaylists.toList().find { it.id == cfg.sourceValue }
                        ?: manager.customPlaylists.toList().find { it.name.equals(cfg.sourceDisplayLabel, ignoreCase = true) }
                    if (pl != null) {
                        val idSet = pl.songIds.toHashSet()
                        pl.name to allSnap.filter { it.id in idSet }
                    } else {
                        cfg.sourceDisplayLabel.ifBlank { "Playlist" } to emptyList()
                    }
                }
                WidgetSourceType.FAVORITES -> "Favorites" to allSnap.filter { manager.isSongFavorite(it.id) }
                WidgetSourceType.ALL_SONGS -> "All Songs" to manager.getSortedSongs()
            }
        } catch (_: Throwable) {
            cfg.shortSourceChip() to emptyList()
        }
    }

    fun resolveTracksForConfig(
        context: Context,
        manager: MusicManager,
        cfg: WidgetInstanceConfig,
        limit: Int = 4
    ): List<WidgetTrackEntry> {
        return try {
            val (_, songs) = resolveSourceQueueSongs(context, manager, cfg)
            if (songs.isEmpty()) return emptyList()
            val curId = manager.currentSong?.id
            val curIdx = if (curId != null) songs.indexOfFirst { it.id == curId } else -1
            val slice = if (curIdx != -1 && curIdx + 1 < songs.size) {
                songs.subList(curIdx + 1, (curIdx + 1 + limit).coerceAtMost(songs.size))
            } else {
                songs.take(limit)
            }
            slice.map { WidgetTrackEntry(it.id, it.title, it.artist.ifBlank { "Unknown" }) }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun syncAllPlacedWidgetSourceTracks(context: Context, manager: MusicManager) {
        try {
            val placed = getAllPlacedWidgets(context)
            for (entry in placed) {
                if (entry.config.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                    val tracks = resolveTracksForConfig(context, manager, entry.config, limit = 4)
                    saveWidgetTracks(context, entry.appWidgetId, tracks)
                }
            }
        } catch (_: Throwable) {}
    }

    fun loadDraftConfig(context: Context): WidgetInstanceConfig {
        val raw = try { prefs(context)?.getString("studio_draft_cfg", null) } catch (_: Throwable) { null }
        return if (!raw.isNullOrBlank()) deserializeConfig(raw, defaultConfigForSlot(WidgetSlotKind.CARD_4X2))
        else defaultConfigForSlot(WidgetSlotKind.CARD_4X2)
    }

    fun saveDraftConfig(context: Context, config: WidgetInstanceConfig) {
        try {
            prefs(context)?.edit()?.putString("studio_draft_cfg", serializeConfig(config))?.apply()
        } catch (_: Throwable) {}
    }

    fun savePendingPinConfig(context: Context, slot: WidgetSlotKind, config: WidgetInstanceConfig) {
        try {
            prefs(context)?.edit()
                ?.putString("pending_pin_cfg", serializeConfig(config))
                ?.putString("pending_pin_slot", slot.name)
                ?.putLong("pending_pin_ts", System.currentTimeMillis())
                ?.apply()
        } catch (_: Throwable) {}
    }

    fun bindPendingPinToId(context: Context, appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val p = prefs(context) ?: return
        val raw = try { p.getString("pending_pin_cfg", null) } catch (_: Throwable) { null } ?: return
        try {
            p.edit()
                .putString("widget_cfg_$appWidgetId", raw)
                .remove("pending_pin_cfg")
                .remove("pending_pin_slot")
                .remove("pending_pin_ts")
                .apply()
            val cfg = loadWidgetConfig(context, appWidgetId, resolveSlotKindForId(context, appWidgetId))
            if (cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                MelovishWidgetStore.refreshWidgetSourceTracksAsync(context, appWidgetId, cfg)
            }
        } catch (_: Throwable) {}
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
    }

    fun hasAnyPlacedWidgets(context: Context): Boolean {
        val awm = safeAppWidgetManager(context) ?: return false
        val appCtx = context.applicationContext
        val receivers = arrayOf(
            MelovishWidget4x1Receiver::class.java,
            MelovishWidget4x2Receiver::class.java,
            MelovishWidget4x4Receiver::class.java,
            MelovishWidgetCustomReceiver::class.java
        )
        for (cls in receivers) {
            try {
                if (awm.getAppWidgetIds(ComponentName(appCtx, cls)).isNotEmpty()) return true
            } catch (_: Throwable) {}
        }
        return false
    }

    fun getAllPlacedWidgets(context: Context): List<PlacedWidgetEntry> {
        val awm = safeAppWidgetManager(context) ?: return emptyList()
        val appCtx = context.applicationContext
        val result = ArrayList<PlacedWidgetEntry>()
        val providers = listOf(
            WidgetSlotKind.BAR_4X1 to MelovishWidget4x1Receiver::class.java,
            WidgetSlotKind.CARD_4X2 to MelovishWidget4x2Receiver::class.java,
            WidgetSlotKind.POSTER_4X6 to MelovishWidget4x4Receiver::class.java,
            WidgetSlotKind.CUSTOM to MelovishWidgetCustomReceiver::class.java
        )
        for ((kind, cls) in providers) {
            try {
                val ids = awm.getAppWidgetIds(ComponentName(appCtx, cls))
                for (id in ids) {
                    result.add(PlacedWidgetEntry(id, kind, loadWidgetConfig(appCtx, id, kind)))
                }
            } catch (_: Throwable) {}
        }
        return result.sortedBy { it.appWidgetId }
    }

    fun resolveSlotKindForId(context: Context, appWidgetId: Int): WidgetSlotKind {
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            try {
                val className = safeAppWidgetManager(context)
                    ?.getAppWidgetInfo(appWidgetId)
                    ?.provider
                    ?.className
                    .orEmpty()
                when {
                    className.endsWith("MelovishWidget4x1Receiver") -> return WidgetSlotKind.BAR_4X1
                    className.endsWith("MelovishWidget4x2Receiver") -> return WidgetSlotKind.CARD_4X2
                    className.endsWith("MelovishWidget4x4Receiver") -> return WidgetSlotKind.POSTER_4X6
                    className.endsWith("MelovishWidgetCustomReceiver") -> return WidgetSlotKind.CUSTOM
                }
            } catch (_: Throwable) {}
        }
        return getAllPlacedWidgets(context).find { it.appWidgetId == appWidgetId }?.slotKind
            ?: WidgetSlotKind.CARD_4X2
    }

    fun requestPinWidgetFromApp(
        context: Context,
        slotKind: WidgetSlotKind,
        config: WidgetInstanceConfig
    ): Boolean {
        val appCtx = context.applicationContext
        val awm = safeAppWidgetManager(appCtx) ?: return false
        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !awm.isRequestPinAppWidgetSupported) {
                return false
            }
            savePendingPinConfig(appCtx, slotKind, config)
            val receiverClass = when (slotKind) {
                WidgetSlotKind.BAR_4X1 -> MelovishWidget4x1Receiver::class.java
                WidgetSlotKind.CARD_4X2 -> MelovishWidget4x2Receiver::class.java
                WidgetSlotKind.POSTER_4X6 -> MelovishWidget4x4Receiver::class.java
                WidgetSlotKind.CUSTOM -> MelovishWidgetCustomReceiver::class.java
            }
            val provider = ComponentName(appCtx, receiverClass)
            val callbackIntent = Intent(appCtx, MelovishWidgetPinnedReceiver::class.java).apply {
                action = ACTION_WIDGET_PINNED
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val successCallback = PendingIntent.getBroadcast(appCtx, slotKind.ordinal + 700, callbackIntent, flags)
            awm.requestPinAppWidget(provider, null, successCallback)
        } catch (_: Throwable) {
            false
        }
    }

    fun savePendingColdSource(context: Context, appWidgetId: Int) {
        try {
            prefs(context)?.edit()
                ?.putInt("pending_cold_widget_id", appWidgetId)
                ?.putLong("pending_cold_ts", System.currentTimeMillis())
                ?.apply()
        } catch (_: Throwable) {}
    }

    fun consumeAndPlayPendingSource(context: Context, manager: MusicManager): Boolean {
        return try {
            val p = prefs(context) ?: return false
            val wid = p.getInt("pending_cold_widget_id", AppWidgetManager.INVALID_APPWIDGET_ID)
            val ts = p.getLong("pending_cold_ts", 0L)
            if (wid == AppWidgetManager.INVALID_APPWIDGET_ID) return false
            p.edit().remove("pending_cold_widget_id").remove("pending_cold_ts").apply()
            if (System.currentTimeMillis() - ts > 15_000L) return false
            val cfg = loadWidgetConfig(context, wid, resolveSlotKindForId(context, wid))
            if (cfg.sourceType == WidgetSourceType.ACTIVE_QUEUE) return false
            playWidgetSourceNow(context, manager, cfg, forceRestartSource = true)
        } catch (_: Throwable) {
            false
        }
    }

    fun playWidgetSourceNow(
        context: Context,
        manager: MusicManager,
        cfg: WidgetInstanceConfig,
        forceRestartSource: Boolean = false
    ): Boolean {
        return try {
            if (cfg.sourceType == WidgetSourceType.ACTIVE_QUEUE) {
                if (forceRestartSource) {
                    MelovishMultiQueueManager.init(context)
                    val playableQueues = MelovishMultiQueueManager.queues.filter { it.songIds.isNotEmpty() }
                    if (playableQueues.size >= 2) {
                        val curIdx = playableQueues.indexOfFirst { it.id == MelovishMultiQueueManager.activeQueueId }
                        val nextSlot = playableQueues[(curIdx + 1) % playableQueues.size]
                        MelovishMultiQueueManager.switchToQueueSmooth(context, manager, nextSlot.id, delayMs = 0L)
                        return true
                    }
                    val otherRecent = MelovishMultiQueueManager.recentQueues.firstOrNull {
                        it.songIds.isNotEmpty() && !it.label.equals(manager.currentSectionName, ignoreCase = true)
                    }
                    if (otherRecent != null) {
                        MelovishMultiQueueManager.restoreRecentQueueSmooth(context, manager, otherRecent.id, delayMs = 0L)
                        return true
                    }
                    val launch = Intent(context.applicationContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    context.applicationContext.startActivity(launch)
                    return true
                }
                if (manager.currentSong != null) manager.togglePlayPause()
                else manager.resumeLastPlayed()
                return true
            }

            if (cfg.sourceType == WidgetSourceType.SAVED_QUEUE) {
                MelovishMultiQueueManager.init(context)
                val namedSlot = MelovishMultiQueueManager.queues.find { it.id == cfg.sourceValue }
                    ?: MelovishMultiQueueManager.queues.find { it.name.equals(cfg.sourceDisplayLabel, ignoreCase = true) }
                if (namedSlot != null) {
                    val alreadyOnSlot = !forceRestartSource &&
                        manager.currentSong != null &&
                        MelovishMultiQueueManager.activeQueueId == namedSlot.id &&
                        (namedSlot.songIds.isEmpty() || manager.currentSong?.id in namedSlot.songIds)
                    if (alreadyOnSlot) {
                        manager.togglePlayPause()
                        return true
                    }
                    if (cfg.shuffleOnPlay && namedSlot.songIds.isNotEmpty()) {
                        val byId = manager.allSongs.toList().associateBy { it.id }
                        val resolved = namedSlot.songIds.mapNotNull { byId[it] }
                        if (resolved.isNotEmpty()) {
                            manager.playShuffled(resolved, namedSlot.sectionName.ifBlank { namedSlot.name })
                            return true
                        }
                    }
                    if (namedSlot.songIds.isNotEmpty()) {
                        MelovishMultiQueueManager.switchToQueueSmooth(context, manager, namedSlot.id, delayMs = 0L)
                        return true
                    }
                }
                val recentSnap = MelovishMultiQueueManager.recentQueues.find { it.id == cfg.sourceValue }
                    ?: MelovishMultiQueueManager.recentQueues.find { it.label.equals(cfg.sourceDisplayLabel, ignoreCase = true) }
                if (recentSnap != null && recentSnap.songIds.isNotEmpty()) {
                    if (cfg.shuffleOnPlay) {
                        val byId = manager.allSongs.toList().associateBy { it.id }
                        val resolved = recentSnap.songIds.mapNotNull { byId[it] }
                        if (resolved.isNotEmpty()) {
                            manager.playShuffled(resolved, recentSnap.label)
                            return true
                        }
                    }
                    MelovishMultiQueueManager.restoreRecentQueueSmooth(context, manager, recentSnap.id, delayMs = 0L)
                    return true
                }
                if (!forceRestartSource) {
                    if (manager.currentSong != null) manager.togglePlayPause()
                    else manager.resumeLastPlayed()
                }
                return true
            }

            val (sectionName, tracks) = resolveSourceQueueSongs(context, manager, cfg)
            if (tracks.isEmpty()) {
                if (!forceRestartSource) {
                    if (manager.currentSong != null) manager.togglePlayPause()
                    else manager.resumeLastPlayed()
                }
                return true
            }

            val alreadyOnSource = !forceRestartSource &&
                manager.currentSong != null &&
                manager.currentSectionName.equals(sectionName, ignoreCase = true) &&
                tracks.any { it.id == manager.currentSong?.id }

            if (alreadyOnSource) {
                manager.togglePlayPause()
                return true
            }

            if (cfg.shuffleOnPlay) {
                manager.playShuffled(tracks, sectionName)
            } else {
                manager.playSong(tracks.first(), tracks, sectionName)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun serializeConfig(c: WidgetInstanceConfig): String {
        return JSONObject().apply {
            put("layout", c.layout.name)
            put("artFit", c.artFitMode.name)
            put("artShape", c.artShape.name)
            put("surface", c.surfaceStyle.name)
            put("backdrop", c.backdropMode.name)
            put("blur", c.artBlurStrength.toDouble())
            put("opacity", c.surfaceOpacity.toDouble())
            put("tintMode", c.tintMode.name)
            put("customTint", c.customTintArgb)
            put("tintInt", c.tintIntensity.toDouble())
            put("contrast", c.contrastMode.name)
            put("corner", c.cornerRadiusDp)
            put("widthPct", c.widthPercent)
            put("heightPct", c.heightPercent)
            put("pad", c.innerPaddingDp)
            put("artScale", c.artScale.toDouble())
            put("titleSp", c.titleFontSp)
            put("playDp", c.playButtonSizeDp)
            put("actDp", c.actionButtonSizeDp)
            put("ctrlStyle", c.controlStyle.name)
            put("progStyle", c.progressStyle.name)
            put("progOp", c.progressOpacity.toDouble())
            put("showArt", c.showArtwork)
            put("showSrc", c.showSourcePill)
            put("showProg", c.showProgressBar)
            put("showTime", c.showTimestamps)
            put("showFav", c.showFavorite)
            put("showShufRep", c.showShuffleRepeat)
            put("showOut", c.showOutputPill)
            put("showVol", c.showVolumeControls)
            put("showQueue", c.showMiniQueue)
            put("srcType", c.sourceType.name)
            put("srcVal", c.sourceValue)
            put("srcLbl", c.sourceDisplayLabel)
            put("shufPlay", c.shuffleOnPlay)
        }.toString()
    }

    private fun deserializeConfig(raw: String, fb: WidgetInstanceConfig): WidgetInstanceConfig {
        return try {
            val o = JSONObject(raw)
            WidgetInstanceConfig(
                layout = runCatching { WidgetLayoutTemplate.valueOf(o.optString("layout", fb.layout.name)) }.getOrDefault(fb.layout),
                artFitMode = runCatching { WidgetArtFitMode.valueOf(o.optString("artFit", fb.artFitMode.name)) }.getOrDefault(fb.artFitMode),
                artShape = runCatching { WidgetArtShapeMode.valueOf(o.optString("artShape", fb.artShape.name)) }.getOrDefault(fb.artShape),
                surfaceStyle = runCatching { WidgetSurfaceStyle.valueOf(o.optString("surface", fb.surfaceStyle.name)) }.getOrDefault(fb.surfaceStyle),
                backdropMode = runCatching { WidgetBackdropMode.valueOf(o.optString("backdrop", fb.backdropMode.name)) }.getOrDefault(fb.backdropMode),
                artBlurStrength = o.optDouble("blur", fb.artBlurStrength.toDouble()).toFloat().coerceIn(0f, 1f),
                surfaceOpacity = o.optDouble("opacity", fb.surfaceOpacity.toDouble()).toFloat().coerceIn(0f, 1f),
                tintMode = runCatching { WidgetTintMode.valueOf(o.optString("tintMode", fb.tintMode.name)) }.getOrDefault(fb.tintMode),
                customTintArgb = o.optInt("customTint", fb.customTintArgb),
                tintIntensity = o.optDouble("tintInt", fb.tintIntensity.toDouble()).toFloat().coerceIn(0f, 1f),
                contrastMode = runCatching { WidgetContrastMode.valueOf(o.optString("contrast", fb.contrastMode.name)) }.getOrDefault(fb.contrastMode),
                cornerRadiusDp = o.optInt("corner", fb.cornerRadiusDp).coerceIn(6, 36),
                widthPercent = o.optInt("widthPct", fb.widthPercent).coerceIn(72, 100),
                heightPercent = o.optInt("heightPct", fb.heightPercent).coerceIn(38, 100),
                innerPaddingDp = o.optInt("pad", fb.innerPaddingDp).coerceIn(4, 22),
                artScale = o.optDouble("artScale", fb.artScale.toDouble()).toFloat().coerceIn(0.70f, 1.25f),
                titleFontSp = o.optInt("titleSp", fb.titleFontSp).coerceIn(12, 24),
                playButtonSizeDp = o.optInt("playDp", fb.playButtonSizeDp).coerceIn(34, 66),
                actionButtonSizeDp = o.optInt("actDp", fb.actionButtonSizeDp).coerceIn(22, 44),
                controlStyle = runCatching { WidgetControlStyle.valueOf(o.optString("ctrlStyle", fb.controlStyle.name)) }.getOrDefault(fb.controlStyle),
                progressStyle = runCatching { WidgetProgressStyle.valueOf(o.optString("progStyle", fb.progressStyle.name)) }.getOrDefault(fb.progressStyle),
                progressOpacity = o.optDouble("progOp", fb.progressOpacity.toDouble()).toFloat().coerceIn(0.15f, 1f),
                showArtwork = o.optBoolean("showArt", fb.showArtwork),
                showSourcePill = o.optBoolean("showSrc", fb.showSourcePill),
                showProgressBar = o.optBoolean("showProg", fb.showProgressBar),
                showTimestamps = o.optBoolean("showTime", fb.showTimestamps),
                showFavorite = o.optBoolean("showFav", fb.showFavorite),
                showShuffleRepeat = o.optBoolean("showShufRep", fb.showShuffleRepeat),
                showOutputPill = o.optBoolean("showOut", fb.showOutputPill),
                showVolumeControls = o.optBoolean("showVol", fb.showVolumeControls),
                showMiniQueue = o.optBoolean("showQueue", fb.showMiniQueue),
                sourceType = runCatching { WidgetSourceType.valueOf(o.optString("srcType", fb.sourceType.name)) }.getOrDefault(fb.sourceType),
                sourceValue = o.optString("srcVal", fb.sourceValue),
                sourceDisplayLabel = o.optString("srcLbl", fb.sourceDisplayLabel),
                shuffleOnPlay = o.optBoolean("shufPlay", fb.shuffleOnPlay)
            )
        } catch (_: Throwable) {
            fb
        }
    }
}

// =========================================================================
// 📌 SMART ZERO-WASTE BATTERY ENGINE + HD ART CACHE + REACTIVE WIDGET STORE
// =========================================================================

@UnstableApi
object MelovishWidgetStore {
    private const val PREFS_NAME = "melovish_widgets_v2"
    private const val ART_FILE_NAME = "melovish_widget_art_v3.jpg"
    private const val ACTIVE_SMOOTH_WINDOW_MS = 25_000L

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException && BuildConfig.DEBUG) {
            throwable.printStackTrace()
        }
    }
    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val refreshMutex = Mutex()
    private val refreshPending = AtomicBoolean(false)
    private val stateRevCounter = AtomicLong(1L)
    private val tickerLock = Any()
    private val artCacheLock = Any()

    // Lifecycle & Screen Visibility Tracking (0% battery waste when screen off, locked, or in-app!)
    private val hooksRegistered = AtomicBoolean(false)
    private val startedActivities = AtomicInteger(0)
    @Volatile private var isAppInForeground: Boolean = false
    @Volatile private var activeWindowUntilMs: Long = 0L
    @Volatile private var lastTickProgressBucket: Int = -1
    @Volatile private var lastTickSecondBucket: Long = -1L

    private var liveTickerJob: Job? = null
    @Volatile private var lastArtSongId: Long = -999L
    @Volatile private var lastPrimaryArgb: Int = 0xFF1E293B.toInt()
    @Volatile private var lastSecondaryArgb: Int = 0xFF334155.toInt()
    @Volatile private var lastGlowArgb: Int = 0xFF00B4D8.toInt()
    @Volatile private var cachedDiskArtBitmap: Bitmap? = null
    @Volatile private var cachedDiskArtStamp: Long = -1L
    @Volatile private var cachedDiskArtLength: Long = -1L

    private fun prefs(context: Context): SharedPreferences? = safeWidgetPrefs(context, PREFS_NAME)

    /**
     * Marks the widget as actively being interacted with / viewed on Home Screen so
     * it runs at full 1-second smooth cadence for ACTIVE_SMOOTH_WINDOW_MS before cruising.
     */
    fun markWidgetActiveWindow() {
        activeWindowUntilMs = SystemClock.elapsedRealtime() + ACTIVE_SMOOTH_WINDOW_MS
    }

    private fun ensureVisibilityHooks(context: Context) {
        if (!hooksRegistered.compareAndSet(false, true)) return
        val appCtx = context.applicationContext

        // 1. Track whether Melovish itself is in foreground (pause background widget ticks while in-app)
        try {
            (appCtx as? Application)?.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    val count = startedActivities.incrementAndGet()
                    isAppInForeground = count > 0
                    // Pause periodic ticker while user is inside Melovish (widgets are occluded!)
                    stopLiveProgressTicker()
                }
                override fun onActivityStopped(activity: Activity) {
                    val count = startedActivities.decrementAndGet().coerceAtLeast(0)
                    isAppInForeground = count > 0
                    if (!isAppInForeground) {
                        // User just left Melovish -> likely landed on Home Screen! Refresh immediately & run smooth ticks.
                        markWidgetActiveWindow()
                        val mgr = MusicManager.activeInstance
                        if (mgr != null && mgr.isPlaying && mgr.currentSong != null) {
                            syncLivePositionAndStartTicker(appCtx, mgr)
                        }
                    }
                }
                override fun onActivityCreated(a: Activity, s: Bundle?) {}
                override fun onActivityResumed(a: Activity) {}
                override fun onActivityPaused(a: Activity) {}
                override fun onActivitySaveInstanceState(a: Activity, out: Bundle) {}
                override fun onActivityDestroyed(a: Activity) {}
            })
        } catch (_: Throwable) {}

        // 2. Hard-stop ticker on SCREEN_OFF (0 wakeups!) & wake instantly on UNLOCK / SCREEN_ON
        try {
            val screenReceiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    when (intent?.action) {
                        Intent.ACTION_SCREEN_OFF -> {
                            stopLiveProgressTicker()
                        }
                        Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                            val km = try { appCtx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager } catch (_: Throwable) { null }
                            val locked = try { km?.isKeyguardLocked ?: false } catch (_: Throwable) { false }
                            if (!locked && !isAppInForeground) {
                                markWidgetActiveWindow()
                                val mgr = MusicManager.activeInstance
                                if (mgr != null && mgr.isPlaying && mgr.currentSong != null) {
                                    syncLivePositionAndStartTicker(appCtx, mgr)
                                }
                            }
                        }
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(appCtx, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (_: Throwable) {}
    }

    private fun isHomeScreenPotentiallyVisible(appCtx: Context): Boolean {
        if (isAppInForeground) return false
        val pm = try { appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager } catch (_: Throwable) { null }
        val screenOn = try { pm?.isInteractive ?: true } catch (_: Throwable) { true }
        if (!screenOn) return false
        val km = try { appCtx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager } catch (_: Throwable) { null }
        val locked = try { km?.isKeyguardLocked ?: false } catch (_: Throwable) { false }
        return !locked
    }

    private fun syncLivePositionAndStartTicker(appCtx: Context, mgr: MusicManager) {
        if (!isWidgetStorageUnlocked(appCtx)) return
        widgetScope.launch {
            try {
                if (!MelovishWidgetPresetStore.hasAnyPlacedWidgets(appCtx)) return@launch
                val (posMs, durMs) = withContext(Dispatchers.Main.immediate) {
                    val livePos = try { mgr.player.currentPosition.coerceAtLeast(0L) } catch (_: Throwable) { mgr.currentPosition }
                    val liveDur = (mgr.currentSong?.duration ?: mgr.duration).coerceAtLeast(1L)
                    livePos to liveDur
                }
                val frac = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                prefs(appCtx)?.edit()
                    ?.putBoolean("snap_playing", mgr.isPlaying)
                    ?.putLong("snap_pos_ms", posMs)
                    ?.putLong("snap_dur_ms", durMs)
                    ?.putFloat("snap_progress", frac)
                    ?.apply()
                runSerializedWidgetUpdate(appCtx)
                if (mgr.isPlaying && isHomeScreenPotentiallyVisible(appCtx)) {
                    ensureLiveProgressTickerRunning(appCtx)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {}
        }
    }

    fun refreshWidgetSourceTracksAsync(context: Context, appWidgetId: Int, cfg: WidgetInstanceConfig) {
        val appCtx = context.applicationContext
        val mgr = MusicManager.activeInstance ?: return
        widgetScope.launch {
            try {
                if (cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                    val tracks = MelovishWidgetPresetStore.resolveTracksForConfig(appCtx, mgr, cfg, limit = 4)
                    MelovishWidgetPresetStore.saveWidgetTracks(appCtx, appWidgetId, tracks)
                }
            } catch (_: Throwable) {}
        }
    }

    fun loadSnapshot(context: Context): MelovishWidgetSnapshot {
        val p = prefs(context) ?: return MelovishWidgetSnapshot()
        return try {
            MelovishWidgetSnapshot(
                songId = p.getLong("snap_song_id", -1L),
                title = p.getString("snap_title", "Melovish") ?: "Melovish",
                artist = p.getString("snap_artist", "Tap play to start listening") ?: "Tap play to start listening",
                sectionName = p.getString("snap_section", "NOW PLAYING") ?: "NOW PLAYING",
                isPlaying = p.getBoolean("snap_playing", false),
                isFavorite = p.getBoolean("snap_fav", false),
                isShuffleOn = p.getBoolean("snap_shuffle", false),
                repeatMode = p.getInt("snap_repeat", Player.REPEAT_MODE_ALL),
                positionMs = p.getLong("snap_pos_ms", 0L).coerceAtLeast(0L),
                durationMs = p.getLong("snap_dur_ms", 0L).coerceAtLeast(0L),
                progressFraction = p.getFloat("snap_progress", 0f).coerceIn(0f, 1f),
                isDarkMode = p.getBoolean("snap_dark", true),
                accentArgb = p.getInt("snap_accent", 0xFF7C3AED.toInt()),
                frostedOpacity = p.getFloat("snap_frost", 0.52f).coerceIn(0.08f, 1f),
                artPrimaryArgb = p.getInt("snap_art_primary", 0xFF1E293B.toInt()),
                artSecondaryArgb = p.getInt("snap_art_secondary", 0xFF334155.toInt()),
                artGlowArgb = p.getInt("snap_art_glow", 0xFF00B4D8.toInt()),
                outputDeviceLabel = p.getString("snap_output", "Phone") ?: "Phone",
                volumeFraction = p.getFloat("snap_vol", 0.65f).coerceIn(0f, 1f),
                upNextTracks = parseTrackEntries(p.getString("snap_up_next", null)),
                favoriteTracks = parseTrackEntries(p.getString("snap_favs", null))
            )
        } catch (_: Throwable) {
            MelovishWidgetSnapshot()
        }
    }

    fun loadArtBitmap(context: Context): Bitmap? {
        if (!isWidgetStorageUnlocked(context)) return null
        return try {
            val file = File(context.applicationContext.filesDir, ART_FILE_NAME)
            if (!file.exists()) {
                synchronized(artCacheLock) {
                    cachedDiskArtBitmap = null
                    cachedDiskArtStamp = -1L
                    cachedDiskArtLength = -1L
                }
                return null
            }
            val len = file.length()
            if (len <= 0L) return null
            val stamp = file.lastModified()
            synchronized(artCacheLock) {
                val existing = cachedDiskArtBitmap
                if (existing != null && !existing.isRecycled &&
                    cachedDiskArtStamp == stamp && cachedDiskArtLength == len
                ) {
                    return existing
                }
            }
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
                ?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
            synchronized(artCacheLock) {
                cachedDiskArtBitmap = decoded
                cachedDiskArtStamp = stamp
                cachedDiskArtLength = len
            }
            decoded
        } catch (_: Throwable) {
            null
        }
    }

    fun onDeviceBootRestore(context: Context, onComplete: () -> Unit) {
        val appCtx = context.applicationContext
        if (!isWidgetStorageUnlocked(appCtx)) {
            onComplete()
            return
        }
        widgetScope.launch {
            try {
                prefs(appCtx)?.edit()?.putBoolean("snap_playing", false)?.apply()
                runSerializedWidgetUpdate(appCtx)
            } catch (_: Throwable) {
            } finally {
                onComplete()
            }
        }
    }

    fun syncFromManager(context: Context, manager: MusicManager) {
        val appCtx = context.applicationContext
        if (!isWidgetStorageUnlocked(appCtx)) return
        ensureVisibilityHooks(appCtx)
        try {
            val song = manager.currentSong
            val isPlaying = manager.isPlaying
            val isFav = song != null && manager.isSongFavorite(song.id)
            val isShuffle = manager.isShuffleOn
            val repeatMode = manager.repeatModeState
            val posMs = manager.currentPosition.coerceAtLeast(0L)
            val durMs = (song?.duration ?: manager.duration).coerceAtLeast(0L)
            val progress = if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f
            val isDark = manager.isDarkMode
            val accentArgb = manager.accentColor.toArgb()
            val frostedOpacity = manager.frostedGlassOpacity
            val sectionName = manager.currentSectionName.ifBlank { "NOW PLAYING" }.uppercase()
            val outputLabel = manager.effectiveAudioOutput.ifBlank { "Phone" }
            val volFrac = try {
                val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (am != null) {
                    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f)
                    (am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max).coerceIn(0f, 1f)
                } else manager.currentVolume
            } catch (_: Throwable) { manager.currentVolume }

            val queueSnap = try { manager.playbackQueue.toList() } catch (_: Throwable) { emptyList() }
            val curIdx = if (song != null) queueSnap.indexOfFirst { it.id == song.id } else -1
            val upNextList = if (curIdx != -1 && curIdx + 1 < queueSnap.size) {
                queueSnap.subList(curIdx + 1, (curIdx + 5).coerceAtMost(queueSnap.size))
                    .map { WidgetTrackEntry(it.id, it.title, it.artist.ifBlank { "Unknown" }) }
            } else {
                queueSnap.take(4).map { WidgetTrackEntry(it.id, it.title, it.artist.ifBlank { "Unknown" }) }
            }

            val allSnap = try { manager.allSongs.toList() } catch (_: Throwable) { emptyList() }
            val favList = allSnap
                .asSequence()
                .filter { manager.isSongFavorite(it.id) }
                .take(4)
                .map { WidgetTrackEntry(it.id, it.title, it.artist.ifBlank { "Unknown" }) }
                .toList()

            val cachedArt = song?.let { manager.getCachedAlbumArt(it.id) }

            prefs(appCtx)?.edit()?.apply {
                putBoolean("snap_playing", isPlaying)
                putBoolean("snap_shuffle", isShuffle)
                putInt("snap_repeat", repeatMode)
                putBoolean("snap_dark", isDark)
                putInt("snap_accent", accentArgb)
                putFloat("snap_frost", frostedOpacity)
                putString("snap_output", outputLabel)
                putFloat("snap_vol", volFrac)
                if (song != null) {
                    putLong("snap_song_id", song.id)
                    putString("snap_title", song.title)
                    putString("snap_artist", song.artist.ifBlank { "Unknown Artist" })
                    putString("snap_section", sectionName)
                    putBoolean("snap_fav", isFav)
                    putLong("snap_pos_ms", posMs)
                    putLong("snap_dur_ms", durMs)
                    putFloat("snap_progress", progress)
                }
                apply()
            }

            // Only run live ticker when playing AND Home Screen can actually be visible (zero wasted CPU!)
            if (isPlaying && song != null && isHomeScreenPotentiallyVisible(appCtx)) {
                ensureLiveProgressTickerRunning(appCtx)
            } else {
                stopLiveProgressTicker()
            }

            // Heavy work (HD art write + per-widget source tracks + Glance IPC) runs strictly off Main thread!
            widgetScope.launch {
                try {
                    if (!MelovishWidgetPresetStore.hasAnyPlacedWidgets(appCtx)) return@launch

                    MelovishWidgetPresetStore.syncAllPlacedWidgetSourceTracks(appCtx, manager)

                    var pArgb = lastPrimaryArgb
                    var sArgb = lastSecondaryArgb
                    var gArgb = lastGlowArgb

                    if (song != null && song.id != lastArtSongId) {
                        val artBmp = cachedArt ?: try { manager.loadAlbumArtAsync(song) } catch (_: Throwable) { null }
                        val artFile = File(appCtx.filesDir, ART_FILE_NAME)
                        if (artBmp != null && !artBmp.isRecycled && artBmp.width > 0 && artBmp.height > 0) {
                            val palette = extractAuraTriplet(artBmp, accentArgb)
                            pArgb = palette.first
                            sArgb = palette.second
                            gArgb = palette.third
                            lastPrimaryArgb = pArgb
                            lastSecondaryArgb = sArgb
                            lastGlowArgb = gArgb
                            writeCompactWidgetArt(artBmp, artFile)
                        } else {
                            pArgb = 0xFF1E293B.toInt()
                            sArgb = 0xFF334155.toInt()
                            gArgb = accentArgb
                            lastPrimaryArgb = pArgb
                            lastSecondaryArgb = sArgb
                            lastGlowArgb = gArgb
                            try { if (artFile.exists()) artFile.delete() } catch (_: Throwable) {}
                            invalidateDiskArtCache()
                        }
                        lastArtSongId = song.id
                    }

                    prefs(appCtx)?.edit()
                        ?.putInt("snap_art_primary", pArgb)
                        ?.putInt("snap_art_secondary", sArgb)
                        ?.putInt("snap_art_glow", gArgb)
                        ?.putString("snap_up_next", serializeTrackEntries(upNextList))
                        ?.putString("snap_favs", serializeTrackEntries(favList))
                        ?.apply()

                    runSerializedWidgetUpdate(appCtx)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
    }

    private fun invalidateDiskArtCache() {
        synchronized(artCacheLock) {
            cachedDiskArtBitmap = null
            cachedDiskArtStamp = -1L
            cachedDiskArtLength = -1L
        }
        MelovishWidgetRenderer.clearArtCaches()
    }

    private fun ensureLiveProgressTickerRunning(appCtx: Context) {
        synchronized(tickerLock) {
            if (liveTickerJob?.isActive == true) return
            liveTickerJob = widgetScope.launch {
                val pm = try { appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager } catch (_: Throwable) { null }
                while (isActive) {
                    val now = SystemClock.elapsedRealtime()
                    val isPowerSave = try { pm?.isPowerSaveMode ?: false } catch (_: Throwable) { false }
                    val isActivelyViewing = now <= activeWindowUntilMs
                    val intervalMs = when {
                        isPowerSave -> 10_000L
                        isActivelyViewing -> 1000L // Full 1s smooth live ticker when actively visible!
                        else -> 5000L              // Ultra-low-power 5s cruise when likely in another app
                    }
                    delay(intervalMs)

                    try {
                        if (!isWidgetStorageUnlocked(appCtx)) break
                        if (!isHomeScreenPotentiallyVisible(appCtx)) {
                            // Screen off, locked, or Melovish in foreground -> hard-stop coroutine (0% battery!)
                            break
                        }
                        val mgr = MusicManager.activeInstance
                        if (mgr == null || !mgr.isPlaying || mgr.currentSong == null) {
                            break
                        }
                        val placed = MelovishWidgetPresetStore.getAllPlacedWidgets(appCtx)
                        if (placed.isEmpty()) break

                        val anyNeedsProgress = placed.any { it.config.showProgressBar || it.config.showTimestamps }
                        if (!anyNeedsProgress) break

                        val (posMs, durMs) = withContext(Dispatchers.Main.immediate) {
                            val livePos = try { mgr.player.currentPosition.coerceAtLeast(0L) } catch (_: Throwable) { mgr.currentPosition }
                            val liveDur = (mgr.currentSong?.duration ?: mgr.duration).coerceAtLeast(1L)
                            livePos to liveDur
                        }
                        val frac = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                        val secBucket = posMs / 1000L
                        val progBucket = (frac * 150f).roundToInt()
                        val anyShowsTimestamps = placed.any { it.config.showTimestamps && it.config.showProgressBar }

                        // Skip redundant Binder pushes if nothing visible actually moved
                        if (!anyShowsTimestamps && progBucket == lastTickProgressBucket) continue
                        if (anyShowsTimestamps && secBucket == lastTickSecondBucket) continue

                        lastTickSecondBucket = secBucket
                        lastTickProgressBucket = progBucket

                        prefs(appCtx)?.edit()
                            ?.putBoolean("snap_playing", true)
                            ?.putLong("snap_pos_ms", posMs)
                            ?.putLong("snap_dur_ms", durMs)
                            ?.putFloat("snap_progress", frac)
                            ?.apply()

                        runSerializedWidgetUpdate(appCtx)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {}
                }
            }
        }
    }

    private fun stopLiveProgressTicker() {
        synchronized(tickerLock) {
            liveTickerJob?.cancel()
            liveTickerJob = null
        }
    }

    fun requestAllWidgetsRefresh(context: Context) {
        val appCtx = context.applicationContext
        if (!isWidgetStorageUnlocked(appCtx)) return
        ensureVisibilityHooks(appCtx)
        widgetScope.launch {
            runSerializedWidgetUpdate(appCtx)
        }
    }

    private suspend fun pushStateAndUpdateSingle(
        context: Context,
        widget: GlanceAppWidget,
        glanceId: GlanceId,
        snap: MelovishWidgetSnapshot,
        rev: Long
    ) {
        try {
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[WidgetGlanceStateKeys.REV] = rev
                    this[WidgetGlanceStateKeys.SONG_ID] = snap.songId
                    this[WidgetGlanceStateKeys.IS_PLAYING] = snap.isPlaying
                    this[WidgetGlanceStateKeys.IS_FAV] = snap.isFavorite
                    this[WidgetGlanceStateKeys.IS_SHUFFLE] = snap.isShuffleOn
                    this[WidgetGlanceStateKeys.REPEAT_MODE] = snap.repeatMode
                    this[WidgetGlanceStateKeys.POSITION_MS] = snap.positionMs
                    this[WidgetGlanceStateKeys.DURATION_MS] = snap.durationMs
                    this[WidgetGlanceStateKeys.PROGRESS] = snap.progressFraction
                }
            }
            widget.update(context, glanceId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {}
    }

    internal suspend fun runSerializedWidgetUpdate(
        context: Context,
        priorityGlanceId: GlanceId? = null
    ) {
        if (!isWidgetStorageUnlocked(context)) return

        if (priorityGlanceId != null) {
            try {
                val snap = loadSnapshot(context)
                val rev = stateRevCounter.incrementAndGet()
                val gm = GlanceAppWidgetManager(context)
                val pairs = listOf(
                    MelovishWidget4x1::class.java to MelovishWidget4x1(),
                    MelovishWidget4x2::class.java to MelovishWidget4x2(),
                    MelovishWidget4x4::class.java to MelovishWidget4x4(),
                    MelovishWidgetCustom::class.java to MelovishWidgetCustom()
                )
                for ((cls, widget) in pairs) {
                    val ids = runCatching { gm.getGlanceIds(cls) }.getOrDefault(emptyList())
                    if (priorityGlanceId in ids) {
                        pushStateAndUpdateSingle(context, widget, priorityGlanceId, snap, rev)
                        break
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {}
        }

        refreshPending.set(true)
        if (!refreshMutex.tryLock()) return
        try {
            val gm = GlanceAppWidgetManager(context)
            while (refreshPending.getAndSet(false)) {
                if (!MelovishWidgetPresetStore.hasAnyPlacedWidgets(context)) break
                val snap = loadSnapshot(context)
                val rev = stateRevCounter.incrementAndGet()
                val pairs = listOf(
                    MelovishWidget4x1::class.java to MelovishWidget4x1(),
                    MelovishWidget4x2::class.java to MelovishWidget4x2(),
                    MelovishWidget4x4::class.java to MelovishWidget4x4(),
                    MelovishWidgetCustom::class.java to MelovishWidgetCustom()
                )
                for ((cls, widget) in pairs) {
                    val ids = runCatching { gm.getGlanceIds(cls) }.getOrDefault(emptyList())
                    for (gid in ids) {
                        pushStateAndUpdateSingle(context, widget, gid, snap, rev)
                    }
                }
            }
        } finally {
            refreshMutex.unlock()
        }
    }

    /**
     * Stores crisp 640×640 HD cover art on disk (~45 KB) so Hero Poster (4×6) never looks blurry.
     */
    private fun writeCompactWidgetArt(source: Bitmap, outFile: File) {
        var scaled: Bitmap? = null
        try {
            if (source.isRecycled || source.width <= 0 || source.height <= 0) return
            val maxDim = 640
            scaled = if (source.width > maxDim || source.height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height)
                val tw = (source.width * ratio).roundToInt().coerceAtLeast(1)
                val th = (source.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(source, tw, th, true)
            } else {
                source
            }
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            invalidateDiskArtCache()
        } catch (_: Throwable) {
        } finally {
            if (scaled != null && scaled !== source && !scaled.isRecycled) {
                try { scaled.recycle() } catch (_: Throwable) {}
            }
        }
    }

    private fun extractAuraTriplet(bmp: Bitmap, fallbackAccent: Int): Triple<Int, Int, Int> {
        var tiny: Bitmap? = null
        return try {
            if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) {
                return Triple(0xFF1E293B.toInt(), 0xFF334155.toInt(), fallbackAccent)
            }
            tiny = Bitmap.createScaledBitmap(bmp, 12, 12, false)
            var r = 0L; var g = 0L; var b = 0L; var c = 0
            var bestSat = -1f
            var vibrant = fallbackAccent
            val hsv = FloatArray(3)
            for (x in 0 until tiny.width) {
                for (y in 0 until tiny.height) {
                    val px = tiny.getPixel(x, y)
                    r += AndroidColor.red(px)
                    g += AndroidColor.green(px)
                    b += AndroidColor.blue(px)
                    c++
                    AndroidColor.colorToHSV(px, hsv)
                    if (hsv[1] > bestSat && hsv[2] > 0.25f && hsv[2] < 0.96f) {
                        bestSat = hsv[1]
                        vibrant = px
                    }
                }
            }
            val safeC = c.coerceAtLeast(1)
            val avg = AndroidColor.rgb((r / safeC).toInt(), (g / safeC).toInt(), (b / safeC).toInt())
            val pHsv = FloatArray(3)
            AndroidColor.colorToHSV(if (bestSat > 0.26f) vibrant else avg, pHsv)
            val hue = pHsv[0]
            val sat = pHsv[1].coerceIn(0.32f, 0.88f)
            val primary = AndroidColor.HSVToColor(floatArrayOf(hue, sat, 0.72f))
            val secondary = AndroidColor.HSVToColor(floatArrayOf((hue + 42f) % 360f, (sat * 0.85f).coerceIn(0.25f, 0.85f), 0.64f))
            val glow = AndroidColor.HSVToColor(floatArrayOf(hue, sat.coerceIn(0.45f, 0.95f), 0.95f))
            Triple(primary, secondary, glow)
        } catch (_: Throwable) {
            Triple(0xFF1E293B.toInt(), 0xFF334155.toInt(), fallbackAccent)
        } finally {
            if (tiny != null && tiny !== bmp && !tiny.isRecycled) {
                try { tiny.recycle() } catch (_: Throwable) {}
            }
        }
    }

    private fun serializeTrackEntries(entries: List<WidgetTrackEntry>): String {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(JSONObject().apply { put("id", e.id); put("t", e.title); put("a", e.artist) })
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
                list.add(WidgetTrackEntry(o.optLong("id", -1L), o.optString("t", ""), o.optString("a", "")))
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }
}

// =========================================================================
// 📌 DIRECT-BOOT-SAFE REBOOT & DIRECT IN-APP PINNING RECEIVERS
// =========================================================================

@UnstableApi
class MelovishWidgetBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val appCtx = context?.applicationContext ?: return
        val act = intent?.action ?: return
        if (act == Intent.ACTION_BOOT_COMPLETED ||
            act == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            act == Intent.ACTION_MY_PACKAGE_REPLACED ||
            act == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            if (!isWidgetStorageUnlocked(appCtx)) return
            val pending = try { goAsync() } catch (_: Throwable) { null }
            try {
                MelovishWidgetStore.onDeviceBootRestore(appCtx) {
                    try { pending?.finish() } catch (_: Throwable) {}
                }
            } catch (_: Throwable) {
                try { pending?.finish() } catch (_: Throwable) {}
            }
        }
    }
}

@UnstableApi
class MelovishWidgetPinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val appCtx = context?.applicationContext ?: return
        if (!isWidgetStorageUnlocked(appCtx)) return
        try {
            val wid = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                ?: AppWidgetManager.INVALID_APPWIDGET_ID
            if (wid != AppWidgetManager.INVALID_APPWIDGET_ID) {
                MelovishWidgetPresetStore.bindPendingPinToId(appCtx, wid)
            } else {
                MelovishWidgetStore.requestAllWidgetsRefresh(appCtx)
            }
        } catch (_: Throwable) {}
    }
}

// =========================================================================
// 📌 INSTANT REACTIVE GLANCE ACTION CALLBACKS
// =========================================================================

@UnstableApi
class MelovishWidgetActionCallback : ActionCallback {
    companion object {
        val KEY_ACTION = ActionParameters.Key<String>("melovish_widget_action")
        val KEY_SONG_ID = ActionParameters.Key<Long>("melovish_widget_song_id")
        val KEY_WIDGET_ID = ActionParameters.Key<Int>("melovish_widget_id_track")

        const val ACT_PLAY_PAUSE = "play_pause"
        const val ACT_NEXT = "next"
        const val ACT_PREV = "prev"
        const val ACT_FAVORITE = "favorite"
        const val ACT_SHUFFLE = "shuffle"
        const val ACT_REPEAT = "repeat"
        const val ACT_PLAY_TRACK = "play_track"
        const val ACT_VOL_UP = "vol_up"
        const val ACT_VOL_DOWN = "vol_down"
    }

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        try {
            // User just tapped the widget -> immediately wake 1s ultra-responsive live window!
            MelovishWidgetStore.markWidgetActiveWindow()

            val action = parameters[KEY_ACTION] ?: return
            val manager = MusicManager.activeInstance
            if (manager != null) {
                withContext(Dispatchers.Main.immediate) {
                    when (action) {
                        ACT_PLAY_PAUSE -> {
                            if (manager.currentSong != null) manager.togglePlayPause()
                            else manager.resumeLastPlayed()
                        }
                        ACT_NEXT -> {
                            if (manager.currentSong == null) manager.resumeLastPlayed()
                            manager.playNext()
                        }
                        ACT_PREV -> {
                            if (manager.currentSong == null) manager.resumeLastPlayed()
                            manager.playPrevious()
                        }
                        ACT_FAVORITE -> manager.currentSong?.let { manager.toggleFavorite(it) }
                        ACT_SHUFFLE -> manager.toggleShuffle()
                        ACT_REPEAT -> manager.toggleRepeat()
                        ACT_VOL_UP, ACT_VOL_DOWN -> {
                            try {
                                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                am?.adjustStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    if (action == ACT_VOL_UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                                    0
                                )
                            } catch (_: Throwable) {}
                        }
                        ACT_PLAY_TRACK -> {
                            val targetId = parameters[KEY_SONG_ID] ?: -1L
                            val wid = parameters[KEY_WIDGET_ID] ?: AppWidgetManager.INVALID_APPWIDGET_ID
                            val cfg = if (wid != AppWidgetManager.INVALID_APPWIDGET_ID) {
                                MelovishWidgetPresetStore.loadWidgetConfig(
                                    context, wid, MelovishWidgetPresetStore.resolveSlotKindForId(context, wid)
                                )
                            } else null

                            val (srcSection, srcSongs) = if (cfg != null && cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                                MelovishWidgetPresetStore.resolveSourceQueueSongs(context, manager, cfg)
                            } else {
                                manager.currentSectionName to manager.playbackQueue.toList()
                            }

                            val target = srcSongs.find { it.id == targetId }
                                ?: manager.playbackQueue.toList().find { it.id == targetId }
                                ?: manager.allSongs.toList().find { it.id == targetId }

                            if (target != null) {
                                val queue = if (srcSongs.any { it.id == targetId }) {
                                    srcSongs
                                } else {
                                    val qSnap = manager.playbackQueue.toList()
                                    if (qSnap.any { it.id == targetId }) qSnap else listOf(target)
                                }
                                manager.playSong(target, queue, srcSection.ifBlank { manager.currentSectionName })
                            }
                        }
                    }
                }
                MelovishWidgetStore.syncFromManager(context, manager)
                MelovishWidgetStore.runSerializedWidgetUpdate(context.applicationContext, priorityGlanceId = glanceId)
            } else {
                val serviceAction = when (action) {
                    ACT_PLAY_PAUSE -> MediaPlaybackService.ACTION_TOGGLE_PLAY_PAUSE
                    ACT_NEXT -> MediaPlaybackService.ACTION_NEXT
                    ACT_PREV -> MediaPlaybackService.ACTION_PREV
                    ACT_FAVORITE -> MediaPlaybackService.ACTION_TOGGLE_FAVORITE
                    ACT_SHUFFLE -> MediaPlaybackService.ACTION_TOGGLE_SHUFFLE
                    ACT_REPEAT -> MediaPlaybackService.ACTION_TOGGLE_REPEAT
                    ACT_PLAY_TRACK -> MediaPlaybackService.ACTION_PLAY_TRACK
                    ACT_VOL_UP -> MediaPlaybackService.ACTION_VOLUME_UP
                    ACT_VOL_DOWN -> MediaPlaybackService.ACTION_VOLUME_DOWN
                    else -> null
                }
                if (serviceAction != null) {
                    try {
                        val svc = Intent(context.applicationContext, MediaPlaybackService::class.java).apply {
                            this.action = serviceAction
                            parameters[KEY_SONG_ID]?.let { putExtra(MediaPlaybackService.EXTRA_SONG_ID, it) }
                        }
                        ContextCompat.startForegroundService(context.applicationContext, svc)
                    } catch (_: Throwable) {
                        launchMainApp(context)
                    }
                } else {
                    launchMainApp(context)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {}
    }

    private fun launchMainApp(context: Context) {
        try {
            val intent = Intent(context.applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            context.applicationContext.startActivity(intent)
        } catch (_: Throwable) {}
    }
}

@UnstableApi
class MelovishPresetActionCallback : ActionCallback {
    companion object {
        val KEY_MODE = ActionParameters.Key<String>("melovish_preset_mode")
        val KEY_WIDGET_ID = ActionParameters.Key<Int>("melovish_widget_id")

        const val MODE_PLAY_SOURCE = "play_widget_source"
        const val MODE_FORCE_SWITCH_SOURCE = "force_switch_source"
    }

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        try {
            MelovishWidgetStore.markWidgetActiveWindow()

            val mode = parameters[KEY_MODE] ?: MODE_PLAY_SOURCE
            val wid = parameters[KEY_WIDGET_ID] ?: runCatching {
                GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
            }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

            val slotKind = MelovishWidgetPresetStore.resolveSlotKindForId(context, wid)
            val cfg = MelovishWidgetPresetStore.loadWidgetConfig(context, wid, slotKind)
            val manager = MusicManager.activeInstance

            if (manager != null) {
                withContext(Dispatchers.Main.immediate) {
                    MelovishWidgetPresetStore.playWidgetSourceNow(
                        context = context,
                        manager = manager,
                        cfg = cfg,
                        forceRestartSource = (mode == MODE_FORCE_SWITCH_SOURCE)
                    )
                }
                MelovishWidgetStore.syncFromManager(context, manager)
                MelovishWidgetStore.runSerializedWidgetUpdate(context.applicationContext, priorityGlanceId = glanceId)
            } else {
                if (cfg.sourceType == WidgetSourceType.ACTIVE_QUEUE && mode == MODE_FORCE_SWITCH_SOURCE) {
                    try {
                        val launch = Intent(context.applicationContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        context.applicationContext.startActivity(launch)
                    } catch (_: Throwable) {}
                    return
                }
                if (cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE && wid != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    MelovishWidgetPresetStore.savePendingColdSource(context, wid)
                }
                try {
                    val svc = Intent(context.applicationContext, MediaPlaybackService::class.java).apply {
                        action = MediaPlaybackService.ACTION_TOGGLE_PLAY_PAUSE
                    }
                    ContextCompat.startForegroundService(context.applicationContext, svc)
                } catch (_: Throwable) {
                    try {
                        val launch = Intent(context.applicationContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        context.applicationContext.startActivity(launch)
                    } catch (_: Throwable) {}
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {}
    }
}
// --- END OF PART 1 (Append Part 2 directly below this line) ---
// =========================================================================
// 📌 CRASH-PROOF HOME-SCREEN LONG-PRESS EDIT ACTIVITY (SINGLE FILE)
// =========================================================================

@UnstableApi
class MelovishWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        appWidgetId = try {
            intent?.extras?.getInt(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        } catch (_: Throwable) {
            AppWidgetManager.INVALID_APPWIDGET_ID
        }

        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, resultIntent)

        if (!isWidgetStorageUnlocked(this)) {
            finish()
            return
        }

        try {
            enableEdgeToEdge()
        } catch (_: Throwable) {}

        val manager = try {
            MusicManager.activeInstance ?: MusicManager(applicationContext)
        } catch (_: Throwable) {
            finish()
            return
        }

        setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(manager.getCurrentBackgroundColor())
                    .statusBarsPadding()
            ) {
                WidgetStudioCustomizerScreen(
                    manager = manager,
                    initialAppWidgetId = appWidgetId.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID },
                    onBack = {
                        MelovishWidgetStore.syncFromManager(applicationContext, manager)
                        setResult(RESULT_OK, resultIntent)
                        finish()
                    }
                )
            }
        }
    }
}

// =========================================================================
// 📌 TRUE PORTRAIT / LANDSCAPE BOUNDS & NATIVE DPI BUDGET RESOLVER
// =========================================================================

private fun resolveTrueWidgetSize(
    context: Context,
    appWidgetId: Int,
    slotKind: WidgetSlotKind,
    localSize: androidx.compose.ui.unit.DpSize
): Pair<Dp, Dp> {
    val fallbackW = 320f
    val fallbackH = when (slotKind) {
        WidgetSlotKind.BAR_4X1 -> 68f
        WidgetSlotKind.POSTER_4X6 -> 410f
        else -> 158f
    }

    val localW = if (localSize.width > 40.dp) localSize.width.value else 0f
    val localH = if (localSize.height > 30.dp) localSize.height.value else 0f

    var optW = 0f
    var optH = 0f
    if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
        try {
            val awm = AppWidgetManager.getInstance(context.applicationContext)
            val opts = awm?.getAppWidgetOptions(appWidgetId)
            if (opts != null) {
                val isLandscape = context.resources.configuration.orientation ==
                    android.content.res.Configuration.ORIENTATION_LANDSCAPE
                val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
                val maxW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0).toFloat()
                val minH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).toFloat()
                val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).toFloat()
                if (isLandscape) {
                    optW = if (maxW > 40f) maxW else minW
                    optH = if (minH > 30f) minH else maxH
                } else {
                    optW = if (minW > 40f) minW else maxW
                    optH = if (maxH > 30f) maxH else minH
                }
            }
        } catch (_: Throwable) {}
    }

    val resolvedW = when {
        optW > 40f -> optW
        localW > 40f -> localW
        else -> fallbackW
    }
    val resolvedH = when {
        optH > 30f -> optH
        localH > 30f -> localH
        else -> fallbackH
    }
    return resolvedW.dp to resolvedH.dp
}

private fun resolveSafeRemoteViewsPixelBudget(context: Context): Pair<Float, Float> {
    return try {
        val dm = context.resources.displayMetrics
        val density = dm.density.coerceIn(2.0f, 3.25f)
        // Android's RemoteViews bitmap memory limit is 6 * screenW * screenH bytes (= 1.5 * screenW * screenH ARGB_8888 pixels).
        // Keeping each widget well below 0.90x screen pixels guarantees crystal-clear native DPI with zero Binder OOM.
        val screenPixels = dm.widthPixels.toFloat().coerceAtLeast(720f) * dm.heightPixels.toFloat().coerceAtLeast(1280f)
        val safeBudgetPx = (screenPixels * 0.40f).coerceIn(360_000f, 900_000f)
        density to safeBudgetPx
    } catch (_: Throwable) {
        2.75f to 760_000f
    }
}

// =========================================================================
// 📌 UNIFIED GLANCE WIDGET ROOT (NATIVE-DPI CRYSTAL RENDER + EXACT TAPS)
// =========================================================================

@UnstableApi
@Composable
private fun MelovishGlanceWidgetRoot(
    context: Context,
    appWidgetId: Int,
    slotKind: WidgetSlotKind,
    cfg: WidgetInstanceConfig,
    snap: MelovishWidgetSnapshot,
    art: Bitmap?
) {
    val safeArt = art?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
    val (trueW, trueH) = resolveTrueWidgetSize(context, appWidgetId, slotKind, LocalSize.current)
    val (screenDensity, safeBudgetPx) = resolveSafeRemoteViewsPixelBudget(context)

    val padHVal = if (cfg.widthPercent >= 100) 0f else ((trueW.value * (1f - cfg.widthPercent / 100f)) / 2f).coerceAtLeast(0f)
    val padVVal = if (cfg.heightPercent >= 100) 0f else ((trueH.value * (1f - cfg.heightPercent / 100f)) / 2f).coerceAtLeast(0f)
    val cardW = (trueW.value - padHVal * 2f).coerceAtLeast(136f)
    val cardH = (trueH.value - padVVal * 2f).coerceAtLeast(36f)

    val spec = resolveUnifiedCardSpec(cardW, cardH, cfg, snap)
    val cardBitmap = MelovishWidgetRenderer.renderUnifiedCard(
        cardWDp = cardW,
        cardHDp = cardH,
        cfg = cfg,
        snap = snap,
        artBitmap = safeArt,
        displayDensity = screenDensity,
        maxBudgetPx = safeBudgetPx,
        isStudioPreview = false
    )

    val openAppAction = actionStartActivity<MainActivity>()
    val playAction = actionRunCallback<MelovishPresetActionCallback>(
        actionParametersOf(
            MelovishPresetActionCallback.KEY_MODE to MelovishPresetActionCallback.MODE_PLAY_SOURCE,
            MelovishPresetActionCallback.KEY_WIDGET_ID to appWidgetId
        )
    )
    val switchSourceAction = actionRunCallback<MelovishPresetActionCallback>(
        actionParametersOf(
            MelovishPresetActionCallback.KEY_MODE to MelovishPresetActionCallback.MODE_FORCE_SWITCH_SOURCE,
            MelovishPresetActionCallback.KEY_WIDGET_ID to appWidgetId
        )
    )
    val prevAction = actionRunCallback<MelovishWidgetActionCallback>(
        actionParametersOf(MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_PREV)
    )
    val nextAction = actionRunCallback<MelovishWidgetActionCallback>(
        actionParametersOf(MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_NEXT)
    )
    val favAction = actionRunCallback<MelovishWidgetActionCallback>(
        actionParametersOf(MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_FAVORITE)
    )
    val shuffleAction = actionRunCallback<MelovishWidgetActionCallback>(
        actionParametersOf(MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_SHUFFLE)
    )
    val repeatAction = actionRunCallback<MelovishWidgetActionCallback>(
        actionParametersOf(MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_REPEAT)
    )
    val volDownAction = actionRunCallback<MelovishWidgetActionCallback>(
        actionParametersOf(MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_VOL_DOWN)
    )
    val volUpAction = actionRunCallback<MelovishWidgetActionCallback>(
        actionParametersOf(MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_VOL_UP)
    )

    val cornerDp = cfg.cornerRadiusDp.coerceIn(6, 36).dp
    val btnRippleCorner = 18.dp

    GlanceBox(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(horizontal = padHVal.dp, vertical = padVVal.dp),
        contentAlignment = GlanceAlignment.Center
    ) {
        GlanceBox(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(cornerDp),
            contentAlignment = GlanceAlignment.Center
        ) {
            // Layer 1: Native-DPI Unified Shared Canvas Card (1:1 Match with Studio Preview)
            GlanceImage(
                provider = ImageProvider(cardBitmap),
                contentDescription = snap.title,
                modifier = GlanceModifier.fillMaxSize().cornerRadius(cornerDp),
                contentScale = GlanceContentScale.FillBounds
            )

            // Layer 2: Single-Box Pure-Fractional Tap Grid (1 Centered Ripple per Button)
            when (spec.effectiveLayout) {
                // -----------------------------------------------------------------
                // 1. LIQUID PILL OVERLAY (4 Info Slots + 1 Single Box per Button)
                // -----------------------------------------------------------------
                WidgetLayoutTemplate.LIQUID_PILL -> {
                    GlanceRow(modifier = GlanceModifier.fillMaxSize()) {
                        repeat(4) {
                            GlanceBox(
                                modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(openAppAction)
                            ) {}
                        }
                        if (spec.showFavOnPill) {
                            GlanceBox(
                                modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(favAction)
                            ) {}
                        }
                        GlanceBox(
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(prevAction)
                        ) {}
                        GlanceBox(
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(playAction)
                        ) {}
                        GlanceBox(
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(nextAction)
                        ) {}
                    }
                }

                // -----------------------------------------------------------------
                // 2. HERO POSTER OVERLAY (50% Top Art + Equal Single-Row Bands)
                // -----------------------------------------------------------------
                WidgetLayoutTemplate.HERO_POSTER -> {
                    val isEdge = cfg.artFitMode == WidgetArtFitMode.EDGE_TO_EDGE
                    val showDeckSrc = cfg.showSourcePill && (!cfg.showArtwork || !isEdge)

                    GlanceColumn(modifier = GlanceModifier.fillMaxSize()) {
                        // Top 50%: Album Art + Dedicated Top-Left Source Pill Zone
                        if (cfg.showArtwork) {
                            GlanceColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                                GlanceRow(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                                    GlanceBox(
                                        modifier = GlanceModifier
                                            .defaultWeight()
                                            .fillMaxHeight()
                                            .cornerRadius(16.dp)
                                            .clickable(if (isEdge && cfg.showSourcePill) switchSourceAction else openAppAction)
                                    ) {}
                                    GlanceBox(
                                        modifier = GlanceModifier
                                            .defaultWeight()
                                            .fillMaxHeight()
                                            .clickable(openAppAction)
                                    ) {}
                                }
                                GlanceBox(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .defaultWeight()
                                        .clickable(openAppAction)
                                ) {}
                            }
                        }

                        // Bottom 50%: Equal Fractional Bands (1 Single Box per Button)
                        GlanceColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                            // Band 0: Left 80% (Dedicated Source Pill Strip + Title Open App) + Right 20% Single Heart Box
                            GlanceRow(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                                repeat(4) {
                                    if (showDeckSrc) {
                                        GlanceColumn(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                                            GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(switchSourceAction)) {}
                                            GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openAppAction)) {}
                                            GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openAppAction)) {}
                                        }
                                    } else {
                                        GlanceBox(
                                            modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(openAppAction)
                                        ) {}
                                    }
                                }
                                GlanceBox(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .fillMaxHeight()
                                        .cornerRadius(btnRippleCorner)
                                        .clickable(if (cfg.showFavorite) favAction else openAppAction)
                                ) {}
                            }

                            // Band 1: Full-Width Equal-Column Transport Controls (1 Box Each)
                            GlanceRow(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                                if (cfg.showShuffleRepeat) {
                                    GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(shuffleAction)) {}
                                }
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(prevAction)) {}
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(playAction)) {}
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(nextAction)) {}
                                if (cfg.showShuffleRepeat) {
                                    GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(repeatAction)) {}
                                }
                            }

                            // Optional Band 2: Volume Strip (Exact 20% − | 60% Bar | 20% +)
                            if (spec.showVolOnHero) {
                                GlanceRow(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                                    GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(volDownAction)) {}
                                    repeat(3) {
                                        GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(openAppAction)) {}
                                    }
                                    GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(volUpAction)) {}
                                }
                            }

                            // Optional Mini Queue Track Bands (Plays from THIS widget's bound source)
                            if (spec.showQueueOnHero && spec.queueCountOnHero > 0) {
                                snap.upNextTracks.take(spec.queueCountOnHero).forEach { tr ->
                                    GlanceBox(
                                        modifier = GlanceModifier
                                            .fillMaxWidth()
                                            .defaultWeight()
                                            .cornerRadius(12.dp)
                                            .clickable(
                                                actionRunCallback<MelovishWidgetActionCallback>(
                                                    actionParametersOf(
                                                        MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_PLAY_TRACK,
                                                        MelovishWidgetActionCallback.KEY_SONG_ID to tr.id,
                                                        MelovishWidgetActionCallback.KEY_WIDGET_ID to appWidgetId
                                                    )
                                                )
                                            )
                                    ) {}
                                }
                            }
                        }
                    }
                }

                // -----------------------------------------------------------------
                // 3. MINIMAL STACK OVERLAY (Dedicated Source Strip + Title Open App + 1 Box/Btn)
                // -----------------------------------------------------------------
                WidgetLayoutTemplate.MINIMAL_STACK -> {
                    GlanceColumn(modifier = GlanceModifier.fillMaxSize()) {
                        // Row 0 (0..33.3%): Top 1/3 Source Pill -> switchSource; Bottom 2/3 Title/Artist -> openApp
                        if (cfg.showSourcePill) {
                            GlanceColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                                GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(switchSourceAction)) {}
                                GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openAppAction)) {}
                                GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openAppAction)) {}
                            }
                        } else {
                            GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openAppAction)) {}
                        }

                        // Row 1 (33.3..66.7%): Progress Bar
                        GlanceBox(
                            modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openAppAction)
                        ) {}

                        // Row 2 (66.7..100%, centered at 83.3%): Single Centered Box per Button
                        GlanceRow(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                            if (cfg.showFavorite) {
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(favAction)) {}
                            }
                            GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(prevAction)) {}
                            GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(playAction)) {}
                            GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(nextAction)) {}
                            if (cfg.showShuffleRepeat) {
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(shuffleAction)) {}
                            }
                        }
                    }
                }

                // -----------------------------------------------------------------
                // 4. EDGE ART CARD OVERLAY (Dedicated Source Pill + Title Open App + 1 Box/Btn)
                // -----------------------------------------------------------------
                else -> {
                    val artSlots = spec.edgeArtSlots
                    val deckSlots = (spec.edgeTotalSlots - artSlots).coerceAtLeast(1)
                    val titleSlots = if (cfg.showFavorite) (deckSlots - 1).coerceAtLeast(0) else deckSlots

                    GlanceColumn(modifier = GlanceModifier.fillMaxSize()) {
                        // Row 0 (0..33.3% H): Art | Top strip Source Pill & Lower Title Open App | Single Centered Heart Box
                        GlanceRow(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                            repeat(artSlots) {
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(openAppAction)) {}
                            }
                            repeat(titleSlots) {
                                if (cfg.showSourcePill) {
                                    GlanceColumn(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                                        // Top ~11% of card = ▶ QUEUE / Source pill; below = Song Title & Artist -> opens Melovish!
                                        GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(switchSourceAction)) {}
                                        GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openAppAction)) {}
                                        GlanceBox(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openAppAction)) {}
                                    }
                                } else {
                                    GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(openAppAction)) {}
                                }
                            }
                            if (cfg.showFavorite) {
                                GlanceBox(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .fillMaxHeight()
                                        .cornerRadius(btnRippleCorner)
                                        .clickable(favAction)
                                ) {}
                            }
                        }

                        // Row 1 (33.3..66.7% H): Art & Progress Bar
                        GlanceBox(
                            modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openAppAction)
                        ) {}

                        // Row 2 (66.7..100% H, centered at 83.3% H): Single Centered Box per Button
                        GlanceRow(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                            repeat(artSlots) {
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(openAppAction)) {}
                            }
                            if (cfg.showShuffleRepeat) {
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(shuffleAction)) {}
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(prevAction)) {}
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(playAction)) {}
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(nextAction)) {}
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(repeatAction)) {}
                            } else {
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(prevAction)) {}
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(playAction)) {}
                                GlanceBox(modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(btnRippleCorner).clickable(nextAction)) {}
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 REACTIVE GLANCE PROVIDERS (PER-WIDGET SOURCE TRACKS + LIVE STATE)
// =========================================================================

@UnstableApi
private suspend fun providePerInstanceWidget(
    context: Context,
    id: GlanceId,
    slotKind: WidgetSlotKind,
    widget: GlanceAppWidget
) {
    val wid = runCatching {
        GlanceAppWidgetManager(context).getAppWidgetId(id)
    }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

    widget.provideContent {
        val glancePrefs = currentState<Preferences>()
        val rev = glancePrefs[WidgetGlanceStateKeys.REV] ?: 0L

        val unlocked = isWidgetStorageUnlocked(context)
        val baseSnap = if (unlocked) {
            runCatching { MelovishWidgetStore.loadSnapshot(context) }.getOrDefault(MelovishWidgetSnapshot())
        } else {
            MelovishWidgetSnapshot()
        }

        val cfg = if (unlocked) {
            runCatching { MelovishWidgetPresetStore.loadWidgetConfig(context, wid, slotKind) }
                .getOrDefault(MelovishWidgetPresetStore.defaultConfigForSlot(slotKind))
        } else {
            MelovishWidgetPresetStore.defaultConfigForSlot(slotKind)
        }

        val perWidgetTracks = if (unlocked && cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
            runCatching { MelovishWidgetPresetStore.loadWidgetTracks(context, wid) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val mergedSnap = if (rev > 0L) {
            baseSnap.copy(
                songId = glancePrefs[WidgetGlanceStateKeys.SONG_ID] ?: baseSnap.songId,
                isPlaying = glancePrefs[WidgetGlanceStateKeys.IS_PLAYING] ?: baseSnap.isPlaying,
                isFavorite = glancePrefs[WidgetGlanceStateKeys.IS_FAV] ?: baseSnap.isFavorite,
                isShuffleOn = glancePrefs[WidgetGlanceStateKeys.IS_SHUFFLE] ?: baseSnap.isShuffleOn,
                repeatMode = glancePrefs[WidgetGlanceStateKeys.REPEAT_MODE] ?: baseSnap.repeatMode,
                positionMs = glancePrefs[WidgetGlanceStateKeys.POSITION_MS] ?: baseSnap.positionMs,
                durationMs = glancePrefs[WidgetGlanceStateKeys.DURATION_MS] ?: baseSnap.durationMs,
                progressFraction = glancePrefs[WidgetGlanceStateKeys.PROGRESS] ?: baseSnap.progressFraction
            )
        } else {
            baseSnap
        }

        val snap = if (perWidgetTracks.isNotEmpty()) {
            mergedSnap.copy(upNextTracks = perWidgetTracks)
        } else {
            mergedSnap
        }

        val art = if (unlocked) runCatching { MelovishWidgetStore.loadArtBitmap(context) }.getOrNull() else null

        MelovishGlanceWidgetRoot(
            context = context,
            appWidgetId = wid,
            slotKind = slotKind,
            cfg = cfg,
            snap = snap,
            art = art
        )
    }
}

@UnstableApi
class MelovishWidget4x1 : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        providePerInstanceWidget(context, id, WidgetSlotKind.BAR_4X1, this)
    }
}

@UnstableApi
class MelovishWidget4x1Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x1()
    override fun onReceive(context: Context, intent: Intent) {
        try { super.onReceive(context, intent) } catch (_: Throwable) {}
    }
    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        try { super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions) } catch (_: Throwable) {}
        MelovishWidgetStore.markWidgetActiveWindow()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
    }
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        try { super.onDeleted(context, appWidgetIds) } catch (_: Throwable) {}
        if (isWidgetStorageUnlocked(context)) {
            appWidgetIds.forEach { MelovishWidgetPresetStore.deleteWidgetConfig(context, it) }
        }
    }
}

@UnstableApi
class MelovishWidget4x2 : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        providePerInstanceWidget(context, id, WidgetSlotKind.CARD_4X2, this)
    }
}

@UnstableApi
class MelovishWidget4x2Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x2()
    override fun onReceive(context: Context, intent: Intent) {
        try { super.onReceive(context, intent) } catch (_: Throwable) {}
    }
    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        try { super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions) } catch (_: Throwable) {}
        MelovishWidgetStore.markWidgetActiveWindow()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
    }
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        try { super.onDeleted(context, appWidgetIds) } catch (_: Throwable) {}
        if (isWidgetStorageUnlocked(context)) {
            appWidgetIds.forEach { MelovishWidgetPresetStore.deleteWidgetConfig(context, it) }
        }
    }
}

@UnstableApi
class MelovishWidget4x4 : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        providePerInstanceWidget(context, id, WidgetSlotKind.POSTER_4X6, this)
    }
}

@UnstableApi
class MelovishWidget4x4Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x4()
    override fun onReceive(context: Context, intent: Intent) {
        try { super.onReceive(context, intent) } catch (_: Throwable) {}
    }
    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        try { super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions) } catch (_: Throwable) {}
        MelovishWidgetStore.markWidgetActiveWindow()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
    }
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        try { super.onDeleted(context, appWidgetIds) } catch (_: Throwable) {}
        if (isWidgetStorageUnlocked(context)) {
            appWidgetIds.forEach { MelovishWidgetPresetStore.deleteWidgetConfig(context, it) }
        }
    }
}

@UnstableApi
class MelovishWidgetCustom : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        providePerInstanceWidget(context, id, WidgetSlotKind.CUSTOM, this)
    }
}

@UnstableApi
class MelovishWidgetCustomReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidgetCustom()
    override fun onReceive(context: Context, intent: Intent) {
        try { super.onReceive(context, intent) } catch (_: Throwable) {}
    }
    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        try { super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions) } catch (_: Throwable) {}
        MelovishWidgetStore.markWidgetActiveWindow()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
    }
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        try { super.onDeleted(context, appWidgetIds) } catch (_: Throwable) {}
        if (isWidgetStorageUnlocked(context)) {
            appWidgetIds.forEach { MelovishWidgetPresetStore.deleteWidgetConfig(context, it) }
        }
    }
}

// =========================================================================
// 📌 MELOVISH WIDGET STUDIO (120Hz ZERO-STUTTER SLIDERS + AUTO-SELECT + RESET)
// =========================================================================

@UnstableApi
@Composable
fun WidgetStudioCustomizerScreen(
    manager: MusicManager,
    initialAppWidgetId: Int? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    LaunchedEffect(Unit) {
        runCatching { MelovishMultiQueueManager.init(context) }
    }

    var placedWidgets by remember { mutableStateOf(MelovishWidgetPresetStore.getAllPlacedWidgets(context)) }
    var editingWidgetId by remember(initialAppWidgetId) {
        mutableStateOf(initialAppWidgetId ?: placedWidgets.firstOrNull()?.appWidgetId)
    }
    var targetPinSlot by remember { mutableStateOf(WidgetSlotKind.CARD_4X2) }
    var isPreviewPinned by remember { mutableStateOf(true) }
    var showCustomTintPicker by remember { mutableStateOf(false) }

    val studioBlurTracker = remember { ModalBlurTracker() }

    val activeSlotKind = remember(editingWidgetId, placedWidgets, targetPinSlot) {
        val id = editingWidgetId
        if (id != null) {
            placedWidgets.find { it.appWidgetId == id }?.slotKind
                ?: MelovishWidgetPresetStore.resolveSlotKindForId(context, id)
        } else {
            targetPinSlot
        }
    }

    var cfg by remember(editingWidgetId) {
        val id = editingWidgetId
        mutableStateOf(
            if (id != null) {
                val kind = MelovishWidgetPresetStore.resolveSlotKindForId(context, id)
                MelovishWidgetPresetStore.loadWidgetConfig(context, id, kind)
            } else {
                MelovishWidgetPresetStore.loadDraftConfig(context)
            }
        )
    }

    fun updateCfg(transform: (WidgetInstanceConfig) -> WidgetInstanceConfig) {
        val next = transform(cfg)
        cfg = next
        val id = editingWidgetId
        if (id != null) {
            MelovishWidgetPresetStore.saveWidgetConfig(context, id, next)
            placedWidgets = placedWidgets.map { if (it.appWidgetId == id) it.copy(config = next) else it }
        } else {
            MelovishWidgetPresetStore.saveDraftConfig(context, next)
        }
    }

    val activeSong = manager.currentSong
    var previewArt by remember(activeSong?.id) {
        mutableStateOf(activeSong?.let { manager.getCachedAlbumArt(it.id) })
    }
    LaunchedEffect(activeSong?.id) {
        if (activeSong != null && (previewArt == null || previewArt?.isRecycled == true)) {
            previewArt = runCatching { manager.loadAlbumArtAsync(activeSong) }.getOrNull()
        }
    }
    val safePreviewArt = previewArt?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
    val previewSourceTracks = remember(cfg.sourceType, cfg.sourceValue, manager.libraryVersion, manager.currentSong?.id) {
        if (cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
            MelovishWidgetPresetStore.resolveTracksForConfig(context, manager, cfg, limit = 4)
        } else {
            emptyList()
        }
    }

    // Quantize Studio preview position to whole seconds -> eliminates slider GC stutter while music plays!
    val quantizedPosSec = (manager.currentPosition / 1000L).coerceAtLeast(0L)
    val liveSnap = remember(
        manager.currentSong?.id,
        manager.isPlaying,
        manager.isDarkMode,
        manager.accentColor,
        quantizedPosSec,
        previewSourceTracks
    ) {
        val base = MelovishWidgetStore.loadSnapshot(context)
        val updated = if (activeSong != null) {
            val dur = activeSong.duration.coerceAtLeast(1L)
            val pos = (quantizedPosSec * 1000L).coerceIn(0L, dur)
            base.copy(
                songId = activeSong.id,
                title = activeSong.title,
                artist = activeSong.artist.ifBlank { "Unknown Artist" },
                isPlaying = manager.isPlaying,
                isFavorite = manager.isSongFavorite(activeSong.id),
                positionMs = pos,
                durationMs = dur,
                progressFraction = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                isDarkMode = manager.isDarkMode,
                accentArgb = manager.accentColor.toArgb()
            )
        } else base
        if (previewSourceTracks.isNotEmpty()) updated.copy(upNextTracks = previewSourceTracks) else updated
    }

    val allFolders = remember(manager.libraryVersion) { runCatching { manager.getSortedFolders() }.getOrDefault(emptyList()) }
    val allPlaylists = remember(manager.customPlaylists.size) { runCatching { manager.customPlaylists.toList() }.getOrDefault(emptyList()) }
    val savedQueueSlots = MelovishMultiQueueManager.queues.toList()
    val recentQueueSnapshots = MelovishMultiQueueManager.recentQueues.toList()

    Box(modifier = Modifier.fillMaxSize()) {
        ModalBlurHostBox(
            tracker = studioBlurTracker,
            hasFallbackModal = showCustomTintPicker,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                // 1. Top Placed-Widget Selector Strip (+ Create & Place vs Placed Widgets #ID)
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "chip_new_custom") {
                        val isSel = editingWidgetId == null
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSel) accent.copy(alpha = 0.20f) else cardBg)
                                .border(1.3.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(16.dp))
                                .pressScale()
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    editingWidgetId = null
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "+ CREATE & PLACE",
                                color = if (isSel) accent else Color(0xFF64748B),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "New Custom Widget",
                                color = textColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    items(placedWidgets, key = { "placed_${it.appWidgetId}" }) { entry ->
                        val isSel = editingWidgetId == entry.appWidgetId
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSel) accent.copy(alpha = 0.20f) else cardBg)
                                .border(1.3.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(16.dp))
                                .pressScale()
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    editingWidgetId = entry.appWidgetId
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "${entry.slotKind.shortLabel} • #${entry.appWidgetId}",
                                color = if (isSel) accent else Color(0xFF64748B),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${entry.config.layout.label} • ${entry.config.shortSourceChip()}",
                                color = textColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }

                // 2. Header Row + One-Tap Reset + Sticky Preview Toggle Pill
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        GlassBackButton(
                            isDark = isDark,
                            onClick = {
                                manager.triggerHapticFeedback(false)
                                onBack()
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (editingWidgetId != null) "Editing Widget #$editingWidgetId" else "Widget Studio",
                                color = textColor,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (editingWidgetId != null) "Changes sync live to this widget" else "Design & place on Home Screen",
                                color = Color(0xFF64748B),
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(12.dp))
                                .pressScale()
                                .clickable {
                                    manager.triggerHapticFeedback(true)
                                    val freshDefault = MelovishWidgetPresetStore.defaultConfigForSlot(activeSlotKind)
                                    updateCfg { freshDefault }
                                    Toast.makeText(context, "Reset to ${activeSlotKind.displayName} defaults", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "↺ Reset",
                                color = textColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isPreviewPinned) accent.copy(alpha = 0.20f) else cardBg)
                                .border(1.2.dp, if (isPreviewPinned) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                .pressScale()
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    isPreviewPinned = !isPreviewPinned
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isPreviewPinned) "📌 Pinned" else "Pin",
                                color = if (isPreviewPinned) accent else textColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                // 3. STICKY LIVE PREVIEW (Calls Exact Same Native-DPI Unified Renderer as Home Screen)
                if (isPreviewPinned) {
                    WidgetLiveStudioPreviewCard(
                        cfg = cfg,
                        slotKind = activeSlotKind,
                        snap = liveSnap,
                        artBitmap = safePreviewArt,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                // 4. Scrolling Controls Below the Sticky Preview
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!isPreviewPinned) {
                        item(key = "unpinned_preview") {
                            WidgetLiveStudioPreviewCard(
                                cfg = cfg,
                                slotKind = activeSlotKind,
                                snap = liveSnap,
                                artBitmap = safePreviewArt
                            )
                        }
                    }

                    // A. Place Directly From App Card
                    if (editingWidgetId == null) {
                        item(key = "studio_direct_pin") {
                            StudioGlassSectionCard(cardBg, glassBorderBrush) {
                                Text("Widget Size & Direct Placement", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Pick your target grid size (including tall 4×6 Hero Poster) and place it straight onto your home screen.",
                                    color = Color(0xFF64748B),
                                    fontSize = 11.5.sp
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(WidgetSlotKind.values().toList(), key = { it.name }) { kind ->
                                        val isSel = targetPinSlot == kind
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSel) accent else cardBg)
                                                .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                                .pressScale()
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    targetPinSlot = kind
                                                    if (kind == WidgetSlotKind.POSTER_4X6 && cfg.layout != WidgetLayoutTemplate.HERO_POSTER) {
                                                        updateCfg { MelovishWidgetPresetStore.applyStarterTemplate(it, WidgetLayoutTemplate.HERO_POSTER) }
                                                    } else if (kind == WidgetSlotKind.BAR_4X1 && cfg.layout != WidgetLayoutTemplate.LIQUID_PILL) {
                                                        updateCfg { MelovishWidgetPresetStore.applyStarterTemplate(it, WidgetLayoutTemplate.LIQUID_PILL) }
                                                    }
                                                }
                                                .padding(horizontal = 13.dp, vertical = 8.dp)
                                        ) {
                                            Text(kind.displayName, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Button(
                                    onClick = {
                                        manager.triggerHapticFeedback(true)
                                        val ok = MelovishWidgetPresetStore.requestPinWidgetFromApp(context, targetPinSlot, cfg)
                                        if (ok) {
                                            Toast.makeText(context, "Confirm placement on your Home Screen!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Your launcher doesn't support in-app pinning — add '${targetPinSlot.displayName}' from your Home Screen widget picker.", Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(46.dp).pressScale()
                                ) {
                                    Text("+ Place ${targetPinSlot.displayName} on Home Screen", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }

                    // B. Starter Templates + Framed vs Edge-to-Edge Symmetry
                    item(key = "studio_starter_templates") {
                        StudioGlassSectionCard(cardBg, glassBorderBrush) {
                            Text("Starter Templates & Symmetry", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            Text("Tap any layout for bold, symmetrical proportions, then fine-tune freely below.", color = Color(0xFF64748B), fontSize = 11.5.sp)

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(WidgetLayoutTemplate.values().toList(), key = { it.name }) { tpl ->
                                    val isSel = cfg.layout == tpl
                                    Column(
                                        modifier = Modifier
                                            .width(146.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (isSel) accent.copy(alpha = 0.20f) else cardBg)
                                            .border(1.3.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(16.dp))
                                            .pressScale()
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                updateCfg { MelovishWidgetPresetStore.applyStarterTemplate(it, tpl) }
                                            }
                                            .padding(12.dp)
                                    ) {
                                        Text(tpl.label, color = if (isSel) accent else textColor, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(tpl.subtitle, color = Color(0xFF64748B), fontSize = 10.5.sp, maxLines = 2)
                                    }
                                }
                            }

                            Text("Album Art Fit (Toggleable per Widget)", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            LiquidGlassSegmentedBar(
                                items = WidgetArtFitMode.values().map { it.label },
                                selectedIndex = WidgetArtFitMode.values().indexOf(cfg.artFitMode).coerceAtLeast(0),
                                onItemSelected = { idx -> updateCfg { it.copy(artFitMode = WidgetArtFitMode.values()[idx]) } },
                                manager = manager,
                                height = 38.dp,
                                cornerRadius = 19.dp,
                                fontSize = 11.5.sp
                            )

                            Text("Artwork Shape", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            LiquidGlassSegmentedBar(
                                items = WidgetArtShapeMode.values().map { it.label },
                                selectedIndex = WidgetArtShapeMode.values().indexOf(cfg.artShape).coerceAtLeast(0),
                                onItemSelected = { idx -> updateCfg { it.copy(artShape = WidgetArtShapeMode.values()[idx]) } },
                                manager = manager,
                                height = 38.dp,
                                cornerRadius = 19.dp,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    // C. Surface, Frosted Blur & Colour Tint
                    item(key = "studio_surface_blur_tint") {
                        StudioGlassSectionCard(cardBg, glassBorderBrush) {
                            Text("Surface, Frosted Blur & Colour Tint", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            Text("Dial anything from flat minimal to frosted dialog blur, 3D sculpted glass, or Smart Card glow.", color = Color(0xFF64748B), fontSize = 11.5.sp)

                            Text("Surface Style", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(WidgetSurfaceStyle.values().toList(), key = { it.name }) { style ->
                                    val isSel = cfg.surfaceStyle == style
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isSel) accent else cardBg)
                                            .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(14.dp))
                                            .pressScale()
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                updateCfg { it.copy(surfaceStyle = style) }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 9.dp)
                                    ) {
                                        Text(style.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Text("Backdrop & Blur Layer", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(WidgetBackdropMode.values().toList(), key = { it.name }) { mode ->
                                    val isSel = cfg.backdropMode == mode
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isSel) accent else cardBg)
                                            .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(14.dp))
                                            .pressScale()
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                updateCfg { it.copy(backdropMode = mode) }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 9.dp)
                                    ) {
                                        Text(mode.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = cfg.backdropMode == WidgetBackdropMode.BLURRED_ART,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                StudioSliderBlock(
                                    label = "Album Art Blur Strength",
                                    valueText = "${(cfg.artBlurStrength * 100).roundToInt()}%",
                                    value = cfg.artBlurStrength,
                                    range = 0f..1f,
                                    accent = accent,
                                    textColor = textColor,
                                    isDark = isDark
                                ) { v ->
                                    val s = (v * 20f).roundToInt() / 20f
                                    if (s != cfg.artBlurStrength) updateCfg { it.copy(artBlurStrength = s) }
                                }
                            }

                            StudioSliderBlock(
                                label = "Surface Opacity (Clear ↔ Opaque)",
                                valueText = "${(cfg.surfaceOpacity * 100).roundToInt()}%",
                                value = cfg.surfaceOpacity,
                                range = 0f..1f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = (v * 20f).roundToInt() / 20f
                                if (s != cfg.surfaceOpacity) updateCfg { it.copy(surfaceOpacity = s) }
                            }

                            Text("Colour Tint Mode", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                items(WidgetTintMode.values().toList(), key = { it.name }) { mode ->
                                    val isSel = cfg.tintMode == mode
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isSel) accent else cardBg)
                                            .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(14.dp))
                                            .pressScale()
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                updateCfg { it.copy(tintMode = mode) }
                                                if (mode == WidgetTintMode.CUSTOM_COLOR) {
                                                    showCustomTintPicker = true
                                                }
                                            }
                                            .padding(horizontal = 13.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (mode == WidgetTintMode.CUSTOM_COLOR) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(cfg.customTintArgb))
                                                    .border(1.2.dp, Color.White, CircleShape)
                                            )
                                        }
                                        Text(mode.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = cfg.tintMode != WidgetTintMode.PURE_GLASS,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    StudioSliderBlock(
                                        label = "Colour Tint Intensity",
                                        valueText = "${(cfg.tintIntensity * 100).roundToInt()}%",
                                        value = cfg.tintIntensity,
                                        range = 0f..1f,
                                        accent = accent,
                                        textColor = textColor,
                                        isDark = isDark
                                    ) { v ->
                                        val s = (v * 20f).roundToInt() / 20f
                                        if (s != cfg.tintIntensity) updateCfg { it.copy(tintIntensity = s) }
                                    }

                                    if (cfg.tintMode == WidgetTintMode.CUSTOM_COLOR) {
                                        Button(
                                            onClick = {
                                                manager.triggerHapticFeedback(false)
                                                showCustomTintPicker = true
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(cfg.customTintArgb)),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth().height(42.dp).pressScale()
                                        ) {
                                            Text("🎨 Pick Custom Tint Colour", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Text("Text & Icon Contrast", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            LiquidGlassSegmentedBar(
                                items = WidgetContrastMode.values().map { it.label },
                                selectedIndex = WidgetContrastMode.values().indexOf(cfg.contrastMode).coerceAtLeast(0),
                                onItemSelected = { idx -> updateCfg { it.copy(contrastMode = WidgetContrastMode.values()[idx]) } },
                                manager = manager,
                                height = 38.dp,
                                cornerRadius = 19.dp,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    // D. 5 Modern Control Sets & Progress Bar Style/Transparency
                    item(key = "studio_controls_and_progress") {
                        StudioGlassSectionCard(cardBg, glassBorderBrush) {
                            Text("Play Controls (5 Modern Sets)", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(WidgetControlStyle.values().toList(), key = { it.name }) { cStyle ->
                                    val isSel = cfg.controlStyle == cStyle
                                    Column(
                                        modifier = Modifier
                                            .width(136.dp)
                                            .clip(RoundedCornerShape(15.dp))
                                            .background(if (isSel) accent.copy(alpha = 0.20f) else cardBg)
                                            .border(1.3.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(15.dp))
                                            .pressScale()
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                updateCfg { it.copy(controlStyle = cStyle) }
                                            }
                                            .padding(11.dp)
                                    ) {
                                        Text(cStyle.label, color = if (isSel) accent else textColor, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                        Text(cStyle.subtitle, color = Color(0xFF64748B), fontSize = 10.sp, maxLines = 2)
                                    }
                                }
                            }

                            Text("Progress Bar Design", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            val barChoices = remember {
                                listOf(
                                    WidgetProgressStyle.SLEEK_PILL,
                                    WidgetProgressStyle.GLASS_ORB,
                                    WidgetProgressStyle.WAVEFORM_BARS
                                )
                            }
                            LiquidGlassSegmentedBar(
                                items = barChoices.map { it.label },
                                selectedIndex = barChoices.indexOf(cfg.progressStyle).coerceAtLeast(0),
                                onItemSelected = { idx -> updateCfg { it.copy(progressStyle = barChoices[idx]) } },
                                manager = manager,
                                height = 38.dp,
                                cornerRadius = 19.dp,
                                fontSize = 11.5.sp
                            )

                            StudioSliderBlock(
                                label = "Progress Bar Opacity (Clear ↔ Opaque)",
                                valueText = "${(cfg.progressOpacity * 100).roundToInt()}%",
                                value = cfg.progressOpacity,
                                range = 0.15f..1f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = (v * 20f).roundToInt() / 20f
                                if (s != cfg.progressOpacity) updateCfg { it.copy(progressOpacity = s) }
                            }
                        }
                    }

                    // E. Dimensions, Thickness, Typography & Button Sizes
                    item(key = "studio_sizing_sliders") {
                        StudioGlassSectionCard(cardBg, glassBorderBrush) {
                            Text("Dimensions, Fonts & Button Sizes", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            Text("Fine-tune card width, slim thickness, corner radius, typography & icon proportions.", color = Color(0xFF64748B), fontSize = 11.5.sp)

                            StudioSliderBlock(
                                label = "Card Width (Side Symmetry)",
                                valueText = "${cfg.widthPercent}%",
                                value = cfg.widthPercent.toFloat(),
                                range = 72f..100f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = (v / 2f).roundToInt() * 2
                                if (s != cfg.widthPercent) updateCfg { it.copy(widthPercent = s.coerceIn(72, 100)) }
                            }

                            StudioSliderBlock(
                                label = "Card Height / Slim Thickness",
                                valueText = "${cfg.heightPercent}%",
                                value = cfg.heightPercent.toFloat(),
                                range = 38f..100f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = (v / 2f).roundToInt() * 2
                                if (s != cfg.heightPercent) updateCfg { it.copy(heightPercent = s.coerceIn(38, 100)) }
                            }

                            StudioSliderBlock(
                                label = "Corner Radius",
                                valueText = "${cfg.cornerRadiusDp}dp",
                                value = cfg.cornerRadiusDp.toFloat(),
                                range = 6f..36f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = v.roundToInt().coerceIn(6, 36)
                                if (s != cfg.cornerRadiusDp) updateCfg { it.copy(cornerRadiusDp = s) }
                            }

                            StudioSliderBlock(
                                label = "Inner Card Padding",
                                valueText = "${cfg.innerPaddingDp}dp",
                                value = cfg.innerPaddingDp.toFloat(),
                                range = 4f..22f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = v.roundToInt().coerceIn(4, 22)
                                if (s != cfg.innerPaddingDp) updateCfg { it.copy(innerPaddingDp = s) }
                            }

                            StudioSliderBlock(
                                label = "Song Title Font Size",
                                valueText = "${cfg.titleFontSp}sp",
                                value = cfg.titleFontSp.toFloat(),
                                range = 12f..24f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = v.roundToInt().coerceIn(12, 24)
                                if (s != cfg.titleFontSp) updateCfg { it.copy(titleFontSp = s) }
                            }

                            StudioSliderBlock(
                                label = "Play / Pause Button Size",
                                valueText = "${cfg.playButtonSizeDp}dp",
                                value = cfg.playButtonSizeDp.toFloat(),
                                range = 34f..66f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = v.roundToInt().coerceIn(34, 66)
                                if (s != cfg.playButtonSizeDp) updateCfg { it.copy(playButtonSizeDp = s) }
                            }

                            StudioSliderBlock(
                                label = "Skip & Action Button Size",
                                valueText = "${cfg.actionButtonSizeDp}dp",
                                value = cfg.actionButtonSizeDp.toFloat(),
                                range = 22f..44f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = v.roundToInt().coerceIn(22, 44)
                                if (s != cfg.actionButtonSizeDp) updateCfg { it.copy(actionButtonSizeDp = s) }
                            }

                            StudioSliderBlock(
                                label = "Album Art Scale",
                                valueText = "${(cfg.artScale * 100).roundToInt()}%",
                                value = cfg.artScale,
                                range = 0.70f..1.25f,
                                accent = accent,
                                textColor = textColor,
                                isDark = isDark
                            ) { v ->
                                val s = (v * 20f).roundToInt() / 20f
                                if (s != cfg.artScale) updateCfg { it.copy(artScale = s.coerceIn(0.70f, 1.25f)) }
                            }
                        }
                    }

                    // F. Visible Elements & Controls Toggles
                    item(key = "studio_visible_toggles") {
                        StudioGlassSectionCard(cardBg, glassBorderBrush) {
                            Text("Visible Elements & Controls", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            Text("Turn on only the controls you want on this widget.", color = Color(0xFF64748B), fontSize = 11.5.sp)

                            SettingSwitchRow("🖼️", "Album Artwork", "Show album cover thumbnail", cfg.showArtwork, textColor, accent) {
                                manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showArtwork = it) }
                            }
                            SettingSwitchRow("🏷️", "Playback Source Pill", "Tap to switch queue or launch bound source", cfg.showSourcePill, textColor, accent) {
                                manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showSourcePill = it) }
                            }
                            SettingSwitchRow("━", "Progress / Waveform Bar", "Track progress bar or waveform", cfg.showProgressBar, textColor, accent) {
                                manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showProgressBar = it) }
                            }
                            SettingSwitchRow("⏱️", "Timestamps", "Elapsed & total / remaining time", cfg.showTimestamps, textColor, accent) {
                                manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showTimestamps = it) }
                            }
                            SettingSwitchRow("❤️", "Glowing Heart Button", "Like or unlike active song", cfg.showFavorite, textColor, accent) {
                                manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showFavorite = it) }
                            }
                            SettingSwitchRow("🔀", "Shuffle & Repeat", "Extra playback mode buttons", cfg.showShuffleRepeat, textColor, accent) {
                                manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showShuffleRepeat = it) }
                            }
                            SettingSwitchRow("🎧", "Audio Output Pill", "Active Phone / Buds / Speaker badge", cfg.showOutputPill, textColor, accent) {
                                manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showOutputPill = it) }
                            }
                            SettingSwitchRow("🔊", "Volume − / + Strip", "Direct volume control on tall widgets", cfg.showVolumeControls, textColor, accent) {
                                manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showVolumeControls = it) }
                            }
                            SettingSwitchRow("≡", "Mini Up-Next Queue", "Tap upcoming tracks from this widget's source", cfg.showMiniQueue, textColor, accent) {
                                manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showMiniQueue = it) }
                            }
                        }
                    }

                    // G. Independent Playback Source Binding
                    item(key = "studio_independent_source") {
                        StudioGlassSectionCard(cardBg, glassBorderBrush) {
                            Text("Independent Playback Source", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (editingWidgetId != null) {
                                    "Bound live to Widget #$editingWidgetId — tap the source pill or Play on this widget to switch instantly."
                                } else {
                                    "Choose what this new widget will play on 1-tap (or pick a placed widget chip at the top to edit it)."
                                },
                                color = Color(0xFF64748B),
                                fontSize = 11.5.sp
                            )

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(WidgetSourceType.values().toList(), key = { it.name }) { sType ->
                                    val isSel = cfg.sourceType == sType
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSel) accent else cardBg)
                                            .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                            .pressScale()
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                val defVal = when (sType) {
                                                    WidgetSourceType.SAVED_QUEUE -> savedQueueSlots.firstOrNull()?.id ?: MelovishMultiQueueManager.MAIN_QUEUE_ID
                                                    WidgetSourceType.FOLDER -> allFolders.firstOrNull() ?: ""
                                                    WidgetSourceType.PLAYLIST -> allPlaylists.firstOrNull()?.id ?: ""
                                                    else -> ""
                                                }
                                                val defLbl = when (sType) {
                                                    WidgetSourceType.SAVED_QUEUE -> savedQueueSlots.firstOrNull()?.name ?: "Main"
                                                    WidgetSourceType.FOLDER -> defVal.ifBlank { "Folder" }
                                                    WidgetSourceType.PLAYLIST -> allPlaylists.firstOrNull()?.name ?: "Playlist"
                                                    else -> sType.label
                                                }
                                                updateCfg { it.copy(sourceType = sType, sourceValue = defVal, sourceDisplayLabel = defLbl) }
                                            }
                                            .padding(horizontal = 13.dp, vertical = 8.dp)
                                    ) {
                                        Text(sType.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            AnimatedVisibility(visible = cfg.sourceType == WidgetSourceType.SAVED_QUEUE) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Saved Queues:", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(savedQueueSlots, key = { it.id }) { slot ->
                                            val isSel = cfg.sourceValue == slot.id
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                                    .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        manager.triggerHapticFeedback(false)
                                                        updateCfg { it.copy(sourceValue = slot.id, sourceDisplayLabel = slot.name) }
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Text("${if (slot.isLocked) "🔒 " else "📚 "}${slot.name}", color = if (isSel) accent else textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                    if (recentQueueSnapshots.isNotEmpty()) {
                                        Text("Recent Sessions (Last 6):", color = Color(0xFF64748B), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(recentQueueSnapshots, key = { it.id }) { rec ->
                                                val isSel = cfg.sourceValue == rec.id
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                                        .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            manager.triggerHapticFeedback(false)
                                                            updateCfg { it.copy(sourceValue = rec.id, sourceDisplayLabel = rec.label) }
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                                ) {
                                                    Text("🕒 ${rec.label}", color = if (isSel) accent else textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = cfg.sourceType == WidgetSourceType.FOLDER) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(allFolders, key = { it }) { folderName ->
                                        val isSel = cfg.sourceValue.equals(folderName, ignoreCase = true)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                                .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    updateCfg { it.copy(sourceValue = folderName, sourceDisplayLabel = folderName) }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text("📁 $folderName", color = if (isSel) accent else textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = cfg.sourceType == WidgetSourceType.PLAYLIST) {
                                if (allPlaylists.isEmpty()) {
                                    Text("No playlists created yet.", color = Color(0xFF64748B), fontSize = 12.sp)
                                } else {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(allPlaylists, key = { it.id }) { pl ->
                                            val isSel = cfg.sourceValue == pl.id
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                                    .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        manager.triggerHapticFeedback(false)
                                                        updateCfg { it.copy(sourceValue = pl.id, sourceDisplayLabel = pl.name) }
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Text("🎵 ${pl.name}", color = if (isSel) accent else textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }

                            if (cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                                SettingSwitchRow("🔀", "Start Shuffled", "Shuffle this source automatically on 1-tap play", cfg.shuffleOnPlay, textColor, accent) {
                                    manager.triggerHapticFeedback(false)
                                    updateCfg { c -> c.copy(shuffleOnPlay = it) }
                                }
                            }

                            Button(
                                onClick = {
                                    manager.triggerHapticFeedback(true)
                                    val id = editingWidgetId
                                    if (id != null) {
                                        MelovishWidgetPresetStore.saveWidgetConfig(context, id, cfg)
                                    }
                                    MelovishWidgetStore.syncFromManager(context, manager)
                                    Toast.makeText(context, "Synced live to Home Screen!", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(46.dp).pressScale()
                            ) {
                                Text(
                                    text = if (editingWidgetId != null) "✓ Apply & Sync Widget #$editingWidgetId" else "Sync All Widgets Now",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Custom Tint Colour Wheel (Reuses Settings CircularColorPickerDialog with 1:1 Blur)
        CompositionLocalProvider(LocalModalBlurTracker provides studioBlurTracker) {
            if (showCustomTintPicker) {
                CircularColorPickerDialog(
                    manager = manager,
                    title = "Widget Glass Tint Colour",
                    currentColor = Color(cfg.customTintArgb),
                    onColorSelected = { picked ->
                        updateCfg { it.copy(tintMode = WidgetTintMode.CUSTOM_COLOR, customTintArgb = picked.toArgb()) }
                        showCustomTintPicker = false
                    },
                    onDismiss = { showCustomTintPicker = false }
                )
            }
        }
    }
}

// =========================================================================
// 📌 1:1 NATIVE-DPI LIVE STUDIO PREVIEW (IDENTICAL TO HOME SCREEN RENDER)
// =========================================================================

@UnstableApi
@Composable
private fun WidgetLiveStudioPreviewCard(
    cfg: WidgetInstanceConfig,
    slotKind: WidgetSlotKind,
    snap: MelovishWidgetSnapshot,
    artBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val screenDensity = remember(context) { context.resources.displayMetrics.density.coerceIn(2.0f, 3.25f) }
    val safeArt = artBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
    val palette = remember(cfg, snap) { MelovishWidgetRenderer.resolvePalette(cfg, snap) }
    val isTallPreview = cfg.layout == WidgetLayoutTemplate.HERO_POSTER || slotKind == WidgetSlotKind.POSTER_4X6
    val isSlimPreview = cfg.layout == WidgetLayoutTemplate.LIQUID_PILL || slotKind == WidgetSlotKind.BAR_4X1

    val maxBoxH = when {
        isTallPreview -> 252.dp
        isSlimPreview -> 88.dp
        else -> 162.dp
    }
    val cardHeight = (maxBoxH * (cfg.heightPercent / 100f)).coerceAtLeast(44.dp)
    val baseWidthFrac = (cfg.widthPercent / 100f).coerceIn(0.72f, 1f)
    val previewWidthFrac = if (isTallPreview && cfg.layout == WidgetLayoutTemplate.HERO_POSTER) {
        (baseWidthFrac * 0.78f).coerceIn(0.62f, 0.86f)
    } else {
        baseWidthFrac
    }

    val previewSnap = remember(snap) {
        if (snap.progressFraction <= 0.01f && !snap.isPlaying) {
            snap.copy(progressFraction = 0.38f)
        } else {
            snap
        }
    }
    val cornerShape = RoundedCornerShape(cfg.cornerRadiusDp.coerceIn(6, 36).dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(maxBoxH + 20.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF1E1B4B),
                        Color(snap.artPrimaryArgb).copy(alpha = 0.72f),
                        Color(0xFF0F172A)
                    )
                )
            )
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        val cardW = (maxWidth.value * previewWidthFrac).coerceAtLeast(136f)
        val cardH = cardHeight.value

        val unifiedCardBmp = remember(cfg, previewSnap, safeArt, cardW, cardH, screenDensity) {
            MelovishWidgetRenderer.renderUnifiedCard(
                cardWDp = cardW,
                cardHDp = cardH,
                cfg = cfg,
                snap = previewSnap,
                artBitmap = safeArt,
                displayDensity = screenDensity,
                maxBudgetPx = 760_000f,
                isStudioPreview = true
            )
        }

        Box(
            modifier = Modifier
                .width(cardW.dp)
                .height(cardH.dp)
                .shadow(14.dp, cornerShape, spotColor = palette.accent.copy(alpha = 0.35f))
                .clip(cornerShape)
        ) {
            Image(
                bitmap = unifiedCardBmp.asImageBitmap(),
                contentDescription = "Widget Live Preview",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun StudioGlassSectionCard(
    cardBg: Color,
    borderBrush: Brush,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(1.2.dp, borderBrush, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        content()
    }
}

@Composable
private fun StudioSliderBlock(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    textColor: Color,
    isDark: Boolean,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(valueText, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        MelovishPillSlider(
            value = value,
            valueRange = range,
            onValueChange = onValueChange,
            accent = accent,
            isDark = isDark,
            dotCount = 10
        )
    }
}

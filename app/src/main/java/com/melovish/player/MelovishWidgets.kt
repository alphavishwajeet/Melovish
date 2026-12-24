package com.melovish.player

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image as GlanceImage
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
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
import androidx.glance.background
import androidx.glance.currentState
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
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight as GlanceFontWeight
import androidx.glance.text.Text as GlanceText
import androidx.glance.text.TextAlign as GlanceTextAlign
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// =========================================================================
// 📌 1. ENUMS & COMPLETE GRANULAR PER-WIDGET CONFIGURATION MODELS
// =========================================================================

enum class WidgetTemplateStyle(val label: String, val subtitle: String) {
    EDGE_CARD("Edge Art Card", "Large cover & full-width deck"),
    LIQUID_PILL("Liquid Pill", "Bold compact 4×1 control bar"),
    HERO_POSTER("Hero Poster", "Big top artwork & frosted dock"),
    FULL_BLEED_AURA("Full-Bleed Aura", "Blurred art & floating controls"),
    SMART_COLLECTION("Smart Card", "Luminous tonal card & crisp deck")
}

enum class WidgetSurfaceMaterial(val label: String, val defaultDark: Boolean) {
    FLAT_MINIMAL("Flat Minimal", true),
    LIQUID_GLASS("Liquid Glass", true),
    GLASS_3D("3D Sculpted Glass", true),
    FROSTED_DIALOG("Frosted Dialog", true),
    FROSTED_ICE("Frosted Ice", false),
    CERAMIC_LIGHT("Ceramic Light", false),
    OBSIDIAN_DARK("Obsidian Dark", true),
    SMART_CARD("Smart Card", true)
}

enum class WidgetBackdropMode(val label: String) {
    NONE("Wallpaper Through"),
    ALBUM_BLUR("Blurred Art"),
    AURA_ORBS("Ambient Orbs")
}

enum class WidgetTintMode(val label: String) {
    PURE_GLASS("Pure Glass"),
    ALBUM_AURA("Album Aura"),
    APP_ACCENT("App Accent"),
    CUSTOM_COLOR("Custom Colour")
}

enum class WidgetButtonStyle(val label: String) {
    LIQUID_RING("Liquid Ring"),
    SOLID_CAPSULE("Solid Capsule"),
    NEON_GLOW("Neon Glow"),
    CERAMIC_SQUIRCLE("Ceramic Squircle"),
    MINIMAL_GLASS("Minimal Glass")
}

enum class WidgetProgressStyle(val label: String) {
    GLASS_ORB("Glass Orb"),
    WAVEFORM_BARS("Waveform"),
    SLEEK_PILL("Sleek Pill"),
    VOLUME_PILL("Volume")
}

enum class WidgetSourceType(val label: String, val badge: String) {
    ACTIVE_QUEUE("Active Queue", "QUEUE"),
    SAVED_QUEUE("Saved Queue", "SAVED Q"),
    FOLDER("Folder", "FOLDER"),
    PLAYLIST("Playlist", "PLAYLIST"),
    FAVORITES("Favourites", "FAVS"),
    ALL_SONGS("All Songs", "LIBRARY")
}

enum class WidgetPinTargetSize(val label: String, val gridLabel: String) {
    SIZE_4X1("Compact Bar", "4×1"),
    SIZE_4X2("Luxury Card", "4×2"),
    SIZE_4X4("Hero Poster", "4×4"),
    SIZE_CUSTOM("Studio Custom", "Free")
}

internal enum class WidgetVectorGlyph {
    PLAY, PAUSE, PREV, NEXT, HEART_ON, HEART_OFF, SHUFFLE, REPEAT, REPEAT_ONE, WAVE_BADGE, VOL_DOWN, VOL_UP, AUDIO_OUTPUT
}

enum class FreeformElementKey(val label: String) {
    ART("Album Art"),
    META("Title & Artist"),
    PROGRESS("Progress Bar"),
    CONTROLS("Controls"),
    HEART("Heart"),
    BADGE("Source Pill")
}

@Immutable
data class WidgetTrackEntry(
    val id: Long,
    val title: String,
    val artist: String
)

@Immutable
data class FreeformLayoutSpec(
    val artX: Float = 0.04f,
    val artY: Float = 0.14f,
    val metaX: Float = 0.36f,
    val metaY: Float = 0.12f,
    val metaWidthPct: Float = 0.56f,
    val metaAlignCenter: Boolean = false,
    val progressX: Float = 0.36f,
    val progressY: Float = 0.44f,
    val progressWidthPct: Float = 0.60f,
    val controlsX: Float = 0.34f,
    val controlsY: Float = 0.58f,
    val controlsWidthPct: Float = 0.62f,
    val heartX: Float = 0.87f,
    val heartY: Float = 0.10f,
    val badgeX: Float = 0.36f,
    val badgeY: Float = 0.03f
)

@Immutable
data class WidgetInstanceConfig(
    val appWidgetId: Int = -1,
    val label: String = "Luxury Glass",
    val template: WidgetTemplateStyle = WidgetTemplateStyle.EDGE_CARD,
    val material: WidgetSurfaceMaterial = WidgetSurfaceMaterial.LIQUID_GLASS,
    val backdropMode: WidgetBackdropMode = WidgetBackdropMode.AURA_ORBS,
    val tintMode: WidgetTintMode = WidgetTintMode.ALBUM_AURA,
    val customTintArgb: Int = 0xFF7C3AED.toInt(),
    val tintStrength: Float = 0.55f,
    val buttonStyle: WidgetButtonStyle = WidgetButtonStyle.LIQUID_RING,
    val progressStyle: WidgetProgressStyle = WidgetProgressStyle.GLASS_ORB,
    val textColorMode: Int = 0, // 0 = Auto, 1 = Force Light Text, 2 = Force Dark Text

    // Optical Glass, Frosted Blur & 3D Light Physics
    val surfaceOpacity: Float = 0.54f,
    val frostGrain: Float = 0.40f,
    val depth3D: Float = 0.68f,
    val blurIntensity: Float = 0.65f,
    val lightAngleDeg: Float = 132f,
    val autoShiftLightOnTrack: Boolean = true,
    val prismSheen: Float = 0.72f,
    val borderWidthDp: Float = 1.6f,
    val cornerRadiusDp: Int = 26,
    val innerPaddingDp: Int = 12,

    // Granular Element Sizing (Bold, Generous Defaults — Zero Dead Space)
    val artSizeDp: Int = 104,
    val artCornerPercent: Int = 22, // 0 = square, 50 = circle/vinyl
    val titleFontSp: Int = 18,
    val artistFontSp: Int = 13,
    val playBtnSizeDp: Int = 52,
    val actionIconSizeDp: Int = 34,
    val controlSpacingDp: Int = 10,
    val progressThicknessDp: Int = 16,

    // Visible Controls
    val showAlbumArt: Boolean = true,
    val showProgressBar: Boolean = true,
    val showTimestamps: Boolean = true,
    val showFavorite: Boolean = true,
    val showShuffleRepeat: Boolean = true,
    val showOutputPill: Boolean = false,
    val showVolumeControls: Boolean = false,
    val showMiniQueue: Boolean = false,
    val showSourceBadge: Boolean = true,

    // Freeform Drag-and-Drop Mode
    val freeformEnabled: Boolean = false,
    val freeform: FreeformLayoutSpec = FreeformLayoutSpec(),

    // Independent Playback Source
    val sourceType: WidgetSourceType = WidgetSourceType.ACTIVE_QUEUE,
    val sourceValue: String = "",
    val sourceDisplayLabel: String = "Active Queue",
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
data class PlacedWidgetInfo(
    val appWidgetId: Int,
    val sizeLabel: String,
    val config: WidgetInstanceConfig
)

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
    val accentArgb: Int = 0xFF00B4D8.toInt(),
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
// 📌 2. OPTICAL GLASS, 3D SCULPTED, FROSTED BLUR, SMART CARD & ICON RENDERER
// =========================================================================

internal object MelovishGlassPlateRenderer {

    private val plateCache = object : LruCache<String, Bitmap>(16) {}
    private val iconCache = object : LruCache<String, Bitmap>(48) {}
    private val blurArtCache = object : LruCache<String, Bitmap>(6) {}

    fun clearArtCaches() {
        blurArtCache.evictAll()
        plateCache.evictAll()
    }

    fun effectiveLightAngle(baseDeg: Float, songId: Long, autoShift: Boolean): Float {
        if (!autoShift || songId <= 0L) return ((baseDeg % 360f) + 360f) % 360f
        val delta = ((abs(songId * 37L) % 90L).toFloat() - 45f)
        return ((baseDeg + delta) % 360f + 360f) % 360f
    }

    fun isSurfaceDark(cfg: WidgetInstanceConfig, snapshotIsDark: Boolean): Boolean {
        if (cfg.textColorMode == 1) return true
        if (cfg.textColorMode == 2) return false
        return when (cfg.material) {
            WidgetSurfaceMaterial.CERAMIC_LIGHT -> false
            WidgetSurfaceMaterial.FROSTED_ICE -> snapshotIsDark
            WidgetSurfaceMaterial.FROSTED_DIALOG -> snapshotIsDark
            WidgetSurfaceMaterial.FLAT_MINIMAL -> snapshotIsDark
            WidgetSurfaceMaterial.OBSIDIAN_DARK,
            WidgetSurfaceMaterial.LIQUID_GLASS,
            WidgetSurfaceMaterial.GLASS_3D,
            WidgetSurfaceMaterial.SMART_CARD -> true
        }
    }

    fun resolveTintArgb(cfg: WidgetInstanceConfig, snap: MelovishWidgetSnapshot, dark: Boolean): Int {
        return when (cfg.tintMode) {
            WidgetTintMode.ALBUM_AURA -> snap.artPrimaryArgb
            WidgetTintMode.APP_ACCENT -> snap.accentArgb
            WidgetTintMode.CUSTOM_COLOR -> cfg.customTintArgb
            WidgetTintMode.PURE_GLASS -> if (dark) 0xFF334155.toInt() else 0xFFE2E8F0.toInt()
        }
    }

    fun resolveAccentArgb(cfg: WidgetInstanceConfig, snap: MelovishWidgetSnapshot, dark: Boolean): Int {
        return when (cfg.tintMode) {
            WidgetTintMode.ALBUM_AURA -> snap.artGlowArgb
            WidgetTintMode.APP_ACCENT -> snap.accentArgb
            WidgetTintMode.CUSTOM_COLOR -> brightenColor(cfg.customTintArgb, if (dark) 1.15f else 0.92f)
            WidgetTintMode.PURE_GLASS -> if (dark) 0xFFFFFFFF.toInt() else 0xFF0F172A.toInt()
        }
    }

    /**
     * Fast separable box-blur approximation of Gaussian blur (CPU-safe, ~2ms on 88×88px).
     */
    private fun getBlurredAlbumArt(art: Bitmap, songId: Long, blurIntensity: Float): Bitmap {
        val radius = (blurIntensity * 14f).roundToInt().coerceIn(2, 16)
        val key = "blur_${songId}_${radius}"
        blurArtCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }

        val targetSize = 84
        val scaled = Bitmap.createScaledBitmap(art, targetSize, targetSize, true)
        val w = scaled.width
        val h = scaled.height
        val pix = IntArray(w * h)
        scaled.getPixels(pix, 0, w, 0, 0, w, h)
        if (scaled !== art && !scaled.isRecycled) scaled.recycle()

        val temp = IntArray(w * h)
        // 2 passes of horizontal + vertical box blur => silky Gaussian approximation
        repeat(2) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOff = y * w
                var rSum = 0; var gSum = 0; var bSum = 0; var cnt = 0
                for (dx in -radius..radius) {
                    val px = pix[rowOff + dx.coerceIn(0, w - 1)]
                    rSum += (px shr 16) and 0xFF
                    gSum += (px shr 8) and 0xFF
                    bSum += px and 0xFF
                    cnt++
                }
                for (x in 0 until w) {
                    temp[rowOff + x] = (0xFF shl 24) or ((rSum / cnt) shl 16) or ((gSum / cnt) shl 8) or (bSum / cnt)
                    val outPx = pix[rowOff + (x - radius).coerceIn(0, w - 1)]
                    val inPx = pix[rowOff + (x + radius + 1).coerceIn(0, w - 1)]
                    rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                    gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                    bSum += (inPx and 0xFF) - (outPx and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0; var gSum = 0; var bSum = 0; var cnt = 0
                for (dy in -radius..radius) {
                    val px = temp[dy.coerceIn(0, h - 1) * w + x]
                    rSum += (px shr 16) and 0xFF
                    gSum += (px shr 8) and 0xFF
                    bSum += px and 0xFF
                    cnt++
                }
                for (y in 0 until h) {
                    pix[y * w + x] = (0xFF shl 24) or ((rSum / cnt) shl 16) or ((gSum / cnt) shl 8) or (bSum / cnt)
                    val outPx = temp[(y - radius).coerceIn(0, h - 1) * w + x]
                    val inPx = temp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                    rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                    gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                    bSum += (inPx and 0xFF) - (outPx and 0xFF)
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pix, 0, w, 0, 0, w, h)
        blurArtCache.put(key, out)
        return out
    }

    /**
     * Exact-aspect-ratio optical glass / 3D glass / frosted dialog / Smart Card / flat plate renderer.
     * Supports 0%–100% transparency, optional blurred album art, custom HSV colour tint, 360° light bounce & 3D bevel.
     */
    fun renderGlassPlate(
        widthPx: Int,
        heightPx: Int,
        cfg: WidgetInstanceConfig,
        snapshot: MelovishWidgetSnapshot,
        artBitmap: Bitmap?
    ): Bitmap {
        val w = widthPx.coerceIn(140, 380)
        val h = heightPx.coerceIn(58, 380)
        val angle = effectiveLightAngle(cfg.lightAngleDeg, snapshot.songId, cfg.autoShiftLightOnTrack)
        val dark = isSurfaceDark(cfg, snapshot.isDarkMode)
        val tintArgb = resolveTintArgb(cfg, snapshot, dark)
        val secondaryTint = if (cfg.tintMode == WidgetTintMode.CUSTOM_COLOR) {
            shiftHue(cfg.customTintArgb, 32f)
        } else {
            snapshot.artSecondaryArgb
        }

        val cacheKey = buildString {
            append(w).append('x').append(h)
            append('_').append(cfg.material.ordinal)
            append('_').append(cfg.backdropMode.ordinal)
            append('_').append(cfg.tintMode.ordinal)
            append('_').append(tintArgb)
            append('_').append((cfg.tintStrength * 20).roundToInt())
            append('_').append((cfg.surfaceOpacity * 25).roundToInt())
            append('_').append((cfg.frostGrain * 20).roundToInt())
            append('_').append((cfg.depth3D * 20).roundToInt())
            append('_').append((cfg.blurIntensity * 15).roundToInt())
            append('_').append((angle / 4f).roundToInt())
            append('_').append((cfg.prismSheen * 20).roundToInt())
            append('_').append((cfg.borderWidthDp * 10).roundToInt())
            append('_').append(cfg.cornerRadiusDp)
            append('_').append(if (dark) 1 else 0)
            if (cfg.backdropMode == WidgetBackdropMode.ALBUM_BLUR) {
                append('_').append(snapshot.songId)
            }
        }
        plateCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val borderPx = (cfg.borderWidthDp * 1.15f).coerceIn(0f, 5f)
        val inset = (borderPx * 0.5f).coerceAtLeast(0.75f)
        val rect = RectF(inset, inset, w - inset, h - inset)
        val radius = (cfg.cornerRadiusDp * 1.15f).coerceIn(0f, min(w, h) * 0.49f)

        val clipPath = AndroidPath().apply {
            addRoundRect(rect, radius, radius, AndroidPath.Direction.CW)
        }

        val opacity = cfg.surfaceOpacity.coerceIn(0f, 1f)
        val tintStr = if (cfg.tintMode == WidgetTintMode.PURE_GLASS) 0f else cfg.tintStrength.coerceIn(0f, 1f)
        val depth = if (cfg.material == WidgetSurfaceMaterial.FLAT_MINIMAL) 0f else cfg.depth3D.coerceIn(0f, 1f)
        val sheen = if (cfg.material == WidgetSurfaceMaterial.FLAT_MINIMAL) 0f else cfg.prismSheen.coerceIn(0f, 1f)
        val grain = if (cfg.material == WidgetSurfaceMaterial.FLAT_MINIMAL) 0f else cfg.frostGrain.coerceIn(0f, 1f)

        val rad = angle * PI / 180.0
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Optional Real Blurred Album Art Backdrop
        if (cfg.backdropMode == WidgetBackdropMode.ALBUM_BLUR && artBitmap != null && !artBitmap.isRecycled) {
            val blurred = getBlurredAlbumArt(artBitmap, snapshot.songId, cfg.blurIntensity)
            val artAlpha = ((0.35f + opacity * 0.65f) * 255f).roundToInt().coerceIn(30, 255)
            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = artAlpha
            }
            // Center-crop blurred bitmap into widget aspect ratio so it never squishes
            val scale = max(w.toFloat() / blurred.width.toFloat(), h.toFloat() / blurred.height.toFloat())
            val drawW = blurred.width * scale
            val drawH = blurred.height * scale
            val dst = RectF((w - drawW) / 2f, (h - drawH) / 2f, (w + drawW) / 2f, (h + drawH) / 2f)
            canvas.drawBitmap(blurred, null, dst, artPaint)
        }

        // 2. Base Material Fill (Flat / Frosted Dialog / Liquid / 3D / Smart Card / Ceramic / Obsidian)
        val neutralTop = when (cfg.material) {
            WidgetSurfaceMaterial.CERAMIC_LIGHT -> 0xFFFFFBF7.toInt()
            WidgetSurfaceMaterial.FROSTED_ICE -> if (dark) 0xFF142033.toInt() else 0xFFF4F8FC.toInt()
            WidgetSurfaceMaterial.FROSTED_DIALOG -> if (dark) 0xFF0F172A.toInt() else 0xFFF8FAFC.toInt()
            WidgetSurfaceMaterial.OBSIDIAN_DARK -> 0xFF070A12.toInt()
            WidgetSurfaceMaterial.SMART_CARD -> if (dark) 0xFF111827.toInt() else 0xFFF5F7FB.toInt()
            WidgetSurfaceMaterial.FLAT_MINIMAL -> if (dark) 0xFF12161F.toInt() else 0xFFF8FAFC.toInt()
            else -> if (dark) 0xFF0E172A.toInt() else 0xFFF8FAFC.toInt()
        }
        val neutralBot = when (cfg.material) {
            WidgetSurfaceMaterial.CERAMIC_LIGHT -> 0xFFF1ECE6.toInt()
            WidgetSurfaceMaterial.OBSIDIAN_DARK -> 0xFF020409.toInt()
            WidgetSurfaceMaterial.FLAT_MINIMAL -> neutralTop
            else -> if (dark) 0xFF060A14.toInt() else 0xFFE6ECF5.toInt()
        }

        val blendedTop = if (tintStr > 0.01f) {
            val factor = when (cfg.material) {
                WidgetSurfaceMaterial.SMART_CARD -> (0.34f + tintStr * 0.48f).coerceAtMost(0.84f)
                WidgetSurfaceMaterial.CERAMIC_LIGHT -> tintStr * 0.24f
                else -> tintStr * 0.56f
            }
            blendColors(neutralTop, tintArgb, factor)
        } else neutralTop

        val blendedBot = if (tintStr > 0.01f) {
            val factor = when (cfg.material) {
                WidgetSurfaceMaterial.SMART_CARD -> (0.24f + tintStr * 0.36f).coerceAtMost(0.70f)
                WidgetSurfaceMaterial.CERAMIC_LIGHT -> tintStr * 0.16f
                else -> tintStr * 0.42f
            }
            blendColors(neutralBot, secondaryTint, factor)
        } else neutralBot

        val fillAlpha = when {
            cfg.backdropMode == WidgetBackdropMode.ALBUM_BLUR -> (0.22f + opacity * 0.54f).coerceIn(0.14f, 0.80f)
            cfg.material == WidgetSurfaceMaterial.CERAMIC_LIGHT -> (0.18f + opacity * 0.80f).coerceIn(0.06f, 0.98f)
            else -> opacity.coerceIn(0.02f, 0.98f)
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w * (0.5f - cosA * 0.52f),
                h * (0.5f - sinA * 0.52f),
                w * (0.5f + cosA * 0.52f),
                h * (0.5f + sinA * 0.52f),
                withAlpha(blendedTop, fillAlpha),
                withAlpha(blendedBot, (fillAlpha + 0.05f).coerceAtMost(0.99f)),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        // 3. Smart Card Signature Luminous Corner Bloom & Layered Tonal Glow (Matches SearchScreen Smart Collection Cards)
        if (cfg.material == WidgetSurfaceMaterial.SMART_CARD) {
            val bloomColor = if (cfg.tintMode == WidgetTintMode.PURE_GLASS) snapshot.accentArgb else tintArgb
            val bloomR = max(w, h) * 0.78f
            val bloomX = w * (0.18f + (0.5f - cosA * 0.35f) * 0.35f)
            val bloomY = h * (0.16f + (0.5f - sinA * 0.35f) * 0.35f)
            val smartBloom = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    bloomX, bloomY, bloomR,
                    intArrayOf(
                        withAlpha(brightenColor(bloomColor, 1.32f), (0.36f + tintStr * 0.28f).coerceAtMost(0.68f)),
                        withAlpha(bloomColor, 0.18f),
                        AndroidColor.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.50f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(bloomX, bloomY, bloomR, smartBloom)
        }

        // 4. Optional Ambient Bokeh Orbs (Light-angle reactive)
        if (cfg.backdropMode == WidgetBackdropMode.AURA_ORBS && cfg.material != WidgetSurfaceMaterial.FLAT_MINIMAL) {
            val orbStrength = ((0.18f + tintStr * 0.36f) * (0.45f + opacity * 0.55f)).coerceIn(0.08f, 0.55f)
            val orb1X = w * (0.50f - cosA * 0.32f)
            val orb1Y = h * (0.50f - sinA * 0.30f)
            val orb1R = max(w, h) * 0.64f
            val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    orb1X, orb1Y, orb1R,
                    intArrayOf(withAlpha(tintArgb, orbStrength), withAlpha(tintArgb, orbStrength * 0.32f), AndroidColor.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(orb1X, orb1Y, orb1R, p1)

            val orb2X = w * (0.50f + cosA * 0.34f)
            val orb2Y = h * (0.50f + sinA * 0.30f)
            val orb2R = max(w, h) * 0.56f
            val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    orb2X, orb2Y, orb2R,
                    intArrayOf(withAlpha(secondaryTint, orbStrength * 0.80f), AndroidColor.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(orb2X, orb2Y, orb2R, p2)
        }

        // 5. Directional Specular Light Bounce + 3D Sculpted Convex Highlight & Inner Shadow
        if (cfg.material != WidgetSurfaceMaterial.FLAT_MINIMAL && (depth > 0.03f || sheen > 0.03f)) {
            val sheenAlpha = when (cfg.material) {
                WidgetSurfaceMaterial.GLASS_3D -> 0.28f + depth * 0.24f
                WidgetSurfaceMaterial.LIQUID_GLASS -> 0.22f + sheen * 0.18f
                WidgetSurfaceMaterial.FROSTED_DIALOG -> 0.12f + depth * 0.10f
                else -> 0.16f + depth * 0.14f
            }.coerceAtMost(0.56f)

            val specularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    w * (0.5f - cosA * 0.65f),
                    h * (0.5f - sinA * 0.65f),
                    w * (0.5f + cosA * 0.65f),
                    h * (0.5f + sinA * 0.65f),
                    intArrayOf(
                        withAlpha(AndroidColor.WHITE, sheenAlpha),
                        withAlpha(AndroidColor.WHITE, sheenAlpha * 0.28f),
                        AndroidColor.TRANSPARENT,
                        withAlpha(AndroidColor.WHITE, sheenAlpha * 0.14f),
                        withAlpha(AndroidColor.BLACK, if (dark) depth * 0.28f else depth * 0.10f)
                    ),
                    floatArrayOf(0f, 0.22f, 0.50f, 0.76f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, specularPaint)

            // Signature 3D Sculpted Glass: upper dome reflection + recessed lower lip shadow
            if (cfg.material == WidgetSurfaceMaterial.GLASS_3D || depth >= 0.45f) {
                val domeAlpha = (depth * (if (cfg.material == WidgetSurfaceMaterial.GLASS_3D) 0.34f else 0.16f)).coerceAtMost(0.38f)
                val domeRect = RectF(-w * 0.15f, -h * 0.58f, w * 1.15f, h * 0.44f)
                val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h * 0.46f,
                        withAlpha(AndroidColor.WHITE, domeAlpha),
                        AndroidColor.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawOval(domeRect, domePaint)

                // Recessed inner bottom bevel shadow for true 3D thickness
                val shadowStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = 3.5f + depth * 3.5f
                    shader = LinearGradient(
                        w * (0.5f - cosA * 0.5f),
                        h * (0.5f - sinA * 0.5f),
                        w * (0.5f + cosA * 0.5f),
                        h * (0.5f + sinA * 0.5f),
                        intArrayOf(
                            withAlpha(AndroidColor.WHITE, depth * 0.32f),
                            AndroidColor.TRANSPARENT,
                            withAlpha(AndroidColor.BLACK, depth * (if (dark) 0.42f else 0.18f))
                        ),
                        floatArrayOf(0f, 0.48f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                val innerBevel = RectF(rect.left + 2.5f, rect.top + 2.5f, rect.right - 2.5f, rect.bottom - 2.5f)
                canvas.drawRoundRect(innerBevel, (radius - 2f).coerceAtLeast(0f), (radius - 2f).coerceAtLeast(0f), shadowStroke)
            }
        }

        // 6. Tactile Frosted Glass Micro-Grain Diffusion (Matches Melovish Frosted Dialogs)
        if (grain > 0.04f) {
            val gAlpha = (grain * (if (cfg.material == WidgetSurfaceMaterial.FROSTED_DIALOG || cfg.material == WidgetSurfaceMaterial.FROSTED_ICE) 0.08f else 0.045f))
                .coerceIn(0.01f, 0.09f)
            val grainPaint = Paint().apply {
                color = withAlpha(if (dark) AndroidColor.WHITE else 0xFF0F172A.toInt(), gAlpha)
            }
            var seed = 4099
            val count = ((w * h) / 180).coerceIn(100, 520)
            for (i in 0 until count) {
                seed = (seed * 1103515245 + 12345) and 0x7fffffff
                val gx = (seed % w).toFloat()
                seed = (seed * 1103515245 + 12345) and 0x7fffffff
                val gy = (seed % h).toFloat()
                canvas.drawPoint(gx, gy, grainPaint)
            }
        }

        // 7. Prismatic Chromatic Dispersion Rim
        if (sheen > 0.08f && cfg.material != WidgetSurfaceMaterial.FLAT_MINIMAL) {
            val pAlpha = (sheen * (if (dark) 0.44f else 0.30f)).coerceIn(0.04f, 0.48f)
            val sweepColors = intArrayOf(
                withAlpha(0xFF7DD3FC.toInt(), pAlpha),
                withAlpha(AndroidColor.WHITE, pAlpha * 1.15f),
                withAlpha(0xFFFDBA74.toInt(), pAlpha * 0.90f),
                AndroidColor.TRANSPARENT,
                withAlpha(0xFFC084FC.toInt(), pAlpha * 0.88f),
                withAlpha(AndroidColor.WHITE, pAlpha * 0.80f),
                withAlpha(0xFF7DD3FC.toInt(), pAlpha)
            )
            val sweep = SweepGradient(w * 0.5f, h * 0.5f, sweepColors, null)
            val mat = Matrix().apply { postRotate(angle, w * 0.5f, h * 0.5f) }
            sweep.setLocalMatrix(mat)
            val prismPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 5.5f
                shader = sweep
            }
            val innerRect = RectF(rect.left + 2f, rect.top + 2f, rect.right - 2f, rect.bottom - 2f)
            canvas.drawRoundRect(innerRect, (radius - 2f).coerceAtLeast(0f), (radius - 2f).coerceAtLeast(0f), prismPaint)
        }

        canvas.restore()

        // 8. Razor-Sharp Outer Bevel Border (0dp–3dp controllable)
        if (borderPx > 0.2f) {
            val rimAlpha = if (cfg.material == WidgetSurfaceMaterial.FLAT_MINIMAL) {
                if (dark) 0.18f else 0.16f
            } else {
                (0.45f + max(sheen, depth) * 0.45f).coerceIn(0.35f, 0.94f)
            }
            val rimShadow = if (dark) 0.14f else 0.24f
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = borderPx
                if (cfg.material == WidgetSurfaceMaterial.FLAT_MINIMAL) {
                    color = withAlpha(if (dark) AndroidColor.WHITE else 0xFF0F172A.toInt(), rimAlpha)
                } else {
                    shader = LinearGradient(
                        w * (0.5f - cosA * 0.55f),
                        h * (0.5f - sinA * 0.55f),
                        w * (0.5f + cosA * 0.55f),
                        h * (0.5f + sinA * 0.55f),
                        intArrayOf(
                            withAlpha(AndroidColor.WHITE, rimAlpha),
                            withAlpha(if (sheen > 0.25f) 0xFFBAE6FD.toInt() else AndroidColor.WHITE, rimAlpha * 0.55f),
                            withAlpha(AndroidColor.WHITE, rimShadow),
                            withAlpha(if (sheen > 0.35f) 0xFFFDE68A.toInt() else AndroidColor.WHITE, rimAlpha * 0.62f)
                        ),
                        floatArrayOf(0f, 0.32f, 0.68f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
            }
            canvas.drawRoundRect(rect, radius, radius, rimPaint)
        }

        plateCache.put(cacheKey, bmp)
        return bmp
    }

    /**
     * Renders crisp, high-contrast vector buttons for all 5 Modern Button Sets.
     */
    fun renderVectorIcon(
        glyph: WidgetVectorGlyph,
        tintArgb: Int,
        sizePx: Int = 64,
        buttonStyle: WidgetButtonStyle = WidgetButtonStyle.LIQUID_RING,
        isHeroPlay: Boolean = false,
        bgArgb: Int? = null,
        ringStrokeArgb: Int? = null,
        glowArgb: Int? = null
    ): Bitmap {
        val s = sizePx.coerceIn(40, 108)
        val cacheKey = "${glyph.ordinal}_${tintArgb}_${s}_${buttonStyle.ordinal}_${isHeroPlay}_${bgArgb}_${ringStrokeArgb}_${glowArgb}"
        iconCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }

        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val cx = s * 0.5f
        val cy = s * 0.5f

        if (glowArgb != null) {
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, s * 0.50f,
                    intArrayOf(withAlpha(glowArgb, if (buttonStyle == WidgetButtonStyle.NEON_GLOW) 0.66f else 0.44f), AndroidColor.TRANSPARENT),
                    floatArrayOf(0.20f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawCircle(cx, cy, s * 0.50f, gp)
        }

        val hasContainer = bgArgb != null || ringStrokeArgb != null
        val btnR = s * 0.42f
        val containerRect = RectF(cx - btnR, cy - btnR, cx + btnR, cy + btnR)
        val squircleRadius = s * 0.25f

        if (bgArgb != null && !(isHeroPlay && buttonStyle == WidgetButtonStyle.MINIMAL_GLASS)) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bgArgb
                this.style = Paint.Style.FILL
            }
            if (isHeroPlay && buttonStyle == WidgetButtonStyle.CERAMIC_SQUIRCLE) {
                c.drawRoundRect(containerRect, squircleRadius, squircleRadius, bp)
            } else if (isHeroPlay && buttonStyle == WidgetButtonStyle.SOLID_CAPSULE) {
                val capRect = RectF(s * 0.05f, cy - s * 0.36f, s * 0.95f, cy + s * 0.36f)
                c.drawRoundRect(capRect, s * 0.36f, s * 0.36f, bp)
            } else {
                c.drawCircle(cx, cy, btnR, bp)
            }
        }

        if (ringStrokeArgb != null && !(isHeroPlay && buttonStyle == WidgetButtonStyle.MINIMAL_GLASS)) {
            val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ringStrokeArgb
                this.style = Paint.Style.STROKE
                strokeWidth = s * (if (buttonStyle == WidgetButtonStyle.LIQUID_RING || buttonStyle == WidgetButtonStyle.NEON_GLOW) 0.044f else 0.032f)
            }
            if (isHeroPlay && buttonStyle == WidgetButtonStyle.CERAMIC_SQUIRCLE) {
                c.drawRoundRect(containerRect, squircleRadius, squircleRadius, rp)
            } else if (isHeroPlay && buttonStyle == WidgetButtonStyle.SOLID_CAPSULE) {
                val capRect = RectF(s * 0.05f, cy - s * 0.36f, s * 0.95f, cy + s * 0.36f)
                c.drawRoundRect(capRect, s * 0.36f, s * 0.36f, rp)
            } else {
                c.drawCircle(cx, cy, btnR, rp)
            }
        }

        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintArgb
            this.style = Paint.Style.FILL
        }
        val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintArgb
            this.style = Paint.Style.STROKE
            strokeWidth = s * 0.088f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val glyphScale = when {
            isHeroPlay && buttonStyle == WidgetButtonStyle.MINIMAL_GLASS -> 0.72f
            hasContainer -> 0.48f
            else -> 0.66f
        }
        val w = s * glyphScale
        val h = s * glyphScale
        val left = cx - w * 0.5f
        val top = cy - h * 0.5f

        when (glyph) {
            WidgetVectorGlyph.PLAY -> {
                val p = AndroidPath().apply {
                    moveTo(left + w * 0.22f, top + h * 0.10f)
                    lineTo(left + w * 0.90f, top + h * 0.50f)
                    lineTo(left + w * 0.22f, top + h * 0.90f)
                    close()
                }
                c.drawPath(p, fillP)
            }
            WidgetVectorGlyph.PAUSE -> {
                val barW = w * 0.25f
                val r = barW * 0.45f
                c.drawRoundRect(RectF(left + w * 0.17f, top + h * 0.13f, left + w * 0.17f + barW, top + h * 0.87f), r, r, fillP)
                c.drawRoundRect(RectF(left + w * 0.83f - barW, top + h * 0.13f, left + w * 0.83f, top + h * 0.87f), r, r, fillP)
            }
            WidgetVectorGlyph.PREV -> {
                if (buttonStyle == WidgetButtonStyle.SOLID_CAPSULE || buttonStyle == WidgetButtonStyle.CERAMIC_SQUIRCLE) {
                    val barW = w * 0.15f
                    c.drawRoundRect(RectF(left + w * 0.12f, top + h * 0.18f, left + w * 0.12f + barW, top + h * 0.82f), barW / 2f, barW / 2f, fillP)
                    val tri = AndroidPath().apply {
                        moveTo(left + w * 0.86f, top + h * 0.16f)
                        lineTo(left + w * 0.30f, top + h * 0.50f)
                        lineTo(left + w * 0.86f, top + h * 0.84f)
                        close()
                    }
                    c.drawPath(tri, fillP)
                } else {
                    val t1 = AndroidPath().apply {
                        moveTo(left + w * 0.52f, top + h * 0.16f)
                        lineTo(left + w * 0.08f, top + h * 0.50f)
                        lineTo(left + w * 0.52f, top + h * 0.84f)
                        close()
                    }
                    val t2 = AndroidPath().apply {
                        moveTo(left + w * 0.92f, top + h * 0.16f)
                        lineTo(left + w * 0.48f, top + h * 0.50f)
                        lineTo(left + w * 0.92f, top + h * 0.84f)
                        close()
                    }
                    c.drawPath(t1, fillP)
                    c.drawPath(t2, fillP)
                }
            }
            WidgetVectorGlyph.NEXT -> {
                if (buttonStyle == WidgetButtonStyle.SOLID_CAPSULE || buttonStyle == WidgetButtonStyle.CERAMIC_SQUIRCLE) {
                    val barW = w * 0.15f
                    c.drawRoundRect(RectF(left + w * 0.88f - barW, top + h * 0.18f, left + w * 0.88f, top + h * 0.82f), barW / 2f, barW / 2f, fillP)
                    val tri = AndroidPath().apply {
                        moveTo(left + w * 0.14f, top + h * 0.16f)
                        lineTo(left + w * 0.70f, top + h * 0.50f)
                        lineTo(left + w * 0.14f, top + h * 0.84f)
                        close()
                    }
                    c.drawPath(tri, fillP)
                } else {
                    val t1 = AndroidPath().apply {
                        moveTo(left + w * 0.08f, top + h * 0.16f)
                        lineTo(left + w * 0.52f, top + h * 0.50f)
                        lineTo(left + w * 0.08f, top + h * 0.84f)
                        close()
                    }
                    val t2 = AndroidPath().apply {
                        moveTo(left + w * 0.48f, top + h * 0.16f)
                        lineTo(left + w * 0.92f, top + h * 0.50f)
                        lineTo(left + w * 0.48f, top + h * 0.84f)
                        close()
                    }
                    c.drawPath(t1, fillP)
                    c.drawPath(t2, fillP)
                }
            }
            WidgetVectorGlyph.HEART_ON, WidgetVectorGlyph.HEART_OFF -> {
                val hp = AndroidPath().apply {
                    moveTo(left + w * 0.50f, top + h * 0.88f)
                    cubicTo(left + w * 0.12f, top + h * 0.62f, left + w * 0.04f, top + h * 0.42f, left + w * 0.04f, top + h * 0.28f)
                    cubicTo(left + w * 0.04f, top + h * 0.12f, left + w * 0.18f, top + h * 0.06f, left + w * 0.30f, top + h * 0.06f)
                    cubicTo(left + w * 0.40f, top + h * 0.06f, left + w * 0.46f, top + h * 0.14f, left + w * 0.50f, top + h * 0.22f)
                    cubicTo(left + w * 0.54f, top + h * 0.14f, left + w * 0.60f, top + h * 0.06f, left + w * 0.70f, top + h * 0.06f)
                    cubicTo(left + w * 0.82f, top + h * 0.06f, left + w * 0.96f, top + h * 0.12f, left + w * 0.96f, top + h * 0.28f)
                    cubicTo(left + w * 0.96f, top + h * 0.42f, left + w * 0.88f, top + h * 0.62f, left + w * 0.50f, top + h * 0.88f)
                    close()
                }
                c.drawPath(hp, if (glyph == WidgetVectorGlyph.HEART_ON) fillP else strokeP)
            }
            WidgetVectorGlyph.SHUFFLE -> {
                strokeP.strokeWidth = s * 0.075f
                val p1 = AndroidPath().apply {
                    moveTo(left + w * 0.10f, top + h * 0.28f)
                    lineTo(left + w * 0.34f, top + h * 0.28f)
                    lineTo(left + w * 0.66f, top + h * 0.72f)
                    lineTo(left + w * 0.88f, top + h * 0.72f)
                }
                val p2 = AndroidPath().apply {
                    moveTo(left + w * 0.10f, top + h * 0.72f)
                    lineTo(left + w * 0.34f, top + h * 0.72f)
                    lineTo(left + w * 0.66f, top + h * 0.28f)
                    lineTo(left + w * 0.88f, top + h * 0.28f)
                }
                c.drawPath(p1, strokeP)
                c.drawPath(p2, strokeP)
                c.drawLine(left + w * 0.76f, top + h * 0.16f, left + w * 0.90f, top + h * 0.28f, strokeP)
                c.drawLine(left + w * 0.76f, top + h * 0.40f, left + w * 0.90f, top + h * 0.28f, strokeP)
                c.drawLine(left + w * 0.76f, top + h * 0.60f, left + w * 0.90f, top + h * 0.72f, strokeP)
                c.drawLine(left + w * 0.76f, top + h * 0.84f, left + w * 0.90f, top + h * 0.72f, strokeP)
            }
            WidgetVectorGlyph.REPEAT, WidgetVectorGlyph.REPEAT_ONE -> {
                strokeP.strokeWidth = s * 0.075f
                val p1 = AndroidPath().apply {
                    moveTo(left + w * 0.18f, top + h * 0.52f)
                    lineTo(left + w * 0.18f, top + h * 0.28f)
                    lineTo(left + w * 0.82f, top + h * 0.28f)
                }
                val p2 = AndroidPath().apply {
                    moveTo(left + w * 0.82f, top + h * 0.48f)
                    lineTo(left + w * 0.82f, top + h * 0.72f)
                    lineTo(left + w * 0.18f, top + h * 0.72f)
                }
                c.drawPath(p1, strokeP)
                c.drawPath(p2, strokeP)
                c.drawLine(left + w * 0.70f, top + h * 0.16f, left + w * 0.85f, top + h * 0.28f, strokeP)
                c.drawLine(left + w * 0.70f, top + h * 0.40f, left + w * 0.85f, top + h * 0.28f, strokeP)
                c.drawLine(left + w * 0.30f, top + h * 0.60f, left + w * 0.15f, top + h * 0.72f, strokeP)
                c.drawLine(left + w * 0.30f, top + h * 0.84f, left + w * 0.15f, top + h * 0.72f, strokeP)
                if (glyph == WidgetVectorGlyph.REPEAT_ONE) {
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = tintArgb
                        textSize = h * 0.38f
                        textAlign = Paint.Align.CENTER
                        isFakeBoldText = true
                    }
                    c.drawText("1", cx, cy + h * 0.14f, tp)
                }
            }
            WidgetVectorGlyph.WAVE_BADGE -> {
                val heights = floatArrayOf(0.28f, 0.64f, 0.94f, 0.54f, 0.32f)
                val barW = w * 0.11f
                val gap = (w - barW * heights.size) / (heights.size - 1)
                for (i in heights.indices) {
                    val bh = h * heights[i]
                    val bx = left + i * (barW + gap)
                    c.drawRoundRect(RectF(bx, cy - bh / 2f, bx + barW, cy + bh / 2f), barW / 2f, barW / 2f, fillP)
                }
            }
            WidgetVectorGlyph.VOL_DOWN -> {
                strokeP.strokeWidth = s * 0.088f
                c.drawLine(left + w * 0.20f, cy, left + w * 0.80f, cy, strokeP)
            }
            WidgetVectorGlyph.VOL_UP -> {
                strokeP.strokeWidth = s * 0.088f
                c.drawLine(left + w * 0.20f, cy, left + w * 0.80f, cy, strokeP)
                c.drawLine(cx, top + h * 0.20f, cx, top + h * 0.80f, strokeP)
            }
            WidgetVectorGlyph.AUDIO_OUTPUT -> {
                strokeP.strokeWidth = s * 0.075f
                c.drawArc(RectF(left + w * 0.12f, top + h * 0.12f, left + w * 0.88f, top + h * 0.88f), 145f, 250f, false, strokeP)
                c.drawArc(RectF(left + w * 0.28f, top + h * 0.28f, left + w * 0.72f, top + h * 0.72f), 150f, 240f, false, strokeP)
                val tri = AndroidPath().apply {
                    moveTo(cx, top + h * 0.56f)
                    lineTo(left + w * 0.32f, top + h * 0.88f)
                    lineTo(left + w * 0.68f, top + h * 0.88f)
                    close()
                }
                c.drawPath(tri, fillP)
            }
        }
        iconCache.put(cacheKey, bmp)
        return bmp
    }

    fun renderProgressBar(
        progressStyle: WidgetProgressStyle,
        fraction: Float,
        accentArgb: Int,
        trackArgb: Int,
        isDark: Boolean,
        widthPx: Int = 260,
        heightPx: Int = 26,
        seed: Long = 42L
    ): Bitmap {
        val w = widthPx.coerceIn(140, 320)
        val h = heightPx.coerceIn(14, 36)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val frac = fraction.coerceIn(0f, 1f)
        val cy = h * 0.5f

        when (progressStyle) {
            WidgetProgressStyle.WAVEFORM_BARS -> {
                val count = 34
                val gap = 3.2f
                val barW = ((w - gap * (count - 1)) / count).coerceAtLeast(2.4f)
                val filledCount = (frac * count).roundToInt()
                val activeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentArgb }
                val inactiveP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackArgb }

                var s = abs(seed * 31L + 7L).toInt()
                for (i in 0 until count) {
                    s = (s * 1103515245 + 12345) and 0x7fffffff
                    val amp = 0.24f + ((s % 76) / 100f)
                    val bh = (h * 0.88f * amp).coerceAtLeast(4f)
                    val x = i * (barW + gap)
                    c.drawRoundRect(
                        RectF(x, cy - bh / 2f, x + barW, cy + bh / 2f),
                        barW / 2f, barW / 2f,
                        if (i <= filledCount) activeP else inactiveP
                    )
                }
            }
            WidgetProgressStyle.GLASS_ORB -> {
                val padX = h * 0.44f
                val trackH = (h * 0.26f).coerceIn(5f, 8f)
                val usableW = (w - padX * 2f).coerceAtLeast(10f)
                val orbX = padX + usableW * frac

                val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackArgb }
                c.drawRoundRect(RectF(padX, cy - trackH / 2f, w - padX, cy + trackH / 2f), trackH / 2f, trackH / 2f, trackP)

                val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(padX, cy, orbX.coerceAtLeast(padX + 2f), cy, withAlpha(AndroidColor.WHITE, 0.92f), accentArgb, Shader.TileMode.CLAMP)
                }
                c.drawRoundRect(RectF(padX, cy - trackH / 2f, orbX, cy + trackH / 2f), trackH / 2f, trackH / 2f, fillP)

                val orbR = h * 0.38f
                val orbBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isDark) 0xDD0F172A.toInt() else 0xF0FFFFFF.toInt()
                }
                val orbRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = 2.4f
                    color = AndroidColor.WHITE
                }
                c.drawCircle(orbX, cy, orbR, orbBg)
                c.drawCircle(orbX, cy, orbR, orbRim)
            }
            WidgetProgressStyle.SLEEK_PILL, WidgetProgressStyle.VOLUME_PILL -> {
                val padX = 4f
                val barH = (h * 0.46f).coerceIn(6f, 12f)
                val usableW = (w - padX * 2f).coerceAtLeast(10f)
                val fillEnd = padX + usableW * frac

                val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackArgb }
                c.drawRoundRect(RectF(padX, cy - barH / 2f, w - padX, cy + barH / 2f), barH / 2f, barH / 2f, trackP)

                if (fillEnd > padX + 2f) {
                    val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(padX, cy, fillEnd, cy, accentArgb, withAlpha(AndroidColor.WHITE, 0.94f), Shader.TileMode.CLAMP)
                    }
                    c.drawRoundRect(RectF(padX, cy - barH / 2f, fillEnd, cy + barH / 2f), barH / 2f, barH / 2f, fillP)
                }
            }
        }
        return bmp
    }

    internal fun withAlpha(argb: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (argb and 0x00FFFFFF)
    }

    private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val inv = 1f - r
        val red = (AndroidColor.red(c1) * inv + AndroidColor.red(c2) * r).roundToInt().coerceIn(0, 255)
        val green = (AndroidColor.green(c1) * inv + AndroidColor.green(c2) * r).roundToInt().coerceIn(0, 255)
        val blue = (AndroidColor.blue(c1) * inv + AndroidColor.blue(c2) * r).roundToInt().coerceIn(0, 255)
        return AndroidColor.rgb(red, green, blue)
    }

    private fun brightenColor(argb: Int, mult: Float): Int {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        hsv[2] = (hsv[2] * mult).coerceIn(0.15f, 1f)
        return AndroidColor.HSVToColor(hsv)
    }

    private fun shiftHue(argb: Int, deg: Float): Int {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        hsv[0] = (hsv[0] + deg + 360f) % 360f
        return AndroidColor.HSVToColor(hsv)
    }
}

// =========================================================================
// 📌 3. REBOOT RESTORE & DIRECT IN-APP PIN RECEIVERS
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
            val pending = goAsync()
            MelovishWidgetStore.onDeviceBootRestore(appCtx) {
                try { pending.finish() } catch (_: Exception) {}
            }
        }
    }
}

@UnstableApi
class MelovishWidgetPinnedReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_WIDGET_PINNED = "com.melovish.player.ACTION_WIDGET_PINNED"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        val appCtx = context?.applicationContext ?: return
        val newWidgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val pending = goAsync()
        MelovishWidgetStore.bindPinnedDraftToWidgetId(appCtx, newWidgetId) {
            try { pending.finish() } catch (_: Exception) {}
        }
    }
}

// =========================================================================
// 📌 4. REACTIVE GLANCE STORE + PER-WIDGET ID CONFIG + DIRECT HOME PINNING
// =========================================================================

@UnstableApi
object MelovishWidgetStore {
    private const val PREFS_NAME = "melovish_widgets_v3"
    private const val ART_FILE_NAME = "melovish_widget_art_v3.jpg"

    // Reactive Glance state keys — bumping KEY_REV guarantees instant Compose recomposition on Launcher!
    internal val KEY_GLANCE_REV = longPreferencesKey("melovish_glance_rev")
    internal val KEY_GLANCE_PLAYING = booleanPreferencesKey("melovish_glance_playing")
    internal val KEY_GLANCE_FAV = booleanPreferencesKey("melovish_glance_fav")

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException && BuildConfig.DEBUG) {
            throwable.printStackTrace()
        }
    }
    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var syncJob: Job? = null
    @Volatile private var lastArtSongId: Long = -999L
    @Volatile private var lastPrimaryArgb: Int = 0xFF1E293B.toInt()
    @Volatile private var lastSecondaryArgb: Int = 0xFF334155.toInt()
    @Volatile private var lastGlowArgb: Int = 0xFF00B4D8.toInt()

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // ---- Starter Templates (Bold, Full-Coverage, Zero Dead Space) ----

    fun templateConfig(template: WidgetTemplateStyle, appWidgetId: Int = -1): WidgetInstanceConfig {
        return when (template) {
            WidgetTemplateStyle.EDGE_CARD -> WidgetInstanceConfig(
                appWidgetId = appWidgetId,
                label = "Edge Art Card",
                template = WidgetTemplateStyle.EDGE_CARD,
                material = WidgetSurfaceMaterial.LIQUID_GLASS,
                backdropMode = WidgetBackdropMode.AURA_ORBS,
                tintMode = WidgetTintMode.ALBUM_AURA,
                buttonStyle = WidgetButtonStyle.LIQUID_RING,
                progressStyle = WidgetProgressStyle.GLASS_ORB,
                surfaceOpacity = 0.56f,
                frostGrain = 0.35f,
                depth3D = 0.72f,
                lightAngleDeg = 132f,
                prismSheen = 0.76f,
                cornerRadiusDp = 26,
                innerPaddingDp = 10,
                artSizeDp = 112,
                artCornerPercent = 20,
                titleFontSp = 18,
                artistFontSp = 13,
                playBtnSizeDp = 52,
                actionIconSizeDp = 34,
                controlSpacingDp = 8,
                progressThicknessDp = 16,
                showFavorite = true,
                showShuffleRepeat = true,
                showOutputPill = false,
                showSourceBadge = true
            )
            WidgetTemplateStyle.LIQUID_PILL -> WidgetInstanceConfig(
                appWidgetId = appWidgetId,
                label = "Liquid Pill",
                template = WidgetTemplateStyle.LIQUID_PILL,
                material = WidgetSurfaceMaterial.GLASS_3D,
                backdropMode = WidgetBackdropMode.AURA_ORBS,
                tintMode = WidgetTintMode.ALBUM_AURA,
                buttonStyle = WidgetButtonStyle.SOLID_CAPSULE,
                progressStyle = WidgetProgressStyle.SLEEK_PILL,
                surfaceOpacity = 0.50f,
                frostGrain = 0.30f,
                depth3D = 0.80f,
                lightAngleDeg = 48f,
                prismSheen = 0.82f,
                cornerRadiusDp = 34,
                innerPaddingDp = 8,
                artSizeDp = 56,
                artCornerPercent = 50,
                titleFontSp = 16,
                artistFontSp = 12,
                playBtnSizeDp = 46,
                actionIconSizeDp = 32,
                controlSpacingDp = 6,
                progressThicknessDp = 12,
                showProgressBar = false,
                showTimestamps = false,
                showFavorite = false,
                showShuffleRepeat = false,
                showSourceBadge = false
            )
            WidgetTemplateStyle.HERO_POSTER -> WidgetInstanceConfig(
                appWidgetId = appWidgetId,
                label = "Hero Poster",
                template = WidgetTemplateStyle.HERO_POSTER,
                material = WidgetSurfaceMaterial.FROSTED_DIALOG,
                backdropMode = WidgetBackdropMode.ALBUM_BLUR,
                tintMode = WidgetTintMode.ALBUM_AURA,
                buttonStyle = WidgetButtonStyle.NEON_GLOW,
                progressStyle = WidgetProgressStyle.WAVEFORM_BARS,
                surfaceOpacity = 0.58f,
                frostGrain = 0.45f,
                depth3D = 0.65f,
                blurIntensity = 0.72f,
                lightAngleDeg = 148f,
                prismSheen = 0.65f,
                cornerRadiusDp = 28,
                innerPaddingDp = 12,
                artSizeDp = 148,
                artCornerPercent = 18,
                titleFontSp = 19,
                artistFontSp = 13,
                playBtnSizeDp = 54,
                actionIconSizeDp = 36,
                controlSpacingDp = 10,
                progressThicknessDp = 20,
                showFavorite = true,
                showShuffleRepeat = true,
                showOutputPill = true,
                showMiniQueue = true
            )
            WidgetTemplateStyle.FULL_BLEED_AURA -> WidgetInstanceConfig(
                appWidgetId = appWidgetId,
                label = "Full-Bleed Aura",
                template = WidgetTemplateStyle.FULL_BLEED_AURA,
                material = WidgetSurfaceMaterial.FROSTED_DIALOG,
                backdropMode = WidgetBackdropMode.ALBUM_BLUR,
                tintMode = WidgetTintMode.PURE_GLASS,
                buttonStyle = WidgetButtonStyle.MINIMAL_GLASS,
                progressStyle = WidgetProgressStyle.GLASS_ORB,
                textColorMode = 1,
                surfaceOpacity = 0.44f,
                frostGrain = 0.35f,
                depth3D = 0.55f,
                blurIntensity = 0.78f,
                lightAngleDeg = 120f,
                prismSheen = 0.55f,
                cornerRadiusDp = 26,
                innerPaddingDp = 14,
                artSizeDp = 64,
                artCornerPercent = 24,
                titleFontSp = 21,
                artistFontSp = 14,
                playBtnSizeDp = 58,
                actionIconSizeDp = 38,
                controlSpacingDp = 12,
                progressThicknessDp = 16,
                showAlbumArt = false,
                showFavorite = true,
                showShuffleRepeat = true
            )
            WidgetTemplateStyle.SMART_COLLECTION -> WidgetInstanceConfig(
                appWidgetId = appWidgetId,
                label = "Smart Card",
                template = WidgetTemplateStyle.SMART_COLLECTION,
                material = WidgetSurfaceMaterial.SMART_CARD,
                backdropMode = WidgetBackdropMode.AURA_ORBS,
                tintMode = WidgetTintMode.APP_ACCENT,
                tintStrength = 0.78f,
                buttonStyle = WidgetButtonStyle.CERAMIC_SQUIRCLE,
                progressStyle = WidgetProgressStyle.WAVEFORM_BARS,
                surfaceOpacity = 0.86f,
                frostGrain = 0.25f,
                depth3D = 0.72f,
                lightAngleDeg = 135f,
                prismSheen = 0.62f,
                cornerRadiusDp = 26,
                innerPaddingDp = 12,
                artSizeDp = 96,
                artCornerPercent = 22,
                titleFontSp = 19,
                artistFontSp = 13,
                playBtnSizeDp = 52,
                actionIconSizeDp = 34,
                controlSpacingDp = 10,
                progressThicknessDp = 20,
                showFavorite = true,
                showShuffleRepeat = true,
                showSourceBadge = true
            )
        }
    }

    // ---- Per-Widget Instance CRUD ----

    fun loadWidgetConfig(context: Context, appWidgetId: Int, fallbackTemplate: WidgetTemplateStyle = WidgetTemplateStyle.EDGE_CARD): WidgetInstanceConfig {
        val p = prefs(context)
        if (appWidgetId > 0) {
            val raw = p.getString("wcfg_$appWidgetId", null)
            if (!raw.isNullOrBlank()) {
                return deserializeConfig(raw, appWidgetId, fallbackTemplate)
            }
            // If a newly pinned widget doesn't have its config bound yet, inherit recent pending pin draft (within 20s)
            val draftTs = p.getLong("pending_pin_ts", 0L)
            val draftRaw = p.getString("pending_pin_cfg", null)
            if (!draftRaw.isNullOrBlank() && System.currentTimeMillis() - draftTs < 20_000L) {
                val inherited = deserializeConfig(draftRaw, appWidgetId, fallbackTemplate)
                p.edit().putString("wcfg_$appWidgetId", serializeConfig(inherited)).remove("pending_pin_cfg").remove("pending_pin_ts").apply()
                return inherited
            }
        }
        return templateConfig(fallbackTemplate, appWidgetId)
    }

    fun saveWidgetConfig(context: Context, config: WidgetInstanceConfig) {
        val appCtx = context.applicationContext
        if (config.appWidgetId > 0) {
            prefs(appCtx).edit().putString("wcfg_${config.appWidgetId}", serializeConfig(config)).apply()
            requestSingleWidgetRefresh(appCtx, config.appWidgetId)
        } else {
            prefs(appCtx).edit().putString("studio_draft_cfg", serializeConfig(config)).apply()
        }
    }

    fun loadStudioDraft(context: Context): WidgetInstanceConfig {
        val raw = prefs(context).getString("studio_draft_cfg", null)
        return if (!raw.isNullOrBlank()) deserializeConfig(raw, -1, WidgetTemplateStyle.EDGE_CARD)
        else templateConfig(WidgetTemplateStyle.EDGE_CARD, -1)
    }

    fun deleteWidgetConfig(context: Context, appWidgetId: Int) {
        if (appWidgetId <= 0) return
        prefs(context).edit().remove("wcfg_$appWidgetId").apply()
    }

    fun listPlacedWidgets(context: Context): List<PlacedWidgetInfo> {
        val appCtx = context.applicationContext
        val awm = AppWidgetManager.getInstance(appCtx)
        val result = ArrayList<PlacedWidgetInfo>()
        val providers = listOf(
            Triple(MelovishWidget4x1Receiver::class.java, "4×1 Bar", WidgetTemplateStyle.LIQUID_PILL),
            Triple(MelovishWidget4x2Receiver::class.java, "4×2 Card", WidgetTemplateStyle.EDGE_CARD),
            Triple(MelovishWidget4x4Receiver::class.java, "4×4 Poster", WidgetTemplateStyle.HERO_POSTER),
            Triple(MelovishWidgetCustomReceiver::class.java, "Custom", WidgetTemplateStyle.SMART_COLLECTION)
        )
        for ((cls, label, defTpl) in providers) {
            val ids = try { awm.getAppWidgetIds(ComponentName(appCtx, cls)) } catch (_: Exception) { intArrayOf() }
            for (wid in ids) {
                result.add(PlacedWidgetInfo(wid, label, loadWidgetConfig(appCtx, wid, defTpl)))
            }
        }
        return result
    }

    /**
     * Direct "Place on Home Screen" pinning from inside Melovish.
     */
    fun requestPinWidgetToHomeScreen(
        context: Context,
        draftConfig: WidgetInstanceConfig,
        targetSize: WidgetPinTargetSize
    ): Boolean {
        val appCtx = context.applicationContext
        val awm = AppWidgetManager.getInstance(appCtx)
        if (!awm.isRequestPinAppWidgetSupported) {
            Toast.makeText(context, "Your launcher doesn't support direct pinning — add Melovish from Home Screen widgets.", Toast.LENGTH_LONG).show()
            return false
        }

        val receiverClass = when (targetSize) {
            WidgetPinTargetSize.SIZE_4X1 -> MelovishWidget4x1Receiver::class.java
            WidgetPinTargetSize.SIZE_4X2 -> MelovishWidget4x2Receiver::class.java
            WidgetPinTargetSize.SIZE_4X4 -> MelovishWidget4x4Receiver::class.java
            WidgetPinTargetSize.SIZE_CUSTOM -> MelovishWidgetCustomReceiver::class.java
        }

        prefs(appCtx).edit()
            .putString("pending_pin_cfg", serializeConfig(draftConfig))
            .putLong("pending_pin_ts", System.currentTimeMillis())
            .apply()

        val callbackIntent = Intent(appCtx, MelovishWidgetPinnedReceiver::class.java).apply {
            action = MelovishWidgetPinnedReceiver.ACTION_WIDGET_PINNED
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val successCallback = PendingIntent.getBroadcast(appCtx, (System.currentTimeMillis() and 0x7FFF).toInt(), callbackIntent, flags)
        return try {
            awm.requestPinAppWidget(ComponentName(appCtx, receiverClass), null, successCallback)
        } catch (_: Exception) {
            false
        }
    }

    internal fun bindPinnedDraftToWidgetId(context: Context, newWidgetId: Int, onDone: () -> Unit) {
        val appCtx = context.applicationContext
        widgetScope.launch {
            try {
                if (newWidgetId > 0) {
                    val p = prefs(appCtx)
                    val draftRaw = p.getString("pending_pin_cfg", null)
                    if (!draftRaw.isNullOrBlank()) {
                        val cfg = deserializeConfig(draftRaw, newWidgetId, WidgetTemplateStyle.EDGE_CARD)
                        p.edit()
                            .putString("wcfg_$newWidgetId", serializeConfig(cfg))
                            .remove("pending_pin_cfg")
                            .remove("pending_pin_ts")
                            .apply()
                    }
                    pushReactiveGlanceState(appCtx, targetAppWidgetId = newWidgetId)
                }
            } finally {
                onDone()
            }
        }
    }

    // ---- Snapshot & Reactive Glance Push ----

    fun loadSnapshot(context: Context): MelovishWidgetSnapshot {
        val p = prefs(context)
        return MelovishWidgetSnapshot(
            songId = p.getLong("snap_song_id", -1L),
            title = p.getString("snap_title", "Melovish") ?: "Melovish",
            artist = p.getString("snap_artist", "Tap play to start listening") ?: "Tap play to start listening",
            sectionName = p.getString("snap_section", "NOW PLAYING") ?: "NOW PLAYING",
            isPlaying = p.getBoolean("snap_playing", false),
            isFavorite = p.getBoolean("snap_fav", false),
            isShuffleOn = p.getBoolean("snap_shuffle", false),
            repeatMode = p.getInt("snap_repeat", Player.REPEAT_MODE_ALL),
            positionMs = p.getLong("snap_pos_ms", 0L),
            durationMs = p.getLong("snap_dur_ms", 0L),
            progressFraction = p.getFloat("snap_progress", 0f).coerceIn(0f, 1f),
            isDarkMode = p.getBoolean("snap_dark", true),
            accentArgb = p.getInt("snap_accent", 0xFF00B4D8.toInt()),
            frostedOpacity = p.getFloat("snap_frost", 0.52f).coerceIn(0.08f, 1f),
            artPrimaryArgb = p.getInt("snap_art_primary", 0xFF1E293B.toInt()),
            artSecondaryArgb = p.getInt("snap_art_secondary", 0xFF334155.toInt()),
            artGlowArgb = p.getInt("snap_art_glow", 0xFF00B4D8.toInt()),
            outputDeviceLabel = p.getString("snap_output", "Phone") ?: "Phone",
            volumeFraction = p.getFloat("snap_vol", 0.65f).coerceIn(0f, 1f),
            upNextTracks = parseTrackEntries(p.getString("snap_up_next", null)),
            favoriteTracks = parseTrackEntries(p.getString("snap_favs", null))
        )
    }

    fun loadArtBitmap(context: Context): Bitmap? {
        return try {
            val file = File(context.applicationContext.filesDir, ART_FILE_NAME)
            if (!file.exists() || file.length() <= 0L) return null
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Optimistic immediate Play/Pause or Favorite push so buttons flip instantaneously with zero lag.
     */
    suspend fun pushOptimisticState(
        context: Context,
        isPlayingOverride: Boolean? = null,
        isFavOverride: Boolean? = null
    ) {
        val appCtx = context.applicationContext
        val p = prefs(appCtx)
        val ed = p.edit()
        isPlayingOverride?.let { ed.putBoolean("snap_playing", it) }
        isFavOverride?.let { ed.putBoolean("snap_fav", it) }
        ed.apply()
        pushReactiveGlanceState(appCtx)
    }

    fun onDeviceBootRestore(context: Context, onComplete: () -> Unit) {
        val appCtx = context.applicationContext
        widgetScope.launch {
            try {
                prefs(appCtx).edit().putBoolean("snap_playing", false).apply()
                pushReactiveGlanceState(appCtx)
            } finally {
                onComplete()
            }
        }
    }

    fun syncFromManager(context: Context, manager: MusicManager) {
        val appCtx = context.applicationContext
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
                val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f)
                (am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxV).coerceIn(0f, 1f)
            } else manager.currentVolume
        } catch (_: Exception) { manager.currentVolume }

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
            .filter { manager.isSongFavorite(it.id) }
            .take(4)
            .map { WidgetTrackEntry(it.id, it.title, it.artist.ifBlank { "Unknown" }) }
            .toList()

        val cachedArt = song?.let { manager.getCachedAlbumArt(it.id) }

        syncJob?.cancel()
        syncJob = widgetScope.launch {
            delay(35L)
            var pArgb = lastPrimaryArgb
            var sArgb = lastSecondaryArgb
            var gArgb = lastGlowArgb

            if (song != null && song.id != lastArtSongId) {
                val artBmp = cachedArt ?: manager.loadAlbumArtAsync(song)
                val artFile = File(appCtx.filesDir, ART_FILE_NAME)
                if (artBmp != null && !artBmp.isRecycled) {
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
                    try { if (artFile.exists()) artFile.delete() } catch (_: Exception) {}
                }
                lastArtSongId = song.id
                MelovishGlassPlateRenderer.clearArtCaches()
            }

            val editor = prefs(appCtx).edit()
                .putBoolean("snap_playing", isPlaying)
                .putBoolean("snap_shuffle", isShuffle)
                .putInt("snap_repeat", repeatMode)
                .putBoolean("snap_dark", isDark)
                .putInt("snap_accent", accentArgb)
                .putFloat("snap_frost", frostedOpacity)
                .putString("snap_output", outputLabel)
                .putFloat("snap_vol", volFrac)
                .putString("snap_favs", serializeTrackEntries(favList))

            if (song != null) {
                editor
                    .putLong("snap_song_id", song.id)
                    .putString("snap_title", song.title)
                    .putString("snap_artist", song.artist.ifBlank { "Unknown Artist" })
                    .putString("snap_section", sectionName)
                    .putBoolean("snap_fav", isFav)
                    .putLong("snap_pos_ms", posMs)
                    .putLong("snap_dur_ms", durMs)
                    .putFloat("snap_progress", progress)
                    .putInt("snap_art_primary", pArgb)
                    .putInt("snap_art_secondary", sArgb)
                    .putInt("snap_art_glow", gArgb)
                    .putString("snap_up_next", serializeTrackEntries(upNextList))
            }
            editor.apply()

            pushReactiveGlanceState(appCtx)
        }
    }

    fun requestAllWidgetsRefresh(context: Context) {
        val appCtx = context.applicationContext
        widgetScope.launch {
            pushReactiveGlanceState(appCtx)
        }
    }

    fun requestSingleWidgetRefresh(context: Context, appWidgetId: Int) {
        val appCtx = context.applicationContext
        widgetScope.launch {
            pushReactiveGlanceState(appCtx, targetAppWidgetId = appWidgetId)
        }
    }

    /**
     * Pushes reactive DataStore Preferences state to every placed Glance widget (or one target widget),
     * forcing immediate, guaranteed Glance recomposition with zero dropped updates.
     */
    internal suspend fun pushReactiveGlanceState(context: Context, targetAppWidgetId: Int? = null) {
        val appCtx = context.applicationContext
        val gm = GlanceAppWidgetManager(appCtx)
        val snap = loadSnapshot(appCtx)
        val rev = System.nanoTime()

        suspend fun updateProvider(widget: GlanceAppWidget, cls: Class<out GlanceAppWidget>) {
            val ids = try { gm.getGlanceIds(cls) } catch (_: Exception) { emptyList() }
            for (gId in ids) {
                if (targetAppWidgetId != null) {
                    val awId = try { gm.getAppWidgetId(gId) } catch (_: Exception) { -1 }
                    if (awId != targetAppWidgetId) continue
                }
                try {
                    updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, gId) { pref ->
                        pref.toMutablePreferences().apply {
                            this[KEY_GLANCE_REV] = rev
                            this[KEY_GLANCE_PLAYING] = snap.isPlaying
                            this[KEY_GLANCE_FAV] = snap.isFavorite
                        }
                    }
                    widget.update(appCtx, gId)
                } catch (_: Exception) {}
            }
        }

        updateProvider(MelovishWidget4x1(), MelovishWidget4x1::class.java)
        updateProvider(MelovishWidget4x2(), MelovishWidget4x2::class.java)
        updateProvider(MelovishWidget4x4(), MelovishWidget4x4::class.java)
        updateProvider(MelovishWidgetCustom(), MelovishWidgetCustom::class.java)
    }

    // ---- Serialization Helpers ----

    private fun serializeConfig(c: WidgetInstanceConfig): String {
        val f = c.freeform
        return JSONObject().apply {
            put("id", c.appWidgetId)
            put("lbl", c.label)
            put("tpl", c.template.name)
            put("mat", c.material.name)
            put("bd", c.backdropMode.name)
            put("tint", c.tintMode.name)
            put("ctint", c.customTintArgb)
            put("tstr", c.tintStrength.toDouble())
            put("btn", c.buttonStyle.name)
            put("progStyle", c.progressStyle.name)
            put("txtMode", c.textColorMode)

            put("op", c.surfaceOpacity.toDouble())
            put("grain", c.frostGrain.toDouble())
            put("d3d", c.depth3D.toDouble())
            put("blur", c.blurIntensity.toDouble())
            put("ang", c.lightAngleDeg.toDouble())
            put("ashift", c.autoShiftLightOnTrack)
            put("sheen", c.prismSheen.toDouble())
            put("bw", c.borderWidthDp.toDouble())
            put("cr", c.cornerRadiusDp)
            put("pad", c.innerPaddingDp)

            put("artSz", c.artSizeDp)
            put("artCr", c.artCornerPercent)
            put("tSp", c.titleFontSp)
            put("aSp", c.artistFontSp)
            put("pSz", c.playBtnSizeDp)
            put("iSz", c.actionIconSizeDp)
            put("cSp", c.controlSpacingDp)
            put("pTh", c.progressThicknessDp)

            put("sArt", c.showAlbumArt)
            put("sProg", c.showProgressBar)
            put("sTime", c.showTimestamps)
            put("sFav", c.showFavorite)
            put("sSR", c.showShuffleRepeat)
            put("sOut", c.showOutputPill)
            put("sVol", c.showVolumeControls)
            put("sQ", c.showMiniQueue)
            put("sBdg", c.showSourceBadge)

            put("ff", c.freeformEnabled)
            put("ffObj", JSONObject().apply {
                put("ax", f.artX.toDouble()); put("ay", f.artY.toDouble())
                put("mx", f.metaX.toDouble()); put("my", f.metaY.toDouble()); put("mw", f.metaWidthPct.toDouble()); put("mc", f.metaAlignCenter)
                put("px", f.progressX.toDouble()); put("py", f.progressY.toDouble()); put("pw", f.progressWidthPct.toDouble())
                put("cx", f.controlsX.toDouble()); put("cy", f.controlsY.toDouble()); put("cw", f.controlsWidthPct.toDouble())
                put("hx", f.heartX.toDouble()); put("hy", f.heartY.toDouble())
                put("bx", f.badgeX.toDouble()); put("by", f.badgeY.toDouble())
            })

            put("srcT", c.sourceType.name)
            put("srcV", c.sourceValue)
            put("srcL", c.sourceDisplayLabel)
            put("shufP", c.shuffleOnPlay)
        }.toString()
    }

    private fun deserializeConfig(raw: String, appWidgetId: Int, fallbackTemplate: WidgetTemplateStyle): WidgetInstanceConfig {
        val fb = templateConfig(fallbackTemplate, appWidgetId)
        return try {
            val o = JSONObject(raw)
            val ffO = o.optJSONObject("ffObj")
            val ff = if (ffO != null) {
                FreeformLayoutSpec(
                    artX = ffO.optDouble("ax", 0.04).toFloat().coerceIn(0f, 0.90f),
                    artY = ffO.optDouble("ay", 0.14).toFloat().coerceIn(0f, 0.90f),
                    metaX = ffO.optDouble("mx", 0.36).toFloat().coerceIn(0f, 0.90f),
                    metaY = ffO.optDouble("my", 0.12).toFloat().coerceIn(0f, 0.90f),
                    metaWidthPct = ffO.optDouble("mw", 0.56).toFloat().coerceIn(0.25f, 0.96f),
                    metaAlignCenter = ffO.optBoolean("mc", false),
                    progressX = ffO.optDouble("px", 0.36).toFloat().coerceIn(0f, 0.90f),
                    progressY = ffO.optDouble("py", 0.44).toFloat().coerceIn(0f, 0.92f),
                    progressWidthPct = ffO.optDouble("pw", 0.60).toFloat().coerceIn(0.25f, 0.96f),
                    controlsX = ffO.optDouble("cx", 0.34).toFloat().coerceIn(0f, 0.90f),
                    controlsY = ffO.optDouble("cy", 0.58).toFloat().coerceIn(0f, 0.90f),
                    controlsWidthPct = ffO.optDouble("cw", 0.62).toFloat().coerceIn(0.30f, 0.98f),
                    heartX = ffO.optDouble("hx", 0.87).toFloat().coerceIn(0f, 0.94f),
                    heartY = ffO.optDouble("hy", 0.10).toFloat().coerceIn(0f, 0.94f),
                    badgeX = ffO.optDouble("bx", 0.36).toFloat().coerceIn(0f, 0.90f),
                    badgeY = ffO.optDouble("by", 0.03).toFloat().coerceIn(0f, 0.94f)
                )
            } else fb.freeform

            WidgetInstanceConfig(
                appWidgetId = appWidgetId,
                label = o.optString("lbl", fb.label),
                template = runCatching { WidgetTemplateStyle.valueOf(o.optString("tpl", fb.template.name)) }.getOrDefault(fb.template),
                material = runCatching { WidgetSurfaceMaterial.valueOf(o.optString("mat", fb.material.name)) }.getOrDefault(fb.material),
                backdropMode = runCatching { WidgetBackdropMode.valueOf(o.optString("bd", fb.backdropMode.name)) }.getOrDefault(fb.backdropMode),
                tintMode = runCatching { WidgetTintMode.valueOf(o.optString("tint", fb.tintMode.name)) }.getOrDefault(fb.tintMode),
                customTintArgb = o.optInt("ctint", fb.customTintArgb),
                tintStrength = o.optDouble("tstr", fb.tintStrength.toDouble()).toFloat().coerceIn(0f, 1f),
                buttonStyle = runCatching { WidgetButtonStyle.valueOf(o.optString("btn", fb.buttonStyle.name)) }.getOrDefault(fb.buttonStyle),
                progressStyle = runCatching { WidgetProgressStyle.valueOf(o.optString("progStyle", fb.progressStyle.name)) }.getOrDefault(fb.progressStyle),
                textColorMode = o.optInt("txtMode", fb.textColorMode).coerceIn(0, 2),

                surfaceOpacity = o.optDouble("op", fb.surfaceOpacity.toDouble()).toFloat().coerceIn(0f, 1f),
                frostGrain = o.optDouble("grain", fb.frostGrain.toDouble()).toFloat().coerceIn(0f, 1f),
                depth3D = o.optDouble("d3d", fb.depth3D.toDouble()).toFloat().coerceIn(0f, 1f),
                blurIntensity = o.optDouble("blur", fb.blurIntensity.toDouble()).toFloat().coerceIn(0.1f, 1f),
                lightAngleDeg = o.optDouble("ang", fb.lightAngleDeg.toDouble()).toFloat().coerceIn(0f, 360f),
                autoShiftLightOnTrack = o.optBoolean("ashift", fb.autoShiftLightOnTrack),
                prismSheen = o.optDouble("sheen", fb.prismSheen.toDouble()).toFloat().coerceIn(0f, 1f),
                borderWidthDp = o.optDouble("bw", fb.borderWidthDp.toDouble()).toFloat().coerceIn(0f, 3f),
                cornerRadiusDp = o.optInt("cr", fb.cornerRadiusDp).coerceIn(0, 36),
                innerPaddingDp = o.optInt("pad", fb.innerPaddingDp).coerceIn(4, 22),

                artSizeDp = o.optInt("artSz", fb.artSizeDp).coerceIn(40, 180),
                artCornerPercent = o.optInt("artCr", fb.artCornerPercent).coerceIn(0, 50),
                titleFontSp = o.optInt("tSp", fb.titleFontSp).coerceIn(12, 28),
                artistFontSp = o.optInt("aSp", fb.artistFontSp).coerceIn(10, 20),
                playBtnSizeDp = o.optInt("pSz", fb.playBtnSizeDp).coerceIn(36, 72),
                actionIconSizeDp = o.optInt("iSz", fb.actionIconSizeDp).coerceIn(22, 48),
                controlSpacingDp = o.optInt("cSp", fb.controlSpacingDp).coerceIn(2, 24),
                progressThicknessDp = o.optInt("pTh", fb.progressThicknessDp).coerceIn(8, 28),

                showAlbumArt = o.optBoolean("sArt", fb.showAlbumArt),
                showProgressBar = o.optBoolean("sProg", fb.showProgressBar),
                showTimestamps = o.optBoolean("sTime", fb.showTimestamps),
                showFavorite = o.optBoolean("sFav", fb.showFavorite),
                showShuffleRepeat = o.optBoolean("sSR", fb.showShuffleRepeat),
                showOutputPill = o.optBoolean("sOut", fb.showOutputPill),
                showVolumeControls = o.optBoolean("sVol", fb.showVolumeControls),
                showMiniQueue = o.optBoolean("sQ", fb.showMiniQueue),
                showSourceBadge = o.optBoolean("sBdg", fb.showSourceBadge),

                freeformEnabled = o.optBoolean("ff", fb.freeformEnabled),
                freeform = ff,

                sourceType = runCatching { WidgetSourceType.valueOf(o.optString("srcT", fb.sourceType.name)) }.getOrDefault(fb.sourceType),
                sourceValue = o.optString("srcV", fb.sourceValue),
                sourceDisplayLabel = o.optString("srcL", fb.sourceDisplayLabel),
                shuffleOnPlay = o.optBoolean("shufP", fb.shuffleOnPlay)
            )
        } catch (_: Exception) {
            fb
        }
    }

    private fun writeCompactWidgetArt(source: Bitmap, outFile: File) {
        var scaled: Bitmap? = null
        try {
            scaled = if (source.width > 200 || source.height > 200) {
                Bitmap.createScaledBitmap(source, 200, 200, true)
            } else source
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
        } catch (_: Exception) {
        } finally {
            if (scaled != null && scaled !== source && !scaled.isRecycled) {
                try { scaled.recycle() } catch (_: Exception) {}
            }
        }
    }

    private fun extractAuraTriplet(bmp: Bitmap, fallbackAccent: Int): Triple<Int, Int, Int> {
        var tiny: Bitmap? = null
        return try {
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
            val avg = AndroidColor.rgb((r / c).toInt(), (g / c).toInt(), (b / c).toInt())
            val pHsv = FloatArray(3)
            AndroidColor.colorToHSV(if (bestSat > 0.26f) vibrant else avg, pHsv)
            val hue = pHsv[0]
            val sat = pHsv[1].coerceIn(0.32f, 0.88f)
            val primary = AndroidColor.HSVToColor(floatArrayOf(hue, sat, 0.72f))
            val secondary = AndroidColor.HSVToColor(floatArrayOf((hue + 42f) % 360f, (sat * 0.85f).coerceIn(0.25f, 0.85f), 0.64f))
            val glow = AndroidColor.HSVToColor(floatArrayOf(hue, sat.coerceIn(0.45f, 0.95f), 0.95f))
            Triple(primary, secondary, glow)
        } catch (_: Exception) {
            Triple(0xFF1E293B.toInt(), 0xFF334155.toInt(), fallbackAccent)
        } finally {
            if (tiny != null && tiny !== bmp && !tiny.isRecycled) {
                try { tiny.recycle() } catch (_: Exception) {}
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
        } catch (_: Exception) {
            emptyList()
        }
    }
}

// =========================================================================
// 📌 5. PER-WIDGET PLAYBACK SOURCE RUNNER (COMPATIBLE WITH MediaPlaybackService)
// =========================================================================

@UnstableApi
object MelovishWidgetPresetStore {
    private const val PREFS_NAME = "melovish_widgets_cold_src_v3"

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun savePendingColdWidgetId(context: Context, appWidgetId: Int) {
        prefs(context).edit()
            .putInt("pending_cold_wid", appWidgetId)
            .putLong("pending_cold_ts", System.currentTimeMillis())
            .apply()
    }

    fun consumeAndPlayPendingSource(context: Context, manager: MusicManager): Boolean {
        val p = prefs(context)
        val wid = p.getInt("pending_cold_wid", -1)
        val ts = p.getLong("pending_cold_ts", 0L)
        if (wid <= 0) return false
        p.edit().remove("pending_cold_wid").remove("pending_cold_ts").apply()
        if (System.currentTimeMillis() - ts > 15_000L) return false
        val cfg = MelovishWidgetStore.loadWidgetConfig(context, wid)
        if (cfg.sourceType == WidgetSourceType.ACTIVE_QUEUE) return false
        return playConfigSourceNow(context, manager, cfg, forceRestartSource = true)
    }

    fun playConfigSourceNow(
        context: Context,
        manager: MusicManager,
        cfg: WidgetInstanceConfig,
        forceRestartSource: Boolean = false
    ): Boolean {
        if (cfg.sourceType == WidgetSourceType.ACTIVE_QUEUE) {
            if (manager.currentSong != null) manager.togglePlayPause()
            else manager.resumeLastPlayed()
            return true
        }

        if (cfg.sourceType == WidgetSourceType.SAVED_QUEUE) {
            MelovishMultiQueueManager.init(context)
            val namedSlot = MelovishMultiQueueManager.queues.find { it.id == cfg.sourceValue }
                ?: MelovishMultiQueueManager.queues.find { it.name.equals(cfg.sourceDisplayLabel, ignoreCase = true) }
            if (namedSlot != null) {
                val alreadyOnThisSlot = !forceRestartSource &&
                    manager.currentSong != null &&
                    MelovishMultiQueueManager.activeQueueId == namedSlot.id &&
                    (namedSlot.songIds.isEmpty() || manager.currentSong?.id in namedSlot.songIds)
                if (alreadyOnThisSlot) {
                    manager.togglePlayPause()
                    return true
                }
                if (cfg.shuffleOnPlay && namedSlot.songIds.isNotEmpty()) {
                    val byId = manager.allSongs.associateBy { it.id }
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
                    val byId = manager.allSongs.associateBy { it.id }
                    val resolved = recentSnap.songIds.mapNotNull { byId[it] }
                    if (resolved.isNotEmpty()) {
                        manager.playShuffled(resolved, recentSnap.label)
                        return true
                    }
                }
                MelovishMultiQueueManager.restoreRecentQueueSmooth(context, manager, recentSnap.id, delayMs = 0L)
                return true
            }

            if (manager.currentSong != null) manager.togglePlayPause()
            else manager.resumeLastPlayed()
            return true
        }

        val target: Pair<String, List<Song>> = when (cfg.sourceType) {
            WidgetSourceType.FOLDER -> {
                val f = cfg.sourceValue
                f.ifBlank { "Folder" } to manager.allSongs.filter { it.folderName.equals(f, ignoreCase = true) }
            }
            WidgetSourceType.PLAYLIST -> {
                val pl = manager.customPlaylists.find { it.id == cfg.sourceValue }
                    ?: manager.customPlaylists.find { it.name.equals(cfg.sourceDisplayLabel, ignoreCase = true) }
                if (pl != null) {
                    val set = pl.songIds.toHashSet()
                    pl.name to manager.allSongs.filter { it.id in set }
                } else cfg.sourceDisplayLabel.ifBlank { "Playlist" } to emptyList()
            }
            WidgetSourceType.FAVORITES -> "Favorites" to manager.allSongs.filter { manager.isSongFavorite(it.id) }
            WidgetSourceType.ALL_SONGS -> "All Songs" to manager.getSortedSongs()
            else -> manager.currentSectionName to manager.playbackQueue.toList()
        }

        val sectionName = target.first
        val tracks = target.second
        if (tracks.isEmpty()) {
            if (manager.currentSong != null) manager.togglePlayPause()
            else manager.resumeLastPlayed()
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

        if (cfg.shuffleOnPlay) manager.playShuffled(tracks, sectionName)
        else manager.playSong(tracks.first(), tracks, sectionName)
        return true
    }
}
// --- END OF PART 1 (Append Part 2 directly below this line) ---
// =========================================================================
// 📌 6. INSTANT REACTIVE GLANCE ACTION CALLBACKS (OPTIMISTIC ZERO-FREEZE)
// =========================================================================

@UnstableApi
class MelovishWidgetActionCallback : ActionCallback {
    companion object {
        val KEY_ACTION = ActionParameters.Key<String>("melovish_widget_action")
        val KEY_WIDGET_ID = ActionParameters.Key<Int>("melovish_widget_id")
        val KEY_SONG_ID = ActionParameters.Key<Long>("melovish_widget_song_id")

        const val ACT_PLAY_PAUSE = "play_pause"
        const val ACT_SWITCH_SOURCE = "switch_source"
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
        val action = parameters[KEY_ACTION] ?: return
        val appWidgetId = parameters[KEY_WIDGET_ID]
            ?: runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }.getOrDefault(-1)
        val cfg = MelovishWidgetStore.loadWidgetConfig(context, appWidgetId)

        val manager = MusicManager.activeInstance
        if (manager != null) {
            var optimisticPlaying: Boolean? = null
            var optimisticFav: Boolean? = null

            withContext(Dispatchers.Main.immediate) {
                when (action) {
                    ACT_PLAY_PAUSE -> {
                        val wasPlaying = manager.isPlaying
                        if (cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                            MelovishWidgetPresetStore.playConfigSourceNow(
                                context = context,
                                manager = manager,
                                cfg = cfg,
                                forceRestartSource = false
                            )
                            optimisticPlaying = if (manager.currentSong != null) !wasPlaying else true
                        } else {
                            if (manager.currentSong != null) {
                                manager.togglePlayPause()
                                optimisticPlaying = !wasPlaying
                            } else {
                                manager.resumeLastPlayed()
                                optimisticPlaying = true
                            }
                        }
                    }
                    ACT_SWITCH_SOURCE -> {
                        MelovishWidgetPresetStore.playConfigSourceNow(
                            context = context,
                            manager = manager,
                            cfg = cfg,
                            forceRestartSource = true
                        )
                        optimisticPlaying = true
                    }
                    ACT_NEXT -> {
                        if (manager.currentSong == null) manager.resumeLastPlayed()
                        manager.playNext()
                        optimisticPlaying = true
                    }
                    ACT_PREV -> {
                        if (manager.currentSong == null) manager.resumeLastPlayed()
                        manager.playPrevious()
                        optimisticPlaying = true
                    }
                    ACT_FAVORITE -> {
                        manager.currentSong?.let { song ->
                            val wasFav = manager.isSongFavorite(song.id)
                            manager.toggleFavorite(song)
                            optimisticFav = !wasFav
                        }
                    }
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
                        } catch (_: Exception) {}
                    }
                    ACT_PLAY_TRACK -> {
                        val targetId = parameters[KEY_SONG_ID] ?: -1L
                        val target = manager.playbackQueue.find { it.id == targetId }
                            ?: manager.allSongs.find { it.id == targetId }
                        if (target != null) {
                            val queue = if (manager.playbackQueue.any { it.id == targetId }) {
                                manager.playbackQueue.toList()
                            } else {
                                manager.allSongs.filter { manager.isSongFavorite(it.id) }.ifEmpty { listOf(target) }
                            }
                            manager.playSong(target, queue, manager.currentSectionName)
                            optimisticPlaying = true
                        }
                    }
                }
            }

            // 1. Instant optimistic state push so Play/Pause & Heart flip immediately without waiting
            if (optimisticPlaying != null || optimisticFav != null) {
                MelovishWidgetStore.pushOptimisticState(
                    context = context,
                    isPlayingOverride = optimisticPlaying,
                    isFavOverride = optimisticFav
                )
            }
            // 2. Full confirmation sync with Media3 player state
            MelovishWidgetStore.syncFromManager(context, manager)
        } else {
            // Cold process (after phone reboot or swipe-kill): direct service playback without opening app UI
            if ((action == ACT_PLAY_PAUSE || action == ACT_SWITCH_SOURCE) &&
                cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE &&
                appWidgetId > 0
            ) {
                MelovishWidgetPresetStore.savePendingColdWidgetId(context, appWidgetId)
            }

            if (action == ACT_PLAY_PAUSE || action == ACT_SWITCH_SOURCE || action == ACT_NEXT || action == ACT_PREV || action == ACT_PLAY_TRACK) {
                MelovishWidgetStore.pushOptimisticState(context, isPlayingOverride = true)
            }

            val serviceAction = when (action) {
                ACT_PLAY_PAUSE -> if (cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) MediaPlaybackService.ACTION_PLAY else MediaPlaybackService.ACTION_TOGGLE_PLAY_PAUSE
                ACT_SWITCH_SOURCE -> MediaPlaybackService.ACTION_PLAY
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

@UnstableApi
class MelovishPresetActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MelovishWidgetActionCallback().onAction(context, glanceId, parameters)
    }
}

// =========================================================================
// 📌 7. UNIFIED LUXURY WIDGET RENDERER (5 ZERO-WASTE TEMPLATES + FREEFORM)
// =========================================================================

@Immutable
internal data class LuxuryWidgetColors(
    val isDark: Boolean,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val pillBg: Color,
    val trackBgArgb: Int,
    val heroBtnBgArgb: Int?,
    val heroBtnFgArgb: Int,
    val heroBtnRingArgb: Int?,
    val heroBtnGlowArgb: Int?
)

internal fun resolveLuxuryColors(
    snap: MelovishWidgetSnapshot,
    cfg: WidgetInstanceConfig
): LuxuryWidgetColors {
    val dark = MelovishGlassPlateRenderer.isSurfaceDark(cfg, snap.isDarkMode)
    val accentArgb = MelovishGlassPlateRenderer.resolveAccentArgb(cfg, snap, dark)
    val accent = Color(accentArgb)
    val textPrimary = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textSecondary = if (dark) Color(0xCCEEF2FF) else Color(0xCC475569)

    val isPureLightOnDark = cfg.tintMode == WidgetTintMode.PURE_GLASS && dark
    val solidFillBg = if (isPureLightOnDark) 0xFFFFFFFF.toInt() else accentArgb
    val solidFillFg = if (isPureLightOnDark) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()

    val (heroBg, heroFg, heroRing, heroGlow) = when (cfg.buttonStyle) {
        WidgetButtonStyle.LIQUID_RING -> Quadruple(
            if (dark) 0x3AFFFFFF else 0x220F172A,
            if (dark) 0xFFFFFFFF.toInt() else 0xFF0F172A.toInt(),
            if (dark) 0xCCFFFFFF.toInt() else MelovishGlassPlateRenderer.withAlpha(accentArgb, 0.85f),
            null
        )
        WidgetButtonStyle.SOLID_CAPSULE -> Quadruple(
            solidFillBg,
            solidFillFg,
            if (dark) 0x55FFFFFF else 0x330F172A,
            null
        )
        WidgetButtonStyle.NEON_GLOW -> Quadruple(
            solidFillBg,
            solidFillFg,
            0xDDFFFFFF.toInt(),
            accentArgb
        )
        WidgetButtonStyle.CERAMIC_SQUIRCLE -> Quadruple(
            if (dark) 0xF2FFFFFF.toInt() else accentArgb,
            if (dark) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt(),
            if (dark) 0x55FFFFFF else 0x33FFFFFF,
            null
        )
        WidgetButtonStyle.MINIMAL_GLASS -> Quadruple(
            null,
            if (dark) 0xFFFFFFFF.toInt() else 0xFF0F172A.toInt(),
            null,
            accentArgb
        )
    }

    return LuxuryWidgetColors(
        isDark = dark,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        accent = accent,
        pillBg = if (dark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.08f),
        trackBgArgb = if (dark) 0x48FFFFFF else 0x340F172A,
        heroBtnBgArgb = heroBg,
        heroBtnFgArgb = heroFg,
        heroBtnRingArgb = heroRing,
        heroBtnGlowArgb = heroGlow
    )
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@UnstableApi
@Composable
private fun LuxuryGlanceButton(
    glyph: WidgetVectorGlyph,
    tintArgb: Int,
    sizeDp: Dp,
    buttonStyle: WidgetButtonStyle,
    isHeroPlay: Boolean = false,
    bgArgb: Int? = null,
    ringStrokeArgb: Int? = null,
    glowArgb: Int? = null,
    action: Action
) {
    val bmp = MelovishGlassPlateRenderer.renderVectorIcon(
        glyph = glyph,
        tintArgb = tintArgb,
        sizePx = if (isHeroPlay || sizeDp >= 44.dp) 84 else 56,
        buttonStyle = buttonStyle,
        isHeroPlay = isHeroPlay,
        bgArgb = bgArgb,
        ringStrokeArgb = ringStrokeArgb,
        glowArgb = glowArgb
    )
    val boxW = if (isHeroPlay && buttonStyle == WidgetButtonStyle.SOLID_CAPSULE) (sizeDp.value * 1.24f).dp else sizeDp
    GlanceBox(
        modifier = GlanceModifier.width(boxW).height(sizeDp).clickable(action),
        contentAlignment = GlanceAlignment.Center
    ) {
        GlanceImage(
            provider = ImageProvider(bmp),
            contentDescription = glyph.name,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = GlanceContentScale.Fit
        )
    }
}

@UnstableApi
@Composable
private fun LuxuryArtTile(
    artBitmap: Bitmap?,
    sizeDp: Dp,
    cornerPercent: Int,
    fallbackBg: Color
) {
    val corner = (sizeDp.value * (cornerPercent.coerceIn(0, 50) / 100f)).dp
    GlanceBox(
        modifier = GlanceModifier
            .size(sizeDp)
            .cornerRadius(corner)
            .background(fallbackBg)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = GlanceAlignment.Center
    ) {
        if (artBitmap != null && !artBitmap.isRecycled) {
            GlanceImage(
                provider = ImageProvider(artBitmap),
                contentDescription = "Album Art",
                modifier = GlanceModifier.fillMaxSize().cornerRadius(corner),
                contentScale = GlanceContentScale.Crop
            )
        } else {
            GlanceImage(
                provider = ImageProvider(R.drawable.app_logo),
                contentDescription = "Melovish",
                modifier = GlanceModifier.fillMaxSize().cornerRadius(corner),
                contentScale = GlanceContentScale.Crop
            )
        }
    }
}

@UnstableApi
@Composable
private fun MelovishLuxuryWidgetRoot(
    appWidgetId: Int,
    cfg: WidgetInstanceConfig,
    snap: MelovishWidgetSnapshot,
    art: Bitmap?,
    @Suppress("UNUSED_PARAMETER") stateRev: Long
) {
    val colors = resolveLuxuryColors(snap, cfg)
    val widgetSize = LocalSize.current
    val wDp = widgetSize.width.value.coerceAtLeast(150f)
    val hDp = widgetSize.height.value.coerceAtLeast(56f)

    // Exact-aspect-ratio plate dimensions -> razor sharp corners, zero stretching, tiny Binder footprint
    val aspect = (wDp / hDp).coerceIn(0.45f, 5.2f)
    val plateW = if (aspect >= 1f) 340 else (340f * aspect).roundToInt().coerceIn(140, 340)
    val plateH = if (aspect >= 1f) (340f / aspect).roundToInt().coerceIn(58, 340) else 340

    val glassPlate = MelovishGlassPlateRenderer.renderGlassPlate(
        widthPx = plateW,
        heightPx = plateH,
        cfg = cfg,
        snapshot = snap,
        artBitmap = art
    )

    fun act(name: String, songId: Long? = null): Action {
        val params = if (songId != null) {
            actionParametersOf(
                MelovishWidgetActionCallback.KEY_ACTION to name,
                MelovishWidgetActionCallback.KEY_WIDGET_ID to appWidgetId,
                MelovishWidgetActionCallback.KEY_SONG_ID to songId
            )
        } else {
            actionParametersOf(
                MelovishWidgetActionCallback.KEY_ACTION to name,
                MelovishWidgetActionCallback.KEY_WIDGET_ID to appWidgetId
            )
        }
        return actionRunCallback<MelovishWidgetActionCallback>(params)
    }

    val playAction = act(MelovishWidgetActionCallback.ACT_PLAY_PAUSE)
    val switchSourceAction = act(MelovishWidgetActionCallback.ACT_SWITCH_SOURCE)
    val prevAction = act(MelovishWidgetActionCallback.ACT_PREV)
    val nextAction = act(MelovishWidgetActionCallback.ACT_NEXT)
    val favAction = act(MelovishWidgetActionCallback.ACT_FAVORITE)
    val shuffleAction = act(MelovishWidgetActionCallback.ACT_SHUFFLE)
    val repeatAction = act(MelovishWidgetActionCallback.ACT_REPEAT)
    val volDownAction = act(MelovishWidgetActionCallback.ACT_VOL_DOWN)
    val volUpAction = act(MelovishWidgetActionCallback.ACT_VOL_UP)

    val cornerDp = cfg.cornerRadiusDp.dp
    val padDp = cfg.innerPaddingDp.dp
    val innerW = (wDp - cfg.innerPaddingDp * 2f).coerceAtLeast(110f)
    val innerH = (hDp - cfg.innerPaddingDp * 2f).coerceAtLeast(42f)

    val primaryTintArgb = colors.textPrimary.toArgb()
    val secondaryTintArgb = colors.textSecondary.toArgb()
    val accentArgb = colors.accent.toArgb()
    val heartTintArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else secondaryTintArgb
    val playGlyph = if (snap.isPlaying) WidgetVectorGlyph.PAUSE else WidgetVectorGlyph.PLAY
    val repeatGlyph = if (snap.repeatMode == Player.REPEAT_MODE_ONE) WidgetVectorGlyph.REPEAT_ONE else WidgetVectorGlyph.REPEAT

    val safePlayDp = cfg.playBtnSizeDp.toFloat().coerceAtMost(innerH * 0.88f).coerceAtLeast(34f).dp
    val safeIconDp = cfg.actionIconSizeDp.toFloat().coerceAtMost(innerH * 0.72f).coerceAtLeast(22f).dp
    val safeSecondaryIconDp = (safeIconDp.value * 0.82f).coerceAtLeast(20f).dp
    val safeProgressDp = cfg.progressThicknessDp.toFloat().coerceIn(8f, 26f).dp
    val titleSp = cfg.titleFontSp.sp
    val artistSp = cfg.artistFontSp.sp

    val isUltraCompactBar = hDp < 96f
    val isTallCard = hDp >= 210f

    GlanceBox(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(cornerDp),
        contentAlignment = GlanceAlignment.TopStart
    ) {
        // Layer 0: High-DPI Exact-Aspect Optical Glass / 3D / Frosted Blur / Smart Card Plate
        GlanceImage(
            provider = ImageProvider(glassPlate),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize().cornerRadius(cornerDp),
            contentScale = GlanceContentScale.FillBounds
        )

        // =====================================================================
        // FREEFORM DRAG-AND-DROP COORDINATE MODE (Exact User Placement!)
        // =====================================================================
        if (cfg.freeformEnabled) {
            val ff = cfg.freeform
            GlanceBox(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = GlanceAlignment.TopStart
            ) {
                // 1. Draggable Album Art
                if (cfg.showAlbumArt) {
                    val artDp = cfg.artSizeDp.toFloat().coerceAtMost(min(wDp, hDp) * 0.90f).dp
                    val x = (wDp * ff.artX).coerceIn(0f, (wDp - artDp.value).coerceAtLeast(0f)).dp
                    val y = (hDp * ff.artY).coerceIn(0f, (hDp - artDp.value).coerceAtLeast(0f)).dp
                    GlanceBox(modifier = GlanceModifier.padding(start = x, top = y)) {
                        LuxuryArtTile(art, artDp, cfg.artCornerPercent, colors.pillBg)
                    }
                }

                // 2. Draggable Source Pill
                if (cfg.showSourceBadge) {
                    val x = (wDp * ff.badgeX).coerceIn(0f, (wDp - 64f).coerceAtLeast(0f)).dp
                    val y = (hDp * ff.badgeY).coerceIn(0f, (hDp - 20f).coerceAtLeast(0f)).dp
                    GlanceBox(modifier = GlanceModifier.padding(start = x, top = y)) {
                        GlanceBox(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(colors.pillBg)
                                .clickable(switchSourceAction)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            GlanceText(
                                text = "▶ ${cfg.shortSourceChip().uppercase()}",
                                style = GlanceTextStyle(ColorProvider(colors.accent), 9.5.sp, GlanceFontWeight.Bold),
                                maxLines = 1
                            )
                        }
                    }
                }

                // 3. Draggable Title & Artist
                run {
                    val boxW = (wDp * ff.metaWidthPct).coerceIn(80f, wDp).dp
                    val x = (wDp * ff.metaX).coerceIn(0f, (wDp - boxW.value).coerceAtLeast(0f)).dp
                    val y = (hDp * ff.metaY).coerceIn(0f, (hDp - 34f).coerceAtLeast(0f)).dp
                    val tAlign = if (ff.metaAlignCenter) GlanceTextAlign.Center else GlanceTextAlign.Start
                    GlanceColumn(
                        modifier = GlanceModifier
                            .padding(start = x, top = y)
                            .width(boxW)
                            .clickable(actionStartActivity<MainActivity>()),
                        horizontalAlignment = if (ff.metaAlignCenter) GlanceAlignment.Horizontal.CenterHorizontally else GlanceAlignment.Horizontal.Start
                    ) {
                        GlanceText(
                            text = snap.title,
                            style = GlanceTextStyle(ColorProvider(colors.textPrimary), titleSp, GlanceFontWeight.Bold, textAlign = tAlign),
                            maxLines = 1
                        )
                        GlanceText(
                            text = snap.artist,
                            style = GlanceTextStyle(ColorProvider(colors.textSecondary), artistSp, textAlign = tAlign),
                            maxLines = 1
                        )
                    }
                }

                // 4. Draggable Heart Button
                if (cfg.showFavorite) {
                    val hSize = safeIconDp
                    val x = (wDp * ff.heartX).coerceIn(0f, (wDp - hSize.value).coerceAtLeast(0f)).dp
                    val y = (hDp * ff.heartY).coerceIn(0f, (hDp - hSize.value).coerceAtLeast(0f)).dp
                    GlanceBox(modifier = GlanceModifier.padding(start = x, top = y)) {
                        LuxuryGlanceButton(
                            glyph = if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
                            tintArgb = heartTintArgb,
                            sizeDp = hSize,
                            buttonStyle = cfg.buttonStyle,
                            glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null,
                            action = favAction
                        )
                    }
                }

                // 5. Draggable Progress / Waveform Bar
                if (cfg.showProgressBar) {
                    val pW = (wDp * ff.progressWidthPct).coerceIn(90f, wDp).dp
                    val x = (wDp * ff.progressX).coerceIn(0f, (wDp - pW.value).coerceAtLeast(0f)).dp
                    val y = (hDp * ff.progressY).coerceIn(0f, (hDp - safeProgressDp.value).coerceAtLeast(0f)).dp
                    val barBmp = MelovishGlassPlateRenderer.renderProgressBar(
                        progressStyle = cfg.progressStyle,
                        fraction = snap.progressFraction,
                        accentArgb = accentArgb,
                        trackArgb = colors.trackBgArgb,
                        isDark = colors.isDark,
                        widthPx = 240,
                        heightPx = (safeProgressDp.value * 1.4f).roundToInt().coerceIn(14, 34),
                        seed = snap.songId
                    )
                    GlanceColumn(modifier = GlanceModifier.padding(start = x, top = y).width(pW)) {
                        GlanceImage(
                            provider = ImageProvider(barBmp),
                            contentDescription = null,
                            modifier = GlanceModifier.fillMaxWidth().height(safeProgressDp),
                            contentScale = GlanceContentScale.FillBounds
                        )
                        if (cfg.showTimestamps) {
                            GlanceRow(modifier = GlanceModifier.fillMaxWidth()) {
                                GlanceText(formatWidgetTime(snap.positionMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 9.5.sp))
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                GlanceText(formatWidgetTime(snap.durationMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 9.5.sp))
                            }
                        }
                    }
                }

                // 6. Draggable Transport Controls
                run {
                    val cW = (wDp * ff.controlsWidthPct).coerceIn(120f, wDp).dp
                    val x = (wDp * ff.controlsX).coerceIn(0f, (wDp - cW.value).coerceAtLeast(0f)).dp
                    val y = (hDp * ff.controlsY).coerceIn(0f, (hDp - safePlayDp.value).coerceAtLeast(0f)).dp
                    GlanceRow(
                        modifier = GlanceModifier.padding(start = x, top = y).width(cW),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        if (cfg.showShuffleRepeat) {
                            LuxuryGlanceButton(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = shuffleAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                        }
                        LuxuryGlanceButton(WidgetVectorGlyph.PREV, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = prevAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceButton(playGlyph, colors.heroBtnFgArgb, safePlayDp, cfg.buttonStyle, isHeroPlay = true, bgArgb = colors.heroBtnBgArgb, ringStrokeArgb = colors.heroBtnRingArgb, glowArgb = colors.heroBtnGlowArgb, action = playAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceButton(WidgetVectorGlyph.NEXT, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = nextAction)
                        if (cfg.showShuffleRepeat) {
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceButton(repeatGlyph, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = repeatAction)
                        }
                    }
                }
            }
            return@GlanceBox
        }

        // =====================================================================
        // 5 REDESIGNED ZERO-WASTE STARTER TEMPLATES (BOLD, FULL COVERAGE)
        // =====================================================================
        val effectiveTemplate = if (isUltraCompactBar) WidgetTemplateStyle.LIQUID_PILL else cfg.template

        when (effectiveTemplate) {
            // -----------------------------------------------------------------
            // TEMPLATE 2: LIQUID PILL (4×1 Compact Bar — Bold & Zero Waste)
            // -----------------------------------------------------------------
            WidgetTemplateStyle.LIQUID_PILL -> {
                val artDp = cfg.artSizeDp.toFloat().coerceIn(40f, innerH).dp
                GlanceRow(
                    modifier = GlanceModifier.fillMaxSize().padding(horizontal = padDp, vertical = (cfg.innerPaddingDp * 0.75f).dp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    if (cfg.showAlbumArt) {
                        LuxuryArtTile(art, artDp, cfg.artCornerPercent, colors.pillBg)
                        GlanceSpacer(GlanceModifier.width(10.dp))
                    }

                    GlanceColumn(
                        modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), titleSp, GlanceFontWeight.Bold), maxLines = 1)
                        GlanceText(
                            text = if (cfg.sourceType == WidgetSourceType.ACTIVE_QUEUE || !cfg.showSourceBadge) snap.artist else "${cfg.shortSourceChip()} • ${snap.artist}",
                            style = GlanceTextStyle(ColorProvider(colors.textSecondary), artistSp),
                            maxLines = 1
                        )
                        if (cfg.showProgressBar && !isUltraCompactBar) {
                            GlanceSpacer(GlanceModifier.height(6.dp))
                            val barBmp = MelovishGlassPlateRenderer.renderProgressBar(
                                progressStyle = cfg.progressStyle,
                                fraction = snap.progressFraction,
                                accentArgb = accentArgb,
                                trackArgb = colors.trackBgArgb,
                                isDark = colors.isDark,
                                widthPx = 220,
                                heightPx = (safeProgressDp.value * 1.4f).roundToInt().coerceIn(14, 30),
                                seed = snap.songId
                            )
                            GlanceImage(
                                provider = ImageProvider(barBmp),
                                contentDescription = null,
                                modifier = GlanceModifier.fillMaxWidth().height(safeProgressDp),
                                contentScale = GlanceContentScale.FillBounds
                            )
                        }
                    }

                    GlanceSpacer(GlanceModifier.width(8.dp))
                    LuxuryGlanceButton(WidgetVectorGlyph.PREV, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = prevAction)
                    GlanceSpacer(GlanceModifier.width(cfg.controlSpacingDp.coerceAtMost(12).dp))
                    LuxuryGlanceButton(playGlyph, colors.heroBtnFgArgb, safePlayDp, cfg.buttonStyle, isHeroPlay = true, bgArgb = colors.heroBtnBgArgb, ringStrokeArgb = colors.heroBtnRingArgb, glowArgb = colors.heroBtnGlowArgb, action = playAction)
                    GlanceSpacer(GlanceModifier.width(cfg.controlSpacingDp.coerceAtMost(12).dp))
                    LuxuryGlanceButton(WidgetVectorGlyph.NEXT, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = nextAction)
                }
            }

            // -----------------------------------------------------------------
            // TEMPLATE 3: HERO POSTER (4×4 Tall Artwork + Frosted Control Dock)
            // -----------------------------------------------------------------
            WidgetTemplateStyle.HERO_POSTER -> {
                val heroArtDp = if (isTallCard) {
                    cfg.artSizeDp.toFloat().coerceIn(84f, min(innerW * 0.62f, innerH * 0.44f)).dp
                } else {
                    cfg.artSizeDp.toFloat().coerceIn(64f, innerH * 0.86f).dp
                }

                GlanceColumn(
                    modifier = GlanceModifier.fillMaxSize().padding(padDp),
                    horizontalAlignment = GlanceAlignment.Horizontal.CenterHorizontally
                ) {
                    if (isTallCard) {
                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            if (cfg.showSourceBadge) {
                                GlanceBox(
                                    modifier = GlanceModifier
                                        .cornerRadius(11.dp)
                                        .background(colors.pillBg)
                                        .clickable(switchSourceAction)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    GlanceText("▶ ${cfg.shortSourceChip().uppercase()}", style = GlanceTextStyle(ColorProvider(colors.accent), 10.sp, GlanceFontWeight.Bold), maxLines = 1)
                                }
                            }
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            if (cfg.showOutputPill) {
                                GlanceBox(
                                    modifier = GlanceModifier
                                        .cornerRadius(11.dp)
                                        .background(colors.pillBg)
                                        .clickable(actionStartActivity<MainActivity>())
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    GlanceText(snap.outputDeviceLabel, style = GlanceTextStyle(ColorProvider(colors.textPrimary), 10.sp, GlanceFontWeight.Bold), maxLines = 1)
                                }
                            }
                            if (cfg.showFavorite) {
                                GlanceSpacer(GlanceModifier.width(6.dp))
                                LuxuryGlanceButton(
                                    glyph = if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
                                    tintArgb = heartTintArgb,
                                    sizeDp = safeSecondaryIconDp,
                                    buttonStyle = cfg.buttonStyle,
                                    glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null,
                                    action = favAction
                                )
                            }
                        }

                        GlanceSpacer(GlanceModifier.defaultWeight())
                        if (cfg.showAlbumArt) {
                            LuxuryArtTile(art, heroArtDp, cfg.artCornerPercent, colors.pillBg)
                            GlanceSpacer(GlanceModifier.height(10.dp))
                        }

                        GlanceColumn(
                            modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>()),
                            horizontalAlignment = GlanceAlignment.Horizontal.CenterHorizontally
                        ) {
                            GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), titleSp, GlanceFontWeight.Bold, textAlign = GlanceTextAlign.Center), maxLines = 1)
                            GlanceText(snap.artist, style = GlanceTextStyle(ColorProvider(colors.textSecondary), artistSp, textAlign = GlanceTextAlign.Center), maxLines = 1)
                        }
                    } else {
                        GlanceRow(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = GlanceAlignment.Vertical.CenterVertically) {
                            if (cfg.showAlbumArt) {
                                LuxuryArtTile(art, heroArtDp, cfg.artCornerPercent, colors.pillBg)
                                GlanceSpacer(GlanceModifier.width(12.dp))
                            }
                            GlanceColumn(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                                if (cfg.showSourceBadge) {
                                    GlanceText("▶ ${cfg.shortSourceChip().uppercase()}", style = GlanceTextStyle(ColorProvider(colors.accent), 10.sp, GlanceFontWeight.Bold), maxLines = 1, modifier = GlanceModifier.clickable(switchSourceAction))
                                }
                                GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), titleSp, GlanceFontWeight.Bold), maxLines = 1)
                                GlanceText(snap.artist, style = GlanceTextStyle(ColorProvider(colors.textSecondary), artistSp), maxLines = 1)
                            }
                            if (cfg.showFavorite) {
                                LuxuryGlanceButton(if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF, heartTintArgb, safeIconDp, cfg.buttonStyle, glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null, action = favAction)
                            }
                        }
                    }

                    GlanceSpacer(GlanceModifier.defaultWeight())

                    if (cfg.showProgressBar) {
                        val barBmp = MelovishGlassPlateRenderer.renderProgressBar(
                            progressStyle = cfg.progressStyle,
                            fraction = snap.progressFraction,
                            accentArgb = accentArgb,
                            trackArgb = colors.trackBgArgb,
                            isDark = colors.isDark,
                            widthPx = 260,
                            heightPx = (safeProgressDp.value * 1.4f).roundToInt().coerceIn(14, 34),
                            seed = snap.songId
                        )
                        GlanceImage(
                            provider = ImageProvider(barBmp),
                            contentDescription = null,
                            modifier = GlanceModifier.fillMaxWidth().height(safeProgressDp),
                            contentScale = GlanceContentScale.FillBounds
                        )
                        if (cfg.showTimestamps) {
                            GlanceRow(modifier = GlanceModifier.fillMaxWidth()) {
                                GlanceText(formatWidgetTime(snap.positionMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 10.sp))
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                GlanceText(formatWidgetRemaining(snap.positionMs, snap.durationMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 10.sp))
                            }
                        }
                        GlanceSpacer(GlanceModifier.height(6.dp))
                    }

                    // Frosted Floating Control Dock
                    GlanceRow(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(22.dp)
                            .background(colors.pillBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        if (cfg.showShuffleRepeat) {
                            LuxuryGlanceButton(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = shuffleAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                        }
                        LuxuryGlanceButton(WidgetVectorGlyph.PREV, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = prevAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceButton(playGlyph, colors.heroBtnFgArgb, safePlayDp, cfg.buttonStyle, isHeroPlay = true, bgArgb = colors.heroBtnBgArgb, ringStrokeArgb = colors.heroBtnRingArgb, glowArgb = colors.heroBtnGlowArgb, action = playAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceButton(WidgetVectorGlyph.NEXT, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = nextAction)
                        if (cfg.showShuffleRepeat) {
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceButton(repeatGlyph, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = repeatAction)
                        }
                    }

                    if (isTallCard && cfg.showVolumeControls) {
                        GlanceSpacer(GlanceModifier.height(8.dp))
                        GlanceRow(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = GlanceAlignment.Vertical.CenterVertically) {
                            LuxuryGlanceButton(WidgetVectorGlyph.VOL_DOWN, secondaryTintArgb, 26.dp, cfg.buttonStyle, bgArgb = colors.pillBg.toArgb(), action = volDownAction)
                            GlanceSpacer(GlanceModifier.width(8.dp))
                            val volBmp = MelovishGlassPlateRenderer.renderProgressBar(WidgetProgressStyle.VOLUME_PILL, snap.volumeFraction, accentArgb, colors.trackBgArgb, colors.isDark, 180, 14)
                            GlanceImage(provider = ImageProvider(volBmp), contentDescription = null, modifier = GlanceModifier.defaultWeight().height(10.dp), contentScale = GlanceContentScale.FillBounds)
                            GlanceSpacer(GlanceModifier.width(8.dp))
                            LuxuryGlanceButton(WidgetVectorGlyph.VOL_UP, secondaryTintArgb, 26.dp, cfg.buttonStyle, bgArgb = colors.pillBg.toArgb(), action = volUpAction)
                        }
                    }

                    if (isTallCard && cfg.showMiniQueue && snap.upNextTracks.isNotEmpty()) {
                        GlanceSpacer(GlanceModifier.height(8.dp))
                        snap.upNextTracks.take(2).forEachIndexed { idx, tr ->
                            GlanceRow(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .cornerRadius(11.dp)
                                    .background(colors.pillBg)
                                    .clickable(act(MelovishWidgetActionCallback.ACT_PLAY_TRACK, tr.id))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                            ) {
                                GlanceText("▶ ", style = GlanceTextStyle(ColorProvider(colors.accent), 10.5.sp, GlanceFontWeight.Bold))
                                GlanceText("${tr.title} • ${tr.artist}", style = GlanceTextStyle(ColorProvider(colors.textPrimary), 11.5.sp, GlanceFontWeight.Medium), maxLines = 1)
                            }
                            if (idx == 0) GlanceSpacer(GlanceModifier.height(4.dp))
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // TEMPLATE 4: FULL-BLEED AURA (Huge Typography + Oversized Controls)
            // -----------------------------------------------------------------
            WidgetTemplateStyle.FULL_BLEED_AURA -> {
                GlanceColumn(
                    modifier = GlanceModifier.fillMaxSize().padding(padDp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    GlanceRow(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = GlanceAlignment.Vertical.CenterVertically) {
                        if (cfg.showAlbumArt) {
                            val miniArt = cfg.artSizeDp.toFloat().coerceIn(44f, innerH * 0.48f).dp
                            LuxuryArtTile(art, miniArt, cfg.artCornerPercent, colors.pillBg)
                            GlanceSpacer(GlanceModifier.width(12.dp))
                        }
                        GlanceColumn(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                            if (cfg.showSourceBadge) {
                                GlanceText("▶ ${cfg.shortSourceChip().uppercase()}", style = GlanceTextStyle(ColorProvider(colors.accent), 10.sp, GlanceFontWeight.Bold), maxLines = 1, modifier = GlanceModifier.clickable(switchSourceAction))
                            }
                            GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), titleSp, GlanceFontWeight.Bold), maxLines = 1)
                            GlanceText(snap.artist, style = GlanceTextStyle(ColorProvider(colors.textSecondary), artistSp), maxLines = 1)
                        }
                        if (cfg.showFavorite) {
                            LuxuryGlanceButton(if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF, heartTintArgb, safeIconDp, cfg.buttonStyle, glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null, action = favAction)
                        }
                    }

                    GlanceSpacer(GlanceModifier.defaultWeight())

                    if (cfg.showProgressBar) {
                        val barBmp = MelovishGlassPlateRenderer.renderProgressBar(
                            progressStyle = cfg.progressStyle,
                            fraction = snap.progressFraction,
                            accentArgb = accentArgb,
                            trackArgb = colors.trackBgArgb,
                            isDark = colors.isDark,
                            widthPx = 280,
                            heightPx = (safeProgressDp.value * 1.4f).roundToInt().coerceIn(14, 34),
                            seed = snap.songId
                        )
                        GlanceImage(
                            provider = ImageProvider(barBmp),
                            contentDescription = null,
                            modifier = GlanceModifier.fillMaxWidth().height(safeProgressDp),
                            contentScale = GlanceContentScale.FillBounds
                        )
                        if (cfg.showTimestamps) {
                            GlanceRow(modifier = GlanceModifier.fillMaxWidth()) {
                                GlanceText(formatWidgetTime(snap.positionMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 10.sp))
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                GlanceText(formatWidgetTime(snap.durationMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 10.sp))
                            }
                        }
                    }

                    GlanceSpacer(GlanceModifier.defaultWeight())

                    GlanceRow(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = GlanceAlignment.Vertical.CenterVertically) {
                        if (cfg.showShuffleRepeat) {
                            LuxuryGlanceButton(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = shuffleAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                        }
                        LuxuryGlanceButton(WidgetVectorGlyph.PREV, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = prevAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceButton(playGlyph, colors.heroBtnFgArgb, safePlayDp, cfg.buttonStyle, isHeroPlay = true, bgArgb = colors.heroBtnBgArgb, ringStrokeArgb = colors.heroBtnRingArgb, glowArgb = colors.heroBtnGlowArgb, action = playAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceButton(WidgetVectorGlyph.NEXT, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = nextAction)
                        if (cfg.showShuffleRepeat) {
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceButton(repeatGlyph, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = repeatAction)
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // TEMPLATE 5: SMART COLLECTION CARD (SearchScreen Luxury Aesthetic)
            // -----------------------------------------------------------------
            WidgetTemplateStyle.SMART_COLLECTION -> {
                val artDp = cfg.artSizeDp.toFloat().coerceIn(56f, innerH * 0.56f).dp
                GlanceColumn(
                    modifier = GlanceModifier.fillMaxSize().padding(padDp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    GlanceRow(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = GlanceAlignment.Vertical.CenterVertically) {
                        if (cfg.showAlbumArt) {
                            LuxuryArtTile(art, artDp, cfg.artCornerPercent, colors.pillBg)
                            GlanceSpacer(GlanceModifier.width(12.dp))
                        }
                        GlanceColumn(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                            if (cfg.showSourceBadge) {
                                GlanceBox(
                                    modifier = GlanceModifier
                                        .cornerRadius(9.dp)
                                        .background(colors.pillBg)
                                        .clickable(switchSourceAction)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    GlanceText("▶ ${cfg.shortSourceChip().uppercase()}", style = GlanceTextStyle(ColorProvider(colors.accent), 9.5.sp, GlanceFontWeight.Bold), maxLines = 1)
                                }
                                GlanceSpacer(GlanceModifier.height(3.dp))
                            }
                            GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), titleSp, GlanceFontWeight.Bold), maxLines = 1)
                            GlanceText(snap.artist, style = GlanceTextStyle(ColorProvider(colors.textSecondary), artistSp), maxLines = 1)
                        }
                        if (cfg.showFavorite) {
                            LuxuryGlanceButton(
                                glyph = if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
                                tintArgb = heartTintArgb,
                                sizeDp = safeIconDp,
                                buttonStyle = cfg.buttonStyle,
                                bgArgb = colors.pillBg.toArgb(),
                                glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null,
                                action = favAction
                            )
                        }
                    }

                    GlanceSpacer(GlanceModifier.defaultWeight())

                    if (cfg.showProgressBar) {
                        val barBmp = MelovishGlassPlateRenderer.renderProgressBar(
                            progressStyle = cfg.progressStyle,
                            fraction = snap.progressFraction,
                            accentArgb = accentArgb,
                            trackArgb = colors.trackBgArgb,
                            isDark = colors.isDark,
                            widthPx = 260,
                            heightPx = (safeProgressDp.value * 1.4f).roundToInt().coerceIn(14, 34),
                            seed = snap.songId
                        )
                        GlanceImage(
                            provider = ImageProvider(barBmp),
                            contentDescription = null,
                            modifier = GlanceModifier.fillMaxWidth().height(safeProgressDp),
                            contentScale = GlanceContentScale.FillBounds
                        )
                        if (cfg.showTimestamps) {
                            GlanceRow(modifier = GlanceModifier.fillMaxWidth()) {
                                GlanceText(formatWidgetTime(snap.positionMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 10.sp))
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                GlanceText(formatWidgetTime(snap.durationMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 10.sp))
                            }
                        }
                    }

                    GlanceSpacer(GlanceModifier.defaultWeight())

                    GlanceRow(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = GlanceAlignment.Vertical.CenterVertically) {
                        if (cfg.showShuffleRepeat) {
                            LuxuryGlanceButton(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = shuffleAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                        }
                        LuxuryGlanceButton(WidgetVectorGlyph.PREV, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = prevAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceButton(playGlyph, colors.heroBtnFgArgb, safePlayDp, cfg.buttonStyle, isHeroPlay = true, bgArgb = colors.heroBtnBgArgb, ringStrokeArgb = colors.heroBtnRingArgb, glowArgb = colors.heroBtnGlowArgb, action = playAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceButton(WidgetVectorGlyph.NEXT, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = nextAction)
                        if (cfg.showOutputPill) {
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceButton(WidgetVectorGlyph.AUDIO_OUTPUT, secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = actionStartActivity<MainActivity>())
                        } else if (cfg.showShuffleRepeat) {
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceButton(repeatGlyph, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = repeatAction)
                        }
                    }
                }
            }

            // -----------------------------------------------------------------
            // TEMPLATE 1: EDGE ART CARD (Full-Height Left Cover + Bold Right Deck)
            // -----------------------------------------------------------------
            else -> {
                val maxArt = min(innerH, innerW * 0.42f)
                val artDp = cfg.artSizeDp.toFloat().coerceIn(58f, maxArt).dp
                GlanceRow(
                    modifier = GlanceModifier.fillMaxSize().padding(padDp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    if (cfg.showAlbumArt) {
                        LuxuryArtTile(art, artDp, cfg.artCornerPercent, colors.pillBg)
                        GlanceSpacer(GlanceModifier.width(12.dp))
                    }

                    GlanceColumn(
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            GlanceColumn(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                                if (cfg.showSourceBadge) {
                                    GlanceText(
                                        text = "▶ ${cfg.shortSourceChip().uppercase()}",
                                        style = GlanceTextStyle(ColorProvider(colors.accent), 9.5.sp, GlanceFontWeight.Bold),
                                        maxLines = 1,
                                        modifier = GlanceModifier.clickable(switchSourceAction)
                                    )
                                }
                                GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), titleSp, GlanceFontWeight.Bold), maxLines = 1)
                                GlanceText(snap.artist, style = GlanceTextStyle(ColorProvider(colors.textSecondary), artistSp), maxLines = 1)
                            }
                            if (cfg.showFavorite) {
                                GlanceSpacer(GlanceModifier.width(4.dp))
                                LuxuryGlanceButton(
                                    glyph = if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
                                    tintArgb = heartTintArgb,
                                    sizeDp = safeSecondaryIconDp,
                                    buttonStyle = cfg.buttonStyle,
                                    glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null,
                                    action = favAction
                                )
                            }
                        }

                        GlanceSpacer(GlanceModifier.defaultWeight())

                        if (cfg.showProgressBar) {
                            val barBmp = MelovishGlassPlateRenderer.renderProgressBar(
                                progressStyle = cfg.progressStyle,
                                fraction = snap.progressFraction,
                                accentArgb = accentArgb,
                                trackArgb = colors.trackBgArgb,
                                isDark = colors.isDark,
                                widthPx = 220,
                                heightPx = (safeProgressDp.value * 1.4f).roundToInt().coerceIn(14, 34),
                                seed = snap.songId
                            )
                            GlanceImage(
                                provider = ImageProvider(barBmp),
                                contentDescription = null,
                                modifier = GlanceModifier.fillMaxWidth().height(safeProgressDp),
                                contentScale = GlanceContentScale.FillBounds
                            )
                            if (cfg.showTimestamps) {
                                GlanceRow(modifier = GlanceModifier.fillMaxWidth()) {
                                    GlanceText(formatWidgetTime(snap.positionMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 9.5.sp))
                                    GlanceSpacer(GlanceModifier.defaultWeight())
                                    GlanceText(formatWidgetTime(snap.durationMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 9.5.sp))
                                }
                            }
                            GlanceSpacer(GlanceModifier.defaultWeight())
                        }

                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            if (cfg.showShuffleRepeat) {
                                LuxuryGlanceButton(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = shuffleAction)
                                GlanceSpacer(GlanceModifier.defaultWeight())
                            }
                            LuxuryGlanceButton(WidgetVectorGlyph.PREV, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = prevAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceButton(playGlyph, colors.heroBtnFgArgb, safePlayDp, cfg.buttonStyle, isHeroPlay = true, bgArgb = colors.heroBtnBgArgb, ringStrokeArgb = colors.heroBtnRingArgb, glowArgb = colors.heroBtnGlowArgb, action = playAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceButton(WidgetVectorGlyph.NEXT, primaryTintArgb, safeIconDp, cfg.buttonStyle, action = nextAction)
                            if (cfg.showShuffleRepeat) {
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                LuxuryGlanceButton(repeatGlyph, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryTintArgb, safeSecondaryIconDp, cfg.buttonStyle, action = repeatAction)
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 8. REACTIVE GLANCE WIDGET PROVIDERS (EACH WIDGET ID 100% INDEPENDENT)
// =========================================================================

@UnstableApi
abstract class BaseMelovishGlanceWidget(
    private val defaultTemplate: WidgetTemplateStyle
) : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = try { GlanceAppWidgetManager(context).getAppWidgetId(id) } catch (_: Exception) { -1 }
        provideContent {
            val prefs = currentState<Preferences>()
            val rev = prefs[MelovishWidgetStore.KEY_GLANCE_REV] ?: 0L
            val cfg = MelovishWidgetStore.loadWidgetConfig(context, appWidgetId, defaultTemplate)
            val rawSnap = MelovishWidgetStore.loadSnapshot(context)
            val snap = rawSnap.copy(
                isPlaying = prefs[MelovishWidgetStore.KEY_GLANCE_PLAYING] ?: rawSnap.isPlaying,
                isFavorite = prefs[MelovishWidgetStore.KEY_GLANCE_FAV] ?: rawSnap.isFavorite
            )
            val art = MelovishWidgetStore.loadArtBitmap(context)
            MelovishLuxuryWidgetRoot(
                appWidgetId = appWidgetId,
                cfg = cfg,
                snap = snap,
                art = art,
                stateRev = rev
            )
        }
    }
}

@UnstableApi
class MelovishWidget4x1 : BaseMelovishGlanceWidget(WidgetTemplateStyle.LIQUID_PILL)

@UnstableApi
class MelovishWidget4x1Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x1()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { MelovishWidgetStore.deleteWidgetConfig(context, it) }
    }
}

@UnstableApi
class MelovishWidget4x2 : BaseMelovishGlanceWidget(WidgetTemplateStyle.EDGE_CARD)

@UnstableApi
class MelovishWidget4x2Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x2()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { MelovishWidgetStore.deleteWidgetConfig(context, it) }
    }
}

@UnstableApi
class MelovishWidget4x4 : BaseMelovishGlanceWidget(WidgetTemplateStyle.HERO_POSTER)

@UnstableApi
class MelovishWidget4x4Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x4()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { MelovishWidgetStore.deleteWidgetConfig(context, it) }
    }
}

@UnstableApi
class MelovishWidgetCustom : BaseMelovishGlanceWidget(WidgetTemplateStyle.SMART_COLLECTION)

@UnstableApi
class MelovishWidgetCustomReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidgetCustom()
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { MelovishWidgetStore.deleteWidgetConfig(context, it) }
    }
}

// =========================================================================
// 📌 9. NATIVE LONG-PRESS HOME-SCREEN WIDGET CONFIGURATION ACTIVITY
// =========================================================================

@UnstableApi
class MelovishWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val defaultTemplate = resolveDefaultTemplateForWidgetId(appWidgetId)
        val initialConfig = MelovishWidgetStore.loadWidgetConfig(this, appWidgetId, defaultTemplate)
        val manager = MusicManager.activeInstance
        val snap = MelovishWidgetStore.loadSnapshot(this)
        val bgColor = if (manager != null) {
            manager.getCurrentBackgroundColor()
        } else {
            if (snap.isDarkMode) Color(0xFF070A12) else Color(0xFFF6F7FB)
        }

        setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                WidgetInstanceEditorScreen(
                    manager = manager,
                    initialConfig = initialConfig,
                    targetWidgetId = appWidgetId,
                    isHomeScreenConfigMode = true,
                    onConfigSaved = { savedCfg ->
                        MelovishWidgetStore.saveWidgetConfig(this@MelovishWidgetConfigActivity, savedCfg)
                        setResult(
                            Activity.RESULT_OK,
                            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        )
                        finish()
                    },
                    onBack = {
                        finish()
                    }
                )
            }
        }
    }

    private fun resolveDefaultTemplateForWidgetId(appWidgetId: Int): WidgetTemplateStyle {
        val providerName = try {
            AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider?.className
        } catch (_: Exception) { null }
        return when {
            providerName?.contains("4x1") == true -> WidgetTemplateStyle.LIQUID_PILL
            providerName?.contains("4x4") == true -> WidgetTemplateStyle.HERO_POSTER
            providerName?.contains("Custom") == true -> WidgetTemplateStyle.SMART_COLLECTION
            else -> WidgetTemplateStyle.EDGE_CARD
        }
    }
}
// --- END OF PART 2 (Append Part 3 directly below this line) ---
// =========================================================================
// 📌 10. IN-APP WIDGET STUDIO (PLACED WIDGETS MANAGER + CREATE & DIRECT PIN)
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

    var placedWidgets by remember { mutableStateOf(MelovishWidgetStore.listPlacedWidgets(context)) }
    // -1 = Create New Draft (can Pin directly to Home Screen); >0 = editing that exact Home Screen widget ID
    var selectedWidgetId by remember {
        mutableIntStateOf(placedWidgets.firstOrNull()?.appWidgetId ?: -1)
    }

    LaunchedEffect(Unit) {
        MelovishMultiQueueManager.init(context)
        placedWidgets = MelovishWidgetStore.listPlacedWidgets(context)
    }

    val activeInitialConfig = remember(selectedWidgetId, placedWidgets) {
        if (selectedWidgetId > 0) {
            placedWidgets.find { it.appWidgetId == selectedWidgetId }?.config
                ?: MelovishWidgetStore.loadWidgetConfig(context, selectedWidgetId)
        } else {
            MelovishWidgetStore.loadStudioDraft(context)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Placed Widgets + Create New Strip
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 4.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "studio_create_new_pill") {
                val isSel = selectedWidgetId == -1
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                        .border(1.3.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(16.dp))
                        .pressScale()
                        .clickable {
                            manager.triggerHapticFeedback(false)
                            selectedWidgetId = -1
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = "+ CREATE & PLACE",
                        color = if (isSel) accent else Color(0xFF64748B),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp
                    )
                    Text(
                        text = "New Custom Widget",
                        color = textColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            items(placedWidgets, key = { it.appWidgetId }) { placed ->
                val isSel = selectedWidgetId == placed.appWidgetId
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                        .border(1.3.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(16.dp))
                        .pressScale()
                        .clickable {
                            manager.triggerHapticFeedback(false)
                            selectedWidgetId = placed.appWidgetId
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = "${placed.sizeLabel.uppercase()} • #${placed.appWidgetId}",
                        color = if (isSel) accent else Color(0xFF64748B),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "${placed.config.template.label} • ${placed.config.shortSourceChip()}",
                        color = textColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        WidgetInstanceEditorScreen(
            manager = manager,
            initialConfig = activeInitialConfig,
            targetWidgetId = selectedWidgetId,
            isHomeScreenConfigMode = false,
            onConfigSaved = { saved ->
                MelovishWidgetStore.saveWidgetConfig(context, saved)
                placedWidgets = MelovishWidgetStore.listPlacedWidgets(context)
            },
            onWidgetPinned = {
                placedWidgets = MelovishWidgetStore.listPlacedWidgets(context)
            },
            onBack = onBack
        )
    }
}

// =========================================================================
// 📌 11. SHARED GRANULAR PER-WIDGET STUDIO EDITOR (IN-APP & HOME-SCREEN EDIT)
// =========================================================================

@UnstableApi
@Composable
fun WidgetInstanceEditorScreen(
    manager: MusicManager?,
    initialConfig: WidgetInstanceConfig,
    targetWidgetId: Int,
    isHomeScreenConfigMode: Boolean,
    onConfigSaved: (WidgetInstanceConfig) -> Unit,
    onWidgetPinned: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val liveSnapshot = remember(manager?.currentSong?.id, manager?.isPlaying, manager?.isDarkMode, manager?.accentColor) {
        MelovishWidgetStore.loadSnapshot(context)
    }

    val isDark = manager?.isDarkMode ?: liveSnapshot.isDarkMode
    val textColor = manager?.getCurrentTextColor() ?: if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val cardBg = manager?.getCurrentSurfaceColor() ?: if (isDark) Color(0xCC11192A) else Color(0xF0FFFFFF)
    val accent = manager?.accentColor ?: Color(liveSnapshot.accentArgb)
    val glassBorderBrush = manager?.getGlassBorderBrush() ?: remember(isDark) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (isDark) 0.24f else 0.78f),
                Color.White.copy(alpha = if (isDark) 0.08f else 0.30f)
            )
        )
    }
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    var cfg by remember(targetWidgetId, initialConfig.appWidgetId) { mutableStateOf(initialConfig) }
    var previewSize by remember(targetWidgetId) {
        mutableStateOf(
            when (initialConfig.template) {
                WidgetTemplateStyle.LIQUID_PILL -> WidgetPinTargetSize.SIZE_4X1
                WidgetTemplateStyle.HERO_POSTER -> WidgetPinTargetSize.SIZE_4X4
                else -> WidgetPinTargetSize.SIZE_4X2
            }
        )
    }
    var selectedDragElement by remember { mutableStateOf(FreeformElementKey.ART) }
    var showCustomColorWheel by remember { mutableStateOf(cfg.tintMode == WidgetTintMode.CUSTOM_COLOR) }

    LaunchedEffect(Unit) {
        MelovishMultiQueueManager.init(context)
    }

    val activeSong = manager?.currentSong
    var previewArt by remember(activeSong?.id) {
        mutableStateOf(
            activeSong?.let { manager.getCachedAlbumArt(it.id) } ?: MelovishWidgetStore.loadArtBitmap(context)
        )
    }
    LaunchedEffect(activeSong?.id) {
        if (activeSong != null && manager != null && (previewArt == null || previewArt?.isRecycled == true)) {
            previewArt = manager.loadAlbumArtAsync(activeSong) ?: MelovishWidgetStore.loadArtBitmap(context)
        }
    }
    val safePreviewArt = previewArt?.takeIf { !it.isRecycled }

    val allFolders = remember(manager?.libraryVersion) { manager?.getSortedFolders() ?: emptyList() }
    val allPlaylists = remember(manager?.customPlaylists?.size) { manager?.customPlaylists?.toList() ?: emptyList() }
    val savedQueueSlots = MelovishMultiQueueManager.queues.toList()
    val recentQueueSnapshots = MelovishMultiQueueManager.recentQueues.toList()

    fun haptic(heavy: Boolean = false) {
        manager?.triggerHapticFeedback(heavy)
    }

    fun updateCfg(transform: (WidgetInstanceConfig) -> WidgetInstanceConfig) {
        val next = transform(cfg).copy(appWidgetId = targetWidgetId)
        cfg = next
        if (!isHomeScreenConfigMode) {
            MelovishWidgetStore.saveWidgetConfig(context, next)
        }
    }

    val quickTintSwatches = remember {
        listOf(
            Color(0xFF7C3AED),
            Color(0xFFFF2D78),
            Color(0xFF0EA5E9),
            Color(0xFF10B981),
            Color(0xFFF59E0B),
            Color(0xFFEF4444),
            Color(0xFF1E293B),
            Color(0xFFF8FAFC)
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                GlassBackButton(
                    isDark = isDark,
                    onClick = {
                        haptic(false)
                        onBack()
                    }
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = when {
                            isHomeScreenConfigMode -> "Edit Home Widget #$targetWidgetId"
                            targetWidgetId > 0 -> "Editing Widget #$targetWidgetId"
                            else -> "Luxury Widget Studio"
                        },
                        color = textColor,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (targetWidgetId > 0) {
                            "Changes affect only this widget"
                        } else {
                            "Custom glass, live light & drag-and-drop"
                        },
                        color = Color(0xFF64748B),
                        fontSize = 11.5.sp
                    )
                }
            }

            if (isHomeScreenConfigMode) {
                Button(
                    onClick = {
                        haptic(true)
                        onConfigSaved(cfg.copy(appWidgetId = targetWidgetId))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(38.dp).pressScale()
                ) {
                    Text("Save", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 2.dp, bottom = 130.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // =================================================================
            // 1. LIVE INTERACTIVE PREVIEW CANVAS (WITH OPTIONAL DRAG-AND-DROP)
            // =================================================================
            item(key = "editor_live_preview") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(
                                listOf(
                                    WidgetPinTargetSize.SIZE_4X1,
                                    WidgetPinTargetSize.SIZE_4X2,
                                    WidgetPinTargetSize.SIZE_4X4
                                ),
                                key = { it.name }
                            ) { sz ->
                                val sel = previewSize == sz
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) accent else cardBg)
                                        .border(1.1.dp, if (sel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(10.dp))
                                        .clickable {
                                            haptic(false)
                                            previewSize = sz
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(sz.gridLabel, color = if (sel) Color.White else textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (cfg.freeformEnabled) accent.copy(alpha = 0.22f) else cardBg)
                                .border(1.1.dp, if (cfg.freeformEnabled) accentBorderBrush else glassBorderBrush, RoundedCornerShape(10.dp))
                                .clickable {
                                    haptic(true)
                                    updateCfg { it.copy(freeformEnabled = !it.freeformEnabled) }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (cfg.freeformEnabled) "✋ Drag: ON" else "✋ Drag Layout",
                                color = if (cfg.freeformEnabled) accent else textColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    // Live Wallpaper Backing + Exact Widget Preview
                    val previewHeightDp = when (previewSize) {
                        WidgetPinTargetSize.SIZE_4X1 -> 84.dp
                        WidgetPinTargetSize.SIZE_4X4 -> 290.dp
                        else -> 168.dp
                    }

                    InteractiveWidgetPreviewCanvas(
                        cfg = cfg,
                        snap = liveSnapshot,
                        art = safePreviewArt,
                        previewHeight = previewHeightDp,
                        selectedElement = selectedDragElement,
                        accent = accent,
                        onSelectElement = { selectedDragElement = it },
                        onUpdateFreeform = { newFF -> updateCfg { it.copy(freeform = newFF) } }
                    )

                    // Element Width, Center Alignment & Reset when Drag-and-Drop is ON
                    AnimatedVisibility(
                        visible = cfg.freeformEnabled,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Drag any element directly on the preview above (snaps to center):",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(FreeformElementKey.values().toList(), key = { it.name }) { el ->
                                    val isSel = selectedDragElement == el
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isSel) accent else cardBg)
                                            .border(1.1.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(10.dp))
                                            .clickable {
                                                haptic(false)
                                                selectedDragElement = el
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(el.label, color = if (isSel) Color.White else textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            when (selectedDragElement) {
                                FreeformElementKey.META -> {
                                    StudioSliderRow(
                                        label = "Title Box Width",
                                        valueLabel = "${(cfg.freeform.metaWidthPct * 100).roundToInt()}%",
                                        value = cfg.freeform.metaWidthPct,
                                        range = 0.25f..0.96f,
                                        textColor = textColor,
                                        accent = accent,
                                        isDark = isDark
                                    ) { v -> updateCfg { it.copy(freeform = it.freeform.copy(metaWidthPct = v)) } }

                                    SettingSwitchRow(
                                        "↔️",
                                        "Center-Align Title & Artist",
                                        "Center text inside its dragged frame",
                                        cfg.freeform.metaAlignCenter,
                                        textColor,
                                        accent
                                    ) { centered -> updateCfg { it.copy(freeform = it.freeform.copy(metaAlignCenter = centered)) } }
                                }
                                FreeformElementKey.PROGRESS -> {
                                    StudioSliderRow(
                                        label = "Progress Bar Width",
                                        valueLabel = "${(cfg.freeform.progressWidthPct * 100).roundToInt()}%",
                                        value = cfg.freeform.progressWidthPct,
                                        range = 0.25f..0.96f,
                                        textColor = textColor,
                                        accent = accent,
                                        isDark = isDark
                                    ) { v -> updateCfg { it.copy(freeform = it.freeform.copy(progressWidthPct = v)) } }
                                }
                                FreeformElementKey.CONTROLS -> {
                                    StudioSliderRow(
                                        label = "Controls Bar Width",
                                        valueLabel = "${(cfg.freeform.controlsWidthPct * 100).roundToInt()}%",
                                        value = cfg.freeform.controlsWidthPct,
                                        range = 0.30f..0.98f,
                                        textColor = textColor,
                                        accent = accent,
                                        isDark = isDark
                                    ) { v -> updateCfg { it.copy(freeform = it.freeform.copy(controlsWidthPct = v)) } }
                                }
                                else -> Unit
                            }

                            Button(
                                onClick = {
                                    haptic(false)
                                    updateCfg { it.copy(freeform = FreeformLayoutSpec()) }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                border = BorderStroke(1.1.dp, glassBorderBrush),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(36.dp).pressScale()
                            ) {
                                Text("Reset Drag Positions", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // =================================================================
            // 2. 5 ZERO-WASTE STARTER TEMPLATES
            // =================================================================
            item(key = "editor_templates") {
                StudioSectionCard(
                    title = "Starter Templates",
                    subtitle = "Tap any layout for bold, edge-to-edge proportions, then customize freely below.",
                    textColor = textColor,
                    cardBg = cardBg,
                    glassBorderBrush = glassBorderBrush
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WidgetTemplateStyle.values().toList(), key = { it.name }) { tpl ->
                            val isSel = !cfg.freeformEnabled && cfg.template == tpl
                            Column(
                                modifier = Modifier
                                    .width(148.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(if (isSel) accent.copy(alpha = 0.20f) else cardBg)
                                    .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(15.dp))
                                    .pressScale()
                                    .clickable {
                                        haptic(false)
                                        val fresh = MelovishWidgetStore.templateConfig(tpl, targetWidgetId).copy(
                                            sourceType = cfg.sourceType,
                                            sourceValue = cfg.sourceValue,
                                            sourceDisplayLabel = cfg.sourceDisplayLabel,
                                            shuffleOnPlay = cfg.shuffleOnPlay
                                        )
                                        cfg = fresh
                                        previewSize = when (tpl) {
                                            WidgetTemplateStyle.LIQUID_PILL -> WidgetPinTargetSize.SIZE_4X1
                                            WidgetTemplateStyle.HERO_POSTER -> WidgetPinTargetSize.SIZE_4X4
                                            else -> WidgetPinTargetSize.SIZE_4X2
                                        }
                                        if (!isHomeScreenConfigMode) {
                                            MelovishWidgetStore.saveWidgetConfig(context, fresh)
                                        }
                                    }
                                    .padding(12.dp)
                            ) {
                                Text(tpl.label, color = if (isSel) accent else textColor, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(tpl.subtitle, color = Color(0xFF64748B), fontSize = 10.5.sp, maxLines = 2)
                            }
                        }
                    }
                }
            }

            // =================================================================
            // 3. SURFACE MATERIAL, BACKDROP BLUR & CUSTOM COLOUR TINT WHEEL
            // =================================================================
            item(key = "editor_surface_tint") {
                StudioSectionCard(
                    title = "Surface, Frosted Blur & Colour Tint",
                    subtitle = "Dial anything from flat minimal to frosted dialog blur, 3D sculpted glass, or Smart Card glow.",
                    textColor = textColor,
                    cardBg = cardBg,
                    glassBorderBrush = glassBorderBrush
                ) {
                    Text("Surface Style", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WidgetSurfaceMaterial.values().toList(), key = { it.name }) { mat ->
                            val isSel = cfg.material == mat
                            StudioChip(
                                label = mat.label,
                                selected = isSel,
                                accent = accent,
                                textColor = textColor,
                                cardBg = cardBg,
                                accentBorderBrush = accentBorderBrush,
                                glassBorderBrush = glassBorderBrush
                            ) {
                                haptic(false)
                                updateCfg {
                                    when (mat) {
                                        WidgetSurfaceMaterial.FLAT_MINIMAL -> it.copy(material = mat, depth3D = 0f, prismSheen = 0f, frostGrain = 0f)
                                        WidgetSurfaceMaterial.GLASS_3D -> it.copy(material = mat, depth3D = 0.85f, prismSheen = 0.78f)
                                        WidgetSurfaceMaterial.FROSTED_DIALOG -> it.copy(material = mat, frostGrain = 0.55f, surfaceOpacity = 0.62f)
                                        WidgetSurfaceMaterial.SMART_CARD -> it.copy(material = mat, surfaceOpacity = 0.86f, tintStrength = 0.78f, depth3D = 0.68f)
                                        else -> it.copy(material = mat)
                                    }
                                }
                            }
                        }
                    }

                    Text("Backdrop & Blur Layer", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WidgetBackdropMode.values().toList(), key = { it.name }) { bd ->
                            StudioChip(
                                label = bd.label,
                                selected = cfg.backdropMode == bd,
                                accent = accent,
                                textColor = textColor,
                                cardBg = cardBg,
                                accentBorderBrush = accentBorderBrush,
                                glassBorderBrush = glassBorderBrush
                            ) {
                                haptic(false)
                                updateCfg { it.copy(backdropMode = bd) }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = cfg.backdropMode == WidgetBackdropMode.ALBUM_BLUR,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        StudioSliderRow(
                            label = "Album Art Blur Strength",
                            valueLabel = "${(cfg.blurIntensity * 100).roundToInt()}%",
                            value = cfg.blurIntensity,
                            range = 0.10f..1.0f,
                            textColor = textColor,
                            accent = accent,
                            isDark = isDark
                        ) { v -> updateCfg { it.copy(blurIntensity = v) } }
                    }

                    Text("Colour Tint Mode", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WidgetTintMode.values().toList(), key = { it.name }) { tm ->
                            StudioChip(
                                label = tm.label,
                                selected = cfg.tintMode == tm,
                                accent = accent,
                                textColor = textColor,
                                cardBg = cardBg,
                                accentBorderBrush = accentBorderBrush,
                                glassBorderBrush = glassBorderBrush
                            ) {
                                haptic(false)
                                showCustomColorWheel = (tm == WidgetTintMode.CUSTOM_COLOR)
                                updateCfg { it.copy(tintMode = tm) }
                            }
                        }
                    }

                    // Custom Colour Wheel + Swatches (matches Settings Accent Picker)
                    AnimatedVisibility(
                        visible = cfg.tintMode == WidgetTintMode.CUSTOM_COLOR || showCustomColorWheel,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(cardBg.copy(alpha = 0.7f))
                                .border(1.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Custom Glass Tint Colour", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(cfg.customTintArgb))
                                        .border(1.5.dp, Color.White, CircleShape)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                quickTintSwatches.forEach { sw ->
                                    val swArgb = sw.toArgb()
                                    val isSel = cfg.customTintArgb == swArgb
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(sw)
                                            .border(if (isSel) 2.2.dp else 1.dp, if (isSel) accent else Color.White.copy(alpha = 0.45f), CircleShape)
                                            .clickable {
                                                haptic(false)
                                                updateCfg { it.copy(tintMode = WidgetTintMode.CUSTOM_COLOR, customTintArgb = swArgb) }
                                            }
                                    )
                                }
                            }

                            InlineWidgetColorWheel(
                                currentColor = Color(cfg.customTintArgb),
                                onColorChanged = { picked ->
                                    updateCfg { it.copy(tintMode = WidgetTintMode.CUSTOM_COLOR, customTintArgb = picked.toArgb()) }
                                }
                            )
                        }
                    }

                    if (cfg.tintMode != WidgetTintMode.PURE_GLASS) {
                        StudioSliderRow(
                            label = "Colour Tint Intensity",
                            valueLabel = "${(cfg.tintStrength * 100).roundToInt()}%",
                            value = cfg.tintStrength,
                            range = 0f..1f,
                            textColor = textColor,
                            accent = accent,
                            isDark = isDark
                        ) { v -> updateCfg { it.copy(tintStrength = v) } }
                    }

                    Text("Text & Icon Contrast", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(0 to "Auto", 1 to "Light Text", 2 to "Dark Text"), key = { it.first }) { (mode, lbl) ->
                            StudioChip(
                                label = lbl,
                                selected = cfg.textColorMode == mode,
                                accent = accent,
                                textColor = textColor,
                                cardBg = cardBg,
                                accentBorderBrush = accentBorderBrush,
                                glassBorderBrush = glassBorderBrush
                            ) {
                                haptic(false)
                                updateCfg { it.copy(textColorMode = mode) }
                            }
                        }
                    }
                }
            }

            // =================================================================
            // 4. OPTICAL GLASS & 3D LIGHT PHYSICS SLIDERS
            // =================================================================
            item(key = "editor_optical_physics") {
                StudioSectionCard(
                    title = "Optical Glass & 3D Light Physics",
                    subtitle = "Full control from crystal transparent (0%) to solid opaque (100%).",
                    textColor = textColor,
                    cardBg = cardBg,
                    glassBorderBrush = glassBorderBrush
                ) {
                    StudioSliderRow(
                        label = "Surface Opacity (Clear ↔ Opaque)",
                        valueLabel = "${(cfg.surfaceOpacity * 100).roundToInt()}%",
                        value = cfg.surfaceOpacity,
                        range = 0f..1f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(surfaceOpacity = v) } }

                    StudioSliderRow(
                        label = "Frost & Diffusion Grain",
                        valueLabel = "${(cfg.frostGrain * 100).roundToInt()}%",
                        value = cfg.frostGrain,
                        range = 0f..1f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(frostGrain = v) } }

                    StudioSliderRow(
                        label = "3D Depth & Glass Bevel",
                        valueLabel = "${(cfg.depth3D * 100).roundToInt()}%",
                        value = cfg.depth3D,
                        range = 0f..1f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(depth3D = v) } }

                    StudioSliderRow(
                        label = "Light Bounce Angle",
                        valueLabel = "${cfg.lightAngleDeg.roundToInt()}°",
                        value = cfg.lightAngleDeg,
                        range = 0f..360f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark,
                        dotCount = 12
                    ) { v -> updateCfg { it.copy(lightAngleDeg = (v / 6f).roundToInt() * 6f) } }

                    StudioSliderRow(
                        label = "Prismatic Edge Sheen",
                        valueLabel = "${(cfg.prismSheen * 100).roundToInt()}%",
                        value = cfg.prismSheen,
                        range = 0f..1f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(prismSheen = v) } }

                    StudioSliderRow(
                        label = "Glass Border Thickness",
                        valueLabel = String.format("%.1fdp", cfg.borderWidthDp),
                        value = cfg.borderWidthDp,
                        range = 0f..3f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(borderWidthDp = (v * 5f).roundToInt() / 5f) } }

                    StudioSliderRow(
                        label = "Widget Corner Radius",
                        valueLabel = "${cfg.cornerRadiusDp}dp",
                        value = cfg.cornerRadiusDp.toFloat(),
                        range = 0f..36f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(cornerRadiusDp = v.roundToInt().coerceIn(0, 36)) } }

                    SettingSwitchRow(
                        "✨",
                        "Auto-Shift Light on Track Change",
                        "Subtly rotates specular glass light when songs switch",
                        cfg.autoShiftLightOnTrack,
                        textColor,
                        accent
                    ) { on ->
                        haptic(false)
                        updateCfg { it.copy(autoShiftLightOnTrack = on) }
                    }
                }
            }

            // =================================================================
            // 5. MODERN BUTTON SETS & PROGRESS BAR STYLE
            // =================================================================
            item(key = "editor_buttons_progress") {
                StudioSectionCard(
                    title = "Modern Button Set & Scrubber Style",
                    subtitle = "Choose crisp vector transport styles and progress bar design.",
                    textColor = textColor,
                    cardBg = cardBg,
                    glassBorderBrush = glassBorderBrush
                ) {
                    Text("Button & Play Control Design", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WidgetButtonStyle.values().toList(), key = { it.name }) { bs ->
                            StudioChip(
                                label = bs.label,
                                selected = cfg.buttonStyle == bs,
                                accent = accent,
                                textColor = textColor,
                                cardBg = cardBg,
                                accentBorderBrush = accentBorderBrush,
                                glassBorderBrush = glassBorderBrush
                            ) {
                                haptic(false)
                                updateCfg { it.copy(buttonStyle = bs) }
                            }
                        }
                    }

                    Text("Progress Bar Design", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            listOf(
                                WidgetProgressStyle.GLASS_ORB,
                                WidgetProgressStyle.WAVEFORM_BARS,
                                WidgetProgressStyle.SLEEK_PILL
                            ),
                            key = { it.name }
                        ) { ps ->
                            StudioChip(
                                label = ps.label,
                                selected = cfg.progressStyle == ps,
                                accent = accent,
                                textColor = textColor,
                                cardBg = cardBg,
                                accentBorderBrush = accentBorderBrush,
                                glassBorderBrush = glassBorderBrush
                            ) {
                                haptic(false)
                                updateCfg { it.copy(progressStyle = ps) }
                            }
                        }
                    }
                }
            }

            // =================================================================
            // 6. GRANULAR ELEMENT SIZING & SPACING SLIDERS
            // =================================================================
            item(key = "editor_granular_sizes") {
                StudioSectionCard(
                    title = "Granular Element Sizes & Spacing",
                    subtitle = "Scale album art, fonts, buttons, progress bar & padding exactly how big you want.",
                    textColor = textColor,
                    cardBg = cardBg,
                    glassBorderBrush = glassBorderBrush
                ) {
                    StudioSliderRow(
                        label = "Album Art Size",
                        valueLabel = "${cfg.artSizeDp}dp",
                        value = cfg.artSizeDp.toFloat(),
                        range = 40f..170f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(artSizeDp = v.roundToInt().coerceIn(40, 170)) } }

                    StudioSliderRow(
                        label = "Album Art Shape (Square ↔ Vinyl Disc)",
                        valueLabel = if (cfg.artCornerPercent >= 48) "Circle" else "${cfg.artCornerPercent}%",
                        value = cfg.artCornerPercent.toFloat(),
                        range = 0f..50f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(artCornerPercent = v.roundToInt().coerceIn(0, 50)) } }

                    StudioSliderRow(
                        label = "Song Title Font Size",
                        valueLabel = "${cfg.titleFontSp}sp",
                        value = cfg.titleFontSp.toFloat(),
                        range = 12f..28f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(titleFontSp = v.roundToInt().coerceIn(12, 28)) } }

                    StudioSliderRow(
                        label = "Artist Font Size",
                        valueLabel = "${cfg.artistFontSp}sp",
                        value = cfg.artistFontSp.toFloat(),
                        range = 10f..20f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(artistFontSp = v.roundToInt().coerceIn(10, 20)) } }

                    StudioSliderRow(
                        label = "Play / Pause Button Size",
                        valueLabel = "${cfg.playBtnSizeDp}dp",
                        value = cfg.playBtnSizeDp.toFloat(),
                        range = 36f..72f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(playBtnSizeDp = v.roundToInt().coerceIn(36, 72)) } }

                    StudioSliderRow(
                        label = "Skip & Action Icons Size",
                        valueLabel = "${cfg.actionIconSizeDp}dp",
                        value = cfg.actionIconSizeDp.toFloat(),
                        range = 22f..48f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(actionIconSizeDp = v.roundToInt().coerceIn(22, 48)) } }

                    StudioSliderRow(
                        label = "Progress / Waveform Height",
                        valueLabel = "${cfg.progressThicknessDp}dp",
                        value = cfg.progressThicknessDp.toFloat(),
                        range = 8f..28f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(progressThicknessDp = v.roundToInt().coerceIn(8, 28)) } }

                    StudioSliderRow(
                        label = "Inner Card Padding",
                        valueLabel = "${cfg.innerPaddingDp}dp",
                        value = cfg.innerPaddingDp.toFloat(),
                        range = 4f..22f,
                        textColor = textColor,
                        accent = accent,
                        isDark = isDark
                    ) { v -> updateCfg { it.copy(innerPaddingDp = v.roundToInt().coerceIn(4, 22)) } }
                }
            }

            // =================================================================
            // 7. VISIBLE CONTROLS TOGGLES
            // =================================================================
            item(key = "editor_visible_controls") {
                StudioSectionCard(
                    title = "Visible Elements & Controls",
                    subtitle = "Turn on only the controls you want on this widget.",
                    textColor = textColor,
                    cardBg = cardBg,
                    glassBorderBrush = glassBorderBrush
                ) {
                    SettingSwitchRow("🖼️", "Album Artwork", "Show album cover thumbnail", cfg.showAlbumArt, textColor, accent) {
                        haptic(false); updateCfg { c -> c.copy(showAlbumArt = it) }
                    }
                    SettingSwitchRow("🏷️", "Playback Source Pill", "1-tap chip to launch bound source", cfg.showSourceBadge, textColor, accent) {
                        haptic(false); updateCfg { c -> c.copy(showSourceBadge = it) }
                    }
                    SettingSwitchRow("━", "Progress / Waveform Bar", "Track progress bar or waveform", cfg.showProgressBar, textColor, accent) {
                        haptic(false); updateCfg { c -> c.copy(showProgressBar = it) }
                    }
                    SettingSwitchRow("⏱", "Timestamps", "Elapsed & total / remaining time", cfg.showTimestamps, textColor, accent) {
                        haptic(false); updateCfg { c -> c.copy(showTimestamps = it) }
                    }
                    SettingSwitchRow("❤", "Glowing Heart Button", "Like or unlike active song", cfg.showFavorite, textColor, accent) {
                        haptic(false); updateCfg { c -> c.copy(showFavorite = it) }
                    }
                    SettingSwitchRow("🔀", "Shuffle & Repeat", "Extra playback mode buttons", cfg.showShuffleRepeat, textColor, accent) {
                        haptic(false); updateCfg { c -> c.copy(showShuffleRepeat = it) }
                    }
                    SettingSwitchRow("🎧", "Audio Output Pill", "Active Phone / Buds / Speaker badge", cfg.showOutputPill, textColor, accent) {
                        haptic(false); updateCfg { c -> c.copy(showOutputPill = it) }
                    }
                    SettingSwitchRow("🔊", "Volume − / + Strip", "Direct volume control on tall widgets", cfg.showVolumeControls, textColor, accent) {
                        haptic(false); updateCfg { c -> c.copy(showVolumeControls = it) }
                    }
                    SettingSwitchRow("≡", "Mini Up-Next Queue", "Tap upcoming tracks on 4×4 Hero Poster", cfg.showMiniQueue, textColor, accent) {
                        haptic(false); updateCfg { c -> c.copy(showMiniQueue = it) }
                    }
                }
            }

            // =================================================================
            // 8. INDEPENDENT PLAYBACK SOURCE FOR THIS WIDGET
            // =================================================================
            item(key = "editor_playback_source") {
                StudioSectionCard(
                    title = "Independent Playback Source",
                    subtitle = "Choose what THIS widget plays on 1-tap — even after phone restart.",
                    textColor = textColor,
                    cardBg = cardBg,
                    glassBorderBrush = glassBorderBrush
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WidgetSourceType.values().toList(), key = { it.name }) { sType ->
                            StudioChip(
                                label = sType.label,
                                selected = cfg.sourceType == sType,
                                accent = accent,
                                textColor = textColor,
                                cardBg = cardBg,
                                accentBorderBrush = accentBorderBrush,
                                glassBorderBrush = glassBorderBrush
                            ) {
                                haptic(false)
                                val defaultVal = when (sType) {
                                    WidgetSourceType.SAVED_QUEUE -> savedQueueSlots.firstOrNull()?.id ?: MelovishMultiQueueManager.MAIN_QUEUE_ID
                                    WidgetSourceType.FOLDER -> allFolders.firstOrNull() ?: ""
                                    WidgetSourceType.PLAYLIST -> allPlaylists.firstOrNull()?.id ?: ""
                                    else -> ""
                                }
                                val defaultLbl = when (sType) {
                                    WidgetSourceType.SAVED_QUEUE -> savedQueueSlots.firstOrNull()?.name ?: "Main"
                                    WidgetSourceType.FOLDER -> defaultVal.ifBlank { "Select Folder" }
                                    WidgetSourceType.PLAYLIST -> allPlaylists.firstOrNull()?.name ?: "Select Playlist"
                                    else -> sType.label
                                }
                                updateCfg {
                                    it.copy(
                                        sourceType = sType,
                                        sourceValue = defaultVal,
                                        sourceDisplayLabel = defaultLbl
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = cfg.sourceType == WidgetSourceType.SAVED_QUEUE,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Independent Saved Queues:", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(savedQueueSlots, key = { it.id }) { slot ->
                                    val isSel = cfg.sourceValue == slot.id
                                    val count = if (manager != null && slot.id == MelovishMultiQueueManager.activeQueueId) manager.playbackQueue.size else slot.songIds.size
                                    StudioChip(
                                        label = "${if (slot.isLocked) "🔒 " else "📚 "}${slot.name} ($count)",
                                        selected = isSel,
                                        accent = accent,
                                        textColor = textColor,
                                        cardBg = cardBg,
                                        accentBorderBrush = accentBorderBrush,
                                        glassBorderBrush = glassBorderBrush
                                    ) {
                                        haptic(false)
                                        updateCfg { it.copy(sourceValue = slot.id, sourceDisplayLabel = slot.name) }
                                    }
                                }
                            }
                            if (recentQueueSnapshots.isNotEmpty()) {
                                Text("Last 6 Playing Sessions:", color = Color(0xFF64748B), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(recentQueueSnapshots, key = { it.id }) { rSnap ->
                                        StudioChip(
                                            label = "🕒 ${rSnap.label} (${rSnap.songIds.size})",
                                            selected = cfg.sourceValue == rSnap.id,
                                            accent = accent,
                                            textColor = textColor,
                                            cardBg = cardBg,
                                            accentBorderBrush = accentBorderBrush,
                                            glassBorderBrush = glassBorderBrush
                                        ) {
                                            haptic(false)
                                            updateCfg { it.copy(sourceValue = rSnap.id, sourceDisplayLabel = rSnap.label) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = cfg.sourceType == WidgetSourceType.FOLDER,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Select Folder:", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            if (allFolders.isEmpty()) {
                                Text("Open Melovish once to load your music folders.", color = Color(0xFF64748B), fontSize = 12.sp)
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(allFolders, key = { it }) { folderName ->
                                        StudioChip(
                                            label = "📁 $folderName",
                                            selected = cfg.sourceValue.equals(folderName, ignoreCase = true),
                                            accent = accent,
                                            textColor = textColor,
                                            cardBg = cardBg,
                                            accentBorderBrush = accentBorderBrush,
                                            glassBorderBrush = glassBorderBrush
                                        ) {
                                            haptic(false)
                                            updateCfg { it.copy(sourceValue = folderName, sourceDisplayLabel = folderName) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = cfg.sourceType == WidgetSourceType.PLAYLIST,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Select Playlist:", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            if (allPlaylists.isEmpty()) {
                                Text("Create a playlist in Melovish to bind it here.", color = Color(0xFF64748B), fontSize = 12.sp)
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(allPlaylists, key = { it.id }) { pl ->
                                        StudioChip(
                                            label = "🎵 ${pl.name} (${pl.songIds.size})",
                                            selected = cfg.sourceValue == pl.id,
                                            accent = accent,
                                            textColor = textColor,
                                            cardBg = cardBg,
                                            accentBorderBrush = accentBorderBrush,
                                            glassBorderBrush = glassBorderBrush
                                        ) {
                                            haptic(false)
                                            updateCfg { it.copy(sourceValue = pl.id, sourceDisplayLabel = pl.name) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (cfg.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                        SettingSwitchRow(
                            "🔀",
                            "Start Shuffled",
                            "Shuffle this ${cfg.sourceType.label.lowercase()} on 1-tap play",
                            cfg.shuffleOnPlay,
                            textColor,
                            accent
                        ) { on ->
                            haptic(false)
                            updateCfg { it.copy(shuffleOnPlay = on) }
                        }
                    }
                }
            }

            // =================================================================
            // 9. PLACE DIRECTLY ON HOME SCREEN / SAVE ACTION CARD
            // =================================================================
            item(key = "editor_pin_or_save_card") {
                StudioSectionCard(
                    title = if (isHomeScreenConfigMode) {
                        "Apply to Home Screen Widget"
                    } else if (targetWidgetId > 0) {
                        "Widget #$targetWidgetId Live Sync"
                    } else {
                        "Place Directly on Home Screen"
                    },
                    subtitle = if (targetWidgetId > 0) {
                        "Long-press this widget on your home screen anytime and tap Edit to reopen this studio."
                    } else {
                        "Choose the initial home-screen grid size and place this exact custom widget in 1 tap."
                    },
                    textColor = textColor,
                    cardBg = cardBg,
                    glassBorderBrush = glassBorderBrush
                ) {
                    if (isHomeScreenConfigMode) {
                        Button(
                            onClick = {
                                haptic(true)
                                onConfigSaved(cfg.copy(appWidgetId = targetWidgetId))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp).pressScale()
                        ) {
                            Text("Save & Apply to This Widget", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    } else if (targetWidgetId > 0) {
                        Button(
                            onClick = {
                                haptic(true)
                                MelovishWidgetStore.saveWidgetConfig(context, cfg.copy(appWidgetId = targetWidgetId))
                                Toast.makeText(context, "Updated Widget #$targetWidgetId on Home Screen", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).pressScale()
                        ) {
                            Text("Sync Widget #$targetWidgetId Now", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(WidgetPinTargetSize.values().toList(), key = { it.name }) { sz ->
                                StudioChip(
                                    label = "${sz.gridLabel} • ${sz.label}",
                                    selected = previewSize == sz,
                                    accent = accent,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    accentBorderBrush = accentBorderBrush,
                                    glassBorderBrush = glassBorderBrush
                                ) {
                                    haptic(false)
                                    previewSize = sz
                                }
                            }
                        }

                        Button(
                            onClick = {
                                haptic(true)
                                val ok = MelovishWidgetStore.requestPinWidgetToHomeScreen(context, cfg, previewSize)
                                if (ok) {
                                    Toast.makeText(context, "Confirm placement on your Home Screen!", Toast.LENGTH_SHORT).show()
                                    onWidgetPinned()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp).pressScale()
                        ) {
                            Text("➕ Place on Home Screen (${previewSize.gridLabel})", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 12. INTERACTIVE LIVE PREVIEW & DRAG-AND-DROP CANVAS COMPOSABLE
// =========================================================================

@UnstableApi
@Composable
private fun InteractiveWidgetPreviewCanvas(
    cfg: WidgetInstanceConfig,
    snap: MelovishWidgetSnapshot,
    art: Bitmap?,
    previewHeight: Dp,
    selectedElement: FreeformElementKey,
    accent: Color,
    onSelectElement: (FreeformElementKey) -> Unit,
    onUpdateFreeform: (FreeformLayoutSpec) -> Unit
) {
    val colors = resolveLuxuryColors(snap, cfg)
    val density = LocalDensity.current
    val cornerShape = RoundedCornerShape(cfg.cornerRadiusDp.dp)
    val isUltraCompact = previewHeight <= 92.dp
    val isTall = previewHeight >= 220.dp

    val plateBmp = remember(cfg, snap.songId, snap.artPrimaryArgb, snap.accentArgb, previewHeight) {
        val hPx = when {
            isUltraCompact -> 88
            isTall -> 310
            else -> 178
        }
        MelovishGlassPlateRenderer.renderGlassPlate(
            widthPx = 340,
            heightPx = hPx,
            cfg = cfg,
            snapshot = snap,
            artBitmap = art
        )
    }

    val playGlyph = if (snap.isPlaying) WidgetVectorGlyph.PAUSE else WidgetVectorGlyph.PLAY
    val repeatGlyph = if (snap.repeatMode == Player.REPEAT_MODE_ONE) WidgetVectorGlyph.REPEAT_ONE else WidgetVectorGlyph.REPEAT
    val primaryTintArgb = colors.textPrimary.toArgb()
    val secondaryTintArgb = colors.textSecondary.toArgb()
    val accentArgb = colors.accent.toArgb()
    val heartTintArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else secondaryTintArgb

    val prevBmp = remember(cfg.buttonStyle, primaryTintArgb) {
        MelovishGlassPlateRenderer.renderVectorIcon(WidgetVectorGlyph.PREV, primaryTintArgb, 60, cfg.buttonStyle)
    }
    val nextBmp = remember(cfg.buttonStyle, primaryTintArgb) {
        MelovishGlassPlateRenderer.renderVectorIcon(WidgetVectorGlyph.NEXT, primaryTintArgb, 60, cfg.buttonStyle)
    }
    val playBmp = remember(playGlyph, cfg.buttonStyle, colors.heroBtnFgArgb, colors.heroBtnBgArgb, colors.heroBtnRingArgb, colors.heroBtnGlowArgb) {
        MelovishGlassPlateRenderer.renderVectorIcon(
            glyph = playGlyph,
            tintArgb = colors.heroBtnFgArgb,
            sizePx = 84,
            buttonStyle = cfg.buttonStyle,
            isHeroPlay = true,
            bgArgb = colors.heroBtnBgArgb,
            ringStrokeArgb = colors.heroBtnRingArgb,
            glowArgb = colors.heroBtnGlowArgb
        )
    }
    val heartBmp = remember(snap.isFavorite, heartTintArgb, cfg.buttonStyle) {
        MelovishGlassPlateRenderer.renderVectorIcon(
            glyph = if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
            tintArgb = heartTintArgb,
            sizePx = 56,
            buttonStyle = cfg.buttonStyle,
            glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null
        )
    }
    val shufBmp = remember(snap.isShuffleOn, accentArgb, secondaryTintArgb, cfg.buttonStyle) {
        MelovishGlassPlateRenderer.renderVectorIcon(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, 52, cfg.buttonStyle)
    }
    val repBmp = remember(snap.repeatMode, accentArgb, secondaryTintArgb, cfg.buttonStyle) {
        MelovishGlassPlateRenderer.renderVectorIcon(repeatGlyph, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryTintArgb, 52, cfg.buttonStyle)
    }
    val barBmp = remember(cfg.progressStyle, accentArgb, colors.trackBgArgb, colors.isDark, snap.songId, cfg.progressThicknessDp) {
        MelovishGlassPlateRenderer.renderProgressBar(
            progressStyle = cfg.progressStyle,
            fraction = if (snap.progressFraction > 0.05f) snap.progressFraction else 0.56f,
            accentArgb = accentArgb,
            trackArgb = colors.trackBgArgb,
            isDark = colors.isDark,
            widthPx = 260,
            heightPx = (cfg.progressThicknessDp * 1.4f).roundToInt().coerceIn(14, 34),
            seed = snap.songId
        )
    }

    // Keep fresh config reference for smooth 120Hz dragging
    val cfgHolder = remember { mutableStateOf(cfg) }
    cfgHolder.value = cfg

    // Simulated colorful home-screen wallpaper behind the widget so transparency & frost shine realistically
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(previewHeight + 28.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF1D243B),
                        Color(snap.artPrimaryArgb).copy(alpha = 0.85f),
                        Color(0xFFEA580C).copy(alpha = 0.52f),
                        Color(0xFF0A1120)
                    )
                )
            )
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .shadow(16.dp, cornerShape, spotColor = colors.accent.copy(alpha = 0.35f))
                .clip(cornerShape)
        ) {
            val wDp = maxWidth.value
            val hDp = maxHeight.value
            val wPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
            val hPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }

            Image(
                bitmap = plateBmp.asImageBitmap(),
                contentDescription = "Widget Glass Preview",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )

            val padDp = cfg.innerPaddingDp.dp
            val innerH = (hDp - cfg.innerPaddingDp * 2f).coerceAtLeast(42f)
            val safePlayDp = cfg.playBtnSizeDp.toFloat().coerceAtMost(innerH * 0.88f).coerceAtLeast(34f).dp
            val safePlayW = if (cfg.buttonStyle == WidgetButtonStyle.SOLID_CAPSULE) (safePlayDp.value * 1.24f).dp else safePlayDp
            val safeIconDp = cfg.actionIconSizeDp.toFloat().coerceAtMost(innerH * 0.72f).coerceAtLeast(22f).dp
            val safeSecIconDp = (safeIconDp.value * 0.82f).coerceAtLeast(20f).dp
            val safeBarH = cfg.progressThicknessDp.coerceIn(8, 26).dp

            if (cfg.freeformEnabled) {
                val ff = cfg.freeform

                fun snapCenter(v: Float): Float = if (abs(v - 0.5f) < 0.025f) 0.5f else v

                fun dragModifier(key: FreeformElementKey): Modifier {
                    val isSel = selectedElement == key
                    return Modifier
                        .then(
                            if (isSel) Modifier.border(1.4.dp, accent, RoundedCornerShape(10.dp))
                            else Modifier.border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                        )
                        .pointerInput(key) {
                            detectDragGestures(
                                onDragStart = { onSelectElement(key) }
                            ) { change, dragAmount ->
                                change.consume()
                                val cur = cfgHolder.value.freeform
                                val dx = dragAmount.x / wPx
                                val dy = dragAmount.y / hPx
                                val updated = when (key) {
                                    FreeformElementKey.ART -> cur.copy(artX = (cur.artX + dx).coerceIn(0f, 0.88f), artY = (cur.artY + dy).coerceIn(0f, 0.88f))
                                    FreeformElementKey.META -> cur.copy(metaX = snapCenter((cur.metaX + dx).coerceIn(0f, 0.88f)), metaY = (cur.metaY + dy).coerceIn(0f, 0.88f))
                                    FreeformElementKey.PROGRESS -> cur.copy(progressX = (cur.progressX + dx).coerceIn(0f, 0.88f), progressY = (cur.progressY + dy).coerceIn(0f, 0.90f))
                                    FreeformElementKey.CONTROLS -> cur.copy(controlsX = (cur.controlsX + dx).coerceIn(0f, 0.88f), controlsY = (cur.controlsY + dy).coerceIn(0f, 0.88f))
                                    FreeformElementKey.HEART -> cur.copy(heartX = (cur.heartX + dx).coerceIn(0f, 0.92f), heartY = (cur.heartY + dy).coerceIn(0f, 0.92f))
                                    FreeformElementKey.BADGE -> cur.copy(badgeX = (cur.badgeX + dx).coerceIn(0f, 0.88f), badgeY = (cur.badgeY + dy).coerceIn(0f, 0.92f))
                                }
                                onUpdateFreeform(updated)
                            }
                        }
                }

                // 1. Draggable Art
                if (cfg.showAlbumArt) {
                    val artDp = cfg.artSizeDp.toFloat().coerceAtMost(min(wDp, hDp) * 0.90f).dp
                    val artShape = RoundedCornerShape((artDp.value * (cfg.artCornerPercent / 100f)).dp)
                    Box(
                        modifier = Modifier
                            .offset { IntOffset((wPx * ff.artX).roundToInt(), (hPx * ff.artY).roundToInt()) }
                            .size(artDp)
                            .then(dragModifier(FreeformElementKey.ART))
                            .clip(artShape)
                            .background(colors.pillBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (art != null) Image(art.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else Text("🎵", fontSize = 22.sp)
                    }
                }

                // 2. Draggable Source Pill
                if (cfg.showSourceBadge) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset((wPx * ff.badgeX).roundToInt(), (hPx * ff.badgeY).roundToInt()) }
                            .then(dragModifier(FreeformElementKey.BADGE))
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.pillBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("▶ ${cfg.shortSourceChip().uppercase()}", color = colors.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // 3. Draggable Title & Artist
                Column(
                    modifier = Modifier
                        .offset { IntOffset((wPx * ff.metaX).roundToInt(), (hPx * ff.metaY).roundToInt()) }
                        .width((wDp * ff.metaWidthPct).dp)
                        .then(dragModifier(FreeformElementKey.META))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalAlignment = if (ff.metaAlignCenter) Alignment.CenterHorizontally else Alignment.Start
                ) {
                    Text(snap.title, color = colors.textPrimary, fontSize = cfg.titleFontSp.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(snap.artist, color = colors.textSecondary, fontSize = cfg.artistFontSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                // 4. Draggable Heart
                if (cfg.showFavorite) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset((wPx * ff.heartX).roundToInt(), (hPx * ff.heartY).roundToInt()) }
                            .size(safeIconDp)
                            .then(dragModifier(FreeformElementKey.HEART)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(heartBmp.asImageBitmap(), null, modifier = Modifier.fillMaxSize())
                    }
                }

                // 5. Draggable Progress
                if (cfg.showProgressBar) {
                    Column(
                        modifier = Modifier
                            .offset { IntOffset((wPx * ff.progressX).roundToInt(), (hPx * ff.progressY).roundToInt()) }
                            .width((wDp * ff.progressWidthPct).dp)
                            .then(dragModifier(FreeformElementKey.PROGRESS))
                            .padding(2.dp)
                    ) {
                        Image(barBmp.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxWidth().height(safeBarH))
                    }
                }

                // 6. Draggable Controls
                Row(
                    modifier = Modifier
                        .offset { IntOffset((wPx * ff.controlsX).roundToInt(), (hPx * ff.controlsY).roundToInt()) }
                        .width((wDp * ff.controlsWidthPct).dp)
                        .then(dragModifier(FreeformElementKey.CONTROLS))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (cfg.showShuffleRepeat) Image(shufBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                    Image(prevBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                    Image(playBmp.asImageBitmap(), null, modifier = Modifier.width(safePlayW).height(safePlayDp))
                    Image(nextBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                    if (cfg.showShuffleRepeat) Image(repBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                }
            } else {
                // Live Template Preview matching Glance layout 1:1
                val effectiveTpl = if (isUltraCompact) WidgetTemplateStyle.LIQUID_PILL else cfg.template
                when (effectiveTpl) {
                    WidgetTemplateStyle.LIQUID_PILL -> {
                        val artDp = cfg.artSizeDp.toFloat().coerceIn(40f, innerH).dp
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = padDp, vertical = (cfg.innerPaddingDp * 0.75f).dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (cfg.showAlbumArt) {
                                PreviewArtBox(art, artDp, cfg.artCornerPercent, colors.pillBg)
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(snap.title, color = colors.textPrimary, fontSize = cfg.titleFontSp.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(snap.artist, color = colors.textSecondary, fontSize = cfg.artistFontSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(6.dp))
                            Image(prevBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                            Spacer(Modifier.width(cfg.controlSpacingDp.coerceAtMost(10).dp))
                            Image(playBmp.asImageBitmap(), null, modifier = Modifier.width(safePlayW).height(safePlayDp))
                            Spacer(Modifier.width(cfg.controlSpacingDp.coerceAtMost(10).dp))
                            Image(nextBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                        }
                    }

                    WidgetTemplateStyle.HERO_POSTER -> {
                        val heroArtDp = if (isTall) cfg.artSizeDp.toFloat().coerceIn(80f, min(wDp * 0.56f, innerH * 0.42f)).dp
                        else cfg.artSizeDp.toFloat().coerceIn(58f, innerH * 0.78f).dp
                        Column(
                            modifier = Modifier.fillMaxSize().padding(padDp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (isTall) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    if (cfg.showSourceBadge) {
                                        Box(modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(colors.pillBg).padding(horizontal = 9.dp, vertical = 3.dp)) {
                                            Text("▶ ${cfg.shortSourceChip().uppercase()}", color = colors.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else Spacer(Modifier.width(1.dp))
                                    if (cfg.showFavorite) Image(heartBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                                }
                                if (cfg.showAlbumArt) PreviewArtBox(art, heroArtDp, cfg.artCornerPercent, colors.pillBg)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(snap.title, color = colors.textPrimary, fontSize = cfg.titleFontSp.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(snap.artist, color = colors.textSecondary, fontSize = cfg.artistFontSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    if (cfg.showAlbumArt) {
                                        PreviewArtBox(art, heroArtDp, cfg.artCornerPercent, colors.pillBg)
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (cfg.showSourceBadge) Text("▶ ${cfg.shortSourceChip().uppercase()}", color = colors.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                        Text(snap.title, color = colors.textPrimary, fontSize = cfg.titleFontSp.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(snap.artist, color = colors.textSecondary, fontSize = cfg.artistFontSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (cfg.showFavorite) Image(heartBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                                }
                            }
                            if (cfg.showProgressBar) {
                                Image(barBmp.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxWidth().height(safeBarH))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(colors.pillBg)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (cfg.showShuffleRepeat) Image(shufBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                                Image(prevBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                                Image(playBmp.asImageBitmap(), null, modifier = Modifier.width(safePlayW).height(safePlayDp))
                                Image(nextBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                                if (cfg.showShuffleRepeat) Image(repBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                            }
                        }
                    }

                    WidgetTemplateStyle.FULL_BLEED_AURA, WidgetTemplateStyle.SMART_COLLECTION -> {
                        val artDp = cfg.artSizeDp.toFloat().coerceIn(48f, innerH * 0.50f).dp
                        Column(
                            modifier = Modifier.fillMaxSize().padding(padDp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (cfg.showAlbumArt) {
                                    PreviewArtBox(art, artDp, cfg.artCornerPercent, colors.pillBg)
                                    Spacer(Modifier.width(12.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    if (cfg.showSourceBadge) Text("▶ ${cfg.shortSourceChip().uppercase()}", color = colors.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    Text(snap.title, color = colors.textPrimary, fontSize = cfg.titleFontSp.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(snap.artist, color = colors.textSecondary, fontSize = cfg.artistFontSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (cfg.showFavorite) Image(heartBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                            }
                            if (cfg.showProgressBar) {
                                Image(barBmp.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxWidth().height(safeBarH))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                if (cfg.showShuffleRepeat) Image(shufBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                                Image(prevBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                                Image(playBmp.asImageBitmap(), null, modifier = Modifier.width(safePlayW).height(safePlayDp))
                                Image(nextBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                                if (cfg.showShuffleRepeat) Image(repBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                            }
                        }
                    }

                    // EDGE_CARD
                    else -> {
                        val artDp = cfg.artSizeDp.toFloat().coerceIn(58f, min(innerH, wDp * 0.38f)).dp
                        Row(
                            modifier = Modifier.fillMaxSize().padding(padDp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (cfg.showAlbumArt) {
                                PreviewArtBox(art, artDp, cfg.artCornerPercent, colors.pillBg)
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (cfg.showSourceBadge) Text("▶ ${cfg.shortSourceChip().uppercase()}", color = colors.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                        Text(snap.title, color = colors.textPrimary, fontSize = cfg.titleFontSp.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(snap.artist, color = colors.textSecondary, fontSize = cfg.artistFontSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (cfg.showFavorite) Image(heartBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                                }
                                if (cfg.showProgressBar) {
                                    Image(barBmp.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxWidth().height(safeBarH))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    if (cfg.showShuffleRepeat) Image(shufBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                                    Image(prevBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                                    Image(playBmp.asImageBitmap(), null, modifier = Modifier.width(safePlayW).height(safePlayDp))
                                    Image(nextBmp.asImageBitmap(), null, modifier = Modifier.size(safeIconDp))
                                    if (cfg.showShuffleRepeat) Image(repBmp.asImageBitmap(), null, modifier = Modifier.size(safeSecIconDp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewArtBox(
    art: Bitmap?,
    sizeDp: Dp,
    cornerPercent: Int,
    fallbackBg: Color
) {
    val shape = RoundedCornerShape((sizeDp.value * (cornerPercent.coerceIn(0, 50) / 100f)).dp)
    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(shape)
            .background(fallbackBg),
        contentAlignment = Alignment.Center
    ) {
        if (art != null && !art.isRecycled) {
            Image(art.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text("🎵", fontSize = 24.sp)
        }
    }
}

// =========================================================================
// 📌 13. COMPACT STUDIO UI HELPERS & EMBEDDED HSV COLOUR WHEEL
// =========================================================================

@Composable
private fun StudioSectionCard(
    title: String,
    subtitle: String,
    textColor: Color,
    cardBg: Color,
    glassBorderBrush: Brush,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(title, color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF64748B), fontSize = 11.5.sp)
        }
        content()
    }
}

@Composable
private fun StudioChip(
    label: String,
    selected: Boolean,
    accent: Color,
    textColor: Color,
    cardBg: Color,
    accentBorderBrush: Brush,
    glassBorderBrush: Brush,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent else cardBg)
            .border(1.2.dp, if (selected) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
            .pressScale()
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    textColor: Color,
    accent: Color,
    isDark: Boolean,
    dotCount: Int = 10,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text(valueLabel, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        MelovishPillSlider(
            value = value.coerceIn(range.start, range.endInclusive),
            valueRange = range,
            onValueChange = onValueChange,
            accent = accent,
            isDark = isDark,
            dotCount = dotCount
        )
    }
}

@Composable
private fun InlineWidgetColorWheel(
    currentColor: Color,
    onColorChanged: (Color) -> Unit
) {
    val initialHsv = remember(currentColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(currentColor.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1].coerceIn(0f, 1f)) }
    var value by remember { mutableFloatStateOf(initialHsv[2].coerceIn(0f, 1f)) }

    val sweepColors = remember {
        (0..360 step 30).map { Color(AndroidColor.HSVToColor(floatArrayOf(it.toFloat(), 1f, 1f))) }
    }

    fun processTouch(touch: Offset, widthPx: Float, heightPx: Float) {
        val center = Offset(widthPx / 2f, heightPx / 2f)
        val dx = (touch.x - center.x).toDouble()
        val dy = (touch.y - center.y).toDouble()
        val dist = sqrt(dx * dx + dy * dy)
        val radius = (widthPx / 2f).toDouble()
        if (dist >= radius * 0.65) {
            var angle = Math.toDegrees(atan2(dy, dx)).toFloat()
            if (angle < 0f) angle += 360f
            hue = angle
        } else {
            val halfInner = (radius * 0.55).toFloat()
            sat = ((touch.x - (center.x - halfInner)) / (halfInner * 2f)).coerceIn(0f, 1f)
            value = 1f - ((touch.y - (center.y - halfInner)) / (halfInner * 2f)).coerceIn(0f, 1f)
        }
        onColorChanged(Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))))
    }

    Box(modifier = Modifier.size(196.dp), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            processTouch(startOffset, size.width.toFloat(), size.height.toFloat())
                        }
                    ) { change: PointerInputChange, _ ->
                        change.consume()
                        processTouch(change.position, size.width.toFloat(), size.height.toFloat())
                    }
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.width / 2f
            val ringThickness = radius * 0.28f
            val pureHue = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))

            drawCircle(
                brush = Brush.sweepGradient(sweepColors, center),
                radius = radius - (ringThickness / 2f),
                style = Stroke(width = ringThickness)
            )

            val thumbRad = Math.toRadians(hue.toDouble())
            val thumbDist = (radius - (ringThickness / 2f)).toDouble()
            val thumbPos = Offset(
                (center.x.toDouble() + thumbDist * cos(thumbRad)).toFloat(),
                (center.y.toDouble() + thumbDist * sin(thumbRad)).toFloat()
            )
            drawCircle(Color.White, radius = 10.dp.toPx(), center = thumbPos, style = Stroke(2.5.dp.toPx()))
            drawCircle(pureHue, radius = 7.5.dp.toPx(), center = thumbPos)

            val halfBox = radius * 0.55f
            val topLeft = Offset(center.x - halfBox, center.y - halfBox)
            val boxSize = Size(halfBox * 2f, halfBox * 2f)
            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHue)), topLeft = topLeft, size = boxSize)
            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), topLeft = topLeft, size = boxSize)

            val targetPos = Offset(topLeft.x + sat * boxSize.width, topLeft.y + (1f - value) * boxSize.height)
            drawCircle(Color.White, radius = 7.dp.toPx(), center = targetPos, style = Stroke(2.2.dp.toPx()))
        }
    }
}

package com.melovish.player

import android.content.BroadcastReceiver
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// =========================================================================
// 📌 LUXURY OPTICAL GLASS WIDGET ENUMS & SNAPSHOT MODELS
// =========================================================================

enum class WidgetLuxuryStyle(val label: String, val subtitle: String) {
    LIQUID_PRISM("Liquid Prism", "Curved glass slab, prismatic rim & orb bar"),
    LIQUID_PILL("Liquid Pill", "Sleek refractive bar with compact controls"),
    CERAMIC_WAVE("Ceramic Wave", "Pearlescent frost, waveform & glowing heart"),
    POSTER_DOCK("Poster Dock", "Hero album poster above frosted deck"),
    STUDIO_SPLIT("Studio Split", "Edge-to-edge split art & console strip")
}

enum class WidgetGlassMaterial(val label: String) {
    LIQUID_GLASS("Liquid Glass"),
    FROSTED_ICE("Frosted Ice"),
    CERAMIC_LIGHT("Ceramic Light"),
    OBSIDIAN_DARK("Obsidian Dark")
}

enum class WidgetTintMode(val label: String) {
    ALBUM_AURA("Album Aura"),
    APP_ACCENT("App Accent"),
    PURE_GLASS("Pure Glass")
}

enum class WidgetArtShapeMode(val label: String) {
    ROUNDED("Rounded"),
    CIRCLE("Vinyl Disc"),
    EDGE("Full Art")
}

@Immutable
data class WidgetTrackEntry(
    val id: Long,
    val title: String,
    val artist: String
)

@Immutable
data class WidgetCustomConfig(
    val style: WidgetLuxuryStyle = WidgetLuxuryStyle.LIQUID_PRISM,
    val material: WidgetGlassMaterial = WidgetGlassMaterial.LIQUID_GLASS,
    val tintMode: WidgetTintMode = WidgetTintMode.ALBUM_AURA,
    val artShape: WidgetArtShapeMode = WidgetArtShapeMode.ROUNDED,
    val frostOpacity: Float = 0.50f,
    val lightAngleDeg: Float = 132f,
    val autoShiftLightOnTrack: Boolean = true,
    val prismSheen: Float = 0.78f,
    val cornerRadiusDp: Int = 26,
    val artScale: Float = 1.0f,
    val showProgressBar: Boolean = true,
    val showTimestamps: Boolean = true,
    val showFavorite: Boolean = true,
    val showShuffleRepeat: Boolean = true,
    val showOutputPill: Boolean = true,
    val showVolumeControls: Boolean = false,
    val showMiniQueue: Boolean = true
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
    val showFavoritesTabIn4x4: Boolean = false,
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
// 📌 PROCEDURAL OPTICAL LIQUID-GLASS & VECTOR ICON BITMAP ENGINE
// =========================================================================

internal enum class WidgetVectorGlyph {
    PLAY, PAUSE, PREV, NEXT, HEART_ON, HEART_OFF, SHUFFLE, REPEAT, REPEAT_ONE, WAVE_BADGE, VOL_DOWN, VOL_UP, AUDIO_OUTPUT
}

internal enum class WidgetProgressStyle {
    GLASS_ORB, WAVEFORM_BARS, SLEEK_PILL, VOLUME_PILL
}

internal object MelovishGlassPlateRenderer {

    fun effectiveLightAngle(baseDeg: Float, songId: Long, autoShift: Boolean): Float {
        if (!autoShift || songId <= 0L) return ((baseDeg % 360f) + 360f) % 360f
        val delta = ((abs(songId * 37L) % 90L).toFloat() - 45f)
        return ((baseDeg + delta) % 360f + 360f) % 360f
    }

    fun isMaterialDark(material: WidgetGlassMaterial, snapshotIsDark: Boolean): Boolean {
        return when (material) {
            WidgetGlassMaterial.CERAMIC_LIGHT -> false
            WidgetGlassMaterial.OBSIDIAN_DARK -> true
            WidgetGlassMaterial.LIQUID_GLASS -> true
            WidgetGlassMaterial.FROSTED_ICE -> snapshotIsDark
        }
    }

    /**
     * Renders a physical optical glass plate with:
     * - Adjustable frost & transparency (0%–100%)
     * - 360° directional specular bounce sheen
     * - Album-art / accent ambient bokeh orbs that shift with light angle
     * - Chromatic prismatic edge dispersion along the curved bevel
     * - Subtle etched frosted diffusion texture
     */
    fun renderGlassPlate(
        widthPx: Int,
        heightPx: Int,
        cornerRadiusPx: Float,
        material: WidgetGlassMaterial,
        tintMode: WidgetTintMode,
        frostOpacity: Float,
        lightAngleDeg: Float,
        prismSheen: Float,
        snapshot: MelovishWidgetSnapshot
    ): Bitmap {
        val w = widthPx.coerceIn(120, 400)
        val h = heightPx.coerceIn(64, 400)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val rect = RectF(1.5f, 1.5f, w - 1.5f, h - 1.5f)
        val radius = cornerRadiusPx.coerceIn(10f, minOf(w, h) * 0.48f)

        val clipPath = AndroidPath().apply {
            addRoundRect(rect, radius, radius, AndroidPath.Direction.CW)
        }

        val dark = isMaterialDark(material, snapshot.isDarkMode)
        val frost = frostOpacity.coerceIn(0.06f, 0.96f)
        val sheen = prismSheen.coerceIn(0f, 1f)
        val angleRad = (lightAngleDeg * PI / 180.0)
        val cosA = cos(angleRad).toFloat()
        val sinA = sin(angleRad).toFloat()

        val primaryAura = when (tintMode) {
            WidgetTintMode.ALBUM_AURA -> snapshot.artPrimaryArgb
            WidgetTintMode.APP_ACCENT -> snapshot.accentArgb
            WidgetTintMode.PURE_GLASS -> if (dark) 0xFF334155.toInt() else 0xFFE2E8F0.toInt()
        }
        val secondaryAura = when (tintMode) {
            WidgetTintMode.ALBUM_AURA -> snapshot.artSecondaryArgb
            WidgetTintMode.APP_ACCENT -> snapshot.artGlowArgb
            WidgetTintMode.PURE_GLASS -> if (dark) 0xFF1E293B.toInt() else 0xFFF1F5F9.toInt()
        }

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Base translucent glass body
        val baseAlpha = when (material) {
            WidgetGlassMaterial.LIQUID_GLASS -> (0.28f + frost * 0.56f).coerceIn(0.22f, 0.88f)
            WidgetGlassMaterial.FROSTED_ICE -> (0.42f + frost * 0.50f).coerceIn(0.32f, 0.94f)
            WidgetGlassMaterial.CERAMIC_LIGHT -> (0.68f + frost * 0.28f).coerceIn(0.55f, 0.97f)
            WidgetGlassMaterial.OBSIDIAN_DARK -> (0.62f + frost * 0.34f).coerceIn(0.52f, 0.96f)
        }
        val baseTop = if (dark) {
            when (material) {
                WidgetGlassMaterial.OBSIDIAN_DARK -> withAlpha(0xFF070A12.toInt(), baseAlpha)
                else -> withAlpha(0xFF0F172A.toInt(), baseAlpha)
            }
        } else {
            when (material) {
                WidgetGlassMaterial.CERAMIC_LIGHT -> withAlpha(0xFFFFFBF8.toInt(), baseAlpha)
                else -> withAlpha(0xFFF8FAFC.toInt(), baseAlpha)
            }
        }
        val baseBot = if (dark) {
            withAlpha(0xFF050810.toInt(), (baseAlpha + 0.08f).coerceAtMost(0.96f))
        } else {
            withAlpha(0xFFEFF3F8.toInt(), (baseAlpha + 0.05f).coerceAtMost(0.97f))
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w * (0.5f - cosA * 0.5f),
                h * (0.5f - sinA * 0.5f),
                w * (0.5f + cosA * 0.5f),
                h * (0.5f + sinA * 0.5f),
                baseTop,
                baseBot,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        // 2. Angle-reactive ambient bokeh orbs (simulates light refracting through album-tinted glass)
        val orbAlpha1 = when {
            tintMode == WidgetTintMode.PURE_GLASS -> 0.14f
            material == WidgetGlassMaterial.CERAMIC_LIGHT -> 0.22f
            material == WidgetGlassMaterial.LIQUID_GLASS -> 0.44f
            else -> 0.32f
        }
        val orb1X = w * (0.50f - cosA * 0.32f)
        val orb1Y = h * (0.50f - sinA * 0.30f)
        val orb1R = maxOf(w, h) * 0.62f
        val orb1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                orb1X, orb1Y, orb1R,
                intArrayOf(
                    withAlpha(primaryAura, orbAlpha1),
                    withAlpha(primaryAura, orbAlpha1 * 0.38f),
                    AndroidColor.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(orb1X, orb1Y, orb1R, orb1Paint)

        val orb2X = w * (0.50f + cosA * 0.34f)
        val orb2Y = h * (0.50f + sinA * 0.32f)
        val orb2R = maxOf(w, h) * 0.56f
        val orb2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                orb2X, orb2Y, orb2R,
                intArrayOf(
                    withAlpha(secondaryAura, orbAlpha1 * 0.85f),
                    AndroidColor.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(orb2X, orb2Y, orb2R, orb2Paint)

        // 3. Directional bouncing specular glass sheen (rotates smoothly with 0°–360° light angle)
        val sheenStrength = when (material) {
            WidgetGlassMaterial.LIQUID_GLASS -> 0.28f + sheen * 0.16f
            WidgetGlassMaterial.CERAMIC_LIGHT -> 0.38f + sheen * 0.14f
            else -> 0.18f + sheen * 0.12f
        }
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w * (0.5f - cosA * 0.65f),
                h * (0.5f - sinA * 0.65f),
                w * (0.5f + cosA * 0.65f),
                h * (0.5f + sinA * 0.65f),
                intArrayOf(
                    withAlpha(AndroidColor.WHITE, sheenStrength),
                    withAlpha(AndroidColor.WHITE, sheenStrength * 0.32f),
                    AndroidColor.TRANSPARENT,
                    withAlpha(AndroidColor.WHITE, sheenStrength * 0.18f),
                    AndroidColor.TRANSPARENT
                ),
                floatArrayOf(0f, 0.20f, 0.48f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, sheenPaint)

        // 4. Subtle frosted etched diffusion micro-grain (adds tactile frosted glass feel)
        if (material == WidgetGlassMaterial.FROSTED_ICE || frost > 0.32f) {
            val grainAlpha = ((if (material == WidgetGlassMaterial.FROSTED_ICE) 0.065f else 0.032f) * frost)
                .coerceIn(0.01f, 0.08f)
            val grainPaint = Paint().apply {
                color = withAlpha(if (dark) AndroidColor.WHITE else 0xFF0F172A.toInt(), grainAlpha)
            }
            var seed = 1337
            val dots = ((w * h) / 220).coerceIn(80, 420)
            for (i in 0 until dots) {
                seed = (seed * 1103515245 + 12345) and 0x7fffffff
                val gx = (seed % w).toFloat()
                seed = (seed * 1103515245 + 12345) and 0x7fffffff
                val gy = (seed % h).toFloat()
                canvas.drawPoint(gx, gy, grainPaint)
            }
        }

        // 5. Inner curved caustic edge glow (signature Liquid Glass depth near edges)
        if (sheen > 0.08f) {
            val prismAlpha = (sheen * (if (dark) 0.42f else 0.30f)).coerceIn(0.05f, 0.48f)
            val sweepColors = intArrayOf(
                withAlpha(0xFF7DD3FC.toInt(), prismAlpha),       // Ice Cyan dispersion
                withAlpha(AndroidColor.WHITE, prismAlpha * 1.15f),
                withAlpha(0xFFFDBA74.toInt(), prismAlpha * 0.90f), // Warm Amber dispersion
                withAlpha(AndroidColor.TRANSPARENT, 0f),
                withAlpha(0xFFC084FC.toInt(), prismAlpha * 0.85f), // Soft Violet dispersion
                withAlpha(AndroidColor.WHITE, prismAlpha * 0.80f),
                withAlpha(0xFF7DD3FC.toInt(), prismAlpha)
            )
            val sweep = SweepGradient(w * 0.5f, h * 0.5f, sweepColors, null)
            val rotMatrix = Matrix().apply { postRotate(lightAngleDeg, w * 0.5f, h * 0.5f) }
            sweep.setLocalMatrix(rotMatrix)

            val causticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6.5f
                shader = sweep
            }
            val innerRect = RectF(rect.left + 2.5f, rect.top + 2.5f, rect.right - 2.5f, rect.bottom - 2.5f)
            canvas.drawRoundRect(innerRect, (radius - 2f).coerceAtLeast(6f), (radius - 2f).coerceAtLeast(6f), causticPaint)
        }

        canvas.restore()

        // 6. Razor-sharp directional bevel rim (bright highlight facing light source, subtle catch-light opposite)
        val rimHighlightAlpha = (0.55f + sheen * 0.35f).coerceIn(0.45f, 0.92f)
        val rimShadowAlpha = if (dark) 0.16f else 0.32f
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            shader = LinearGradient(
                w * (0.5f - cosA * 0.55f),
                h * (0.5f - sinA * 0.55f),
                w * (0.5f + cosA * 0.55f),
                h * (0.5f + sinA * 0.55f),
                intArrayOf(
                    withAlpha(AndroidColor.WHITE, rimHighlightAlpha),
                    withAlpha(if (sheen > 0.25f) 0xFFBAE6FD.toInt() else AndroidColor.WHITE, rimHighlightAlpha * 0.55f),
                    withAlpha(AndroidColor.WHITE, rimShadowAlpha),
                    withAlpha(if (sheen > 0.35f) 0xFFFDE68A.toInt() else AndroidColor.WHITE, rimHighlightAlpha * 0.65f)
                ),
                floatArrayOf(0f, 0.32f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, rimPaint)

        return bmp
    }

    /**
     * Renders a crisp vector transport/action icon bitmap (zero fuzzy Unicode emojis).
     */
    fun renderVectorIcon(
        glyph: WidgetVectorGlyph,
        tintArgb: Int,
        sizePx: Int = 56,
        bgCircleArgb: Int? = null,
        ringStrokeArgb: Int? = null,
        glowArgb: Int? = null
    ): Bitmap {
        val s = sizePx.coerceIn(36, 96)
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val cx = s * 0.5f
        val cy = s * 0.5f

        if (glowArgb != null) {
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, s * 0.50f,
                    intArrayOf(withAlpha(glowArgb, 0.52f), AndroidColor.TRANSPARENT),
                    floatArrayOf(0.2f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawCircle(cx, cy, s * 0.50f, gp)
        }

        val btnR = s * 0.42f
        if (bgCircleArgb != null) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bgCircleArgb
                style = Paint.Style.FILL
            }
            c.drawCircle(cx, cy, btnR, bp)
        }

        if (ringStrokeArgb != null) {
            val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ringStrokeArgb
                style = Paint.Style.STROKE
                strokeWidth = s * 0.038f
            }
            c.drawCircle(cx, cy, btnR, rp)
        }

        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintArgb
            style = Paint.Style.FILL
        }
        val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintArgb
            style = Paint.Style.STROKE
            strokeWidth = s * 0.085f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val scale = if (bgCircleArgb != null || ringStrokeArgb != null) 0.48f else 0.62f
        val left = cx - (s * scale * 0.5f)
        val top = cy - (s * scale * 0.5f)
        val w = s * scale
        val h = s * scale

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
                val barW = w * 0.24f
                val r = barW * 0.45f
                c.drawRoundRect(RectF(left + w * 0.18f, top + h * 0.14f, left + w * 0.18f + barW, top + h * 0.86f), r, r, fillP)
                c.drawRoundRect(RectF(left + w * 0.82f - barW, top + h * 0.14f, left + w * 0.82f, top + h * 0.86f), r, r, fillP)
            }
            WidgetVectorGlyph.PREV -> {
                val t1 = AndroidPath().apply {
                    moveTo(left + w * 0.52f, top + h * 0.18f)
                    lineTo(left + w * 0.08f, top + h * 0.50f)
                    lineTo(left + w * 0.52f, top + h * 0.82f)
                    close()
                }
                val t2 = AndroidPath().apply {
                    moveTo(left + w * 0.92f, top + h * 0.18f)
                    lineTo(left + w * 0.48f, top + h * 0.50f)
                    lineTo(left + w * 0.92f, top + h * 0.82f)
                    close()
                }
                c.drawPath(t1, fillP)
                c.drawPath(t2, fillP)
            }
            WidgetVectorGlyph.NEXT -> {
                val t1 = AndroidPath().apply {
                    moveTo(left + w * 0.08f, top + h * 0.18f)
                    lineTo(left + w * 0.52f, top + h * 0.50f)
                    lineTo(left + w * 0.08f, top + h * 0.82f)
                    close()
                }
                val t2 = AndroidPath().apply {
                    moveTo(left + w * 0.48f, top + h * 0.18f)
                    lineTo(left + w * 0.92f, top + h * 0.50f)
                    lineTo(left + w * 0.48f, top + h * 0.82f)
                    close()
                }
                c.drawPath(t1, fillP)
                c.drawPath(t2, fillP)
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
                strokeP.strokeWidth = s * 0.072f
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
                strokeP.strokeWidth = s * 0.072f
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
                strokeP.strokeWidth = s * 0.085f
                c.drawLine(left + w * 0.20f, cy, left + w * 0.80f, cy, strokeP)
            }
            WidgetVectorGlyph.VOL_UP -> {
                strokeP.strokeWidth = s * 0.085f
                c.drawLine(left + w * 0.20f, cy, left + w * 0.80f, cy, strokeP)
                c.drawLine(cx, top + h * 0.20f, cx, top + h * 0.80f, strokeP)
            }
            WidgetVectorGlyph.AUDIO_OUTPUT -> {
                strokeP.strokeWidth = s * 0.072f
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
        return bmp
    }

    /**
     * Renders high-DPI progress / waveform / glass-orb scrubber bar for Glance widgets.
     */
    fun renderProgressBar(
        style: WidgetProgressStyle,
        fraction: Float,
        accentArgb: Int,
        trackArgb: Int,
        isDark: Boolean,
        widthPx: Int = 280,
        heightPx: Int = 26,
        seed: Long = 42L
    ): Bitmap {
        val w = widthPx.coerceIn(140, 340)
        val h = heightPx.coerceIn(14, 34)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val frac = fraction.coerceIn(0f, 1f)
        val cy = h * 0.5f

        when (style) {
            WidgetProgressStyle.WAVEFORM_BARS -> {
                val count = 34
                val gap = 3.2f
                val barW = ((w - gap * (count - 1)) / count).coerceAtLeast(2.2f)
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
                val trackH = 5.5f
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
                    color = if (isDark) 0xCC0F172A.toInt() else 0xEEFFFFFF.toInt()
                }
                val orbRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.2f
                    color = AndroidColor.WHITE
                }
                c.drawCircle(orbX, cy, orbR, orbBg)
                c.drawCircle(orbX, cy, orbR, orbRim)
            }
            WidgetProgressStyle.SLEEK_PILL, WidgetProgressStyle.VOLUME_PILL -> {
                val padX = 4f
                val barH = if (style == WidgetProgressStyle.VOLUME_PILL) 7.5f else 6.5f
                val usableW = (w - padX * 2f).coerceAtLeast(10f)
                val fillEnd = padX + usableW * frac

                val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackArgb }
                c.drawRoundRect(RectF(padX, cy - barH / 2f, w - padX, cy + barH / 2f), barH / 2f, barH / 2f, trackP)

                if (fillEnd > padX + 2f) {
                    val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            padX, cy, fillEnd, cy,
                            accentArgb,
                            withAlpha(AndroidColor.WHITE, 0.94f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    c.drawRoundRect(RectF(padX, cy - barH / 2f, fillEnd, cy + barH / 2f), barH / 2f, barH / 2f, fillP)
                }
            }
        }
        return bmp
    }

    private fun withAlpha(argb: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (argb and 0x00FFFFFF)
    }
}

// =========================================================================
// 📌 REBOOT & UPDATE PERSISTENCE RECEIVER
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

// =========================================================================
// 📌 EVENT-DRIVEN WIDGET STATE STORE & COALESCED SYNC (ZERO POLLING)
// =========================================================================

@UnstableApi
object MelovishWidgetStore {
    private const val PREFS_NAME = "melovish_widgets_v2"
    private const val ART_FILE_NAME = "melovish_widget_art_v2.jpg"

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

    fun loadCustomConfig(context: Context): WidgetCustomConfig {
        val p = prefs(context)
        val style = try {
            WidgetLuxuryStyle.valueOf(p.getString("cfg_style", WidgetLuxuryStyle.LIQUID_PRISM.name)!!)
        } catch (_: Exception) { WidgetLuxuryStyle.LIQUID_PRISM }
        val material = try {
            WidgetGlassMaterial.valueOf(p.getString("cfg_material", WidgetGlassMaterial.LIQUID_GLASS.name)!!)
        } catch (_: Exception) { WidgetGlassMaterial.LIQUID_GLASS }
        val tintMode = try {
            WidgetTintMode.valueOf(p.getString("cfg_tint", WidgetTintMode.ALBUM_AURA.name)!!)
        } catch (_: Exception) { WidgetTintMode.ALBUM_AURA }
        val artShape = try {
            WidgetArtShapeMode.valueOf(p.getString("cfg_art_shape", WidgetArtShapeMode.ROUNDED.name)!!)
        } catch (_: Exception) { WidgetArtShapeMode.ROUNDED }

        return WidgetCustomConfig(
            style = style,
            material = material,
            tintMode = tintMode,
            artShape = artShape,
            frostOpacity = p.getFloat("cfg_frost_opacity", 0.50f).coerceIn(0.06f, 0.96f),
            lightAngleDeg = p.getFloat("cfg_light_angle", 132f).coerceIn(0f, 360f),
            autoShiftLightOnTrack = p.getBoolean("cfg_auto_shift_light", true),
            prismSheen = p.getFloat("cfg_prism_sheen", 0.78f).coerceIn(0f, 1f),
            cornerRadiusDp = p.getInt("cfg_corner_dp", 26).coerceIn(12, 34),
            artScale = p.getFloat("cfg_art_scale", 1.0f).coerceIn(0.70f, 1.30f),
            showProgressBar = p.getBoolean("cfg_show_progress", true),
            showTimestamps = p.getBoolean("cfg_show_timestamps", true),
            showFavorite = p.getBoolean("cfg_show_fav", true),
            showShuffleRepeat = p.getBoolean("cfg_show_shuf_rep", true),
            showOutputPill = p.getBoolean("cfg_show_output", true),
            showVolumeControls = p.getBoolean("cfg_show_vol", false),
            showMiniQueue = p.getBoolean("cfg_show_queue", true)
        )
    }

    fun saveCustomConfig(context: Context, config: WidgetCustomConfig) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit()
            .putString("cfg_style", config.style.name)
            .putString("cfg_material", config.material.name)
            .putString("cfg_tint", config.tintMode.name)
            .putString("cfg_art_shape", config.artShape.name)
            .putFloat("cfg_frost_opacity", config.frostOpacity)
            .putFloat("cfg_light_angle", config.lightAngleDeg)
            .putBoolean("cfg_auto_shift_light", config.autoShiftLightOnTrack)
            .putFloat("cfg_prism_sheen", config.prismSheen)
            .putInt("cfg_corner_dp", config.cornerRadiusDp)
            .putFloat("cfg_art_scale", config.artScale)
            .putBoolean("cfg_show_progress", config.showProgressBar)
            .putBoolean("cfg_show_timestamps", config.showTimestamps)
            .putBoolean("cfg_show_fav", config.showFavorite)
            .putBoolean("cfg_show_shuf_rep", config.showShuffleRepeat)
            .putBoolean("cfg_show_output", config.showOutputPill)
            .putBoolean("cfg_show_vol", config.showVolumeControls)
            .putBoolean("cfg_show_queue", config.showMiniQueue)
            .apply()
        requestAllWidgetsRefresh(appCtx)
    }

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
            showFavoritesTabIn4x4 = p.getBoolean("snap_4x4_fav_tab", false),
            upNextTracks = parseTrackEntries(p.getString("snap_up_next", null)),
            favoriteTracks = parseTrackEntries(p.getString("snap_favs", null))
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

    fun onDeviceBootRestore(context: Context, onComplete: () -> Unit) {
        val appCtx = context.applicationContext
        widgetScope.launch {
            try {
                // Keep last played track, position, artwork, queue & favorites intact; ensure play icon shows ready (paused)
                prefs(appCtx).edit().putBoolean("snap_playing", false).apply()
                updateAllGlanceWidgets(appCtx)
            } finally {
                onComplete()
            }
        }
    }

    /**
     * Event-driven, coalesced widget refresh.
     * Snapshots Compose state on caller thread, writes compact art + rich aura palette on Dispatchers.IO.
     */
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
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f)
                (am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max).coerceIn(0f, 1f)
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
            delay(55L)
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
            }

            // Preserve last played track on disk when currentSong is null (e.g., cold boot before play)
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
// 📌 GLANCE ACTION CALLBACKS (TRUE 1-TAP COLD-START PLAYBACK WITHOUT APP UI)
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
        const val ACT_VOL_UP = "vol_up"
        const val ACT_VOL_DOWN = "vol_down"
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
                        }
                    }
                }
            }
            MelovishWidgetStore.syncFromManager(context, manager)
        } else {
            // Cold process (after phone reboot or swipe-kill): start MediaPlaybackService directly with zero UI launch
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
// --- END OF PART 1 (Append Part 2 directly below this line) ---
// =========================================================================
// 📌 6 INDEPENDENT WIDGET PRESETS WITH PER-PRESET PLAYBACK SOURCE BINDING
// =========================================================================

enum class WidgetSourceType(val label: String, val badge: String) {
    ACTIVE_QUEUE("Active Queue", "QUEUE"),
    SAVED_QUEUE("Saved Queue", "SAVED Q"),
    FOLDER("Folder", "FOLDER"),
    PLAYLIST("Playlist", "PLAYLIST"),
    FAVORITES("Favourites", "FAVS"),
    ALL_SONGS("All Songs", "LIBRARY")
}

@Immutable
data class WidgetPresetProfile(
    val index: Int,
    val name: String,
    val config: WidgetCustomConfig,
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

@UnstableApi
object MelovishWidgetPresetStore {
    private const val PREFS_NAME = "melovish_widget_presets_v2"
    const val PRESET_COUNT = 6

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun defaultPreset(index: Int): WidgetPresetProfile {
        return when (index.coerceIn(0, PRESET_COUNT - 1)) {
            0 -> WidgetPresetProfile(
                index = 0,
                name = "Liquid Prism",
                config = WidgetCustomConfig(
                    style = WidgetLuxuryStyle.LIQUID_PRISM,
                    material = WidgetGlassMaterial.LIQUID_GLASS,
                    tintMode = WidgetTintMode.ALBUM_AURA,
                    artShape = WidgetArtShapeMode.ROUNDED,
                    frostOpacity = 0.44f,
                    lightAngleDeg = 132f,
                    autoShiftLightOnTrack = true,
                    prismSheen = 0.88f,
                    cornerRadiusDp = 26,
                    showProgressBar = true,
                    showTimestamps = true,
                    showFavorite = true,
                    showShuffleRepeat = true,
                    showOutputPill = false,
                    showVolumeControls = false,
                    showMiniQueue = false
                ),
                sourceType = WidgetSourceType.ACTIVE_QUEUE,
                sourceDisplayLabel = "Active Queue"
            )
            1 -> WidgetPresetProfile(
                index = 1,
                name = "Liquid Pill",
                config = WidgetCustomConfig(
                    style = WidgetLuxuryStyle.LIQUID_PILL,
                    material = WidgetGlassMaterial.LIQUID_GLASS,
                    tintMode = WidgetTintMode.ALBUM_AURA,
                    artShape = WidgetArtShapeMode.ROUNDED,
                    frostOpacity = 0.48f,
                    lightAngleDeg = 42f,
                    autoShiftLightOnTrack = true,
                    prismSheen = 0.84f,
                    cornerRadiusDp = 30,
                    showProgressBar = true,
                    showTimestamps = true,
                    showFavorite = false,
                    showShuffleRepeat = true,
                    showOutputPill = true,
                    showVolumeControls = false,
                    showMiniQueue = false
                ),
                sourceType = WidgetSourceType.ACTIVE_QUEUE,
                sourceDisplayLabel = "Active Queue"
            )
            2 -> WidgetPresetProfile(
                index = 2,
                name = "Ceramic Wave",
                config = WidgetCustomConfig(
                    style = WidgetLuxuryStyle.CERAMIC_WAVE,
                    material = WidgetGlassMaterial.CERAMIC_LIGHT,
                    tintMode = WidgetTintMode.ALBUM_AURA,
                    artShape = WidgetArtShapeMode.ROUNDED,
                    frostOpacity = 0.72f,
                    lightAngleDeg = 115f,
                    autoShiftLightOnTrack = false,
                    prismSheen = 0.56f,
                    cornerRadiusDp = 26,
                    showProgressBar = true,
                    showTimestamps = true,
                    showFavorite = true,
                    showShuffleRepeat = true,
                    showOutputPill = true,
                    showVolumeControls = false,
                    showMiniQueue = false
                ),
                sourceType = WidgetSourceType.FAVORITES,
                sourceDisplayLabel = "Favourites"
            )
            3 -> WidgetPresetProfile(
                index = 3,
                name = "Poster Dock",
                config = WidgetCustomConfig(
                    style = WidgetLuxuryStyle.POSTER_DOCK,
                    material = WidgetGlassMaterial.FROSTED_ICE,
                    tintMode = WidgetTintMode.ALBUM_AURA,
                    artShape = WidgetArtShapeMode.EDGE,
                    frostOpacity = 0.54f,
                    lightAngleDeg = 152f,
                    autoShiftLightOnTrack = true,
                    prismSheen = 0.70f,
                    cornerRadiusDp = 28,
                    showProgressBar = true,
                    showTimestamps = true,
                    showFavorite = true,
                    showShuffleRepeat = false,
                    showOutputPill = true,
                    showVolumeControls = true,
                    showMiniQueue = false
                ),
                sourceType = WidgetSourceType.ACTIVE_QUEUE,
                sourceDisplayLabel = "Active Queue"
            )
            4 -> WidgetPresetProfile(
                index = 4,
                name = "Studio Split",
                config = WidgetCustomConfig(
                    style = WidgetLuxuryStyle.STUDIO_SPLIT,
                    material = WidgetGlassMaterial.OBSIDIAN_DARK,
                    tintMode = WidgetTintMode.APP_ACCENT,
                    artShape = WidgetArtShapeMode.EDGE,
                    frostOpacity = 0.66f,
                    lightAngleDeg = 210f,
                    autoShiftLightOnTrack = true,
                    prismSheen = 0.74f,
                    cornerRadiusDp = 24,
                    showProgressBar = true,
                    showTimestamps = true,
                    showFavorite = true,
                    showShuffleRepeat = true,
                    showOutputPill = true,
                    showVolumeControls = true,
                    showMiniQueue = false
                ),
                sourceType = WidgetSourceType.ALL_SONGS,
                sourceDisplayLabel = "All Songs",
                shuffleOnPlay = true
            )
            else -> WidgetPresetProfile(
                index = 5,
                name = "Glass Queue Hub",
                config = WidgetCustomConfig(
                    style = WidgetLuxuryStyle.POSTER_DOCK,
                    material = WidgetGlassMaterial.LIQUID_GLASS,
                    tintMode = WidgetTintMode.PURE_GLASS,
                    artShape = WidgetArtShapeMode.CIRCLE,
                    frostOpacity = 0.46f,
                    lightAngleDeg = 305f,
                    autoShiftLightOnTrack = true,
                    prismSheen = 0.90f,
                    cornerRadiusDp = 28,
                    showProgressBar = true,
                    showTimestamps = true,
                    showFavorite = true,
                    showShuffleRepeat = true,
                    showOutputPill = false,
                    showVolumeControls = false,
                    showMiniQueue = true
                ),
                sourceType = WidgetSourceType.SAVED_QUEUE,
                sourceValue = MelovishMultiQueueManager.MAIN_QUEUE_ID,
                sourceDisplayLabel = "Main"
            )
        }
    }

    fun loadPreset(context: Context, index: Int): WidgetPresetProfile {
        val safeIdx = index.coerceIn(0, PRESET_COUNT - 1)
        val raw = prefs(context).getString("preset_json_$safeIdx", null) ?: return defaultPreset(safeIdx)
        val fallback = defaultPreset(safeIdx)
        return try {
            val o = JSONObject(raw)
            val style = try { WidgetLuxuryStyle.valueOf(o.optString("style", fallback.config.style.name)) } catch (_: Exception) { fallback.config.style }
            val mat = try { WidgetGlassMaterial.valueOf(o.optString("mat", fallback.config.material.name)) } catch (_: Exception) { fallback.config.material }
            val tint = try { WidgetTintMode.valueOf(o.optString("tint", fallback.config.tintMode.name)) } catch (_: Exception) { fallback.config.tintMode }
            val shape = try { WidgetArtShapeMode.valueOf(o.optString("shape", fallback.config.artShape.name)) } catch (_: Exception) { fallback.config.artShape }
            val srcType = try { WidgetSourceType.valueOf(o.optString("srcType", fallback.sourceType.name)) } catch (_: Exception) { fallback.sourceType }

            WidgetPresetProfile(
                index = safeIdx,
                name = o.optString("name", fallback.name),
                config = WidgetCustomConfig(
                    style = style,
                    material = mat,
                    tintMode = tint,
                    artShape = shape,
                    frostOpacity = o.optDouble("frost", fallback.config.frostOpacity.toDouble()).toFloat().coerceIn(0.06f, 0.96f),
                    lightAngleDeg = o.optDouble("angle", fallback.config.lightAngleDeg.toDouble()).toFloat().coerceIn(0f, 360f),
                    autoShiftLightOnTrack = o.optBoolean("autoShift", fallback.config.autoShiftLightOnTrack),
                    prismSheen = o.optDouble("sheen", fallback.config.prismSheen.toDouble()).toFloat().coerceIn(0f, 1f),
                    cornerRadiusDp = o.optInt("corner", fallback.config.cornerRadiusDp).coerceIn(12, 34),
                    artScale = o.optDouble("artScale", fallback.config.artScale.toDouble()).toFloat().coerceIn(0.70f, 1.30f),
                    showProgressBar = o.optBoolean("prog", fallback.config.showProgressBar),
                    showTimestamps = o.optBoolean("time", fallback.config.showTimestamps),
                    showFavorite = o.optBoolean("fav", fallback.config.showFavorite),
                    showShuffleRepeat = o.optBoolean("shufRep", fallback.config.showShuffleRepeat),
                    showOutputPill = o.optBoolean("outPill", fallback.config.showOutputPill),
                    showVolumeControls = o.optBoolean("volCtrl", fallback.config.showVolumeControls),
                    showMiniQueue = o.optBoolean("queue", fallback.config.showMiniQueue)
                ),
                sourceType = srcType,
                sourceValue = o.optString("srcVal", fallback.sourceValue),
                sourceDisplayLabel = o.optString("srcLbl", fallback.sourceDisplayLabel),
                shuffleOnPlay = o.optBoolean("shufPlay", fallback.shuffleOnPlay)
            )
        } catch (_: Exception) {
            fallback
        }
    }

    fun loadAllPresets(context: Context): List<WidgetPresetProfile> {
        return List(PRESET_COUNT) { idx -> loadPreset(context, idx) }
    }

    fun savePreset(context: Context, profile: WidgetPresetProfile) {
        val safeIdx = profile.index.coerceIn(0, PRESET_COUNT - 1)
        val c = profile.config
        val o = JSONObject().apply {
            put("name", profile.name)
            put("style", c.style.name)
            put("mat", c.material.name)
            put("tint", c.tintMode.name)
            put("shape", c.artShape.name)
            put("frost", c.frostOpacity.toDouble())
            put("angle", c.lightAngleDeg.toDouble())
            put("autoShift", c.autoShiftLightOnTrack)
            put("sheen", c.prismSheen.toDouble())
            put("corner", c.cornerRadiusDp)
            put("artScale", c.artScale.toDouble())
            put("prog", c.showProgressBar)
            put("time", c.showTimestamps)
            put("fav", c.showFavorite)
            put("shufRep", c.showShuffleRepeat)
            put("outPill", c.showOutputPill)
            put("volCtrl", c.showVolumeControls)
            put("queue", c.showMiniQueue)
            put("srcType", profile.sourceType.name)
            put("srcVal", profile.sourceValue)
            put("srcLbl", profile.sourceDisplayLabel)
            put("shufPlay", profile.shuffleOnPlay)
        }
        prefs(context).edit().putString("preset_json_$safeIdx", o.toString()).apply()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
    }

    // Slot Assignments: Bind each of the 4 widget slots (4x1, 4x2, 4x4, Custom) to any of the 6 independent presets
    fun getSlotPresetIndex(context: Context, slotKey: String, defaultIdx: Int): Int {
        return prefs(context).getInt("slot_preset_$slotKey", defaultIdx).coerceIn(0, PRESET_COUNT - 1)
    }

    fun setSlotPresetIndex(context: Context, slotKey: String, presetIndex: Int) {
        val safeIdx = presetIndex.coerceIn(0, PRESET_COUNT - 1)
        prefs(context).edit().putInt("slot_preset_$slotKey", safeIdx).apply()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
    }

    // Per-Instance Override for Melovish Studio Custom (multiple Custom widgets on Home Screen run different presets)
    fun getInstancePresetIndex(context: Context, instanceKey: String): Int {
        val p = prefs(context)
        val key = "inst_preset_${instanceKey.hashCode()}"
        return if (p.contains(key)) {
            p.getInt(key, 0).coerceIn(0, PRESET_COUNT - 1)
        } else {
            getSlotPresetIndex(context, "custom", 0)
        }
    }

    fun cycleInstancePreset(context: Context, instanceKey: String) {
        val next = (getInstancePresetIndex(context, instanceKey) + 1) % PRESET_COUNT
        prefs(context).edit().putInt("inst_preset_${instanceKey.hashCode()}", next).apply()
        MelovishWidgetStore.requestAllWidgetsRefresh(context)
    }

    // Cold-start persistence queue for playing a Preset's Saved Queue / Folder / Playlist / Favorites after reboot
    fun savePendingColdSource(context: Context, presetIndex: Int) {
        prefs(context).edit()
            .putInt("pending_cold_preset_idx", presetIndex.coerceIn(0, PRESET_COUNT - 1))
            .putLong("pending_cold_ts", System.currentTimeMillis())
            .apply()
    }

    fun consumeAndPlayPendingSource(context: Context, manager: MusicManager): Boolean {
        val p = prefs(context)
        val idx = p.getInt("pending_cold_preset_idx", -1)
        val ts = p.getLong("pending_cold_ts", 0L)
        if (idx < 0) return false
        p.edit().remove("pending_cold_preset_idx").remove("pending_cold_ts").apply()
        if (System.currentTimeMillis() - ts > 15_000L) return false
        val preset = loadPreset(context, idx)
        if (preset.sourceType == WidgetSourceType.ACTIVE_QUEUE) return false
        return playPresetSourceNow(context, manager, preset, forceRestartSource = true)
    }

    fun playPresetSourceNow(
        context: Context,
        manager: MusicManager,
        preset: WidgetPresetProfile,
        forceRestartSource: Boolean = false
    ): Boolean {
        if (preset.sourceType == WidgetSourceType.ACTIVE_QUEUE) {
            if (manager.currentSong != null) manager.togglePlayPause()
            else manager.resumeLastPlayed()
            return true
        }

        // Independent Saved Queue or Last-6 Recent Queue from MelovishMultiQueueManager
        if (preset.sourceType == WidgetSourceType.SAVED_QUEUE) {
            MelovishMultiQueueManager.init(context)
            val namedSlot = MelovishMultiQueueManager.queues.find { it.id == preset.sourceValue }
                ?: MelovishMultiQueueManager.queues.find { it.name.equals(preset.sourceDisplayLabel, ignoreCase = true) }
            if (namedSlot != null) {
                val alreadyOnThisSlot = !forceRestartSource &&
                    manager.currentSong != null &&
                    MelovishMultiQueueManager.activeQueueId == namedSlot.id &&
                    (namedSlot.songIds.isEmpty() || manager.currentSong?.id in namedSlot.songIds)

                if (alreadyOnThisSlot) {
                    manager.togglePlayPause()
                    return true
                }

                if (preset.shuffleOnPlay && namedSlot.songIds.isNotEmpty()) {
                    val byId = manager.allSongs.associateBy { it.id }
                    val resolved = namedSlot.songIds.mapNotNull { byId[it] }
                    if (resolved.isNotEmpty()) {
                        manager.playShuffled(resolved, namedSlot.sectionName.ifBlank { namedSlot.name })
                        return true
                    }
                }

                if (namedSlot.songIds.isNotEmpty()) {
                    MelovishMultiQueueManager.switchToQueueSmooth(
                        context = context,
                        manager = manager,
                        slotId = namedSlot.id,
                        delayMs = 0L
                    )
                    return true
                }
            }

            val recentSnap = MelovishMultiQueueManager.recentQueues.find { it.id == preset.sourceValue }
                ?: MelovishMultiQueueManager.recentQueues.find { it.label.equals(preset.sourceDisplayLabel, ignoreCase = true) }
            if (recentSnap != null && recentSnap.songIds.isNotEmpty()) {
                if (preset.shuffleOnPlay) {
                    val byId = manager.allSongs.associateBy { it.id }
                    val resolved = recentSnap.songIds.mapNotNull { byId[it] }
                    if (resolved.isNotEmpty()) {
                        manager.playShuffled(resolved, recentSnap.label)
                        return true
                    }
                }
                MelovishMultiQueueManager.restoreRecentQueueSmooth(
                    context = context,
                    manager = manager,
                    snapshotId = recentSnap.id,
                    delayMs = 0L
                )
                return true
            }

            // Fallback if saved queue is currently empty or was deleted
            if (manager.currentSong != null) manager.togglePlayPause()
            else manager.resumeLastPlayed()
            return true
        }

        val targetSectionAndSongs: Pair<String, List<Song>> = when (preset.sourceType) {
            WidgetSourceType.FOLDER -> {
                val folder = preset.sourceValue
                val tracks = manager.allSongs.filter { it.folderName.equals(folder, ignoreCase = true) }
                folder.ifBlank { "Folder" } to tracks
            }
            WidgetSourceType.PLAYLIST -> {
                val pl = manager.customPlaylists.find { it.id == preset.sourceValue }
                    ?: manager.customPlaylists.find { it.name.equals(preset.sourceDisplayLabel, ignoreCase = true) }
                if (pl != null) {
                    val idSet = pl.songIds.toHashSet()
                    pl.name to manager.allSongs.filter { it.id in idSet }
                } else {
                    preset.sourceDisplayLabel.ifBlank { "Playlist" } to emptyList()
                }
            }
            WidgetSourceType.FAVORITES -> {
                "Favorites" to manager.allSongs.filter { manager.isSongFavorite(it.id) }
            }
            WidgetSourceType.ALL_SONGS -> {
                "All Songs" to manager.getSortedSongs()
            }
            else -> manager.currentSectionName to manager.playbackQueue.toList()
        }

        val sectionName = targetSectionAndSongs.first
        val tracks = targetSectionAndSongs.second
        if (tracks.isEmpty()) {
            if (manager.currentSong != null) manager.togglePlayPause()
            else manager.resumeLastPlayed()
            return true
        }

        val isAlreadyOnThisSource = !forceRestartSource &&
            manager.currentSong != null &&
            manager.currentSectionName.equals(sectionName, ignoreCase = true) &&
            tracks.any { it.id == manager.currentSong?.id }

        if (isAlreadyOnThisSource) {
            manager.togglePlayPause()
            return true
        }

        if (preset.shuffleOnPlay) {
            manager.playShuffled(tracks, sectionName)
        } else {
            manager.playSong(tracks.first(), tracks, sectionName)
        }
        return true
    }
}

// =========================================================================
// 📌 PRESET-AWARE GLANCE CALLBACK (1-TAP INDEPENDENT SOURCE PLAY + CYCLE)
// =========================================================================

@UnstableApi
class MelovishPresetActionCallback : ActionCallback {
    companion object {
        val KEY_MODE = ActionParameters.Key<String>("melovish_preset_mode")
        val KEY_PRESET_IDX = ActionParameters.Key<Int>("melovish_preset_idx")
        val KEY_INSTANCE_KEY = ActionParameters.Key<String>("melovish_instance_key")

        const val MODE_PLAY_SOURCE = "play_preset_source"
        const val MODE_FORCE_SWITCH_SOURCE = "force_switch_source"
        const val MODE_CYCLE_INSTANCE_PRESET = "cycle_instance_preset"
    }

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val mode = parameters[KEY_MODE] ?: return
        val presetIdx = parameters[KEY_PRESET_IDX] ?: 0
        val instanceKey = parameters[KEY_INSTANCE_KEY] ?: glanceId.toString()

        if (mode == MODE_CYCLE_INSTANCE_PRESET) {
            MelovishWidgetPresetStore.cycleInstancePreset(context, instanceKey)
            return
        }

        val preset = MelovishWidgetPresetStore.loadPreset(context, presetIdx)
        val manager = MusicManager.activeInstance
        if (manager != null) {
            withContext(Dispatchers.Main.immediate) {
                MelovishWidgetPresetStore.playPresetSourceNow(
                    context = context,
                    manager = manager,
                    preset = preset,
                    forceRestartSource = (mode == MODE_FORCE_SWITCH_SOURCE)
                )
            }
            MelovishWidgetStore.syncFromManager(context, manager)
        } else {
            // Cold start: persist bound Saved Queue / Folder / Playlist / Favorites target, then boot service silently
            if (preset.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                MelovishWidgetPresetStore.savePendingColdSource(context, preset.index)
            }
            try {
                val svc = Intent(context.applicationContext, MediaPlaybackService::class.java).apply {
                    action = MediaPlaybackService.ACTION_PLAY
                }
                ContextCompat.startForegroundService(context.applicationContext, svc)
            } catch (_: Exception) {
                try {
                    val launch = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    context.startActivity(launch)
                } catch (_: Exception) {}
            }
        }
    }
}

// =========================================================================
// 📌 UNIFIED 5-STYLE LUXURY OPTICAL GLASS GLANCE COMPOSABLES
// =========================================================================

@Immutable
private data class LuxuryWidgetColors(
    val isDark: Boolean,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val pillBg: Color,
    val trackBgArgb: Int,
    val heroBtnBgArgb: Int,
    val heroBtnFgArgb: Int,
    val heroBtnRingArgb: Int?,
    val heroBtnGlowArgb: Int?
)

private fun resolveLuxuryColors(
    snap: MelovishWidgetSnapshot,
    cfg: WidgetCustomConfig
): LuxuryWidgetColors {
    val dark = MelovishGlassPlateRenderer.isMaterialDark(cfg.material, snap.isDarkMode)
    val accent = when (cfg.tintMode) {
        WidgetTintMode.ALBUM_AURA -> Color(snap.artGlowArgb)
        WidgetTintMode.APP_ACCENT -> Color(snap.accentArgb)
        WidgetTintMode.PURE_GLASS -> if (dark) Color(0xFFFFFFFF) else Color(0xFF0F172A)
    }
    val accentArgb = accent.toArgb()
    val heroBg = when (cfg.style) {
        WidgetLuxuryStyle.LIQUID_PRISM -> if (dark) 0x33FFFFFF else 0x220F172A
        WidgetLuxuryStyle.CERAMIC_WAVE -> accentArgb
        WidgetLuxuryStyle.STUDIO_SPLIT -> if (dark) 0xFFFFFFFF.toInt() else 0xFF0F172A.toInt()
        else -> accentArgb
    }
    val heroFg = when (cfg.style) {
        WidgetLuxuryStyle.LIQUID_PRISM -> if (dark) 0xFFFFFFFF.toInt() else 0xFF0F172A.toInt()
        WidgetLuxuryStyle.STUDIO_SPLIT -> if (dark) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()
        else -> if (cfg.tintMode == WidgetTintMode.PURE_GLASS && dark) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()
    }
    return LuxuryWidgetColors(
        isDark = dark,
        textPrimary = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
        textSecondary = if (dark) Color(0xCCEEF2FF) else Color(0xCC475569),
        accent = accent,
        pillBg = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.07f),
        trackBgArgb = if (dark) 0x44FFFFFF else 0x300F172A,
        heroBtnBgArgb = heroBg,
        heroBtnFgArgb = heroFg,
        heroBtnRingArgb = if (cfg.style == WidgetLuxuryStyle.LIQUID_PRISM) 0xAAFFFFFF.toInt() else 0x44FFFFFF,
        heroBtnGlowArgb = if (cfg.style == WidgetLuxuryStyle.CERAMIC_WAVE || cfg.style == WidgetLuxuryStyle.STUDIO_SPLIT) accentArgb else null
    )
}

@UnstableApi
@Composable
private fun LuxuryGlanceIcon(
    glyph: WidgetVectorGlyph,
    tintArgb: Int,
    sizeDp: Dp,
    bgCircleArgb: Int? = null,
    ringStrokeArgb: Int? = null,
    glowArgb: Int? = null,
    action: androidx.glance.action.Action
) {
    val bmp = MelovishGlassPlateRenderer.renderVectorIcon(
        glyph = glyph,
        tintArgb = tintArgb,
        sizePx = if (sizeDp >= 40.dp) 68 else 48,
        bgCircleArgb = bgCircleArgb,
        ringStrokeArgb = ringStrokeArgb,
        glowArgb = glowArgb
    )
    GlanceBox(
        modifier = GlanceModifier.size(sizeDp).clickable(action),
        contentAlignment = GlanceAlignment.Center
    ) {
        GlanceImage(
            provider = ImageProvider(bmp),
            contentDescription = glyph.name,
            contentScale = GlanceContentScale.Fit,
            modifier = GlanceModifier.fillMaxSize()
        )
    }
}

@UnstableApi
@Composable
private fun LuxuryArtTile(
    artBitmap: Bitmap?,
    sizeDp: Dp,
    artShape: WidgetArtShapeMode,
    cornerRadiusDp: Int,
    fallbackBg: Color
) {
    val corner = when (artShape) {
        WidgetArtShapeMode.CIRCLE -> sizeDp / 2
        WidgetArtShapeMode.EDGE -> (cornerRadiusDp - 8).coerceAtLeast(10).dp
        WidgetArtShapeMode.ROUNDED -> (cornerRadiusDp - 10).coerceAtLeast(10).dp
    }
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
                contentScale = GlanceContentScale.Crop,
                modifier = GlanceModifier.fillMaxSize().cornerRadius(corner)
            )
        } else {
            GlanceImage(
                provider = ImageProvider(R.drawable.app_logo),
                contentDescription = "Melovish",
                contentScale = GlanceContentScale.Crop,
                modifier = GlanceModifier.fillMaxSize().cornerRadius(corner)
            )
        }
    }
}

@UnstableApi
@Composable
private fun MelovishLuxuryWidgetRoot(
    preset: WidgetPresetProfile,
    snap: MelovishWidgetSnapshot,
    art: Bitmap?,
    instanceKey: String,
    allowInstanceCycleBadge: Boolean
) {
    val cfg = preset.config
    val colors = resolveLuxuryColors(snap, cfg)
    val widgetSize = LocalSize.current
    val isUltraCompactH = widgetSize.height < 105.dp
    val isTall = widgetSize.height >= 215.dp
    val isWide = widgetSize.width >= 270.dp

    val effectiveAngle = MelovishGlassPlateRenderer.effectiveLightAngle(
        baseDeg = cfg.lightAngleDeg,
        songId = snap.songId,
        autoShift = cfg.autoShiftLightOnTrack
    )

    val plateW = if (isWide) 340 else 280
    val plateH = when {
        isUltraCompactH -> 88
        isTall -> 310
        else -> 176
    }

    val glassPlate = MelovishGlassPlateRenderer.renderGlassPlate(
        widthPx = plateW,
        heightPx = plateH,
        cornerRadiusPx = (cfg.cornerRadiusDp * 1.45f),
        material = cfg.material,
        tintMode = cfg.tintMode,
        frostOpacity = cfg.frostOpacity,
        lightAngleDeg = effectiveAngle,
        prismSheen = cfg.prismSheen,
        snapshot = snap
    )

    val playAction = actionRunCallback<MelovishPresetActionCallback>(
        actionParametersOf(
            MelovishPresetActionCallback.KEY_MODE to MelovishPresetActionCallback.MODE_PLAY_SOURCE,
            MelovishPresetActionCallback.KEY_PRESET_IDX to preset.index,
            MelovishPresetActionCallback.KEY_INSTANCE_KEY to instanceKey
        )
    )
    val switchSourceAction = actionRunCallback<MelovishPresetActionCallback>(
        actionParametersOf(
            MelovishPresetActionCallback.KEY_MODE to MelovishPresetActionCallback.MODE_FORCE_SWITCH_SOURCE,
            MelovishPresetActionCallback.KEY_PRESET_IDX to preset.index,
            MelovishPresetActionCallback.KEY_INSTANCE_KEY to instanceKey
        )
    )
    val cyclePresetAction = actionRunCallback<MelovishPresetActionCallback>(
        actionParametersOf(
            MelovishPresetActionCallback.KEY_MODE to MelovishPresetActionCallback.MODE_CYCLE_INSTANCE_PRESET,
            MelovishPresetActionCallback.KEY_PRESET_IDX to preset.index,
            MelovishPresetActionCallback.KEY_INSTANCE_KEY to instanceKey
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

    val cornerDp = cfg.cornerRadiusDp.dp
    val effectiveStyle = if (isUltraCompactH) WidgetLuxuryStyle.LIQUID_PILL else cfg.style
    val primaryTintArgb = colors.textPrimary.toArgb()
    val secondaryTintArgb = colors.textSecondary.toArgb()
    val accentArgb = colors.accent.toArgb()
    val heartTintArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else secondaryTintArgb
    val playGlyph = if (snap.isPlaying) WidgetVectorGlyph.PAUSE else WidgetVectorGlyph.PLAY
    val repeatGlyph = if (snap.repeatMode == Player.REPEAT_MODE_ONE) WidgetVectorGlyph.REPEAT_ONE else WidgetVectorGlyph.REPEAT

    GlanceBox(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(cornerDp),
        contentAlignment = GlanceAlignment.Center
    ) {
        // Procedural Optical Liquid Glass Plate (rotatable 360° light bounce + chromatic rim)
        GlanceImage(
            provider = ImageProvider(glassPlate),
            contentDescription = null,
            contentScale = GlanceContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxSize().cornerRadius(cornerDp)
        )

        when (effectiveStyle) {
            // =================================================================
            // STYLE 2: LIQUID PILL BAR (4x1 & Compact Horizontal)
            // =================================================================
            WidgetLuxuryStyle.LIQUID_PILL -> {
                val artDp = if (isUltraCompactH) (48f * cfg.artScale).roundToInt().coerceIn(40, 56).dp
                else (76f * cfg.artScale).roundToInt().coerceIn(58, 92).dp

                GlanceRow(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    LuxuryArtTile(art, artDp, cfg.artShape, cfg.cornerRadiusDp, colors.pillBg)
                    GlanceSpacer(GlanceModifier.width(10.dp))

                    GlanceColumn(
                        modifier = GlanceModifier.defaultWeight(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            GlanceColumn(
                                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())
                            ) {
                                GlanceText(
                                    text = snap.title,
                                    style = GlanceTextStyle(ColorProvider(colors.textPrimary), if (isUltraCompactH) 13.sp else 14.5.sp, GlanceFontWeight.Bold),
                                    maxLines = 1
                                )
                                GlanceText(
                                    text = if (preset.sourceType == WidgetSourceType.ACTIVE_QUEUE) snap.artist else "${preset.shortSourceChip()} • ${snap.artist}",
                                    style = GlanceTextStyle(ColorProvider(colors.textSecondary), 10.5.sp),
                                    maxLines = 1
                                )
                            }
                            if (allowInstanceCycleBadge) {
                                GlanceBox(
                                    modifier = GlanceModifier
                                        .cornerRadius(9.dp)
                                        .background(colors.pillBg)
                                        .clickable(cyclePresetAction)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    GlanceText("P${preset.index + 1}", style = GlanceTextStyle(ColorProvider(colors.accent), 9.5.sp, GlanceFontWeight.Bold))
                                }
                            } else if (cfg.showOutputPill && !isUltraCompactH) {
                                LuxuryGlanceIcon(WidgetVectorGlyph.AUDIO_OUTPUT, primaryTintArgb, 24.dp, colors.pillBg.toArgb(), action = actionStartActivity<MainActivity>())
                            }
                        }

                        if (cfg.showProgressBar && !isUltraCompactH) {
                            GlanceSpacer(GlanceModifier.height(5.dp))
                            val barBmp = MelovishGlassPlateRenderer.renderProgressBar(
                                style = WidgetProgressStyle.GLASS_ORB,
                                fraction = snap.progressFraction,
                                accentArgb = accentArgb,
                                trackArgb = colors.trackBgArgb,
                                isDark = colors.isDark,
                                widthPx = 220,
                                heightPx = 18
                            )
                            GlanceImage(ImageProvider(barBmp), null, GlanceContentScale.FillBounds, GlanceModifier.fillMaxWidth().height(12.dp))
                        }

                        if (!isUltraCompactH) {
                            GlanceSpacer(GlanceModifier.height(4.dp))
                            GlanceRow(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                            ) {
                                if (cfg.showShuffleRepeat) {
                                    LuxuryGlanceIcon(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, 24.dp, action = shuffleAction)
                                    GlanceSpacer(GlanceModifier.defaultWeight())
                                }
                                LuxuryGlanceIcon(WidgetVectorGlyph.PREV, primaryTintArgb, 28.dp, action = prevAction)
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                LuxuryGlanceIcon(playGlyph, colors.heroBtnFgArgb, 34.dp, colors.heroBtnBgArgb, colors.heroBtnRingArgb, action = playAction)
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                LuxuryGlanceIcon(WidgetVectorGlyph.NEXT, primaryTintArgb, 28.dp, action = nextAction)
                                if (cfg.showShuffleRepeat) {
                                    GlanceSpacer(GlanceModifier.defaultWeight())
                                    LuxuryGlanceIcon(repeatGlyph, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryTintArgb, 24.dp, action = repeatAction)
                                }
                            }
                        }
                    }

                    if (isUltraCompactH) {
                        GlanceSpacer(GlanceModifier.width(6.dp))
                        LuxuryGlanceIcon(WidgetVectorGlyph.PREV, primaryTintArgb, 28.dp, action = prevAction)
                        GlanceSpacer(GlanceModifier.width(4.dp))
                        LuxuryGlanceIcon(playGlyph, colors.heroBtnFgArgb, 36.dp, colors.heroBtnBgArgb, colors.heroBtnRingArgb, action = playAction)
                        GlanceSpacer(GlanceModifier.width(4.dp))
                        LuxuryGlanceIcon(WidgetVectorGlyph.NEXT, primaryTintArgb, 28.dp, action = nextAction)
                    }
                }
            }

            // =================================================================
            // STYLE 3: CERAMIC GLOW WAVEFORM (Light/Dark Frosted + Waveform)
            // =================================================================
            WidgetLuxuryStyle.CERAMIC_WAVE -> {
                val artDp = (68f * cfg.artScale).roundToInt().coerceIn(52, 86).dp
                GlanceColumn(
                    modifier = GlanceModifier.fillMaxSize().padding(13.dp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    GlanceRow(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        LuxuryArtTile(art, artDp, cfg.artShape, cfg.cornerRadiusDp, colors.pillBg)
                        GlanceSpacer(GlanceModifier.width(11.dp))
                        GlanceColumn(
                            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())
                        ) {
                            GlanceRow(verticalAlignment = GlanceAlignment.Vertical.CenterVertically) {
                                GlanceText(
                                    text = if (preset.sourceType == WidgetSourceType.ACTIVE_QUEUE) "NOW PLAYING" else preset.shortSourceChip().uppercase(),
                                    style = GlanceTextStyle(ColorProvider(colors.accent), 9.sp, GlanceFontWeight.Bold),
                                    maxLines = 1,
                                    modifier = GlanceModifier.clickable(switchSourceAction)
                                )
                                if (allowInstanceCycleBadge) {
                                    GlanceSpacer(GlanceModifier.width(6.dp))
                                    GlanceBox(
                                        modifier = GlanceModifier.cornerRadius(7.dp).background(colors.pillBg).clickable(cyclePresetAction).padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        GlanceText("P${preset.index + 1}", style = GlanceTextStyle(ColorProvider(colors.accent), 8.5.sp, GlanceFontWeight.Bold))
                                    }
                                }
                            }
                            GlanceText(
                                text = snap.title,
                                style = GlanceTextStyle(ColorProvider(colors.textPrimary), 15.sp, GlanceFontWeight.Bold),
                                maxLines = 1
                            )
                            GlanceText(
                                text = snap.artist,
                                style = GlanceTextStyle(ColorProvider(colors.textSecondary), 11.sp),
                                maxLines = 1
                            )
                            if (cfg.showProgressBar) {
                                GlanceSpacer(GlanceModifier.height(6.dp))
                                val waveBmp = MelovishGlassPlateRenderer.renderProgressBar(
                                    style = WidgetProgressStyle.WAVEFORM_BARS,
                                    fraction = snap.progressFraction,
                                    accentArgb = accentArgb,
                                    trackArgb = colors.trackBgArgb,
                                    isDark = colors.isDark,
                                    widthPx = 210,
                                    heightPx = 22,
                                    seed = snap.songId
                                )
                                GlanceImage(ImageProvider(waveBmp), null, GlanceContentScale.FillBounds, GlanceModifier.fillMaxWidth().height(15.dp))
                            }
                        }

                        if (cfg.showFavorite) {
                            GlanceSpacer(GlanceModifier.width(6.dp))
                            LuxuryGlanceIcon(
                                glyph = if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
                                tintArgb = heartTintArgb,
                                sizeDp = 32.dp,
                                bgCircleArgb = colors.pillBg.toArgb(),
                                ringStrokeArgb = if (colors.isDark) 0x33FFFFFF else 0x220F172A,
                                glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null,
                                action = favAction
                            )
                        }
                    }

                    if (cfg.showTimestamps && cfg.showProgressBar) {
                        GlanceSpacer(GlanceModifier.height(2.dp))
                        GlanceRow(modifier = GlanceModifier.fillMaxWidth()) {
                            GlanceText(formatWidgetTime(snap.positionMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 9.5.sp))
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            GlanceText(formatWidgetTime(snap.durationMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 9.5.sp))
                        }
                    }

                    GlanceSpacer(GlanceModifier.height(8.dp))

                    GlanceRow(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        if (cfg.showShuffleRepeat) {
                            LuxuryGlanceIcon(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, 28.dp, action = shuffleAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                        }
                        LuxuryGlanceIcon(WidgetVectorGlyph.PREV, primaryTintArgb, 32.dp, action = prevAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceIcon(playGlyph, colors.heroBtnFgArgb, 44.dp, colors.heroBtnBgArgb, colors.heroBtnRingArgb, colors.heroBtnGlowArgb, action = playAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceIcon(WidgetVectorGlyph.NEXT, primaryTintArgb, 32.dp, action = nextAction)
                        if (cfg.showOutputPill) {
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceIcon(WidgetVectorGlyph.AUDIO_OUTPUT, secondaryTintArgb, 28.dp, action = actionStartActivity<MainActivity>())
                        } else if (cfg.showShuffleRepeat) {
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceIcon(repeatGlyph, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryTintArgb, 28.dp, action = repeatAction)
                        }
                    }
                }
            }

            // =================================================================
            // STYLE 4: FLOATING POSTER + GLASS DOCK (4x4 & Tall Cards)
            // =================================================================
            WidgetLuxuryStyle.POSTER_DOCK -> {
                val heroArtDp = if (isTall) (118f * cfg.artScale).roundToInt().coerceIn(88, 146).dp
                else (68f * cfg.artScale).roundToInt().coerceIn(54, 84).dp

                GlanceColumn(
                    modifier = GlanceModifier.fillMaxSize().padding(13.dp),
                    horizontalAlignment = GlanceAlignment.Horizontal.CenterHorizontally
                ) {
                    if (isTall) {
                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            GlanceBox(
                                modifier = GlanceModifier
                                    .cornerRadius(10.dp)
                                    .background(colors.pillBg)
                                    .clickable(switchSourceAction)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                GlanceText(
                                    text = "▶ ${preset.shortSourceChip()}",
                                    style = GlanceTextStyle(ColorProvider(colors.accent), 10.sp, GlanceFontWeight.Bold),
                                    maxLines = 1
                                )
                            }
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            if (allowInstanceCycleBadge) {
                                GlanceBox(
                                    modifier = GlanceModifier
                                        .cornerRadius(10.dp)
                                        .background(colors.pillBg)
                                        .clickable(cyclePresetAction)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    GlanceText("P${preset.index + 1} ⇄", style = GlanceTextStyle(ColorProvider(colors.textPrimary), 10.sp, GlanceFontWeight.Bold))
                                }
                            } else if (cfg.showFavorite) {
                                LuxuryGlanceIcon(
                                    glyph = if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF,
                                    tintArgb = heartTintArgb,
                                    sizeDp = 28.dp,
                                    glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null,
                                    action = favAction
                                )
                            }
                        }

                        GlanceSpacer(GlanceModifier.height(8.dp))
                        LuxuryArtTile(art, heroArtDp, cfg.artShape, cfg.cornerRadiusDp, colors.pillBg)
                        GlanceSpacer(GlanceModifier.height(10.dp))

                        GlanceColumn(
                            modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>()),
                            horizontalAlignment = GlanceAlignment.Horizontal.CenterHorizontally
                        ) {
                            GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), 15.5.sp, GlanceFontWeight.Bold), maxLines = 1)
                            GlanceText(snap.artist, style = GlanceTextStyle(ColorProvider(colors.textSecondary), 11.5.sp), maxLines = 1)
                        }
                    } else {
                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            LuxuryArtTile(art, heroArtDp, cfg.artShape, cfg.cornerRadiusDp, colors.pillBg)
                            GlanceSpacer(GlanceModifier.width(11.dp))
                            GlanceColumn(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                                GlanceText(
                                    text = preset.shortSourceChip().uppercase(),
                                    style = GlanceTextStyle(ColorProvider(colors.accent), 9.sp, GlanceFontWeight.Bold),
                                    maxLines = 1,
                                    modifier = GlanceModifier.clickable(switchSourceAction)
                                )
                                GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), 14.5.sp, GlanceFontWeight.Bold), maxLines = 1)
                                GlanceText(snap.artist, style = GlanceTextStyle(ColorProvider(colors.textSecondary), 11.sp), maxLines = 1)
                            }
                        }
                    }

                    if (cfg.showProgressBar) {
                        GlanceSpacer(GlanceModifier.height(8.dp))
                        val barBmp = MelovishGlassPlateRenderer.renderProgressBar(
                            style = WidgetProgressStyle.SLEEK_PILL,
                            fraction = snap.progressFraction,
                            accentArgb = accentArgb,
                            trackArgb = colors.trackBgArgb,
                            isDark = colors.isDark,
                            widthPx = 240,
                            heightPx = 14
                        )
                        GlanceImage(ImageProvider(barBmp), null, GlanceContentScale.FillBounds, GlanceModifier.fillMaxWidth().height(8.dp))
                        if (cfg.showTimestamps) {
                            GlanceSpacer(GlanceModifier.height(2.dp))
                            GlanceRow(modifier = GlanceModifier.fillMaxWidth()) {
                                GlanceText(formatWidgetTime(snap.positionMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 9.5.sp))
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                GlanceText(formatWidgetRemaining(snap.positionMs, snap.durationMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 9.5.sp))
                            }
                        }
                    }

                    GlanceSpacer(GlanceModifier.height(8.dp))

                    GlanceRow(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .cornerRadius(20.dp)
                            .background(colors.pillBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        if (cfg.showFavorite) {
                            LuxuryGlanceIcon(if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF, heartTintArgb, 28.dp, glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null, action = favAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                        }
                        LuxuryGlanceIcon(WidgetVectorGlyph.PREV, primaryTintArgb, 32.dp, action = prevAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceIcon(playGlyph, colors.heroBtnFgArgb, 42.dp, colors.heroBtnBgArgb, colors.heroBtnRingArgb, action = playAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceIcon(WidgetVectorGlyph.NEXT, primaryTintArgb, 32.dp, action = nextAction)
                        if (cfg.showShuffleRepeat) {
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceIcon(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, 28.dp, action = shuffleAction)
                        }
                    }

                    if (isTall && cfg.showVolumeControls) {
                        GlanceSpacer(GlanceModifier.height(8.dp))
                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            LuxuryGlanceIcon(WidgetVectorGlyph.VOL_DOWN, secondaryTintArgb, 24.dp, colors.pillBg.toArgb(), action = volDownAction)
                            GlanceSpacer(GlanceModifier.width(8.dp))
                            val volBmp = MelovishGlassPlateRenderer.renderProgressBar(
                                style = WidgetProgressStyle.VOLUME_PILL,
                                fraction = snap.volumeFraction,
                                accentArgb = accentArgb,
                                trackArgb = colors.trackBgArgb,
                                isDark = colors.isDark,
                                widthPx = 180,
                                heightPx = 14
                            )
                            GlanceImage(ImageProvider(volBmp), null, GlanceContentScale.FillBounds, GlanceModifier.defaultWeight().height(8.dp))
                            GlanceSpacer(GlanceModifier.width(8.dp))
                            LuxuryGlanceIcon(WidgetVectorGlyph.VOL_UP, secondaryTintArgb, 24.dp, colors.pillBg.toArgb(), action = volUpAction)
                        }
                    }

                    if (isTall && cfg.showOutputPill && !cfg.showMiniQueue) {
                        GlanceSpacer(GlanceModifier.height(8.dp))
                        GlanceRow(
                            modifier = GlanceModifier
                                .cornerRadius(14.dp)
                                .background(colors.pillBg)
                                .clickable(actionStartActivity<MainActivity>())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            LuxuryGlanceIcon(WidgetVectorGlyph.AUDIO_OUTPUT, accentArgb, 16.dp, action = actionStartActivity<MainActivity>())
                            GlanceSpacer(GlanceModifier.width(6.dp))
                            GlanceText(snap.outputDeviceLabel, style = GlanceTextStyle(ColorProvider(colors.textPrimary), 10.5.sp, GlanceFontWeight.Bold), maxLines = 1)
                        }
                    }

                    if (isTall && cfg.showMiniQueue && snap.upNextTracks.isNotEmpty()) {
                        GlanceSpacer(GlanceModifier.height(8.dp))
                        GlanceColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                            snap.upNextTracks.take(2).forEachIndexed { idx, tr ->
                                GlanceRow(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .cornerRadius(10.dp)
                                        .background(colors.pillBg)
                                        .clickable(
                                            actionRunCallback<MelovishWidgetActionCallback>(
                                                actionParametersOf(
                                                    MelovishWidgetActionCallback.KEY_ACTION to MelovishWidgetActionCallback.ACT_PLAY_TRACK,
                                                    MelovishWidgetActionCallback.KEY_SONG_ID to tr.id
                                                )
                                            )
                                        )
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                                ) {
                                    GlanceText("▶ ", style = GlanceTextStyle(ColorProvider(colors.accent), 10.sp, GlanceFontWeight.Bold))
                                    GlanceText(
                                        text = "${tr.title} • ${tr.artist}",
                                        style = GlanceTextStyle(ColorProvider(colors.textPrimary), 11.sp, GlanceFontWeight.Medium),
                                        maxLines = 1
                                    )
                                }
                                if (idx == 0) GlanceSpacer(GlanceModifier.height(4.dp))
                            }
                        }
                    }
                }
            }

            // =================================================================
            // STYLE 5: STUDIO SPLIT DECK (Full-Height Left Art + Right Console)
            // =================================================================
            WidgetLuxuryStyle.STUDIO_SPLIT -> {
                val splitArtDp = (98f * cfg.artScale).roundToInt().coerceIn(72, 124).dp
                GlanceRow(
                    modifier = GlanceModifier.fillMaxSize().padding(11.dp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    LuxuryArtTile(art, splitArtDp, cfg.artShape, cfg.cornerRadiusDp, colors.pillBg)
                    GlanceSpacer(GlanceModifier.width(12.dp))

                    GlanceColumn(
                        modifier = GlanceModifier.defaultWeight(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            GlanceColumn(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                                GlanceText(
                                    text = "▶ ${preset.shortSourceChip().uppercase()}",
                                    style = GlanceTextStyle(ColorProvider(colors.accent), 9.sp, GlanceFontWeight.Bold),
                                    maxLines = 1,
                                    modifier = GlanceModifier.clickable(switchSourceAction)
                                )
                                GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), 14.5.sp, GlanceFontWeight.Bold), maxLines = 1)
                                GlanceText(snap.artist, style = GlanceTextStyle(ColorProvider(colors.textSecondary), 11.sp), maxLines = 1)
                            }
                            if (allowInstanceCycleBadge) {
                                GlanceBox(
                                    modifier = GlanceModifier.cornerRadius(8.dp).background(colors.pillBg).clickable(cyclePresetAction).padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    GlanceText("P${preset.index + 1}", style = GlanceTextStyle(ColorProvider(colors.accent), 9.sp, GlanceFontWeight.Bold))
                                }
                            } else if (cfg.showFavorite) {
                                LuxuryGlanceIcon(if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF, heartTintArgb, 28.dp, colors.pillBg.toArgb(), glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null, action = favAction)
                            }
                        }

                        if (cfg.showProgressBar) {
                            GlanceSpacer(GlanceModifier.height(6.dp))
                            val barBmp = MelovishGlassPlateRenderer.renderProgressBar(
                                style = WidgetProgressStyle.GLASS_ORB,
                                fraction = snap.progressFraction,
                                accentArgb = accentArgb,
                                trackArgb = colors.trackBgArgb,
                                isDark = colors.isDark,
                                widthPx = 200,
                                heightPx = 18
                            )
                            GlanceImage(ImageProvider(barBmp), null, GlanceContentScale.FillBounds, GlanceModifier.fillMaxWidth().height(12.dp))
                        }

                        GlanceSpacer(GlanceModifier.height(6.dp))

                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            if (cfg.showShuffleRepeat) {
                                LuxuryGlanceIcon(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, 24.dp, action = shuffleAction)
                                GlanceSpacer(GlanceModifier.defaultWeight())
                            }
                            LuxuryGlanceIcon(WidgetVectorGlyph.PREV, primaryTintArgb, 28.dp, action = prevAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceIcon(playGlyph, colors.heroBtnFgArgb, 38.dp, colors.heroBtnBgArgb, colors.heroBtnRingArgb, colors.heroBtnGlowArgb, action = playAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceIcon(WidgetVectorGlyph.NEXT, primaryTintArgb, 28.dp, action = nextAction)
                            if (cfg.showShuffleRepeat) {
                                GlanceSpacer(GlanceModifier.defaultWeight())
                                LuxuryGlanceIcon(repeatGlyph, if (snap.repeatMode != Player.REPEAT_MODE_OFF) accentArgb else secondaryTintArgb, 24.dp, action = repeatAction)
                            }
                        }
                    }
                }
            }

            // =================================================================
            // STYLE 1: LIQUID PRISM GLASS (Curved Slab + Glass-Orb Bar + Ringed Play)
            // =================================================================
            else -> {
                val artDp = (58f * cfg.artScale).roundToInt().coerceIn(46, 76).dp
                GlanceColumn(
                    modifier = GlanceModifier.fillMaxSize().padding(14.dp),
                    verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                ) {
                    GlanceRow(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        LuxuryArtTile(art, artDp, cfg.artShape, cfg.cornerRadiusDp, colors.pillBg)
                        GlanceSpacer(GlanceModifier.width(11.dp))
                        GlanceColumn(
                            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())
                        ) {
                            GlanceText(snap.title, style = GlanceTextStyle(ColorProvider(colors.textPrimary), 15.5.sp, GlanceFontWeight.Bold), maxLines = 1)
                            GlanceText(
                                text = if (preset.sourceType == WidgetSourceType.ACTIVE_QUEUE) snap.artist else "${preset.shortSourceChip()} • ${snap.artist}",
                                style = GlanceTextStyle(ColorProvider(colors.textSecondary), 11.5.sp),
                                maxLines = 1
                            )
                        }
                        GlanceSpacer(GlanceModifier.width(6.dp))
                        if (allowInstanceCycleBadge) {
                            GlanceBox(
                                modifier = GlanceModifier.cornerRadius(9.dp).background(colors.pillBg).clickable(cyclePresetAction).padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                GlanceText("P${preset.index + 1}", style = GlanceTextStyle(ColorProvider(colors.accent), 9.5.sp, GlanceFontWeight.Bold))
                            }
                        } else {
                            LuxuryGlanceIcon(WidgetVectorGlyph.WAVE_BADGE, primaryTintArgb, 24.dp, action = switchSourceAction)
                        }
                    }

                    if (cfg.showProgressBar) {
                        GlanceSpacer(GlanceModifier.height(10.dp))
                        GlanceRow(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                        ) {
                            if (cfg.showTimestamps) {
                                GlanceText(formatWidgetTime(snap.positionMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 10.sp))
                                GlanceSpacer(GlanceModifier.width(6.dp))
                            }
                            val orbBar = MelovishGlassPlateRenderer.renderProgressBar(
                                style = WidgetProgressStyle.GLASS_ORB,
                                fraction = snap.progressFraction,
                                accentArgb = accentArgb,
                                trackArgb = colors.trackBgArgb,
                                isDark = colors.isDark,
                                widthPx = 210,
                                heightPx = 22
                            )
                            GlanceImage(ImageProvider(orbBar), null, GlanceContentScale.FillBounds, GlanceModifier.defaultWeight().height(15.dp))
                            if (cfg.showTimestamps) {
                                GlanceSpacer(GlanceModifier.width(6.dp))
                                GlanceText(formatWidgetTime(snap.durationMs), style = GlanceTextStyle(ColorProvider(colors.textSecondary), 10.sp))
                            }
                        }
                    }

                    GlanceSpacer(GlanceModifier.height(10.dp))

                    GlanceRow(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = GlanceAlignment.Vertical.CenterVertically
                    ) {
                        if (cfg.showFavorite) {
                            LuxuryGlanceIcon(if (snap.isFavorite) WidgetVectorGlyph.HEART_ON else WidgetVectorGlyph.HEART_OFF, heartTintArgb, 28.dp, glowArgb = if (snap.isFavorite) 0xFFFF2A55.toInt() else null, action = favAction)
                            GlanceSpacer(GlanceModifier.defaultWeight())
                        }
                        LuxuryGlanceIcon(WidgetVectorGlyph.PREV, primaryTintArgb, 34.dp, action = prevAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceIcon(playGlyph, colors.heroBtnFgArgb, 46.dp, colors.heroBtnBgArgb, colors.heroBtnRingArgb, action = playAction)
                        GlanceSpacer(GlanceModifier.defaultWeight())
                        LuxuryGlanceIcon(WidgetVectorGlyph.NEXT, primaryTintArgb, 34.dp, action = nextAction)
                        if (cfg.showShuffleRepeat) {
                            GlanceSpacer(GlanceModifier.defaultWeight())
                            LuxuryGlanceIcon(WidgetVectorGlyph.SHUFFLE, if (snap.isShuffleOn) accentArgb else secondaryTintArgb, 28.dp, action = shuffleAction)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 ALL 4 GLANCE WIDGET PROVIDERS (EACH INDEPENDENTLY ASSIGNABLE TO P1–P6)
// =========================================================================

@UnstableApi
class MelovishWidget4x1 : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetStore.loadSnapshot(context)
        val art = MelovishWidgetStore.loadArtBitmap(context)
        val presetIdx = MelovishWidgetPresetStore.getSlotPresetIndex(context, "4x1", defaultIdx = 1)
        val preset = MelovishWidgetPresetStore.loadPreset(context, presetIdx)
        provideContent {
            MelovishLuxuryWidgetRoot(preset = preset, snap = snap, art = art, instanceKey = id.toString(), allowInstanceCycleBadge = false)
        }
    }
}

@UnstableApi
class MelovishWidget4x1Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x1()
}

@UnstableApi
class MelovishWidget4x2 : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetStore.loadSnapshot(context)
        val art = MelovishWidgetStore.loadArtBitmap(context)
        val presetIdx = MelovishWidgetPresetStore.getSlotPresetIndex(context, "4x2", defaultIdx = 0)
        val preset = MelovishWidgetPresetStore.loadPreset(context, presetIdx)
        provideContent {
            MelovishLuxuryWidgetRoot(preset = preset, snap = snap, art = art, instanceKey = id.toString(), allowInstanceCycleBadge = false)
        }
    }
}

@UnstableApi
class MelovishWidget4x2Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x2()
}

@UnstableApi
class MelovishWidget4x4 : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetStore.loadSnapshot(context)
        val art = MelovishWidgetStore.loadArtBitmap(context)
        val presetIdx = MelovishWidgetPresetStore.getSlotPresetIndex(context, "4x4", defaultIdx = 3)
        val preset = MelovishWidgetPresetStore.loadPreset(context, presetIdx)
        provideContent {
            MelovishLuxuryWidgetRoot(preset = preset, snap = snap, art = art, instanceKey = id.toString(), allowInstanceCycleBadge = false)
        }
    }
}

@UnstableApi
class MelovishWidget4x4Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidget4x4()
}

@UnstableApi
class MelovishWidgetCustom : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetStore.loadSnapshot(context)
        val art = MelovishWidgetStore.loadArtBitmap(context)
        val instanceKey = id.toString()
        val presetIdx = MelovishWidgetPresetStore.getInstancePresetIndex(context, instanceKey)
        val preset = MelovishWidgetPresetStore.loadPreset(context, presetIdx)
        provideContent {
            MelovishLuxuryWidgetRoot(preset = preset, snap = snap, art = art, instanceKey = instanceKey, allowInstanceCycleBadge = true)
        }
    }
}

@UnstableApi
class MelovishWidgetCustomReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishWidgetCustom()
}

// =========================================================================
// 📌 IN-APP LUXURY WIDGET STUDIO (6 INDEPENDENT PRESETS + SAVED QUEUES)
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

    LaunchedEffect(Unit) {
        MelovishMultiQueueManager.init(context)
    }

    var selectedPresetIdx by remember { mutableStateOf(0) }
    var presets by remember { mutableStateOf(MelovishWidgetPresetStore.loadAllPresets(context)) }
    val activePreset = presets[selectedPresetIdx.coerceIn(0, presets.lastIndex)]
    val cfg = activePreset.config

    var slot4x1Idx by remember { mutableStateOf(MelovishWidgetPresetStore.getSlotPresetIndex(context, "4x1", 1)) }
    var slot4x2Idx by remember { mutableStateOf(MelovishWidgetPresetStore.getSlotPresetIndex(context, "4x2", 0)) }
    var slot4x4Idx by remember { mutableStateOf(MelovishWidgetPresetStore.getSlotPresetIndex(context, "4x4", 3)) }
    var slotCustomIdx by remember { mutableStateOf(MelovishWidgetPresetStore.getSlotPresetIndex(context, "custom", 0)) }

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
    val liveSnapshot = remember(manager.currentSong?.id, manager.isPlaying, manager.isDarkMode, manager.accentColor) {
        MelovishWidgetStore.loadSnapshot(context)
    }

    val allFolders = remember(manager.libraryVersion) { manager.getSortedFolders() }
    val allPlaylists = remember(manager.customPlaylists.size) { manager.customPlaylists.toList() }
    val savedQueueSlots = MelovishMultiQueueManager.queues.toList()
    val recentQueueSnapshots = MelovishMultiQueueManager.recentQueues.toList()

    fun saveActivePreset(updated: WidgetPresetProfile) {
        val nextList = presets.toMutableList()
        nextList[selectedPresetIdx] = updated
        presets = nextList
        MelovishWidgetPresetStore.savePreset(context, updated)
    }

    fun updateCfg(transform: (WidgetCustomConfig) -> WidgetCustomConfig) {
        saveActivePreset(activePreset.copy(config = transform(activePreset.config)))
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
                Text("Luxury Widget Studio", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("6 independent optical glass presets & playback sources", color = Color(0xFF64748B), fontSize = 12.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 135.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 6 Independent Preset Slot Selector Strip
            item(key = "studio_preset_slots") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presets, key = { it.index }) { p ->
                        val isSel = p.index == selectedPresetIdx
                        Column(
                            modifier = Modifier
                                .width(116.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                .border(1.3.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(16.dp))
                                .pressScale()
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    selectedPresetIdx = p.index
                                }
                                .padding(horizontal = 11.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = "PRESET ${p.index + 1}",
                                color = if (isSel) accent else Color(0xFF64748B),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = p.config.style.label,
                                color = textColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "▶ ${p.shortSourceChip()}",
                                color = if (isSel) accent else Color(0xFF64748B),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 2. Real-Time Optical Liquid Glass Preview (Exact Same Renderer as Home Screen)
            item(key = "studio_live_glass_preview") {
                val previewH = if (cfg.style == WidgetLuxuryStyle.POSTER_DOCK) 225.dp
                else if (cfg.style == WidgetLuxuryStyle.LIQUID_PILL) 118.dp
                else 168.dp

                val previewPlate = remember(
                    cfg.material,
                    cfg.tintMode,
                    cfg.frostOpacity,
                    cfg.lightAngleDeg,
                    cfg.prismSheen,
                    cfg.cornerRadiusDp,
                    cfg.style,
                    liveSnapshot.artPrimaryArgb,
                    liveSnapshot.accentArgb
                ) {
                    MelovishGlassPlateRenderer.renderGlassPlate(
                        widthPx = 340,
                        heightPx = if (cfg.style == WidgetLuxuryStyle.POSTER_DOCK) 250 else 176,
                        cornerRadiusPx = cfg.cornerRadiusDp * 1.45f,
                        material = cfg.material,
                        tintMode = cfg.tintMode,
                        frostOpacity = cfg.frostOpacity,
                        lightAngleDeg = cfg.lightAngleDeg,
                        prismSheen = cfg.prismSheen,
                        snapshot = liveSnapshot
                    )
                }

                val colors = resolveLuxuryColors(liveSnapshot, cfg)
                val cornerShape = RoundedCornerShape(cfg.cornerRadiusDp.dp)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewH + 30.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF0F172A),
                                    Color(liveSnapshot.artPrimaryArgb).copy(alpha = 0.72f),
                                    Color(0xFF090D16)
                                )
                            )
                        )
                        .padding(15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(18.dp, cornerShape, spotColor = colors.accent.copy(alpha = 0.35f))
                            .clip(cornerShape)
                    ) {
                        Image(
                            bitmap = previewPlate.asImageBitmap(),
                            contentDescription = "Optical Glass Preview",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )

                        Column(
                            modifier = Modifier.fillMaxSize().padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val artDp = (54f * cfg.artScale).roundToInt().coerceIn(42, 70).dp
                                val artShape = when (cfg.artShape) {
                                    WidgetArtShapeMode.CIRCLE -> CircleShape
                                    else -> RoundedCornerShape(14.dp)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(artDp)
                                        .clip(artShape)
                                        .background(Color(0xFF1E293B)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (safePreviewArt != null) {
                                        Image(safePreviewArt.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    } else {
                                        Text("🎵", fontSize = 22.sp)
                                    }
                                }
                                Spacer(modifier = Modifier.width(11.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "P${activePreset.index + 1} • ${activePreset.shortSourceChip().uppercase()}",
                                        color = colors.accent,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = activeSong?.title ?: liveSnapshot.title,
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = activeSong?.artist?.ifBlank { "Melovish Studio" } ?: liveSnapshot.artist,
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (cfg.showFavorite) {
                                    Text("❤", color = Color(0xFFFF2A55), fontSize = 17.sp)
                                }
                            }

                            if (cfg.showProgressBar) {
                                val barStyle = when (cfg.style) {
                                    WidgetLuxuryStyle.CERAMIC_WAVE -> WidgetProgressStyle.WAVEFORM_BARS
                                    WidgetLuxuryStyle.POSTER_DOCK -> WidgetProgressStyle.SLEEK_PILL
                                    else -> WidgetProgressStyle.GLASS_ORB
                                }
                                val barBmp = remember(barStyle, colors.accent, colors.isDark) {
                                    MelovishGlassPlateRenderer.renderProgressBar(
                                        style = barStyle,
                                        fraction = 0.56f,
                                        accentArgb = colors.accent.toArgb(),
                                        trackArgb = colors.trackBgArgb,
                                        isDark = colors.isDark,
                                        widthPx = 240,
                                        heightPx = 20
                                    )
                                }
                                Image(
                                    bitmap = barBmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxWidth().height(14.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (cfg.showShuffleRepeat) {
                                    Text("🔀", color = colors.textSecondary, fontSize = 13.sp)
                                }
                                Text("⏮", color = colors.textPrimary, fontSize = 16.sp)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(colors.heroBtnBgArgb))
                                        .border(1.2.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(if (manager.isPlaying) "⏸" else "▶", color = Color(colors.heroBtnFgArgb), fontSize = 14.sp)
                                }
                                Text("⏭", color = colors.textPrimary, fontSize = 16.sp)
                                if (cfg.showShuffleRepeat) {
                                    Text("🔁", color = colors.accent, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Independent Playback Source for THIS Preset (Active Queue / Saved Queue / Folder / Playlist / Favorites / All Songs)
            item(key = "studio_preset_playback_source") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Preset ${activePreset.index + 1} Playback Source",
                        color = textColor,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Choose independently what this preset plays on 1-tap — any Saved Queue, Folder, Playlist, or Favourites, even after phone restart.",
                        color = Color(0xFF64748B),
                        fontSize = 11.5.sp
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WidgetSourceType.values().toList(), key = { it.name }) { sType ->
                            val isSel = activePreset.sourceType == sType
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) accent else cardBg)
                                    .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                    .pressScale()
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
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
                                        saveActivePreset(
                                            activePreset.copy(
                                                sourceType = sType,
                                                sourceValue = defaultVal,
                                                sourceDisplayLabel = defaultLbl
                                            )
                                        )
                                    }
                                    .padding(horizontal = 13.dp, vertical = 8.dp)
                            ) {
                                Text(sType.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Dynamic Saved Queue & Last-6 Recent Queue Picker when sourceType == SAVED_QUEUE
                    AnimatedVisibility(
                        visible = activePreset.sourceType == WidgetSourceType.SAVED_QUEUE,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Independent Saved Queues:", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(savedQueueSlots, key = { it.id }) { slot ->
                                    val isSel = activePreset.sourceValue == slot.id
                                    val count = if (slot.id == MelovishMultiQueueManager.activeQueueId) manager.playbackQueue.size else slot.songIds.size
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                            .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                saveActivePreset(activePreset.copy(sourceValue = slot.id, sourceDisplayLabel = slot.name))
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        val prefix = if (slot.isLocked) "🔒 " else "📚 "
                                        Text(
                                            text = "$prefix${slot.name} ($count)",
                                            color = if (isSel) accent else textColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            if (recentQueueSnapshots.isNotEmpty()) {
                                Text("Recent Saved Sessions (Last 6):", color = Color(0xFF64748B), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(recentQueueSnapshots, key = { it.id }) { snap ->
                                        val isSel = activePreset.sourceValue == snap.id
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                                .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    saveActivePreset(activePreset.copy(sourceValue = snap.id, sourceDisplayLabel = snap.label))
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                text = "🕒 ${snap.label} (${snap.songIds.size})",
                                                color = if (isSel) accent else textColor,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dynamic Folder Picker when sourceType == FOLDER
                    AnimatedVisibility(
                        visible = activePreset.sourceType == WidgetSourceType.FOLDER,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Select Folder:", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            if (allFolders.isEmpty()) {
                                Text("No audio folders scanned yet.", color = Color(0xFF64748B), fontSize = 12.sp)
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(allFolders, key = { it }) { folderName ->
                                        val isSel = activePreset.sourceValue.equals(folderName, ignoreCase = true)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                                .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    saveActivePreset(activePreset.copy(sourceValue = folderName, sourceDisplayLabel = folderName))
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text("📁 $folderName", color = if (isSel) accent else textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dynamic Playlist Picker when sourceType == PLAYLIST
                    AnimatedVisibility(
                        visible = activePreset.sourceType == WidgetSourceType.PLAYLIST,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Select Playlist:", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            if (allPlaylists.isEmpty()) {
                                Text("Create a playlist first to bind it here.", color = Color(0xFF64748B), fontSize = 12.sp)
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(allPlaylists, key = { it.id }) { pl ->
                                        val isSel = activePreset.sourceValue == pl.id
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                                .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(12.dp))
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    saveActivePreset(activePreset.copy(sourceValue = pl.id, sourceDisplayLabel = pl.name))
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text("🎵 ${pl.name} (${pl.songIds.size})", color = if (isSel) accent else textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (activePreset.sourceType != WidgetSourceType.ACTIVE_QUEUE) {
                        SettingSwitchRow(
                            "🔀",
                            "Start Shuffled",
                            "Automatically shuffle this ${activePreset.sourceType.label.lowercase()} on 1-tap play",
                            activePreset.shuffleOnPlay,
                            textColor,
                            accent
                        ) {
                            manager.triggerHapticFeedback(false)
                            saveActivePreset(activePreset.copy(shuffleOnPlay = it))
                        }
                    }
                }
            }

            // 4. 5 Luxury Visual Layouts
            item(key = "studio_5_styles") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Luxury Visual Style (5 Layouts)", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WidgetLuxuryStyle.values().toList(), key = { it.name }) { style ->
                            val isSel = cfg.style == style
                            Column(
                                modifier = Modifier
                                    .width(142.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSel) accent.copy(alpha = 0.20f) else cardBg)
                                    .border(1.2.dp, if (isSel) accentBorderBrush else glassBorderBrush, RoundedCornerShape(14.dp))
                                    .pressScale()
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        updateCfg { it.copy(style = style) }
                                    }
                                    .padding(12.dp)
                            ) {
                                Text(style.label, color = if (isSel) accent else textColor, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(style.subtitle, color = Color(0xFF64748B), fontSize = 10.5.sp, maxLines = 2)
                            }
                        }
                    }
                }
            }

            // 5. Optical Glass Physics Sliders (Material, Frost, 360° Light Bounce, Prismatic Sheen, Corner Radius)
            item(key = "studio_optical_glass_physics") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("Optical Glass & Light Physics", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)

                    LiquidGlassSegmentedBar(
                        items = WidgetGlassMaterial.values().map { it.label.replace(" ", "\n") },
                        selectedIndex = WidgetGlassMaterial.values().indexOf(cfg.material).coerceAtLeast(0),
                        onItemSelected = { idx -> updateCfg { it.copy(material = WidgetGlassMaterial.values()[idx]) } },
                        manager = manager,
                        height = 44.dp,
                        cornerRadius = 22.dp,
                        fontSize = 10.sp
                    )

                    LiquidGlassSegmentedBar(
                        items = WidgetTintMode.values().map { it.label },
                        selectedIndex = WidgetTintMode.values().indexOf(cfg.tintMode).coerceAtLeast(0),
                        onItemSelected = { idx -> updateCfg { it.copy(tintMode = WidgetTintMode.values()[idx]) } },
                        manager = manager,
                        height = 38.dp,
                        cornerRadius = 19.dp,
                        fontSize = 11.5.sp
                    )

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Glass & Frost Opacity", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${(cfg.frostOpacity * 100).roundToInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        MelovishPillSlider(
                            value = cfg.frostOpacity,
                            valueRange = 0.06f..0.96f,
                            onValueChange = { v ->
                                val s = (v * 20f).roundToInt() / 20f
                                if (s != cfg.frostOpacity) updateCfg { it.copy(frostOpacity = s) }
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 10
                        )
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Light Bounce Angle", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${cfg.lightAngleDeg.roundToInt()}°", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        MelovishPillSlider(
                            value = cfg.lightAngleDeg,
                            valueRange = 0f..360f,
                            onValueChange = { v ->
                                val s = (v / 6f).roundToInt() * 6f
                                if (s != cfg.lightAngleDeg) updateCfg { it.copy(lightAngleDeg = s) }
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 12
                        )
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Prismatic Edge Sheen", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${(cfg.prismSheen * 100).roundToInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        MelovishPillSlider(
                            value = cfg.prismSheen,
                            valueRange = 0f..1f,
                            onValueChange = { v ->
                                val s = (v * 20f).roundToInt() / 20f
                                if (s != cfg.prismSheen) updateCfg { it.copy(prismSheen = s) }
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 10
                        )
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Corner Radius", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${cfg.cornerRadiusDp}dp", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        MelovishPillSlider(
                            value = cfg.cornerRadiusDp.toFloat(),
                            valueRange = 12f..34f,
                            onValueChange = { v ->
                                val s = v.roundToInt().coerceIn(12, 34)
                                if (s != cfg.cornerRadiusDp) updateCfg { it.copy(cornerRadiusDp = s) }
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 11
                        )
                    }

                    SettingSwitchRow(
                        "✨",
                        "Auto-Shift Light on Song Change",
                        "Subtly shifts specular glass reflections whenever track changes",
                        cfg.autoShiftLightOnTrack,
                        textColor,
                        accent
                    ) {
                        manager.triggerHapticFeedback(false)
                        updateCfg { c -> c.copy(autoShiftLightOnTrack = it) }
                    }

                    Text("Album Art Shape & Scale", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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

            // 6. Visible Controls Toggles
            item(key = "studio_controls_toggles") {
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
                    SettingSwitchRow("━", "Progress / Waveform Bar", "Glass orb or waveform scrubber", cfg.showProgressBar, textColor, accent) {
                        manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showProgressBar = it) }
                    }
                    SettingSwitchRow("⏱", "Timestamps", "Show elapsed & remaining time", cfg.showTimestamps, textColor, accent) {
                        manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showTimestamps = it) }
                    }
                    SettingSwitchRow("❤", "Glowing Heart Button", "Like or unlike active song", cfg.showFavorite, textColor, accent) {
                        manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showFavorite = it) }
                    }
                    SettingSwitchRow("🔀", "Shuffle & Repeat", "Extra playback controls", cfg.showShuffleRepeat, textColor, accent) {
                        manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showShuffleRepeat = it) }
                    }
                    SettingSwitchRow("🎧", "Audio Output Pill", "Show active Phone / Buds / Speaker badge", cfg.showOutputPill, textColor, accent) {
                        manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showOutputPill = it) }
                    }
                    SettingSwitchRow("🔊", "Volume − / + Controls", "Show volume strip on tall widgets", cfg.showVolumeControls, textColor, accent) {
                        manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showVolumeControls = it) }
                    }
                    SettingSwitchRow("≡", "Mini Up-Next Queue", "Clickable queue tracks on tall Poster Dock", cfg.showMiniQueue, textColor, accent) {
                        manager.triggerHapticFeedback(false); updateCfg { c -> c.copy(showMiniQueue = it) }
                    }
                }
            }

            // 7. Assign Presets P1–P6 to Your Home-Screen Widget Slots
            item(key = "studio_slot_assignments") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Assign Presets to Home Screen Widgets", color = textColor, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Tip: Place multiple 'Melovish Studio Custom' widgets and tap the P1–P6 pill on each widget to run different Saved Queues, Folders, or Playlists side by side!",
                        color = Color(0xFF64748B),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )

                    listOf(
                        Triple("Melovish 4×1 Widget", "4x1", slot4x1Idx),
                        Triple("Melovish 4×2 Widget", "4x2", slot4x2Idx),
                        Triple("Melovish 4×4 Widget", "4x4", slot4x4Idx),
                        Triple("Default Custom Widget", "custom", slotCustomIdx)
                    ).forEach { (title, key, currentIdx) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardBg)
                                .border(1.dp, glassBorderBrush, RoundedCornerShape(14.dp))
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    val next = (currentIdx + 1) % MelovishWidgetPresetStore.PRESET_COUNT
                                    when (key) {
                                        "4x1" -> slot4x1Idx = next
                                        "4x2" -> slot4x2Idx = next
                                        "4x4" -> slot4x4Idx = next
                                        else -> slotCustomIdx = next
                                    }
                                    MelovishWidgetPresetStore.setSlotPresetIndex(context, key, next)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(title, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "▶ ${presets[currentIdx].shortSourceChip()}",
                                    color = Color(0xFF64748B),
                                    fontSize = 11.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.20f))
                                    .border(1.dp, accentBorderBrush, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text("P${currentIdx + 1}: ${presets[currentIdx].config.style.label}", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            MelovishWidgetStore.syncFromManager(context, manager)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp).pressScale()
                    ) {
                        Text("Sync All Home Screen Widgets Now", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

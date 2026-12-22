package com.melovish.player

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import androidx.glance.layout.fillMaxSize as glanceFillMaxSize
import androidx.glance.layout.fillMaxWidth as glanceFillMaxWidth
import androidx.glance.layout.height as glanceHeight
import androidx.glance.layout.padding as glancePadding
import androidx.glance.layout.size as glanceSize
import androidx.glance.layout.width as glanceWidth
import androidx.glance.text.FontWeight as GlanceFontWeight
import androidx.glance.text.Text as GlanceText
import androidx.glance.text.TextStyle as GlanceTextStyle
import androidx.glance.unit.ColorProvider
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

// =========================================================================
// 📌 WIDGET STATE STORE & LIVE UPDATER
// =========================================================================

private val WIDGET_ACTION_KEY = ActionParameters.Key<String>("melovish_widget_action")

internal data class WidgetSnapshot(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val isFavorite: Boolean,
    val accentArgb: Int,
    val isDarkGlass: Boolean,
    val opacity: Float,
    val showFavorite: Boolean,
    val artBitmap: Bitmap?
)

@UnstableApi
object MelovishWidgetUpdater {
    private const val PREFS_NAME = "melovish_widget_state_v1"
    private const val ART_FILE_NAME = "melovish_widget_art.jpg"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var widgetThemeMode by mutableStateOf("Auto") // "Auto", "Dark", "Light"
    var widgetOpacity by mutableFloatStateOf(0.82f)
    var widgetShowFavorite by mutableStateOf(true)

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadStudioPrefs(context: Context) {
        val p = prefs(context)
        widgetThemeMode = p.getString("studio_theme", "Auto") ?: "Auto"
        widgetOpacity = p.getFloat("studio_opacity", 0.82f).coerceIn(0.35f, 1.0f)
        widgetShowFavorite = p.getBoolean("studio_show_fav", true)
    }

    fun updateStudioPrefs(
        context: Context,
        themeMode: String = widgetThemeMode,
        opacity: Float = widgetOpacity,
        showFavorite: Boolean = widgetShowFavorite
    ) {
        widgetThemeMode = themeMode
        widgetOpacity = opacity.coerceIn(0.35f, 1.0f)
        widgetShowFavorite = showFavorite
        prefs(context).edit()
            .putString("studio_theme", widgetThemeMode)
            .putFloat("studio_opacity", widgetOpacity)
            .putBoolean("studio_show_fav", widgetShowFavorite)
            .apply()
        refreshAllWidgets(context)
    }

    fun sync(context: Context, manager: MusicManager) {
        val appCtx = context.applicationContext
        val song = manager.currentSong
        val title = song?.title?.ifBlank { "Melovish" } ?: "Not Playing"
        val artist = song?.artist?.ifBlank { "Tap to open library" } ?: "Tap to open Melovish"
        val isPlaying = manager.isPlaying
        val isFav = song?.isFavorite == true
        val accentArgb = manager.accentColor.toArgb()
        val appIsDark = manager.isDarkMode
        val artBmp = song?.let { manager.getCachedAlbumArt(it.id) }?.takeIf { !it.isRecycled }

        scope.launch {
            try {
                val p = prefs(appCtx)
                p.edit()
                    .putString("title", title)
                    .putString("artist", artist)
                    .putBoolean("is_playing", isPlaying)
                    .putBoolean("is_fav", isFav)
                    .putInt("accent_argb", accentArgb)
                    .putBoolean("app_is_dark", appIsDark)
                    .apply()

                val artFile = File(appCtx.filesDir, ART_FILE_NAME)
                if (artBmp != null) {
                    val scaled = Bitmap.createScaledBitmap(artBmp, 240, 240, true)
                    FileOutputStream(artFile).use { fos ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                    }
                    if (scaled !== artBmp) scaled.recycle()
                } else if (artFile.exists()) {
                    artFile.delete()
                }
            } catch (_: Exception) {}

            refreshAllWidgetsSuspend(appCtx)
        }
    }

    fun refreshAllWidgets(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            refreshAllWidgetsSuspend(appCtx)
        }
    }

    private suspend fun refreshAllWidgetsSuspend(context: Context) {
        try { MelovishCompactWidget().updateAll(context) } catch (_: Exception) {}
        try { MelovishClassicWidget().updateAll(context) } catch (_: Exception) {}
        try { MelovishStudioWidget().updateAll(context) } catch (_: Exception) {}
    }

    internal fun readSnapshot(context: Context): WidgetSnapshot {
        val p = prefs(context)
        val theme = p.getString("studio_theme", "Auto") ?: "Auto"
        val appDark = p.getBoolean("app_is_dark", true)
        val isDarkGlass = when (theme) {
            "Dark" -> true
            "Light" -> false
            else -> appDark
        }
        val artFile = File(context.filesDir, ART_FILE_NAME)
        val bmp = if (artFile.exists()) {
            try { BitmapFactory.decodeFile(artFile.absolutePath) } catch (_: Exception) { null }
        } else null

        return WidgetSnapshot(
            title = p.getString("title", "Not Playing") ?: "Not Playing",
            artist = p.getString("artist", "Tap to open Melovish") ?: "Tap to open Melovish",
            isPlaying = p.getBoolean("is_playing", false),
            isFavorite = p.getBoolean("is_fav", false),
            accentArgb = p.getInt("accent_argb", 0xFFE91E63.toInt()),
            isDarkGlass = isDarkGlass,
            opacity = p.getFloat("studio_opacity", 0.82f).coerceIn(0.35f, 1.0f),
            showFavorite = p.getBoolean("studio_show_fav", true),
            artBitmap = bmp
        )
    }
}

// =========================================================================
// 📌 GLANCE ACTION CALLBACK (PLAY/PAUSE, NEXT, PREV, FAV)
// =========================================================================

@UnstableApi
class MelovishWidgetActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val action = parameters[WIDGET_ACTION_KEY] ?: return
        val manager = MusicManager.activeInstance
        if (manager == null) {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(launchIntent)
            return
        }

        withContext(Dispatchers.Main) {
            when (action) {
                "play_pause" -> {
                    if (manager.currentSong != null) manager.togglePlayPause()
                    else manager.resumeLastPlayed()
                }
                "next" -> manager.playNext()
                "prev" -> manager.playPrevious()
                "fav" -> manager.currentSong?.let { manager.toggleFavorite(it) }
            }
            MelovishWidgetUpdater.sync(context, manager)
        }
    }
}

// =========================================================================
// 📌 SHARED FROSTED GLANCE HELPERS
// =========================================================================

private fun widgetCardBg(snap: WidgetSnapshot): Color {
    val base = if (snap.isDarkGlass) Color(0xFF0B1120) else Color(0xFFF8FAFC)
    return base.copy(alpha = snap.opacity)
}

private fun widgetTextPrimary(snap: WidgetSnapshot): Color =
    if (snap.isDarkGlass) Color(0xFFF8FAFC) else Color(0xFF0F172A)

private fun widgetTextSecondary(snap: WidgetSnapshot): Color =
    if (snap.isDarkGlass) Color(0xFF94A3B8) else Color(0xFF475569)

private fun widgetPillBg(snap: WidgetSnapshot): Color =
    if (snap.isDarkGlass) Color(0x28FFFFFF) else Color(0x1A0F172A)

@Composable
private fun WidgetArtThumbnail(
    bitmap: Bitmap?,
    sizeDp: Int,
    radiusDp: Int
) {
    GlanceBox(
        modifier = GlanceModifier
            .glanceSize(sizeDp.dp)
            .cornerRadius(radiusDp.dp)
            .background(Color(0xFF1E293B))
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = GlanceAlignment.Center
    ) {
        if (bitmap != null) {
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = "Album Art",
                contentScale = GlanceContentScale.Crop,
                modifier = GlanceModifier.glanceFillMaxSize()
            )
        } else {
            GlanceText(
                text = "🎵",
                style = GlanceTextStyle(fontSize = (sizeDp * 0.42f).sp)
            )
        }
    }
}

@UnstableApi
@Composable
private fun WidgetControlChip(
    symbol: String,
    actionName: String,
    bgColor: Color,
    fgColor: Color,
    sizeDp: Int = 36
) {
    GlanceBox(
        modifier = GlanceModifier
            .glanceSize(sizeDp.dp)
            .cornerRadius((sizeDp / 2).dp)
            .background(bgColor)
            .clickable(
                actionRunCallback<MelovishWidgetActionCallback>(
                    actionParametersOf(WIDGET_ACTION_KEY to actionName)
                )
            ),
        contentAlignment = GlanceAlignment.Center
    ) {
        GlanceText(
            text = symbol,
            style = GlanceTextStyle(
                color = ColorProvider(fgColor),
                fontSize = if (sizeDp >= 42) 17.sp else 14.sp,
                fontWeight = GlanceFontWeight.Bold
            )
        )
    }
}

// =========================================================================
// 📌 1. COMPACT BAR WIDGET (4×1)
// =========================================================================

@UnstableApi
class MelovishCompactWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetUpdater.readSnapshot(context)
        provideContent {
            val accent = Color(snap.accentArgb)
            val textPrimary = widgetTextPrimary(snap)
            val textSecondary = widgetTextSecondary(snap)
            val pillBg = widgetPillBg(snap)

            GlanceRow(
                modifier = GlanceModifier
                    .glanceFillMaxSize()
                    .cornerRadius(24.dp)
                    .background(widgetCardBg(snap))
                    .glancePadding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = GlanceAlignment.CenterVertically
            ) {
                WidgetArtThumbnail(bitmap = snap.artBitmap, sizeDp = 42, radiusDp = 12)
                GlanceSpacer(GlanceModifier.glanceWidth(10.dp))

                GlanceColumn(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity<MainActivity>())
                ) {
                    GlanceText(
                        text = snap.title,
                        maxLines = 1,
                        style = GlanceTextStyle(
                            color = ColorProvider(textPrimary),
                            fontSize = 13.5.sp,
                            fontWeight = GlanceFontWeight.Bold
                        )
                    )
                    GlanceText(
                        text = snap.artist,
                        maxLines = 1,
                        style = GlanceTextStyle(
                            color = ColorProvider(textSecondary),
                            fontSize = 11.sp
                        )
                    )
                }

                GlanceSpacer(GlanceModifier.glanceWidth(6.dp))
                WidgetControlChip("⏮", "prev", pillBg, textPrimary, 34)
                GlanceSpacer(GlanceModifier.glanceWidth(6.dp))
                WidgetControlChip(if (snap.isPlaying) "⏸" else "▶", "play_pause", accent, Color.White, 38)
                GlanceSpacer(GlanceModifier.glanceWidth(6.dp))
                WidgetControlChip("⏭", "next", pillBg, textPrimary, 34)
            }
        }
    }
}

@UnstableApi
class MelovishCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishCompactWidget()
}

// =========================================================================
// 📌 2. CLASSIC PLAYER WIDGET (4×2)
// =========================================================================

@UnstableApi
class MelovishClassicWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetUpdater.readSnapshot(context)
        provideContent {
            val accent = Color(snap.accentArgb)
            val textPrimary = widgetTextPrimary(snap)
            val textSecondary = widgetTextSecondary(snap)
            val pillBg = widgetPillBg(snap)

            GlanceColumn(
                modifier = GlanceModifier
                    .glanceFillMaxSize()
                    .cornerRadius(26.dp)
                    .background(widgetCardBg(snap))
                    .glancePadding(14.dp),
                verticalAlignment = GlanceAlignment.CenterVertically
            ) {
                GlanceRow(
                    modifier = GlanceModifier
                        .glanceFillMaxWidth()
                        .clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = GlanceAlignment.CenterVertically
                ) {
                    WidgetArtThumbnail(bitmap = snap.artBitmap, sizeDp = 54, radiusDp = 14)
                    GlanceSpacer(GlanceModifier.glanceWidth(12.dp))
                    GlanceColumn(modifier = GlanceModifier.defaultWeight()) {
                        GlanceText(
                            text = "MELOVISH",
                            style = GlanceTextStyle(
                                color = ColorProvider(accent),
                                fontSize = 9.5.sp,
                                fontWeight = GlanceFontWeight.Bold
                            )
                        )
                        GlanceText(
                            text = snap.title,
                            maxLines = 1,
                            style = GlanceTextStyle(
                                color = ColorProvider(textPrimary),
                                fontSize = 15.sp,
                                fontWeight = GlanceFontWeight.Bold
                            )
                        )
                        GlanceText(
                            text = snap.artist,
                            maxLines = 1,
                            style = GlanceTextStyle(
                                color = ColorProvider(textSecondary),
                                fontSize = 11.5.sp
                            )
                        )
                    }
                    if (snap.showFavorite) {
                        GlanceSpacer(GlanceModifier.glanceWidth(6.dp))
                        WidgetControlChip(
                            symbol = if (snap.isFavorite) "❤" else "♡",
                            actionName = "fav",
                            bgColor = pillBg,
                            fgColor = if (snap.isFavorite) Color(0xFFFF2A55) else textPrimary,
                            sizeDp = 34
                        )
                    }
                }

                GlanceSpacer(GlanceModifier.glanceHeight(12.dp))

                GlanceRow(
                    modifier = GlanceModifier.glanceFillMaxWidth(),
                    horizontalAlignment = GlanceAlignment.CenterHorizontally,
                    verticalAlignment = GlanceAlignment.CenterVertically
                ) {
                    WidgetControlChip("⏮", "prev", pillBg, textPrimary, 40)
                    GlanceSpacer(GlanceModifier.glanceWidth(16.dp))
                    WidgetControlChip(if (snap.isPlaying) "⏸" else "▶", "play_pause", accent, Color.White, 46)
                    GlanceSpacer(GlanceModifier.glanceWidth(16.dp))
                    WidgetControlChip("⏭", "next", pillBg, textPrimary, 40)
                }
            }
        }
    }
}

@UnstableApi
class MelovishClassicWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishClassicWidget()
}

// =========================================================================
// 📌 3. STUDIO ART CARD WIDGET (4×4)
// =========================================================================

@UnstableApi
class MelovishStudioWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = MelovishWidgetUpdater.readSnapshot(context)
        provideContent {
            val accent = Color(snap.accentArgb)
            val textPrimary = widgetTextPrimary(snap)
            val textSecondary = widgetTextSecondary(snap)
            val pillBg = widgetPillBg(snap)

            GlanceColumn(
                modifier = GlanceModifier
                    .glanceFillMaxSize()
                    .cornerRadius(28.dp)
                    .background(widgetCardBg(snap))
                    .glancePadding(16.dp),
                horizontalAlignment = GlanceAlignment.CenterHorizontally,
                verticalAlignment = GlanceAlignment.CenterVertically
            ) {
                WidgetArtThumbnail(bitmap = snap.artBitmap, sizeDp = 136, radiusDp = 22)
                GlanceSpacer(GlanceModifier.glanceHeight(12.dp))

                GlanceColumn(
                    modifier = GlanceModifier
                        .glanceFillMaxWidth()
                        .clickable(actionStartActivity<MainActivity>()),
                    horizontalAlignment = GlanceAlignment.CenterHorizontally
                ) {
                    GlanceText(
                        text = snap.title,
                        maxLines = 1,
                        style = GlanceTextStyle(
                            color = ColorProvider(textPrimary),
                            fontSize = 16.sp,
                            fontWeight = GlanceFontWeight.Bold
                        )
                    )
                    GlanceSpacer(GlanceModifier.glanceHeight(2.dp))
                    GlanceText(
                        text = snap.artist,
                        maxLines = 1,
                        style = GlanceTextStyle(
                            color = ColorProvider(textSecondary),
                            fontSize = 12.sp
                        )
                    )
                }

                GlanceSpacer(GlanceModifier.glanceHeight(14.dp))

                GlanceRow(
                    modifier = GlanceModifier.glanceFillMaxWidth(),
                    horizontalAlignment = GlanceAlignment.CenterHorizontally,
                    verticalAlignment = GlanceAlignment.CenterVertically
                ) {
                    if (snap.showFavorite) {
                        WidgetControlChip(
                            symbol = if (snap.isFavorite) "❤" else "♡",
                            actionName = "fav",
                            bgColor = pillBg,
                            fgColor = if (snap.isFavorite) Color(0xFFFF2A55) else textPrimary,
                            sizeDp = 36
                        )
                        GlanceSpacer(GlanceModifier.glanceWidth(12.dp))
                    }
                    WidgetControlChip("⏮", "prev", pillBg, textPrimary, 40)
                    GlanceSpacer(GlanceModifier.glanceWidth(12.dp))
                    WidgetControlChip(if (snap.isPlaying) "⏸" else "▶", "play_pause", accent, Color.White, 48)
                    GlanceSpacer(GlanceModifier.glanceWidth(12.dp))
                    WidgetControlChip("⏭", "next", pillBg, textPrimary, 40)
                }
            }
        }
    }
}

@UnstableApi
class MelovishStudioWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MelovishStudioWidget()
}

// =========================================================================
// 📌 WIDGET STUDIO CUSTOMIZATION SCREEN (IN SETTINGS)
// =========================================================================

@UnstableApi
@Composable
fun WidgetStudioScreen(
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val themeModes = remember { listOf("Auto", "Dark", "Light") }

    LaunchedEffect(Unit) {
        MelovishWidgetUpdater.loadStudioPrefs(context)
    }

    val previewIsDark = when (MelovishWidgetUpdater.widgetThemeMode) {
        "Dark" -> true
        "Light" -> false
        else -> isDark
    }
    val previewBg = (if (previewIsDark) Color(0xFF0B1120) else Color(0xFFF8FAFC))
        .copy(alpha = MelovishWidgetUpdater.widgetOpacity)
    val previewText = if (previewIsDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val previewSub = if (previewIsDark) Color(0xFF94A3B8) else Color(0xFF475569)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassBackButton(isDark = isDark, onClick = onBack)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("Home Screen Widgets", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("Customize 4×1 Compact, 4×2 Classic & 4×4 Studio widgets", color = Color(0xFF64748B), fontSize = 11.5.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "widget_live_preview") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(accent.copy(alpha = 0.35f), Color(0xFF1E293B), accent.copy(alpha = 0.20f))
                            )
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(14.dp, RoundedCornerShape(22.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .background(previewBg)
                            .border(1.2.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E293B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🎵", fontSize = 20.sp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = manager.currentSong?.title ?: "Melovish Studio",
                                color = previewText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = manager.currentSong?.artist?.ifBlank { "Live Widget Preview" } ?: "Live Widget Preview",
                                color = previewSub,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (MelovishWidgetUpdater.widgetShowFavorite) {
                            Text("❤", color = Color(0xFFFF2A55), fontSize = 15.sp, modifier = Modifier.padding(end = 8.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (manager.isPlaying) "⏸" else "▶", color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }

            item(key = "widget_controls_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column {
                        Text("Widget Glass Theme", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        LiquidGlassSegmentedBar(
                            items = themeModes,
                            selectedIndex = themeModes.indexOf(MelovishWidgetUpdater.widgetThemeMode).coerceAtLeast(0),
                            onItemSelected = { idx ->
                                MelovishWidgetUpdater.updateStudioPrefs(context, themeMode = themeModes[idx])
                            },
                            manager = manager,
                            height = 42.dp,
                            cornerRadius = 21.dp
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Frosted Opacity", color = textColor, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${(MelovishWidgetUpdater.widgetOpacity * 100).roundToInt()}%",
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        MelovishPillSlider(
                            value = MelovishWidgetUpdater.widgetOpacity,
                            valueRange = 0.35f..1.0f,
                            onValueChange = { v ->
                                MelovishWidgetUpdater.updateStudioPrefs(context, opacity = v)
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 8
                        )
                    }

                    SettingSwitchRow(
                        icon = "❤️",
                        title = "Show Favourite Button",
                        subtitle = "Display quick-like heart on 4×2 Classic & 4×4 Studio widgets.",
                        checked = MelovishWidgetUpdater.widgetShowFavorite,
                        textColor = textColor,
                        accentColor = accent
                    ) {
                        manager.triggerHapticFeedback(false)
                        MelovishWidgetUpdater.updateStudioPrefs(context, showFavorite = it)
                    }

                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            MelovishWidgetUpdater.sync(context, manager)
                            Toast.makeText(context, "All Melovish widgets refreshed!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp).pressScale()
                    ) {
                        Text("Refresh All Home Screen Widgets", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item(key = "widget_how_to_add") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("How to Add to Home Screen", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Long-press your Android home screen → Widgets → Melovish → choose Compact (4×1), Classic (4×2), or Studio Art (4×4).",
                        color = Color(0xFF64748B),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
 